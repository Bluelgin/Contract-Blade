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
        assertTrue(at(56).intake()>.6f);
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
    @Test void theWaterlineIsHeldThenClosesToTheBodyInSixteenTicks() {
        assertEquals(flood(24).front(),flood(BREACH).front());
        float previous=flood(BREACH).front();
        for(int t=BREACH+1;t<=FORCE;t++){
            assertTrue(flood(t).front()<previous);
            previous=flood(t).front();
        }
        assertTrue(flood(BREACH+8).front()<15);
        assertTrue(flood(FORCE).front()<.3f);
        assertTrue(flood(FORCE).sink()>.8f && flood(FORCE).cover()>.9f);
        assertEquals(0,flood(FORCE+11).cover());
        assertEquals(0,flood(END).sink());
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
