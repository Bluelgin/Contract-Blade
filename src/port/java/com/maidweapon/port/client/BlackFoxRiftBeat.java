package com.maidweapon.port.client;

import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.*;

/** Shared-clock cinematic: slowly gathers, jumps open once, then settles into a traversable aperture. */
final class BlackFoxRiftBeat {
    static final long GATHER = GATHER_TICKS*TICK_NANOS, TRACE_END = TRACE_END_TICKS*TICK_NANOS;
    static final long SNAP_AT = TEAR_TICKS*TICK_NANOS, FULL_WIDTH = OPEN_TICKS*TICK_NANOS;
    static final long STABLE = STABLE_TICKS*TICK_NANOS, BLUR_END = 165_000_000L;

    record Frame(float gather, float trace, float aperture, float impulse, float spill) {
        boolean torn() { return aperture>0; }
    }

    static boolean restarted(int reported,int previous) {
        return reported>=0 && previous>=0 && reported<previous;
    }

    private static float fraction(long at,long start,long end) {
        return Math.clamp((at-start)/(float)(end-start),0f,1f);
    }

    private static float smooth(float f) { return f*f*(3-2*f); }

    static Frame at(long elapsed) {
        float gather=smooth(fraction(elapsed,0,GATHER));
        float trace=fraction(elapsed,GATHER,TRACE_END);
        if (elapsed<SNAP_AT) return new Frame(gather,trace,0,0,0);
        float aperture=.50f+.50f*smooth(fraction(elapsed,SNAP_AT,FULL_WIDTH));
        float blur=1f-fraction(elapsed,SNAP_AT,SNAP_AT+BLUR_END);
        float spill=1f-smooth(fraction(elapsed,SNAP_AT,STABLE));
        return new Frame(1,1,aperture,blur*blur,.24f+.76f*spill);
    }

    private BlackFoxRiftBeat() {}
}
