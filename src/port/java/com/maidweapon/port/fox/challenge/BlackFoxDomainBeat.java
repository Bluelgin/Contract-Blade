package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.FORCE;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** One world clock for the arena wash; not a hit or a physical change to the floor. */
record BlackFoxDomainBeat(float reach,float pull,float strike,float settled,float fill) {
    private static final BlackFoxDomainBeat CLEAR=new BlackFoxDomainBeat(-8,0,0,0,0);
    private static final BlackFoxDomainBeat OPEN=new BlackFoxDomainBeat(0,0,0,1,1);
    static BlackFoxDomainBeat at(BlackFoxShadowPattern pattern,float age,boolean unbound) {
        if(pattern==RELEASE) return unbound
                ? new BlackFoxDomainBeat(0,0,0,1,1-smooth(6,56,age)):CLEAR;
        if(pattern!=UNBOUND)return unbound?OPEN:CLEAR;
        var surge=BlackFoxPossessionBeat.at(age);
        float reach=-4+16*smooth(22,40,age)+80*smooth(FORCE,90,age);
        return new BlackFoxDomainBeat(reach,surge.admit()*.79f,surge.forced(),smooth(82,98,age),1);
    }

    static float smooth(float a,float b,float v) {
        float u=Math.clamp((v-a)/(b-a),0,1);
        return u*u*(3-2*u);
    }
}
