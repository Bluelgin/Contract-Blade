package com.maidweapon.port.fox.challenge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Native event adapters. Restricted to the actual registered Boss; unrelated combat is untouched. */
final class BlackFoxRuntimeEvents{
    static void register(){
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST,BlackFoxRuntimeEvents::incoming);
        bus.addListener(EventPriority.HIGHEST,BlackFoxRuntimeEvents::impact);
        bus.addListener(BlackFoxRuntimeEvents::join);
        bus.addListener(BlackFoxRuntimeEvents::landed);
        bus.addListener(EventPriority.HIGHEST,BlackFoxRuntimeEvents::interact);
        bus.addListener(EventPriority.HIGHEST,BlackFoxRuntimeEvents::interactAt);
        bus.addListener(BlackFoxRuntimeEvents::logout);
        bus.addListener(BlackFoxRuntimeEvents::dimension);
        bus.addListener(BlackFoxRuntimeEvents::stop);
    }
    static void incoming(LivingIncomingDamageEvent e){
        if(!(e.getSource().getEntity() instanceof BlackFoxCombatant boss))return;
        if(!(e.getEntity() instanceof ServerPlayer p)||!BlackFoxEncounters.member(boss,p)||boss.combat().protects(p)){
            e.setCanceled(true);return;
        }
        // Scaling applies once at the pre-armor boundary. Native melee callback scope is traced by the actual projectile tick.
        var projectile=NativeBlackCombatScope.currentProjectile();
        var scope=NativeBlackCombatScope.forActor(boss.body());
        boolean nativeCombo=scope!=null&&scope.combo()&&projectile!=null&&BlackFoxSlashCompat.nativeSlash(projectile);
        float amount=BlackFoxDamageTuning.scaled(e.getAmount(),BlackFoxServerConfig.DAMAGE_MULTIPLIER.get(),nativeCombo);
        if(amount<=0)e.setCanceled(true);else e.setAmount(amount);
    }
    static void impact(ProjectileImpactEvent e){
        if(!(e.getProjectile().getOwner() instanceof BlackFoxCombatant boss))return;
        var scope=NativeBlackCombatScope.forActor(boss.body());
        if(scope==null){e.setCanceled(true);e.getProjectile().discard();return;}
        if(!scope.ownsRanged(e.getProjectile()))return;
        if(scope.held(e.getProjectile())){e.setCanceled(true);return;}
        if(!(e.getRayTraceResult() instanceof EntityHitResult hit))return;
        e.setCanceled(true);
        if(!(hit.getEntity() instanceof ServerPlayer p)||!BlackFoxEncounters.member(boss,p))return;
        if(boss.combat().protects(p)||boss.combat().parryNative(p,e.getProjectile()))e.getProjectile().discard();
        else BlackFoxPhantomCompat.impact(e.getProjectile(),hit.getEntity());
    }
    static void join(EntityJoinLevelEvent e){
        if(e.getLevel().isClientSide()||e.isCanceled()||!(e.getEntity() instanceof Projectile projectile))return;
        if(!BlackFoxSlashCompat.nativeSlash(projectile))return;
        if(projectile.getOwner() instanceof ServerPlayer owner)BlackFoxAttackTrace.capture(projectile,owner);
        else if(projectile.getOwner() instanceof BlackFoxCombatant boss){
            BlackFoxAttackOrigin.stamp(projectile,boss.combat().fight());
            if(projectile instanceof mods.flammpfeil.slashblade.entity.EntitySlashEffect slash)slash.setColor(boss.combat().fight().phaseTwo()?0xB04CE5:0x9B46D1);
        }
    }
    static void landed(LivingDamageEvent.Post e){if(e.getEntity() instanceof BlackFoxCombatant boss&&e.getNewDamage()>0)boss.combat().landedHit(e.getNewDamage());}
    static void interact(PlayerInteractEvent.EntityInteract e){if(e.getTarget() instanceof BlackFoxCombatant)e.setCanceled(true);}
    static void interactAt(PlayerInteractEvent.EntityInteractSpecific e){if(e.getTarget() instanceof BlackFoxCombatant)e.setCanceled(true);}
    static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){BlackFoxEncounters.stop(p);BlackFoxEncounters.removeGuest(p);}}
    static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){
        // Admission and client acknowledgement can straddle ticks. Only exiting the arena invalidates the party.
        if(e.getEntity() instanceof ServerPlayer p && BlackFoxReturnPoint.ARENA.equals(e.getFrom())){
            BlackFoxEncounters.stop(p);BlackFoxEncounters.removeGuest(p);
        }
    }
    static void stop(ServerStoppedEvent e){BlackFoxEncounters.clear();}
    private BlackFoxRuntimeEvents(){}
}
