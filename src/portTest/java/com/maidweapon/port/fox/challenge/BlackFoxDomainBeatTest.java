package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;

class BlackFoxDomainBeatTest {
    @Test void theSeepHoldsUntilReentryAndStaysForCombat() {
        var a=BlackFoxDomainBeat.at(UNBOUND,0,true);
        var hold=BlackFoxDomainBeat.at(UNBOUND,35,true);
        assertTrue(a.reach()<0 && hold.reach()>0);
        assertEquals(0,hold.strike());
        assertTrue(BlackFoxDomainBeat.at(UNBOUND,FORCE,true).strike()>.9f);
        assertTrue(BlackFoxDomainBeat.at(UNBOUND,84,true).reach()>60);
        assertEquals(1,BlackFoxDomainBeat.at(UNBOUND,UNBOUND.length-1,true).settled());
        assertEquals(1,BlackFoxDomainBeat.at(MAW,2,true).settled());
        assertEquals(0,BlackFoxDomainBeat.at(RELEASE,60,true).fill());
    }
}
