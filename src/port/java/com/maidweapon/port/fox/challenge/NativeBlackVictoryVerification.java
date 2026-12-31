package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.exactBlade;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.interact;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.verifyNoReplay;

import com.maidweapon.port.fox.FoxModelPackBootstrap;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.storage.NativeTransferJournal;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Tests the native Void Fox finale, escrow and real process recovery. The recognized blade stays on the stand. */
final class NativeBlackVictoryVerification {
    static final Set<String> CLAIM_STAGES = Set.of("claim-replace", "claim-intent-durable", "claim-stand-mutated",
            "claim-stand-durable", "claim-player-mutated", "claim-player-durable", "claim-receipt-durable", "claim-receipt-write-failure");
    static final Set<String> STAGES = java.util.stream.Stream.concat(CLAIM_STAGES.stream(), java.util.stream.Stream.of(
            "victory-replace", "victory-intent-durable", "victory-capture-intent", "victory-ledger-durable",
            "victory-contract-durable", "victory-stand-durable", "victory-receipt-durable"))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private NativeBlackVictoryVerification() { }

    static void prepare(ServerPlayer owner, ServerPlayer stranger, BladeStandEntity stand, ItemStack original,
                        CompoundTag expected, BlackFoxReturnPoint point, Path fixture) throws IOException {
        var server = owner.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        var ownerId = owner.getUUID();
        var grant = stand.getUUID();
        require(com.maidweapon.port.recovery.NativeCheckpointService.checkpoint(server) > 0,
                "save the original White Fox eligibility before injecting a hard stop");
        var origin = point.arena();
        var arena = server.getLevel(BlackFoxReturnPoint.ARENA);
        require(arena != null, "real challenge dimension");
        FoxChallengeArena.build(arena, origin);
        var challenger = new FakePlayer(arena, owner.getGameProfile());
        var foreign = new FakePlayer(arena, stranger.getGameProfile());
        var spawn = FoxChallengeArena.bossSpawn(origin);
        challenger.moveTo(spawn.getX() + .5, spawn.getY(), spawn.getZ() - 3.5, 0, 0);
        foreign.moveTo(challenger.getX() + 1, challenger.getY(), challenger.getZ(), 0, 0);
        challenger.setItemInHand(InteractionHand.MAIN_HAND, NativeSlashBladeSupport.newWhite(arena.registryAccess()));

        require(escrow.begin(owner, stand.getPos(), stand, point), "loss fixture reservation");
        require(BlackFoxBossCompat.spawnTrial(challenger, origin) != null, "loss fixture encounter");
        BlackFoxEncounters.stop(challenger);
        escrow.settle(server, ownerId);
        require(exactBlade(stand, original) && NativeContractStore.get(server).inspect(NativeContractStore.intrinsicMaid(grant)) == null,
                "loss returns untouched original with no recognition");
        require(escrow.begin(owner, stand.getPos(), stand, point), "re-entry after loss");
        var boss = BlackFoxBossCompat.spawnTrial(challenger, origin);
        require(boss != null, "victory encounter");
        var reconnect = new FakePlayer(arena, challenger.getGameProfile());
        reconnect.moveTo(challenger.getX(), challenger.getY(), challenger.getZ(), 0, 0);
        require(BlackFoxBossCompat.spawnTrial(reconnect, origin) == null, "duplicate encounter for the same reservation");
        var operation = NativeBlackFoxEscrow.marker(stand);

        var guest = new FakePlayer(arena, new com.mojang.authlib.GameProfile(UUID.fromString("03e3aec2-3383-4f99-b7ae-0fb5bc4dbd80"), "VoidCrashGuest"));
        guest.moveTo(challenger.getX() - 1, challenger.getY(), challenger.getZ(), 0, 0);
        BlackFoxEncounters.addGuests(boss, java.util.List.of(guest));
        require(BlackFoxEncounters.member(boss, guest), "admitted guest is in the real encounter");
        advanceToVoid(boss, guest);
        var hit = guest.damageSources().playerAttack(guest);
        var finalTarget = boss.getUUID();
        require(!boss.hurt(foreign.damageSources().playerAttack(foreign), 2000)
                && !escrow.confirmVictory(server, foreign.getUUID(), operation, boss.getUUID(), finalTarget)
                && !escrow.confirmVictory(server, ownerId, operation, UUID.randomUUID(), finalTarget),
                "wrong owner and encounter cannot settle");
        expected.putUUID("victory_operation", operation);
        expected.putUUID("encounter", boss.getUUID());
        // The receipt's historical field name also holds the final-form actor ID.
        expected.putUUID("core", finalTarget);
        expected.put("white_carrier", owner.getMainHandItem().save(owner.registryAccess()));
        NativeBlackEscrowCrashVerification.saveFixture(fixture, expected);
        boss.invulnerableTime = 0;
        require(boss.hurt(hit, 2000) && BlackFoxEncounters.defeated(boss)
                && boss.shadowPattern() == BlackFoxShadowPattern.RELEASE && boss.isAlive(),
                "real final-form damage commits victory and rescues the living fox");
        require(!boss.hurt(hit, 2000)
                && !escrow.confirmVictory(server, ownerId, operation, boss.getUUID(), UUID.randomUUID())
                && escrow.confirmVictory(server, ownerId, operation, boss.getUUID(), finalTarget)
                && !escrow.retry(server, foreign.getUUID()), "same-tick replay cannot replace a committed victory");
        LogUtils.getLogger().info("NATIVE_BLACK_VOID_VICTORY_PASS: final form, unchanged loss, re-entry, replay and foreign rejection");
        BlackFoxEncounters.stop(challenger);
        escrow.settle(server, ownerId);
        if (CLAIM_STAGES.contains(expected.getString("crash_stage"))) {
            var recognized = BlackFoxVictoryCapture.carrier(grant,
                    BlackFoxVictoryCapture.reference(ownerId, grant, operation), original);
            require(exactBlade(stand, recognized) && !escrow.pickup(stranger, stand, true, true),
                    "foreign player cannot start claim");
            for (int slot = 0; slot < 36; slot++)
                owner.getInventory().setItem(slot, new ItemStack(net.minecraft.world.item.Items.STICK, 64));
            require(!escrow.pickup(owner, stand, true, true) && exactBlade(stand, recognized),
                    "full inventory leaves the exact original on its stand");
            owner.getInventory().clearContent();
            require(!escrow.pickup(owner, stand, true, false) && exactBlade(stand, recognized),
                    "closed trial blocks a new claim with no changes");
            owner.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.STICK, 17));
            boolean claimed = escrow.pickup(owner, stand, true, true);
            if ("claim-receipt-write-failure".equals(expected.getString("crash_stage"))) {
                require(!claimed && stand.getItem().isEmpty() && !escrow.playerClaimed(ownerId)
                        && NativeBlackFoxEscrow.isHomeCarrier(owner.getInventory().getItem(0)),
                        "a failed receipt replacement must leave the sole confirmed player blade intact");
                NativeBlackEscrowCrashVerification.halt("claim-receipt-write-failure");
            }
            throw new IllegalStateException("Claim crash fixture returned without halting");
        }
    }

    /** Accelerates the cinematics only in fixtures; final strike remains real damage. */
    static void advanceToVoid(BlackFoxBossEntity boss, ServerPlayer attacker) {
        var hit = attacker.damageSources().playerAttack(attacker);
        boss.setHealth(boss.getMaxHealth() * .49f);
        boss.shadowFight().tick(BlackFoxEncounters.player(boss));
        require(boss.shadowPattern() == BlackFoxShadowPattern.UNBOUND && boss.shadowUnbound(),
                "stage one opens the domain without victory");
        boss.shadowFight().phase(BlackFoxShadowPattern.IDLE);
        require(boss.hurt(hit, 2000) && boss.shadowPattern() == BlackFoxShadowPattern.DEVOUR
                && boss.shadowVoid() && !boss.voidCombat() && !BlackFoxEncounters.defeated(boss),
                "stage two opens the swallow cinematic without victory");
        require(!boss.hurt(hit, 2000) && !boss.shadowFight().advanceDevour(BlackFoxVoidBeat.END - 1)
                && boss.shadowFight().advanceDevour(BlackFoxVoidBeat.END) && boss.voidCombat(),
                "only the fully manifested Void Fox can be defeated");
    }

    static int recover(ServerLevel level, BladeStandEntity stand, ServerPlayer owner, ServerPlayer stranger,
                       ItemStack original, CompoundTag expected, Path fixture) throws IOException {
        var server = level.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        var stage = expected.getString("crash_stage");
        var operation = expected.getUUID("victory_operation");
        var ownerId = owner.getUUID();
        var grant = stand.getUUID();
        var ref = BlackFoxVictoryCapture.reference(ownerId, grant, operation);
        if (CLAIM_STAGES.contains(stage)) return recoverClaim(owner, stranger, stand, original, expected, fixture);
        boolean won = !"victory-replace".equals(stage);
        boolean replay = expected.getBoolean("settled");
        require(!escrow.retry(server, stranger.getUUID()), "foreign restart request");
        if (escrow.pending(ownerId)) {
            require(!replay && interact(stranger, stand).isCanceled() && escrow.pending(ownerId),
                    "foreign stand interaction cannot recover a victory");
            require(interact(owner, stand).isCanceled(), "owner recovery consumes the interaction");
        }
        require(!escrow.pending(ownerId) && !escrow.locked(stand) && operation.equals(NativeBlackFoxEscrow.marker(stand)),
                "terminal custody points to the exact original stand");
        var ticket = receipt(fixture, operation);
        require(ticket.getBoolean("returned") && ownerId.equals(ticket.getUUID("owner"))
                && grant.equals(ticket.getUUID("stand")), "durable receipt for the exact owner and stand");
        var store = NativeContractStore.get(server);
        if (won) {
            var proof = ticket.getCompound("victory");
            require(expected.getUUID("encounter").equals(proof.getUUID("encounter"))
                    && expected.getUUID("core").equals(proof.getUUID("core")), "encounter and core provenance");
            require(exactBlade(stand, BlackFoxVictoryCapture.carrier(grant, ref, original)),
                    "exact original with only native recognition components");
            var blade = stand.getItem();
            var plain = blade.copy();
            plain.remove(PortDataTypes.BLACK_FOX_HOME.get());
            plain.remove(PortDataTypes.CONTRACT_CHANNELS.get());
            require(ItemStack.isSameItemSameComponents(plain, original), "all original components including SlashBlade state survive");
            require(ref.equals(NativeChannelService.selected(server, ownerId, blade))
                    && NativeChannelService.selected(server, stranger.getUUID(), blade) == null,
                    "native authority recognizes exactly the owner after restart");
            var moved = blade.copy();
            moved.set(PortDataTypes.BLACK_FOX_HOME.get(), UUID.randomUUID());
            require(NativeChannelService.selected(server, ownerId, moved) == null, "wrong original home marker");
            require(store.originMatches(ref.maid(), java.util.Optional.of(BlackFoxVictoryCapture.ID))
                    && store.readStored(ref).getString("model_id").equals(FoxModelPackBootstrap.BLACK_MODEL)
                    && NativeTransferJournal.get(server).read(ref.maid()).getBoolean("saved_checkpoint"),
                    "Black Fox's native stored snapshot and durable transfer checkpoint");
            require(interact(stranger, stand).isCanceled() && interact(owner, stand).isCanceled(),
                    "player pickup remains gated");
            owner.setItemInHand(InteractionHand.MAIN_HAND,
                    ItemStack.parse(level.registryAccess(), expected.getCompound("white_carrier")).orElseThrow());
            com.maidweapon.port.fox.NativeFoxGrowthVerification.held(owner,stranger,owner.getMainHandItem(),true);
            com.maidweapon.port.network.NativeFoxTooltipVerification.check(owner,stranger,owner.getMainHandItem(),
                    com.maidweapon.port.network.ContractTooltipSnapshot.Kind.WHITE,true);
            require(NativeBlackFoxEscrow.whiteEligible(owner, owner.getMainHandItem()), "owner can otherwise attempt a new ritual");
            stand.setItem(original.copy());
            require(!escrow.canBegin(owner, stand.getPos(), stand) && !escrow.retry(server, ownerId),
                    "an already won stand cannot issue a second contract or return");
            stand.setItem(blade);
            if (!replay && "victory-receipt-durable".equals(stage)) {
                NativeBlackSwordArtVerification.start(owner, stranger, blade, stand.getPos());
            }
            var replacement = BladeStandEntity.createInstanceFromPos(level, stand.getPos(),
                    net.minecraft.core.Direction.NORTH, stand.currentType);
            replacement.setItem(original.copy());
            require(level.addFreshEntity(replacement), "publish a second native stand in the disposable fixture");
            try {
                require(!escrow.locked(replacement) && !escrow.canBegin(owner, stand.getPos(), replacement),
                        "the same winner cannot start a second recognition on another stand");
            } finally {
                replacement.discard();
            }
        } else {
            require(!ticket.contains("victory") && exactBlade(stand, original) && store.inspect(ref.maid()) == null
                    && NativeTransferJournal.get(server).preparedCapture(ref, operation) == null,
                    "crash before victory commit returns the unchanged original with no identity");
        }
        var entries = store.save(new CompoundTag(), level.registryAccess()).getCompound("records");
        long identities = entries.getAllKeys().stream().filter(key -> BlackFoxVictoryCapture.ID.toString()
                .equals(entries.getCompound(key).getString("origin"))).count();
        require(identities == (won ? 1 : 0), "exactly one native Black Fox identity after all attempts");
        verifyNoReplay(owner, stand, escrow);
        expected.putBoolean("settled", true);
        NativeBlackEscrowCrashVerification.saveFixture(fixture, expected);
        LogUtils.getLogger().info(replay ? "NATIVE_BLACK_ESCROW_CRASH_REPLAY_PASS {}"
                : "NATIVE_BLACK_ESCROW_CRASH_RECOVERY_PASS {}", stage);
        if (won) LogUtils.getLogger().info("NATIVE_BLACK_VICTORY_OWNER_PASS {}: exact blade and stable native owner, SA unchanged", stage);
        return 1;
    }

    private static int recoverClaim(ServerPlayer owner, ServerPlayer stranger, BladeStandEntity stand, ItemStack source,
                                    CompoundTag expected, Path fixture) throws IOException {
        var server = owner.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        var op = expected.getUUID("victory_operation");
        var ref = BlackFoxVictoryCapture.reference(owner.getUUID(), stand.getUUID(), op);
        var recognized = BlackFoxVictoryCapture.carrier(stand.getUUID(), ref, source);
        var delivery = recognized.copy();
        mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(delivery).orElseThrow()
                .setSlashArtsKey(com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.ABILITY);
        var stage = expected.getString("crash_stage");
        boolean replay = expected.getBoolean("settled");
        boolean complete = escrow.playerClaimed(owner.getUUID());
        boolean beforeIntent = stage.equals("claim-replace");
        var data = NbtIo.readCompressed(BlackFoxPlayerCheckpoint.file(owner), NbtAccounter.create(BlackFoxPlayerCheckpoint.MAX_BYTES));
        owner.load(data); // Disposable FakePlayer simulates vanilla reading this native file after restart.
        boolean hadBlade = ItemStack.isSameItemSameComponents(owner.getInventory().getItem(0), delivery);
        require(complete == (replay || stage.equals("claim-receipt-durable")), "exact persisted claim state");
        require(hadBlade == (complete || stage.equals("claim-player-durable") || stage.equals("claim-receipt-write-failure")), "native player save at the boundary");
        require(!escrow.pickup(stranger, stand, true, true), "foreign restart cannot claim");
        if (!complete) {
            if (beforeIntent) require(exactBlade(stand, recognized), "undurable intent leaves the blade at the original stand");
            if (!beforeIntent) require(!NativeBlackFoxEscrow.permitsCarrier(server, owner.getUUID(), delivery),
                    "pending delivery is not authorized as a usable carrier");
            require(escrow.pickup(owner, stand, true, beforeIntent), "exact owner resumes a proven handoff after reboot");
        }
        require(escrow.playerClaimed(owner.getUUID()) && stand.getItem().isEmpty()
                && !escrow.pickup(owner, stand, true, true), "committed claim never grants a second original");
        require(owner.getInventory().getItem(0).getCount() == 1
                && ItemStack.isSameItemSameComponents(owner.getInventory().getItem(0), delivery)
                && owner.getInventory().getItem(1).is(net.minecraft.world.item.Items.STICK)
                && owner.getInventory().getItem(1).getCount() == 17
                && ref.equals(NativeChannelService.selected(server, owner.getUUID(), owner.getInventory().getItem(0))),
                "unlocked original, sole native authority, adjacent inventory untouched");
        int count = 0;
        for (int i = 0; i < owner.getInventory().getContainerSize(); i++) if (NativeBlackFoxEscrow.isHomeCarrier(owner.getInventory().getItem(i))) count++;
        require(count == 1, "exactly one delivered original in native inventory");
        var claim = receipt(fixture, op).getCompound("claim");
        require(claim.getBoolean("delivered") && claim.getInt("slot") == 0, "terminal disk receipt");
        expected.putBoolean("settled", true);
        NativeBlackEscrowCrashVerification.saveFixture(fixture, expected);
        LogUtils.getLogger().info(replay ? "NATIVE_BLACK_ESCROW_CRASH_REPLAY_PASS {}"
                : "NATIVE_BLACK_ESCROW_CRASH_RECOVERY_PASS {}", stage);
        LogUtils.getLogger().info("NATIVE_BLACK_PICKUP_PASS {}: exact native owner inventory, SA unlock, foreign/full/replay denied",stage);
        return 1;
    }

    private static CompoundTag receipt(Path fixture, UUID operation) throws IOException {
        var ledger = NbtIo.readCompressed(fixture.getParent().resolve(NativeBlackFoxEscrow.JOURNAL_FILE),
                NbtAccounter.create(32L * 1024 * 1024));
        var matches = ledger.getList("tickets", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(ticket -> operation.equals(ticket.getUUID("operation"))).toList();
        require(matches.size() == 1, "one and only one receipt");
        return matches.getFirst();
    }
}
