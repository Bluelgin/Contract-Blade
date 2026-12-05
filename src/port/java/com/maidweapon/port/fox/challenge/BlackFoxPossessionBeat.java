package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Center, intrude, reject, hold silence, then forcibly take the body. The transition itself never hits. */
record BlackFoxPossessionBeat(float approach,float admit,float reject,float forced,float charge) {
    static final int CENTER=24, REJECT=43, FORCE=66, END=106;
    static final double HOVER=.43;
    static BlackFoxPossessionBeat at(float t) {
        float approach=smooth(0,CENTER,t);
        float admit=smooth(21,35,t)*(1-smooth(38,REJECT,t));
        float reject=t<REJECT?0:1-smooth(REJECT+1,56,t);
        float forced=t<FORCE?0:1-smooth(FORCE+1,86,t);
        float charge=.33f*admit+(t>=FORCE ? .60f+.40f*smooth(FORCE,81,t) : 0);
        return new BlackFoxPossessionBeat(approach,admit,reject,forced,charge);
    }
    static Vec3 position(Vec3 from,Vec3 center,float time) {
        var p=at(time);
        double lift=time<FORCE?0:.23+.20*smooth(FORCE,79,time);
        return from.lerp(center,p.approach()).add(0,lift,0);
    }
    static float recoil(float age,float distance) {
        return .28f*pulse(age,CENTER,distance)+.38f*pulse(age,REJECT,distance)
                +pulse(age,FORCE,distance);
    }
    private static float pulse(float age,float impact,float distance) {
        float t=age-impact-Math.clamp(distance*.13f,.12f,5);
        return smooth(0,1.15f,t)*(1-smooth(2.1f,10.5f,t))*(1-.72f*smooth(7,41,distance));
    }
}
