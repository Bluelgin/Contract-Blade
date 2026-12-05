package com.maidweapon.port.fox.challenge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** The pre-sleep standing position, bound to the owner's specific arena. */
record BlackFoxReturnPoint(ResourceKey<Level> dimension, double x, double y, double z,
                           float yaw, float pitch, BlockPos arena) {
    static final ResourceKey<Level> ARENA = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.parse("maid_weapon:fox_challenge"));

    BlackFoxReturnPoint {
        if (dimension.equals(ARENA) || !(Math.abs(x) < 30_000_000) || !(Math.abs(z) < 30_000_000)
                || !(Math.abs(y) < 20_000) || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                || arena.getY() != FoxChallengeArena.FLOOR_Y
                || arena.getX() < 0 || arena.getZ() < 0
                || arena.getX() % FoxChallengeArena.SPACING != 0
                || arena.getZ() % FoxChallengeArena.SPACING != 0
                || arena.getX() / FoxChallengeArena.SPACING >= 4096
                || arena.getZ() / FoxChallengeArena.SPACING * 4096L
                    + arena.getX() / FoxChallengeArena.SPACING >= 1_000_000) {
            throw new IllegalArgumentException("Invalid Black Fox return point");
        }
    }

    boolean nearBed(ServerPlayer player, BlockPos bed) {
        return dimension.equals(player.level().dimension()) && bed.distToCenterSqr(x, y, z) <= 16;
    }

    int arenaIndex() {
        return arena.getZ() / FoxChallengeArena.SPACING * 4096 + arena.getX() / FoxChallengeArena.SPACING;
    }

    boolean contains(ServerPlayer player) {
        return ARENA.equals(player.level().dimension())
                && FoxChallengeArena.contains(arena, player.getX(), player.getY(), player.getZ());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("dimension", dimension.location().toString());
        tag.putDouble("x", x);
        tag.putDouble("y", y);
        tag.putDouble("z", z);
        tag.putFloat("yaw", yaw);
        tag.putFloat("pitch", pitch);
        tag.putLong("arena", arena.asLong());
        return tag;
    }

    static BlackFoxReturnPoint load(CompoundTag tag) {
        if (!tag.contains("dimension", Tag.TAG_STRING) || !tag.contains("arena", Tag.TAG_LONG)
                || !tag.contains("x", Tag.TAG_DOUBLE) || !tag.contains("y", Tag.TAG_DOUBLE)
                || !tag.contains("z", Tag.TAG_DOUBLE) || !tag.contains("yaw", Tag.TAG_FLOAT)
                || !tag.contains("pitch", Tag.TAG_FLOAT)) {
            throw new IllegalArgumentException("Malformed Black Fox return point");
        }
        return new BlackFoxReturnPoint(ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.parse(tag.getString("dimension"))),
                tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                tag.getFloat("yaw"), tag.getFloat("pitch"), BlockPos.of(tag.getLong("arena")));
    }
}
