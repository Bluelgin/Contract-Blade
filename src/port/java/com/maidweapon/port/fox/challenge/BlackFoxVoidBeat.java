package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Shared cinematic clock. Incoming actor cannot hit or be hit until the playable hand-off. */
final class BlackFoxVoidBeat {
    static final int ARRIVE=13, SWALLOW=37, END=60, RESCUE=16;
    static double approach(float t) {
        if(t<SWALLOW) {
            float u=Math.clamp((t-ARRIVE)/(SWALLOW-ARRIVE),0,1);
            return -27+24.08*u*u*(2-u);
        }
        return -2.92*(1-smooth(SWALLOW,END-6,t));
    }
    static double rise(float t) {
        if(t<ARRIVE) return -6+8*smooth(0,ARRIVE,t);
        return 2+1.4*smooth(ARRIVE,ARRIVE+7,t)-3.4*smooth(ARRIVE+6,SWALLOW,t);
    }
    static float jaw(float t) {
        return smooth(ARRIVE+3,SWALLOW-5,t)*(1-smooth(SWALLOW-2,SWALLOW+2,t));
    }
    static float host(float t) { return 1-smooth(SWALLOW-4,SWALLOW+2,t); }
    static float rescued(float t) { return smooth(RESCUE-5,RESCUE+6,t); }
    static float release(float t) { return 1-smooth(2,RESCUE+2,t); }
    static float health(float max) { return Math.max(1,max*.24f); }
    private BlackFoxVoidBeat() {}
}
