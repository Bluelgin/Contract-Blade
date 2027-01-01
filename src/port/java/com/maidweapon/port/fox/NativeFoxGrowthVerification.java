package com.maidweapon.port.fox;

import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow;
import com.maidweapon.port.mastery.NativeMasteryData;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Disposable server regressions. No synthetic win flag: the positive path reopens the real boss's saved victory. */
public final class NativeFoxGrowthVerification {
    private static void check(boolean ok,String reason){if(!ok)throw new IllegalStateException("Fox mastery: "+reason);}
    private static void refresh(ServerPlayer player){NativeWhiteFoxService.tick(new PlayerTickEvent.Post(player));}

    public static void held(ServerPlayer owner,ServerPlayer other,ItemStack white,boolean won){
        check((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")),"disposable world only");
        var hand=owner.getMainHandItem();
        var foreign=other.getMainHandItem();
        try{
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);refresh(owner);
            var health=owner.getMaxHealth();var speed=owner.getAttributeValue(Attributes.ATTACK_SPEED);
            var foreignHealth=other.getMaxHealth();var foreignSpeed=other.getAttributeValue(Attributes.ATTACK_SPEED);
            owner.setItemInHand(InteractionHand.MAIN_HAND,white);refresh(owner);
            var query=ContractAbilityProgressionService.query(owner,white,WhiteFoxBlessingGrowth.ID);
            check(NativeBlackFoxEscrow.get(owner.getServer()).hasVictory(owner.getUUID())==won,"durable challenger outcome");
            check((query.status()==ContractAbilityProgressionService.Status.READY)==won,"blessing follows victory, not just home");
            var heldHealth=owner.getMaxHealth();var heldSpeed=owner.getAttributeValue(Attributes.ATTACK_SPEED);
            check((heldHealth>health)==won && (heldSpeed>speed)==won,"both combat attributes follow awakening");
            refresh(owner);
            check(owner.getMaxHealth()==heldHealth&&owner.getAttributeValue(Attributes.ATTACK_SPEED)==heldSpeed,"attributes do not stack");
            other.setItemInHand(InteractionHand.MAIN_HAND,white.copy());refresh(other);
            check(other.getMaxHealth()==foreignHealth&&other.getAttributeValue(Attributes.ATTACK_SPEED)==foreignSpeed,"foreign copy has no blessing");
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);refresh(owner);
            check(owner.getMaxHealth()==health&&owner.getAttributeValue(Attributes.ATTACK_SPEED)==speed,"attributes removed when unequipped");
        }finally{
            owner.setItemInHand(InteractionHand.MAIN_HAND,hand);
            other.setItemInHand(InteractionHand.MAIN_HAND,foreign);
        }
        LogUtils.getLogger().info("NATIVE_WHITE_FOX_HELD_GROWTH_PASS: verified victory={}, no stacking or foreign access",won);
    }

    /** Assertions at Lv10 after real persisted mastery has already been exercised by the black sword-core fixture. */
    public static void dualAndOath(ServerPlayer original,ItemStack black,ItemStack white){
        check((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")),"disposable world only");
        var server=original.getServer();
        var level=original.serverLevel();
        check(NativeMasteryData.get(server).read(original.getUUID()).level()==10,"actual shared mastery");
        var p=new FakePlayer(level,original.getGameProfile()){
            @Override public boolean isInvulnerableTo(DamageSource ignored){return false;}
        };
        p.moveTo(original.getX(),original.getY(),original.getZ(),0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,black);p.setItemInHand(InteractionHand.OFF_HAND,white);
        refresh(p);
        var target=new Zombie(level);target.moveTo(p.getX()+2,p.getY(),p.getZ(),0,0);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(4);
        try{
            check(level.addFreshEntity(target),"published normal target");
            var source=p.damageSources().playerAttack(p);
            float hp=target.getHealth();
            target.setAbsorptionAmount(4);
            check(target.hurt(source,2)&&target.getHealth()==hp,"fully absorbed hit grants no edge");
            target.invulnerableTime=0;target.setAbsorptionAmount(0);
            check(target.hurt(source,2)&&Math.abs(hp-target.getHealth()-2.75)<.001,
                "black main hand plus awakened white offhand consumes the Lv7 resonance edge (0.75, not 1.5)");
            target.invulnerableTime=0;hp=target.getHealth();
            check(target.hurt(source,2)&&Math.abs(hp-target.getHealth()-2)<.001,"shared edge interval not duplicated");
            p.setItemInHand(InteractionHand.MAIN_HAND,white);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            NativeResonanceService.recoverStored(server,p.getUUID(),white,com.maidweapon.port.config.NativeRules.resonance().maximum());
            p.setHealth(p.getMaxHealth());p.invulnerableTime=0;
            check(p.hurt(p.damageSources().fall(),2)&&p.getAbsorptionAmount()==4,"guard actually created its original shield");
            var old=p.getEffect(MobEffects.ABSORPTION);
            p.setHealth(1);p.invulnerableTime=0;
            check(p.hurt(p.damageSources().fall(),80)&&p.isAlive()&&p.getHealth()==1,"lethal hit rescued at one health");
            check(p.getEffect(MobEffects.ABSORPTION)!=old && p.getAbsorptionAmount()==4
                &&p.getEffect(MobEffects.ABSORPTION).getDuration()==100,"old shield counted, all four new shield points survive a zero-health-loss Post");
            check(!WhiteFoxBlessingCooldownData.get(server).ready(p.getUUID(),server.overworld().getGameTime()),"persistent rescue cooldown consumed");
            LogUtils.getLogger().info("NATIVE_FOX_MASTERY_DUAL_AND_OATH_PASS: authorized Lv7 resonance, absorbed hit, Lv10 replacement shield and cooldown");
        }finally{
            target.discard();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);refresh(p);
        }
    }

    private NativeFoxGrowthVerification(){}
}
