package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Persist the authored shrine origin even after the offering is taken. */
public final class NativeShrineRitualSites extends SavedData{
    public static final BlockPos WHITE_STAND=new BlockPos(23,4,26),BLACK_STAND=new BlockPos(23,6,39);
    private final Set<BlockPos> origins=new HashSet<>();
    public static NativeShrineRitualSites get(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(NativeShrineRitualSites::new,NativeShrineRitualSites::load,null),"maid_weapon_native_shrine_sites");
    }
    public static void observe(ItemFrame frame){
        if(frame.level() instanceof ServerLevel level&&NativeSlashBladeSupport.isStand(frame)
            &&frame.getTags().contains(NativeShrineOffering.STAND_TAG)){
            var data=get(level);
            if(data.origins.add(frame.getPos().subtract(WHITE_STAND)))data.setDirty();
        }
    }
    public static List<BlockPos> nearby(ServerLevel level,BlockPos pos){
        Vec3 min=Vec3.atLowerCornerOf(pos.offset(-24,-16,-24)),max=Vec3.atLowerCornerOf(pos.offset(25,17,25));
        level.getEntitiesOfClass(ItemFrame.class,new AABB(min,max),f->f.getTags().contains(NativeShrineOffering.STAND_TAG)).forEach(NativeShrineRitualSites::observe);
        var out=new ArrayList<BlockPos>();
        for(var origin:get(level).origins){
            var anchor=origin.offset(BLACK_STAND);
            if(anchor.distSqr(pos)<=64&&level.hasChunkAt(anchor)&&level.getBlockState(anchor.below()).is(Blocks.POLISHED_BLACKSTONE_BRICKS))out.add(anchor);
        }
        return List.copyOf(out);
    }
    private static NativeShrineRitualSites load(CompoundTag tag,HolderLookup.Provider lookup){
        var data=new NativeShrineRitualSites();
        for(long packed:tag.getLongArray("origins"))data.origins.add(BlockPos.of(packed));return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        tag.putLongArray("origins",origins.stream().mapToLong(BlockPos::asLong).toArray());return tag;
    }
}
