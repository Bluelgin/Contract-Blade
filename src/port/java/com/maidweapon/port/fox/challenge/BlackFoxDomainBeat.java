package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** One world clock for the arena wash; not a hit or a physical change to the floor. */
record BlackFoxDomainBeat(float reach,float pull,float strike,float settled,float fill) {
    private static final BlackFoxDomainBeat CLEAR=new BlackFoxDomainBeat(-8,0,0,0,0);
    private static final BlackFoxDomainBeat OPEN=new BlackFoxDomainBeat(0,0,0,1,1);
    static BlackFoxDomainBeat at(BlackFoxShadowPattern pattern,float age,boolean unbound) {
        if(pattern==RELEASE) return unbound
                ? new BlackFoxDomainBeat(0,0,0,1,1-smooth(6,56,age)):CLEAR;
        if(pattern!=UNBOUND)return unbound?OPEN:CLEAR;
        // The inner world comes through in one dissolve, not a playable wave racing across the floor.
        float reveal=smooth(BlackFoxPossessionBeat.FORCE-9,BlackFoxPossessionBeat.END-2,age);
        return new BlackFoxDomainBeat(-24,0,0,reveal,reveal);
    }

    static float smooth(float a,float b,float v) {
        float u=Math.clamp((v-a)/(b-a),0,1);
        return u*u*(3-2*u);
    }
}
