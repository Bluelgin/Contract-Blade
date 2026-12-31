package com.maidweapon.forge.system.deployment;

import com.maidweapon.forge.compat.TouhouLittleMaidHelper;
import com.maidweapon.forge.item.MaidInfusion;
import com.maidweapon.forge.system.contract.ContractCarrierData;
import com.maidweapon.forge.compat.tlm.SoulTalismanService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.ChatFormatting;
import com.maidweapon.forge.system.contract.ContractRecoveryJournal;
import com.maidweapon.forge.system.contract.ContractRecoveryJournal.Presence;
import com.maidweapon.forge.system.fox.FoxSpiritState;
import com.maidweapon.forge.system.fox.FoxSpiritLedger;
import com.maidweapon.forge.compat.tlm.ContractMaidStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/** Bounded carrier-loss work. Identity checks are cheap; entity restoration is scheduled. */
public final class ContractCarrierLossService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CARRIER_LOSS_CONFIRM_TICKS = 40;
    private static final int CHECKS_PER_PASS = 32;
    private static final int RESTORES_PER_PLAYER = 2;
    private static final int RESTORES_PER_SERVER_TICK = 8;
    private static final int RETRY_TICKS = 200;
    public record Candidate(String maidId, String bindingId, ItemStack snapshot, long detectedAt) {}
    private enum RecoveryResult {
        MAID_RELEASED("maid_weapon.message.carrier_destroyed_maid_released"),
        FILM_DELIVERED("maid_weapon.message.carrier_destroyed_film_created"),
        NATIVE_BACKUP_REQUIRED("maid_weapon.recovery.native_backup"),
        STILL_IN_WORLD("maid_weapon.recovery.still_away"),
        WAIT_CLAIM(null), RETRY_LATER(null), INVALID_IDENTITY(null);
        final String message;
        RecoveryResult(String message) { this.message = message; }
        boolean complete() {
            return switch (this) {
                case WAIT_CLAIM, RETRY_LATER, INVALID_IDENTITY -> false;
                default -> true;
            };
        }
    }
    static final class Task {
        Candidate candidate;
        long nextAttempt;
        boolean durabilityConfirmed;
        boolean evidenceDurable; // transient: loaded disk records already prove persistence
        boolean deliveryReserved;
        ItemStack reservedFilm = ItemStack.EMPTY;
        boolean ready;
        UUID claimId = UUID.randomUUID();
        boolean quarantined;
        int attempts;
        Task(Candidate candidate, boolean durabilityConfirmed) {
            this.candidate = candidate; this.durabilityConfirmed = durabilityConfirmed;
        }
    }
    private static final Map<MinecraftServer, Budget> BUDGETS = new WeakHashMap<>();
    private static final class Budget {
        long tick = Long.MIN_VALUE;
        int used;
        final Map<UUID, Integer> players = new HashMap<>();
    }

    /** Called only after actual durability consumption, never from generic Forge destruction events. */
    public static void scheduleDestroyed(Player player, String maidId, String bindingId, ItemStack snapshot) {
        scheduleDestroyed(player.getServer(), player.getUUID(), maidId, bindingId, snapshot);
    }

    public static void scheduleDestroyed(MinecraftServer server, UUID owner, String maidId, String bindingId, ItemStack snapshot) {
        if (server == null || owner == null) return;
        boolean unresolved = maidId == null || maidId.isEmpty() || bindingId == null || bindingId.isEmpty();
        if (unresolved) {
            if (snapshot.isEmpty() || !MaidInfusion.isInfused(snapshot)) return;
            // A recovery task key is not a fabricated BindingId. Retain unknown legacy identity without running it.
            bindingId = "unresolved:" + UUID.randomUUID();
            maidId = maidId == null ? "" : maidId;
        }
        var journal = ContractCarrierLossJournal.get(server);
        if (journal.retired(bindingId)) return;
        var pending = journal.pending.computeIfAbsent(owner, ignored -> new LinkedHashMap<>());
        Task existing = pending.get(bindingId);
        // Deduplicate before copying the full payload; retain the earliest loss time.
        if (existing != null) {
            boolean changed = false;
            if (!existing.durabilityConfirmed) {
                existing.candidate = new Candidate(maidId, bindingId, snapshot.copy(), server.overworld().getGameTime());
                existing.nextAttempt = 0;
                existing.durabilityConfirmed = true;
                existing.evidenceDurable = false;
                changed = true;
            }
            if (!MaidInfusion.containsMaid(existing.candidate.snapshot()) && MaidInfusion.containsMaid(snapshot)) {
                existing.candidate = new Candidate(maidId, bindingId, snapshot.copy(), existing.candidate.detectedAt());
                existing.evidenceDurable = false;
                changed = true;
            }
            if (changed) journal.setDirty();
            return;
        }
        var task = new Task(new Candidate(maidId, bindingId, snapshot.copy(), server.overworld().getGameTime()), true);
        task.quarantined = unresolved;
        pending.put(bindingId, task);
        journal.setDirty();
    }

    public static boolean confirmedSnapshot(Player player, ItemStack snapshot) {
        if (player == null || player.getServer() == null || snapshot.isEmpty()) return false;
        var queue = ContractCarrierLossJournal.get(player.getServer()).pending.get(player.getUUID());
        var task = queue == null ? null : queue.get(com.maidweapon.forge.system.contract.ContractCarrierData.getBindingId(snapshot));
        return task != null && task.durabilityConfirmed
                && task.candidate.snapshot().save(new net.minecraft.nbt.CompoundTag()).equals(snapshot.save(new net.minecraft.nbt.CompoundTag()));
    }

    public static boolean hasPending(Player player) {
        return ContractCarrierLossJournal.get(player.getServer()).pending.containsKey(player.getUUID());
    }

    public static void process(Player player, Map<String, ItemStack> carriers,
                               BiConsumer<Player, Candidate> completed) {
        var journal = ContractCarrierLossJournal.get(player.getServer());
        var pending = journal.pending.get(player.getUUID());
        if (pending == null) return;
        var escrowed = com.maidweapon.forge.system.interior.ContractInteriorDeathRecovery.escrowedBindings(player);
        long now = clock(player);
        Budget budget = BUDGETS.computeIfAbsent(player.getServer(), ignored -> new Budget());
        if (budget.tick != now) { budget.tick = now; budget.used = 0; budget.players.clear(); }
        int restores = budget.players.getOrDefault(player.getUUID(), 0);
        int checks = Math.min(CHECKS_PER_PASS, pending.size());
        boolean changed = false;
        for (int i = 0; i < checks; i++) {
            var entry = pending.entrySet().iterator().next();
            String binding = entry.getKey();
            Task task = entry.getValue();
            pending.remove(binding);
            Candidate candidate = task.candidate;
            if (carriers.containsKey(binding) && !task.deliveryReserved) { changed = true; continue; }
            pending.put(binding, task);
            if (escrowed.contains(binding) && !task.deliveryReserved) continue;
            // Old journals did not prove that a destruction event came from durability.
            // Preserve their only snapshots, but never run an unproven rescue.
            if (!task.durabilityConfirmed) continue;
            if (task.deliveryReserved) {
                if (player instanceof ServerPlayer online && hasDeliveryReceipt(online, task) && diskDelivery(online, task)) {
                    if (finishDelivery(online, task) && persistPublished(online, task)) {
                        pending.remove(binding);
                        changed = true;
                    }
                }
                continue;
            }
            if (task.quarantined || task.attempts >= 12) continue;
            if (task.ready && now < task.nextAttempt) continue;
            if (task.ready && exactStoredDestination(player, candidate)) { task.nextAttempt = now + RETRY_TICKS; continue; }
            if (task.ready) { task.ready = false; changed = true; }
            // Rotate every retained task: a failed first entry cannot starve later ones.
            if (now - candidate.detectedAt() >= CARRIER_LOSS_CONFIRM_TICKS
                    && now >= task.nextAttempt && restores < RESTORES_PER_PLAYER
                    && budget.used < RESTORES_PER_SERVER_TICK) {
                restores++;
                budget.players.put(player.getUUID(), restores);
                budget.used++;
                task.attempts++;
                task.nextAttempt = now + RETRY_TICKS;
                changed = true;
                try {
                    if (!task.evidenceDurable && !flushEvidence(player.getServer(), player.getUUID(), task)) continue;
                    RecoveryResult result = resolve(player, candidate);
                    if (result == RecoveryResult.WAIT_CLAIM) {
                        task.ready = true;
                        journal.setDirty();
                        remind(player, task);
                    } else if (result.complete()) {
                        // Persist completion before observers: a broken callback must not replay a film.
                        pending.remove(binding);
                        journal.setDirty();
                        try {
                            completed.accept(player, candidate);
                            player.displayClientMessage(Component.translatable(result.message), false);
                        } catch (RuntimeException notificationFailure) {
                            LOGGER.error("[Contract Blade] Recovery {} completed; observer failed for {}",
                                    result, binding, notificationFailure);
                        }
                    }
                } catch (RuntimeException failure) {
                    LOGGER.warn("[Contract Blade] Carrier recovery deferred for {}", binding, failure);
                }
            }
        }
        if (pending.isEmpty()) { journal.pending.remove(player.getUUID()); changed = true; }
        // Queue rotation is transient fairness, not a change to contract authority.
        // Only cancellation, retry state or completion requires a saved-data write.
        if (changed) journal.setDirty();
    }

    private static long clock(Player player) {
        return player.getServer().overworld().getGameTime();
    }

    /** Only metadata needed to rehouse an already existing intrinsic spirit; never a second entity archive. */
    public static CompoundTag embeddedMetadata(ItemStack stack) {
        var result = new CompoundTag();
        if (stack.hasTag()) for (String key : java.util.List.of(
                com.maidweapon.forge.api.EmbeddedSpiritApi.TAG_SPIRIT_ID,
                com.maidweapon.forge.api.EmbeddedSpiritApi.TAG_SPIRIT_NAME,
                com.maidweapon.forge.api.EmbeddedSpiritApi.TAG_DORMANT))
            if (stack.getTag().contains(key)) result.put(key, stack.getTag().get(key).copy());
        return result;
    }

    private static final String DELIVERY_RECEIPTS = "MaidWeaponLossDeliveries";
    private static final String CLAIM_TOKEN = "LossClaim";

    public static void remindAll(Player player) {
        var queue = ContractCarrierLossJournal.get(player.getServer()).pending.get(player.getUUID());
        if (queue != null) for (Task task : queue.values()) {
            if (task.ready && !task.quarantined && !task.deliveryReserved) remind(player, task);
            else if (task.deliveryReserved && player instanceof ServerPlayer online && !hasDeliveryReceipt(online, task))
                player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
        }
    }

    private static void remind(Player player, Task task) {
        player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_pending",
                task.candidate.snapshot().getHoverName(),
                Component.translatable("maid_weapon.recovery.claim_button").withStyle(style -> style
                        .withColor(ChatFormatting.GREEN).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/maidweapon claim-loss " + task.claimId)))));
    }

    private static boolean currentBinding(Player player, Candidate candidate) {
        var journal = ContractRecoveryJournal.get(player.getServer());
        var record = journal.transfer(candidate.maidId());
        return journal.knownSchema() && "WEAPON".equals(record.getString("Kind"))
                && record.hasUUID("Owner") && player.getUUID().equals(record.getUUID("Owner"))
                && candidate.bindingId().equals(record.getString("Binding"));
    }

    private static boolean exactStoredDestination(Player player, Candidate candidate) {
        var snapshot = candidate.snapshot();
        var journal = ContractRecoveryJournal.get(player.getServer());
        var state = journal.transfer(candidate.maidId());
        return journal.knownSchema()
                && journal.presence(candidate.maidId()) == Presence.ABSENT
                && "WEAPON".equals(state.getString("Kind"))
                && state.hasUUID("Owner") && player.getUUID().equals(state.getUUID("Owner"))
                && candidate.bindingId().equals(state.getString("Binding"))
                && player.getUUID().toString().equals(ContractCarrierData.getOwnerUUID(snapshot))
                && candidate.maidId().equals(ContractCarrierData.getBoundMaidUUID(snapshot))
                && candidate.bindingId().equals(ContractCarrierData.getBindingId(snapshot))
                && !ContractCarrierData.isContractSuperseded(snapshot)
                && MaidInfusion.containsMaid(snapshot)
                && ContractWeaponLocator.findEntity(player, candidate.maidId()) == null;
    }

    private static boolean hasDeliveryReceipt(ServerPlayer player, Task task) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(DELIVERY_RECEIPTS).getBoolean(task.claimId.toString());
    }

    private static CompoundTag readSavedData(MinecraftServer server, String name) throws java.io.IOException {
        return net.minecraft.nbt.NbtIo.readCompressed(dataPath(server, name).toFile()).getCompound("data");
    }

    private static java.nio.file.Path dataPath(MinecraftServer server, String name) {
        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve(name + ".dat");
    }
    private static void writeSavedData(MinecraftServer server, String name, net.minecraft.world.level.saveddata.SavedData data) {
        try {
            var path = dataPath(server, name);
            data.setDirty();
            if (data instanceof ContractCarrierLossJournal) data.save(path.toFile());
            else ContractAtomicSavedData.write(data, path.toFile(), data::save);
        } catch (RuntimeException failure) {
            LOGGER.warn("[Contract Blade] Could not write own saved data {}", name, failure);
        }
    }

    /** Native destruction calls this immediately; a failed write retains pending in memory,
     * leaves the previous canonical storage authority intact, and cannot authorize a claim. */
    public static void flushDestroyedEvidence(MinecraftServer server, UUID owner, String binding) {
        var queue = ContractCarrierLossJournal.get(server).pending.get(owner);
        var task = queue == null ? null : queue.get(binding);
        if (task != null && !task.evidenceDurable) flushEvidence(server, owner, task);
    }

    private static boolean flushEvidence(MinecraftServer server, UUID owner, Task task) {
        writeSavedData(server, "maid_weapon_carrier_losses", ContractCarrierLossJournal.get(server));
        try {
            for (var value : readSavedData(server, "maid_weapon_carrier_losses")
                    .getList("Tasks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var row = (CompoundTag)value;
                if (row.hasUUID("Player") && owner.equals(row.getUUID("Player"))
                        && row.hasUUID("Claim") && task.claimId.equals(row.getUUID("Claim"))
                        && task.candidate.bindingId().equals(row.getString("Binding"))
                        && task.candidate.maidId().equals(row.getString("Maid"))
                        && row.getBoolean("DurabilityConfirmed")
                        && row.getCompound("Carrier").equals(task.candidate.snapshot().save(new CompoundTag()))) {
                    task.evidenceDurable = true;
                    return true;
                }
            }
        } catch (java.io.IOException | RuntimeException failure) {
            LOGGER.error("[Contract Blade] Loss evidence could not be read back {}", task.claimId, failure);
        }
        LOGGER.error("[Contract Blade] Carrier destruction evidence not durably verified {}; recovery held", task.claimId);
        return false;
    }

    private static boolean reservationOnDisk(ServerPlayer player, Task task) {
        try {
            var data = readSavedData(player.getServer(), "maid_weapon_carrier_losses");
            for (var value : data.getList("Tasks", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var row = (CompoundTag)value;
                if (row.hasUUID("Player") && player.getUUID().equals(row.getUUID("Player"))
                        && row.hasUUID("Claim") && task.claimId.equals(row.getUUID("Claim"))
                        && task.candidate.bindingId().equals(row.getString("Binding"))
                        && task.candidate.maidId().equals(row.getString("Maid"))
                        && row.getBoolean("DeliveryReserved")
                        && row.getCompound("Carrier").equals(task.candidate.snapshot().save(new CompoundTag()))
                        && row.getCompound("ReservedFilm").equals(task.reservedFilm.save(new CompoundTag()))) return true;
            }
        } catch (java.io.IOException | RuntimeException failure) {
            LOGGER.warn("[Contract Blade] Could not verify loss reservation {}", task.claimId, failure);
        }
        return false;
    }

    private static boolean diskDelivery(ServerPlayer player, Task task) {
        if (task.reservedFilm.isEmpty()) return false;
        try {
            var saved = net.minecraft.nbt.NbtIo.readCompressed(player.getServer()
                    .getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR)
                    .resolve(player.getStringUUID() + ".dat").toFile());
            if (!saved.getCompound("ForgeData").getCompound(Player.PERSISTED_NBT_TAG)
                    .getCompound(DELIVERY_RECEIPTS).getBoolean(task.claimId.toString())) return false;
            var expected = task.reservedFilm.save(new CompoundTag());
            int count = 0;
            for (var value : saved.getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var slot = ((CompoundTag)value).copy();
                slot.remove("Slot");
                if (slot.equals(expected)) count++;
            }
            return count == 1;
        } catch (java.io.IOException | RuntimeException failure) {
            LOGGER.warn("[Contract Blade] Could not verify player delivery {}", task.claimId, failure);
            return false;
        }
    }

    private static boolean savePlayer(ServerPlayer player) {
        try {
            // Use vanilla PlayerDataStorage's own atomic player-file save. The Forge
            // reflection helper maps the stable SRG field in userdev and production.
            var field = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.server.players.PlayerList.class, "f_11204_");
            ((net.minecraft.world.level.storage.PlayerDataStorage) field.get(player.getServer().getPlayerList())).save(player);
            return true;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.warn("[Contract Blade] Could not invoke native player save", failure);
            return false;
        }
    }

    private static boolean persistPublished(ServerPlayer player, Task task) {
        var server = player.getServer();
        var candidate = task.candidate;
        // SavedData logs IO failures without exposing result. Re-read exact fields from
        // their own files; re-mark dirty in case a failed save cleared the dirty flag.
        var fox = FoxSpiritState.resident(candidate.snapshot());
        writeSavedData(server, "maid_weapon_recovery_journal", ContractRecoveryJournal.get(server));
        if (FoxSpiritState.valid(fox)) writeSavedData(server, "maid_weapon_fox_spirit_tokens", FoxSpiritLedger.get(server));
        writeSavedData(server, "maid_weapon_carrier_losses", ContractCarrierLossJournal.get(server));
        try {
            var loss = readSavedData(server, "maid_weapon_carrier_losses");
            var current = readSavedData(server, "maid_weapon_recovery_journal").getCompound("Transfers")
                    .getCompound(candidate.maidId());
            if (!loss.getCompound("RetiredBindings").getBoolean(candidate.bindingId())
                    || !"LOSS_FILM".equals(current.getString("Kind"))
                    || !current.hasUUID(CLAIM_TOKEN) || !task.claimId.equals(current.getUUID(CLAIM_TOKEN))
                    || !current.hasUUID("Owner") || !player.getUUID().equals(current.getUUID("Owner"))
                    || !candidate.bindingId().equals(current.getString("Binding"))
                    || !current.contains("WorldPresent") || current.getBoolean("WorldPresent")) return false;
            if (FoxSpiritState.valid(fox)) {
                var token = readSavedData(server, "maid_weapon_fox_spirit_tokens").getCompound("Entries")
                        .getCompound(fox.getUUID("SpiritUUID").toString());
                if (!"EMERGENCY".equals(token.getString("Kind"))
                        || !token.hasUUID("Token") || !fox.getUUID("Token").equals(token.getUUID("Token"))) return false;
            }
            return true;
        } catch (java.io.IOException | RuntimeException failure) {
            LOGGER.warn("[Contract Blade] Could not verify published loss {}", task.claimId, failure);
            return false;
        }
    }

    private static void holdDelivery(ServerPlayer player, Task task) {
        LOGGER.error("[Contract Blade] Loss delivery {} held after uncertain save; never replay automatically", task.claimId);
        player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
        if (!(player instanceof net.minecraftforge.common.util.FakePlayer) && player.connection != null)
            player.connection.disconnect(Component.translatable("maid_weapon.recovery.claim_unsafe"));
    }

    private static boolean finishDelivery(ServerPlayer player, Task task) {
        var candidate = task.candidate;
        var destination = ContractRecoveryJournal.get(player.getServer());
        var previous = destination.transfer(candidate.maidId());
        boolean alreadyPublished = "LOSS_FILM".equals(previous.getString("Kind"))
                && previous.hasUUID(CLAIM_TOKEN) && task.claimId.equals(previous.getUUID(CLAIM_TOKEN))
                && previous.hasUUID("Owner") && player.getUUID().equals(previous.getUUID("Owner"))
                && candidate.bindingId().equals(previous.getString("Binding"))
                && destination.presence(candidate.maidId()) == Presence.ABSENT;
        if ((!alreadyPublished && !exactStoredDestination(player, candidate))
                || ContractWeaponLocator.findEntity(player, candidate.maidId()) != null) return false;
        var fox = FoxSpiritState.resident(candidate.snapshot());
        var ledger = FoxSpiritLedger.get(player.getServer());
        if (FoxSpiritState.valid(fox) && ledger.owns(fox, "WEAPON")) ledger.record(fox, "EMERGENCY");
        destination.destination(candidate.maidId(), player.getUUID(), candidate.bindingId(), "LOSS_FILM", Presence.ABSENT,
                FoxSpiritState.valid(fox) ? fox : null);
        var record = destination.transfer(candidate.maidId());
        record.putUUID(CLAIM_TOKEN, task.claimId);
        destination.transfer(candidate.maidId(), record);
        destination.clearIncident(candidate.bindingId());
        ContractCarrierLossJournal.get(player.getServer()).retire(candidate.bindingId());
        return true;
    }

    /** Explicit owner-only action. A free main-inventory slot is required; nothing is dropped. */
    public static int claim(ServerPlayer player, UUID claimId) {
        var journal = ContractCarrierLossJournal.get(player.getServer());
        var queue = journal.pending.get(player.getUUID());
        if (queue == null) return 0;
        Task task = queue.values().stream().filter(t -> t.claimId.equals(claimId)).findFirst().orElse(null);
        if (task == null || !task.ready || task.quarantined || !task.durabilityConfirmed || !task.evidenceDurable) return 0;
        if (task.deliveryReserved) {
            player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
            return 0;
        }
        Candidate candidate = task.candidate;
        if (ContractWeaponLocator.indexByBinding(player).containsKey(candidate.bindingId())
                || com.maidweapon.forge.system.interior.ContractInteriorDeathRecovery.escrowedBindings(player)
                        .contains(candidate.bindingId())
                || !exactStoredDestination(player, candidate)) {
            player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
            return 0;
        }
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) {
            player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_full"));
            return 0;
        }
        var fox = FoxSpiritState.resident(candidate.snapshot());
        if (FoxSpiritState.valid(fox) && !FoxSpiritLedger.get(player.getServer()).owns(fox, "WEAPON")) {
            player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
            return 0;
        }
        ItemStack film = TouhouLittleMaidHelper.createEmergencyResurrectionFilm(player, candidate.snapshot().copy(), null);
        if (film.isEmpty()) {
            player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_unsafe"));
            return 0;
        }
        film.getOrCreateTag().getCompound(SoulTalismanService.EMERGENCY).putUUID(CLAIM_TOKEN, task.claimId);
        // Persist reservation first: ambiguous crashes are quarantined, never replayed blindly.
        task.reservedFilm = film.copy();
        task.deliveryReserved = true;
        journal.setDirty();
        writeSavedData(player.getServer(), "maid_weapon_carrier_losses", journal);
        if (!reservationOnDisk(player, task)) {
            holdDelivery(player, task);
            return 0;
        }
        player.getInventory().setItem(slot, film);
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var receipts = persisted.getCompound(DELIVERY_RECEIPTS);
        receipts.putBoolean(task.claimId.toString(), true);
        persisted.put(DELIVERY_RECEIPTS, receipts);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        player.getInventory().setChanged();
        if (!savePlayer(player) || !diskDelivery(player, task)) {
            // No authority is published. Revoke the tentative in-memory delivery if
            // still exact; disconnect any real player before actions may move it.
            if (player.getInventory().getItem(slot) == film) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                receipts.remove(task.claimId.toString());
                player.getInventory().setChanged();
            }
            holdDelivery(player, task);
            return 0;
        }
        if (!finishDelivery(player, task) || !persistPublished(player, task)) {
            holdDelivery(player, task);
            return 0;
        }
        queue.remove(candidate.bindingId());
        if (queue.isEmpty()) journal.pending.remove(player.getUUID());
        journal.setDirty();
        writeSavedData(player.getServer(), "maid_weapon_carrier_losses", journal);
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable("maid_weapon.recovery.claim_delivered"));
        return 1;
    }

    private static RecoveryResult resolve(
            Player player, Candidate candidate) {
        ItemStack snapshot = candidate.snapshot();
        Entity maid = ContractWeaponLocator.findManifestedMaid(player, candidate.maidId());
        Entity other = ContractWeaponLocator.findEntity(player, candidate.maidId());
        if (other != null && other != maid || maid != null && !candidate.bindingId().equals(
                maid.getPersistentData().getString(TouhouLittleMaidHelper.TAG_ENTITY_BINDING_ID))) return RecoveryResult.INVALID_IDENTITY;
        var recovery = ContractRecoveryJournal.get(player.getServer());
        var record = recovery.transfer(candidate.maidId());
        if (!recovery.knownSchema() || (record.contains("Kind") && !currentBinding(player, candidate)))
            return RecoveryResult.INVALID_IDENTITY;
        var presence = recovery.presence(candidate.maidId());
        if (maid == null && presence == Presence.PRESENT && currentBinding(player, candidate)) {
            freeDestination(player, candidate, Presence.PRESENT); // unload is not permission to emit a backup film or respawn
            var detached = recovery.transfer(candidate.maidId());
            if (snapshot.hasTag() && snapshot.getTag().contains("MaidData"))
                detached.put("LossProgress", snapshot.getTag().getCompound("MaidData").copy());
            var intrinsic = embeddedMetadata(snapshot);
            if (!intrinsic.isEmpty()) detached.put("LossEmbedded", intrinsic);
            recovery.transfer(candidate.maidId(), detached);
            return RecoveryResult.STILL_IN_WORLD;
        }

        if (maid == null && MaidInfusion.containsMaid(snapshot)) {
            // An old/unknown presence record is not proof of storage; retain the snapshot for investigation.
            if (!exactStoredDestination(player, candidate)) return RecoveryResult.INVALID_IDENTITY;
            if (ContractMaidStorage.read(player, snapshot.copy()) == null) return RecoveryResult.INVALID_IDENTITY;
            return RecoveryResult.WAIT_CLAIM;
        }

        if (maid == null) {
            // No stored snapshot and no loaded entity. Never overwrite uncertain or later ownership.
            return RecoveryResult.INVALID_IDENTITY;
        }

        var residentFox = FoxSpiritState.resident(snapshot);
        var ledger = FoxSpiritLedger.get(player.getServer());
        if (FoxSpiritState.valid(residentFox) && !ledger.owns(residentFox, "WEAPON"))
            return RecoveryResult.INVALID_IDENTITY;
        // Optional cleanup may throw. Do it before publishing FREE_MAID, otherwise a
        // retry would reject its own partially detached fox as no longer WEAPON-owned.
        ContractMaidRuntimeService.cleanupBeforeRecall(player, snapshot, maid);
        if (!snapshot.isEmpty() && snapshot.getTag() != null && snapshot.getTag().contains("MaidData"))
            maid.getPersistentData().put(com.maidweapon.forge.compat.tlm.ContractMaidKeys.EMERGENCY_FILM_PROGRESS,
                    snapshot.getTag().getCompound("MaidData").copy());
        var embedded = embeddedMetadata(snapshot);
        if (!embedded.isEmpty()) maid.getPersistentData().put(
                com.maidweapon.forge.compat.tlm.ContractMaidKeys.EMERGENCY_EMBEDDED_CHANNEL, embedded);
        if (FoxSpiritState.valid(residentFox)) {
            maid.getPersistentData().put(FoxSpiritState.ROOT, residentFox.copy());
            ledger.record(residentFox, "FREE_MAID");
        }
        maid.getPersistentData().remove(TouhouLittleMaidHelper.TAG_ENTITY_BINDING_ID);
        ContractCompanionState.clear(maid);
        freeDestination(player, candidate, Presence.PRESENT);
        LOGGER.warn("[MaidWeapon] Contract carrier {} was destroyed; maid {} remains alive "
                        + "and has been detached from the missing carrier",
                snapshot.isEmpty() ? "unknown" : snapshot.getItem(), candidate.maidId());
        return RecoveryResult.MAID_RELEASED;
    }


    private static void freeDestination(Player owner, Candidate candidate, Presence presence) {
        var journal = ContractRecoveryJournal.get(owner.getServer());
        if (!journal.knownSchema()) return;
        var fox = FoxSpiritState.resident(candidate.snapshot());
        // Destination is independent of existence. A destroyed carrier cannot keep
        // ownership of a fox that will detach on her next join/native restoration.
        // A delivered film has already moved its ledger to EMERGENCY and is preserved.
        if (FoxSpiritState.valid(fox) && FoxSpiritLedger.get(owner.getServer()).owns(fox, "WEAPON"))
            FoxSpiritLedger.get(owner.getServer()).record(fox, "FREE_MAID");
        journal.destination(candidate.maidId(), owner.getUUID(), candidate.bindingId(), "FREE_MAID",
                presence, FoxSpiritState.valid(fox) ? fox : null);
        journal.clearIncident(candidate.bindingId());
        ContractCarrierLossJournal.get(owner.getServer()).retire(candidate.bindingId());
    }

    public static void clearSession() { BUDGETS.clear(); }
    private ContractCarrierLossService() {}
}
