package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.FORCE;

class BlackFoxMindBeatTest {
    @Test void theMarkIsInTheHostAndDimsWhenSheTakesControl() {
        assertEquals(0,BlackFoxMindBeat.at(IDLE,53,false).mark());
        assertTrue(BlackFoxMindBeat.at(UNBOUND,32,true).mark()>0);
        assertEquals(0,BlackFoxMindBeat.at(UNBOUND,60,true).mark());
        assertTrue(BlackFoxMindBeat.at(UNBOUND,FORCE,true).mark()>.5f);
        assertEquals(BlackFoxMindBeat.at(IDLE,0,true),BlackFoxMindBeat.at(UNBOUND,105,true));
        assertTrue(BlackFoxMindBeat.at(MAW,MAW.impact+19,true).mark()<.4f);
    }
    @Test void theHostIsCleanBeforeTheSpaceReturns() {
        var dim=BlackFoxMindBeat.at(RELEASE,13,true);
        assertEquals(0,dim.mark());
        assertEquals(1,dim.world());
        var end=BlackFoxMindBeat.at(RELEASE,67,true);
        assertEquals(0,end.world());
        assertEquals(1,end.restored());
        assertEquals(0,BlackFoxMindBeat.at(RELEASE,15,false).world());
    }
}
