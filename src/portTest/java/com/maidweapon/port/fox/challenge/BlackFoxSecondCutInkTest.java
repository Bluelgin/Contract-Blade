package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Inspect emitted vertices, not a second set of intended coordinates or a client-only screenshot fixture. */
class BlackFoxSecondCutInkTest {
    private record V(double x, double y, double z, int rgb) { }
    private static final class Frame {
        final List<V> points = new ArrayList<>();
        final BlackFoxSecondCutInk ink;
        Frame(double yaw) {
            ink = new BlackFoxSecondCutInk((x,y,z,argb) -> points.add(new V(
                    localX(x+3.3,z+7,yaw),y+2.5,localZ(x+3.3,z+7,yaw),argb & 0xffffff)),
                    -3.3,-2.5,-7,yaw);
        }
        List<V> surface(int color) {
            return points.stream().filter(v -> v.rgb==color && Math.abs(v.y-.049)<1e-5).toList();
        }
        boolean hasKnot() {
            return points.stream().anyMatch(v -> v.rgb==0xff9953 && Math.abs(v.y-KNOT_Y)<.55
                    && Math.abs(v.z-KNOT_Z)<.41 && Math.abs(v.x)<.62);
        }
    }
    @Test void shadowLaneIsFixedBeforeDuringAndAfterTheWristCut() {
        for (double yaw : new double[]{0,.44,-1.25,Math.PI/2,Math.PI}) {
            for (double t : new double[]{0,DUET.impact-1,DUET.impact,DUET_SECOND-1,DUET_SECOND}) {
                Frame f = new Frame(yaw);
                f.ink.duet(t);
                var field = f.surface(0x090819);
                assertEquals(6, field.size());
                for (V v : field) {
                    assertEquals(DUET_HALF,Math.abs(v.x),1e-5);
                    assertTrue(Math.abs(v.z)<1e-5 || Math.abs(v.z-DUET_LENGTH)<1e-5);
                }
                assertTrue(field.stream().anyMatch(v -> Math.abs(v.z-DUET_LENGTH)<1e-5));
                assertTrue(field.stream().anyMatch(v -> Math.abs(v.z)<1e-5));
            }
        }
    }
    @Test void hingeCleavesOnlyTheTwoPanelsAndNeverDrawsAPhantomTarget() {
        for (double yaw : new double[]{0,-Math.PI/2,Math.PI/2,Math.PI}) {
            for (double t : new double[]{0,DIVERT_TURN-.1,DIVERT_TURN,DIVERT_TURN+18,DIVERT.impact-1,DIVERT.impact}) {
                Frame frame = new Frame(yaw);
                frame.ink.divert(DIVERT,t,true,0,t);
                List<V> field = frame.surface(0x38255f);
                assertEquals(12,field.size());
                double gap = t<DIVERT_TURN ? 0 : LANE_HALF;
                assertEquals(gap,field.stream().mapToDouble(v -> Math.abs(v.x)).min().orElseThrow(),1e-5);
                assertEquals(ARENA_EDGE,field.stream().mapToDouble(v -> Math.abs(v.x)).max().orElseThrow(),1e-5);
                assertEquals(MAW_SEAM,field.stream().mapToDouble(V::z).min().orElseThrow(),1e-5);
                assertEquals(ARENA_EDGE,field.stream().mapToDouble(V::z).max().orElseThrow(),1e-5);
                for (int i=0;i<field.size();i+=3) {
                    V a=field.get(i), b=field.get(i+1), c=field.get(i+2);
                    assertTrue(a.x*b.x>=-1e-5 && b.x*c.x>=-1e-5 && c.x*a.x>=-1e-5);
                }
                assertEquals(t>=DIVERT_TURN && t<DIVERT.impact,frame.hasKnot());
                Frame missing = new Frame(yaw);
                missing.ink.divert(DIVERT,t,false,0,t);
                assertFalse(missing.hasKnot());
                assertEquals(field,missing.surface(0x38255f));
            }
        }
    }
    @Test void openingCancelsTheWarningAndTheKnotIsGoneFromTheFirstFrame() {
        for (double t : new double[]{0,4.5,13,22,60}) {
            Frame frame = new Frame(0);
            frame.ink.divert(OPEN,t,false,0,t);
            assertTrue(frame.surface(0x38255f).isEmpty());
            assertFalse(frame.hasKnot());
            assertEquals(t>=20,frame.points.isEmpty());
        }
    }
    @Test void scarMatchesServerWindowAndRescueClearsTheCentre() {
        for (int age=0;age<BREACH.length;age++) {
            Frame f = new Frame(0);
            f.ink.breach(age);
            assertEquals(age>=MARK_START && age<MARK_END,!f.points.isEmpty());
        }
        Frame rescue = new Frame(0);
        rescue.ink.rescue(BlackFoxVoidBeat.RESCUE);
        assertTrue(rescue.points.stream().noneMatch(v -> Math.abs(v.x)<1.2));
        Frame end = new Frame(0);
        end.ink.rescue(BlackFoxVoidBeat.RESCUE+4);
        assertTrue(end.points.isEmpty());
    }
    @Test void allEmittedTrianglesRemainFiniteAndBoundedEvenAtContact() {
        for (double t=0;t<=DIVERT.length;t+=.5) {
            int[] count = {0};
            var ink = new BlackFoxSecondCutInk((x,y,z,argb) -> {
                assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
                count[0]++;
            },0,-KNOT_Y,-KNOT_Z,0);
            ink.divert(DIVERT,t,true,0,t);
            ink.feed(DIVERT,t,t);
            assertEquals(0,count[0]%3);
            assertTrue(count[0] <= 3300);
        }
    }
}
