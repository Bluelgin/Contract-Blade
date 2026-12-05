package com.maidweapon.port.fox.challenge;

/** Shared presentation timing; admission is always decided by the server. */
public final class BlackFoxRitualTiming {
    public static final int SWALLOW_TICKS = 10, CUT = 11, TRANSFER = 15, REVEAL = 20;
    // 20 ticks per second; these are shared by admission and the renderer.
    public static final int GATHER_TICKS = 26, TRACE_END_TICKS = 38, TEAR_TICKS = 56;
    public static final int SECOND_TEAR_TICKS = 82, THIRD_TEAR_TICKS = 108;
    public static final int STABLE_TICKS = 140, START_COVERAGE = 20;
    public static final long TICK_NANOS = 50_000_000L;
    public static final double OUTER = 7.5, SATURATE = 3.7;

    static boolean inside(double distanceSquared, double radius) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= radius * radius;
    }

    static int coverage(double distance) {
        float t=Math.clamp((float)((OUTER-distance)/(OUTER-SATURATE)),0f,1f);
        return Math.round(t*t*(3-2*t)*100f);
    }

    static int ritualAge(long now, Long started) {
        if (started==null || now<started) return -1;
        return (int)Math.min(STABLE_TICKS,now-started);
    }

    static boolean admitsCrossing(int age, boolean forwardCrossing) {
        return age >= STABLE_TICKS && forwardCrossing;
    }

    public static float ink(float age) {
        float t = Math.clamp(age / SWALLOW_TICKS, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private BlackFoxRitualTiming() {}
}
