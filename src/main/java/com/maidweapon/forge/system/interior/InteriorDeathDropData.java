package com.maidweapon.forge.system.interior;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Owner-scoped pointers to real vanilla item entities, not replacement inventory or maid snapshots. */
final class InteriorDeathDropData extends SavedData {
    private static final String FILE = "maid_weapon_interior_death_drops";
    private final Map<UUID, LinkedHashMap<String, Receipt>> byOwner = new LinkedHashMap<>();

    record Receipt(UUID owner, String binding, String maid, UUID drop, BlockPos at) {
        Receipt {
            java.util.Objects.requireNonNull(owner);
            java.util.Objects.requireNonNull(drop);
            at = java.util.Objects.requireNonNull(at).immutable();
            if (binding == null || binding.isBlank() || maid == null || maid.isBlank())
                throw new IllegalArgumentException("Missing contract identity");
        }
    }

    static InteriorDeathDropData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                InteriorDeathDropData::load, InteriorDeathDropData::new, FILE);
    }

    List<Receipt> all(UUID owner) {
        var receipts = byOwner.get(owner);
        if (receipts == null) return List.of();
        List<Receipt> newest = new ArrayList<>(receipts.values());
        java.util.Collections.reverse(newest);
        return List.copyOf(newest);
    }

    Receipt get(UUID owner, String binding) {
        var receipts = byOwner.get(owner);
        return receipts == null ? null : receipts.get(binding);
    }

    void put(Receipt receipt) {
        var receipts = byOwner.computeIfAbsent(receipt.owner(), key -> new LinkedHashMap<>());
        receipts.remove(receipt.binding());
        receipts.put(receipt.binding(), receipt);
        setDirty();
    }

    void remove(UUID owner, String binding) {
        var receipts = byOwner.get(owner);
        if (receipts == null || receipts.remove(binding) == null) return;
        if (receipts.isEmpty()) byOwner.remove(owner);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var values = new ListTag();
        byOwner.values().forEach(list -> list.values().forEach(r -> {
            var row = new CompoundTag();
            row.putUUID("Owner", r.owner());
            row.putString("Binding", r.binding());
            row.putString("Maid", r.maid());
            row.putUUID("Drop", r.drop());
            row.putLong("Position", r.at().asLong());
            values.add(row);
        }));
        tag.put("Receipts", values);
        return tag;
    }

    static InteriorDeathDropData load(CompoundTag tag) {
        var result = new InteriorDeathDropData();
        var seen = new java.util.HashSet<UUID>();
        var rejected = new java.util.HashSet<UUID>();
        for (Tag value : tag.getList("Receipts", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) value;
            if (!row.hasUUID("Owner") || !row.hasUUID("Drop") || !row.contains("Position", Tag.TAG_LONG)
                    || row.getString("Binding").isBlank() || row.getString("Maid").isBlank()) continue;
            var r = new Receipt(row.getUUID("Owner"), row.getString("Binding"), row.getString("Maid"),
                    row.getUUID("Drop"), BlockPos.of(row.getLong("Position")));
            if (!seen.add(r.drop())) rejected.add(r.drop());
            result.put(r);
        }
        // A malformed receipt must never give two visits authority over one death drop.
        Iterator<LinkedHashMap<String, Receipt>> owners = result.byOwner.values().iterator();
        while (owners.hasNext()) {
            var receipts = owners.next();
            receipts.values().removeIf(r -> rejected.contains(r.drop()));
            if (receipts.isEmpty()) owners.remove();
        }
        result.setDirty(false);
        return result;
    }
}
