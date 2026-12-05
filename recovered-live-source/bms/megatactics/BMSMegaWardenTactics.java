/*
 * Decompiled with CFR 0.152.
 */
package bms.megatactics;

import bms.megatactics.LeapPath;
import bms.megatactics.TacticsState;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

public final class BMSMegaWardenTactics
extends JavaPlugin
implements Listener,
CommandExecutor {
    final Map<UUID, Encounter> encounters = new HashMap<UUID, Encounter>();
    final Set<BukkitRunnable> actions = new HashSet<BukkitRunnable>();
    final Map<UUID, Frozen> frozen = new HashMap<UUID, Frozen>();
    long tick;

    public void onEnable() {
        this.saveDefaultConfig();
        this.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)this);
        this.getCommand("megatactics").setExecutor((CommandExecutor)this);
        this.getServer().getScheduler().runTaskTimer((Plugin)this, this::update, 1L, 5L);
    }

    boolean boss(Entity entity) {
        ActiveMob activeMob = this.active(entity);
        return activeMob != null && activeMob.getType().getInternalName().equals("mega_warden");
    }

    ActiveMob active(Entity entity) {
        return entity == null ? null : MythicBukkit.inst().getAPIHelper().getMythicMobInstance(entity);
    }

    Encounter encounter(Entity entity) {
        return this.encounters.computeIfAbsent(entity.getUniqueId(), uUID -> new Encounter(this.tick));
    }

    Entity source(Entity entity) {
        Entity entity2;
        Projectile projectile;
        ProjectileSource projectileSource;
        return entity instanceof Projectile && (projectileSource = (projectile = (Projectile)entity).getShooter()) instanceof Entity ? (entity2 = (Entity)projectileSource) : entity;
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void damaged(EntityDamageByEntityEvent entityDamageByEntityEvent) {
        Object object;
        Player player;
        if (entityDamageByEntityEvent.getFinalDamage() <= 0.0) {
            return;
        }
        Entity entity = this.source(entityDamageByEntityEvent.getDamager());
        if (this.boss(entityDamageByEntityEvent.getEntity()) && entity instanceof Player && this.valid(player = (Player)entity, entityDamageByEntityEvent.getEntity(), 64.0)) {
            object = this.encounter(entityDamageByEntityEvent.getEntity());
            object.attackers.put(player.getUniqueId(), this.tick);
            object.state.lastAttack = this.tick;
        }
        if ((object = entityDamageByEntityEvent.getEntity()) instanceof Player) {
            player = (Player)object;
            if (this.boss(entity)) {
                object = this.encounter(entity);
                object.state.hit(this.tick);
                object.hitPlayers.put(player.getUniqueId(), this.tick);
            }
        }
    }

    @EventHandler
    public void death(EntityDeathEvent entityDeathEvent) {
        this.encounters.remove(entityDeathEvent.getEntity().getUniqueId());
    }

    boolean valid(Player player, Entity entity, double d) {
        return player != null && player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR && player.getWorld().equals((Object)entity.getWorld()) && player.getLocation().distanceSquared(entity.getLocation()) <= d * d;
    }

    void update() {
        this.tick += 5L;
        if (!this.getConfig().getBoolean("enabled", true)) {
            return;
        }
        for (Map.Entry<UUID, Encounter> entry2 : new ArrayList<Map.Entry<UUID, Encounter>>(this.encounters.entrySet())) {
            Player player2;
            Player player3;
            Object object;
            Mob mob;
            Entity entity = Bukkit.getEntity((UUID)entry2.getKey());
            if (!(entity instanceof Mob) || !(mob = (Mob)entity).isValid() || mob.isDead() || !this.boss((Entity)mob)) {
                this.encounters.remove(entry2.getKey());
                continue;
            }
            Encounter encounter = entry2.getValue();
            encounter.state.expire(this.tick);
            encounter.attackers.entrySet().removeIf(entry -> this.tick - (Long)entry.getValue() > 240L);
            ActiveMob activeMob = this.active((Entity)mob);
            LivingEntity livingEntity2 = mob.getTarget();
            if (livingEntity2 instanceof Player && this.valid((Player)(object = (Player)livingEntity2), (Entity)mob, 48.0)) {
                encounter.attackers.put(object.getUniqueId(), this.tick);
                encounter.state.lastAttack = this.tick;
            }
            if (activeMob.hasThreatTable()) {
                for (LivingEntity livingEntity2 : activeMob.getThreatTable().getAllThreatTargets()) {
                    if (livingEntity2 == null || !this.valid(player3 = Bukkit.getPlayer((UUID)livingEntity2.getUniqueId()), (Entity)mob, 48.0)) continue;
                    encounter.attackers.put(player3.getUniqueId(), this.tick);
                    encounter.state.lastAttack = this.tick;
                }
            }
            if (encounter.attackers.isEmpty() && this.tick - encounter.state.lastSwing <= 60L) {
                mob.getWorld().getPlayers().stream().filter(player -> this.valid((Player)player, (Entity)mob, 10.0)).min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(mob.getLocation()))).ifPresent(player -> {
                    encounter.attackers.put(player.getUniqueId(), this.tick);
                    encounter.state.lastAttack = this.tick;
                });
            }
            object = encounter.attackers.keySet().stream().map(Bukkit::getPlayer).filter(player -> this.valid((Player)player, (Entity)mob, this.getConfig().getDouble("maximum_target_distance", 48.0))).toList();
            int n = this.getConfig().getInt("leap_interval_seconds", 14) * 20;
            if (object.isEmpty() || !encounter.state.ready(this.tick, object.size(), this.getConfig().getInt("missed_swipes", 3), this.getConfig().getInt("group_no_damage_seconds", 8) * 20, n)) continue;
            player3 = Bukkit.getScoreboardManager().getMainScoreboard().getObjective("submerged");
            if (activeMob.getGlobalCooldown() > 5 && this.tick - encounter.state.lastLeap < (long)(n + 40) || player3 != null && player3.getScore(mob.getUniqueId().toString()).getScore() == 1 || (player2 = (Player)object.stream().min(Comparator.comparingLong(player -> Math.max(encounter.hitPlayers.getOrDefault(player.getUniqueId(), -10000L), encounter.focused.getOrDefault(player.getUniqueId(), -10000L)))).orElse(null)) == null) continue;
            this.leap(mob, player2, encounter);
        }
    }

    double damage(Mob mob, String string, double d) {
        ActiveMob activeMob = this.active((Entity)mob);
        if (activeMob != null && activeMob.getVariables().has(string)) {
            return Math.max(0.0f, activeMob.getVariables().getFloat(string));
        }
        return d;
    }

    void visual(Mob mob, Player player, String string) {
        MythicBukkit.inst().getAPIHelper().castSkill((Entity)mob, string, (Entity)player, mob.getLocation(), List.of(player), null, 1.0f);
    }

    void leap(final Mob mob, final Player player, final Encounter encounter) {
        encounter.state.begin(this.tick, this.getConfig().getInt("adaptive_cooldown_seconds", 12) * 20);
        encounter.focused.put(player.getUniqueId(), this.tick);
        ActiveMob activeMob = this.active((Entity)mob);
        activeMob.setGlobalCooldown(70);
        mob.setTarget((LivingEntity)player);
        final boolean bl = mob.hasAI();
        final boolean bl2 = mob.hasGravity();
        final double d = mob.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
        this.frozen.put(mob.getUniqueId(), new Frozen(bl, bl2, d));
        mob.setAI(false);
        mob.setGravity(false);
        mob.setVelocity(new Vector());
        this.visual(mob, player, "BMS_MEGAWARDEN_tactics_leap");
        this.getLogger().info("Adaptive leap: boss=" + String.valueOf(mob.getUniqueId()) + " target=" + player.getName());
        final Location location = mob.getLocation().clone();
        final int n = Math.max(1, this.getConfig().getInt("leap_windup_ticks", 6));
        final int n2 = Math.max(12, this.getConfig().getInt("leap_duration_ticks", 24));
        final double d2 = Math.max(1.0, this.getConfig().getDouble("leap_height", 4.0));
        BukkitRunnable bukkitRunnable = new BukkitRunnable(this){
            int age;
            final /* synthetic */ BMSMegaWardenTactics this$0;
            {
                BMSMegaWardenTactics bMSMegaWardenTactics2 = bMSMegaWardenTactics;
                Objects.requireNonNull(bMSMegaWardenTactics2);
                this.this$0 = bMSMegaWardenTactics2;
                this.age = 0;
            }

            public void run() {
                double d3;
                if (!mob.isValid() || mob.isDead() || !this.this$0.valid(player, (Entity)mob, 64.0)) {
                    this.finish();
                    return;
                }
                ++this.age;
                if (this.age > n) {
                    d3 = Math.min(1.0, (double)(this.age - n) / (double)n2);
                    Location location3 = player.getLocation().clone();
                    Vector vector = location3.getDirection().setY(0);
                    if (vector.lengthSquared() > 0.0) {
                        vector.normalize().multiply(-1.5);
                    }
                    location3.add(vector);
                    LeapPath.Point point = LeapPath.at(location.getX(), location.getY(), location.getZ(), location3.getX(), location3.getY(), location3.getZ(), d3, d2);
                    Location location2 = new Location(mob.getWorld(), point.x(), point.y(), point.z());
                    Vector vector2 = player.getEyeLocation().toVector().subtract(location2.toVector());
                    if (vector2.lengthSquared() > 0.0) {
                        location2.setDirection(vector2);
                    }
                    mob.teleport(location2);
                    mob.setVelocity(new Vector());
                }
                if (this.age >= n + n2) {
                    this.this$0.visual(mob, player, "BMS_MEGAWARDEN_tactics_impact");
                    d3 = this.this$0.damage(mob, "bms_melee_damage", 18.0);
                    player.damage(d3, (Entity)mob);
                    for (Vector vector : mob.getWorld().getPlayers()) {
                        if (vector.equals((Object)player) || !this.this$0.valid((Player)vector, (Entity)mob, 6.0) || !(vector.getLocation().distanceSquared(player.getLocation()) <= 16.0)) continue;
                        vector.damage(d3, (Entity)mob);
                    }
                    this.this$0.getLogger().info("Adaptive landing: boss=" + String.valueOf(mob.getUniqueId()) + " target=" + player.getName() + " distance=" + String.format(Locale.ROOT, "%.2f", mob.getLocation().distance(player.getLocation())));
                    this.finish();
                }
            }

            void finish() {
                this.cancel();
                this.this$0.actions.remove((Object)this);
                this.this$0.frozen.remove(mob.getUniqueId());
                if (mob.isValid() && !mob.isDead()) {
                    mob.setAI(bl);
                    mob.setGravity(bl2);
                    mob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(Math.max(0.28, d));
                }
                encounter.state.busy = false;
            }
        };
        this.actions.add(bukkitRunnable);
        bukkitRunnable.runTaskTimer((Plugin)this, 1L, 1L);
    }

    void beam(final Mob mob, final Player player, final Encounter encounter) {
        final long l = this.tick;
        ActiveMob activeMob = this.active((Entity)mob);
        if (activeMob != null) {
            activeMob.setGlobalCooldown(30);
        }
        this.visual(mob, player, "BMS_MEGAWARDEN_tactics_beam");
        BukkitRunnable bukkitRunnable = new BukkitRunnable(this){
            int age;
            final /* synthetic */ BMSMegaWardenTactics this$0;
            {
                BMSMegaWardenTactics bMSMegaWardenTactics2 = bMSMegaWardenTactics;
                Objects.requireNonNull(bMSMegaWardenTactics2);
                this.this$0 = bMSMegaWardenTactics2;
            }

            public void run() {
                if (!mob.isValid() || mob.isDead() || !this.this$0.valid(player, (Entity)mob, 64.0)) {
                    this.stop();
                    return;
                }
                this.age += 2;
                Location location = mob.getEyeLocation();
                Location location2 = player.getEyeLocation();
                Vector vector = location2.toVector().subtract(location.toVector());
                double d = vector.length();
                if (d > 0.0) {
                    vector.normalize();
                    for (double d2 = 0.0; d2 < d; d2 += 2.0) {
                        mob.getWorld().spawnParticle(Particle.SONIC_BOOM, location.clone().add(vector.clone().multiply(d2)), 1, 0.0, 0.0, 0.0, 0.0);
                    }
                }
                if (this.age >= 20) {
                    if (encounter.hitPlayers.getOrDefault(player.getUniqueId(), -1L) < l) {
                        player.damage(this.this$0.damage(mob, "bms_blast_damage", 24.0), (Entity)mob);
                    }
                    this.stop();
                }
            }

            void stop() {
                this.cancel();
                this.this$0.actions.remove((Object)this);
            }
        };
        this.actions.add(bukkitRunnable);
        bukkitRunnable.runTaskTimer((Plugin)this, 1L, 2L);
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (!commandSender.hasPermission("bms.megatactics.admin")) {
            return true;
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("swipe")) {
            if (commandSender instanceof Player) {
                return true;
            }
            try {
                Entity entity2 = Bukkit.getEntity((UUID)UUID.fromString(stringArray[1]));
                if (this.boss(entity2)) {
                    this.encounter((Entity)entity2).state.swing(this.tick, 16);
                }
            }
            catch (IllegalArgumentException illegalArgumentException) {
                // empty catch block
            }
            return true;
        }
        if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("reload")) {
            this.reloadConfig();
            commandSender.sendMessage("Mega Warden tactics reloaded.");
            return true;
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("test")) {
            Player player = Bukkit.getPlayerExact((String)stringArray[1]);
            if (player == null) {
                commandSender.sendMessage("Player is offline.");
                return true;
            }
            Mob mob2 = MythicBukkit.inst().getMobManager().getActiveMobs().stream().map(activeMob -> Bukkit.getEntity((UUID)activeMob.getUniqueId())).filter(entity -> entity instanceof Mob && this.boss((Entity)entity) && this.valid(player, (Entity)entity, 48.0)).map(entity -> (Mob)entity).min(Comparator.comparingDouble(mob -> mob.getLocation().distanceSquared(player.getLocation()))).orElse(null);
            if (mob2 == null) {
                commandSender.sendMessage("No nearby Mega Warden. Use Survival mode near one.");
                return true;
            }
            Encounter encounter = this.encounter((Entity)mob2);
            if (encounter.state.busy) {
                commandSender.sendMessage("Leap is already running.");
                return true;
            }
            this.leap(mob2, player, encounter);
            commandSender.sendMessage("Forced one targeted leap for combat verification.");
            return true;
        }
        commandSender.sendMessage("Mega Warden tactics: enabled=" + this.getConfig().getBoolean("enabled", true) + " tracked=" + this.encounters.size() + " missedSwipes=" + this.getConfig().getInt("missed_swipes", 3) + " groupDrought=" + this.getConfig().getInt("group_no_damage_seconds", 8) + "s cooldown=" + this.getConfig().getInt("adaptive_cooldown_seconds", 12) + "s");
        for (Map.Entry<UUID, Encounter> entry : this.encounters.entrySet()) {
            commandSender.sendMessage(String.valueOf(entry.getKey()) + " misses=" + entry.getValue().state.misses + " attackers=" + entry.getValue().attackers.size() + " busy=" + entry.getValue().state.busy);
        }
        return true;
    }

    public void onDisable() {
        for (BukkitRunnable object : new HashSet<BukkitRunnable>(this.actions)) {
            object.cancel();
        }
        for (Map.Entry entry : this.frozen.entrySet()) {
            Entity entity = Bukkit.getEntity((UUID)((UUID)entry.getKey()));
            if (!(entity instanceof Mob)) continue;
            Mob mob = (Mob)entity;
            mob.setAI(((Frozen)entry.getValue()).ai());
            mob.setGravity(((Frozen)entry.getValue()).gravity());
            mob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(Math.max(0.28, ((Frozen)entry.getValue()).speed()));
        }
        this.frozen.clear();
        this.actions.clear();
        this.encounters.clear();
    }

    static final class Encounter {
        final TacticsState state;
        final Map<UUID, Long> attackers = new HashMap<UUID, Long>();
        final Map<UUID, Long> hitPlayers = new HashMap<UUID, Long>();
        final Map<UUID, Long> focused = new HashMap<UUID, Long>();

        Encounter(long l) {
            this.state = new TacticsState(l);
        }
    }

    record Frozen(boolean ai, boolean gravity, double speed) {
    }
}

