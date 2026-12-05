package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxVoidBeat.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.DEVOUR;

class BlackFoxVoidBeatTest {
    @Test void theFoxApproachesFromBelowAndBitesAtTheHostThenLands() {
        assertTrue(approach(0)<-24 && rise(0)<-4);
        assertTrue(rise(ARRIVE)>0);
        assertEquals(0,host(SWALLOW+3));
        assertEquals(1,jaw(SWALLOW-3));
        assertEquals(-2.92,approach(SWALLOW),.001);
        assertEquals(0,rise(SWALLOW),.001);
        assertEquals(0,approach(END),.001);
        assertFalse(DEVOUR.attacks());
    }
    @Test void rescueCrossfadesTheFoxAndSurvivorWithoutAFourthHealthPool() {
        assertEquals(0,rescued(0));
        assertEquals(1,release(0));
        assertEquals(0,release(RESCUE+2));
        assertEquals(1,rescued(30));
        assertEquals(96,health(400),.001);
    }
}
