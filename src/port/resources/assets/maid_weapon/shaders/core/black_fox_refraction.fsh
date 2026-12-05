#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform sampler2D VoidWeave;
uniform mat4 ViewProj;
uniform mat4 InverseViewProj;
uniform vec3 Rift, RiftAcross, RiftNormal;
uniform vec2 Viewport;
uniform float Ink, Pulse, Trace, Aperture, Impact, Spill, Suction;
uniform vec2 Shake;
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
    // Offset the color, depth and world ray together, never the HUD or input.
    vec2 sampleUV=clamp(uv+Shake,vec2(.002),vec2(.998));
    vec2 ndc=sampleUV*2.0-1.0;
    vec3 original=texture(Scene,sampleUV).rgb;
    float grain=noise(sampleUV*vec2(14,9))*0.105+noise(sampleUV*vec2(39,25))*0.042;
    float boundary=0.99-max(abs(ndc.x),abs(ndc.y))+grain-0.075;
    float paint=clamp(1.0-smoothstep(Ink-0.022,Ink+0.035,boundary),0.0,1.0);
    paint*=smoothstep(0.0,0.09,Ink);
    float blackout=smoothstep(.81,.94,Ink);
    paint=mix(paint,1.0,blackout);
    // Near-complete cover leaves the void featureless outside the opening.
    vec3 voidColor=mix(vec3(.009,.004,.013)+vec3(.016,.007,.018)
        *noise(sampleUV*vec2(10,6)+vec2(Pulse*.09,-Pulse*.05)),vec3(.006,.003,.009),blackout);
    vec3 result=mix(original,voidColor,paint);

    vec4 q=InverseViewProj*vec4(ndc,0.95,1.0);
    vec3 ray=normalize(q.xyz/max(abs(q.w),0.00001));
    float sceneDepth=texture(SceneDepth,sampleUV).r;
    if (ray.y<-.025 && blackout<.99) {
        float t=(Rift.y-1.325)/ray.y;
        if (t>0.1 && t<14.0) {
            vec3 pos=ray*t;
            vec4 proj=ViewProj*vec4(pos,1.0);
            float d=.5+.5*proj.z/proj.w;
            float radius=length(pos.xz-Rift.xz);
            float contour=exp(-radius*1.35)*pow(.5+.5*sin(radius*20.0-Pulse*1.5),10.0);
            result+=vec3(.075,.022,.045)*contour*step(d-.0016,sceneDepth)*paint*Ink*(1.0-blackout);
        }
    }
    float denom=dot(ray,RiftNormal);
    if (abs(denom)>0.015) {
        float travel=dot(Rift,RiftNormal)/denom;
        if (travel>0.08 && travel<24.0) {
            vec3 point=ray*travel;
            vec3 rel=point-Rift;
            vec2 local=vec2(dot(rel,RiftAcross),rel.y);
            float y=local.y;
            float taper=clamp(1.0-abs(y)/1.34,0.0,1.0);
            if (taper>0.0) {
                float cut=.26*y + .034*sin(y*11.7)+.013*sin(y*37.0);
                float x=local.x-cut;
                float end=smoothstep(0.0,.11,taper);
                vec4 proj=ViewProj*vec4(point,1.0);
                float depthVisible=step(.5+.5*proj.z/proj.w-.0009,sceneDepth);
                float presence=smoothstep(.065,.34,Ink)*depthVisible*end;
                // Fixed per-lane offsets, advancing phase inward: tracer heads and tails
                // are world-anchored and move toward either lip during each held step.
                if (Suction>.002) {
                    float laneId=floor((y+1.34)*9.0);
                    float lane=fract((y+1.34)*9.0)-.5;
                    float offset=hash(vec2(laneId,sign(x)))*.9;
                    float speed=.66+offset*.78;
                    float stream=fract(Pulse*speed+abs(x)*1.23+offset);
                    float tail=exp(-stream*17.0)*smoothstep(.19,.38,abs(x));
                    float narrow=exp(-abs(lane+(noise(vec2(abs(x)*3.2,laneId))-.5)*.25)*21.0);
                    float reach=exp(-pow(abs(x)/(.77+.65*Suction),2.4));
                    float energy=tail*narrow*reach*presence*Suction;
                    result+=vec3(.78,.145,.29)*energy + vec3(.12,.019,.055)*reach*Suction*presence*.26;
                }
                if (Aperture<=0.0 && Trace>0.0) {
                    // A sword scores a thin line and holds. The first open frame starts at half width.
                    float written=smoothstep(-.022,.028,Trace-(.5-y/2.68));
                    float px=max(fwidth(x),.005);
                    float scratch=1.0-smoothstep(px*.45,px*1.9,abs(x));
                    float spark=exp(-abs(x)*40.0);
                    result+= (vec3(.97,.67,.73)*scratch*.9+vec3(.31,.043,.086)*spark)*written*presence;
                } else if (Aperture>0.0) {
                    float lipNoise=(noise(vec2(y*12.0,sign(x)*3.3))-.5)*.092;
                    float body=(.42+.10*sign(x)*sin(y*6.0)+lipNoise)*pow(taper,.65)*Aperture;
                    float edge=abs(x)-body;
                    float px=clamp(fwidth(edge),.006,.038);
                    float outside=smoothstep(-px*.7,px*.7,edge);
                    float rim=exp(-abs(edge)*8.5)*presence;
                    float refraction=rim*outside*(1.0-blackout);
                    if (refraction>.006) {
                        float beatPush=.013+.033*Impact;
                        vec2 bend=vec2(sign(x)*beatPush,.006*sin(y*8.0-Pulse*9.0))*rim;
                        bend.x*=Viewport.y/Viewport.x;
                        vec2 bent=clamp(sampleUV+bend,vec2(.002),vec2(.998));
                        vec3 shifted=texture(Scene,bent).rgb;
                        // Short, outward local defocus; not a global camera blur.
                        vec2 smear=vec2(sign(x),.19)*(.001+.013*Impact)*rim;
                        if (Impact>.004) {
                            shifted=shifted*.42+texture(Scene,clamp(bent-smear,vec2(.002),vec2(.998))).rgb*.29
                                  +texture(Scene,clamp(bent+smear*1.65,vec2(.002),vec2(.998))).rgb*.29;
                        }
                        result=mix(result,shifted*vec3(.82,.58,.68),refraction*.79);
                    }
                    vec2 weaveUV=vec2(local.x*1.25+y*.17,y*.78);
                    vec2 flow=vec2(Pulse*.061,-Pulse*.084);
                    vec3 warpA=texture(VoidWeave,fract(weaveUV+flow)).rgb;
                    vec3 warpB=texture(VoidWeave,fract(weaveUV*1.63-flow*.63+vec2(.37,.08))).rgb;
                    if (Impact>.004) {
                        // Smear the opaque texture itself, too, even when there is no visible world to blur.
                        vec2 streak=vec2(sign(x)*.071,.036)*Impact;
                        warpA=warpA*.48+texture(VoidWeave,fract(weaveUV+flow+streak)).rgb*.33
                              +texture(VoidWeave,fract(weaveUV+flow+streak*2.25)).rgb*.19;
                    }
                    vec3 core=vec3(.018,.006,.018)+warpA*vec3(.67,.48,.54)
                              +warpB*vec3(.29,.25,.37);
                    core+=warpA*warpB*vec3(.30,.09,.12)*Spill;
                    // Interior is opaque. No world sampler is used anywhere inside the opened slit.
                    result=mix(result,core,(1.0-outside)*depthVisible*step(.095,Ink));
                    float emberMask=noise(vec2(y*16.0+Pulse*4.5,max(edge,0.0)*10.0-Pulse*2.2));
                    float tendril=smoothstep(.64,.88,emberMask)*outside
                                  *exp(-max(edge,0.0)*(10.5-4.0*Impact))*presence;
                    vec3 spillLight=vec3(.32,.036,.092)*(rim*.35+tendril*(.24+Spill*1.45));
                    float razor=(1.0-smoothstep(px*.55,px*1.75,abs(edge)))*presence;
                    float pulse=Impact*exp(-abs(edge)*3.3)*presence;
                    result+=spillLight+vec3(.88,.27,.46)*razor*.78+vec3(.29,.032,.076)*pulse;
                }
            }
        }
    }
    fragColor=vec4(clamp(result,0.0,1.0),1.0);
}
