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

    @Test void allThreeCutsJumpWithoutTweeningAndChargeBetweenBeats() {
        assertEquals(.29f,at(SNAP_AT).aperture());
        assertEquals(.29f,at(SECOND-1).aperture());
        assertEquals(.61f,at(SECOND).aperture());
        assertEquals(.61f,at(THIRD-1).aperture());
        assertEquals(1f,at(THIRD).aperture());
        assertEquals(3,at(THIRD+200_000_000L).burst());
        assertTrue(at(SECOND-1).suction()>.99f);
        assertEquals(0f,at(SECOND).suction());
        assertEquals(0f,at(STABLE).impulse());
        assertEquals(.24f,at(STABLE).spill());
    }

    @Test void shakeAndAccessibilityAreCapped() {
        for(long hit:new long[]{SNAP_AT,SECOND,THIRD}) {
            assertTrue(at(hit).shake()>0);
            assertEquals(0f,at(hit+SHAKE_END).shake());
            assertEquals(0f,tremor(hit,1,0,false));
            for(long n=hit;n<hit+SHAKE_END;n+=1_000_000L) {
                assertTrue(Math.abs(tremor(n,at(n).shake(),1,false))<=.022f);
                assertTrue(Math.abs(tremor(n,at(n).shake(),1,true))<=.013f);
            }
        }
    }
}
