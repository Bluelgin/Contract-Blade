package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.FORCE;
import static com.maidweapon.port.fox.challenge.BlackFoxPossessionBeat.END;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** Landscape, embedded mark and recovery are separate layers, never a second character. */
record BlackFoxMindBeat(float world,float mark,float restored) {
    private static final BlackFoxMindBeat NONE=new BlackFoxMindBeat(0,0,0);
    private static final BlackFoxMindBeat OCCUPIED=new BlackFoxMindBeat(1,1,0);
    static BlackFoxMindBeat at(BlackFoxShadowPattern p,float age,boolean unbound) {
        if(p==RELEASE)return new BlackFoxMindBeat(unbound?1-smooth(22,66,age):0,
                unbound?1-smooth(0,12,age):0,smooth(14,43,age));
        if(!unbound)return NONE;
        if(p==UNBOUND) {
            var beat=BlackFoxPossessionBeat.at(age);
            return new BlackFoxMindBeat(smooth(FORCE-9,END-2,age),beat.charge(),0);
        }
        if(p==DEVOUR) return new BlackFoxMindBeat(1,BlackFoxVoidBeat.host(age),0);
        if(p==MAW) {
            float release=smooth(p.impact+5,p.impact+15,age)*(1-smooth(p.impact+27,p.length,age));
            return new BlackFoxMindBeat(1,1-.72f*release,0);
        }
        return OCCUPIED;
    }
}
