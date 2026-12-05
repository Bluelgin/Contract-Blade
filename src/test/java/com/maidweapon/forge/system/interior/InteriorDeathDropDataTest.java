package com.maidweapon.forge.system.interior;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class InteriorDeathDropDataTest {
    private final UUID owner = UUID.randomUUID();

    private InteriorDeathDropData.Receipt receipt(UUID id, String binding) {
        return new InteriorDeathDropData.Receipt(id, binding, UUID.randomUUID().toString(), UUID.randomUUID(),
                new BlockPos(-3, 80, 17));
    }

    @Test void cleanRestartPreservesEachOwnersOriginalDropAndVisitOrder() {
        var data = new InteriorDeathDropData();
        var other = UUID.randomUUID();
        var old = receipt(owner, "first");
        var recent = receipt(owner, "second");
        var foreign = receipt(other, "first");
        data.put(old);
        data.put(recent);
        data.put(foreign);
        var restarted = InteriorDeathDropData.load(data.save(new CompoundTag()));
        assertEquals(List.of(recent, old), restarted.all(owner));
        assertEquals(List.of(foreign), restarted.all(other));
        assertNull(restarted.get(other, "second"));
        restarted.remove(owner, "first");
        assertEquals(List.of(recent), restarted.all(owner));
        assertEquals(foreign, restarted.get(other, "first"));
    }

    @Test void laterDeathReplacesOnlyTheReceiptForItsOwnBinding() {
        var data = new InteriorDeathDropData();
        var prior = receipt(owner, "first");
        var other = receipt(owner, "second");
        var latest = receipt(owner, "first");
        data.put(prior);
        data.put(other);
        data.put(latest);
        assertEquals(List.of(latest, other), data.all(owner));
    }

    @Test void emptyOrAmbiguousEvidenceNeverGrantsAVisit() {
        assertTrue(InteriorDeathDropData.load(new CompoundTag()).all(owner).isEmpty());
        var data = new InteriorDeathDropData();
        var original = receipt(owner, "first");
        data.put(original);
        var raw = data.save(new CompoundTag());
        var list = raw.getList("Receipts", Tag.TAG_COMPOUND);
        CompoundTag conflicting = list.getCompound(0).copy();
        UUID foreign = UUID.randomUUID();
        conflicting.putUUID("Owner", foreign);
        list.add(conflicting);
        var restored = InteriorDeathDropData.load(raw);
        assertTrue(restored.all(owner).isEmpty());
        assertTrue(restored.all(foreign).isEmpty());
    }
}
