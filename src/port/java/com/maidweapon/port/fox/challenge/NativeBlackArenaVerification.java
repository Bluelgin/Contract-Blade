package com.maidweapon.port.fox.challenge;

import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;

/** Verify migrated foundation only: no player entry, combat entity or rewards. */
public final class NativeBlackArenaVerification{
    public static void run(MinecraftServer server){
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("maid_weapon:fox_challenge")));
        require(level!=null,"challenge dimension");
        var saved=FoxChallengeSavedData.get(server);
        var player=UUID.randomUUID();
        int cell=saved.cell(player),other=saved.cell(UUID.randomUUID());
        require(cell!=other&&saved.cell(player)==cell,"allocation");
        var decoded=FoxChallengeSavedData.load(saved.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
        require(decoded.cell(player)==cell,"allocation persistence");
        var origin=FoxChallengeArena.origin(cell);
        FoxChallengeArena.build(level,origin);
        require(!level.isEmptyBlock(origin)&&level.getBlockState(origin.offset(FoxChallengeArena.RADIUS,3,0)).is(Blocks.BARRIER),"actual arena geometry");
        require(FoxChallengeArena.contains(origin,origin.getX()+.5,origin.getY()+1,origin.getZ()+.5),"inside geometry");
        require(!FoxChallengeArena.contains(origin,origin.getX()+FoxChallengeArena.SPACING,origin.getY()+1,origin.getZ()+.5),"foreign cell isolation");
        var edit=origin.offset(2,1,2);level.setBlockAndUpdate(edit,Blocks.DIAMOND_BLOCK.defaultBlockState());
        FoxChallengeArena.build(level,origin);
        require(level.getBlockState(edit).is(Blocks.DIAMOND_BLOCK),"arena rebuilt on second visit");
        level.removeBlock(edit,false);
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_ARENA_PASS: dimension, allocated isolated cells, native codec, actual original geometry, non-destructive second build");
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("Native black arena fixture: "+message);}
    private NativeBlackArenaVerification(){}
}
