package com.maidweapon.port.fox.shrine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Registered in both dependency combinations; generation itself is gated. */
public final class NativeShrineWorldgen {
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,"maid_weapon");
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,"maid_weapon");
    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS=DeferredRegister.create(Registries.STRUCTURE_PROCESSOR,"maid_weapon");
    public static final DeferredHolder<StructureType<?>,StructureType<NativeShrineStructure>> STRUCTURE=
        TYPES.register("shinkitsu_shrine",()->()->NativeShrineStructure.CODEC);
    public static final DeferredHolder<StructurePieceType,StructurePieceType> PIECE=
        PIECES.register("shinkitsu_shrine",()->(StructurePieceType.StructureTemplateType)NativeShrinePiece::new);
    public static final DeferredHolder<StructureProcessorType<?>,StructureProcessorType<NativeShrineEntityProcessor>> PROCESSOR=
        PROCESSORS.register("shrine_entity",()->()->NativeShrineEntityProcessor.CODEC);
    public static void register(IEventBus bus){TYPES.register(bus);PIECES.register(bus);PROCESSORS.register(bus);}
    private NativeShrineWorldgen(){}
}
