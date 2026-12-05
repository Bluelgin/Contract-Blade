package com.maidweapon.port.fox.challenge;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.entity.EntityDrive;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
final class BlackFoxPhantomCompat{
    static Entity spawn(LivingEntity owner,Vec3 at,Vec3 direction,boolean blade,float speed){
        if(!(owner instanceof Mob mob)||!(owner instanceof BlackFoxCombatant actor))throw new IllegalArgumentException("Black Fox only");
        var scope=NativeBlackCombatScope.forActor(mob);
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(blade?"slashblade:drive":"slashblade:abstract_summoned_sword")).orElseThrow();
        if(!(type.create(owner.level()) instanceof EntityAbstractSummonedSword shot))throw new IllegalStateException("Native sword missing");
        shot.setOwner(owner);shot.setPos(at);shot.setColor(0xB04CE5);shot.setDamage(blade?BlackFoxDamageTuning.PHANTOM_BLADE:BlackFoxDamageTuning.PHANTOM_SWORD);
        BlackFoxAttackOrigin.stamp(shot,actor.combat().fight());
        if(shot instanceof EntityDrive drive){drive.setLifetime(60f);drive.setBaseSize(1.15f);}
        fire(shot,direction,speed);
        if(scope==null||!scope.publish(shot))shot.discard();
        return shot;
    }
    static void fire(Entity shot,Vec3 direction,float speed){
        if(!(shot instanceof EntityAbstractSummonedSword sword))return;
        sword.setNoClip(speed==0);sword.shoot(direction.x,direction.y,direction.z,speed==0?1f:speed,0);
        if(speed==0){sword.setDeltaMovement(Vec3.ZERO);sword.setNoGravity(true);}
    }
    static void size(Entity shot,float size){if(shot instanceof EntityDrive drive)drive.setBaseSize(size);}
    static void impact(Entity shot,Entity target){if(shot instanceof EntityAbstractSummonedSword sword)sword.doForceHitEntity(target);}
    private BlackFoxPhantomCompat(){}
}
