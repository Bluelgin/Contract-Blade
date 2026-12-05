#version 150
uniform sampler2D Weave;
uniform float Clock;
in vec2 uv;
in vec4 ink;
out vec4 fragColor;
void main() {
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
