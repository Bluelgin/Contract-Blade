package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxImpactRigTest {
    private static BlackFoxImpactRig at(float time) { return BlackFoxImpactRig.at(MAW,MAW.impact+time); }

    @Test void tailAppearsBeforeMuzzleAndEyes() {
        assertFalse(at(-25).visible());
        assertTrue(at(-20).tail().opacity()>0);
        assertEquals(0,at(-20).head().opacity());
        assertEquals(0,at(-9).eye());
        assertEquals(1,at(-5).eye());
    }
    @Test void theHeadLeapsWithoutDraggingTheWholeDrawingOnTheSameTick() {
        var still=at(-1);
        var struck=at(0);
        assertTrue(struck.head().forward()-still.head().forward()>6);
        assertTrue(struck.head().width()-still.head().width()<6);
        assertEquals(still.ears().forward(),struck.ears().forward());
        assertEquals(still.tail().forward(),struck.tail().forward());
        assertTrue(at(8).ears().forward()>at(8).tail().forward());
        assertTrue(at(18).tail().forward()>at(8).tail().forward());
    }
    @Test void theFaceLeavesStillConnectedInkAndThenEverythingEnds() {
        assertEquals(0,at(31).head().opacity());
        assertTrue(at(31).tail().opacity()>0);
        assertFalse(at(43).visible());
        assertFalse(BlackFoxImpactRig.at(FOLD,FOLD.impact).visible());
    }
    @Test void gatheringFallsQuietBeforeTheCutAndTheDryWakeOutlastsTheFace() {
        var gather=BlackFoxImpactRig.brush(MAW,MAW.impact-14);
        assertTrue(gather.gather()>.9f);
        assertEquals(0,gather.snap());
        assertEquals(0,gather.wake());
        var still=BlackFoxImpactRig.brush(MAW,MAW.impact-1);
        assertEquals(0,still.gather()+still.snap()+still.wake());
        var cut=BlackFoxImpactRig.brush(MAW,MAW.impact);
        assertEquals(1,cut.snap());
        assertEquals(0,cut.wake());
        assertTrue(BlackFoxImpactRig.brush(MAW,MAW.impact+32).wake()>.5f);
        assertEquals(0,BlackFoxImpactRig.brush(MAW,MAW.impact+43).wake());
        assertEquals(0,BlackFoxImpactRig.brush(FOLD,FOLD.impact).snap());
    }
}
