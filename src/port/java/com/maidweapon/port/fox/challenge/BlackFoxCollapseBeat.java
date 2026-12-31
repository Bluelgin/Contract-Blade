package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.MAW;

/** The old MAW footprint; the field folds on the existing impact tick instead of a sprite charging. */
record BlackFoxCollapseBeat(float age,float brace,float cut,float wake) {
    private static final BlackFoxCollapseBeat STILL=new BlackFoxCollapseBeat(-60,0,0,0);
    static BlackFoxCollapseBeat at(BlackFoxShadowPattern p,float age) {
        if(p!=MAW)return STILL;
        float t=age-p.impact;
        return new BlackFoxCollapseBeat(t,
                smooth(-24,-8,t)*(1-smooth(-6,0,t)),
                t<0?0:1-smooth(1.1f,9.5f,t),
                smooth(2,11,t)*(1-smooth(19,42,t)));
    }
}
