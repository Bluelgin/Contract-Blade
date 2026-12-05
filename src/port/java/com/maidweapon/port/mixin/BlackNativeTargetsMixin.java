package com.maidweapon.port.mixin;

import com.maidweapon.port.fox.challenge.NativeBlackCombatScope;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Pseudo
@Mixin(targets="mods.flammpfeil.slashblade.util.TargetSelector",remap=false)
public abstract class BlackNativeTargetsMixin{
    @Inject(method="getTargettableEntitiesWithinAABB(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;D)Ljava/util/List;",at=@At("HEAD"),cancellable=true)
    private static void contractBlade$melee(Level level,LivingEntity attacker,AABB bounds,double reach,CallbackInfoReturnable<List<Entity>> ci){
        var targets=NativeBlackCombatScope.targets(attacker,bounds,reach);
        if(targets!=null)ci.setReturnValue(new java.util.ArrayList<>(targets));
    }
    @Inject(method="getTargettableEntitiesWithinAABB(Lnet/minecraft/world/level/Level;DLnet/minecraft/world/entity/Entity;)Ljava/util/List;",at=@At("HEAD"),cancellable=true)
    private static void contractBlade$projectile(Level level,double reach,Entity source,CallbackInfoReturnable<List<Entity>> ci){
        var targets=NativeBlackCombatScope.targets(source,source.getBoundingBox().inflate(reach),0);
        if(targets!=null)ci.setReturnValue(new java.util.ArrayList<>(targets));
    }
}
