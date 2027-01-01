package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.DurableNbtFile;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Write-ahead custody for the original stand blade. The stand marker and its item share an entity record. */
public final class NativeBlackFoxEscrow {
    static final String STAND_MARKER = "MaidWeaponBlackFoxEscrow";
    static final String JOURNAL_FILE = "maid-weapon-black-fox-escrow.nbt";
    private static final long MAX_BYTES = 32L * 1024 * 1024;
    private static final Map<MinecraftServer, NativeBlackFoxEscrow> SERVERS = new WeakHashMap<>();

    private record Victory(UUID encounter, UUID core) { }
    private record Claim(int slot, boolean delivered) {
        Claim {
            if (slot < 0 || slot >= 36) throw new IllegalArgumentException("Invalid Black Fox claim slot");
        }
    }

    private record Ticket(UUID operation, UUID owner, UUID stand, ResourceKey<Level> dimension,
                          BlockPos anchor, UUID previous, ItemStack blade, boolean returned, BlackFoxReturnPoint returnPoint,
                          Victory victory, Claim claim) {
        Ticket claim(int slot, boolean delivered) {
            if (!returned || victory == null) throw new IllegalStateException("Black Fox victory has no settled stand");
            return new Ticket(operation, owner, stand, dimension, anchor, previous, blade, true, returnPoint,
                    victory, new Claim(slot, delivered));
        }
        Ticket receipt() {
            return new Ticket(operation, owner, stand, dimension, anchor, previous, blade, true, returnPoint, victory, claim);
        }

        Ticket won(UUID encounter, UUID core) {
            return new Ticket(operation, owner, stand, dimension, anchor, previous, blade, false, returnPoint,
                    new Victory(encounter, core), null);
        }

        boolean locks(ItemFrame frame) {
            return stand.equals(frame.getUUID())
                    || (dimension.equals(frame.level().dimension()) && anchor.equals(frame.getPos()));
        }

        boolean identifies(ItemFrame frame) {
            return dimension.equals(frame.level().dimension()) && stand.equals(frame.getUUID())
                    && anchor.equals(frame.getPos());
        }
    }

    private final Path journal;
    private final Map<UUID, Ticket> records = new LinkedHashMap<>();
    // Derived only from the validated journal; frequent equipped-weapon queries never scan player history.
    private final Map<UUID,UUID> victoryOperations = new HashMap<>();
    // The fight is transient. Any committed reservation from a previous process is eligible for recovery.
    private final Set<UUID> active = new HashSet<>();
    private final Map<UUID, UUID> trialEncounters = new HashMap<>();
    private final Map<UUID, Ticket> inFlight = new HashMap<>();
    private boolean invalid;

    private NativeBlackFoxEscrow(MinecraftServer server) {
        Path root = server.getWorldPath(LevelResource.ROOT);
        journal = root.resolve(JOURNAL_FILE);
        try {
            validateLegacy(root.resolve("data/maid_weapon_native_black_fox_escrow.dat"));
            if (!Files.notExists(journal)) load(read(journal), server.registryAccess());
        } catch (IOException | RuntimeException failure) {
            invalid = true;
            LogUtils.getLogger().error("Black Fox escrow evidence quarantined", failure);
        }
    }

    public static NativeBlackFoxEscrow get(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Server thread required");
        synchronized (SERVERS) {
            return SERVERS.computeIfAbsent(server, NativeBlackFoxEscrow::new);
        }
    }

    public boolean locked(ItemFrame stand) {
        if (invalid || inFlight.values().stream().anyMatch(ticket -> ticket.locks(stand))) return true;
        Ticket newest = null;
        for (Ticket ticket : records.values()) {
            if (!ticket.returned && ticket.locks(stand)) return true;
            if (ticket.stand.equals(stand.getUUID())) newest = ticket;
        }
        CompoundTag data = stand.getPersistentData();
        if (newest == null) return data.contains(STAND_MARKER);
        return !newest.returned || !newest.identifies(stand) || !newest.operation.equals(marker(stand))
                || newest.claim != null && (!newest.claim.delivered || newest.stand.equals(stand.getItem().get(PortDataTypes.BLACK_FOX_HOME.get())));
    }

    public static boolean protectedStand(ItemFrame stand) {
        return stand.level() instanceof ServerLevel level && NativeSlashBladeSupport.isStand(stand)
                && (get(level.getServer()).locked(stand) || stand.getItem().has(PortDataTypes.BLACK_FOX_HOME.get())
                    || BlackFoxVoidRitual.protectsOffering(stand));
    }

    public static void protectFromDamage(EntityInvulnerabilityCheckEvent event) {
        if (event.getEntity() instanceof ItemFrame stand && protectedStand(stand)) event.setInvulnerable(true);
    }

    public boolean pending(UUID owner) {
        return pendingTicket(owner) != null;
    }

    private Ticket pendingTicket(UUID owner) {
        return records.values().stream().filter(ticket -> !ticket.returned && ticket.owner.equals(owner))
                .findFirst().orElse(null);
    }

    public static boolean isHomeCarrier(ItemStack stack) {
        return stack != null && stack.has(PortDataTypes.BLACK_FOX_HOME.get()) && NativeSlashBladeSupport.isBlack(stack);
    }

    /** Black Fox is currently bound to its original blade and its unique settled stand receipt. */
    public static boolean permitsCarrier(MinecraftServer server, UUID owner, ItemStack blade) {
        var home = blade.get(PortDataTypes.BLACK_FOX_HOME.get());
        var channels = blade.get(PortDataTypes.CONTRACT_CHANNELS.get());
        var black = channels == null ? null : channels.intrinsic().stream()
                .filter(channel -> channel.id().equals(BlackFoxVictoryCapture.ID)).findFirst().orElse(null);
        if (home == null && black == null) return true;
        if (home == null || black == null || !isHomeCarrier(blade)) return false;
        var escrow = get(server);
        if (escrow.invalid) return false;
        var ticket=escrow.records.get(escrow.victoryOperations.get(owner));
        if(ticket==null||!ticket.returned||!ticket.stand.equals(home)
                ||ticket.claim!=null&&!ticket.claim.delivered)return false;
        var expected=BlackFoxVictoryCapture.reference(owner,home,ticket.operation);
        var ref=black.reference();
        return expected.maid().equals(ref.maid())&&expected.owner().equals(ref.owner())
                &&expected.binding().equals(ref.binding());
    }

    /** Victory belongs to the challenger, survives relogs/death and does not require claiming the sword. */
    public boolean hasVictory(UUID owner) {
        return owner != null && !invalid && victoryOperations.containsKey(owner);
    }

    private boolean alreadyWon(UUID owner, UUID stand) {
        return records.values().stream().anyMatch(ticket -> ticket.victory != null
                && (ticket.owner.equals(owner) || ticket.stand.equals(stand)));
    }

    public static boolean whiteEligible(ServerPlayer p,ItemStack stack){
        if(!NativeShrineOffering.originalHome(p,stack))return false;
        var ref=NativeChannelService.selected(p.getServer(),p.getUUID(),stack);
        return ref!=null&&NativeContractStore.get(p.getServer()).originMatches(ref.maid(),Optional.of(NativeShrineOffering.WHITE_ID));
    }
    static boolean plainBlack(ItemStack stack){
        return stack.getCount()==1&&NativeSlashBladeSupport.isBlack(stack)
            &&!stack.has(PortDataTypes.CONTRACT_REFERENCE.get())&&!stack.has(PortDataTypes.CONTRACT_CHANNELS.get())
            &&!stack.has(PortDataTypes.WHITE_FOX_HOME.get())&&!stack.has(PortDataTypes.BLACK_FOX_HOME.get())&&!com.maidweapon.port.storage.ContractStackDataAccess.hasOwnedData(stack)
            &&!com.maidweapon.port.projection.NativeProjection.isCopy(stack);
    }
    private boolean eligibleOriginal(ServerPlayer p,ItemFrame stand){
        return !(invalid||p==null||stand==null||p.getServer()==null||!p.getServer().isSameThread()
            ||!p.isAlive()||p.isSpectator()||p.level()!=stand.level()||stand.isRemoved()
            ||p.distanceToSqr(stand)>100||pending(p.getUUID())||inFlight.containsKey(p.getUUID())||locked(stand)
            ||!NativeSlashBladeSupport.isStand(stand)||!plainBlack(stand.getItem())
            ||alreadyWon(p.getUUID(),stand.getUUID()));
    }
    public boolean canBegin(ServerPlayer p,BlockPos bed,ItemFrame stand){
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()||bed==null||!eligibleOriginal(p,stand)||BlackFoxVoidRitual.protectsOffering(stand))return false;
        if(!NativeShrineRitualSites.nearby(p.serverLevel(),bed).contains(stand.getPos()))return false;
        for(int slot=0;slot<p.getInventory().getContainerSize();slot++)if(whiteEligible(p,p.getInventory().getItem(slot)))return true;
        return false;
    }

    boolean begin(ServerPlayer player, BlockPos bed, ItemFrame stand) {
        return begin(player, bed, stand, null);
    }

    boolean begin(ServerPlayer player, BlockPos bed, ItemFrame stand, BlackFoxReturnPoint point) {
        if (!canBegin(player, bed, stand)) return false;
        if (point != null && (!point.nearBed(player, bed)
                || !point.arena().equals(FoxChallengeArena.origin(FoxChallengeSavedData.get(player.getServer())
                        .cell(player.getUUID()))))) return false;
        return reserve(player, stand, point);
    }

    boolean canBeginRitual(ServerPlayer player, ItemFrame stand) {
        return com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled() && eligibleOriginal(player, stand) && supportsClaim(player) && !player.isCreative()
                && BlackFoxVoidRitual.offeredBy(stand, player.getUUID())
                && NativeShrineRitualSites.nearby(player.serverLevel(), stand.getPos()).contains(stand.getPos());
    }

    boolean beginRitual(ServerPlayer player, ItemFrame stand, BlackFoxReturnPoint point) {
        return canBeginRitual(player, stand) && point.dimension().equals(stand.level().dimension())
                && point.arena().equals(FoxChallengeArena.origin(FoxChallengeSavedData.get(player.getServer())
                        .cell(player.getUUID()))) && reserve(player, stand, point);
    }

    private boolean reserve(ServerPlayer player, ItemFrame stand, BlackFoxReturnPoint point) {
        var server = player.getServer();
        var ticket = new Ticket(UUID.randomUUID(), player.getUUID(), stand.getUUID(), stand.level().dimension(),
                stand.getPos().immutable(), marker(stand), stand.getItem().copy(), false, point, null, null);
        inFlight.put(ticket.owner, ticket);
        try {
            if (!checkpoint(stand)) return false;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "source-durable");
            if (!commit(server, ticket, "intent")) return false;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "intent-durable");

            stand.getPersistentData().putUUID(STAND_MARKER, ticket.operation);
            stand.setItem(ItemStack.EMPTY);
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "capture-mutated");
            if (!checkpoint(stand)) return false;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "capture-durable");
            active.add(ticket.operation);
            return true;
        } finally {
            inFlight.remove(ticket.owner);
        }
    }

    UUID bindTrial(ServerPlayer player, BlackFoxCombatant boss) {
        Ticket ticket = pendingTicket(player.getUUID());
        if (invalid || ticket == null || ticket.victory != null || !active.contains(ticket.operation)
                || ticket.returnPoint == null || !ticket.returnPoint.arena().equals(boss.arenaOrigin())
                || !ticket.owner.equals(boss.challenger()) || !ticket.returnPoint.contains(player)
                || !FoxChallengeSavedData.get(player.getServer()).owns(ticket.owner, ticket.returnPoint.arenaIndex())) {
            return null;
        }
        return trialEncounters.putIfAbsent(ticket.operation, boss.body().getUUID()) == null ? ticket.operation : null;
    }

    boolean confirmVictory(MinecraftServer server, UUID owner, UUID operation, UUID encounter, UUID core) {
        if (!server.isSameThread()) throw new IllegalStateException("Server thread required");
        Ticket ticket = pendingTicket(owner);
        if (invalid || ticket == null || !ticket.operation.equals(operation) || !active.contains(operation)
                || !encounter.equals(trialEncounters.get(operation)) || inFlight.containsKey(owner)) return false;
        var evidence = new Victory(encounter, core);
        if (ticket.victory != null) return evidence.equals(ticket.victory);
        if (alreadyWon(owner, ticket.stand)) return false;
        if (!commit(server, ticket.won(encounter, core), "victory")) return false;
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "victory-intent-durable");
        return true;
    }

    BlackFoxReturnPoint returnPoint(UUID owner) {
        if (invalid) return null;
        Ticket newest = null;
        for (Ticket ticket : records.values()) if (ticket.owner.equals(owner)) newest = ticket;
        return newest == null ? null : newest.returnPoint;
    }

    void settle(MinecraftServer server, UUID owner) {
        Ticket ticket = pendingTicket(owner);
        if (ticket == null) return;
        active.remove(ticket.operation);
        trialEncounters.remove(ticket.operation);
        retry(server, owner);
    }

    public boolean retry(MinecraftServer server, UUID owner) {
        if (!server.isSameThread()) throw new IllegalStateException("Server thread required");
        Ticket ticket = pendingTicket(owner);
        if (invalid || ticket == null || active.contains(ticket.operation) || inFlight.containsKey(owner)) return false;
        ServerLevel level = server.getLevel(ticket.dimension);
        if (level == null || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(ticket.anchor))
                || !(level.getEntity(ticket.stand) instanceof ItemFrame stand)
                || !NativeSlashBladeSupport.isStand(stand) || !ticket.identifies(stand)) return false;

        CompoundTag data = stand.getPersistentData();
        if (data.contains(STAND_MARKER) && !data.hasUUID(STAND_MARKER)) return false;
        UUID marker = marker(stand);
        ItemStack displayed = stand.getItem();
        boolean reserved = ticket.operation.equals(marker);
        var ref = ticket.victory == null ? null : BlackFoxVictoryCapture.reference(owner, ticket.stand, ticket.operation);
        var returned = ref == null ? ticket.blade : BlackFoxVictoryCapture.carrier(ticket.stand, ref, ticket.blade);
        boolean exact = displayed.getCount() == 1 && ItemStack.isSameItemSameComponents(displayed, returned);
        // A win was only accepted after the original was durably in custody.
        if (ref != null && !reserved) return false;
        if ((!reserved && (!exact || !Objects.equals(marker, ticket.previous)))
                || (reserved && !displayed.isEmpty() && !exact)) return false;

        inFlight.put(owner, ticket);
        try {
            if (ref != null) BlackFoxVictoryCapture.ensureStored(level, ticket.stand, ticket.operation, ref, returned);
            data.putUUID(STAND_MARKER, ticket.operation);
            if (displayed.isEmpty()) stand.setItem(returned.copy());
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "refund-mutated");
            if (!checkpoint(stand)) return false;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "refund-durable");
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && ref != null) NativeBlackEscrowCrashVerification.boundary(server, "victory-stand-durable");
            if (!commit(server, ticket.receipt(), "receipt")) return false;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "receipt-durable");
            if (ref != null) {
                if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "victory-receipt-durable");
                LogUtils.getLogger().info("Black Fox native recognition settled for stand {}", ticket.stand);
            }
            return true;
        } catch (IOException | RuntimeException blocked) {
            LogUtils.getLogger().warn("Black Fox return withheld for transaction {}; escrow evidence retained",
                    ticket.operation, blocked);
            return false;
        } finally {
            inFlight.remove(owner);
        }
    }

    static UUID marker(ItemFrame stand) {
        CompoundTag data = stand.getPersistentData();
        return data.hasUUID(STAND_MARKER) ? data.getUUID(STAND_MARKER) : null;
    }

    public static void recoverInterrupted(ServerStartedEvent event) {
        if (NativeSlashBladeSupport.loaded()) get(event.getServer());
    }

    public static void retryOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (NativeSlashBladeSupport.loaded() && event.getEntity() instanceof ServerPlayer player) {
            var escrow = get(player.getServer());
            escrow.retry(player.getServer(), player.getUUID());
            var claim = escrow.claimForOwner(player.getUUID());
            if (claim != null && claim.claim != null && !claim.claim.delivered
                    && player.serverLevel().getEntity(claim.stand) instanceof ItemFrame stand) {
                escrow.pickup(player, stand, false, false);
            }
        }
    }

    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getTarget() instanceof ItemFrame stand)
                || !NativeSlashBladeSupport.isStand(stand)
                || (!get(player.getServer()).locked(stand) && !isHomeCarrier(stand.getItem()))) return;
        // Never allow vanilla to bypass a recognized-blade or unfinished transaction.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        var escrow = get(player.getServer());
        Ticket ticket = escrow.pendingTicket(player.getUUID());
        if (ticket != null && ticket.identifies(stand)) {
            escrow.retry(player.getServer(), player.getUUID());
        } else if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            boolean trial = supportsClaim(player);
            if (escrow.pickup(player, stand, false, trial)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "maid_weapon.fox.black.claim.collect"), true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else if (trial && (player.getInventory().getFreeSlot() < 0 || !player.containerMenu.getCarried().isEmpty())) {
                var ownerReceipt = escrow.claimForOwner(player.getUUID());
                if (ownerReceipt != null && ownerReceipt.claim == null && ownerReceipt.identifies(stand)
                        && ownerReceipt.operation.equals(marker(stand))) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                            "maid_weapon.fox.black.claim.slot"), true);
                }
            }
        }
    }

    private Ticket claimForOwner(UUID owner) {
        return records.values().stream().filter(t -> t.returned && t.victory != null && t.owner.equals(owner))
                .findFirst().orElse(null);
    }

    static boolean supportsClaim(ServerPlayer player) {
        var server = player.getServer();
        return server != null && (server.isDedicatedServer() || server.isSingleplayerOwner(player.getGameProfile()));
    }

    /** Commit intent before moving the only copy, then confirm the native checkpoints. */
    boolean pickup(ServerPlayer player, ItemFrame stand, boolean fixture, boolean canStart) {
        var server = player.getServer();
        var owner = player.getUUID();
        var ticket = claimForOwner(owner);
        if (ticket == null || invalid || inFlight.containsKey(owner) || !ticket.identifies(stand)
                || !ticket.operation.equals(marker(stand)) || stand.isRemoved() || stand.level() != player.level()
                || !NativeSlashBladeSupport.isStand(stand) || !supportsClaim(player)
                || ticket.claim != null && ticket.claim.delivered
                || !player.isAlive() || player.isSpectator() || player.isCreative()
                || !fixture && (server.getPlayerList().getPlayer(owner) != player || player.distanceToSqr(stand) > 64)
                || fixture && !(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify"))) return false;
        if (!player.containerMenu.getCarried().isEmpty()) return false;
        var ref = BlackFoxVictoryCapture.reference(owner, ticket.stand, ticket.operation);
        var original = BlackFoxVictoryCapture.carrier(ticket.stand, ref, ticket.blade);
        var delivery = original.copy();
        var art = mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(delivery).orElse(null);
        if (art == null) return false;
        art.setSlashArtsKey(com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.ABILITY);
        boolean originalOnStand = stand.getItem().getCount() == 1
                && ItemStack.isSameItemSameComponents(stand.getItem(), original);
        if (!originalOnStand && !stand.getItem().isEmpty()) return false;
        boolean wrotePlayerSlot = false;
        boolean playerSaved = false;
        boolean receiptCommitted = false;
        int slot = ticket.claim == null ? player.getInventory().getFreeSlot() : ticket.claim.slot;
        if (slot < 0 || slot >= 36) return false;
        int present = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!ticket.stand.equals(stack.get(PortDataTypes.BLACK_FOX_HOME.get()))) continue;
            if (i != slot || stack.getCount() != 1 || !samePlayerDelivery(stack, delivery)) return false;
            present++;
        }
        if (present > 1 || present != 0 && originalOnStand
                || present == 0 && !player.getInventory().getItem(slot).isEmpty()) return false;
        if (ticket.claim == null && (!canStart || !originalOnStand || present != 0
                || !ref.equals(NativeChannelService.selected(server, owner, original)))) return false;

        inFlight.put(owner, ticket);
        try {
            if (ticket.claim == null) {
                BlackFoxPlayerCheckpoint.confirm(player);
                BlackFoxStandCheckpoint.confirm(stand);
                ticket = ticket.claim(slot, false);
                if (!commit(server, ticket, "claim")) return false;
                if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-intent-durable");
            }
            if (originalOnStand) {
                stand.setItem(ItemStack.EMPTY);
                if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-stand-mutated");
            }
            BlackFoxStandCheckpoint.confirm(stand);
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-stand-durable");
            if (present == 0) {
                // Saves can notify other mods. Recheck the slot before writing anything.
                if (!player.getInventory().getItem(slot).isEmpty()) return false;
                player.getInventory().setItem(slot, delivery);
                player.getInventory().setChanged();
                wrotePlayerSlot = true;
            }
            if (!proofOfDelivery(player, stand, ticket, slot, delivery)) throw new IOException("Claim state changed before player save");
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-player-mutated");
            BlackFoxPlayerCheckpoint.confirm(player);
            playerSaved = true;
            if (!proofOfDelivery(player, stand, ticket, slot, delivery)) throw new IOException("Claim state changed during player save");
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-player-durable");
            if (!commit(server, ticket.claim(slot, true), "claim-receipt")) throw new IOException("Claim receipt not durable");
            receiptCommitted = true;
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "claim-receipt-durable");
            player.containerMenu.broadcastChanges();
            return true;
        } catch (IOException | RuntimeException blocked) {
            LogUtils.getLogger().error("Black Fox player claim withheld; original claim evidence retained", blocked);
            // Once the file is confirmed, leave it intact even if the receipt replacement is uncertain.
            // Reverting here could delete the sole blade while a delivered receipt is already on disk.
            if (receiptCommitted) return true;
            if (!playerSaved && wrotePlayerSlot && player.getInventory().getItem(slot) == delivery) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                player.getInventory().setChanged();
            }
            if (!fixture && player.connection != null) player.connection.disconnect(
                    net.minecraft.network.chat.Component.translatable("maid_weapon.fox.black.ritual_unavailable"));
            return false;
        } finally {
            inFlight.remove(owner);
        }
    }

    /** Native inventory ticks can advance the held blade between login and stand-chunk recovery.
     * Ignore only SlashBlade's transient combo/target clock; every durable component must still match. */
    static boolean samePlayerDelivery(ItemStack observed, ItemStack expected) {
        if (ItemStack.isSameItemSameComponents(observed, expected)) return true;
        if (observed.isEmpty() || expected.isEmpty() || observed.getItem() != expected.getItem()) return false;
        var transientType = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(
                net.minecraft.resources.ResourceLocation.parse("slashblade:blade_runtime_state")).orElse(null);
        if (transientType == null) return false;
        var actualCopy = observed.copy();
        var expectedCopy = expected.copy();
        actualCopy.remove(transientType);
        expectedCopy.remove(transientType);
        return ItemStack.isSameItemSameComponents(actualCopy, expectedCopy);
    }

    private static boolean proofOfDelivery(ServerPlayer player, ItemFrame stand, Ticket ticket, int slot,
                                           ItemStack delivery) {
        if (stand.isRemoved() || !stand.getItem().isEmpty() || !ticket.operation.equals(marker(stand))
                || !player.containerMenu.getCarried().isEmpty()) return false;
        var current = player.getInventory().getItem(slot);
        if (current.getCount() != 1 || !samePlayerDelivery(current, delivery)) return false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (i != slot && ticket.stand.equals(player.getInventory().getItem(i).get(PortDataTypes.BLACK_FOX_HOME.get())))
                return false;
        }
        return true;
    }

    boolean playerClaimed(UUID owner) {
        var ticket = claimForOwner(owner);
        return ticket != null && ticket.claim != null && ticket.claim.delivered;
    }

    private static boolean checkpoint(ItemFrame stand) {
        try {
            BlackFoxStandCheckpoint.confirm(stand);
            return true;
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().error("Could not confirm saved Black Fox stand {}", stand.getUUID(), failure);
            return false;
        }
    }

    private boolean commit(MinecraftServer server, Ticket updated, String stage) {
        try {
            var root = new CompoundTag();
            root.putInt("schema", 2);
            var list = new ListTag();
            for (Ticket ticket : records.values()) {
                if (!ticket.operation.equals(updated.operation)) list.add(write(ticket, server.registryAccess()));
            }
            list.add(write(updated, server.registryAccess()));
            root.put("tickets", list);
            DurableNbtFile.replace(journal, root, MAX_BYTES,
                    () -> { if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, stage + "-replace"); },
                    () -> { if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, stage + "-renamed"); });
            records.put(updated.operation, updated);
            if(updated.victory!=null)victoryOperations.put(updated.owner,updated.operation);
            return true;
        } catch (IOException | RuntimeException failure) {
            invalid = true;
            LogUtils.getLogger().error("Black Fox journal write failed for {}; original evidence retained",
                    updated.operation, failure);
            return false;
        }
    }

    private void load(CompoundTag root, HolderLookup.Provider lookup) {
        if (root.getInt("schema") != 2) throw new IllegalArgumentException("Unknown Black Fox escrow schema");
        var openOwners = new HashSet<UUID>();
        var latestByStand = new HashMap<UUID, Ticket>();
        var successfulOwners = new HashSet<UUID>();
        var successfulStands = new HashSet<UUID>();
        var openStands = new HashSet<UUID>();
        var openAnchors = new HashMap<ResourceKey<Level>, Set<BlockPos>>();
        for (Tag entry : tickets(root)) {
            CompoundTag data = (CompoundTag) entry;
            ItemStack blade = ItemStack.parse(lookup, data.getCompound("blade")).orElseThrow();
            if (blade.getCount() != 1 || !data.contains("anchor", Tag.TAG_LONG) || !data.contains("returned", Tag.TAG_BYTE)
                    || (data.contains("previous") && !data.hasUUID("previous"))) {
                throw new IllegalArgumentException("Malformed Black Fox ticket");
            }
            var ticket = new Ticket(data.getUUID("operation"), data.getUUID("owner"), data.getUUID("stand"),
                    ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(data.getString("dimension"))),
                    BlockPos.of(data.getLong("anchor")), data.hasUUID("previous") ? data.getUUID("previous") : null,
                    blade, data.getBoolean("returned"), data.contains("return") ?
                            BlackFoxReturnPoint.load((CompoundTag) data.get("return")) : null,
                    data.contains("victory") ? readVictory(data.getCompound("victory")) : null,
                    data.contains("claim") ? readClaim(data.getCompound("claim")) : null);
            if (ticket.claim != null && (!ticket.returned || ticket.victory == null))
                throw new IllegalArgumentException("Claim without a settled victory");
            if (ticket.returnPoint != null && !ticket.dimension.equals(ticket.returnPoint.dimension())) {
                throw new IllegalArgumentException("Black Fox return dimension differs from the stand");
            }
            if (ticket.victory != null && (ticket.returnPoint == null
                    || !successfulOwners.add(ticket.owner) || !successfulStands.add(ticket.stand))) {
                throw new IllegalArgumentException("Conflicting Black Fox victory");
            }
            Ticket previous = latestByStand.put(ticket.stand, ticket);
            if ((previous != null && (!previous.returned || !previous.dimension.equals(ticket.dimension)
                    || !previous.anchor.equals(ticket.anchor)))
                    || !Objects.equals(ticket.previous, previous == null ? null : previous.operation)
                    || records.putIfAbsent(ticket.operation, ticket) != null
                    || (!ticket.returned && (!openOwners.add(ticket.owner) || !openStands.add(ticket.stand)
                    || !openAnchors.computeIfAbsent(ticket.dimension, key -> new HashSet<>()).add(ticket.anchor)))) {
                throw new IllegalArgumentException("Conflicting Black Fox tickets");
            }
            if(ticket.victory!=null)victoryOperations.put(ticket.owner,ticket.operation);
        }
    }

    private static Claim readClaim(CompoundTag tag) {
        if (!tag.contains("slot", Tag.TAG_INT) || !tag.contains("delivered", Tag.TAG_BYTE))
            throw new IllegalArgumentException("Malformed player claim evidence");
        return new Claim(tag.getInt("slot"), tag.getBoolean("delivered"));
    }

    private static Victory readVictory(CompoundTag tag) {
        return new Victory(tag.getUUID("encounter"), tag.getUUID("core"));
    }

    private static CompoundTag write(Ticket ticket, HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putUUID("operation", ticket.operation);
        tag.putUUID("owner", ticket.owner);
        tag.putUUID("stand", ticket.stand);
        tag.putString("dimension", ticket.dimension.location().toString());
        tag.putLong("anchor", ticket.anchor.asLong());
        if (ticket.previous != null) tag.putUUID("previous", ticket.previous);
        tag.put("blade", ticket.blade.save(lookup));
        tag.putBoolean("returned", ticket.returned);
        if (ticket.returnPoint != null) tag.put("return", ticket.returnPoint.save());
        if (ticket.victory != null) {
            var victory = new CompoundTag();
            victory.putUUID("encounter", ticket.victory.encounter);
            victory.putUUID("core", ticket.victory.core);
            tag.put("victory", victory);
        }
        if (ticket.claim != null) {
            var claim = new CompoundTag();
            claim.putInt("slot", ticket.claim.slot);
            claim.putBoolean("delivered", ticket.claim.delivered);
            tag.put("claim", claim);
        }
        return tag;
    }

    private static CompoundTag read(Path path) throws IOException {
        if (Files.size(path) > MAX_BYTES) throw new IOException("Black Fox journal exceeds size limit");
        return NbtIo.readCompressed(path, NbtAccounter.create(MAX_BYTES));
    }

    private static ListTag tickets(CompoundTag root) {
        if (!(root.get("tickets") instanceof ListTag list)
                || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Missing or malformed Black Fox ticket list");
        }
        return list;
    }

    private static void validateLegacy(Path path) throws IOException {
        if (Files.notExists(path)) return;
        CompoundTag data = read(path).getCompound("data");
        if (data.getInt("schema") != 1 || !tickets(data).isEmpty()) {
            throw new IOException("Legacy Black Fox escrow requires operator reconciliation; source file retained");
        }
    }
}
