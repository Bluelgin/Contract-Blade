package com.maidweapon.port.item;

import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** One active ticket per vanilla pet, shared across dimensions. Recapture invalidates old copies. */
final class PetLedger extends SavedData {
    private final CompoundTag records;

    PetLedger() { records = new CompoundTag(); }
    PetLedger(CompoundTag tag) { records = tag.getCompound("pets").copy(); }

    static PetLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(PetLedger::new, (tag, lookup) -> new PetLedger(tag), null), "maid_weapon_pets");
    }

    boolean known(UUID id) { return records.contains(id.toString()); }

    boolean matches(UUID id, UUID token, boolean stored) {
        CompoundTag row = records.getCompound(id.toString());
        return row.hasUUID("token") && token.equals(row.getUUID("token"))
                && row.getBoolean("stored") == stored;
    }

    void record(UUID id, UUID token, boolean stored) {
        CompoundTag row = new CompoundTag();
        row.putUUID("token", token);
        row.putBoolean("stored", stored);
        records.put(id.toString(), row);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("pets", records.copy());
        return tag;
    }
}
