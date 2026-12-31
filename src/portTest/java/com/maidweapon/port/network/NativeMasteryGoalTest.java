package com.maidweapon.port.network;

import com.maidweapon.port.domain.mastery.MasteryProgress;
import io.netty.buffer.Unpooled;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeMasteryGoalTest {
    private static String key(Component line) { return ((TranslatableContents)line.getContents()).getKey(); }
    private static Component target(Component line) { return (Component)((TranslatableContents)line.getContents()).getArgs()[0]; }
    private static NativeMasteryGoal roundtrip(NativeMasteryGoal value) {
        var buf=Unpooled.buffer();
        try {
            NativeMasteryGoal.write(buf,value);
            var decoded=NativeMasteryGoal.read(buf);
            assertFalse(buf.isReadable());
            return decoded;
        } finally {buf.release();}
    }

    @Test void nativeAndCustomGoalsShareOneRenderingIncludingAnyAndEmpty() {
        assertEquals("maid_weapon.native.tip.contract.upgrade.dragon",key(NativeMasteryGoal.DEFAULT.description(5)));
        assertEquals("maid_weapon.tooltip.upgrade.max",key(NativeMasteryGoal.DEFAULT.description(10)));
        var any=NativeMasteryGoal.of(MasteryProgress.INITIAL,new MasteryProgress.Rule(0,2,Set.of(),false));
        var tier=NativeMasteryGoal.of(MasteryProgress.INITIAL,new MasteryProgress.Rule(3,2,Set.of(),false));
        var impossible=NativeMasteryGoal.of(MasteryProgress.INITIAL,new MasteryProgress.Rule(0,2,Set.of(),true));
        assertEquals("maid_weapon.native.tip.contract.upgrade.any",key(target(roundtrip(any).description(1))));
        assertEquals("maid_weapon.native.tip.contract.upgrade.at_least",key(target(roundtrip(tier).description(1))));
        assertEquals("maid_weapon.native.tip.contract.upgrade.empty",key(roundtrip(impossible).description(1)));
    }

    @Test void customEntityListCarriesActualServerTargetNamesAndRealProgress() {
        var rule=new MasteryProgress.Rule(0,3,Set.of("example:a","example:b"),true);
        var advanced=MasteryProgress.INITIAL.credit(2,"example:b",rule);
        var goal=roundtrip(NativeMasteryGoal.of(advanced,rule));
        assertEquals("example:a / example:b",goal.entityTargets());
        assertEquals(1,goal.progress());
        assertEquals(3,goal.requiredKills());
        var longGoal=roundtrip(NativeMasteryGoal.of(advanced,new MasteryProgress.Rule(0,2,
                Set.of("example:"+"a".repeat(280),"example:last"),true)));
        assertTrue(longGoal.entityTargets().length()<=NativeMasteryGoal.MAX_TARGET_TEXT);
        assertTrue(longGoal.entityTargets().endsWith(" …"));
        assertThrows(IllegalArgumentException.class,()->new NativeMasteryGoal(1,2,0,"example:a"));
    }
}
