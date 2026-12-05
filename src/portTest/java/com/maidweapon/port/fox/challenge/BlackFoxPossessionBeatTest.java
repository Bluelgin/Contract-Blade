package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxPossessionBeatTest {
    @Test void thePullOverlapsTheIntakeWithoutAnOutwardReversalOrSilence() {
        assertTrue(at(32).draw()>.6f);
        assertTrue(at(45).draw()>.9f && at(45).intake()>.3f);
        assertTrue(at(56).intake()>.9f);
        float held=0;
        for(int i=0;i<=END;i++){
            assertTrue(at(i).charge()+.0001>=held);
            held=at(i).charge();
        }
        assertEquals(0,recoil(45,7));
        assertTrue(recoil(57,7)>.5f);
        assertEquals(0,recoil(79,7));
        assertFalse(UNBOUND.attacks());
    }
    @Test void aPacketOnlyMovesInwardAndItsTailDrainsAtTheMouth() {
        var first=packet(36,30,20);
        var faster=packet(46,30,20);
        var touch=packet(50,30,20);
        var drain=packet(54,30,20);
        assertTrue(first.head()>first.tail());
        assertTrue(faster.head()>first.head());
        assertEquals(1,touch.head());
        assertEquals(1,drain.head());
        assertTrue(drain.tail()>touch.tail() && drain.coverage()<touch.coverage());
        assertEquals(0,packet(57,30,20).coverage());
    }
    @Test void escortToCenterThenAReachableHoverWithoutHorizontalDrift() {
        var from=new Vec3(-7,.10,12);
        var center=Vec3.ZERO;
        assertEquals(from,position(from,center,0));
        assertEquals(center,position(from,center,CENTER));
        assertEquals(center,position(from,center,44));
        assertTrue(position(from,center,52).y<position(from,center,61).y);
        assertEquals(HOVER,position(from,center,END-1).y,1e-6);
        assertEquals(0,position(from,center,END-1).horizontalDistanceSqr());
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
