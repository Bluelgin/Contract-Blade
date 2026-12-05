package com.maidweapon.port.fox.challenge;

/** Layer tracks for the original painted ink drawing. No combat or collision code uses these. */
record BlackFoxImpactRig(Part head,Part ears,Part tail,float eye,float contrast,float tailReveal) {
    record Part(float forward,float lateral,float height,float width,float span,float roll,float opacity) { }
    record BrushFlow(float gather,float snap,float wake) { }
    private static final BrushFlow STILL=new BrushFlow(0,0,0);
    private static final Part NONE_PART=new Part(0,0,0,1,1,0,0);
    private static final BlackFoxImpactRig NONE=new BlackFoxImpactRig(NONE_PART,NONE_PART,NONE_PART,0,0,0);
    private static final Part HOLD=new Part(-2.1f,-4.1f,7f,30,17,-.105f,.73f);

    boolean visible() { return head.opacity()>0 || ears.opacity()>0 || tail.opacity()>0; }

    static BlackFoxImpactRig at(BlackFoxShadowPattern pattern,float age) {
        if(pattern!=BlackFoxShadowPattern.MAW) return NONE;
        float t=age-BlackFoxShadowPattern.MAW.impact;
        if(t < -24 || t >= 43) return NONE;

        var root=BlackFoxImpactPose.at(pattern,age);
        float eye=ease(-8,-5,t);
        if(t < 0) {
            // Initial wet ink works forward; the face and its white eyes appear after the other parts.
            Part base=t >= -6 ? HOLD : part(root);
            float align=ease(-24,-10,t);
            Part tail=new Part(lerp(-8,HOLD.forward(),align),lerp(-8.4f,HOLD.lateral(),align),
                    lerp(8.4f,HOLD.height(),align),lerp(24,HOLD.width(),align),lerp(14,HOLD.span(),align),
                    lerp(-.21f,HOLD.roll(),align),.73f*ease(-24,-14,t));
            return new BlackFoxImpactRig(withAlpha(base,base.opacity()*ease(-16,-8,t)),
                    withAlpha(base,base.opacity()*ease(-19,-10,t)),tail,eye,0,ease(-24,-10,t));
        }

        // The face leaps once. It gets perspective enlargement by changing depth, not an extra 14-block texture zoom.
        Part face;
        if(t<31) {
            Part current=part(root);
            face=new Part(current.forward(),current.lateral()+3.8f*ease(12,26,t),current.height(),
                    30+(current.width()-30)*.37f,current.span(),current.roll(),
                    current.opacity()*(1-ease(16,28,t)));
        } else face=NONE_PART;

        // The ears pause, then catch the head with a soft ramp; their roots remain attached in the shader.
        float follow=ease(2.6f,9.6f,t);
        Part lateFace=part(BlackFoxImpactPose.at(pattern,BlackFoxShadowPattern.MAW.impact+Math.clamp(t-2.6f,0,28.2f)));
        Part ear=blend(HOLD,new Part(lateFace.forward(),lateFace.lateral(),lateFace.height()+.27f,
                30+(lateFace.width()-30)*.47f,lateFace.span()+.7f,lateFace.roll()-.075f,.76f),follow);
        ear=withAlpha(ear,ear.opacity()*(1-ease(20,35,t)));

        // Tail roots are pulled by the face; the free end stays behind longer and dries toward the tip.
        float pull=ease(5.2f,21.5f,t);
        float travel=ease(9,31,t);
        Part tail=new Part(lerp(HOLD.forward(),8.2f,pull),
                lerp(HOLD.lateral(),6.3f,travel),lerp(HOLD.height(),5.4f,pull),
                30+15*pull,17-3.5f*travel,-.105f-.21f*pull,
                .73f*(1-ease(23,42,t)));
        return new BlackFoxImpactRig(face,ear,tail,eye,root.contrast(),1-ease(23,43,t));
    }
    /** Three overlapping drawing exposures relative to impact, not three hits. */
    static BrushFlow brush(BlackFoxShadowPattern pattern,float age) {
        if(pattern!=BlackFoxShadowPattern.MAW) return STILL;
        float t=age-BlackFoxShadowPattern.MAW.impact;
        if(t<=-24 || t>=43) return STILL;
        float gather=ease(-24,-13,t)*(1-ease(-7,-2,t));
        // Just the short piece of torn paper crosses the cut; the wider dry wash arrives later.
        float snap=t<0 ? 0 : 1-ease(.8f,5.4f,t);
        float wake=ease(2.5f,12,t)*(1-ease(23,43,t));
        return new BrushFlow(gather,snap,wake);
    }

    private static Part part(BlackFoxImpactPose a) {
        return new Part(a.forward(),a.lateral(),a.height(),a.width(),a.spanY(),a.roll(),a.opacity());
    }
    private static Part withAlpha(Part a,float opacity) {
        return new Part(a.forward,a.lateral,a.height,a.width,a.span,a.roll,opacity);
    }
    private static Part blend(Part a,Part b,float t) {
        return new Part(lerp(a.forward,b.forward,t),lerp(a.lateral,b.lateral,t),lerp(a.height,b.height,t),
                lerp(a.width,b.width,t),lerp(a.span,b.span,t),lerp(a.roll,b.roll,t),lerp(a.opacity,b.opacity,t));
    }
    private static float ease(float a,float b,float x) {
        float t=Math.clamp((x-a)/(b-a),0,1); return t*t*(3-2*t);
    }
    private static float lerp(float a,float b,float t) { return a+(b-a)*t; }
}
