package com.maidweapon.port.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.maidweapon.port.recovery.NativeRecoveryPhoto;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class NativeVanillaBreakPhotoMixin {
    @WrapOperation(method="hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private void contractBlade$verifiedBreak(ItemStack stack,int count,Operation<Void> original,
            @Local(argsOnly=true) LivingEntity holder) {
        var receipt=NativeRecoveryPhoto.prepare(stack,holder,count);
        original.call(stack,count);
        NativeRecoveryPhoto.consumed(receipt,stack);
    }
}
