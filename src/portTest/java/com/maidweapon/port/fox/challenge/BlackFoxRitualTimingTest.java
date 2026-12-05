package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

class BlackFoxRitualTimingTest {
    @Test void distanceIsBoundedAndTheInnerBandDoesNotAdmitBystandersInPreview() {
        assertFalse(inside(Double.POSITIVE_INFINITY, OUTER));
        assertFalse(inside(Double.NaN, OUTER));
        assertFalse(inside(-1, OUTER));
        assertTrue(inside(INNER * INNER, INNER));
        assertFalse(inside(INNER * INNER + .001, INNER));
        assertTrue(inside(OUTER * OUTER, OUTER));
        assertFalse(inside(OUTER * OUTER, INNER));
    }

    @Test void matteIsFullyOpaqueBeforeTheCrackAndTransfer() {
        assertEquals(0f, ink(-1));
        assertEquals(1f, ink(SWALLOW_TICKS));
        assertEquals(1f, ink(CUT));
        assertTrue(CUT > SWALLOW_TICKS);
        assertTrue(TRANSFER > CUT);
        for (int tick=0;tick<TRANSFER;tick++) assertTrue(ink(tick+1)>=ink(tick));
    }

    @Test void returnJournalSerializesTheExactPreTrialLocation() {
        var route=new BlackFoxReturnPoint(Level.OVERWORLD,20.2,80,-40.9,134f,8f,FoxChallengeArena.origin(3));
        assertEquals(route,BlackFoxReturnPoint.load(route.save()));
        var malformed=route.save(); malformed.putString("dimension","maid_weapon:fox_challenge");
        assertThrows(IllegalArgumentException.class,()->BlackFoxReturnPoint.load(malformed));
    }
}
