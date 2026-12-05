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
        float cell=floor(q.y*10.+.0001);
        float side=clamp((q.y-cell*.10)/.075,0.,1.);
        // u runs from the opening to the body. This translates raggedness into the body,
        // rather than translating the whole mesh or lighting the surface.
        float moving=q.x-IntakeClock*1.44;
        vec2 tear=texture(Weave,fract(vec2(moving*1.10+cell*.271,side*.67+cell*.113))).rg;
        float fiber=texture(Weave,fract(vec2(moving*1.42+cell*.17,side*4.5+tear.g*.11))).r;
        float fray=.08+.27*tear.r;
        float silhouette=smoothstep(0.,fray,side)*(1.-smoothstep(1.-fray,1.,side));
        float holes=mix(1.,smoothstep(.22,.51,fiber),.61*(1.-smoothstep(.22,.85,silhouette)));
        fragColor=vec4(vec3(0.),ink.a*silhouette*holes);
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
    // An explicitly black mesh is the aperture. Do not lift it with the ambient ink palette.
    if(all(equal(ink.rgb,vec3(0.)))) {
        fragColor=vec4(vec3(0.),ink.a);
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
