#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform mat4 InverseViewProj;
uniform vec3 Center;
uniform vec3 Normal;
uniform float Strength;
uniform float Beat;
in vec2 uv;
out vec4 fragColor;

vec3 unproject(vec2 ndc, float z) {
    vec4 r=InverseViewProj*vec4(ndc,z,1);
    return r.xyz/r.w;
}
void main(){
    vec3 base = texture(Scene,uv).rgb;
    fragColor=vec4(base,1);
    vec2 ndc=uv*2-1;
    vec3 ray=normalize(unproject(ndc,.92));
    float den=dot(ray,Normal);
    if(abs(den)<.025)return;
    float d=dot(Center,Normal)/den;
    if(d<.7 || d>70)return;
    vec3 p=ray*d-Center;
    vec3 across=vec3(Normal.z,0,-Normal.x);
    float x=dot(p,across);
    float depth=texture(SceneDepth,uv).r;
    if(depth<.9995 && length(unproject(ndc,depth*2-1))<d-.35)return;
    float edge=4.4+2.4*max(0,1-abs(x)/22.)+.48*sin(x*1.4-Beat*.7);
    float local=(1-smoothstep(.1,2.8,abs(p.y-edge)))*(1-smoothstep(15.,22.,abs(x)))*Strength;
    if(local<.002)return;
    vec2 offset=vec2(sin(p.y*3+x*.31-Beat*.8),cos(x*.41+Beat*.61))*.019*local;
    vec3 a=texture(Scene,clamp(uv+offset,vec2(.001),vec2(.999))).rgb;
    vec3 b=texture(Scene,clamp(uv+offset*.52,vec2(.001),vec2(.999))).rgb;
    fragColor=vec4(mix(base,(a+b)*.5,min(.9,local*1.5)),1);
}
