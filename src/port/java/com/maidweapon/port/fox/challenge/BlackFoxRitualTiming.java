package com.maidweapon.port.fox.challenge;

/** Shared presentation timing; admission is always decided by the server. */
public final class BlackFoxRitualTiming {
    public static final int SWALLOW_TICKS = 10, CUT = 11, TRANSFER = 15, REVEAL = 20;
    public static final double OUTER = 7.5, SATURATE = 3.7;

    static boolean inside(double distanceSquared, double radius) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= radius * radius;
    }

    static int coverage(double distance) {
        float t=Math.clamp((float)((OUTER-distance)/(OUTER-SATURATE)),0f,1f);
        return Math.round(t*t*(3-2*t)*100f);
    }

    public static float ink(float age) {
        float t = Math.clamp(age / SWALLOW_TICKS, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private BlackFoxRitualTiming() {}
}
