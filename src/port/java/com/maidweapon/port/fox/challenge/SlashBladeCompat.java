package com.maidweapon.port.fox.challenge;
import net.minecraft.world.item.ItemStack;
final class SlashBladeCompat{
    static boolean isSlashBlade(ItemStack stack){return stack!=null&&!stack.isEmpty()&&stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade;}
    private SlashBladeCompat(){}
}
