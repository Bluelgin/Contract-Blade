package com.maidweapon.port.mastery;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.config.ContractRulesConfig;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeBaubleCapabilities;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;

/** Disposable TLM fixture: native slots, sealed snapshot and actual incoming damage. */
public final class NativeEmblemVerification {
    public static EntityMaid run(ServerPlayer owner,EntityMaid maid,ItemStack carrier)throws Exception{
        var server=owner.getServer();
        var slots=maid.getMaidBauble();
        var original=new ArrayList<ItemStack>();
        for(int i=0;i<slots.getSlots();i++){
            original.add(slots.getStackInSlot(i).copy());
            slots.setStackInSlot(i,ItemStack.EMPTY);
        }
        int favorability=maid.getFavorability();
        int level=NativeMasteryData.get(server).read(owner.getUUID()).level();
        var damageConfig=ContractRulesConfig.LEVELS[level].damage();
        double originalOverride=damageConfig.get();
        var playerSlot=owner.getInventory().getItem(8).copy();
        int balance=NativeResonanceService.currentLive(server,owner.getUUID(),maid);
        Zombie target=new Zombie(owner.serverLevel());
        target.moveTo(owner.blockPosition().offset(3,0,0),0,0);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        try{
            damageConfig.set(2.0);
            check(owner.serverLevel().addFreshEntity(target),"target publication");
            maid.setFavorability(384);
            owner.getInventory().setItem(8,new ItemStack(NativeContent.EMBLEM.get()));
            check(NativeCompanionService.recallRequested(owner,carrier,maid),"seal without emblem");
            var ref=NativeChannelService.selected(server,owner.getUUID(),carrier);
            check(ref!=null&&NativeBaubleCapabilities.storedEmblemFavorability(server,ref)<0,"player inventory granted maid-slot permission");
            checkHit(owner,target,2,"inventory-only hit");
            check(NativeCompanionService.manifestRequested(owner,carrier),"manifest for real native slot");
            maid=NativeChannelService.selectedLive(server,owner.getUUID(),carrier);
            check(maid!=null,"live maid resolution");
            var emblem=new ItemStack(NativeContent.EMBLEM.get());
            check(maid.getMaidBauble().isItemValid(0,emblem),"TLM slot registration");
            maid.getMaidBauble().setStackInSlot(0,emblem);
            checkHit(owner,target,2,"manifested hit");
            check(NativeCompanionService.recallRequested(owner,carrier,maid),"seal with emblem");
            ref=NativeChannelService.selected(server,owner.getUUID(),carrier);
            check(ref!=null&&NativeBaubleCapabilities.storedEmblemFavorability(server,ref)==384,"stored real slot and affection");
            float expected=(float)(2+2*(MaidWeaponConfig.FAV_BASE_MULTIPLIER.get()+MaidWeaponConfig.FAV_SLOPE_MULTIPLIER.get()));
            checkHit(owner,target,expected,"stored emblem hit");
            checkHit(owner,target,2,"same-target shared window");
            verifyOrdinaryWeapons(owner,carrier,expected);
            check(NativeResonanceService.currentStored(server,owner.getUUID(),carrier)==balance,"emblem consumed resonance");
            check(NativeCompanionService.manifestRequested(owner,carrier),"restore original live state");
            maid=NativeChannelService.selectedLive(server,owner.getUUID(),carrier);
            check(maid!=null,"restore live maid");
            maid.setFavorability(favorability);
            for(int i=0;i<original.size();i++)maid.getMaidBauble().setStackInSlot(i,original.get(i));
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_EMBLEM_PASS: real TLM slot, stored-only bonus, diamond sword, original bow after swapping slots, rejected unrelated and rebound arrows, shared window and no resonance cost");
            return maid;
        }finally{
            damageConfig.set(originalOverride);
            owner.getInventory().setItem(8,playerSlot);
            target.discard();
        }
    }
    /** Rebind through the same soul-slab transfer used by the workbench, not by copying contract tags. */
    private static void rebind(ServerPlayer owner,ItemStack from,ItemStack to){
        var slab=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
        var sealed=NativeSoulSlabService.extract(owner,from,slab);
        check(!sealed.isEmpty()&&NativeSoulSlabService.importInto(owner,to,sealed),"transfer to "+to.getItem());
        owner.setItemInHand(InteractionHand.MAIN_HAND,to);
    }
    private static Zombie target(ServerPlayer owner){
        var mob=new Zombie(owner.serverLevel());
        mob.moveTo(owner.blockPosition().offset(3,0,0),0,0);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        check(owner.serverLevel().addFreshEntity(mob),"target publication");
        return mob;
    }
    private static Arrow publish(ServerPlayer owner,ItemStack fired){
        var arrow=new Arrow(owner.serverLevel(),owner,new ItemStack(Items.ARROW),fired);
        check(owner.serverLevel().addFreshEntity(arrow),"arrow publication");
        return arrow;
    }
    private static void verifyOrdinaryWeapons(ServerPlayer owner,ItemStack original,float expected){
        var inventory=owner.getInventory();int selected=inventory.selected;
        var sword=new ItemStack(Items.DIAMOND_SWORD);var bow=new ItemStack(Items.BOW);
        var melee=target(owner);var ranged=target(owner);
        var shots=new ArrayList<Arrow>();
        try{
            rebind(owner,original,sword);
            checkHit(owner,melee,expected,"workbench diamond sword");
            rebind(owner,sword,bow);
            var unrelated=publish(owner,new ItemStack(Items.BOW));shots.add(unrelated);
            var rebound=publish(owner,bow);shots.add(rebound);
            var valid=publish(owner,bow);shots.add(valid);
            // A different launcher, a changed owner, or a removed original stack cannot grant the bonus.
            checkHit(owner.damageSources().arrow(unrelated,owner),ranged,2,"unrelated launcher");
            rebound.setOwner(melee);
            checkHit(owner.damageSources().arrow(rebound,owner),ranged,2,"rebound arrow");
            inventory.setItem(selected,ItemStack.EMPTY);
            checkHit(owner.damageSources().arrow(valid,owner),ranged,2,"missing actual launcher");
            inventory.setItem(selected,bow);
            inventory.selected=(selected+1)%9;
            checkHit(owner.damageSources().arrow(valid,owner),ranged,expected,"original carried bow after switching hands");
            checkHit(owner.damageSources().arrow(valid,owner),ranged,2,"shared projectile hit window");
            inventory.selected=selected;
            rebind(owner,bow,original);
        }finally{
            inventory.selected=selected;
            shots.forEach(Arrow::discard);melee.discard();ranged.discard();
        }
    }
    private static void checkHit(ServerPlayer owner,Zombie target,float expected,String label){
        checkHit(owner.damageSources().playerAttack(owner),target,expected,label);
    }
    private static void checkHit(DamageSource source,Zombie target,float expected,String label){
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime=0;
        float before=target.getHealth();
        check(target.hurt(source,2),label+" did not hurt");
        check(Math.abs(before-target.getHealth()-expected)<0.001f,label+" expected "+expected+" got "+(before-target.getHealth()));
    }
    private static void check(boolean result,String reason){if(!result)throw new IllegalStateException("Native emblem fixture: "+reason);}
    private NativeEmblemVerification(){}
}
