package com.maidweapon.port.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.maidweapon.port.recovery.NativeRecoveryPhoto;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The terminal discard in ItemEntity.hurt, after the foreign onDestroyed callback.
 * Never uses an event, generic remove hook, normal pickup, despawn or unload. */
@Mixin(ItemEntity.class)
public abstract class NativeDroppedBreakPhotoMixin {
    @WrapOperation(method="hurt",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/item/ItemEntity;discard()V"))
    private void contractBlade$verifiedDroppedBreak(ItemEntity entity,Operation<Void> original,
            @Local(argsOnly=true) DamageSource source){
        var receipt=NativeRecoveryPhoto.prepareDropped(entity,source);
        original.call(entity);
        NativeRecoveryPhoto.consumedDropped(receipt,entity);
    }
}
