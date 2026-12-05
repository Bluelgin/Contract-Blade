package com.maidweapon.port.fox.challenge;

/** Poses of the cast shadow, not an entity movement or a second damage sweep. */
record BlackFoxHuntMotion(float age,float head,float gather,float body,float snap,float pressure) {
    static final float START=.55f;
    private static final float END=(float)BlackFoxShadowPattern.HUNT_LENGTH;
    private static final BlackFoxHuntMotion NONE=new BlackFoxHuntMotion(-20,START,0,0,0,0);

    static BlackFoxHuntMotion at(BlackFoxShadowPattern pattern,float age) {
        if(pattern!=BlackFoxShadowPattern.HUNT) return NONE;
        float t=age-pattern.impact;
        if(t<=-16 || t>=32) return NONE;
        float gather=smooth(-16,-6,t)*(1-smooth(-1,1.3f,t));
        if(t<0) return new BlackFoxHuntMotion(t,START,gather,0,0,0);
        // The instant damage uses the complete warned footprint. Only the ink front travels.
        float head=mix(8.4f,END,1-(1-smooth(0,4.2f,t))*(1-smooth(0,4.2f,t)));
        float body=1-smooth(2.3f,9.4f,t);
        float snap=1-smooth(.75f,3.6f,t);
        float pressure=smooth(0,1.4f,t)*(1-smooth(13,29,t));
        return new BlackFoxHuntMotion(t,head,gather,body,snap,pressure);
    }

    boolean field() { return gather>0 || snap>0 || pressure>0; }

    /** Dense chunks arrive at different times depending on distance and which shoulder they ride. */
    float wake(float distance,float asymmetry) {
        float lag=1.1f+3.4f*Math.clamp(distance/END,0,1)+asymmetry;
        float local=age-lag;
        return smooth(0,5,local)*(1-smooth(9,21,local));
    }

    static float smooth(float lo,float hi,float t) {
        float u=Math.clamp((t-lo)/(hi-lo),0,1);
        return u*u*(3-2*u);
    }
    private static float mix(float a,float b,float v) { return a+(b-a)*v; }
}
