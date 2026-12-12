package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxVoidBeat.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BlackFoxGrowthInkTest {
    private record Point(float x, float y, float z, int color) {
        double radius() { return Math.hypot(x,z); }
    }
    private static List<Point> sample(double t, long seed) {
        List<Point> points = new ArrayList<>();
        var pen = new BlackFoxSecondCutInk((x,y,z,c) -> points.add(new Point(x,y+2,z+9,c)),0,-2,-9,0);
        new BlackFoxGrowthInk(pen,seed).draw(t,t+180);
        return points;
    }
    @Test void theMantleDoesNotBlinkOutWhenThePhaseChanges() {
        List<Point> expected = new ArrayList<>();
        var pen = new BlackFoxSecondCutInk((x,y,z,c) -> expected.add(new Point(x,y+2,z+9,c)),0,-2,-9,0);
        pen.feed(BlackFoxShadowPattern.IDLE,0,180);
        assertFalse(expected.isEmpty());
        assertEquals(expected,sample(0,39));
        assertEquals(sample(15,62),sample(15,62));
        assertNotEquals(sample(15,63),sample(15,62));
    }
    @Test void theShellTightensBeforeOneLowWaveAtPlant() {
        assertEquals(0,BlackFoxGrowthInk.pressure(LOWER));
        assertEquals(1,BlackFoxGrowthInk.pressure(LAND-2));
        assertEquals(0,BlackFoxGrowthInk.pressure(LAND+2));
        assertTrue(sample(ROOT+5,22).stream().anyMatch(p -> p.y>3.2 && p.radius()>3));
        assertTrue(sample(LAND-1,22).stream().allMatch(p -> p.y<.25 && p.radius()<2.6));
        assertTrue(sample(LAND,22).stream().allMatch(p -> p.radius()<3.4));
        var wave=sample(LAND+6,22);
        assertTrue(wave.stream().anyMatch(p -> p.radius()>9));
        assertTrue(wave.stream().filter(p -> p.radius()>6).allMatch(p -> p.y<1.2));
        assertTrue(sample(-1,22).isEmpty());
        assertTrue(sample(END,22).isEmpty());
    }
    @Test void finiteAndBoundedIncludingAViewerStandingInsideTheTransition() {
        for (double t=0;t<=END;t+=.25) {
            int[] total={0};
            var pen = new BlackFoxSecondCutInk((x,y,z,c) -> {
                assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
                assertTrue(Math.abs(x)<17 && Math.abs(z)<17 && Math.abs(y)<8);
                total[0]++;
            },0,-1.62,0,.736);
            new BlackFoxGrowthInk(pen,48).draw(t,t+80);
            assertEquals(0,total[0]%3);
            assertTrue(total[0]<=3300,()->"Growth vertices: "+total[0]);
        }
    }
}
