package com.maidweapon.port.danmaku;

import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.danmaku.projectile.ContractDanmakuProjectile;
import com.maidweapon.port.danmaku.projectile.DanmakuShotQueue;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.EntityHitResult;

/** Native server fixture with real TLM equipment, cast fees, entity publication and collision callback. */
public final class NativeMankaVerification {
    public static void run(ServerPlayer p,ItemStack weapon){
        var server=p.getServer();var owner=p.getUUID();var level=p.serverLevel();
        p.setItemInHand(InteractionHand.MAIN_HAND,weapon);
        int before=NativeResonanceService.currentStored(server,owner,weapon);
        check(before>=0&&DanmakuEligibility.context(p)==null,"ordinary contract without talisman");
        p.getInventory().setItem(7,new ItemStack(NativeContent.MANKA.get()));
        check(DanmakuEligibility.context(p)==null,"inventory alone authorized");
        p.getInventory().setItem(7,ItemStack.EMPTY);
        check(NativeCompanionService.manifestRequested(p,weapon),"manifest");
        var maid=NativeChannelService.selectedLive(server,owner,weapon);
        check(maid!=null,"live maid");
        var slots=maid.getMaidBauble();var original=new java.util.ArrayList<ItemStack>();
        for(int i=0;i<slots.getSlots();i++){original.add(slots.getStackInSlot(i).copy());slots.setStackInSlot(i,ItemStack.EMPTY);}
        var talisman=new ItemStack(NativeContent.MANKA.get());
        check(slots.isItemValid(0,talisman),"native talisman slot");
        slots.setStackInSlot(0,talisman);
        check(DanmakuEligibility.context(p)==null&&!DanmakuCombatService.cast(p,DanmakuForm.NEEDLE),"live maid cast");
        check(NativeCompanionService.recallRequested(p,weapon,maid),"recall");
        check(DanmakuEligibility.context(p)!=null,"stored native talisman authorization");
        Zombie mob=new Zombie(level);mob.moveTo(p.getX()+4,p.getY(),p.getZ(),0,0);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        try{
            check(level.addFreshEntity(mob),"native target");
            int cap=com.maidweapon.port.config.NativeRules.resonance().maximum();
            NativeResonanceService.recoverStored(server,owner,weapon,cap);
            check(DanmakuCombatService.cast(p,DanmakuForm.NEEDLE),"needle cast");
            check(NativeResonanceService.currentStored(server,owner,weapon)==cap-DanmakuResonanceCostPolicy.cost(DanmakuForm.NEEDLE),"one exact fee");
            check(!DanmakuCombatService.cast(p,DanmakuForm.FLOWER),"same tick duplicate cast");
            check(DanmakuShotQueue.pending(p)==5,"first wave staggered count");
            var bullets=level.getEntitiesOfClass(ContractDanmakuProjectile.class,p.getBoundingBox().inflate(32),b->p.equals(b.getOwner()));
            check(bullets.size()==1,"real native projectile publication");
            // No mock damage; run actual projectile collision via a narrow fixture bridge.
            var ref=DanmakuEligibility.context(p);
            float health=mob.getHealth();
            var collision=new CollisionProbe(level,p);
            collision.bindContractMaid(ref.ticket().toString());
            collision.setVolley(DanmakuHitBudget.open(owner,mob.getUUID(),2,1,1,level.getGameTime(),120));
            collision.hit(mob);
            check(Math.abs(health-mob.getHealth()-2)<.01,"actual TLM projectile hurt");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            DanmakuCombatService.tickOwner(p);DanmakuShotQueue.tickOwner(p);
            check(DanmakuShotQueue.pending(p)==0&&!DanmakuWaveSessions.hasPending(p),"switch did not cancel deferred spells");
            p.setItemInHand(InteractionHand.MAIN_HAND,weapon);
            DanmakuCombatService.forget(owner);
            for(var form:DanmakuForm.values()){
                NativeResonanceService.recoverStored(server,owner,weapon,cap);
                check(DanmakuCombatService.cast(p,form),"form "+form);
                check(NativeResonanceService.currentStored(server,owner,weapon)==cap-DanmakuResonanceCostPolicy.cost(form),"fee "+form);
                DanmakuCombatService.forget(owner);
                level.getEntitiesOfClass(ContractDanmakuProjectile.class,p.getBoundingBox().inflate(64),b->p.equals(b.getOwner())).forEach(b->b.discard());
            }
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_MANKA_PASS: actual TLM bauble, live/inventory denied, all four cast fees, real projectile publication and collision, switch cancellation");
        }finally{
            DanmakuCombatService.forget(owner);mob.discard();
            p.setItemInHand(InteractionHand.MAIN_HAND,weapon);
            check(NativeCompanionService.manifestRequested(p,weapon),"restore maid");
            maid=NativeChannelService.selectedLive(server,owner,weapon);
            for(int i=0;i<original.size();i++)maid.getMaidBauble().setStackInSlot(i,original.get(i));
            check(NativeCompanionService.recallRequested(p,weapon,maid),"restore storage");
            int now=NativeResonanceService.currentStored(server,owner,weapon);
            if(now<before)NativeResonanceService.recoverStored(server,owner,weapon,before-now);
            else if(now>before)NativeResonanceService.payStored(server,owner,weapon,now-before,NativeResonanceService.newAttempt());
        }
    }
    private static final class CollisionProbe extends ContractDanmakuProjectile{
        CollisionProbe(net.minecraft.world.level.Level level,ServerPlayer owner){super(level,owner);}
        void hit(Zombie target){onHitEntity(new EntityHitResult(target));}
    }
    private static void check(boolean ok,String msg){if(!ok)throw new IllegalStateException("Native Manka: "+msg);}
    private NativeMankaVerification(){}
}
