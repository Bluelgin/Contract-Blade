package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxSkyBeatTest {
    @Test void theSkyOpensWithThePhaseAndReturnsAfterRelease() {
        assertTrue(BlackFoxSkyBeat.at(IDLE,1,false).open()<.3);
        assertEquals(1,BlackFoxSkyBeat.at(UNBOUND,UNBOUND.length-1,true).open());
        assertEquals(1,BlackFoxSkyBeat.at(FOLD,20,true).open());
        assertTrue(BlackFoxSkyBeat.at(RELEASE,85,true).open()<.3);
    }
    @Test void noInkWakeBeforeImpactAndItDoesNotPersist() {
        assertTrue(BlackFoxSkyBeat.at(MAW,MAW.impact-2,true).press()>.65);
        assertEquals(0,BlackFoxSkyBeat.at(MAW,MAW.impact-2,true).inkWake());
        assertTrue(BlackFoxSkyBeat.at(MAW,MAW.impact+6,true).inkWake()>.9);
        assertEquals(0,BlackFoxSkyBeat.at(MAW,MAW.impact+48,true).inkWake());
    }
}
