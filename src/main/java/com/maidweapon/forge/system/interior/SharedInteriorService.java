package com.maidweapon.forge.system.interior;

import com.maidweapon.forge.api.ContractAuthorization;
import com.maidweapon.forge.compat.TouhouLittleMaidHelper;
import com.maidweapon.forge.compat.tlm.ContractMaidKeys;
import com.maidweapon.forge.compat.tlm.TlmHomeBehaviorController;
import com.maidweapon.forge.item.MaidInfusion;
import com.maidweapon.forge.system.MaidEntityDataCodec;
import com.maidweapon.forge.system.contract.ContractChannelStorage;
import com.maidweapon.forge.system.contract.ContractLifecycleService;
import com.maidweapon.forge.system.contract.ContractRecoveryJournal;
import com.maidweapon.forge.system.deployment.ContractCarrierLossJournal;
import com.maidweapon.forge.system.deployment.ContractTransferSafetyService;
import com.maidweapon.forge.system.deployment.ContractWeaponLocator;
import com.maidweapon.forge.system.interior.home.ContractHomeRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.*;

/** Owner's fixed-size plot. The roster holds identities, never entity payloads or item copies. */
public final class SharedInteriorService {
    private static final String PREFIX = "shared:";
    private static final String RESIDENT = "ContractSharedInteriorResident";
    private static final String PAUSED = "ContractSharedInteriorPaused";
    private static final ThreadLocal<String> TRANSITION = new ThreadLocal<>();
    private static final net.minecraft.server.level.TicketType<UUID> RECOVERY_TICKET =
            net.minecraft.server.level.TicketType.create("maid_weapon_shared_recovery", UUID::compareTo, 100);
    private static final Map<UUID, Set<net.minecraft.world.level.ChunkPos>> TICKETS = new HashMap<>();
    private static final ContractInteriorProfile FIXED_SIZE = new ContractInteriorProfile(
            ContractInteriorProfile.MAX_SPACE_STAGE, 1);

    private record Ref(String binding, String maid, String channel) {
        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("Binding", binding); tag.putString("Maid", maid); tag.putString("Channel", channel);
            return tag;
        }
        static Ref read(CompoundTag tag) {
            return new Ref(tag.getString("Binding"), tag.getString("Maid"), tag.getString("Channel"));
        }
    }
    private record Located(ItemStack stack, SharedInteriorChannels.Channel channel, Ref ref) {}

    public static String plotId(Player owner) { return PREFIX + owner.getUUID(); }
    static boolean session(ServerPlayer owner) {
        return plotId(owner).equals(ContractInteriorService.activeReturnBinding(owner));
    }
    static ContractInteriorSavedData.Plot plot(ServerPlayer owner) {
        return owner.getServer() == null ? null : ContractInteriorSavedData.get(owner.getServer()).findShared(owner.getUUID());
    }
    private static void message(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable("maid_weapon.message.interior." + key), true);
    }

    /** Scan ordinary player inventory only, including offhand; no cursors, chests, or world-item search. */
    private static List<Located> inventory(ServerPlayer p) {
        var result = new ArrayList<Located>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<ItemStack, Boolean>());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var stack = p.getInventory().getItem(i);
            if (stack.isEmpty() || !seen.add(stack) || !MaidInfusion.isWeapon(stack)
                    || ContractTransferSafetyService.isProjectionPhantom(stack)) continue;
            for (var channel : SharedInteriorChannels.channels(stack)) {
                var data = channel.data();
                if (data.getBoolean("MaidContractSuperseded")
                        || data.hasUUID("OwnerUUID") && !data.getUUID("OwnerUUID").equals(p.getUUID())) continue;
                if (!data.hasUUID("OwnerUUID") || !ContractChannelStorage.validContract(data))
                    throw new IllegalStateException("unverified owner/contract");
                String binding = data.getString("MaidBindingId"), maid = data.getString("MaidUUID");
                UUID.fromString(binding); UUID.fromString(maid);
                if (ContractCarrierLossJournal.retired(p.getServer(), binding)) continue;
                if (stack.getCount() != 1) throw new IllegalStateException("stacked contract");
                result.add(new Located(stack, channel, new Ref(binding, maid, channel.id())));
            }
        }
        // Distinct concrete references are required. Never choose between copied or conflicting authorities.
        Set<String> bindings = new HashSet<>(), maids = new HashSet<>();
        for (var c : result) if (!bindings.add(c.ref.binding) || !maids.add(c.ref.maid))
            throw new IllegalStateException("duplicate contract identity");
        return result;
    }

    private static Located locate(ServerPlayer p, Ref ref) {
        for (var item : inventory(p)) if (item.ref.equals(ref)) return item;
        return null;
    }
    private static boolean stored(ServerPlayer p, Located c) {
        if (!MaidEntityDataCodec.hasData(c.channel.data())
                || !ContractWeaponLocator.mayManifest(p, c.ref.maid)) return false;
        try {
            var entity = MaidEntityDataCodec.read(c.channel.data());
            var binding = entity.getCompound("ForgeData").getString(ContractMaidKeys.ENTITY_BINDING_ID);
            return entity.hasUUID("Owner") && p.getUUID().equals(entity.getUUID("Owner"))
                    && entity.hasUUID("UUID") && c.ref.maid.equals(entity.getUUID("UUID").toString())
                    && (binding.isEmpty() || binding.equals(c.ref.binding));
        } catch (IOException | RuntimeException failure) { return false; }
    }
    private static boolean projected(Located c, java.util.function.BooleanSupplier action) {
        if (TRANSITION.get() != null) return false;
        TRANSITION.set(c.ref.binding);
        try { return SharedInteriorChannels.withChannel(c.stack, c.channel, action); }
        finally { TRANSITION.remove(); }
    }
    public static boolean blocksLifecycle(Player owner, ItemStack stack) {
        if (!(owner instanceof ServerPlayer p) || p.getServer() == null || stack.isEmpty()) return false;
        String binding = com.maidweapon.forge.system.contract.ContractCarrierData.getBindingId(stack);
        if (binding != null && binding.equals(TRANSITION.get())) return false;
        return protectsCarrier(p, stack);
    }
    public static boolean blocksMaidCapture(Entity maid, ItemStack stack) {
        String resident = maid.getPersistentData().getString(RESIDENT);
        if (resident.isEmpty()) return false;
        String binding = com.maidweapon.forge.system.contract.ContractCarrierData.getBindingId(stack);
        return binding == null || !binding.equals(TRANSITION.get())
                || !binding.equals(maid.getPersistentData().getString(ContractMaidKeys.ENTITY_BINDING_ID));
    }

    public static boolean protectsCarrier(ServerPlayer owner, ItemStack stack) {
        var plot = plot(owner);
        if (plot == null || stack.isEmpty()) return false;
        var roster = plot.sharedRoster();
        if (roster.isEmpty()) return false;
        for (var data : ContractChannelStorage.channels(stack)) {
            String binding = data.getString("MaidBindingId");
            for (Tag entry : roster) if (binding.equals(((CompoundTag) entry).getString("Binding"))) return true;
        }
        return false;
    }

    /** Only native manifestation within our synchronous transition may choose this plot. */
    public static ContractInteriorSavedData.Plot manifestationPlot(ServerPlayer p, String binding) {
        return session(p) && binding.equals(TRANSITION.get()) ? plot(p) : null;
    }

    static boolean enter(ServerPlayer p, String selectedTheme) {
        if (ContractInteriorService.isInside(p) || p.getServer() == null) return false;
        var level = p.getServer().getLevel(ContractInteriorService.INTERIOR_LEVEL);
        if (level == null) { message(p, "unavailable"); return false; }
        var saved = ContractInteriorSavedData.get(p.getServer());
        var plot = saved.getOrCreateShared(p.getUUID());
        if (plot == null) { message(p, "unavailable"); return false; }
        var oldRoster = plot.sharedRoster();
        // A previous interrupted visit is recovery-only, not an opportunity to spawn a second cohort.
        if (!oldRoster.isEmpty()) {
            if (!plot.hasTerrainTheme() || plot.generatedStage() == 0) {
                message(p, "shared_recovery_pending");
                return false;
            }
            if (!ContractInteriorService.beginSharedVisit(p, plot)) return false;
            prepareRecallReadiness(p);
            message(p, "shared_previous_visit");
            return true;
        }
        List<Located> items;
        try {
            items = inventory(p);
            for (var original : items) {
                var item = locate(p, original.ref);
                if (item == null || !stored(p, item) || !projected(item, () -> ContractAuthorization.allows(p, item.stack))) {
                    message(p, "shared_recall_first"); return false;
                }
            }
        } catch (RuntimeException failure) { message(p, "shared_recall_first"); return false; }
        if (!plot.hasTerrainTheme()) {
            if (selectedTheme == null) {
                ContractInteriorSelectionService.promptShared(p);
                return true;
            }
            if (!saved.chooseTerrain(plotId(p), selectedTheme)) return false;
        }
        ContractInteriorTerrainBuilder.ensureGenerated(level, ContractInteriorService.origin(plot), FIXED_SIZE, saved, plotId(p));
        // Record every identity BEFORE the first spawn. Failed or partial operations can be retried.
        ListTag roster = new ListTag();
        for (var c : items) roster.add(c.ref.save());
        saved.setSharedRoster(plotId(p), roster);
        if (!saved.flushSharedRoster(p.getServer())) {
            saved.setSharedRoster(plotId(p), new ListTag());
            message(p, "shared_entry_failed");
            return false;
        }
        if (!ContractInteriorService.beginSharedVisit(p, plot)) {
            saved.setSharedRoster(plotId(p), new ListTag());
            message(p, "shared_entry_failed");
            return false;
        }
        boolean complete = true;
        for (var value : roster) {
            Ref ref = Ref.read((CompoundTag) value);
            try {
                Located c = locate(p, ref);
                if (c == null || !stored(p, c)) { complete = false; break; }
                Entity[] maid = new Entity[1];
                boolean success = projected(c, () -> ContractLifecycleService.manifest(p, c.stack, false, entity -> {
                    maid[0] = entity;
                    entity.getPersistentData().putString(RESIDENT, plotId(p));
                }));
                if (!success || !(maid[0] instanceof Mob resident)
                        || !TlmHomeBehaviorController.begin(resident)) { complete = false; break; }
            } catch (RuntimeException failure) { complete = false; break; }
        }
        if (!complete) {
            if (recallAll(p)) ContractInteriorService.finishSharedVisit(p);
            message(p, "shared_entry_failed");
            return false;
        }
        message(p, "shared_entered");
        return true;
    }

    /** Retry only original logical channels in original binding. Captures each at most once. */
    /** Request only bounded owner-plot entity readiness, on explicit recovery/key exit.
     * Tickets expire after five seconds; never block the server awaiting entity I/O. */
    static void prepareRecallReadiness(ServerPlayer p) {
        var plot = plot(p);
        if (plot == null || !ContractInteriorService.isInside(p) || !session(p)) return;
        ServerLevel level = (ServerLevel) p.level();
        var journal = ContractRecoveryJournal.get(p.getServer());
        boolean pending = false;
        for (Tag value : plot.sharedRoster()) {
            Ref ref = Ref.read((CompoundTag) value);
            try {
                if (level.getEntity(UUID.fromString(ref.maid)) == null
                        && journal.presence(ref.maid) == ContractRecoveryJournal.Presence.PRESENT) {
                    pending = true; break;
                }
            } catch (IllegalArgumentException ignored) { /* invalid record remains pending without loading */ }
        }
        if (!pending) { releaseTickets(p); return; }
        int radius = ContractInteriorTerrainBuilder.radiusForStage(plot.generatedStage());
        int x = ContractInteriorSavedData.originX(plot), z = ContractInteriorSavedData.originZ(plot);
        var cache = level.getChunkSource();
        var owned = TICKETS.computeIfAbsent(p.getUUID(), id -> new HashSet<>());
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                var chunk = new net.minecraft.world.level.ChunkPos(cx, cz);
                if (cache.isPositionTicking(chunk.toLong()) && !owned.contains(chunk)) continue;
                cache.addRegionTicket(RECOVERY_TICKET, chunk, 2, p.getUUID());
                owned.add(chunk);
            }
        }
    }

    static void releaseTickets(ServerPlayer p) {
        var chunks = TICKETS.remove(p.getUUID());
        if (chunks == null || p.getServer() == null) return;
        var level = p.getServer().getLevel(ContractInteriorService.INTERIOR_LEVEL);
        if (level != null) for (var chunk : chunks)
            level.getChunkSource().removeRegionTicket(RECOVERY_TICKET, chunk, 2, p.getUUID());
    }

    static void clearTickets(net.minecraft.server.MinecraftServer server) {
        var level = server.getLevel(ContractInteriorService.INTERIOR_LEVEL);
        if (level != null) TICKETS.forEach((id, chunks) -> chunks.forEach(chunk ->
                level.getChunkSource().removeRegionTicket(RECOVERY_TICKET, chunk, 2, id)));
        TICKETS.clear();
    }

    static boolean recallAll(ServerPlayer p) {
        var plot = plot(p);
        if (plot == null) return false;
        var roster = plot.sharedRoster();
        if (roster.isEmpty()) { releaseTickets(p); return true; }
        var pending = new ListTag();
        for (Tag value : roster) {
            if (!recallOne(p, Ref.read((CompoundTag) value))) pending.add(value.copy());
        }
        ContractInteriorSavedData.get(p.getServer()).setSharedRoster(plotId(p), pending);
        if (pending.isEmpty()) releaseTickets(p);
        return pending.isEmpty();
    }

    private static boolean recallOne(ServerPlayer p, Ref ref) {
        try {
            var level = p.getServer().getLevel(ContractInteriorService.INTERIOR_LEVEL);
            if (level == null) return false;
            Entity maid = level.getEntity(UUID.fromString(ref.maid));
            // Confirmed destruction can legitimately retire the exact binding. Follow the
            // existing loss journal, never synthesize a substitute contract or a film here.
            var journal = ContractRecoveryJournal.get(p.getServer());
            var transfer = journal.transfer(ref.maid);
            if (ContractCarrierLossJournal.retired(p.getServer(), ref.binding)
                    && transfer.hasUUID("Owner") && p.getUUID().equals(transfer.getUUID("Owner"))
                    && ref.binding.equals(transfer.getString("Binding"))) {
                if (maid == null && "LOSS_FILM".equals(transfer.getString("Kind"))
                        && journal.presence(ref.maid) == ContractRecoveryJournal.Presence.ABSENT) return true;
                if (maid instanceof Mob released && released.isAlive() && "FREE_MAID".equals(transfer.getString("Kind"))
                        && TouhouLittleMaidHelper.isOwnedMaid(released, p)
                        && released.getPersistentData().getString(ContractMaidKeys.ENTITY_BINDING_ID).isEmpty()
                        && plotId(p).equals(released.getPersistentData().getString(RESIDENT))
                        && TlmHomeBehaviorController.restore(released)) {
                    if (released.getPersistentData().getBoolean(PAUSED)) {
                        released.setNoAi(false); released.getPersistentData().remove(PAUSED);
                    }
                    released.getPersistentData().remove(RESIDENT);
                    message(p, "shared_released_maid");
                    // The former resident stays alive in the plot as a free maid;
                    // the user can rebind her through the existing contract interaction.
                    return true;
                }
            }
            if (maid != null && (!maid.isAlive() || !TouhouLittleMaidHelper.isOwnedMaid(maid, p)
                    || !ref.binding.equals(maid.getPersistentData().getString(ContractMaidKeys.ENTITY_BINDING_ID))
                    || !plotId(p).equals(maid.getPersistentData().getString(RESIDENT)))) return false;
            Located c = locate(p, ref);
            if (c == null) {
                if (maid instanceof Mob mob) pause(mob);
                return false;
            }
            if (maid == null) return stored(p, c);
            if (MaidEntityDataCodec.hasData(c.channel.data())) { if (maid instanceof Mob mob) pause(mob); return false; }
            if (!(maid instanceof Mob resident) || !ContractHomeRuntime.prepareCapture(resident)) return false;
            if (resident.getPersistentData().getBoolean(PAUSED)) {
                resident.setNoAi(false); resident.getPersistentData().remove(PAUSED);
            }
            resident.getPersistentData().remove(RESIDENT);
            boolean success = false;
            try {
                success = projected(c, () -> ContractLifecycleService.capture(p, resident, c.stack, false));
                return success;
            } finally {
                if (!success && resident.isAlive() && !resident.isRemoved()) {
                    resident.getPersistentData().putString(RESIDENT, plotId(p));
                    pause(resident);
                }
            }
        } catch (RuntimeException failure) { return false; }
    }

    private static void pause(Mob maid) {
        if (maid.getPersistentData().getBoolean(PAUSED)) return;
        TlmHomeBehaviorController.restore(maid);
        if (!maid.isNoAi()) {
            maid.setNoAi(true);
            maid.getPersistentData().putBoolean(PAUSED, true);
        }
    }

    /** Native AI remains in charge while attended. No inventory scan, no chunk tickets. */
    static void guard(Mob maid) {
        if (!(maid.level() instanceof ServerLevel level)
                || !level.dimension().equals(ContractInteriorService.INTERIOR_LEVEL)) return;
        String id = maid.getPersistentData().getString(RESIDENT);
        if (!id.startsWith(PREFIX)) return;
        try {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(UUID.fromString(id.substring(PREFIX.length())));
            var plot = ContractInteriorSavedData.get(level.getServer()).findShared(UUID.fromString(id.substring(PREFIX.length())));
            boolean registered = false;
            if (plot != null) for (Tag value : plot.sharedRoster()) {
                var ref = Ref.read((CompoundTag) value);
                if (ref.maid.equals(maid.getStringUUID()) && ref.binding.equals(
                        maid.getPersistentData().getString(ContractMaidKeys.ENTITY_BINDING_ID))) {
                    registered = true; break;
                }
            }
            if (!registered || owner == null || !TouhouLittleMaidHelper.isOwnedMaid(maid, owner)
                    || !ContractInteriorService.isInside(owner) || !session(owner)) {
                pause(maid); return;
            }
            if (maid.getY() < 30 || !ContractInteriorService.insidePlot(maid.blockPosition(), plot)) {
                BlockPos origin = ContractInteriorService.origin(plot);
                if (level.getChunkSource().getChunkNow(origin.getX() >> 4, origin.getZ() >> 4) == null) {
                    pause(maid); return;
                }
                maid.teleportTo(origin.getX() + .5, origin.getY() + 1.1, origin.getZ() + .5);
                maid.fallDistance = 0;
            }
            if (maid.getPersistentData().getBoolean(PAUSED)) {
                maid.setNoAi(false); maid.getPersistentData().remove(PAUSED);
                if (!TlmHomeBehaviorController.begin(maid)) pause(maid);
            }
        } catch (IllegalArgumentException invalid) { pause(maid); }
    }

    private SharedInteriorService() {}
}
