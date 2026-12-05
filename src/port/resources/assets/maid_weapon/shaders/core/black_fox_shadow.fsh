#version 150
uniform sampler2D Weave;
uniform sampler2D BrushAtlas;
uniform float Clock;
uniform float IntakeClock;
in vec2 uv;
in vec4 ink;
out vec4 fragColor;
void main() {
    if(uv.y>=112.) {
        vec2 q=vec2(uv.x,uv.y-112.);
        // Decode the disjoint layer addresses. The .025 gutters cannot sample a neighbor.
        float cell=floor(q.y*10.+.0001);
        float across=clamp((q.y-cell*.10)/.075,0.,1.);
        float moving=q.x+IntakeClock*1.19;
        vec2 grain=texture(Weave,fract(vec2(moving*.86+cell*.271,
                                            across*.47+cell*.113))).rg;
        float veins=texture(Weave,fract(vec2(moving*1.21-grain.g*.075+cell*.17,
                                              across*3.2+grain.r*.23))).g;
        float fiber=smoothstep(.52,.80,veins*.65+grain.g*.35);
        float fray=mix(.059,.27,grain.r);
        float side=smoothstep(0.,fray,across)*(1.-smoothstep(1.-fray,1.,across));
        float lengthFade=(1.-smoothstep(.63,.995,q.x))*(.62+.38*smoothstep(0.,.15,q.x));
        vec3 dense=ink.rgb*(.24+.73*grain.g)+vec3(.063,.039,.114)*fiber;
        float ridge=smoothstep(.66,.88,veins)*(1.-smoothstep(.05,.24,abs(across-.32)));
        // Broken, long seams stretch with the current. They are pigment rather than emissive arcs.
        float striation=texture(Weave,fract(vec2(moving*.72+cell*.31,across*12.+grain.g*.36))).r;
        float ribbon=smoothstep(.52,.83,striation*.68+veins*.32);
        float torn=smoothstep(.30,.68,grain.r);
        dense+=vec3(.43,.26,.48)*(.85*ridge+.48*ribbon*torn+.21*fiber);
        fragColor=vec4(dense,ink.a*side*lengthFade*(.68+.32*grain.r));
        return;
    }
    // Brush sheet UVs have a disjoint address space from the original repeating world weave.
    if(uv.y>=64.) {
        float cell=floor((uv.y-64.)*.5);
        vec2 q=clamp(vec2(uv.x,uv.y-64.-2.*cell),0.,1.);
        vec2 coords=(vec2(mod(cell,2.),floor(cell*.5))*64.+4.5+55.*q)/128.;
        float a=texture(BrushAtlas,coords).r;
        if(a<=.002) discard;
        fragColor=vec4(ink.rgb*(.69+.35*a),ink.a*a);
        return;
    }
    vec2 drift = vec2(.072*Clock, -.043*Clock);
    vec2 flow = texture(Weave,fract(.72*uv+drift*.37)).rg;
    vec3 smoke = texture(Weave,fract(uv*1.315+drift+.15*flow)).rgb;
    float ripple = .5+.5*sin((uv.x+uv.y*.65+smoke.g*.6)*23.0 - Clock*4.1);
    float fine = smoothstep(.21,.79,smoke.g*.75+.25*ripple);
    float edge = smoothstep(.32,.7,max(ink.r,max(ink.g,ink.b)));
    vec3 charcoal = ink.rgb*(.59+.64*fine)+vec3(.049,.017,.075)*fine;
    vec3 silver = ink.rgb*(.78+.30*fine)+vec3(.03,.025,.055)*ripple;
    fragColor = vec4(mix(charcoal,silver,edge),ink.a*mix(.64+.36*fine,.96,edge));
}
