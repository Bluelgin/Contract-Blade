package com.maidweapon.port.fox.challenge;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.capability.mobeffect.CapabilityMobEffect;
import mods.flammpfeil.slashblade.entity.EntitySlashEffect;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.Level;
final class BlackFoxSlashCompat{
    static ItemStack blade(Level level){
        var stack=com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.newBlack(level.registryAccess());
        if(stack.isEmpty())throw new IllegalStateException("Missing native Black Fox named blade");
        stack.set(DataComponents.UNBREAKABLE,new Unbreakable(false));
        var state=BladeStateAccess.of(stack).orElseThrow();state.setBroken(false);state.setDamage(0);
        return stack;
    }
    static void disableStun(LivingEntity boss){
        var state=boss.getData(CapabilityMobEffect.MOB_EFFECT.get());state.setStunLimit(0);state.clearStunTimeOut();
    }
    static void slash(LivingEntity boss,float roll){
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse("slashblade:slash_effect")).orElseThrow();
        if(type.create(boss.level()) instanceof EntitySlashEffect visual){
            // Ownerless native cosmetic entity; never queries targets or applies hit effects.
            visual.setPos(boss.position().add(0,1,0));visual.setYRot(boss.getYRot());visual.setRotationRoll(roll);
            visual.setColor(0x9B46D1);visual.setDamage(0);visual.setLifetime(10);boss.level().addFreshEntity(visual);
        }
    }
    static boolean nativeSlash(Entity entity){return entity instanceof EntitySlashEffect;}
    private BlackFoxSlashCompat(){}
}
