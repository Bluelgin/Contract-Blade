package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** A single arena-scale waterline, then a short unbroken rush into the body. */
record BlackFoxPossessionBeat(float approach,float draw,float intake,float settle,float charge) {
    static final int CENTER=24, BREACH=36, FORCE=52, END=86;
    static final double HOVER=.43;
    record Flood(float front,float cover,float crest,float sink) {}

    static Flood flood(float age) {
        float rush=Math.clamp((age-BREACH)/(FORCE-BREACH),0,1);
        // Start moving immediately and accelerate into the center; never sweep outward.
        float eased=rush*(.68f+.32f*rush);
        float front=.2f+23f*(1-eased);
        float cover=smooth(23,34,age)*(1-smooth(FORCE+1,FORCE+10,age));
        float rise=.68f+.32f*smooth(BREACH,BREACH+4,age);
        float crest=rise*(1-.58f*smooth(FORCE-4,FORCE+4,age));
        float sink=smooth(FORCE-5,FORCE+1,age)*(1-smooth(FORCE+4,FORCE+16,age));
        return new Flood(front,cover,crest,sink);
    }
    static BlackFoxPossessionBeat at(float t) {
        var f=flood(t);
        float draw=smooth(22,34,t)*(1-smooth(51,69,t));
        float intake=f.cover()*smooth(BREACH,39,t);
        return new BlackFoxPossessionBeat(smooth(0,CENTER,t),draw,intake,f.sink(),smooth(41,61,t));
    }
    static Vec3 position(Vec3 from,Vec3 center,float time) {
        return from.lerp(center,smooth(0,CENTER,time)).add(0,HOVER*smooth(FORCE-3,FORCE+9,time),0);
    }
    static float recoil(float age,float distance) {
        return .17f*pulse(age,CENTER,distance)+.88f*pulse(age,FORCE,distance);
    }
    private static float pulse(float age,float impact,float distance) {
        float t=age-impact-Math.clamp(distance*.12f,.12f,5);
        return smooth(0,1.7f,t)*(1-smooth(2.8f,12.4f,t))*(1-.72f*smooth(7,41,distance));
    }
}
