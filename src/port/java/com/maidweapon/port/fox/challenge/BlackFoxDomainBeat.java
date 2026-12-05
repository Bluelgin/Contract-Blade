package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** One shared phase-two clock for the anchored wash, open frame and optional local recoil. */
record BlackFoxDomainBeat(float reach,float pull,float strike,float settled,float fill,
                          float ribs,float claw,float face,float eye) {
    static final float LAND=30f;
    private static final BlackFoxDomainBeat CLEAR=new BlackFoxDomainBeat(-8,0,0,0,0,0,0,0,0);
    private static final BlackFoxDomainBeat OPEN=new BlackFoxDomainBeat(0,0,0,1,1,1,.31f,1,1);

    static BlackFoxDomainBeat at(BlackFoxShadowPattern pattern,float age,boolean unbound) {
        if(pattern==RELEASE) {
            if(!unbound) return CLEAR;
            float leave=1-smooth(6,56,age);
            return new BlackFoxDomainBeat(0,0,0,1,leave,leave,.31f*leave,leave,leave);
        }
        if(pattern!=UNBOUND) return unbound?OPEN:CLEAR;
        // Near-floor seep, a held drawing, then an outward sweep that reaches the edges and climbs.
        float reach=-4+18*smooth(2,25,age)+78*smooth(LAND,55,age);
        float pull=smooth(2,13,age)*(1-smooth(23,LAND,age));
        float strike=age<LAND ? 0 : 1-smooth(LAND+1,LAND+19,age);
        float settled=smooth(49,58,age);
        float claw=age<LAND ? .60f*smooth(16,26,age)
                : 1-.69f*smooth(41,55,age);
        return new BlackFoxDomainBeat(reach,pull,strike,settled,1,smooth(17,39,age),
                claw,smooth(39,53,age),smooth(48,55,age));
    }

    static float recoil(float tick,float distance) {
        float travel=Math.clamp(distance*.18f,.15f,7);
        float local=tick-LAND-travel;
        if(local<=0 || local>=11) return 0;
        return smooth(0,1.35f,local)*(1-smooth(2.5f,11,local))
                *(1-.66f*smooth(6,38,distance));
    }

    static float smooth(float a,float b,float v) {
        float u=Math.clamp((v-a)/(b-a),0,1);
        return u*u*(3-2*u);
    }
}
