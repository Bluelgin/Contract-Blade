package com.maidweapon.port.fox.challenge;

/** Art timing only. A deliberate held drawing, three frames of impact, then a delayed smear. */
record BlackFoxImpactPose(float forward,float lateral,float height,float width,float spanY,
                          float roll,float opacity,float contrast,float echo) {
    static final BlackFoxImpactPose NONE=new BlackFoxImpactPose(0,0,0,1,1,0,0,0,0);
    private static final BlackFoxImpactPose HOLD=new BlackFoxImpactPose(
            -2.1f,-4.1f,7.0f,30f,17f,-.105f,.73f,0,0);
    private static final BlackFoxImpactPose CUT=new BlackFoxImpactPose(
            4.6f,-1.9f,6.1f,44f,17.5f,-.205f,.99f,.78f,.20f);

    static BlackFoxImpactPose at(BlackFoxShadowPattern pattern,float age) {
        if(pattern!=BlackFoxShadowPattern.MAW) return NONE;
        float t=age-BlackFoxShadowPattern.MAW.impact;
        if(t < -20 || t >= 31) return NONE;
        if(t< -6) {
            float q=smooth(-20,-6,t);
            return new BlackFoxImpactPose(-7+4.9f*q,-7.2f+3.1f*q,8.4f-1.4f*q,
                    22+8*q,14+3*q,-.13f+.025f*q,.73f*q,0,0);
        }
        if(t<0) return HOLD;
        if(t<2.5f) return CUT;

        // Not a replay of the same transform: the muzzle pushes past the ink heel, then the trail retracts.
        float strike=smooth(2.5f,9f,t);
        float settle=smooth(10f,30f,t);
        float feather=smooth(5f,10f,t)*(1-smooth(11f,28f,t));
        return new BlackFoxImpactPose(
                6.2f+4.7f*strike-3.1f*settle, .45f+4.2f*strike-3f*settle,5.3f-.8f*strike,
                35+12*strike+5*settle, 19-6*strike+4*settle,-.28f+.19f*strike,
                (.89f-.18f*strike)*(1-settle),.14f*(1-smooth(2.5f,6f,t)),.68f*feather);
    }
    private static float smooth(float a,float b,float x) {
        float t=Math.clamp((x-a)/(b-a),0,1);
        return t*t*(3-2*t);
    }
}
