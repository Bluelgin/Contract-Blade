package com.maidweapon.port.danmaku;
import com.maidweapon.port.danmaku.projectile.*;
import com.maidweapon.port.mastery.NativeMasteryData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import static com.maidweapon.port.danmaku.DanmakuTargeting.*;
/** Native four-form coordinator; original geometry/timing/budgets; no client authority. */
public final class DanmakuCombatService {
    private static int mastery(ServerPlayer p){return NativeMasteryData.get(p.getServer()).read(p.getUUID()).level();}
    private static boolean canInput(ServerPlayer p){return p!=null&&p.containerMenu==p.inventoryMenu;}
    public static void attack(AttackEntityEvent event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!(event.getTarget() instanceof LivingEntity target)||!canInput(p)
            ||!ContractDanmakuProjectile.safeTarget(p,target))return;
        var ref=DanmakuEligibility.context(p);
        if(ref!=null)DanmakuWaveSessions.queueAuto(p,ref.ticket().toString(),target,panel(p),mastery(p),p.level().getGameTime());
    }
    public static void damage(LivingDamageEvent.Post event){
        if(!(event.getSource().getEntity() instanceof ServerPlayer p)||event.getSource().getDirectEntity()!=p
            ||event.getNewDamage()<=0||!ContractDanmakuProjectile.safeTarget(p,event.getEntity()))return;
        var ref=DanmakuEligibility.context(p);
        if(ref!=null){var key=ref.ticket().toString();
            DanmakuWaveSessions.empowerFinale(p,key,event.getEntity());
            DanmakuWaveSessions.queueAuto(p,key,event.getEntity(),panel(p),mastery(p),p.level().getGameTime());
        }
    }
    public static void airSwing(ServerPlayer p){
        if(!canInput(p)||DanmakuEligibility.context(p)==null)return;
        long now=p.level().getGameTime();int level=mastery(p);
        if(!DanmakuInputGate.attackReady(p.getUUID(),now)||!DanmakuShotQueue.canCast(p,DanmakuGrowth.auto(level).count()))return;
        DanmakuInputGate.markAttack(p.getUUID(),now);
        DanmakuProjectilePatterns.auto(p,null,level,panel(p),false);
    }
    public static boolean cast(ServerPlayer p,DanmakuForm form){
        if(!canInput(p)||form==null)return false;
        var ref=DanmakuEligibility.context(p);
        if(ref==null)return false;
        var key=ref.ticket().toString();int level=mastery(p);long now=p.level().getGameTime();
        if(!DanmakuInputGate.castReady(p,key,form,now)||DanmakuWaveSessions.pendingCount(p)>=6||DanmakuGuardService.overBudget()
            ||form==DanmakuForm.GUARD&&DanmakuGuardService.active(p,now)
            ||!DanmakuShotQueue.canCast(p,DanmakuGrowth.maxProjectilesPerCast(form,level)))return false;
        if(!DanmakuResonanceCostPolicy.charge(p,form))return false;
        DanmakuInputGate.markCast(p,key,form,now);
        float basis=panel(p);var target=acquireTarget(p);
        if(form==DanmakuForm.GUARD)DanmakuGuardService.start(p,key,level,basis,now);
        else{
            DanmakuProjectilePatterns.wave(p,form,target,level,basis,0,false);
            DanmakuWaveSessions.scheduleWave(p,key,form,target,level,basis,now);
        }
        DanmakuSpellEffects.cast(p,form,target);return true;
    }
    public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        tickOwner(p);
    }
    static void tickOwner(ServerPlayer p){
        long now=p.level().getGameTime();
        if(p.tickCount%40==0){DanmakuHitBudget.cleanup(now);DanmakuHitPolicy.cleanup(now);}
        if(!DanmakuWaveSessions.hasPending(p)&&!DanmakuGuardService.hasSession(p))return;
        var ref=DanmakuEligibility.context(p);String key=ref==null?null:ref.ticket().toString();
        if (ref == null) DanmakuWorldEvents.send(p, com.maidweapon.port.api.danmaku.DanmakuVisualEvent.Kind.CANCEL,
                0, 0, p, p.position());
        DanmakuWaveSessions.tick(p,key,now);DanmakuGuardService.tick(p,key,now);
    }
    static void forget(java.util.UUID id){DanmakuInputGate.forget(id);DanmakuWaveSessions.forget(id);DanmakuGuardService.forget(id);DanmakuShotQueue.remove(id);}
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e){forget(e.getEntity().getUUID());}
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){forget(e.getEntity().getUUID());}
    public static void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent e){if(e.getEntity() instanceof ServerPlayer p&&!e.isCanceled())forget(p.getUUID());}
    public static void stop(ServerStoppedEvent e){DanmakuInputGate.clear();DanmakuWaveSessions.clear();DanmakuGuardService.clear();DanmakuHitBudget.clear();DanmakuHitPolicy.clear();DanmakuShotQueue.stopped(e);}
    private DanmakuCombatService(){}
}
