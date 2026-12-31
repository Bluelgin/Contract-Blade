package com.maidweapon.port.fox.challenge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.Vec3;

/** Server-owned entrance plane. A distance-to-altar check alone can never start a fight. */
public record BlackFoxWorldRift(BlockPos foot, Direction front) {
    public static final double HALF_WIDTH=.68, HEIGHT=2.65;
    static final double MAX_STEP_SQ=1.6*1.6;

    public BlackFoxWorldRift {
        if (front.getAxis().isVertical()) throw new IllegalArgumentException("Rift must be upright");
        foot=foot.immutable();
    }
    public Vec3 base() { return Vec3.atBottomCenterOf(foot); }
    public Vec3 normal() { return Vec3.atLowerCornerOf(front.getNormal()); }
    public Vec3 across() { return Vec3.atLowerCornerOf(front.getClockWise().getNormal()); }
    double side(Vec3 point) { return point.subtract(base()).dot(normal()); }
    double lane(Vec3 point) { return point.subtract(base()).dot(across()); }

    /** Reject teleports, wrong-way/side entries and feet outside the upright opening. */
    boolean crossed(Vec3 before, Vec3 after) {
        double advance=before.distanceToSqr(after), a=side(before), b=side(after);
        if (!Double.isFinite(advance) || advance>MAX_STEP_SQ || a<=0 || b>0 || a-b<1e-5) return false;
        var hit=before.lerp(after,a/(a-b));
        double dy=hit.y-base().y;
        return Math.abs(lane(hit))<=HALF_WIDTH && dy>=-.25 && dy<=.60;
    }

    boolean staysBeyond(Vec3 feet) {
        return side(feet)<.08 && side(feet)>-3.0 && Math.abs(lane(feet))<2.3
                && Math.abs(feet.y-base().y)<.95;
    }

    static BlackFoxWorldRift locate(ServerPlayer player, ItemFrame stand) {
        if (!(stand.level() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        var preferred=stand.getDirection().getOpposite();
        if (preferred.getAxis().isVertical()) preferred=player.getDirection().getOpposite();
        Direction[] headings={preferred,preferred.getClockWise(),preferred.getCounterClockWise(),preferred.getOpposite()};
        for (var heading:headings) for (int distance:new int[]{3,2,4}) for (int y:new int[]{0,-1,1,-2,2}) {
            var rift=new BlackFoxWorldRift(stand.getPos().relative(heading,distance).offset(0,y,0),heading);
            Vec3 base=rift.base(), normal=rift.normal();
            boolean safe=true;
            for (double offset:new double[]{-1,-.4,0,.4,1}) {
                for (double lane:new double[]{-.45,0,.45}) {
                    var p=base.add(normal.scale(offset)).add(rift.across().scale(lane));
                    if (!BlackFoxChallengeTravel.safe(player,level,p.x,p.y,p.z)) { safe=false; break; }
                }
                if (!safe) break;
            }
            if (safe) return rift;
        }
        return null;
    }
}
