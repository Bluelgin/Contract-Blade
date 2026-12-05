#version 150
uniform sampler2D Weave;
uniform sampler2D BrushAtlas;
uniform float Clock;
in vec2 uv;
in vec4 ink;
out vec4 fragColor;
void main() {
    if(uv.y>=112.) {
        vec2 q=vec2(uv.x,uv.y-112.);
        // Animation runs down the slope, opposite the rising UV coordinate.
        vec2 flow=texture(Weave,fract(vec2(q.x*7.0-.16*q.y,
                                              q.y*.93+Clock*.93))).rg;
        float chop=texture(Weave,fract(vec2(q.x*17.+flow.r*.49,
                                           q.y*1.67+flow.g*.24+Clock*1.40))).g;
        float fleck=smoothstep(.29,.78,chop*.68+flow.r*.32);
        float pocket=smoothstep(.01,.166,q.y)*(1.-smoothstep(.66,.996,q.y));
        float edge=fleck*(1.-smoothstep(.028,.135,abs(q.y-.397-.12*(flow.g-.5))));
        float scour=smoothstep(.56,.81,chop)*smoothstep(.91,.98,sin(76.*q.x+8.*flow.g))
                    *smoothstep(.28,.48,q.y)*(1.-smoothstep(.73,.96,q.y));
        vec3 fluid=ink.rgb*(.37+.62*fleck)+vec3(.099,.043,.139)*fleck;
        fluid+=vec3(.24,.142,.34)*(.92*edge+.80*scour);
        fragColor=vec4(fluid,ink.a*pocket*(.57+.43*fleck));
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
