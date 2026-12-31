package com.maidweapon.port.mixin;

import com.maidweapon.port.interior.NativeInteriorDeathRecovery;
import com.maidweapon.port.interior.NativeInteriorService;
import java.util.Collection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CommonHooks.class, remap = false)
public abstract class NativeInteriorDeathDropsMixin {
    @Inject(method = "onLivingDeath", at = @At("RETURN"))
    private static void maidWeapon$recallBeforeDrops(LivingEntity entity, DamageSource source,
            CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && entity instanceof ServerPlayer player && NativeInteriorService.inside(player))
            NativeInteriorService.death(player);
    }

    @Inject(method = "onLivingDrops", at = @At("RETURN"))
    private static void maidWeapon$afterFinalDrops(LivingEntity entity, DamageSource source,
            Collection<ItemEntity> drops, boolean hit, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ServerPlayer player)
            NativeInteriorDeathRecovery.afterDrops(player, drops, cir.getReturnValue());
    }
}
