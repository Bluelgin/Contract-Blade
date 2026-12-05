package com.maidweapon.port.client;

import static com.maidweapon.port.client.BlackFoxRiftBeat.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BlackFoxRiftBeatTest {
    @Test void gathersForOnePointThreeThenHoldsTheScratchUntilTheCut() {
        assertEquals(0f,at(-1).trace());
        assertEquals(.5f,at(GATHER/2).gather());
        assertEquals(0f,at(GATHER-1).trace());
        assertEquals(.5f,at((GATHER+TRACE_END)/2).trace());
        assertEquals(1f,at(TRACE_END).trace());
        assertFalse(at(TRACE_END).torn());
        assertFalse(at(SNAP_AT-1).torn());
    }

    @Test void theSameAnchorRestartsOnANewServerClock() {
        assertTrue(restarted(0,90));
        assertTrue(restarted(3,21));
        assertFalse(restarted(90,90));
        assertFalse(restarted(43,40));
        assertFalse(restarted(-1,32));
    }

    @Test void theCutStartsAtHalfWidthThenTheLipContinuesTearing() {
        assertEquals(.50f,at(SNAP_AT).aperture());
        assertEquals(1f,at(SNAP_AT).impulse());
        assertEquals(.75f,at((SNAP_AT+FULL_WIDTH)/2).aperture());
        assertEquals(1f,at(FULL_WIDTH).aperture());
        assertEquals(0f,at(FULL_WIDTH).impulse());
        assertTrue(at(FULL_WIDTH).spill()>at(STABLE).spill());
        assertEquals(.24f,at(STABLE).spill());
        assertEquals(1f,at(STABLE+40_000_000_000L).aperture());
    }
}
