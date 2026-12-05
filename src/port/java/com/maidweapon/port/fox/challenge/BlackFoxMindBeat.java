package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** Her inner landscape and the fox occupying it are separate layers on the same server clock. */
record BlackFoxMindBeat(float world,float gaze,float strings,float restored,float eyes) {
    static final float FOX_X=2.8f, FOX_Y=17.5f, FOX_Z=46;
    private static final BlackFoxMindBeat NONE=new BlackFoxMindBeat(0,0,0,0,0);
    private static final BlackFoxMindBeat OCCUPIED=new BlackFoxMindBeat(1,1,1,0,1);

    static BlackFoxMindBeat at(BlackFoxShadowPattern pattern,float age,boolean unbound) {
        if(pattern==RELEASE) {
            float ease=1-smooth(22,66,age);
            float relax=smooth(14,43,age);
            return new BlackFoxMindBeat(unbound?ease:0,unbound?1-smooth(3,28,age):0,
                    unbound?1-smooth(4,18,age):0,relax,1-smooth(2,12,age));
        }
        if(!unbound)return NONE;
        if(pattern==UNBOUND)
            return new BlackFoxMindBeat(smooth(33,54,age),smooth(37,48,age),smooth(44,55,age),0,smooth(38,44,age));
        if(pattern==MAW) {
            float focus=smooth(22,45,age)*(1-smooth(57,83,age));
            return new BlackFoxMindBeat(1,1-.83f*focus,1-.49f*focus,0,1);
        }
        return OCCUPIED;
    }
}
