package com.maidweapon.port.mixin;

import com.maidweapon.port.fox.shrine.NativeFoxMaterialProtection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NeoForge custom ingredients (including SlashBlade) are wrapped by Ingredient.test. */
@Mixin(value=Ingredient.class,remap=false)
public abstract class FoxIngredientProtectionMixin {
    @Inject(method="test(Lnet/minecraft/world/item/ItemStack;)Z",at=@At("HEAD"),cancellable=true)
    private void maidWeapon$protectFox(ItemStack stack,CallbackInfoReturnable<Boolean> result){
        if(NativeFoxMaterialProtection.protectedStack(stack))result.setReturnValue(false);
    }
}
