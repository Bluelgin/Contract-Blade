package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxSecondBlade.*;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Native shrine duel. Each party shares one clock, one locked footprint and at most one live knot. */
final class BlackFoxShadowFight {
    private final BlackFoxBossEntity fox;
    private final LongSupplier clock;
    private final boolean diagnostics;
    private BlackFoxShadowPattern pattern=IDLE;
    private long start;
    private int processed=-1;
    private Vec3 anchor;
    private float yaw;
    private int turn;
    private boolean engaged,unbound,taughtDuet,taughtKnot,taughtMark;
    private BlackFoxCoreEntity knot;
    private double travel;

    BlackFoxShadowFight(BlackFoxBossEntity fox,LongSupplier clock) {
        this.fox=fox;
        this.clock=clock;
        diagnostics=Boolean.getBoolean("contractblade.voidRitualVerify")
                && fox.getServer()!=null && fox.getServer().isDedicatedServer()
                && "CBVoidFixture".equals(fox.getServer().getWorldData().getLevelName());
    }
    private long now() { return clock.getAsLong(); }
    private int age() { return (int)(now()-start); }
    private Vec3 center() { return fox.shadowArenaCenter(); }
    boolean unbound() { return unbound; }
    boolean voidForm() { return fox.shadowVoid(); }
    void manifest() {
        // Carry forward the mantle's last visible bearing, not a new aim at the party leader.
        // Its locked attack yaw can be stale if the final hit came during a free-facing idle.
        var heading=Math.toRadians(fox.yBodyRot);
        unbound=true; turn=0;
        begin(DEVOUR,center(),heading);
        fox.beginShadowVoid();
        advanceDevour(0);
        message("maid_weapon.fox.shadow.devour");
    }
    boolean advanceDevour(int age) {
        if(pattern!=DEVOUR) return false;
        // Re-pin after vanilla travel even on duplicate callbacks; cues still fire once.
        fox.setPos(BlackFoxVoidBeat.position(anchor,age));
        fox.setDeltaMovement(Vec3.ZERO);
        faceLocked();
        if(age<=processed) return false;
        processed=age;
        if (age==BlackFoxVoidBeat.ROOT) {
            // 2.68 s inhale compressed to 1.41 s: the centre falls quiet before the impact.
            fox.playSound(BlackFoxShadowSound.CUE.get(),.65f,1.90f);
            trace("growth",0);
        } else if (age==BlackFoxVoidBeat.LAND) {
            fox.playSound(BlackFoxShadowSound.SNAP.get(),.74f,.82f);
            trace("grounded",0);
        }
        if(age<BlackFoxVoidBeat.END) return false;
        begin(IDLE,anchor,yaw);
        message("maid_weapon.fox.shadow.void_ready");
        return true;
    }
    boolean recovering() { return vulnerable(pattern,age()); }
    boolean blocks() { return pattern==UNBOUND || pattern==TETHER || pattern==RELEASE || pattern==DEVOUR; }
    void phase(BlackFoxShadowPattern next) { begin(next,center(),yaw); }
    void release(Vec3 at) {
        begin(RELEASE,at,yaw);
        fox.playSound(BlackFoxShadowSound.SECOND_RESCUE.get(),.86f,1f);
    }
    void holdPossessed() {
        if(unbound) {
            var site=center().add(0,BlackFoxPossessionBeat.HOVER,0);
            fox.setPos(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
        }
    }
    void settlePurified() {
        if(unbound) {
            var site=(voidForm() ? anchor : center())
                    .add(0,(voidForm() ? .77 : BlackFoxPossessionBeat.HOVER)*(1-BlackFoxDomainBeat.smooth(14,30,age())),0);
            fox.setPos(site.x,site.y,site.z);
        }
    }

    private void begin(BlackFoxShadowPattern next,Vec3 at,double rotation) {
        clearKnot();
        pattern=next; start=now(); anchor=at; yaw=(float)rotation;
        processed=-1; travel=0;
        fox.syncShadow(next,at,yaw,start,unbound);
        if (next.attacks() || next==BREACH || next==OPEN) {
            fox.setDeltaMovement(Vec3.ZERO);
            faceLocked();
        }
        if (next==DUET && !taughtDuet) {
            taughtDuet=true; message("maid_weapon.fox.shadow.second_draw");
        }
        trace("begin",0);
    }
    void tick(ServerPlayer owner) {
        var target=BlackFoxEncounters.members(fox).stream().filter(p -> BlackFoxEncounters.member(fox,p))
                .min(java.util.Comparator.comparingDouble(fox::distanceToSqr)).orElse(owner);
        if (!engaged) {
            face(target.position());
            if (fox.distanceToSqr(target)>22*22 && fox.getHealth()>=fox.getMaxHealth()) return;
            engaged=true; begin(IDLE,fox.position(),0);
            message("maid_weapon.fox.shadow.awake");
        }
        int age=age();
        var pos=target.position();
        if (!unbound && fox.getHealth()<=fox.getMaxHealth()*.5f) {
            unbound=true; turn=0;
            // The anchor remembers the departure for its ink afterimage, not a path to interpolate.
            var from=fox.position();
            var site=center();
            var look=pos.subtract(site);
            double direction=look.horizontalDistanceSqr()<.001 ? yaw : Math.atan2(-look.x,look.z);
            fox.teleportTo(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
            face(forward(site,direction,1));
            begin(UNBOUND,from,direction);
            message("maid_weapon.fox.shadow.unbound");
            return;
        }
        if (pattern==DEVOUR) {
            advanceDevour(age);
            return;
        }
        if (pattern==UNBOUND) {
            var site=BlackFoxPossessionBeat.position(center(),age);
            fox.setPos(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
            faceLocked();
            if(age>=pattern.length) choose(pos);
            return;
        }
        if(!voidForm()) holdPossessed();
        if (pattern==IDLE) {
            face(pos);
            double distance=fox.position().subtract(pos).horizontalDistance();
            if(voidForm() && distance>STANDOFF) approach(pos,Math.min(.36,distance-STANDOFF));
            else if(!unbound && distance>3.1) approach(pos,Math.min(.27,distance-3.1));
            else fox.setDeltaMovement(Vec3.ZERO);
            // Close the initial gap for a real melee opener; a fleeing target cannot stall the duel.
            if(age>=pattern.length && (unbound || turn>0 || distance<=DUET_RANGE || age>=72)) choose(pos);
            return;
        }
        if (!pattern.attacks() && pattern!=OPEN && pattern!=BREACH) return;
        fox.setDeltaMovement(Vec3.ZERO);
        faceLocked();
        if (age<=processed) return; // Two callbacks in one world tick never emit a second hit/objective.
        processed=age;
        if (pattern==OPEN || pattern==BREACH) {
            if (pattern==BREACH && age==MARK_START) {
                fox.playSound(BlackFoxShadowSound.SECOND_DRAW.get(),.8f,.89f);
                if(!taughtMark) { taughtMark=true; message("maid_weapon.fox.shadow.scar"); }
            }
            if (age>=pattern.length) begin(IDLE,fox.position(),yaw);
            return;
        }
        if (pattern==DIVERT) {
            if (age==DIVERT_TURN) exposeKnot();
            if (knot!=null && (!knotWindow(age) || knot.isRemoved())) clearKnot();
        }
        if (pattern==DUET && age==DUET_SECOND-8)
            fox.playSound(BlackFoxShadowSound.SECOND_DRAW.get(),.79f,1f);
        if (age==Math.max(1,pattern.impact-14)) fox.playSound(BlackFoxShadowSound.CUE.get(),.56f,1f);
        if (strike(pattern,age)) impact(age);
        if (voidForm() && pattern==HUNT && age>=pattern.impact && age<=pattern.impact+8) lunge(age);
        if (voidForm() && (pattern==SWEEP || pattern==HUNT) && age>=pattern.impact+12) {
            // The fox faces the challenger once, then cannot track a retreat or a switch of aggro.
            var d=pos.subtract(fox.position());
            begin(BREACH,fox.position(),d.horizontalDistanceSqr()<.001?yaw:Math.atan2(-d.x,d.z));
        } else if(age>=pattern.length) begin(IDLE,fox.position(),yaw);
    }
    private void choose(Vec3 target) {
        var site=center();
        var from=fox.position();
        var delta=target.subtract(from);
        double toward=delta.horizontalDistanceSqr()<.001 ? yaw : Math.atan2(-delta.x,delta.z);
        var kind=move(unbound,voidForm(),turn++,delta.horizontalDistance());
        switch (kind) {
            case SWEEP,HUNT,DUET -> begin(kind,new Vec3(from.x,site.y,from.z),toward);
            case SNARE -> begin(kind,new Vec3(target.x,site.y,target.z),toward);
            case MAW,DIVERT -> begin(kind,site,mawYaw(target.x-site.x,target.z-site.z));
            case FOLD -> begin(kind,site,Math.abs(target.x-site.x)>=Math.abs(target.z-site.z)?0:Math.PI*.5);
            default -> throw new IllegalStateException("Not a shadow attack");
        }
    }
    private void lunge(int age) {
        double desired=15*BlackFoxDomainBeat.smooth(0,8,age-pattern.impact);
        for (var player:BlackFoxEncounters.members(fox)) if (BlackFoxEncounters.member(fox,player))
            desired=capTravel(desired,travel,local(player.position().subtract(anchor),yaw));
        travel=desired;
        var to=forward(anchor,yaw,travel);
        var c=center();
        fox.setPos(c.x+Math.clamp(to.x-c.x,-20,20),c.y,c.z+Math.clamp(to.z-c.z,-20,20));
    }

    private void exposeKnot() {
        fox.playSound(BlackFoxShadowSound.SECOND_DRAW.get(),.82f,1f);
        if (knot!=null || !BlackFoxEncounters.registered(fox)) return;
        var objective=BlackFoxBossCompat.CORE.get().create(fox.level());
        if (objective==null) return;
        objective.initializeDiversion(fox);
        objective.setPos(knotCenter(anchor,yaw).add(0,-objective.getBbHeight()*.5,0));
        if (!fox.level().addFreshEntity(objective)) { objective.discard(); return; }
        knot=objective;
        fox.shadowKnot(true);
        if (!taughtKnot) { taughtKnot=true; message("maid_weapon.fox.shadow.cut_knot"); }
        trace("knot-live",1);
    }
    boolean canCut(BlackFoxCoreEntity core) {
        return core==knot && !core.isRemoved() && pattern==DIVERT && knotWindow(age())
                && BlackFoxEncounters.registered(fox);
    }
    void cutKnot(BlackFoxCoreEntity core) {
        if (!canCut(core)) return;
        trace("knot-cut",1);
        begin(OPEN,anchor,yaw); // Retire the sole target and the pending clamp atomically.
        fox.playSound(BlackFoxShadowSound.SECOND_TETHER.get(),.91f,1f);
        message("maid_weapon.fox.shadow.open");
    }
    private void clearKnot() {
        if (knot==null) return;
        var old=knot; knot=null;
        fox.shadowKnot(false);
        old.discard();
    }
    void close() { clearKnot(); }

    /** Classify only an otherwise authorized hit. Neither packet timing nor a QTE can create damage. */
    boolean onScar(DamageSource source) {
        if (pattern!=BREACH || !voidForm() || !markWindow(age())) return false;
        var direct=source.getDirectEntity();
        if (direct instanceof Projectile shot) {
            var step=shot.getDeltaMovement();
            return aligned(local(shot.position().subtract(step).subtract(anchor),yaw),
                    local(step,yaw),2*step.length()+1);
        }
        if (direct instanceof ServerPlayer player)
            return aligned(local(player.getEyePosition().subtract(anchor),yaw),
                    local(player.getLookAngle(),yaw),player.entityInteractionRange()+.65);
        return false;
    }
    void scarHit() {
        trace("scar-hit",1);
        var at=markCenter(anchor,yaw);
        ((ServerLevel)fox.level()).sendParticles(ParticleTypes.CRIT,at.x,at.y,at.z,5,.18,.11,.12,.025);
    }
    private void impact(int age) {
        var level=(ServerLevel)fox.level();
        var effect=switch(pattern) {
            case SWEEP -> BlackFoxShadowSound.TAIL;
            case HUNT -> BlackFoxShadowSound.RUSH;
            case FOLD -> BlackFoxShadowSound.FOLD;
            case SNARE -> BlackFoxShadowSound.WASH;
            case DUET -> age==DUET.impact ? BlackFoxShadowSound.TAIL : BlackFoxShadowSound.SNAP;
            default -> BlackFoxShadowSound.SNAP;
        };
        level.playSound(null,anchor.x,anchor.y,anchor.z,effect.get(),SoundSource.HOSTILE,.86f,1f);
        if (pattern!=MAW && pattern!=DIVERT) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                anchor.x,anchor.y+.35,anchor.z,7,1.25,.38,1.25,.04);
        float amount=switch(pattern) {
            case SWEEP -> 9; case SNARE -> 11; case MAW,DIVERT -> 16;
            case HUNT -> 12; case FOLD -> 13; case DUET -> age==DUET.impact ? 7 : 10;
            default -> 0;
        };
        var targets=targets(fox,pattern,anchor,yaw,age);
        trace("impact",targets.size());
        for (var member:targets) {
            if (member.hurt(fox.damageSources().mobAttack(fox),amount))
                fox.combat().pulse(member,pattern==DIVERT || pattern==MAW ? 5 : 3);
        }
    }
    static List<ServerPlayer> targets(BlackFoxBossEntity fox,BlackFoxShadowPattern pattern,Vec3 anchor,double yaw) {
        return targets(fox,pattern,anchor,yaw,pattern.impact);
    }
    static List<ServerPlayer> targets(BlackFoxBossEntity fox,BlackFoxShadowPattern pattern,Vec3 anchor,double yaw,int age) {
        if (!strike(pattern,age)) return List.of();
        return BlackFoxEncounters.members(fox).stream()
                .filter(p -> BlackFoxEncounters.member(fox,p))
                .filter(p -> {
                    double dx=p.getX()-anchor.x, dz=p.getZ()-anchor.z;
                    return hits(pattern,age,localX(dx,dz,yaw),localZ(dx,dz,yaw));
                }).toList();
    }
    private void message(String key) {
        for (var member:BlackFoxEncounters.members(fox))
            member.displayClientMessage(Component.translatable(key),true);
    }
    private void trace(String event,int count) {
        if (diagnostics) com.mojang.logging.LogUtils.getLogger().info(
                "NATIVE_BLACK_SECOND tick={} event={} pattern={} age={} hp={} count={} yaw={} anchor={}",
                now(),event,pattern,age(),fox.getHealth(),count,yaw,anchor);
    }
    private void faceLocked() { rotate((float)Math.toDegrees(yaw)); }
    private void face(Vec3 p) {
        Vec3 d=p.subtract(fox.position());
        if (d.horizontalDistanceSqr()>=.001) rotate((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
    }
    private void rotate(float angle) {
        fox.setYRot(angle); fox.setYBodyRot(angle); fox.setYHeadRot(angle);
    }
    private void approach(Vec3 p,double speed) {
        Vec3 step=p.subtract(fox.position()).multiply(1,0,1);
        double distance=step.horizontalDistance();
        fox.setDeltaMovement(distance<.35 ? Vec3.ZERO : step.scale(Math.min(speed,distance)/distance));
        fox.setPos(fox.getX(),center().y,fox.getZ());
    }
}
