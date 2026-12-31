package com.maidweapon.port.resonance;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeBondRecoveryTest {
    @Test void usesOriginalFloorMinimumAndDisabledMultipliers() {
        assertEquals(0, NativeBondRecovery.scaled(1, 0));
        assertEquals(0, NativeBondRecovery.scaled(-1, 2));
        assertEquals(1, NativeBondRecovery.scaled(.1f, 1));
        assertEquals(3, NativeBondRecovery.scaled(1.75f, 2));
    }

    @Test void hitsMustMatchTargetAndBindingInEitherOrder() {
        var pairs = new NativeBondRecovery.Pairs();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), x = UUID.randomUUID(), y = UUID.randomUUID();
        assertFalse(pairs.record(a, x, false, 10));
        assertFalse(pairs.record(b, x, true, 11));
        assertFalse(pairs.record(a, y, true, 12));
        assertTrue(pairs.record(a, x, true, 13));
        assertTrue(pairs.record(a, y, false, 14));
        assertFalse(pairs.record(b, x, false, 32));
        assertTrue(pairs.record(b, x, false, 33));
    }

    @Test void inclusiveSixtyTickWindowAndNoFutureCredit() {
        var pairs = new NativeBondRecovery.Pairs();
        UUID target = UUID.randomUUID(), binding = UUID.randomUUID();
        assertFalse(pairs.record(target, binding, true, 10));
        assertFalse(pairs.record(target, binding, false, 9));
        assertTrue(pairs.record(target, binding, false, 70));
        assertFalse(pairs.record(target, binding, true, 131));
    }
}
