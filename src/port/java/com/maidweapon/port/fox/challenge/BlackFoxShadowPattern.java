package com.maidweapon.port.fox.challenge;

/** The server and the world-space warning use this exact footprint and clock. */
enum BlackFoxShadowPattern {
    IDLE(0, 24), SWEEP(24, 48), SNARE(32, 63), MAW(52, 101),
    UNBOUND(0, 59), TETHER(0, 0), RELEASE(0, 100);

    static final double SWEEP_RANGE = 8, SWEEP_ANGLE = Math.PI * .35;
    static final double SNARE_RADIUS = 4, MAW_SEAM = .55, ARENA_EDGE = 23.5;
    final int impact, length;
    BlackFoxShadowPattern(int impact, int length) { this.impact = impact; this.length = length; }
    boolean attacks() { return impact != 0; }
    static boolean vulnerable(BlackFoxShadowPattern kind, int age) {
        return kind == IDLE || kind.attacks() && age >= kind.impact + 4;
    }
    boolean hits(double x, double z) {
        return switch (this) {
            case SWEEP -> x*x+z*z <= SWEEP_RANGE*SWEEP_RANGE && z >= Math.hypot(x,z)*Math.cos(SWEEP_ANGLE);
            case SNARE -> x*x+z*z <= SNARE_RADIUS*SNARE_RADIUS;
            case MAW -> Math.abs(x) <= ARENA_EDGE && z >= MAW_SEAM && z <= ARENA_EDGE;
            default -> false;
        };
    }
    static double localX(double dx, double dz, double yaw) {
        return dx * Math.cos(yaw) + dz * Math.sin(yaw);
    }
    static double localZ(double dx, double dz, double yaw) {
        return dz * Math.cos(yaw) - dx * Math.sin(yaw);
    }
    static double mawYaw(double x, double z) {
        return Math.abs(z) >= Math.abs(x) ? (z >= 0 ? 0 : Math.PI)
                : (x >= 0 ? -Math.PI*.5 : Math.PI*.5);
    }
    static BlackFoxShadowPattern next(boolean unbound, int turn, double distance) {
        if (!unbound) return (turn & 1) == 0 && distance <= SWEEP_RANGE ? SWEEP : SNARE;
        return switch (Math.floorMod(turn, 3)) {
            case 0 -> MAW;
            case 1 -> distance > SWEEP_RANGE ? SNARE : SWEEP;
            default -> SNARE;
        };
    }
}
