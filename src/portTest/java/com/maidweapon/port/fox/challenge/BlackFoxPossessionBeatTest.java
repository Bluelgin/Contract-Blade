package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxPossessionBeatTest {
    @Test void sixSecondsAllowPreparationWithoutAnAttackOrAStallInTheFlow() {
        assertEquals(120,UNBOUND.length);
        assertEquals(60,FORCE-INTAKE);
        assertEquals(0,at(0).draw());
        assertTrue(at(INTAKE-4).draw()>.95f);
        assertEquals(0,at(INTAKE-.01f).intake());
        for(float t=INTAKE;t<FORCE;t+=.125f) assertTrue(at(t).intake()>=.72f);
        assertEquals(0,at(FORCE).intake());
        assertEquals(0,recoil(75,7));
        assertTrue(recoil(104,7)>.5f);
        assertEquals(0,recoil(END-1,7));
        assertFalse(UNBOUND.attacks());
        assertFalse(vulnerable(UNBOUND,END-1));
        assertTrue(next(true,0,6).impact>0);
    }
    @Test void openingPrecedesTheRisingFrontAndTheFrontNeverTeleportsToTheHost() {
        assertEquals(0,aperture(14));
        assertTrue(aperture(RISE-1)>.98);
        assertEquals(0,front(RISE));
        float previous=0;
        for(int tick=RISE+1;tick<=INTAKE;tick++){
            assertTrue(front(tick)>previous);
            previous=front(tick);
        }
        assertEquals(1,front(INTAKE));
        assertEquals(1,front(FORCE-1));
        assertEquals(0,aperture(FORCE+3));
    }
    @Test void onlyTheTailGetsPulledInAndTheMarkStaysAfterward() {
        assertEquals(1,at(FORCE-5).reach());
        float previous=1;
        for(int t=FORCE-4;t<=FORCE;t++) {
            assertTrue(at(t).reach()<previous);
            previous=at(t).reach();
        }
        assertTrue(previous<.01);
        assertEquals(0,at(FORCE+2).charge());
        assertEquals(1,at(END-1).charge());
    }
    @Test void alwaysAtCenterWithOnlyVerticalMotionUntilTheReachableHover() {
        var center=new Vec3(-7,.10,12);
        assertEquals(center,position(center,0));
        assertTrue(position(center,12).y<position(center,24).y);
        for(int t=0;t<=END;t++) assertEquals(0,position(center,t).subtract(center).horizontalDistanceSqr());
        assertEquals(center.y+HOVER,position(center,END-1).y,1e-6);
    }
    @Test void theCollapsedHalfUsesTheOriginalImpactAndFade() {
        assertTrue(BlackFoxCollapseBeat.at(MAW,MAW.impact-10).brace()>.85);
        assertEquals(0,BlackFoxCollapseBeat.at(MAW,MAW.impact-.1f).cut());
        assertEquals(1,BlackFoxCollapseBeat.at(MAW,MAW.impact).cut());
        assertEquals(0,BlackFoxCollapseBeat.at(FOLD,FOLD.impact).cut());
        assertTrue(MAW.hits(0,MAW_SEAM));
        assertFalse(MAW.hits(0,MAW_SEAM-.1));
    }
}
