package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxVoidBeat.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.DEVOUR;

class BlackFoxVoidBeatTest {
    @Test void existingMantleKeepsItsOriginAndSettlesBeforeCombat() {
        var floor=new Vec3(-32767.5,64.02,16384.5);
        assertEquals(BlackFoxPossessionBeat.position(floor,BlackFoxPossessionBeat.END),position(floor,0));
        assertEquals(position(floor,0),position(floor,LOWER));
        var previous=position(floor,0);
        for (int frame=1;frame<=END*8;frame++) {
            float age=frame/8f;
            var at=position(floor,age);
            assertEquals(floor.x,at.x);
            assertEquals(floor.z,at.z);
            assertTrue(at.y>=floor.y && at.y<=previous.y);
            assertTrue(previous.y-at.y<.0033,"continuous descent, not a one-tick snap");
            previous=at;
        }
        assertEquals(floor,position(floor,LAND));
        assertEquals(floor,position(floor,END));
        assertEquals(13,END-LAND);
        assertFalse(DEVOUR.attacks());
        assertEquals(END,DEVOUR.length);
    }
    @Test void captiveFadesInsideTheShellBeforeTheLanding() {
        assertTrue(ROOT<LOWER && LOWER<SWALLOW && SWALLOW<LAND && LAND<END);
        assertEquals(1,host(33));
        assertEquals(1,jaw(SWALLOW-3));
        assertTrue(host(SWALLOW)>0 && host(SWALLOW)<1);
        assertEquals(0,host(39));
        assertEquals(0,jaw(LAND));
    }
    @Test void rescueCrossfadesTheFoxAndSurvivorWithoutAFourthHealthPool() {
        assertEquals(0,rescued(0));
        assertEquals(1,release(0));
        assertEquals(0,release(RESCUE+2));
        assertEquals(1,rescued(30));
        assertEquals(96,health(400),.001);
    }
}
