package com.maidweapon.port.fox.challenge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeBlackFightPolicyTest{
    @Test void staggerRequiresFiveDistinctDefensiveCredits(){
        var balance=new BlackFoxBalance();
        var credit=new BlackFoxParryCredit();
        assertFalse(credit.accept(BlackFoxFight.Skill.PROBE_CUT,0,0));
        for(int i=0;i<5;i++){
            assertTrue(credit.accept(BlackFoxFight.Skill.RETURN_BLADE,i,0));
            assertFalse(credit.accept(BlackFoxFight.Skill.RETURN_BLADE,i,0));
            balance.parried(i*10L);balance.parried(i*10L+1);
            assertEquals(i+1,balance.progress());
        }
        assertTrue(balance.take());assertFalse(balance.take());
    }
    @Test void nativeRushCompletionAccumulatesPressureOnce(){
        var fight=new BlackFoxFight();
        for(int i=0;i<3;i++){
            fight.start(BlackFoxFight.Skill.RETURN_BLADE);
            fight.endRush();
            assertFalse(fight.complete());
            for(int j=0;j<8;j++)fight.advance();
            assertTrue(fight.complete());assertFalse(fight.complete());
        }
        assertEquals(3,fight.pressure());
        assertEquals(BlackFoxFight.Skill.UNSEAL,fight.choose(4,0,0));
        fight.start(BlackFoxFight.Skill.UNSEAL);assertEquals(0,fight.pressure());
    }
    @Test void lowHealthDoesNotEnterFinalStandPrematurely(){
        var fight=new BlackFoxFight();
        assertFalse(fight.updatePhase(1,100));assertFalse(fight.phaseTwo());
        fight.beginFinalStand();assertTrue(fight.phaseTwo());
        fight.loseBalance();assertTrue(fight.offBalance());assertEquals(30,fight.duration());
    }
}
