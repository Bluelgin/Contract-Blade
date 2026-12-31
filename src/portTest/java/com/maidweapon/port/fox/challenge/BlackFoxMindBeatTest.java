package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxMindBeatTest {
    @Test void theMarkFormsOnlyAfterIntakeThenDimsAfterMaw() {
        assertEquals(0,BlackFoxMindBeat.at(IDLE,53,false).mark());
        assertEquals(0,BlackFoxMindBeat.at(UNBOUND,29,true).mark());
        assertEquals(0,BlackFoxMindBeat.at(UNBOUND,BlackFoxPossessionBeat.FORCE,true).mark());
        assertTrue(BlackFoxMindBeat.at(UNBOUND,BlackFoxPossessionBeat.END-7,true).mark()>.7);
        assertEquals(BlackFoxMindBeat.at(IDLE,0,true),BlackFoxMindBeat.at(UNBOUND,UNBOUND.length-1,true));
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
