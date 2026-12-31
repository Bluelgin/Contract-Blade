package com.maidweapon.port.mixin.tacz;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.maidweapon.port.compat.NativeTaczProjection;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.capabilities.EntityCapability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.tacz.guns.entity.shooter.LivingEntityShoot", remap = false)
public abstract class TaczShootAmmoMixin {
    @WrapOperation(method = "consumeAmmoFromPlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getCapability(Lnet/neoforged/neoforge/capabilities/EntityCapability;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object contractblade$inventory(LivingEntity shooter, EntityCapability<?, ?> cap, Object ctx,
                                            Operation<Object> original) {
        return NativeTaczProjection.ammoCapability(shooter, original.call(shooter, cap, ctx));
    }
}
