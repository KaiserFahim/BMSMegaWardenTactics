package bms.megatactics;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import java.util.*;

/** Watches only Mega Warden and uses actual, uncancelled Bukkit damage as feedback. */
public final class BMSMegaWardenTactics extends JavaPlugin implements Listener,CommandExecutor {
  static final class Encounter {
    final TacticsState state; final Map<UUID,Long> attackers=new HashMap<>(),hitPlayers=new HashMap<>(),focused=new HashMap<>();
    Encounter(long now){state=new TacticsState(now);}
  }
  record Frozen(boolean ai,boolean gravity,double speed) {}
  final Map<UUID,Encounter> encounters=new HashMap<>(); final Set<BukkitRunnable> actions=new HashSet<>(); final Map<UUID,Frozen> frozen=new HashMap<>(); long tick;
  public void onEnable(){saveDefaultConfig();getServer().getPluginManager().registerEvents(this,this);getCommand("megatactics").setExecutor(this);getServer().getScheduler().runTaskTimer(this,this::update,1,5);}
  boolean boss(Entity e){ActiveMob a=active(e);return a!=null&&a.getType().getInternalName().equals("mega_warden");}
  ActiveMob active(Entity e){return e==null?null:MythicBukkit.inst().getAPIHelper().getMythicMobInstance(e);}
  Encounter encounter(Entity e){return encounters.computeIfAbsent(e.getUniqueId(),k->new Encounter(tick));}
  Entity source(Entity e){return e instanceof Projectile p&&p.getShooter() instanceof Entity owner?owner:e;}
  @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damaged(EntityDamageByEntityEvent e){
    if(e.getFinalDamage()<=0)return;Entity attacker=source(e.getDamager());
    if(boss(e.getEntity())&&attacker instanceof Player p&&valid(p,e.getEntity(),64)){Encounter x=encounter(e.getEntity());x.attackers.put(p.getUniqueId(),tick);x.state.lastAttack=tick;}
    if(e.getEntity() instanceof Player p&&boss(attacker)){Encounter x=encounter(attacker);x.state.hit(tick);x.hitPlayers.put(p.getUniqueId(),tick);}
  }
  @EventHandler public void death(EntityDeathEvent e){encounters.remove(e.getEntity().getUniqueId());}
  boolean valid(Player p,Entity b,double range){return p!=null&&p.isOnline()&&!p.isDead()&&p.getGameMode()!=GameMode.CREATIVE&&p.getGameMode()!=GameMode.SPECTATOR&&p.getWorld().equals(b.getWorld())&&p.getLocation().distanceSquared(b.getLocation())<=range*range;}
  void update(){
    tick+=5;if(!getConfig().getBoolean("enabled",true))return;
    for(var entry:new ArrayList<>(encounters.entrySet())){
      Entity entity=Bukkit.getEntity(entry.getKey());if(!(entity instanceof Mob b)||!b.isValid()||b.isDead()||!boss(b)){encounters.remove(entry.getKey());continue;}
      Encounter x=entry.getValue();x.state.expire(tick);x.attackers.entrySet().removeIf(v->tick-v.getValue()>240);
      ActiveMob am=active(b);
      // ModelEngine can forward damage from a sub-hitbox without preserving a Bukkit player damager.
      // Use the mob's own combat targets as well, rather than requiring that one event path.
      if(b.getTarget() instanceof Player p&&valid(p,b,48)){x.attackers.put(p.getUniqueId(),tick);x.state.lastAttack=tick;}
      if(am.hasThreatTable())for(var threat:am.getThreatTable().getAllThreatTargets()){
        if(threat==null)continue;
        Player p=Bukkit.getPlayer(threat.getUniqueId());if(valid(p,b,48)){x.attackers.put(p.getUniqueId(),tick);x.state.lastAttack=tick;}
      }
      if(x.attackers.isEmpty()&&tick-x.state.lastSwing<=60)b.getWorld().getPlayers().stream().filter(p->valid(p,b,10)).min(Comparator.comparingDouble(p->p.getLocation().distanceSquared(b.getLocation()))).ifPresent(p->{x.attackers.put(p.getUniqueId(),tick);x.state.lastAttack=tick;});
      List<Player> players=x.attackers.keySet().stream().map(Bukkit::getPlayer).filter(p->valid(p,b,getConfig().getDouble("maximum_target_distance",48))).toList();
      int maximumGap=getConfig().getInt("leap_interval_seconds",14)*20;
      if(players.isEmpty()||!x.state.ready(tick,players.size(),getConfig().getInt("missed_swipes",3),getConfig().getInt("group_no_damage_seconds",8)*20,maximumGap))continue;
      var submerged=Bukkit.getScoreboardManager().getMainScoreboard().getObjective("submerged");
      if((am.getGlobalCooldown()>5&&tick-x.state.lastLeap<maximumGap+40)||(submerged!=null&&submerged.getScore(b.getUniqueId().toString()).getScore()==1))continue;
      Player target=players.stream().min(Comparator.comparingLong(p->Math.max(x.hitPlayers.getOrDefault(p.getUniqueId(),-10000L),x.focused.getOrDefault(p.getUniqueId(),-10000L)))).orElse(null);
      if(target!=null)leap(b,target,x);
    }
  }
  double damage(Mob b,String variable,double fallback){ActiveMob a=active(b);if(a!=null&&a.getVariables().has(variable))return Math.max(0,a.getVariables().getFloat(variable));return fallback;}
  void visual(Mob b,Player target,String skill){MythicBukkit.inst().getAPIHelper().castSkill(b,skill,target,b.getLocation(),List.of(target),null,1);}
  void leap(Mob b,Player target,Encounter x){
    x.state.begin(tick,getConfig().getInt("adaptive_cooldown_seconds",12)*20);x.focused.put(target.getUniqueId(),tick);
    ActiveMob am=active(b);am.setGlobalCooldown(70);b.setTarget(target);boolean ai=b.hasAI(),gravity=b.hasGravity();double speed=b.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();frozen.put(b.getUniqueId(),new Frozen(ai,gravity,speed));b.setAI(false);b.setGravity(false);b.setVelocity(new Vector());
    visual(b,target,"BMS_MEGAWARDEN_tactics_leap");getLogger().info("Adaptive leap: boss="+b.getUniqueId()+" target="+target.getName());
    Location origin=b.getLocation().clone();
    int windup=Math.max(1,getConfig().getInt("leap_windup_ticks",6)),duration=Math.max(12,getConfig().getInt("leap_duration_ticks",24));
    double height=Math.max(1,getConfig().getDouble("leap_height",4));
    BukkitRunnable task=new BukkitRunnable(){int age=0;
      public void run(){
        if(!b.isValid()||b.isDead()||!valid(target,b,64)){finish();return;}
        age++;
        if(age>windup){
          double progress=Math.min(1,(age-windup)/(double)duration);
          Location landing=target.getLocation().clone();Vector behind=landing.getDirection().setY(0);if(behind.lengthSquared()>0)behind.normalize().multiply(-1.5);landing.add(behind);
          LeapPath.Point point=LeapPath.at(origin.getX(),origin.getY(),origin.getZ(),landing.getX(),landing.getY(),landing.getZ(),progress,height);
          Location next=new Location(b.getWorld(),point.x(),point.y(),point.z());
          Vector facing=target.getEyeLocation().toVector().subtract(next.toVector());if(facing.lengthSquared()>0)next.setDirection(facing);b.teleport(next);b.setVelocity(new Vector());
        }
        if(age>=windup+duration){
          visual(b,target,"BMS_MEGAWARDEN_tactics_impact");
          // The selected victim is hit at their current position; moving after the windup cannot evade this targeted attack.
          double amount=damage(b,"bms_melee_damage",18);target.damage(amount,b);
          for(Player p:b.getWorld().getPlayers())if(!p.equals(target)&&valid(p,b,6)&&p.getLocation().distanceSquared(target.getLocation())<=16)p.damage(amount,b);
          getLogger().info("Adaptive landing: boss="+b.getUniqueId()+" target="+target.getName()+" distance="+String.format(java.util.Locale.ROOT,"%.2f",b.getLocation().distance(target.getLocation())));
          finish();
        }
      }
      void finish(){cancel();actions.remove(this);frozen.remove(b.getUniqueId());if(b.isValid()&&!b.isDead()){b.setAI(ai);b.setGravity(gravity);b.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(Math.max(.28,speed));}x.state.busy=false;}
    };actions.add(task);task.runTaskTimer(this,1,1);
  }
  void beam(Mob b,Player target,Encounter x){
    long began=tick;ActiveMob am=active(b);if(am!=null)am.setGlobalCooldown(30);visual(b,target,"BMS_MEGAWARDEN_tactics_beam");
    BukkitRunnable task=new BukkitRunnable(){int age;
      public void run(){
        if(!b.isValid()||b.isDead()||!valid(target,b,64)){stop();return;}
        age+=2;Location from=b.getEyeLocation(),to=target.getEyeLocation();Vector delta=to.toVector().subtract(from.toVector());double length=delta.length();
        if(length>0){delta.normalize();for(double d=0;d<length;d+=2)b.getWorld().spawnParticle(Particle.SONIC_BOOM,from.clone().add(delta.clone().multiply(d)),1,0,0,0,0);}
        if(age>=20){if(x.hitPlayers.getOrDefault(target.getUniqueId(),-1L)<began)target.damage(damage(b,"bms_blast_damage",24),b);stop();}
      }
      void stop(){cancel();actions.remove(this);}
    };actions.add(task);task.runTaskTimer(this,1,2);
  }
  public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
    if(!sender.hasPermission("bms.megatactics.admin"))return true;
    if(args.length==2&&args[0].equalsIgnoreCase("swipe")){
      if(sender instanceof Player)return true;
      try{Entity b=Bukkit.getEntity(UUID.fromString(args[1]));if(boss(b))encounter(b).state.swing(tick,16);}catch(IllegalArgumentException ignored){}return true;
    }
    if(args.length>0&&args[0].equalsIgnoreCase("reload")){reloadConfig();sender.sendMessage("Mega Warden tactics reloaded.");return true;}
    if(args.length==2&&args[0].equalsIgnoreCase("test")){
      Player target=Bukkit.getPlayerExact(args[1]);if(target==null){sender.sendMessage("Player is offline.");return true;}
      Mob b=MythicBukkit.inst().getMobManager().getActiveMobs().stream().map(a->Bukkit.getEntity(a.getUniqueId())).filter(e->e instanceof Mob&&boss(e)&&valid(target,e,48)).map(e->(Mob)e).min(Comparator.comparingDouble(e->e.getLocation().distanceSquared(target.getLocation()))).orElse(null);
      if(b==null){sender.sendMessage("No nearby Mega Warden. Use Survival mode near one.");return true;}
      Encounter x=encounter(b);if(x.state.busy){sender.sendMessage("Leap is already running.");return true;}leap(b,target,x);sender.sendMessage("Forced one targeted leap for combat verification.");return true;
    }
    sender.sendMessage("Mega Warden tactics: enabled="+getConfig().getBoolean("enabled",true)+" tracked="+encounters.size()+" missedSwipes="+getConfig().getInt("missed_swipes",3)+" groupDrought="+getConfig().getInt("group_no_damage_seconds",8)+"s cooldown="+getConfig().getInt("adaptive_cooldown_seconds",12)+"s");
    for(var e:encounters.entrySet())sender.sendMessage(e.getKey()+" misses="+e.getValue().state.misses+" attackers="+e.getValue().attackers.size()+" busy="+e.getValue().state.busy);return true;
  }
  public void onDisable(){for(BukkitRunnable task:new HashSet<>(actions))task.cancel();for(var entry:frozen.entrySet())if(Bukkit.getEntity(entry.getKey()) instanceof Mob b){b.setAI(entry.getValue().ai());b.setGravity(entry.getValue().gravity());b.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(Math.max(.28,entry.getValue().speed()));}frozen.clear();actions.clear();encounters.clear();}
}
