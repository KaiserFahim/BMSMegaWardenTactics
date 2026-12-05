/*
 * Decompiled with CFR 0.152.
 */
package bms.megatactics;

import java.util.ArrayDeque;
import java.util.Deque;

final class TacticsState {
    final Deque<Swing> swings = new ArrayDeque<Swing>();
    long hitSerial;
    long lastHit;
    long lastAttack;
    long nextAction;
    long lastLeap;
    long lastSwing = -10000L;
    int misses;
    boolean busy;

    TacticsState(long l) {
        this.lastHit = l;
        this.lastLeap = l;
    }

    void swing(long l, int n) {
        this.lastSwing = l;
        this.swings.add(new Swing(l + (long)n, this.hitSerial));
    }

    void hit(long l) {
        ++this.hitSerial;
        this.lastHit = l;
        this.misses = 0;
    }

    void expire(long l) {
        while (!this.swings.isEmpty() && this.swings.peek().closes() <= l) {
            Swing swing = this.swings.remove();
            if (swing.hitSerial() == this.hitSerial) {
                ++this.misses;
                continue;
            }
            this.misses = 0;
        }
    }

    boolean ready(long l, int n, int n2, int n3) {
        return this.ready(l, n, n2, n3, 280);
    }

    boolean ready(long l, int n, int n2, int n3, int n4) {
        return !this.busy && l >= this.nextAction && this.lastAttack > 0L && l - this.lastAttack <= 240L && n > 0 && (this.misses >= n2 || l - this.lastHit >= (long)n3 || l - this.lastLeap >= (long)n4);
    }

    void begin(long l, int n) {
        this.busy = true;
        this.lastLeap = l;
        this.nextAction = l + (long)n;
        this.misses = 0;
        this.swings.clear();
    }

    record Swing(long closes, long hitSerial) {
    }
}

