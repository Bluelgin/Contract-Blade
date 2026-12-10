package com.maidweapon.port.oath;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OathCooperationTest {
    @Test void exactTargetOppositeAttackerInclusiveWindowAndSharedCooldown(){
        var cooperation=new OathCooperation();
        var target=new Object();
        var other=new Object();
        cooperation.record(target,false,100);
        assertFalse(cooperation.boosted(target,false,100,20));
        assertFalse(cooperation.boosted(other,true,100,20));
        assertFalse(cooperation.boosted(target,true,99,20));
        assertTrue(cooperation.boosted(target,true,160,20));
        cooperation.record(target,true,160);
        assertFalse(cooperation.boosted(target,false,179,20));
        assertTrue(cooperation.boosted(target,false,180,20));
        assertFalse(cooperation.boosted(target,false,221,20));
    }
    @Test void independentSessionsNeverInheritHistory(){
        var target=new Object();
        var first=new OathCooperation();
        first.record(target,true,100);
        assertTrue(first.boosted(target,false,101,1));
        assertFalse(new OathCooperation().boosted(target,false,101,1));
    }
}
