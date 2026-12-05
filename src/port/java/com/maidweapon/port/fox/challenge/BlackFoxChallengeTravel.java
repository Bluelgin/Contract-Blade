package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.Vec3;

/** Internal transport. Deliberately not connected to the shrine until encounter settlement is ready. */
final class BlackFoxChallengeTravel {
    private BlackFoxChallengeTravel() { }

    static boolean enter(ServerPlayer player, BlockPos bed, ItemFrame stand, BlackFoxReturnPoint point) {
        var server = player.getServer();
        if (!NativeSlashBladeSupport.loaded() || !player.isAlive() || player.isCreative()
                || player.isSpectator() || player.isPassenger() || !player.isSleeping()
                || player.getSleepTimer() < 20 || player.getSleepingPos().filter(bed::equals).isEmpty()
                || !point.nearBed(player, bed)) return false;
        var target = server.getLevel(BlackFoxReturnPoint.ARENA);
        if (target == null) return false;
        var escrow = NativeBlackFoxEscrow.get(server);
        if (!escrow.canBegin(player, bed, stand)) return false;
        try {
            if (!point.arena().equals(FoxChallengeArena.origin(FoxChallengeSavedData.get(server)
                    .durableCell(server, player.getUUID())))) return false;
        } catch (java.io.IOException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Black Fox travel withheld: arena not durable", failure);
            return false;
        }
        if (!safe(player, player.serverLevel(), point.x(), point.y(), point.z())) return false;
        FoxChallengeArena.build(target, point.arena());
        BlockPos entry = FoxChallengeArena.entry(point.arena());
        if (!safe(player, target, entry.getX() + .5, entry.getY(), entry.getZ() + .5)) return false;
        if (!escrow.begin(player, bed, stand, point)) return false;
        try {
            player.stopSleepInBed(true, false);
            move(player, target, entry.getX() + .5, entry.getY(), entry.getZ() + .5, 0, 0);
            return point.contains(player);
        } finally {
            if (!point.contains(player)) escrow.settle(server, player.getUUID());
        }
    }

    static boolean returnToShrine(ServerPlayer player) {
        if (!player.isAlive() || !BlackFoxReturnPoint.ARENA.equals(player.level().dimension())
                || BlackFoxEncounters.get(player) != null) return false;
        var server = player.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        var point = escrow.returnPoint(player.getUUID());
        if (point == null || !point.contains(player)
                || !FoxChallengeSavedData.get(server).owns(player.getUUID(), point.arenaIndex())) return false;
        var target = server.getLevel(point.dimension());
        if (target == null || !safe(player, target, point.x(), point.y(), point.z())) return false;
        move(player, target, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        if (!target.dimension().equals(player.level().dimension())) return false;
        escrow.settle(server, player.getUUID());
        return true;
    }

    private static boolean safe(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        var feet = BlockPos.containing(x, y, z);
        if (level.isOutsideBuildHeight(feet) || level.isOutsideBuildHeight(feet.above())
                || !level.getWorldBorder().isWithinBounds(feet)) return false;
        level.getChunkAt(feet);
        return level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty()
                && level.noCollision(player, player.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                        .makeBoundingBox(x, y, z));
    }

    private static void move(ServerPlayer player, ServerLevel level, double x, double y, double z,
                             float yaw, float pitch) {
        player.teleportTo(level, x, y, z, yaw, pitch);
        if (level.dimension().equals(player.level().dimension())) {
            player.fallDistance = 0;
            player.setDeltaMovement(Vec3.ZERO);
        }
    }
}
