package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Server clock shared by the snap, the continuous intake and the safe handoff to combat. */
record BlackFoxPossessionBeat(float draw,float intake,float settle,float charge,float reach) {
    static final int RISE=23, INTAKE=40, FORCE=100, END=120;
    static final double HOVER=.43;

    static BlackFoxPossessionBeat at(float t) {
        float draw=smooth(5,35,t)*(1-smooth(INTAKE,INTAKE+8,t));
        float settle=smooth(FORCE,FORCE+2,t)*(1-smooth(FORCE+5,END,t));
        float intake=t<INTAKE || t>=FORCE ? 0 : .72f+.28f*smooth(INTAKE,FORCE-12,t);
        // Keep the conduit connected to the body until its tail leaves the horizon and enters her.
        float reach=1-.997f*smooth(FORCE-5,FORCE,t);
        return new BlackFoxPossessionBeat(draw,intake,settle,smooth(FORCE+2,END-4,t),reach);
    }
    // World order, not camera-facing order: east, south, west, north.
    enum InflowSide {
        EAST(1,0,0,6.2,8.2), SOUTH(0,1,3.4f,-5.1,10.9),
        WEST(-1,0,1.5f,8.5,7.1), NORTH(0,-1,4.2f,-4.6,9.7);
        final int x,z;
        final float delay;
        final double lateral,crest;
        InflowSide(int x,int z,float delay,double lateral,double crest) {
            this.x=x; this.z=z; this.delay=delay; this.lateral=lateral; this.crest=crest;
        }
        Vec3 point(float u,double floor,double seed) {
            double run=BlackFoxShadowPattern.ARENA_EDGE+11.5+seed*4;
            double r=run*(1-Math.pow(u,1.59))+.05;
            double rise=smooth(0,.29f,u);
            double height=(floor-7.7)*(1-rise)+1.26*rise
                    +crest*smooth(.04f,.28f,u)*(1-smooth(.36f,.92f,u));
            double cross=lateral*(1-smooth(.22f,1,u))+Math.sin(u*6.1+seed*3)*2.65*u*(1-u)*4;
            return new Vec3(x*r-z*cross,height,z*r+x*cross);
        }
    }
    static float front(float t,InflowSide side) {
        float start=RISE+side.delay;
        float u=Math.clamp((t-start)/(INTAKE-start),0,1);
        return u*(.48f+.52f*u);
    }
    static Vec3 position(Vec3 center,float time) {
        return center.add(0,HOVER*smooth(2,24,time),0);
    }
    static float recoil(float age,float distance) {
        return .24f*pulse(age,0,distance)+.88f*pulse(age,FORCE,distance);
    }
    private static float pulse(float age,float impact,float distance) {
        float t=age-impact-Math.clamp(distance*.12f,.12f,5);
        return smooth(0,1.7f,t)*(1-smooth(2.8f,12.4f,t))*(1-.72f*smooth(7,41,distance));
    }
}
