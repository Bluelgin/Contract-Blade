package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxPossessionBeatTest {
    @Test void resistanceAndSilenceHappenBeforeTheLargerForcedBeat() {
        assertTrue(at(32).admit()>.5f);
        assertEquals(1,at(REJECT).reject());
        var pause=at(60);
        assertEquals(0,pause.admit()+pause.reject()+pause.forced()+pause.charge());
        assertEquals(1,at(FORCE).forced());
        assertTrue(recoil(69,7)>recoil(46,7)*2);
        assertEquals(0,recoil(60,7));
        assertEquals(0,recoil(90,7));
        assertFalse(UNBOUND.attacks());
    }
    @Test void escortToCenterThenAReachableHoverWithoutHorizontalDrift() {
        var from=new Vec3(-7,.10,12);
        var center=Vec3.ZERO;
        assertEquals(from,position(from,center,0));
        assertEquals(center,position(from,center,CENTER));
        assertEquals(center,position(from,center,FORCE-1));
        assertEquals(HOVER,position(from,center,95).y,1e-6);
        assertEquals(0,position(from,center,100).horizontalDistanceSqr());
        assertTrue(HOVER<.5);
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
