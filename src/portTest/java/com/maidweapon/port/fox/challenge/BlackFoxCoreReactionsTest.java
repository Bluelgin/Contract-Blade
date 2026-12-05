package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class BlackFoxCoreReactionsTest {
    private static Profile profile(int level) { return new Profile(fallback().resolve(level)); }
    private final BlackFoxCoreReactions reactions = new BlackFoxCoreReactions();
    private final UUID first = UUID.randomUUID(), second = UUID.randomUUID();

    @Test void marksUnlockAtTwoAndExpireOnTheExactTick() {
        reactions.mark(first, 100, profile(1));
        assertFalse(reactions.marked(first, 100));
        reactions.mark(first, 100, profile(2));
        assertTrue(reactions.marked(first, 179));
        assertFalse(reactions.marked(first, 180));
    }

    @Test void chainsRequireLiveMarksInRangeAndHaveOneCooldown() {
        var growth = profile(4);
        reactions.mark(first, 100, growth);
        reactions.death(first, Vec3.ZERO, 101, growth, false);
        assertFalse(reactions.marked(first, 101));
        assertNull(reactions.nextChain());
        reactions.mark(first, 102, growth);
        reactions.death(first, Vec3.ZERO, 103, growth, true);
        assertEquals(Vec3.ZERO, reactions.nextChain());
        reactions.mark(second, 104, growth);
        reactions.death(second, Vec3.ZERO, 142, growth, true);
        assertNull(reactions.nextChain());
        reactions.mark(second, 142, growth);
        reactions.death(second, Vec3.ZERO, 143, growth, true);
        assertEquals(Vec3.ZERO, reactions.nextChain());
        assertNull(reactions.nextChain());
    }

    @Test void retaliationRefreshesPriorityWithoutResettingTheBurstCooldown() {
        assertFalse(reactions.hitOwner(first, 10, profile(8)));
        assertFalse(reactions.retaliating(first, 10));
        assertTrue(reactions.hitOwner(first, 10, profile(9)));
        assertFalse(reactions.hitOwner(second, 11, profile(9)));
        assertFalse(reactions.retaliating(first, 11));
        assertTrue(reactions.retaliating(second, 70));
        assertFalse(reactions.retaliating(second, 71));
        assertTrue(reactions.hitOwner(second, 34, profile(9)));
    }

    @Test void priorityMatchesForgeAcrossUnlocks() {
        assertEquals(0, BlackFoxSwordCoreTargeting.priority(profile(1), true,true,true,true));
        assertEquals(1, BlackFoxSwordCoreTargeting.priority(profile(2), true,true,true,true));
        assertEquals(2, BlackFoxSwordCoreTargeting.priority(profile(3), true,true,true,true));
        assertEquals(3, BlackFoxSwordCoreTargeting.priority(profile(8), true,true,true,true));
        assertEquals(4, BlackFoxSwordCoreTargeting.priority(profile(9), true,true,true,true));
    }
}
