package com.maidweapon.port.fox.challenge;

/** Shared presentation timing; admission is always decided by the server. */
public final class BlackFoxRitualTiming {
    public static final int SWALLOW_TICKS = 26, CUT = 31, TRANSFER = 43, REVEAL = 20;
    public static final double OUTER = 6, INNER = 2.75;

    static boolean inside(double distanceSquared, double radius) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= radius * radius;
    }

    public static float ink(float age) {
        float t = Math.clamp(age / SWALLOW_TICKS, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private BlackFoxRitualTiming() {}
}
