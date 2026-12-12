package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxSecondBlade.*;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Gated, disposable server test. Advance only the encounter clock, never the server or the original save. */
final class NativeBlackSecondBladeVerification {
    static void run(ServerLevel level,BlockPos origin) {
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SecondOwner"));
        var guest=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SecondGuest"));
        var outsider=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"SecondVisitor"));
        var t=new AtomicLong(level.getGameTime());
        var spawn=Vec3.atBottomCenterOf(FoxChallengeArena.bossSpawn(origin));
        faceFox(owner,spawn,0,3); faceFox(guest,spawn,0,7); faceFox(outsider,spawn,0,2);
        var fox=BlackFoxBossCompat.spawn(owner,origin);
        require(fox!=null,"real trial actor");
        try {
            fox.enableShadow(t::get);
            BlackFoxEncounters.addGuests(fox,List.of(guest));
            var fight=fox.shadowFight();
            fight.tick(owner);
            t.addAndGet(IDLE.length); fight.tick(owner);
            require(fox.shadowPattern()==DUET,"close opener");
            var lock=fox.shadowCenter();
            var lockedYaw=fox.shadowYaw();
            require(BlackFoxShadowFight.targets(fox,DUET,lock,lockedYaw,DUET.impact).equals(List.of(owner)),
                    "near fan selects only owner, not the visitor or the distant guest");
            faceFox(owner,lock,2,3);
            t.addAndGet(DUET.impact); fight.tick(owner);
            require(fox.shadowCenter().equals(lock) && fox.shadowYaw()==lockedYaw
                    && BlackFoxShadowFight.targets(fox,DUET,lock,lockedYaw,DUET_SECOND).equals(List.of(guest)),
                    "sidestep and target change never turn the second cut");
            t.addAndGet(DUET_SECOND-DUET.impact); fight.tick(owner);
            require(!fight.recovering(),"no early recovery before second cut");
            t.addAndGet(4); fight.tick(owner); require(fight.recovering(),"counter window");

            var center=fox.shadowArenaCenter();
            faceFox(owner,center,0,5); faceFox(guest,center,4,6); faceFox(outsider,center,0,6);
            fox.setHealth(.49f*fox.getMaxHealth()); fight.tick(owner);
            require(fox.shadowPattern()==UNBOUND,"possession interrupts remaining P1 recovery");
            t.addAndGet(UNBOUND.length); fight.tick(owner);
            require(fox.shadowPattern()==DIVERT && !fox.shadowKnot(),"intact half-court tell");
            float hp=fox.getHealth();
            for (int attempt=0;attempt<5;attempt++) {
                if(attempt>0) fight.phase(DIVERT);
                t.addAndGet(DIVERT_TURN-1); fight.tick(owner);
                require(!fox.shadowKnot(),"no target before she turns her blade");
                t.incrementAndGet(); fight.tick(owner); fight.tick(owner);
                var list=level.getEntitiesOfClass(BlackFoxCoreEntity.class,fox.getBoundingBox().inflate(8),
                        e -> e.shadowTether() && e.ownerId()==fox.getId() && !e.isRemoved());
                require(list.size()==1 && fox.shadowKnot(),"one target, even with a repeated callback");
                var knot=list.getFirst();
                require(knot.getBoundingBox().getCenter().distanceToSqr(knotCenter(center,fox.shadowYaw()))<.0001,
                        "displayed and physical knot centers coincide");
                require(!knot.hurt(outsider.damageSources().playerAttack(outsider),8),"outsider cannot open a window");
                require(BlackFoxShadowFight.targets(fox,DIVERT,center,fox.shadowYaw()).equals(List.of(guest)),
                        "the center lane is safe, the side is not");
                if (attempt==0) {
                    t.addAndGet(DIVERT.impact-DIVERT_TURN);
                    require(!knot.hurt(owner.damageSources().playerAttack(owner),7),"expired before entity tick");
                    fight.tick(owner);
                    require(!fox.shadowKnot() && knot.isRemoved() && fox.getHealth()==hp && !BlackFoxEncounters.defeated(fox),
                            "a miss costs no boss progress and leaves no target");
                    t.addAndGet(DIVERT.length-DIVERT.impact); fight.tick(owner);
                    require(fox.shadowPattern()==IDLE,"miss returns to play without a reset");
                    continue;
                }
                if(attempt==4) {
                    // The owner is on the other side when a guest lands the last P2 hit.
                    // The mantle must not turn to the owner or spawn another Fox behind them.
                    faceFox(owner,center,0,-7);
                    fox.setYBodyRot(63.25f);
                    var token=fox.getUUID();
                    var raised=fox.position();
                    require(raised.distanceToSqr(BlackFoxVoidBeat.position(center,0))<1e-8,
                            "phase two is already rooted at hover height");
                    fox.invulnerableTime=0;
                    require(fox.hurt(guest.damageSources().playerAttack(guest),2000)
                            && fox.shadowPattern()==DEVOUR && !fox.shadowKnot() && knot.isRemoved(),
                            "normal lethal body hit from an uncut clamp dismisses the knot and starts P3");
                    float health=fox.getHealth(),front=fox.shadowYaw();
                    require(Math.abs(front-Math.toRadians(63.25))<1e-5
                            && fox.position().distanceToSqr(raised)<1e-8,"no entry snap or owner retarget");
                    for(int age=0;age<BlackFoxVoidBeat.END;age++) {
                        if(age>0)t.incrementAndGet();
                        fox.setDeltaMovement(1,.4,-1);
                        fight.tick(owner); fight.tick(owner);
                        require(BlackFoxEncounters.registered(fox) && level.getEntity(token)==fox
                                && !BlackFoxEncounters.defeated(fox) && !fox.voidCombat()
                                && fox.shadowPattern()==DEVOUR && fox.shadowYaw()==front
                                && Math.abs(Math.toRadians(fox.yBodyRot)-front)<1e-5
                                && fox.position().distanceToSqr(BlackFoxVoidBeat.position(center,age))<1e-8
                                && fox.getDeltaMovement().lengthSqr()==0 && fox.getBbWidth()<2
                                && BlackFoxShadowFight.targets(fox,DEVOUR,center,front,age).isEmpty()
                                && !fox.hurt(owner.damageSources().playerAttack(owner),9) && fox.getHealth()==health,
                                "one rooted, harmless actor at growth tick "+age);
                    }
                    t.incrementAndGet(); fight.tick(owner);
                    require(fox.shadowPattern()==IDLE && fox.voidCombat() && fox.shadowYaw()==front
                            && fox.getBbWidth()>3.6 && fox.position().distanceToSqr(center)<1e-8
                            && level.getEntity(token)==fox && !fight.advanceDevour(BlackFoxVoidBeat.END),
                            "exactly one handoff; the original actor becomes hittable at the same feet");
                    break;
                }
                switch(attempt) {
                    case 1 -> require(knot.hurt(owner.damageSources().playerAttack(owner),.5f),"ordinary weak melee cut");
                    case 2 -> {
                        var arrow=new Arrow(level,guest,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));
                        arrow.setPos(knot.getBoundingBox().getCenter().add(0,0,2.3));
                        arrow.setDeltaMovement(0,0,-2.5);
                        require(level.addFreshEntity(arrow),"publish a real guest arrow");
                        try { arrow.tick(); } finally { arrow.discard(); }
                    }
                    case 3 -> {
                        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(
                                ResourceLocation.parse("slashblade:abstract_summoned_sword")).orElseThrow();
                        var shot=(EntityAbstractSummonedSword)type.create(level);
                        require(shot!=null,"native phantom sword");
                        shot.setOwner(guest); shot.setDamage(5);
                        shot.setPos(knot.getBoundingBox().getCenter().add(0,0,1.5));
                        require(level.addFreshEntity(shot),"publish a real guest phantom");
                        try { shot.doForceHitEntity(knot); } finally { shot.discard(); }
                    }
                    default -> throw new AssertionError();
                }
                require(fox.shadowPattern()==OPEN && !fox.shadowKnot() && knot.isRemoved()
                        && !knot.hurt(owner.damageSources().playerAttack(owner),9)
                        && fox.combat().damageTaken(10)>10 && fox.getHealth()==hp && !BlackFoxEncounters.defeated(fox),
                        "cut "+attempt+" cancels the clamp once without granting victory");
                t.addAndGet(OPEN.length-1); fight.tick(owner);
                require(fox.shadowPattern()==OPEN && !fox.shadowKnot(),"whole party opening lasts beyond old impact");
                t.incrementAndGet(); fight.tick(owner);
                require(fox.shadowPattern()==IDLE,"opening expires on time");
            }
            faceFox(owner,center,0,4); faceFox(guest,center,0,9);
            t.addAndGet(IDLE.length); fight.tick(owner);
            require(fox.shadowPattern()==SWEEP,"real low sweep");
            t.addAndGet(SWEEP.impact+12); fight.tick(owner);
            require(fox.shadowPattern()==BREACH && !fight.onScar(owner.damageSources().playerAttack(owner)),
                    "scar is not active until the head lowers");
            t.addAndGet(MARK_START); fight.tick(owner);
            require(fox.getBoundingBox().contains(center.add(1.12,.15,1.22))
                    && fox.getBoundingBox().contains(center.add(-1.12,.15,1.22))
                    && fox.getBoundingBox().contains(markCenter(center,fox.shadowYaw())),"both paws and jaw accept body hits");
            var hit=owner.damageSources().playerAttack(owner);
            require(fight.onScar(hit),"aligned aim inside the visible mark");
            hp=fox.getHealth(); fox.invulnerableTime=0;
            require(fox.hurt(hit,6),"authorized mark hit");
            float scarDamage=hp-fox.getHealth();
            faceFox(owner,center,1.1,4);
            require(!fight.onScar(hit),"lateral miss is ordinary damage");
            hp=fox.getHealth(); fox.invulnerableTime=0;
            require(fox.hurt(hit,6) && hp>fox.getHealth() && hp-fox.getHealth()<scarDamage,
                    "normal off-mark melee remains effective");
            t.addAndGet(MARK_END-MARK_START); fight.tick(owner); faceFox(owner,center,0,4);
            require(!fight.onScar(hit),"the visual and bonus end together");
            fox.invulnerableTime=0;
            require(fox.hurt(hit,2000) && fox.shadowPattern()==RELEASE && BlackFoxEncounters.defeated(fox),
                    "ordinary attack during recovery rescues the living actor without a QTE");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_SECOND_PASS: locked duet, one knot, miss, melee, actual arrow, native phantom callback, guest/outsider, rooted 60-tick growth, scar and body, release");
        } finally {
            if(!fox.isRemoved()) BlackFoxEncounters.retire(fox);
        }
    }
    private static void faceFox(FakePlayer actor,Vec3 at,double x,double z) {
        actor.moveTo(at.x+x,at.y,at.z+z,180,11.25f);
    }
    private static void require(boolean ok,String message) {
        if(!ok) throw new IllegalStateException("Second blade fixture: "+message);
    }
    private NativeBlackSecondBladeVerification() {}
}
