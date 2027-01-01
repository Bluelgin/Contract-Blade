package com.maidweapon.port.item;

import com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.maidweapon.port.compat.NativeWeaponProviders;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;

/** The altar's weapon policy is wider than the dedicated blade's right-click shortcut. */
public final class NativeCarriers {
    public static boolean dedicatedBlade(ItemStack stack) {
        return stack!=null && !stack.isEmpty() && stack.getItem() instanceof NativeContractSwordItem;
    }

    public static boolean tableWeapon(ItemStack stack) {
        return usableOne(stack) && (shrineOriginal(stack) || ordinaryWeaponType(stack));
    }

    public static boolean ordinaryTableWeapon(ItemStack stack) {
        return usableOne(stack) && !shrineOriginal(stack) && ordinaryWeaponType(stack);
    }

    public static boolean formalWeapon(ItemStack stack) {
        if(stack==null || stack.isEmpty()) return false;
        return dedicatedBlade(stack) || shrineOriginal(stack)
                || (stack.has(PortDataTypes.CONTRACT_REFERENCE.get()) || stack.has(PortDataTypes.CONTRACT_CHANNELS.get()))
                    && ordinaryWeaponType(stack);
    }

    public static boolean accepts(ItemStack stack) {
        return usableOne(stack) && (formalWeapon(stack) || com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && stack.getItem() instanceof ProbeContractCarrierItem
                || stack.has(PortDataTypes.CONTRACT_REFERENCE.get()) && NativeSoulSlabService.filled(stack) || NativeSoulSlabService.recoveryPhoto(stack));
    }

    private static boolean ordinaryWeaponType(ItemStack stack) {
        if(stack.getItem() instanceof PetWeaponItem) return false;
        if(dedicatedBlade(stack) || NativeSlashBladeSupport.isBlade(stack)) return true;
        var item=stack.getItem();
        if(item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem) return true;
        if (NativeWeaponProviders.classify(stack) != NativeWeaponProviders.Kind.NONE) return true;
        // Query the stack, not the item type: components and NeoForge modifiers can differ per stack.
        return stack.getAttributeModifiers().modifiers().stream().anyMatch(e -> e.attribute().equals(Attributes.ATTACK_DAMAGE)
                        && e.slot().test(EquipmentSlot.MAINHAND));
    }

    private static boolean shrineOriginal(ItemStack stack) {
        return NativeShrineOffering.isHomeCarrier(stack) || NativeBlackFoxEscrow.isHomeCarrier(stack);
    }

    private static boolean usableOne(ItemStack stack) {
        return stack!=null && !stack.isEmpty() && stack.getCount()==1 && !NativeProjection.isCopy(stack);
    }
    private NativeCarriers() {}
}
