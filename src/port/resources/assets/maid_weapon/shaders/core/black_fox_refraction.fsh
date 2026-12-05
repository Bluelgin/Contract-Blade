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
// Both the smoke and the opening follow the same jagged seam in world units.
float cutAt(float y) {
    return .26*y + .034*sin(y*11.7)+.013*sin(y*37.0);
}
float lipAt(float y,float side,float taper) {
    float chips=(noise(vec2(y*12.0,side*3.3))-.5)*.092;
    return (.42+.10*side*sin(y*6.0)+chips)*pow(taper,.65)*Aperture;
}

// A billowing body with thinner light caught on its windward folds.
// The layers sample different depths, so they slide past one another as you walk.
vec4 lipMist(vec3 ray,float travel,float denom,float sceneDepth,float layer,float exhaust) {
    float layerTravel=travel+layer/abs(denom);
    if (layerTravel<=.08) return vec4(0.0);
    vec3 point=ray*layerTravel;
    vec3 rel=point-Rift;
    float y=rel.y;
    float x=dot(rel,RiftAcross)-cutAt(y);
    float taper=clamp(1.0-abs(y)/1.34,0.0,1.0);
    float edge=abs(x)-lipAt(y,sign(x),taper);
    if (edge<-.12 || edge>1.16 || abs(y)>1.55) return vec4(0.0);
    vec4 projected=ViewProj*vec4(point,1.0);
    float visible=step(.5+.5*projected.z/projected.w-.0009,sceneDepth);
    if (visible<.5) return vec4(0.0);

    float r=max(edge,0.0);
    float side=x<0.0?-1.0:1.0;
    // Phase lanes tilt, bend and roll into one another rather than sliding a flat texture.
    // Integer harmonics loop cleanly with Pulse's 120-second wrap.
    float clock=Pulse*.20943951;
    float whorl=y*10.0+r*(6.3+side*2.0)+side*clock*7.0+layer*11.0;
    float bend=sin(whorl+.95*sin(y*4.7-r*7.0-clock*8.0));
    vec2 pack=vec2(r*5.0+.62*bend,
                   y*4.5+sin(r*7.0+y*3.4+clock*6.0)*.68)
              +vec2(layer*13.0+side*3.8,layer*8.5);
    vec2 roll=vec2(sin(clock*3.0+side),cos(clock*3.0+side));
    float broad=noise(pack+roll*.8);
    float folds=noise(pack*2.27+vec2(-roll.y,roll.x)*1.05);
    float clouds=smoothstep(.30,.74,broad*.72+folds*.28);
    float curl=smoothstep(.10,.95,bend*.5+.5);
    // During the hold, a narrow bank is drawn toward the lip; the snap sends a
    // wider, softer wave away. A small living fringe remains after settlement.
    float drawn=exp(-r*(2.9+2.8*Suction))*(.42+.30*Suction);
    float tongue=exp(-r*3.8)*curl*(.34+.33*Suction);
    float waveCenter=.08+.81*(1.0-exhaust);
    float wave=(r-waveCenter)/(.20+.10*(1.0-exhaust));
    float thrown=exp(-wave*wave)*exhaust*(.48+.37*curl);
    float end=1.0-smoothstep(1.03,1.55,abs(y));
    float fade=smoothstep(-.12,.075,edge)*(1.0-smoothstep(.69,1.16,r));
    float density=clamp((drawn+tongue+thrown)*clouds*end*fade,0.0,.83);
    float lit=exp(-r*3.2)*(.30+.70*folds)+thrown*.46;
    vec3 smoke=mix(vec3(.196,.050,.117),vec3(.82,.249,.365),clamp(lit,0.0,1.0));
    return vec4(smoke,density);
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
            float x=local.x-cutAt(y);
            if (taper>0.0) {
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
                    // A sword scores a thin line and holds. The first open frame jumps to the first step.
                    float written=smoothstep(-.022,.028,Trace-(.5-y/2.68));
                    float px=max(fwidth(x),.005);
                    float scratch=1.0-smoothstep(px*.45,px*1.9,abs(x));
                    float spark=exp(-abs(x)*40.0);
                    result+= (vec3(.97,.67,.73)*scratch*.9+vec3(.31,.043,.086)*spark)*written*presence;
                } else if (Aperture>0.0) {
                    float body=lipAt(y,sign(x),taper);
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
                    vec3 spillLight=vec3(.32,.036,.092)*rim*.24;
                    float razor=(1.0-smoothstep(px*.55,px*1.75,abs(edge)))*presence;
                    float pulse=Impact*exp(-abs(edge)*3.3)*presence;
                    result+=spillLight+vec3(.88,.27,.46)*razor*.78+vec3(.29,.032,.076)*pulse;
                }
            }
            float viewStretch=.19/abs(denom);
            if (Aperture>0.0 && Ink>.09 && abs(y)<1.55+viewStretch*abs(ray.y)
                    && abs(local.x)<2.15+viewStretch*(abs(dot(ray,RiftAcross))+.40*abs(ray.y))) {
                float edge=abs(x)-lipAt(y,sign(x),taper);
                float exhaust=clamp((Spill-.24)/.76,0.0,1.0);
                float mistIn=smoothstep(.09,.34,Ink);
                vec4 rear=lipMist(ray,travel,denom,sceneDepth,.19,exhaust);
                vec4 front=lipMist(ray,travel,denom,sceneDepth,-.15,exhaust);
                // Keep the core opaque and readable; only the front layer can graze the lip.
                result=mix(result,rear.rgb,rear.a*smoothstep(-.015,.045,edge)*mistIn*.82);
                result=mix(result,front.rgb,front.a*smoothstep(-.095,.045,edge)*mistIn*.88);
            }
        }
    }
    fragColor=vec4(clamp(result,0.0,1.0),1.0);
}
