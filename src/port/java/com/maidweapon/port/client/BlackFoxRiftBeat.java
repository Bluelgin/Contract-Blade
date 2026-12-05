package com.maidweapon.port.client;

/** Authored cut, not an animation of the aperture width. Nanoseconds are render-clock only. */
final class BlackFoxRiftBeat {
    static final long TRACE_END = 65_000_000L;
    static final long SNAP_AT = 205_000_000L;
    static final long BLUR_END = 123_000_000L;
    static final long SPILL_SETTLES = 520_000_000L;

    record Frame(float trace, boolean torn, float impulse, float spill) {}

    static Frame at(long elapsed) {
        if (elapsed < 0) return new Frame(0, false, 0, 0);
        float trace = Math.clamp(elapsed / (float) TRACE_END, 0f, 1f);
        // No in-between aperture, even when a slow rendered frame lands after the cut.
        if (elapsed < SNAP_AT) return new Frame(trace, false, 0, 0);
        long post = elapsed - SNAP_AT;
        float decay = 1f - Math.clamp(post / (float) BLUR_END, 0f, 1f);
        float settling = 1f - Math.clamp(post / (float) SPILL_SETTLES, 0f, 1f);
        return new Frame(1, true, decay * decay, .24f + .76f * settling * settling);
    }

    private BlackFoxRiftBeat() {}
}
