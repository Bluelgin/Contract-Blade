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
@Mixin(targets = "com.tacz.guns.api.item.gun.AbstractGunItem", remap = false)
public abstract class TaczAmmoInventoryMixin {

    @WrapOperation(method = {"canReload", "hasInventoryAmmo"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getCapability(Lnet/neoforged/neoforge/capabilities/EntityCapability;Ljava/lang/Object;)Ljava/lang/Object;"), require = 2)
    private Object contractblade$inventory(LivingEntity shooter, EntityCapability<?, ?> cap, Object ctx,
                                            Operation<Object> original) {
        return NativeTaczProjection.ammoCapability(shooter, original.call(shooter, cap, ctx));
    }
}
