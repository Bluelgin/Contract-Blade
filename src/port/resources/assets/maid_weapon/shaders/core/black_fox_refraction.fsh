#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform mat4 ViewProj;
uniform mat4 InverseViewProj;
uniform vec3 Rift, RiftAcross, RiftNormal;
uniform vec2 Viewport;
uniform float Ink, Pulse;
in vec2 uv;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);
}
float noise(vec2 p) {
    vec2 cell=floor(p), t=fract(p);
    t=t*t*(3.0-2.0*t);
    return mix(mix(hash(cell),hash(cell+vec2(1,0)),t.x),
               mix(hash(cell+vec2(0,1)),hash(cell+1.0),t.x),t.y);
}
void main() {
    vec2 ndc=uv*2.0-1.0;
    vec3 original=texture(Scene,uv).rgb;
    // Irregular, opaque ink is a display matte. It never changes the scene's blocks or physics.
    float grain=noise(uv*vec2(14,9))*0.105+noise(uv*vec2(39,25))*0.042;
    float boundary=0.99-max(abs(ndc.x),abs(ndc.y))+grain-0.075;
    float paint=clamp(1.0-smoothstep(Ink-0.022,Ink+0.035,boundary),0.0,1.0);
    paint*=smoothstep(0.0,0.09,Ink);
    paint=mix(paint,1.0,smoothstep(.93,1.0,Ink));
    vec3 voidColor=vec3(0.009,0.004,0.013)
        +vec3(0.018,0.007,0.020)*noise(uv*vec2(10,6)+vec2(Pulse*.09,-Pulse*.05));
    // Tiny floor-plane-like contour only: no bright screen-wide vignette or fake door frame.
    float floorHalo=exp(-abs(ndc.y+0.78)*25.0)*exp(-dot(ndc,ndc)*2.2);
    voidColor+=vec3(.05,.012,.026)*floorHalo*Ink;
    vec3 outColor=mix(original,voidColor,paint);

    vec4 q=InverseViewProj*vec4(ndc,0.95,1.0);
    vec3 ray=normalize(q.xyz/max(abs(q.w),0.00001));
    float denom=dot(ray,RiftNormal);
    if (ray.y<-.025) {
        float floorT=(Rift.y-1.325)/ray.y;
        if (floorT>0.1 && floorT<14.0) {
            vec3 floorPoint=ray*floorT;
            vec4 floorClip=ViewProj*vec4(floorPoint,1.0);
            float floorDepth=.5+.5*floorClip.z/floorClip.w;
            vec2 base=floorPoint.xz-Rift.xz;
            float radius=length(base);
            float rings=pow(.5+.5*sin(radius*20.0-Pulse*1.5),10.0);
            float contour=exp(-radius*1.35)*rings*step(floorDepth-.0016,texture(SceneDepth,uv).r);
            outColor+=vec3(.13,.044,.08)*contour*paint*Ink;
        }
    }
    if (abs(denom)>0.015) {
        float travel=dot(Rift,RiftNormal)/denom;
        if (travel>0.08 && travel<24.0) {
            vec3 point=ray*travel;
            vec3 rel=point-Rift;
            vec2 local=vec2(dot(rel,RiftAcross),rel.y);
            float y=local.y;
            float curve=.17*y+.062*sin(y*8.5)+.023*sin(y*22.0+Pulse*2.7);
            float x=local.x-curve;
            float taper=clamp(1.0-abs(y)/1.34,0.0,1.0);
            float body=.43*pow(taper,.62)+.045*sin(Pulse*1.6+5.0*y)*taper;
            float filament=abs(x)-body;
            float endFade=smoothstep(0.0,.16,taper);
            vec4 projected=ViewProj*vec4(point,1.0);
            float objectDepth=texture(SceneDepth,uv).r;
            float riftDepth=0.5+0.5*projected.z/projected.w;
            float visible=step(riftDepth-0.0009,objectDepth)*endFade*smoothstep(.05,.40,Ink);
            // Sample the *actual copied world* with opposite UV offsets on each lip of the rift.
            float band=exp(-abs(filament)*5.3)*visible;
            vec2 bend=vec2(sign(x)*(.012+.008*sin(y*6.0+Pulse*2.4)),.008*cos(y*8.0+Pulse*2.0))*band;
            bend.x*=Viewport.y/Viewport.x;
            vec2 off=clamp(uv+bend,vec2(.002),vec2(.998));
            vec3 warp=texture(Scene,off).rgb;
            warp.r=texture(Scene,clamp(off+bend*.24,vec2(.002),vec2(.998))).r;
            warp.b=texture(Scene,clamp(off-bend*.20,vec2(.002),vec2(.998))).b;
            outColor=mix(outColor,warp*vec3(.78,.48,.65),band*(.44+.40*Ink));
            float inside= (1.0-smoothstep(-.025,.018,filament))*visible;
            outColor=mix(outColor,vec3(.024,.006,.033)+vec3(.11,.018,.059)*noise(rel.xy*16.0+Pulse*.11),inside*.95);
            float pixel=max(fwidth(filament),.007);
            float line=(1.0-smoothstep(pixel*.5,pixel*2.3,abs(filament)))*visible;
            float halo=exp(-abs(filament)*16.0)*visible;
            outColor+=vec3(.28,.025,.105)*halo + vec3(.95,.38,.57)*line*.84;
        }
    }
    fragColor=vec4(clamp(outColor,0.0,1.0),1.0);
}
