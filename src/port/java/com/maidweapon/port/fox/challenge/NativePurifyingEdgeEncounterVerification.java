package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.projection.NativeProjectionService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.mastery.NativeCombatCredits;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.SlashBladeConfig;
import mods.flammpfeil.slashblade.util.AttackManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Disposable shrine fixture: send damage through the registered Boss, not a generic mob. */
public final class NativePurifyingEdgeEncounterVerification {
    private static final float BASE = 2;
    public static void run(ServerPlayer original, ServerPlayer bystander, ItemStack blade, ItemStack donor) {
        var level=original.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("maid_weapon:fox_challenge")));
        require(level!=null,"challenge dimension");
        var owner=new FakePlayer(level,original.getGameProfile());
        var other=new FakePlayer(level,bystander.getGameProfile());
        var origin=FoxChallengeArena.origin(FoxChallengeSavedData.get(level.getServer()).cell(owner.getUUID()));
        FoxChallengeArena.build(level,origin);
        var at=FoxChallengeArena.bossSpawn(origin);
        owner.moveTo(at.getX()+.5,at.getY(),at.getZ()-3.5,0,0);
        other.moveTo(owner.getX()+1,owner.getY(),owner.getZ(),0,0);
        var originalOffhand=original.getOffhandItem();
        original.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        original.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
        owner.setItemInHand(InteractionHand.OFF_HAND,donor);
        other.setItemInHand(InteractionHand.MAIN_HAND,blade.copy());
        // SlashBlade checks the shooter through the actual world entity index.
        level.addNewPlayer(owner);
        BlackFoxBossEntity boss=null;
        EntityAbstractSummonedSword shot=null, unstamped=null;
        try {
            boss=BlackFoxBossCompat.spawn(owner,origin);
            require(boss!=null,"registered encounter");
            boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
            boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
            var ownerHit=owner.damageSources().playerAttack(owner);
            boss.combat().fight().start(BlackFoxFight.Skill.TRANSITION);
            float initial=boss.getHealth();
            require(!boss.hurt(ownerHit,BASE)&&boss.getHealth()==initial,"transition rejects damage");
            boss.combat().fight().start(BlackFoxFight.Skill.STAGGER);
            require(!boss.hurt(other.damageSources().playerAttack(other),BASE)&&boss.getHealth()==initial,"outsider rejects exact copy");

            float supplement=(float)Math.max(0,NativeSlashBladeSupport.strength(donor)-NativeSlashBladeSupport.strength(blade));
            require(supplement>0,"stronger donor fixture");
            // A launch without the original does not gain SE by switching hands before impact.
            owner.setItemInHand(InteractionHand.MAIN_HAND,donor);
            unstamped=shoot(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            NativeCombatCredits.joined(new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(unstamped,level));
            lose(boss,owner.damageSources().indirectMagic(unstamped,owner),BASE);

            lose(boss,ownerHit,BASE+supplement+boss.getMaxHealth()*.01f);
            lose(boss,ownerHit,BASE+supplement); // same target, same 20-tick percent window
            shot=shoot(owner);
            owner.getInventory().setItem(1,blade);
            owner.setItemInHand(InteractionHand.MAIN_HAND,donor);
            var launchHit=owner.damageSources().indirectMagic(shot,owner);
            var attack=NativeCombatCredits.resolveNativeBladeHit(launchHit);
            require(attack!=null&&attack.carrier()==blade,"native birth owned the original after hand switch");
            collide(boss,shot,owner,supplement);
            owner.getInventory().setItem(1,blade.copy());
            require(NativeCombatCredits.resolveNativeBladeHit(launchHit)==null,"physical copy cannot replace birth carrier");
            lose(boss,launchHit,BASE);
            owner.getInventory().setItem(1,ItemStack.EMPTY);
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            maidProof(owner,boss,blade);
        } finally {
            if(shot!=null)shot.discard();
            if(unstamped!=null)unstamped.discard();
            if(boss!=null)BlackFoxEncounters.retire(boss);
            owner.getInventory().clearContent();
            other.getInventory().clearContent();
            original.setItemInHand(InteractionHand.MAIN_HAND,blade);
            original.setItemInHand(InteractionHand.OFF_HAND,originalOffhand);
            level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
    }
    private static void maidProof(ServerPlayer owner, BlackFoxBossEntity boss, ItemStack blade) {
        require(NativeCompanionService.manifestRequested(owner,blade),"white companion manifest");
        var maid=NativeChannelService.selectedLive(owner.getServer(),owner.getUUID(),blade);
        require(maid!=null,"matching loaded white companion");
        try {
            maid.getMaidBauble().setStackInSlot(0,NativeContent.TASSEL.get().getDefaultInstance());
            var hit=boss.damageSources().mobAttack(maid);
            require(NativeCombatCredits.resolveNativeBladeHit(hit)==null,"unprojected maid cannot claim a native blade");
            require(NativeProjectionService.maintain(owner,maid,blade),"real white blade projection");
            var a=NativeCombatCredits.resolveNativeBladeHit(hit);
            require(a!=null&&a.live()==maid&&a.carrier()==blade,"authorized maid projection identifies the real original");
            // Do not grant the shrine effect to an ordinary deployed maid outside the Oath.
            lose(boss,hit,BASE);
        } finally {
            require(NativeCompanionService.recallRequested(owner,blade,maid),"same white companion recall");
        }
    }
    private static void collide(BlackFoxBossEntity boss, EntityAbstractSummonedSword shot, ServerPlayer shooter,
                                float supplement) {
        boss.setHealth(boss.getMaxHealth());
        float before=boss.getHealth();
        float base=(float)(BASE*AttackManager.getSlashBladeDamageScale(shooter)*SlashBladeConfig.SLASHBLADE_DAMAGE_MULTIPLIER.get());
        shot.doForceHitEntity(boss);
        require(Math.abs(before-boss.getHealth()-base-supplement)<.03f,
                "real native collision expected "+(base+supplement)+" actual "+(before-boss.getHealth()));
    }
    private static EntityAbstractSummonedSword shoot(ServerPlayer p) {
        var shot=(EntityAbstractSummonedSword)BuiltInRegistries.ENTITY_TYPE.get(
                ResourceLocation.parse("slashblade:abstract_summoned_sword")).create(p.serverLevel());
        require(shot!=null,"native summoned sword registry");
        shot.setOwner(p);shot.setPos(p.getEyePosition());shot.setDamage(BASE);
        require(shot.getOwner()==p&&p.serverLevel().addFreshEntity(shot),"real native launch");
        return shot;
    }
    private static void lose(BlackFoxBossEntity boss, DamageSource source, float expected) {
        boss.invulnerableTime=0;
        boss.setHealth(boss.getMaxHealth());
        float before=boss.getHealth();
        require(boss.hurt(source,BASE),"boss accepted source "+source);
        require(Math.abs(before-boss.getHealth()-expected)<.03f,
                "expected "+expected+" actual "+(before-boss.getHealth())+" source "+source);
    }
    private static void require(boolean ok,String message){
        if(!ok)throw new IllegalStateException("Purifying Edge encounter: "+message);
    }
    private NativePurifyingEdgeEncounterVerification(){}
}
