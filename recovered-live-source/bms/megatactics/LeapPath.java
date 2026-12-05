/*
 * Decompiled with CFR 0.152.
 */
package bms.megatactics;

final class LeapPath {
    LeapPath() {
    }

    static Point at(double d, double d2, double d3, double d4, double d5, double d6, double d7, double d8) {
        double d9 = Math.max(0.0, Math.min(1.0, d7));
        return new Point(d + (d4 - d) * d9, d2 + (d5 - d2) * d9 + 4.0 * d8 * d9 * (1.0 - d9), d3 + (d6 - d3) * d9);
    }

    record Point(double x, double y, double z) {
    }
}

