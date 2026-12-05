package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.fox.NativeWhiteFoxService;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.menu.NativeMaidInjectorMenu;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Real four-slot menu transactions in the opt-in disposable shrine world. */
final class NativeWhiteFoxTransferVerification {
    static void run(ServerPlayer p,ServerPlayer stranger,ItemStack blade){
        var server=p.getServer();var level=p.serverLevel();var owner=p.getUUID();
        var originalRef=NativeChannelService.selected(server,owner,blade);
        int balance=NativeResonanceService.currentStored(server,owner,blade);
        check(originalRef!=null&&balance>=0,"initial authority");
        verifyHeldGrowth(p,stranger,blade);
        var originalHome=blade.get(PortDataTypes.WHITE_FOX_HOME.get());
        var originalBlade=blade.copy();
        var item=blade.getItem();
        check(!Ingredient.of(item).test(blade),"vanilla ingredient consumed resident");
        check(!mods.flammpfeil.slashblade.recipe.SlashBladeIngredient.of(ResourceLocation.parse("slashblade:fox_white")).test(blade),"SlashBlade ingredient consumed resident");
        // Use the actual menu button and both result slots. Do not leave another current reference in hand.
        var pos=p.blockPosition().offset(2,-1,0);
        level.setBlockAndUpdate(pos,NativeContent.INJECTOR.get().defaultBlockState());
        var menu=new NativeMaidInjectorMenu(31,p.getInventory(),pos);
        var previous=p.containerMenu;p.containerMenu=menu;
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        try{
            menu.getSlot(0).set(blade);
            menu.getSlot(1).set(emptySlab());
            menu.getSlot(2).set(new ItemStack(Items.STICK));
            check(!menu.clickMenuButton(p,NativeMaidInjectorMenu.INJECT_BUTTON),"occupied output accepted");
            check(originalRef.equals(NativeChannelService.selected(server,owner,blade)),"blocked operation changed ticket");
            menu.getSlot(2).set(ItemStack.EMPTY);
            check(menu.clickMenuButton(p,NativeMaidInjectorMenu.INJECT_BUTTON),"extract menu");
            var vacant=take(menu,2);var seal=take(menu,3);
            check(originalHome.equals(vacant.get(PortDataTypes.WHITE_FOX_HOME.get())),"lost original home");
            check(NativeChannelService.displayReference(vacant)==null&&Ingredient.of(item).test(vacant),"vacant home not released");
            check(NativeChannelService.selected(server,owner,originalBlade)==null,"old weapon still valid");
            check(NativeWhiteFoxTransfer.isSeal(seal)&&!Ingredient.of(seal.getItem()).test(seal),"seal material protection");
            check(!NativeSoulSlabService.filled(seal)&&NativeChannelService.selected(server,owner,seal)==null,"seal can manifest as native soul slab");
            var staleSeal=seal.copy();
            var emptySword=new ItemStack(NativeContent.SWORD.get());
            check(!NativeWhiteFoxTransfer.canImport(stranger,emptySword,seal),"foreign owner import");
            var falseHome=vacant.copy();falseHome.set(PortDataTypes.WHITE_FOX_HOME.get(),UUID.randomUUID());
            check(!NativeWhiteFoxTransfer.canImport(p,falseHome,seal),"other original home import");
            menu.getSlot(0).set(emptySword);menu.getSlot(1).set(seal);
            check(menu.clickMenuButton(p,NativeMaidInjectorMenu.INJECT_BUTTON),"move to empty sword");
            var migrant=take(menu,2);check(NativeSoulSlabService.empty(take(menu,3)),"empty slab not returned");
            check(!NativeWhiteFoxTransfer.canImport(p,vacant,staleSeal),"old seal replay");
            check(!NativeShrineOffering.originalHome(p,migrant),"ordinary sword gained original-home ability");
            var migrated=NativeChannelService.selected(server,owner,migrant);
            check(migrated!=null&&migrated.maid().equals(originalRef.maid())&&migrated.binding().equals(originalRef.binding())
                &&!migrated.ticket().equals(originalRef.ticket()),"identity or ticket rotation");
            check(NativeResonanceService.currentStored(server,owner,migrant)==balance,"migration reset resonance");
            menu.getSlot(0).set(migrant);menu.getSlot(1).set(emptySlab());
            check(menu.clickMenuButton(p,NativeMaidInjectorMenu.INJECT_BUTTON),"extract migrated sword");
            take(menu,2);var returnedSeal=take(menu,3);
            menu.getSlot(0).set(vacant);menu.getSlot(1).set(returnedSeal);
            check(menu.clickMenuButton(p,NativeMaidInjectorMenu.INJECT_BUTTON),"return to original home");
            var restored=take(menu,2);take(menu,3);
            p.containerMenu=previous;p.setItemInHand(InteractionHand.MAIN_HAND,restored);
            check(NativeShrineOffering.originalHome(p,restored),"home identity not restored");
            check(ContractAbilityProgressionService.query(p,restored,WhiteFoxBlessingGrowth.ID).status()==ContractAbilityProgressionService.Status.READY,"original ability not restored");
            check(NativeCompanionService.manifestRequested(p,restored),"manifest after roundtrip");
            var maid=NativeChannelService.selectedLive(server,owner,restored);
            check(maid!=null&&maid.getUUID().equals(originalRef.maid())&&maid.getMaidInv().getStackInSlot(0).getCount()==3,"migration lost TLM snapshot");
            check(NativeCompanionService.recallRequested(p,restored,maid),"recall after roundtrip");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_WHITE_FOX_TRANSFER_PASS: real table, dual outputs, blocked output, old tickets, foreign/other home, actual ingredient tests, balance, original home, TLM inventory");
        }finally{p.containerMenu=previous;menu.removed(p);}
    }
    private static void verifyHeldGrowth(ServerPlayer owner,ServerPlayer stranger,ItemStack blade) {
        var previousForeign = stranger.getMainHandItem();
        var previousOwner = owner.getMainHandItem();
        try {
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeWhiteFoxService.tick(new PlayerTickEvent.Post(owner));
            double baseHealth=owner.getMaxHealth(), baseSpeed=owner.getAttributeValue(Attributes.ATTACK_SPEED);
            double foreignHealth=stranger.getMaxHealth(), foreignSpeed=stranger.getAttributeValue(Attributes.ATTACK_SPEED);
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            NativeWhiteFoxService.tick(new PlayerTickEvent.Post(owner));
            double heldHealth=owner.getMaxHealth(), heldSpeed=owner.getAttributeValue(Attributes.ATTACK_SPEED);
            check(heldHealth>baseHealth && heldSpeed>baseSpeed,"authenticated original activates both held growth attributes");
            NativeWhiteFoxService.tick(new PlayerTickEvent.Post(owner));
            check(owner.getMaxHealth()==heldHealth && owner.getAttributeValue(Attributes.ATTACK_SPEED)==heldSpeed,
                    "repeated tick does not stack attributes");
            stranger.setItemInHand(InteractionHand.MAIN_HAND,blade.copy());
            NativeWhiteFoxService.tick(new PlayerTickEvent.Post(stranger));
            check(stranger.getMaxHealth()==foreignHealth && stranger.getAttributeValue(Attributes.ATTACK_SPEED)==foreignSpeed,
                    "foreign exact copy receives neither attribute");
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeWhiteFoxService.tick(new PlayerTickEvent.Post(owner));
            check(owner.getMaxHealth()==baseHealth && owner.getAttributeValue(Attributes.ATTACK_SPEED)==baseSpeed,
                    "unequipping restores both unmodified attributes");
        } finally {
            owner.setItemInHand(InteractionHand.MAIN_HAND,previousOwner);
            stranger.setItemInHand(InteractionHand.MAIN_HAND,previousForeign);
        }
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_WHITE_FOX_HELD_GROWTH_PASS: owner-only held max health and attack speed, no stacking or leak");
    }

    private static ItemStack emptySlab(){
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
    }
    private static ItemStack take(NativeMaidInjectorMenu menu,int slot){
        var s=menu.getSlot(slot).getItem();menu.getSlot(slot).set(ItemStack.EMPTY);return s;
    }
    private static void check(boolean ok,String message){if(!ok)throw new IllegalStateException("White Fox transfer: "+message);}
    private NativeWhiteFoxTransferVerification(){}
}
