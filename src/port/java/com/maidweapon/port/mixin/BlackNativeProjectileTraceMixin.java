package com.maidweapon.port.mixin;
import com.maidweapon.port.fox.challenge.NativeBlackCombatScope;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
@Pseudo
@Mixin(targets={"mods.flammpfeil.slashblade.entity.EntitySlashEffect","mods.flammpfeil.slashblade.entity.EntityDrive","mods.flammpfeil.slashblade.entity.EntityJudgementCut"},remap=false)
public abstract class BlackNativeProjectileTraceMixin{
    @WrapMethod(method="tick")
    private void contractBlade$trace(Operation<Void> original){
        Entity self=(Entity)(Object)this;
        if(self.level().isClientSide()){original.call();return;}
        try(var ignored=NativeBlackCombatScope.traceProjectile(self)){original.call();}
        catch(RuntimeException|Error failure){throw failure;}
        catch(Exception impossible){throw new IllegalStateException(impossible);}
    }
}
