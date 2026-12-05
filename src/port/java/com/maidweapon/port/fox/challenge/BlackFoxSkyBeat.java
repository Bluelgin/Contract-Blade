package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.*;

/** Sky-only choreography. The same world clock is used by all viewers; no hit rules read this. */
record BlackFoxSkyBeat(float open, float press, float inkWake) {
    static BlackFoxSkyBeat at(BlackFoxShadowPattern pattern,float age,boolean unbound) {
        if (pattern==UNBOUND) {
            return new BlackFoxSkyBeat(mix(.21f,1,smooth(FORCE-12,END-2,age)),
                    (float)(.54*smooth(15,INTAKE+5,age)*(1-smooth(FORCE-6,FORCE+5,age))),
                    (float)(.63*smooth(FORCE-4,FORCE+4,age)*(1-smooth(FORCE+6,END-1,age))));
        }
        if (pattern==MAW) {
            float current=age-MAW.impact;
            float press=(float)(.84*smooth(14,43,age)*(1-smooth(-1,5,current)));
            float wake=(float)(smooth(-1,3,current)*(1-smooth(10,39,current)));
            return new BlackFoxSkyBeat(1,press,wake);
        }
        if(pattern==RELEASE) return new BlackFoxSkyBeat(mix(1,.20f,smooth(4,85,age)),0,
                .23f*(1-(float)smooth(3,60,age)));
        return new BlackFoxSkyBeat(unbound?1:.21f,0,0);
    }
    private static double smooth(double a,double b,double x) {
        double t=Math.clamp((x-a)/(b-a),0,1);
        return t*t*(3-2*t);
    }
    private static float mix(float a,float b,double u) { return (float)(a+(b-a)*u); }
}
