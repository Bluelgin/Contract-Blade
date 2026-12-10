package com.maidweapon.port.mastery;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.entity.EntityJudgementCut;
import mods.flammpfeil.slashblade.util.AttackManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Only called by the opt-in SlashBlade shrine development verifier, never on a production world. */
public final class NativeSlashMasteryVerification {
    public static void run(ServerLevel level, ItemStack blank) {
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SlashProof"));
        var pos=level.getSharedSpawnPos().offset(0,64,0);
        level.getChunkAt(pos);
        owner.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        // Native SlashBlade re-resolves its shooter by the world entity ID, even on the server.
        level.addNewPlayer(owner);
        try {
            var blade=blank.copy();
            var maid=new EntityMaid(level);
            maid.setOwnerUUID(owner.getUUID()); maid.setPos(owner.position().add(1,0,0));
            check(level.addFreshEntity(maid),"native maid publication");
            var slab=BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")).getDefaultInstance();
            owner.setItemInHand(InteractionHand.MAIN_HAND,slab);
            NeoForge.EVENT_BUS.post(new InteractMaidEvent(owner,maid,slab));
            check(maid.isRemoved() && NativeSoulSlabService.importInto(owner,blade,owner.getMainHandItem()),"ordinary native blade binding");
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            var mastery=NativeMasteryData.get(level.getServer());
            int before=mastery.read(owner.getUUID()).totalKills();
            check(mastery.read(owner.getUUID()).level()==1 && before==0,"new player starts at mastery level one");
            var shot=shoot(owner);
            var ds=level.damageSources().indirectMagic(shot,owner);
            switchTo(owner,blank.copy(),blade);
            check(NativeCombatCredits.resolveHit(ds)!=null && NativeCombatCredits.resolveHit(ds).carrier()==blade,
                    "birth carrier after switching hands");
            check(NativeCombatCredits.forEmblem(ds)==null,"summoned sword is not an ordinary emblem attack");
            var enemy=target(owner);
            shot.doForceHitEntity(enemy);
            check(enemy.isDeadOrDying() && mastery.read(owner.getUUID()).totalKills()==before+1
                    && mastery.read(owner.getUUID()).level()==2,"actual summoned sword collision unlocks level two");
            shot.discard(); enemy.discard();

            owner.setItemInHand(InteractionHand.MAIN_HAND,blade); owner.getInventory().setItem(1,ItemStack.EMPTY);
            var arc=AttackManager.doSlash(owner,0f,true,false,100d);
            check(arc!=null,"native slash birth");
            switchTo(owner,blank.copy(),blade);
            var arcDamage=level.damageSources().indirectMagic(arc,owner);
            var ordinary=NativeCombatCredits.forEmblem(arcDamage);
            check(ordinary!=null && ordinary.carrier()==blade,"ordinary native slash remains emblem eligible after switch");
            var other=target(owner); arc.tickCount=2; arc.tick();
            check(other.isDeadOrDying() && mastery.read(owner.getUUID()).totalKills()==before+2,
                    "areaAttack rewrote source: hp="+other.getHealth()+" kills="+mastery.read(owner.getUUID()).totalKills());
            check(com.maidweapon.port.fox.challenge.NativeBlackCombatScope.currentProjectile()==null,"scoped trace escaped tick");
            arc.discard(); other.discard();

            owner.setItemInHand(InteractionHand.MAIN_HAND,blade); owner.getInventory().setItem(1,ItemStack.EMPTY);
            var cut=(EntityJudgementCut)BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("slashblade:judgement_cut")).create(level);
            check(cut!=null,"native judgement cut registry");
            cut.setOwner(owner); cut.setPos(owner.getEyePosition());
            check(level.addFreshEntity(cut),"native judgement cut birth");
            var cutDamage=level.damageSources().indirectMagic(cut,owner);
            check(NativeCombatCredits.resolveHit(cutDamage)!=null && NativeCombatCredits.forEmblem(cutDamage)==null,
                    "native judgement cut qualifies for mastery but not ordinary emblem damage");
            cut.discard();
            var pending=shoot(owner);
            var oldSource=level.damageSources().indirectMagic(pending,owner);
            var substitute=blade.copy();
            owner.setItemInHand(InteractionHand.MAIN_HAND,substitute);
            check(NativeCombatCredits.resolveHit(oldSource)==null,"inventory copy substituted for physical launch carrier");
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            var foreign=target(owner);
            pending.setOwner(foreign);
            check(NativeCombatCredits.resolveHit(oldSource)==null,"native rebound still credits original");
            pending.discard(); foreign.discard();
            var unbound=blank.copy();
            owner.setItemInHand(InteractionHand.MAIN_HAND,unbound);
            var unstamped=shoot(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            check(NativeCombatCredits.resolveHit(level.damageSources().indirectMagic(unstamped,owner))==null,
                    "native projectile gained authority after launch");
            unstamped.discard();
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_MASTERY_SLASH_PASS: actual summoned sword kill level 1->2, native slash area tick after hand switch; only ordinary arc is emblem eligible, not judgement cut or summoned sword; swapped copy, owner and unstamped launch denied");
        } finally {
            owner.getInventory().clearContent();
            level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
    }

    private static void switchTo(ServerPlayer p,ItemStack newHand,ItemStack original) {
        p.setItemInHand(InteractionHand.MAIN_HAND,newHand); p.getInventory().setItem(1,original);
    }
    private static EntityAbstractSummonedSword shoot(ServerPlayer p) {
        var level=p.serverLevel();
        var kind=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("slashblade:abstract_summoned_sword"));
        var shot=(EntityAbstractSummonedSword)kind.create(level);
        check(shot!=null,"native summoned sword registry");
        shot.setOwner(p); shot.setPos(p.getEyePosition()); shot.setDamage(100);
        check(shot.getOwner()==p && level.addFreshEntity(shot),"native shot with a real indexed owner");
        return shot;
    }
    private static Zombie target(ServerPlayer p) {
        var z=EntityType.ZOMBIE.create(p.serverLevel());
        check(z!=null,"zombie registry");
        z.setNoAi(true); z.setNoGravity(true); z.moveTo(p.position().add(0,0,1)); z.setHealth(1);
        check(p.serverLevel().addFreshEntity(z),"publish native target"); return z;
    }
    private static void check(boolean ok,String detail) {
        if(!ok) throw new IllegalStateException("Slash mastery verification: "+detail);
    }
    private NativeSlashMasteryVerification() {}
}
