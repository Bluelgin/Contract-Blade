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
        if (!returnRoute(player, point)) return false;
        escrow.settle(server, player.getUUID());
        return true;
    }

    static boolean returnRoute(ServerPlayer player, BlackFoxReturnPoint point) {
        if (!point.contains(player)) return false;
        var level = player.getServer().getLevel(point.dimension());
        if (level == null) return false;
        if (safe(player, level, point.x(), point.y(), point.z())) {
            move(player, level, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
            return player.level() == level;
        }
        // A missing platform must not strand a party. Prefer the original shrine neighborhood.
        var at = BlockPos.containing(point.x(), point.y(), point.z());
        for (int radius=0; radius<=4; radius++) for (int dx=-radius; dx<=radius; dx++)
            for (int dz=-radius; dz<=radius; dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=radius) continue;
                for (int dy : new int[]{0,1,-1,2,-2,3,-3}) {
                    var b=at.offset(dx,dy,dz);
                    if (safe(player,level,b.getX()+.5,b.getY(),b.getZ()+.5)) {
                        move(player,level,b.getX()+.5,b.getY(),b.getZ()+.5,point.yaw(),point.pitch());
                        return player.level()==level;
                    }
                }
            }
        var spawn = player.getServer().overworld();
        var b = spawn.getSharedSpawnPos();
        if (!safe(player,spawn,b.getX()+.5,b.getY(),b.getZ()+.5)) return false;
        move(player,spawn,b.getX()+.5,b.getY(),b.getZ()+.5,spawn.getSharedSpawnAngle(),0);
        return player.level()==spawn;
    }

    static boolean safe(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        var feet = BlockPos.containing(x, y, z);
        if (level.isOutsideBuildHeight(feet) || level.isOutsideBuildHeight(feet.above())
                || !level.getWorldBorder().isWithinBounds(feet)) return false;
        level.getChunkAt(feet);
        return level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty()
                && level.noCollision(player, player.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                        .makeBoundingBox(x, y, z));
    }

    static void move(ServerPlayer player, ServerLevel level, double x, double y, double z,
                             float yaw, float pitch) {
        player.teleportTo(level, x, y, z, yaw, pitch);
        if (level.dimension().equals(player.level().dimension())) {
            player.fallDistance = 0;
            player.setDeltaMovement(Vec3.ZERO);
        }
    }
}
