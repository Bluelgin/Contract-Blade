package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxShadowPatternTest {
    @Test void oneSharedHalfLeavesContinuousRunout() {
        for(double[] direction:new double[][]{{0,1},{0,-1},{1,0},{-1,0}}) {
            double yaw=mawYaw(direction[0],direction[1]);
            assertTrue(MAW.hits(localX(21*direction[0],21*direction[1],yaw),localZ(21*direction[0],21*direction[1],yaw)));
            assertFalse(MAW.hits(localX(-21*direction[0],-21*direction[1],yaw),localZ(-21*direction[0],-21*direction[1],yaw)));
            assertFalse(MAW.hits(0,0));
            assertFalse(MAW.hits(25,3));
            assertFalse(MAW.hits(0,24));
        }
    }
    @Test void eachSmallTellUsesItsVisibleOutline() {
        assertTrue(SWEEP.hits(0,8));
        assertFalse(SWEEP.hits(0,8.01));
        assertFalse(SWEEP.hits(0,-2));
        assertFalse(SWEEP.hits(7,1));
        assertTrue(SNARE.hits(3,2));
        assertFalse(SNARE.hits(3,3));
    }
    @Test void rushAndFoldHaveDistinctSideDodges() {
        assertTrue(HUNT.hits(0,12)); assertFalse(HUNT.hits(2.6,12)); assertFalse(HUNT.hits(0,-2));
        assertTrue(FOLD.hits(8,3)); assertTrue(FOLD.hits(-8,-12));
        assertFalse(FOLD.hits(0,3)); assertFalse(FOLD.hits(15,12));
    }
    @Test void attackHasWindupAndRecoveryAndNoMandatoryParry() {
        assertEquals(SWEEP,next(false,0,5));
        assertEquals(SNARE,next(false,1,5));
        assertEquals(HUNT,next(false,0,15));
        assertEquals(MAW,next(true,0,5));
        assertEquals(FOLD,next(true,1,5));
        for(var attack:new BlackFoxShadowPattern[]{SWEEP,SNARE,MAW,HUNT,FOLD}) {
            assertTrue(attack.impact>=24);
            assertTrue(attack.length-attack.impact>=24);
            assertFalse(vulnerable(attack,attack.impact));
            assertTrue(vulnerable(attack,attack.impact+4));
        }
        assertFalse(TETHER.hits(0,0));
        assertFalse(RELEASE.hits(0,0));
    }
}
