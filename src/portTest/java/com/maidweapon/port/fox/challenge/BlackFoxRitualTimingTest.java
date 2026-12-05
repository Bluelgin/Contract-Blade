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
        assertTrue(inside(SATURATE * SATURATE, SATURATE));
        assertFalse(inside(SATURATE * SATURATE + .001, SATURATE));
        assertTrue(inside(OUTER * OUTER, OUTER));
        assertFalse(inside(OUTER * OUTER, SATURATE));
    }

    @Test void aRiftUsesSweptFeetInThreeDimensionsAndNeverDistanceAlone() {
        var gate=new BlackFoxWorldRift(new BlockPos(16,101,19),net.minecraft.core.Direction.SOUTH);
        var front=gate.base().add(0,0,.45);
        var back=gate.base().add(0,0,-.45);
        assertTrue(gate.crossed(front,back));
        assertFalse(gate.crossed(front,front));
        assertFalse(gate.crossed(back,front));
        assertFalse(gate.crossed(front.add(.85,0,0),back.add(.85,0,0)));
        assertFalse(gate.crossed(front.add(0,1.2,0),back.add(0,1.2,0)));
        assertFalse(gate.crossed(front.add(0,0,3),back));
        assertTrue(gate.staysBeyond(back));
        assertFalse(gate.staysBeyond(front));
        assertEquals(100,coverage(SATURATE));
        assertEquals(0,coverage(OUTER));
        assertTrue(coverage(4)>coverage(6));
    }

    @Test void enteringEarlyNeverBanksACrossingAfterTheNinetiethTick() {
        assertEquals(-1,ritualAge(100,null));
        assertEquals(0,ritualAge(100,100L));
        assertFalse(admitsCrossing(ritualAge(189,100L),true));
        assertFalse(admitsCrossing(ritualAge(190,100L),false));
        assertTrue(admitsCrossing(ritualAge(190,100L),true));
        assertEquals(STABLE_TICKS,ritualAge(12000,100L));
        assertEquals(-1,ritualAge(12001,null));
    }

    @Test void matteIsFullyOpaqueBeforeTheTransfer() {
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
