package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Server clock shared by the snap, the continuous intake and the safe handoff to combat. */
record BlackFoxPossessionBeat(float draw,float intake,float settle,float charge,float reach) {
    static final int RISE=33, INTAKE=40, FORCE=100, END=120;
    static final double HOVER=.43;

    static BlackFoxPossessionBeat at(float t) {
        float draw=smooth(5,35,t)*(1-smooth(INTAKE,INTAKE+8,t));
        float settle=smooth(FORCE,FORCE+2,t)*(1-smooth(FORCE+5,END,t));
        float intake=t<INTAKE || t>=FORCE ? 0 : .72f+.28f*smooth(INTAKE,FORCE-12,t);
        // Keep the conduit connected to the body until its tail leaves the opening and enters her.
        float reach=1-.997f*smooth(FORCE-5,FORCE,t);
        return new BlackFoxPossessionBeat(draw,intake,settle,smooth(FORCE+2,END-4,t),reach);
    }
    static float aperture(float t) {
        return smooth(15,RISE-1,t)*(1-smooth(FORCE-7,FORCE+3,t));
    }
    static float front(float t) {
        float u=Math.clamp((t-RISE)/(INTAKE-RISE),0,1);
        return u*(.40f+.60f*u);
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
