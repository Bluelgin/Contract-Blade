package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxImpactPoseTest {
    @Test void traceToHeldDrawingThenASingleCut() {
        assertSame(BlackFoxImpactPose.NONE,BlackFoxImpactPose.at(MAW,MAW.impact-24));
        var held=BlackFoxImpactPose.at(MAW,MAW.impact-6);
        assertSame(held,BlackFoxImpactPose.at(MAW,MAW.impact-.1f));
        var cut=BlackFoxImpactPose.at(MAW,MAW.impact);
        assertTrue(cut.forward()-held.forward()>6);
        assertTrue(cut.width()-held.width()>10);
        assertEquals(.78f,cut.contrast());
        assertTrue(BlackFoxImpactPose.at(MAW,MAW.impact+3).contrast()<cut.contrast());
    }
    @Test void noContrastAfterRecoveryOrOutsideTheSignatureMove() {
        assertTrue(BlackFoxImpactPose.at(MAW,MAW.impact+11).echo()>.45);
        assertEquals(0,BlackFoxImpactPose.at(MAW,MAW.impact+11).contrast());
        assertSame(BlackFoxImpactPose.NONE,BlackFoxImpactPose.at(MAW,MAW.impact+31));
        assertSame(BlackFoxImpactPose.NONE,BlackFoxImpactPose.at(FOLD,FOLD.impact));
    }
}
