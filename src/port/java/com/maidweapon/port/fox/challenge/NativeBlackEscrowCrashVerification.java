package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.exactBlade;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.interact;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.verifyNoReplay;

import com.maidweapon.port.storage.DurableNbtFile;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Opt-in disposable server faults. An armed boundary halts the actual server VM without the shutdown hook. */
final class NativeBlackEscrowCrashVerification {
    private static final Set<String> STAGES = Set.of("source-durable", "intent-replace", "intent-renamed", "intent-durable",
            "capture-mutated", "capture-durable", "refund-mutated", "refund-durable", "receipt-replace", "receipt-renamed",
            "receipt-durable", "intent-write-failure", "receipt-write-failure", "unknown-marker", "returned-marker-rollback");
    private static final WeakHashMap<MinecraftServer, String> ARMED = new WeakHashMap<>();

    private NativeBlackEscrowCrashVerification() { }

    static boolean requested() {
        return (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")) && com.maidweapon.port.NativeBuildProfile.property("contractblade.escrowCrash") != null;
    }

    static void prepare(ServerPlayer owner, ServerPlayer stranger, BladeStandEntity stand, ItemStack blade, Path file)
            throws IOException {
        String stage = com.maidweapon.port.NativeBuildProfile.property("contractblade.escrowCrash");
        require(STAGES.contains(stage) || NativeBlackVictoryVerification.STAGES.contains(stage), "unknown crash stage");
        var server = owner.getServer();
        var level = owner.serverLevel();
        // Protect the zero/one global identity assertions against any unrelated
        // successful Black Fox fixture contaminating a crash-only world.
        var records = com.maidweapon.port.storage.NativeContractStore.get(server)
                .save(new CompoundTag(), level.registryAccess()).getCompound("records");
        require(records.getAllKeys().stream().noneMatch(key -> BlackFoxVictoryCapture.ID.toString()
                .equals(records.getCompound(key).getString("origin"))), "crash scenario starts with zero existing Black Fox identities");
        LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_ISOLATED_PASS {}", stage);
        var chunk = stand.chunkPosition();
        level.setChunkForced(chunk.x, chunk.z, true);
        var expected = new CompoundTag();
        expected.putUUID("owner", owner.getUUID());
        expected.putUUID("stranger", stranger.getUUID());
        expected.putUUID("stand", stand.getUUID());
        expected.putLong("anchor", stand.getPos().asLong());
        expected.put("blade", blade.save(level.registryAccess()));
        expected.putString("crash_stage", stage);
        var arena = FoxChallengeArena.origin(FoxChallengeSavedData.get(server).durableCell(server, owner.getUUID()));
        var point = new BlackFoxReturnPoint(level.dimension(), owner.getX(), owner.getY(), owner.getZ(), -32, 14, arena);
        expected.put("return", point.save());
        saveFixture(file, expected);

        var escrow = NativeBlackFoxEscrow.get(server);
        synchronized (ARMED) {
            ARMED.put(server, stage);
        }
        if (NativeBlackVictoryVerification.STAGES.contains(stage)) {
            NativeBlackVictoryVerification.prepare(owner, stranger, stand, blade, expected, point, file);
            return;
        }
        boolean began = escrow.begin(owner, stand.getPos(), stand, point);
        if ("intent-write-failure".equals(stage)) {
            require(!began && exactBlade(stand, blade) && escrow.locked(stand), "failed intent moved the original blade");
            halt(stage);
        }
        require(began && stand.getItem().isEmpty() && escrow.pending(owner.getUUID()), "durable reservation");
        if ("unknown-marker".equals(stage)) {
            expected.putUUID("reservation", NativeBlackFoxEscrow.marker(stand));
            saveFixture(file, expected);
            stand.getPersistentData().putUUID(NativeBlackFoxEscrow.STAND_MARKER, UUID.randomUUID());
            BlackFoxStandCheckpoint.confirm(stand);
            halt(stage);
        }
        escrow.settle(server, owner.getUUID());
        if ("returned-marker-rollback".equals(stage)) {
            require(exactBlade(stand, blade) && !escrow.locked(stand), "committed returned blade");
            expected.putUUID("reservation", NativeBlackFoxEscrow.marker(stand));
            saveFixture(file, expected);
            stand.getPersistentData().remove(NativeBlackFoxEscrow.STAND_MARKER);
            BlackFoxStandCheckpoint.confirm(stand);
            halt(stage);
        }
        if ("receipt-write-failure".equals(stage)) {
            require(exactBlade(stand, blade) && escrow.pending(owner.getUUID()) && escrow.locked(stand),
                    "failed receipt released the lock or lost the original");
            halt(stage);
        }
    }

    static void armHost(ServerPlayer host, String stage) {
        if (!BlackFoxIntegratedClaimVerification.fixture(host)
                || !Set.of("claim-stand-durable","claim-player-durable").contains(stage))
            throw new IllegalArgumentException("Unsupported integrated fault fixture");
        synchronized (ARMED) { ARMED.put(host.getServer(), stage); }
    }

    static void boundary(MinecraftServer server, String boundary) {
        String stage;
        synchronized (ARMED) {
            stage = ARMED.get(server);
        }
        if (boundary.equals(stage)) halt(boundary);
        if (("intent-replace".equals(boundary) && "intent-write-failure".equals(stage))
                || ("receipt-replace".equals(boundary) && "receipt-write-failure".equals(stage))
                || ("claim-receipt-replace".equals(boundary) && "claim-receipt-write-failure".equals(stage))) {
            throw new UncheckedIOException(new IOException("Injected Black Fox journal replacement failure"));
        }
    }

    static int recover(ServerLevel level, BladeStandEntity stand, ServerPlayer owner, ServerPlayer stranger,
                       ItemStack blade, CompoundTag expected, Path fixture) throws IOException {
        String stage = expected.getString("crash_stage");
        if (NativeBlackVictoryVerification.STAGES.contains(stage)) {
            return NativeBlackVictoryVerification.recover(level, stand, owner, stranger, blade, expected, fixture);
        }
        require(STAGES.contains(stage), "unknown stored crash stage");
        var server = level.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        UUID ownerId = owner.getUUID();
        boolean preIntent = Set.of("source-durable", "intent-replace", "intent-write-failure").contains(stage);
        var point = BlackFoxReturnPoint.load(expected.getCompound("return"));
        var cells = FoxChallengeSavedData.get(server);
        require(cells.owns(ownerId, point.arenaIndex()) && !cells.owns(stranger.getUUID(), point.arenaIndex())
                && cells.cell(stranger.getUUID()) != point.arenaIndex(),
                "committed arena identity retained through the abrupt exit");
        require(java.util.Objects.equals(escrow.returnPoint(ownerId), preIntent ? null : point)
                && escrow.returnPoint(stranger.getUUID()) == null,
                "return address follows the committed intent, is owner-bound, and survives the refund");
        if (expected.getBoolean("settled")) {
            require(!escrow.pending(ownerId) && !escrow.locked(stand) && exactBlade(stand, blade),
                    "confirmed receipt and exact original after server restart");
            verifyNoReplay(owner, stand, escrow);
            LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_CRASH_REPLAY_PASS {}", stage);
            return 1;
        }

        boolean alreadyReturned = Set.of("receipt-renamed", "receipt-durable", "returned-marker-rollback").contains(stage);
        require(escrow.pending(ownerId) == !(preIntent || alreadyReturned), "unexpected open ticket after " + stage);
        require(!escrow.retry(server, stranger.getUUID()), "foreign explicit recovery");
        if (escrow.pending(ownerId)) {
            require(interact(stranger, stand).isCanceled() && escrow.pending(ownerId), "foreign stand recovery");
        }
        if ("unknown-marker".equals(stage)) {
            var journal = fixture.getParent().resolve(NativeBlackFoxEscrow.JOURNAL_FILE);
            byte[] previous = Files.readAllBytes(journal);
            require(interact(owner, stand).isCanceled() && !escrow.retry(server, ownerId)
                    && escrow.locked(stand) && escrow.pending(ownerId) && stand.getItem().isEmpty()
                    && java.util.Arrays.equals(previous, Files.readAllBytes(journal)),
                    "unknown marker must preserve the journal and reject repeated recovery");
            // Only the fixture can supply the exact independent marker evidence captured before the corruption.
            stand.getPersistentData().putUUID(NativeBlackFoxEscrow.STAND_MARKER, expected.getUUID("reservation"));
            BlackFoxStandCheckpoint.confirm(stand);
            LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_QUARANTINE_PASS {}", stage);
        }
        if ("returned-marker-rollback".equals(stage)) {
            var journal = fixture.getParent().resolve(NativeBlackFoxEscrow.JOURNAL_FILE);
            byte[] receipt = Files.readAllBytes(journal);
            require(interact(stranger, stand).isCanceled() && interact(owner, stand).isCanceled()
                    && !escrow.retry(server, ownerId) && escrow.locked(stand) && exactBlade(stand, blade)
                    && java.util.Arrays.equals(receipt, Files.readAllBytes(journal)),
                    "stale stand image cannot reopen the returned receipt");
            stand.getPersistentData().putUUID(NativeBlackFoxEscrow.STAND_MARKER, expected.getUUID("reservation"));
            BlackFoxStandCheckpoint.confirm(stand);
            LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_QUARANTINE_PASS {}", stage);
        }
        if (escrow.pending(ownerId)) require(interact(owner, stand).isCanceled(), "refund interaction is consumed");
        require(!escrow.pending(ownerId) && !escrow.locked(stand) && exactBlade(stand, blade),
                "exact original with no live ticket after " + stage);
        verifyNoReplay(owner, stand, escrow);
        expected.putBoolean("settled", true);
        saveFixture(fixture, expected);
        LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_CRASH_RECOVERY_PASS {}", stage);
        return 1;
    }

    static void saveFixture(Path file, CompoundTag tag) throws IOException {
        DurableNbtFile.replace(file, tag, 2L * 1024 * 1024, () -> { });
    }

    static void halt(String stage) {
        System.out.println("NATIVE_BLACK_ESCROW_CRASH_HALT " + stage);
        System.out.flush();
        Runtime.getRuntime().halt(86);
    }
}
