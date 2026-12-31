package com.maidweapon.port.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.maidweapon.port.recovery.NativeRecoveryPhoto;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStack.class)
public abstract class NativeVanillaBreakPhotoMixin {
    @WrapOperation(method="hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private void contractBlade$verifiedBreak(ItemStack stack,int count,Operation<Void> original,
            @Local(argsOnly=true) LivingEntity holder,
            @Share("destructionReceipt") LocalRef<NativeRecoveryPhoto.VerifiedBreak> receipt) {
        receipt.set(NativeRecoveryPhoto.prepare(stack,holder,count));
        original.call(stack,count);
    }

    /** Vanilla notifies equipment listeners after shrink. Do not publish the
     * claim until that callback returns; a retained replacement is not loss. */
    @Inject(method="hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",at=@At("RETURN"))
    private void contractBlade$afterBreak(int amount,ServerLevel level,LivingEntity holder,Consumer<Item> broken,
            CallbackInfo ci,@Share("destructionReceipt") LocalRef<NativeRecoveryPhoto.VerifiedBreak> receipt){
        NativeRecoveryPhoto.consumed(receipt.get(),(ItemStack)(Object)this);
    }

    /** Conversion can carry the exact same components into a replacement item.
     * It is deliberately not evidence of carrier destruction. */
    @WrapOperation(method="hurtAndConvertOnBreak",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
    private void contractBlade$possibleReplacement(ItemStack stack,int amount,LivingEntity entity,EquipmentSlot slot,Operation<Void> original){
        NativeRecoveryPhoto.withPossibleReplacement(()->original.call(stack,amount,entity,slot));
    }
}
