package com.maidweapon.port.fox.shrine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

final class NativePurifyingEdgeVerification {
    static void run(ServerPlayer p,ServerPlayer stranger,ItemStack blade,ItemStack donor){
        check(NativeSlashBladeSupport.hasPurifyingEdge(blade),"native SE missing");
        check(!NativeSlashBladeSupport.hasPurifyingEdge(donor),"ordinary named blade granted effect");
        var effect=mods.flammpfeil.slashblade.registry.SpecialEffectsRegistry.REGISTRY.get(NativeSlashBladeSupport.PURIFYING_EDGE);
        check(effect!=null&&!effect.isCopiable()&&!effect.isRemovable(),"SE registry flags");
        var state=mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(donor).orElseThrow();
        float old=state.getBaseAttackModifier();
        Zombie mob=new Zombie(p.serverLevel());
        mob.moveTo(p.getX()+2,p.getY(),p.getZ(),0,0);mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        try{
            state.setBaseAttackModifier(20);
            check(p.serverLevel().addFreshEntity(mob),"target spawn");
            float expected=(float)(2+Math.max(0,NativeSlashBladeSupport.strength(donor)-NativeSlashBladeSupport.strength(blade)));
            hit(p,mob,expected+mob.getMaxHealth()*.01f);
            hit(p,mob,expected);
            var previous=stranger.getMainHandItem();
            stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,blade.copy());
            try{hit(stranger,mob,2);}finally{stranger.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,previous);}
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_PURIFYING_EDGE_PASS: registered noncopyable SE, direct hit supplement, target window, foreign owner denied");
        }finally{state.setBaseAttackModifier(old);mob.discard();}
    }
    private static void hit(ServerPlayer p,Zombie mob,float expected){
        mob.setHealth(mob.getMaxHealth());mob.invulnerableTime=0;
        float before=mob.getHealth();check(mob.hurt(p.damageSources().playerAttack(p),2),"native hit");
        check(Math.abs(before-mob.getHealth()-Math.min(before,expected))<.01,"expected "+expected+" actual "+(before-mob.getHealth()));
    }
    private static void check(boolean result,String why){if(!result)throw new IllegalStateException("Purifying Edge: "+why);}
    private NativePurifyingEdgeVerification(){}
}
