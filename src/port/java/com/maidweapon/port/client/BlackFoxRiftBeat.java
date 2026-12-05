package com.maidweapon.port.client;

import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.*;

/** Cut, charge, hold, repeat. Aperture widths are discrete even if the client skips a frame. */
final class BlackFoxRiftBeat {
    static final long GATHER = GATHER_TICKS*TICK_NANOS, TRACE_END = TRACE_END_TICKS*TICK_NANOS;
    static final long SNAP_AT = TEAR_TICKS*TICK_NANOS, SECOND = SECOND_TEAR_TICKS*TICK_NANOS;
    static final long THIRD = THIRD_TEAR_TICKS*TICK_NANOS, STABLE = STABLE_TICKS*TICK_NANOS;
    static final long BLUR_END = 220_000_000L, SHAKE_END = 240_000_000L;

    enum Cue {
        GATHER("gather",0), TRACE("trace",BlackFoxRiftBeat.GATHER),
        BURST_1("tear_one",SNAP_AT), BURST_2("tear_two",SECOND), BURST_3("tear_three",THIRD),
        STABLE("stable",BlackFoxRiftBeat.STABLE);

        final String asset;
        final long start;

        Cue(String asset,long start) {
            this.asset=asset;
            this.start=start;
        }

        static Cue at(long age,boolean confirmedStable) {
            if (age<0) return null;
            if (confirmedStable && age>=STABLE.start) return STABLE;
            if (age>=THIRD) return BURST_3;
            if (age>=SECOND) return BURST_2;
            if (age>=SNAP_AT) return BURST_1;
            return age>=TRACE.start?TRACE:GATHER;
        }

        boolean onTime(long age) { return age>=start && age-start<=180_000_000L; }
    }

    record Frame(float gather, float trace, float aperture, float impulse, float spill,
                 float suction, float shake, int burst) {
        boolean torn() { return burst>0; }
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
        if (elapsed<SNAP_AT)
            return new Frame(gather,trace,0,0,0,.85f*smooth(fraction(elapsed,GATHER,SNAP_AT)),0,0);
        int burst = elapsed>=THIRD?3:elapsed>=SECOND?2:1;
        long hit=burst==3?THIRD:burst==2?SECOND:SNAP_AT;
        long next=burst==1?SECOND:burst==2?THIRD:STABLE;
        float blur=1f-fraction(elapsed,hit,hit+BLUR_END);
        float shake=1f-fraction(elapsed,hit,hit+SHAKE_END);
        float spill=1f-smooth(fraction(elapsed,hit,hit+680_000_000L));
        float suction=burst==3?0:smooth(fraction(elapsed,hit+350_000_000L,next));
        float width=burst==1?.29f:burst==2?.61f:1f;
        return new Frame(1,1,width,blur*blur,.24f+.76f*spill,suction,
                shake*shake*(.61f+.13f*burst),burst);
    }

    /** Signed display-only displacement. Vanishes at the end of each beat; no effect on input. */
    static float tremor(long elapsed,float strength,float effects,boolean vertical) {
        float scale=Math.clamp(effects,0f,1f)*strength;
        if (scale<=0) return 0;
        double s=elapsed/1_000_000_000.0;
        return scale*(float)(vertical
                ? .009*Math.sin(s*84.0)+.004*Math.sin(s*39.0+1)
                : .016*Math.sin(s*91.0)+.006*Math.sin(s*47.0+.7));
    }

    private BlackFoxRiftBeat() {}
}
