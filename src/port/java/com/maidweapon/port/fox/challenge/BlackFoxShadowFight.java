package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Native shrine duel: one visible move at a time, with server-owned locked footprints. */
final class BlackFoxShadowFight {
    private final BlackFoxBossEntity fox;
    private BlackFoxShadowPattern pattern = IDLE;
    private long start;
    private Vec3 anchor;
    private double yaw;
    private int turn;
    private boolean engaged, unbound;
    BlackFoxShadowFight(BlackFoxBossEntity fox) { this.fox=fox; }
    private long now() { return fox.level().getGameTime(); }
    private Vec3 center() { return fox.shadowArenaCenter(); }
    boolean unbound() { return unbound; }
    boolean voidForm() { return fox.shadowVoid(); }
    void manifest(ServerPlayer target) {
        unbound=true; turn=0;
        var site=center();
        var look=target.position().subtract(site);
        double direction=look.horizontalDistanceSqr()<.001 ? yaw : Math.atan2(-look.x,look.z);
        fox.teleportTo(site.x,site.y+BlackFoxPossessionBeat.HOVER,site.z);
        fox.setDeltaMovement(Vec3.ZERO);
        begin(DEVOUR,site,direction);
        fox.beginShadowVoid();
        message("maid_weapon.fox.shadow.devour");
    }
    boolean advanceDevour(int age) {
        if(pattern!=DEVOUR || age<BlackFoxVoidBeat.END) return false;
        var site=center();
        fox.setPos(site.x,site.y,site.z);
        begin(IDLE,site,yaw);
        message("maid_weapon.fox.shadow.void_ready");
        return true;
    }
    boolean recovering() { return vulnerable(pattern,(int)(now()-start)); }
    boolean blocks() { return pattern == UNBOUND || pattern == TETHER || pattern == RELEASE || pattern == DEVOUR; }
    void phase(BlackFoxShadowPattern next) {
        begin(next,center(),yaw);
    }
    void release(Vec3 knot) { begin(RELEASE,knot,yaw); }
    void holdPossessed() {
        if(unbound) {
            var site=center().add(0,BlackFoxPossessionBeat.HOVER,0);
            fox.setPos(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
        }
    }
    void settlePurified() {
        if(unbound) {
            float age=(float)(now()-start);
            var site=(voidForm() ? anchor : center())
                    .add(0,(voidForm() ? .77 : BlackFoxPossessionBeat.HOVER)*(1-BlackFoxDomainBeat.smooth(14,30,age)),0);
            fox.setPos(site.x,site.y,site.z);
        }
    }
    private void begin(BlackFoxShadowPattern next, Vec3 at, double rotation) {
        pattern=next; start=now(); anchor=at; yaw=rotation;
        fox.syncShadow(next,at,(float)yaw,start,unbound);

    }
    void tick(ServerPlayer owner) {
        var target = BlackFoxEncounters.members(fox).stream().filter(p -> BlackFoxEncounters.member(fox,p))
                .min(java.util.Comparator.comparingDouble(fox::distanceToSqr)).orElse(owner);
        if (!engaged) {
            face(target.position());
            if (fox.distanceToSqr(target)>22*22) return;
            engaged=true; begin(IDLE,fox.position(),0);
            message("maid_weapon.fox.shadow.awake");
        }
        int age=(int)(now()-start);
        var pos=target.position();
        if (!unbound && pattern==IDLE && fox.getHealth() <= fox.getMaxHealth()*.5f) {
            unbound=true; turn=0;
            // The anchor remembers the departure for its ink afterimage, not a path to interpolate.
            var from=fox.position();
            var site=center();
            var look=pos.subtract(site);
            double direction=look.horizontalDistanceSqr()<.001 ? yaw : Math.atan2(-look.x,look.z);
            fox.teleportTo(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
            face(site.add(-Math.sin(direction),0,Math.cos(direction)));
            begin(UNBOUND,from,direction);
            message("maid_weapon.fox.shadow.unbound");
            return;
        }
        if (pattern==DEVOUR) {
            fox.setDeltaMovement(Vec3.ZERO);
            advanceDevour(age);
            return;
        }
        if (pattern==UNBOUND) {
            var site=BlackFoxPossessionBeat.position(center(),age);
            fox.setPos(site.x,site.y,site.z);
            fox.setDeltaMovement(Vec3.ZERO);
            face(site.add(-Math.sin(yaw),0,Math.cos(yaw)));
            if(age>=pattern.length) choose(pos);
            return;
        }
        if(!voidForm()) holdPossessed();
        if (pattern==IDLE) {
            face(pos);
            if (voidForm() && fox.distanceToSqr(target)>6*6) approach(pos,.36);
            else if (!unbound && fox.distanceToSqr(target)>3.4*3.4) approach(pos,.27);
            else fox.setDeltaMovement(Vec3.ZERO);
            if(age>=pattern.length) choose(pos);
            return;
        }
        if (!pattern.attacks()) return;
        fox.setDeltaMovement(Vec3.ZERO);
        if (pattern==SWEEP || pattern==HUNT) face(anchor.add(-Math.sin(yaw),0,Math.cos(yaw)));
        else if (pattern==MAW && age<pattern.impact-9) {
            face(center().add(-Math.sin(yaw)*13,0,Math.cos(yaw)*13));
        }
        if (age==pattern.impact-14) fox.playSound(BlackFoxShadowSound.CUE.get(),.56f,1f);
        if (age==pattern.impact) impact();
        if(voidForm() && pattern==HUNT && age>=pattern.impact && age<=pattern.impact+8) {
            double travel=15*BlackFoxDomainBeat.smooth(0,8,age-pattern.impact);
            var to=anchor.add(-Math.sin(yaw)*travel,0,Math.cos(yaw)*travel);
            var c=center();
            fox.setPos(c.x+Math.clamp(to.x-c.x,-17,17),c.y,c.z+Math.clamp(to.z-c.z,-17,17));
        }
        if(age>=pattern.length) begin(IDLE,fox.position(),yaw);
    }
    private void choose(Vec3 target) {
        var center=center();
        var from=fox.position();
        var delta=target.subtract(from);
        var kind=voidForm() ? switch(Math.floorMod(turn++,3)) {
            case 0 -> HUNT;
            case 1 -> SWEEP;
            default -> SNARE;
        } : next(unbound,turn++,delta.horizontalDistance());
        switch (kind) {
            case SWEEP, HUNT -> begin(kind,new Vec3(from.x,center.y,from.z),Math.atan2(-delta.x,delta.z));
            case SNARE -> begin(kind,new Vec3(target.x,center.y,target.z),0);
            case MAW -> begin(kind,center,mawYaw(target.x-center.x,target.z-center.z));
            case FOLD -> begin(kind,center,Math.abs(target.x-center.x)>=Math.abs(target.z-center.z)?0:Math.PI*.5);
            default -> throw new IllegalStateException("Not a shadow attack");
        }
    }
    private void impact() {
        var level=(ServerLevel)fox.level();
        var effect = switch (pattern) {
            case SWEEP -> BlackFoxShadowSound.TAIL;
            case HUNT -> BlackFoxShadowSound.RUSH;
            case FOLD -> BlackFoxShadowSound.FOLD;
            case SNARE -> BlackFoxShadowSound.WASH;
            default -> BlackFoxShadowSound.SNAP;
        };
        level.playSound(null,anchor.x,anchor.y,anchor.z,effect.get(),net.minecraft.sounds.SoundSource.HOSTILE,.86f,1f);
        if(pattern!=MAW) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                anchor.x, anchor.y+.35, anchor.z,11,1.5,.45,1.5,.045);
        resolveHit(fox,pattern,anchor,yaw);
    }
    static java.util.List<ServerPlayer> targets(BlackFoxBossEntity fox,BlackFoxShadowPattern pattern,Vec3 anchor,double yaw) {
        if (!pattern.attacks()) return java.util.List.of();
        return BlackFoxEncounters.members(fox).stream()
                .filter(p -> BlackFoxEncounters.member(fox,p))
                .filter(p -> {
                    double dx=p.getX()-anchor.x, dz=p.getZ()-anchor.z;
                    return pattern.hits(localX(dx,dz,yaw),localZ(dx,dz,yaw));
                }).toList();
    }
    private static void resolveHit(BlackFoxBossEntity fox,BlackFoxShadowPattern pattern,Vec3 anchor,double yaw) {
        // Only this tick can hit; dodging doesn't require a specific weapon or skill mod.
        float amount=switch(pattern) { case SWEEP -> 9; case SNARE -> 11; case MAW -> 16; case HUNT -> 12; case FOLD -> 13; default -> 0; };
        for (var member:targets(fox,pattern,anchor,yaw)) {
            if (member.hurt(fox.damageSources().mobAttack(fox),amount))
                fox.combat().pulse(member,pattern==MAW ? 5 : 4);
        }
    }
    private void message(String key) {
        for (var member:BlackFoxEncounters.members(fox))
            member.displayClientMessage(Component.translatable(key),true);
    }
    private void face(Vec3 p) {
        Vec3 d=p.subtract(fox.position());
        if (d.horizontalDistanceSqr() < .001) return;
        float angle=(float)(Math.atan2(-d.x,d.z)*180/Math.PI);
        fox.setYRot(angle); fox.setYBodyRot(angle); fox.setYHeadRot(angle);
    }
    private void approach(Vec3 p,double speed) {
        Vec3 step=p.subtract(fox.position()).multiply(1,0,1);
        double distance=step.horizontalDistance();
        fox.setDeltaMovement(distance < .35 ? Vec3.ZERO : step.scale(Math.min(speed,distance)/distance));
        fox.setPos(fox.getX(),center().y,fox.getZ());
    }
}
