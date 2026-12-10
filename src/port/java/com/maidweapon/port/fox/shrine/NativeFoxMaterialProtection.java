package com.maidweapon.port.fox.shrine;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;

/** Standard recipe inputs and destructive workstations must not consume a resident or seal.
 * A vacant original home remains usable; no claims about third-party machines that bypass Ingredient.
 */
public final class NativeFoxMaterialProtection {
    public static boolean protectedStack(ItemStack stack){
        return stack!=null&&!stack.isEmpty()&&(NativeWhiteFoxTransfer.isSeal(stack)||NativeWhiteFoxTransfer.carriesWhite(stack));
    }
    public static void anvil(AnvilUpdateEvent event){
        // For this first port, conservatively deny both sides until component-preserving anvil output is verified.
        if(protectedStack(event.getLeft())||protectedStack(event.getRight()))event.setCanceled(true);
    }
    public static void grindstone(GrindstoneEvent.OnPlaceItem event){
        if(protectedStack(event.getTopItem())||protectedStack(event.getBottomItem()))event.setCanceled(true);
    }
    private NativeFoxMaterialProtection(){}
}
