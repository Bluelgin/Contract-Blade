package com.maidweapon.port.mixin.tacz;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.maidweapon.port.compat.NativeTaczProjection;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.EntityCapability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.tacz.guns.item.ModernKineticGunScriptAPI", remap = false)
public abstract class TaczScriptAmmoMixin {
    @Shadow private ItemStack itemStack;
    @WrapOperation(method = {"consumeAmmoFromPlayer", "hasAmmoToConsume"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getCapability(Lnet/neoforged/neoforge/capabilities/EntityCapability;Ljava/lang/Object;)Ljava/lang/Object;"), require = 2)
    private Object contractblade$inventory(LivingEntity shooter, EntityCapability<?, ?> cap, Object ctx,
                                            Operation<Object> original) {
        return NativeTaczProjection.ammoCapability(shooter, original.call(shooter, cap, ctx));
    }
    @WrapMethod(method = "reduceAmmoOnce")
    private boolean contractblade$spent(Operation<Boolean> original) {
        int before = NativeTaczProjection.loaded(itemStack);
        try { return original.call(); }
        finally {
            if (before > 0) NativeTaczProjection.recordSpent(itemStack, before - NativeTaczProjection.loaded(itemStack));
        }
    }
}
