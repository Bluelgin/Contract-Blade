package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Approach, gather, absorb, settle. Each packet moves only toward the host. */
record BlackFoxPossessionBeat(float approach,float draw,float intake,float settle,float charge) {
    static final int CENTER=24, FORCE=54, END=92;
    static final double HOVER=.43;
    record Packet(double tail,double head,double coverage) {}

    static BlackFoxPossessionBeat at(float t) {
        float draw=smooth(19,35,t)*(1-smooth(61,78,t));
        float intake=smooth(37,55,t)*(1-smooth(62,79,t));
        float settle=smooth(47,63,t)*(1-smooth(70,90,t));
        return new BlackFoxPossessionBeat(smooth(0,CENTER,t),draw,intake,settle,smooth(32,72,t));
    }
    static Packet packet(float time,double start,double travel) {
        double u=Math.clamp((time-start)/travel,0,1);
        double head=u*u*(1.41-.41*u);
        double drain=Math.clamp((time-start-travel)/7,0,1);
        double tail=Math.max(0,head-(.57-.125*head)*(1-drain));
        double gain=Math.clamp((time-start)/5,0,1)*(1-drain);
        return new Packet(tail,head,gain);
    }
    static Vec3 position(Vec3 from,Vec3 center,float time) {
        return from.lerp(center,smooth(0,CENTER,time)).add(0,HOVER*smooth(46,68,time),0);
    }
    static float recoil(float age,float distance) {
        return .19f*pulse(age,CENTER,distance)+.76f*pulse(age,FORCE,distance);
    }
    private static float pulse(float age,float impact,float distance) {
        float t=age-impact-Math.clamp(distance*.12f,.12f,5);
        return smooth(0,1.7f,t)*(1-smooth(2.8f,12.4f,t))*(1-.72f*smooth(7,41,distance));
    }
}
