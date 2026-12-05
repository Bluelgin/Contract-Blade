package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;

class BlackFoxDomainBeatTest {
    @Test void theInnerWorldDissolvesInLateWithoutATravelingFront() {
        var start=BlackFoxDomainBeat.at(UNBOUND,0,true);
        var intake=BlackFoxDomainBeat.at(UNBOUND,INTAKE+12,true);
        var finish=BlackFoxDomainBeat.at(UNBOUND,FORCE,true);
        assertEquals(start.reach(),finish.reach());
        assertEquals(0,intake.fill());
        assertEquals(0,intake.strike());
        assertTrue(finish.fill()>.1f && finish.fill()<.9f);
        assertEquals(1,BlackFoxDomainBeat.at(UNBOUND,END-1,true).settled());
        assertEquals(1,BlackFoxDomainBeat.at(MAW,2,true).settled());
        assertEquals(0,BlackFoxDomainBeat.at(RELEASE,60,true).fill());
    }
}
