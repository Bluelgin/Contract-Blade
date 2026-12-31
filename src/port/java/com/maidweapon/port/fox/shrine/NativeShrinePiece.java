package com.maidweapon.port.fox.shrine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class NativeShrinePiece extends TemplateStructurePiece {
    private static final ResourceLocation TEMPLATE=ResourceLocation.parse("maid_weapon:shinkitsu_shrine");
    public NativeShrinePiece(StructureTemplateManager manager,BlockPos origin){
        super(NativeShrineWorldgen.PIECE.get(),0,manager,TEMPLATE,TEMPLATE.toString(),settings(),origin);
    }
    public NativeShrinePiece(StructureTemplateManager manager,CompoundTag tag){
        super(NativeShrineWorldgen.PIECE.get(),tag,manager,ignored->settings());
    }
    static StructurePlaceSettings settings(){
        return new StructurePlaceSettings().setRotation(Rotation.NONE)
            .setIgnoreEntities(false).addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
            .addProcessor(NativeShrineEntityProcessor.INSTANCE);
    }
    @Override protected void handleDataMarker(String marker,BlockPos pos,ServerLevelAccessor level,RandomSource random,BoundingBox bounds){}
}
