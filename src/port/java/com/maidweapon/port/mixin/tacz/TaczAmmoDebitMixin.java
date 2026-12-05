package com.maidweapon.port.mixin.tacz;

import com.maidweapon.port.compat.TaczProjectionRuntime;
import com.maidweapon.port.projection.NativeProjection;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.tacz.guns.api.item.gun.AbstractGunItem", remap = false)
public abstract class TaczAmmoDebitMixin {
    @Inject(method = "findAndExtractDummyAmmo", at = @At("HEAD"), cancellable = true)
    private void contractblade$virtualDebit(ItemStack gun, int count, CallbackInfoReturnable<Integer> result) {
        if (NativeProjection.isCopy(gun)) result.setReturnValue(TaczProjectionRuntime.consumeDummy(gun, count));
    }

    @Inject(method = "findAndExtractInventoryAmmo", at = @At("HEAD"), cancellable = true)
    private void contractblade$debit(IItemHandler handler, ItemStack gun, int count, CallbackInfoReturnable<Integer> result) {
        if (handler instanceof TaczProjectionRuntime.AmmoView actual)
            result.setReturnValue(actual.consume(gun, count));
        else if (NativeProjection.isCopy(gun)) result.setReturnValue(0);
    }
}
