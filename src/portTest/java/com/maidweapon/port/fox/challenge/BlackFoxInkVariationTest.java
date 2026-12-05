package com.maidweapon.port.fox.challenge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.*;

class BlackFoxInkVariationTest {
    @Test void sameCellAndCastIsStableButNeighborAndNextCastDiffer() {
        long origin=cell(0,0);
        long id=cast(origin,152);
        assertEquals(id,cast(cell(0,0),152));
        assertNotEquals(id,cast(origin,153));
        assertNotEquals(id,cast(cell(256,0),152));
        assertNotEquals(cell(-256,0),cell(0,-256));
        for(int i=-10;i<24;i++) assertTrue(grain(id,i)>=0&&grain(id,i)<1);
    }
    @Test void tideHasNoGeometryDiscontinuityAcrossGrainKnots() {
        long seed=cast(cell(0,-768),5300);
        for(int i=-9;i<9;i++){
            assertEquals(grain(seed,i),tide(seed,i),1e-12);
            assertEquals(tide(seed,i-.00001),tide(seed,i+.00001),1e-8);
        }
    }
}
