package com.maidweapon.port.fox.shrine;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** Original 47x47 shrine layout and terrain rule, absent dependency = no generation. */
public final class NativeShrineStructure extends Structure {
    public static final MapCodec<NativeShrineStructure> CODEC=simpleCodec(NativeShrineStructure::new);
    public NativeShrineStructure(StructureSettings settings){super(settings);}
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context){
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()||!NativeSlashBladeSupport.loaded())return Optional.empty();
        int x=context.chunkPos().getMinBlockX(),z=context.chunkPos().getMinBlockZ();
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for(int dx:new int[]{0,23,46})for(int dz:new int[]{0,23,46}){
            int y=context.chunkGenerator().getBaseHeight(x+dx,z+dz,Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(),context.randomState());
            low=Math.min(low,y);high=Math.max(high,y);
        }
        if(high-low>6||low<=context.chunkGenerator().getSeaLevel())return Optional.empty();
        var origin=new BlockPos(x,high-1,z);
        return Optional.of(new GenerationStub(origin,builder->builder.addPiece(new NativeShrinePiece(context.structureTemplateManager(),origin))));
    }
    @Override public StructureType<?> type(){return NativeShrineWorldgen.STRUCTURE.get();}
}
