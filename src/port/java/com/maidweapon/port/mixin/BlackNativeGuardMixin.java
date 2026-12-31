package com.maidweapon.port.mixin;

import com.maidweapon.port.fox.challenge.NativeBlackGuard;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="mods.flammpfeil.slashblade.ability.Guard",remap=false)
public abstract class BlackNativeGuardMixin{
    @Inject(method="onLivingAttack",at=@At(value="INVOKE",target="Lmods/flammpfeil/slashblade/ability/Untouchable;setUntouchable(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void contractBlade$just(LivingIncomingDamageEvent event,CallbackInfo ci){NativeBlackGuard.observed(event);}
}
