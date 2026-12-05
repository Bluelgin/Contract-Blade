package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxDomainBeatTest {
    private static BlackFoxDomainBeat at(float t) { return BlackFoxDomainBeat.at(UNBOUND,t,true); }

    @Test void spillStartsAtFeetHoldsAndThenClearsTheArena() {
        assertTrue(at(0).reach()<0);
        assertTrue(at(14).pull()>.9);
        assertTrue(at(8).reach()<at(21).reach());
        assertEquals(at(25).reach(),at(29.9f).reach());
        assertEquals(0,at(29.9f).strike());
        assertEquals(1,at(30).strike());
        assertTrue(at(48).reach()>60);
        assertEquals(0,at(58).strike());
    }
    @Test void clawHitsBeforeTheFaceAndTheWorldRemainsSwallowed() {
        assertTrue(at(30).claw()>at(29.9f).claw());
        assertEquals(0,at(38).face());
        assertTrue(at(48).face()>0);
        assertEquals(0,at(48).eye());
        assertEquals(1,at(58).eye());
        assertEquals(1,at(58).settled());
        assertEquals(1,BlackFoxDomainBeat.at(MAW,1,true).settled());
        assertEquals(0,BlackFoxDomainBeat.at(IDLE,1,false).fill());
        assertEquals(0,BlackFoxDomainBeat.at(RELEASE,60,true).fill());
        assertFalse(UNBOUND.attacks());
    }
    @Test void recoilFollowsArrivalAndEndsWithoutJumpingView() {
        assertEquals(0,BlackFoxDomainBeat.recoil(30,3));
        assertTrue(BlackFoxDomainBeat.recoil(34,3)>.6);
        assertEquals(0,BlackFoxDomainBeat.recoil(34,32));
        assertTrue(BlackFoxDomainBeat.recoil(39,32)>.1);
        assertEquals(0,BlackFoxDomainBeat.recoil(48,32));
    }
}
