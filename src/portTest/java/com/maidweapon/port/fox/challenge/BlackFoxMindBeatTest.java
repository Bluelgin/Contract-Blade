package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

class BlackFoxMindBeatTest {
    @Test void theLandscapeGoesFirstTheGazeLeadsThePuppetAndTheDomainStays() {
        assertEquals(0,BlackFoxMindBeat.at(IDLE,50,false).world());
        var arriving=BlackFoxMindBeat.at(UNBOUND,42,true);
        assertTrue(arriving.world()>0 && arriving.gaze()>0);
        assertEquals(0,arriving.strings());
        assertTrue(arriving.eyes()>0);
        assertEquals(BlackFoxMindBeat.at(IDLE,2,true),BlackFoxMindBeat.at(UNBOUND,58,true));
    }
    @Test void aForegroundMawDoesNotCompeteWithTheDistantHead() {
        var bite=BlackFoxMindBeat.at(MAW,MAW.impact,true);
        assertEquals(1,bite.world());
        assertTrue(bite.gaze()<.2f);
        assertTrue(BlackFoxMindBeat.at(MAW,84,true).gaze()>.99f);
    }
    @Test void threadsSnapBeforeTheSurroundingsReturnAndSheRecovers() {
        var dim=BlackFoxMindBeat.at(RELEASE,13,true);
        assertEquals(0,dim.eyes());
        assertTrue(dim.gaze()>.5f);
        var broken=BlackFoxMindBeat.at(RELEASE,20,true);
        assertEquals(0,broken.strings());
        assertEquals(1,broken.world());
        assertTrue(broken.gaze()<.6 && broken.restored()>0);
        var end=BlackFoxMindBeat.at(RELEASE,67,true);
        assertEquals(0,end.world()+end.strings()+end.gaze());
        assertEquals(1,end.restored());
        assertEquals(0,BlackFoxMindBeat.at(RELEASE,15,false).world());
    }
}
