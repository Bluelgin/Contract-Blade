package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxHuntMotionTest {
    private static BlackFoxHuntMotion at(float t) { return BlackFoxHuntMotion.at(HUNT,HUNT.impact+t); }

    @Test void anticipationStaysAtOriginAndLungeClearsInOneBeat() {
        var pre=at(-4);
        assertTrue(pre.gather()>.95f);
        assertEquals(BlackFoxHuntMotion.START,pre.head());
        assertEquals(0,pre.body()+pre.snap()+pre.pressure());
        var hit=at(0);
        assertTrue(hit.head()>BlackFoxHuntMotion.START+7);
        assertEquals(1,hit.snap());
        assertEquals(HUNT_LENGTH,at(4.3f).head(),1e-5);
        assertEquals(0,at(9.5f).body());
    }
    @Test void leftBehindFogRollsOutWithALagAndDoesNotAffectOtherAttacks() {
        var early=at(5);
        assertTrue(early.wake(2,0)>early.wake(24,1.6f));
        assertTrue(at(14).pressure()>.9f);
        assertEquals(0,at(30).wake(20,1.6f));
        assertFalse(at(32).field());
        assertFalse(BlackFoxHuntMotion.at(MAW,MAW.impact).field());
    }
}
