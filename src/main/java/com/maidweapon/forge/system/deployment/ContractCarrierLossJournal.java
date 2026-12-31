package com.maidweapon.forge.system.deployment;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Recovery journal survives logout and orderly server restart; weapon format is unchanged. */
public final class ContractCarrierLossJournal extends SavedData {
    final Map<UUID, LinkedHashMap<String, ContractCarrierLossService.Task>> pending = new HashMap<>();
    private final CompoundTag retired = new CompoundTag();
    boolean retired(String binding) { return binding != null && retired.contains(binding); }
    void retire(String binding) { retired.putBoolean(binding, true); setDirty(); }
    public static boolean deliveryPending(MinecraftServer server, UUID owner, String binding, UUID token) {
        var queue = get(server).pending.get(owner);
        var task = queue == null ? null : queue.get(binding);
        return task != null && task.deliveryReserved && task.claimId.equals(token);
    }
    public static boolean retired(MinecraftServer server, String binding) {
        return server != null && get(server).retired(binding);
    }

    public static ContractCarrierLossJournal get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                ContractCarrierLossJournal::load, ContractCarrierLossJournal::new, "maid_weapon_carrier_losses");
    }

    public static ContractCarrierLossJournal load(CompoundTag root) {
        var journal = new ContractCarrierLossJournal();
        journal.retired.merge(root.getCompound("RetiredBindings"));
        for (Tag value : root.getList("Tasks", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            var candidate = new ContractCarrierLossService.Candidate(entry.getString("Maid"),
                    entry.getString("Binding"), ItemStack.of(entry.getCompound("Carrier")), entry.getLong("Detected"));
            var task = new ContractCarrierLossService.Task(candidate, entry.getBoolean("DurabilityConfirmed"));
            task.ready = entry.getBoolean("Ready");
            task.evidenceDurable = task.durabilityConfirmed;
            if (entry.hasUUID("Claim")) task.claimId = entry.getUUID("Claim");
            task.nextAttempt = entry.getLong("Retry");
            task.deliveryReserved = entry.getBoolean("DeliveryReserved");
            task.reservedFilm = ItemStack.of(entry.getCompound("ReservedFilm"));
            task.quarantined = entry.getBoolean("Quarantined");
            task.attempts = Math.max(0, entry.getInt("Attempts"));
            journal.pending.computeIfAbsent(entry.getUUID("Player"), ignored -> new LinkedHashMap<>())
                    .put(candidate.bindingId(), task);
        }
        return journal;
    }

    public String describe(UUID owner) {
        var queue = pending.get(owner);
        if (queue == null) return "none";
        var summaries = new java.util.ArrayList<String>();
        for (var task : queue.values()) {
            if (summaries.size() >= 8) break;
            summaries.add(task.candidate.bindingId() + "/" + task.candidate.maidId()
                    + " attempts=" + task.attempts + " deliveryReserved=" + task.deliveryReserved
                    + " quarantined=" + task.quarantined);
        }
        return "count=" + queue.size() + " " + summaries;
    }

    /** Also covers DimensionDataStorage's ordinary autosave, not a competing writer. */
    @Override public void save(java.io.File file) {
        ContractAtomicSavedData.write(this, file, super::save);
    }

    @Override public CompoundTag save(CompoundTag root) {
        ListTag tasks = new ListTag();
        pending.forEach((owner, queue) -> queue.values().forEach(task -> {
            var candidate = task.candidate;
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", owner);
            entry.putString("Maid", candidate.maidId());
            entry.putString("Binding", candidate.bindingId());
            entry.put("Carrier", candidate.snapshot().save(new CompoundTag()));
            entry.putLong("Detected", candidate.detectedAt());
            entry.putBoolean("Ready", task.ready);
            entry.putUUID("Claim", task.claimId);
            entry.putLong("Retry", task.nextAttempt);
            entry.putBoolean("DurabilityConfirmed", task.durabilityConfirmed);
            entry.putBoolean("DeliveryReserved", task.deliveryReserved);
            if (!task.reservedFilm.isEmpty()) entry.put("ReservedFilm", task.reservedFilm.save(new CompoundTag()));
            entry.putBoolean("Quarantined", task.quarantined);
            entry.putInt("Attempts", task.attempts);
            tasks.add(entry);
        }));
        root.put("Tasks", tasks);
        root.put("RetiredBindings", retired.copy());
        return root;
    }
}
