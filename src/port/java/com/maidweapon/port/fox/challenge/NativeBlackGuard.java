package com.maidweapon.port.fox.challenge;

import mods.flammpfeil.slashblade.ability.Guard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Call only the real optional Guard, before native target callbacks. Observe exact Just branch. */
public final class NativeBlackGuard {
    public enum Result { NONE,BLOCK,JUST }
    private static final ThreadLocal<Attempt> CURRENT=new ThreadLocal<>();
    private static final class Attempt {
        final LivingIncomingDamageEvent event;boolean just;
        Attempt(LivingIncomingDamageEvent e){event=e;}
    }
    public static void observed(LivingIncomingDamageEvent event){
        var a=CURRENT.get();if(a!=null&&a.event==event&&event.isCanceled())a.just=true;
    }
    static Result defend(NativeBlackCombatScope scope,Entity incoming){
        if(!scope.combo()||CURRENT.get()!=null)return Result.NONE;
        var target=scope.challenger();var actor=scope.actor();
        var source=incoming instanceof Projectile&&!(incoming instanceof mods.flammpfeil.slashblade.entity.EntitySlashEffect)
            ?target.damageSources().indirectMagic(incoming,actor):target.damageSources().mobAttack(actor);
        var attempt=new Attempt(new LivingIncomingDamageEvent(target,new DamageContainer(source,1)));
        CURRENT.set(attempt);
        try{Guard.getInstance().onLivingAttack(attempt.event);return attempt.just?Result.JUST:attempt.event.isCanceled()?Result.BLOCK:Result.NONE;}
        finally{CURRENT.remove();}
    }
    private NativeBlackGuard(){}
}
