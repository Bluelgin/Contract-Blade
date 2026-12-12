package com.maidweapon.port.item;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PetLedgerTest {
    @Test void staleCopiesCannotReleaseEvenAfterReload() {
        var ledger = new PetLedger();
        UUID pet = UUID.randomUUID(), a = UUID.randomUUID(), b = UUID.randomUUID();
        assertFalse(ledger.matches(pet,a,true));
        ledger.record(pet,a,true);
        assertTrue(ledger.matches(pet,a,true));
        assertFalse(ledger.matches(UUID.randomUUID(),a,true));
        ledger.record(pet,a,false);
        assertFalse(ledger.matches(pet,a,true));
        assertTrue(ledger.matches(pet,a,false));
        ledger.record(pet,b,true);
        var after = new PetLedger(ledger.save(new CompoundTag(), null));
        assertTrue(after.matches(pet,b,true));
        assertFalse(after.matches(pet,a,true));
        assertFalse(after.matches(pet,a,false));
    }
}
