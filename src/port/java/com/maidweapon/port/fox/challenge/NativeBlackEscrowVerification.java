package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Exercises the reserved blade and refund in the disposable SlashBlade server, with no challenge entry. */
public final class NativeBlackEscrowVerification {
    public static void prepare(ServerPlayer owner, ServerPlayer stranger, BlockPos shrine, BladeStandEntity shrineStand)
            throws IOException {
        var level = owner.serverLevel();
        var file = fixture(level);
        require(Files.notExists(file), "use a fresh disposable world");
        var anchor = shrine.offset(NativeShrineRitualSites.BLACK_STAND);
        level.getChunkAt(anchor);
        var stand = BladeStandEntity.createInstanceFromPos(level, anchor, Direction.NORTH, shrineStand.currentType);
        require(stand.getPos().equals(anchor) && level.addFreshEntity(stand), "publish native stand at ritual anchor");
        owner.moveTo(stand.getX() + 1, stand.getY(), stand.getZ(), 0, 0);
        stranger.moveTo(stand.getX() + 1, stand.getY(), stand.getZ(), 0, 0);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, owner.getMainHandItem().copy());

        var blade = NativeSlashBladeSupport.newBlack(level.registryAccess());
        require(!blade.isEmpty(), "locked SlashBlade contains the black blade");
        blade.set(DataComponents.CUSTOM_NAME, Component.literal("Escrow fixture original"));
        stand.setItem(blade.copy());
        var server = level.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        var ownerId = owner.getUUID();
        var strangerId = stranger.getUUID();
        require(!escrow.begin(stranger, anchor, stand) && exactBlade(stand, blade), "reject foreign White Fox");
        if (NativeBlackEscrowCrashVerification.requested()) {
            NativeBlackEscrowCrashVerification.prepare(owner, stranger, stand, blade, file);
            throw new IllegalStateException("Crash fixture returned without terminating the server");
        }
        require(escrow.begin(owner, anchor, stand) && stand.getItem().isEmpty()
                && escrow.pending(ownerId) && escrow.locked(stand), "one original blade in custody");
        require(!escrow.begin(owner, anchor, stand) && !escrow.retry(server, ownerId), "reject repeat and active refund");
        require(interact(stranger, stand).isCanceled(), "block foreign stand interaction");
        stand.hurt(stranger.damageSources().playerAttack(stranger), 1);
        require(!stand.isRemoved() && stand.getItem().isEmpty() && escrow.pending(ownerId),
                "foreign attack cannot destroy the locked empty stand");
        require(!escrow.retry(server, strangerId) && stand.getItem().isEmpty(), "reject foreign refund");

        stand.setItem(new ItemStack(Items.STICK));
        escrow.settle(server, ownerId);
        require(stand.getItem().is(Items.STICK) && escrow.pending(ownerId), "preserve occupied destination");
        stand.setItem(ItemStack.EMPTY);
        require(escrow.retry(server, ownerId) && exactBlade(stand, blade) && !escrow.pending(ownerId),
                "return the unchanged original to the observed stand");
        var returned = stand.getItem();
        stand.setItem(ItemStack.EMPTY);
        escrow.settle(server, ownerId);
        require(!escrow.retry(server, ownerId) && stand.getItem().isEmpty(), "settled ticket cannot mint another blade");

        stand.setItem(returned);
        var arena = FoxChallengeArena.origin(FoxChallengeSavedData.get(server).durableCell(server, ownerId));
        var point = new BlackFoxReturnPoint(level.dimension(), owner.getX(), owner.getY(), owner.getZ(), 41, -13, arena);
        var foreignPoint = new BlackFoxReturnPoint(level.dimension(), owner.getX() + 128, owner.getY(),
                owner.getZ(), 41, -13, arena);
        require(!escrow.begin(owner, anchor, stand, foreignPoint) && exactBlade(stand, blade),
                "return point outside the shrine rejected before moving the blade");
        require(escrow.begin(owner, anchor, stand, point) && stand.getItem().isEmpty()
                && point.equals(escrow.returnPoint(ownerId)) && escrow.returnPoint(strangerId) == null,
                "reserve the original and its owner's exact standing coordinates before restart");
        var chunk = new ChunkPos(anchor);
        level.setChunkForced(chunk.x, chunk.z, true);
        var expected = new CompoundTag();
        expected.putUUID("owner", ownerId);
        expected.putUUID("stranger", strangerId);
        expected.putUUID("stand", stand.getUUID());
        expected.putLong("anchor", anchor.asLong());
        expected.put("blade", blade.save(level.registryAccess()));
        expected.put("return", point.save());
        NbtIo.writeCompressed(expected, file);
        LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_PREPARED: owner isolation, repeat rejection, occupied stand and exact refund; active ticket saved for restart");
    }

    public static int restart(ServerLevel level) {
        try {
            var expected = NbtIo.readCompressed(fixture(level), NbtAccounter.create(2L * 1024 * 1024));
            var anchor = BlockPos.of(expected.getLong("anchor"));
            level.getChunkAt(anchor);
            // Loading the block chunk does not wait for its separately stored entities.
            if (!level.areEntitiesLoaded(ChunkPos.asLong(anchor))) {
                LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_WAITING: original stand entity chunk is loading");
                return 0;
            }
            var entity = level.getEntity(expected.getUUID("stand"));
            require(entity instanceof BladeStandEntity, "original stand reloaded");
            var stand = (BladeStandEntity) entity;
            var blade = ItemStack.parse(level.registryAccess(), expected.getCompound("blade")).orElseThrow();
            var server = level.getServer();
            var escrow = NativeBlackFoxEscrow.get(server);
            var ownerId = expected.getUUID("owner");
            var stranger = new FakePlayer(level, new GameProfile(expected.getUUID("stranger"), "EscrowStranger"));
            var owner = new FakePlayer(level, new GameProfile(ownerId, "EscrowOwner"));
            require(stand.getPos().equals(anchor), "original stand anchor survives restart");
            if (expected.contains("crash_stage")) {
                return NativeBlackEscrowCrashVerification.recover(level, stand, owner, stranger, blade, expected, fixture(level));
            }
            var point = BlackFoxReturnPoint.load(expected.getCompound("return"));
            var cells = FoxChallengeSavedData.get(server);
            require(cells.owns(ownerId, point.arenaIndex()) && !cells.owns(stranger.getUUID(), point.arenaIndex())
                    && cells.cell(stranger.getUUID()) != point.arenaIndex(),
                    "durable arena keeps the original owner and cannot be reallocated after restart");
            require(point.equals(escrow.returnPoint(ownerId)) && escrow.returnPoint(stranger.getUUID()) == null
                    && !BlackFoxChallengeTravel.returnToShrine(owner),
                    "return state persisted across reboot and does not move a player already outside");
            if (expected.getBoolean("settled")) {
                require(!escrow.pending(ownerId) && !escrow.locked(stand) && exactBlade(stand, blade),
                        "settlement and original persist across reboot");
                verifyNoReplay(owner, stand, escrow);
                LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_SETTLED_PASS: cleared ticket cannot refund again after another restart");
                return 1;
            }
            require(stand.getItem().isEmpty() && escrow.pending(ownerId),
                    "same empty stand and persistent ticket after restart");
            require(interact(stranger, stand).isCanceled() && stand.getItem().isEmpty() && escrow.pending(ownerId),
                    "foreign interaction cannot recover an interrupted ticket");
            interact(owner, stand);
            require(exactBlade(stand, blade) && !escrow.pending(ownerId) && !escrow.locked(stand),
                    "owner interaction recovers the exact original after restart");
            verifyNoReplay(owner, stand, escrow);
            expected.putBoolean("settled", true);
            NbtIo.writeCompressed(expected, fixture(level));
            LogUtils.getLogger().info("NATIVE_BLACK_ESCROW_RESTART_PASS: exact owner refund and return point after a clean restart, no foreign or repeated refund");
            return 1;
        } catch (Exception failure) {
            LogUtils.getLogger().error("NATIVE_SHRINE_FAIL: black fox escrow restart", failure);
            return 0;
        }
    }

    static void verifyNoReplay(ServerPlayer owner, BladeStandEntity stand, NativeBlackFoxEscrow escrow) {
        var returned = stand.getItem();
        stand.setItem(ItemStack.EMPTY);
        interact(owner, stand);
        require(!escrow.retry(owner.getServer(), owner.getUUID()) && stand.getItem().isEmpty(),
                "repeat refund cannot recreate a blade after collection");
        stand.setItem(returned);
    }

    static PlayerInteractEvent.EntityInteract interact(ServerPlayer player, BladeStandEntity stand) {
        player.moveTo(stand.getX() + 1, stand.getY(), stand.getZ(), 0, 0);
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand));
    }

    static boolean exactBlade(BladeStandEntity stand, ItemStack expected) {
        return stand.getItem().getCount() == 1 && ItemStack.isSameItemSameComponents(stand.getItem(), expected);
    }

    private static Path fixture(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("contract-port-black-escrow-fixture.nbt");
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Black Fox escrow fixture: " + message);
    }

    private NativeBlackEscrowVerification() { }
}
