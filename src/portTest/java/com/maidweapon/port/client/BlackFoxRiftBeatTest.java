package com.maidweapon.port.client;

import static com.maidweapon.port.client.BlackFoxRiftBeat.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BlackFoxRiftBeatTest {
    @Test void lineTracesThenHoldsBeforeOneBinaryOpening() {
        assertEquals(0f, at(-1).trace());
        assertEquals(.5f, at(TRACE_END / 2).trace());
        assertEquals(1f, at(TRACE_END).trace());
        assertFalse(at(TRACE_END).torn());
        assertFalse(at(SNAP_AT - 1).torn());
        assertTrue(at(SNAP_AT).torn());
        assertEquals(1f, at(SNAP_AT).impulse());
    }

    @Test void aDroppedFrameDoesNotInventAnIntermediateOpeningOrExtendTheBlur() {
        long missed = SNAP_AT + BLUR_END + 37_000_000L;
        assertTrue(at(missed).torn());
        assertEquals(0f, at(missed).impulse());
        assertTrue(at(missed).spill() > at(SNAP_AT + SPILL_SETTLES).spill());
        assertEquals(.24f, at(SNAP_AT + SPILL_SETTLES).spill());
        assertTrue(at(SNAP_AT + 60_000_000_000L).torn());
    }
}
