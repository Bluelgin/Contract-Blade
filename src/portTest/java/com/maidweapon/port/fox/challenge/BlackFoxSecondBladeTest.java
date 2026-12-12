package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxSecondBlade.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BlackFoxSecondBladeTest {
    @Test void twoAndOnlyTwoImpactsUseDifferentLockedShapes() {
        assertEquals(DUET,move(false,false,0,3.25));
        assertNotEquals(DUET,move(false,false,0,7));
        int beats=0;
        for (int age=-1;age<=DUET.length;age++) {
            if (strike(DUET,age)) beats++;
            assertEquals(age==14 || age==30,hits(DUET,age,0,2.5));
            assertEquals(age==14,hits(DUET,age,1.7,2.5));
            assertEquals(age==30,hits(DUET,age,0,7.9));
            assertFalse(hits(DUET,age,0,-1));
        }
        assertEquals(2,beats);
        assertFalse(hits(DUET,14,0,DUET_RANGE+.001));
        assertTrue(hits(DUET,30,DUET_HALF,DUET_LENGTH));
        assertFalse(hits(DUET,30,DUET_HALF+.001,DUET_LENGTH));
        assertFalse(vulnerable(DUET,DUET_SECOND-1));
        assertTrue(vulnerable(DUET,DUET_SECOND+4));
    }

    @Test void redirectedHalfCourtRetainsItsRunoutAndAlwaysProtectsThePaintedLane() {
        assertEquals(DIVERT,move(true,false,0,3));
        assertTrue(LANE_HALF*2>=3);
        for (double x=-24;x<=24;x+=.25) for (double z=-24;z<=24;z+=.25) {
            assertEquals(MAW.hits(x,z) && Math.abs(x)>LANE_HALF,hits(DIVERT,DIVERT.impact,x,z));
            assertFalse(hits(DIVERT,DIVERT.impact-1,x,z));
            assertFalse(hits(DIVERT,DIVERT.impact+1,x,z));
        }
        assertFalse(hits(DIVERT,78,-1.8,2));
        assertTrue(hits(DIVERT,78,-1.81,2));
        assertFalse(hits(DIVERT,78,1.8,10));
        assertTrue(hits(DIVERT,78,1.81,10));
    }

    @Test void bothRewardsAreOptionalAndNeverCreateAnAttack() {
        int knot=0,mark=0;
        for (int t=-1;t<=120;t++) {
            if (knotWindow(t)) knot++;
            if (markWindow(t)) mark++;
            assertFalse(strike(BREACH,t)); assertFalse(strike(OPEN,t));
            assertFalse(strike(RELEASE,t)); assertFalse(strike(DEVOUR,t));
        }
        assertEquals(60,knot); assertEquals(36,mark);
        assertFalse(knotWindow(17)); assertTrue(knotWindow(18)); assertTrue(knotWindow(77)); assertFalse(knotWindow(78));
        assertFalse(markWindow(5)); assertTrue(markWindow(6)); assertTrue(markWindow(41)); assertFalse(markWindow(42));
        assertTrue(vulnerable(OPEN,0) && vulnerable(BREACH,0));
        assertTrue(OPEN_DAMAGE>1 && MARK_DAMAGE>1);
        assertTrue(OPEN.length>=60);
    }

    @Test void localAnchorsSurviveRotationAndDistantPrivateCells() {
        Vec3 center=new Vec3(12647232.5,64.02,-10749372.5);
        for (double yaw:new double[]{0,Math.PI/2,Math.PI,1.72,-2.9}) {
            var knot=local(knotCenter(center,yaw).subtract(center),yaw);
            var scar=local(markCenter(center,yaw).subtract(center),yaw);
            assertEquals(0,knot.x,1e-7); assertEquals(KNOT_Y,knot.y,1e-7); assertEquals(KNOT_Z,knot.z,1e-7);
            assertEquals(0,scar.x,1e-7); assertEquals(MARK_Y,scar.y,1e-7); assertEquals(MARK_Z,scar.z,1e-7);
        }
    }

    @Test void scarNeedsAForwardHitThroughTheVisiblePatchNotAnotherActor() {
        var front=new Vec3(0,1.62,4.2);
        var mark=new Vec3(0,MARK_Y,MARK_Z);
        assertTrue(aligned(front,mark.subtract(front),3));
        assertFalse(aligned(front,mark.subtract(front),2));
        assertFalse(aligned(front,mark.add(.51,0,0).subtract(front),3));
        assertFalse(aligned(front,mark.add(0,.40,0).subtract(front),3));
        assertFalse(aligned(front,Vec3.ZERO,4));
        assertFalse(aligned(front,front.subtract(mark),3));
        assertFalse(aligned(new Vec3(0,1,-3),new Vec3(0,0,1),6));
        assertTrue(aligned(new Vec3(.2,1.2,2.45),new Vec3(0,0,-1.5),4));
    }

    @Test void lungeStopsBeforeEitherPlayerButInkStillTravelsToTheEnd() {
        assertEquals(4.75,capTravel(15,0,new Vec3(0,1,8)),1e-6);
        assertEquals(0,capTravel(15,0,new Vec3(.3,0,2)),1e-6);
        assertEquals(3,capTravel(15,3,new Vec3(0,0,4)),1e-6);
        assertEquals(15,capTravel(15,2,new Vec3(4.5,0,3)),1e-6);
        assertEquals(15,capTravel(15,2,new Vec3(0,0,-4)),1e-6);
        assertTrue(hits(HUNT,HUNT.impact,0,HUNT_LENGTH));
    }
}
