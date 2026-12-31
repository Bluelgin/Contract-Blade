package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import net.minecraft.world.phys.Vec3;

/** Rules in the actor's locked (+Z forward) frame. All times are server ticks, not render frames. */
final class BlackFoxSecondBlade {
    static final double STANDOFF=3.25;
    static final float OPEN_DAMAGE=1.35f, MARK_DAMAGE=1.60f;

    static BlackFoxShadowPattern move(boolean unbound,boolean full,int turn,double distance) {
        if (full) return switch(Math.floorMod(turn,3)) {
            case 0 -> distance>SWEEP_RANGE ? HUNT : SWEEP;
            case 1 -> HUNT;
            default -> SNARE;
        };
        if (!unbound) {
            // Do not advertise a melee sweep to an opponent the first blade cannot reach.
            if (distance<=DUET_RANGE && Math.floorMod(turn,3)!=1) return DUET;
            return next(false,turn,distance);
        }
        // The old half-arena bite is now the first tell, NEVER the final damage mask.
        return switch(Math.floorMod(turn,4)) {
            case 0,2 -> DIVERT;
            case 1 -> SNARE;
            default -> FOLD;
        };
    }

    static boolean knotWindow(int age) { return age>=DIVERT_TURN && age<DIVERT.impact; }
    static boolean markWindow(int age) { return age>=MARK_START && age<MARK_END; }
    static boolean strike(BlackFoxShadowPattern move,int age) {
        return move.attacks() && (age==move.impact || move==DUET && age==DUET_SECOND);
    }
    static boolean hits(BlackFoxShadowPattern move,int age,double x,double z) {
        if (!strike(move,age)) return false;
        if (move==DUET && age==DUET_SECOND) return Math.abs(x)<=DUET_HALF && z>=0 && z<=DUET_LENGTH;
        return move.hits(x,z);
    }
    static Vec3 local(Vec3 d,double yaw) {
        return new Vec3(localX(d.x,d.z,yaw),d.y,localZ(d.x,d.z,yaw));
    }
    static Vec3 forward(Vec3 from,double yaw,double ahead) {
        return from.add(-Math.sin(yaw)*ahead,0,Math.cos(yaw)*ahead);
    }
    static Vec3 knotCenter(Vec3 origin,double yaw) {
        return forward(origin,yaw,KNOT_Z).add(0,KNOT_Y,0);
    }
    static Vec3 markCenter(Vec3 origin,double yaw) {
        return forward(origin,yaw,MARK_Z).add(0,MARK_Y,0);
    }

    /** The scar is a bonus region on the existing body, not an invisible mob placed in front of it. */
    static boolean aligned(Vec3 from,Vec3 ray,double reach) {
        if (from.z<MARK_Z || ray.z>=-1e-6 || !(reach>0)) return false;
        double t=(MARK_Z-from.z)/ray.z;
        return t*t*ray.lengthSqr()<=reach*reach
                && Math.abs(from.x+t*ray.x)<=MARK_HALF_X
                && Math.abs(from.y+t*ray.y-MARK_Y)<=MARK_HALF_Y;
    }

    /** The ink may race the whole lane. The body stops short of every party member in its path. */
    static double capTravel(double desired,double current,Vec3 member) {
        if (Math.abs(member.x)>STANDOFF || member.z<current) return desired;
        return Math.min(desired,Math.max(current,member.z-STANDOFF));
    }

    private BlackFoxSecondBlade() {}
}
