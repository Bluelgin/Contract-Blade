package com.maidweapon.port.mixin.tacz;

import com.maidweapon.port.projection.NativeProjection;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.resource.index.CommonGunIndex;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.tacz.guns.util.GunAmmoUnloadHelper", remap = false)
public abstract class TaczUnloadGuardMixin {
    @Inject(method = "unloadAmmo", at = @At("HEAD"), cancellable = true)
    private static void contractblade$unload(LivingEntity shooter, ItemStack gun, AbstractGunItem item,
                                             CommonGunIndex index, boolean chamber, int count,
                                             CallbackInfoReturnable<Integer> result) {
        // Native unloading does not distinguish paid, free and virtual balance; only the adapter can refund.
        if (NativeProjection.isCopy(gun)) result.setReturnValue(0);
    }
}
