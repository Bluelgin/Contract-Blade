#version 150
uniform sampler2D Weave;
uniform sampler2D BrushAtlas;
uniform float Clock;
in vec2 uv;
in vec4 ink;
out vec4 fragColor;
void main() {
    if(uv.y>=96.) {
        vec2 q=vec2(uv.x,uv.y-96.);
        vec2 rough=texture(Weave,fract(vec2(q.x*.41+Clock*.099,q.y))).rg;
        float inkGrain=texture(Weave,fract(vec2(q.x*.99+.16*rough.r+Clock*.13,q.y-.09*rough.g))).g;
        float wet=smoothstep(.29,.78,inkGrain*.70+rough.r*.3);
        float fade=smoothstep(0.,.14,q.x)*(1.-smoothstep(.88,1.,q.x));
        float lighting=pow(max(0.,.5+.5*cos((q.y-.27)*6.2831853)),4.);
        vec3 pigment=ink.rgb*(.62+.47*wet)+vec3(.072,.036,.085)*wet*lighting;
        fragColor=vec4(pigment,ink.a*fade*(.59+.41*wet));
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
