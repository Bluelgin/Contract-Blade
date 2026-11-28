package com.maidweapon.port.fox.challenge;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
final class BlackFoxJudgementCompat{
    static Entity visual(Level level,Vec3 at){
        var entity=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse("slashblade:judgement_cut")).orElseThrow().create(level);
        if(entity==null)throw new IllegalStateException("Missing judgement cut visual");
        entity.setPos(at);
        // The original rift executor owns damage. No shooter is installed on the visual.
        if(entity instanceof mods.flammpfeil.slashblade.entity.EntityJudgementCut cut)cut.setColor(0xB04CE5);
        return entity;
    }
    static void purpleBlade(LivingEntity boss){BladeStateAccess.of(boss.getMainHandItem()).ifPresent(state->state.setColorCode(0xB04CE5));}
    private BlackFoxJudgementCompat(){}
}
