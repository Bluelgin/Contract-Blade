package com.maidweapon.port.fox.shrine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Keep the authored stand location, replace its old 1.20 item with the actual native named blade. */
public final class NativeShrineEntityProcessor extends StructureProcessor {
    public static final NativeShrineEntityProcessor INSTANCE=new NativeShrineEntityProcessor();
    public static final MapCodec<NativeShrineEntityProcessor> CODEC=MapCodec.unit(INSTANCE);
    @Override public StructureTemplate.StructureEntityInfo processEntity(LevelReader level,BlockPos origin,
        StructureTemplate.StructureEntityInfo original,StructureTemplate.StructureEntityInfo current,
        StructurePlaceSettings settings,StructureTemplate template){
        if(!"slashblade:blade_stand_entity".equals(current.nbt.getString("id")))return current;
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()||!NativeSlashBladeSupport.loaded()
            ||!current.nbt.getList("Tags",Tag.TAG_STRING).contains(StringTag.valueOf(NativeShrineOffering.STAND_TAG)))return null;
        if(settings.getBoundingBox()!=null&&!settings.getBoundingBox().isInside(current.blockPos))return null;
        var blade=NativeSlashBladeSupport.newWhite(level.registryAccess());
        if(blade.isEmpty())return null;
        var nbt=current.nbt.copy();
        nbt.putInt("TileX",current.blockPos.getX());nbt.putInt("TileY",current.blockPos.getY());nbt.putInt("TileZ",current.blockPos.getZ());
        nbt.put("Item",blade.save(level.registryAccess()));
        return new StructureTemplate.StructureEntityInfo(current.pos,current.blockPos,nbt);
    }
    @Override protected StructureProcessorType<?> getType(){return NativeShrineWorldgen.PROCESSOR.get();}
    private NativeShrineEntityProcessor(){}
}
