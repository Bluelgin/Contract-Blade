#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform sampler2D Weave;
uniform sampler2D Firmament;
uniform sampler2D InkBrush;
uniform vec3 SkyBeat;
uniform vec3 InkAnchor;
uniform vec4 InkPose;
uniform vec3 InkCut;
uniform mat4 InverseViewProj;
uniform vec3 Center;
uniform vec3 Normal;
uniform vec3 CameraLocal;
uniform float Strength;
uniform float Beat;
uniform float Fog;
uniform float Clock;
uniform float Distortion;
uniform vec2 BasinSeed;
uniform vec2 ImpulseSeed;
in vec2 uv;
out vec4 fragColor;

vec3 unproject(vec2 ndc,float z) {
    vec4 r=InverseViewProj*vec4(ndc,z,1);
    return r.xyz/r.w;
}
vec2 clamped(vec2 p) { return clamp(p,vec2(.001),vec2(.999)); }
vec2 flowAt(vec3 p,vec2 seed,float t) {
    vec2 p0=vec2(p.x+.43*p.y+.28*p.z,p.z-.84*p.y+.22*p.x);
    vec2 ink=texture(Weave,fract(p0*.024+seed+vec2(.006,-.004)*t)).rg;
    return texture(Weave,fract(p0*.061+.26*ink+seed.yx+vec2(-.009,.011)*t)).gr;
}
float veil(vec3 p){
    vec2 slow=vec2(.014,-.009)*Clock;
    vec2 wind=vec2(.045,.012)*Clock;
    float broad=texture(Weave,fract(p.xz*.028+slow+p.y*.045+BasinSeed)).g;
    float rib=texture(Weave,fract(p.xz*.078-wind+vec2(p.y*.055)+BasinSeed.yx)).r;
    float lobe=smoothstep(.24,.74,broad*.72+rib*.28);
    float altitude=smoothstep(-.18,.21,p.y)*(1.0-smoothstep(.54+broad*.2,2.6+broad*1.8,p.y));
    float roll=.51+.49*sin(p.x*.15+p.z*.13-.66*Clock+broad*3.1);
    return altitude*(.19+lobe*1.27)*(.48+.72*roll);
}
vec3 paintedSky(vec3 ray,vec3 oldSky) {
    float angle=atan(ray.x,ray.z);
    float elev=atan(ray.y,length(ray.xz));
    vec2 skyUv=vec2(.48+angle/2.64,.669-elev*.99);
    float hemisphere=(1.-smoothstep(.35,.515,abs(skyUv.x-.5)))*
                     (1.-smoothstep(.43,.55,abs(skyUv.y-.5)));
    vec2 weather=texture(Weave,fract(vec2(angle*.115-elev*.22,elev*.44+angle*.047)
                        +BasinSeed+vec2(.004,-.006)*Clock)).rg;
    float crease=sin(angle*2.6-elev*4.7+weather.r*3.1);
    // Before impact the sky contracts; the ink wake then travels outward without a white flash.
    float pull=SkyBeat.y*Distortion;
    float wake=SkyBeat.z*Distortion;
    vec2 center=vec2(.366,.334);
    vec2 radial=skyUv-center;
    vec2 feath=vec2(-radial.y,radial.x);
    vec2 warp=radial*pull*.115 + feath*(.10*wake*crease)+vec2(crease,weather.g-.5)*(.005+.028*wake);
    vec3 art=texture(Firmament,clamped(skyUv+warp)).rgb;
    float breakline=.50+.18*sin(angle*2.1+.30)+.21*(weather.r-.5)-.26*elev;
    float spill=smoothstep(breakline-.16,breakline+.12,SkyBeat.x);
    vec3 base=vec3(.043,.037,.079)+vec3(.046,.025,.056)*weather.g;
    // Color leads the shot in the authored direction; on the back side, the same ink sky fades naturally into darkness.
    vec3 paint=mix(base,art*.91,hemisphere);
    float copper=smoothstep(.031,.31,max(0.,art.r-art.b));
    paint*=mix(.67,1.12,spill);
    paint+=vec3(.105,.032,.014)*copper*hemisphere*SkyBeat.z;
    return mix(oldSky,paint,clamp(.69+.31*spill,0.,1.));
}
vec3 sampleBehind(vec2 src, vec3 unbent) {
    src=clamped(src);
    // Don't pull the silhouette of a close character across distant architecture.
    if(texture(SceneDepth,src).r < .982) return unbent;
    return texture(Scene,src).rgb;
}
vec4 dryBrush(vec2 q) {
    if(any(lessThan(q,vec2(0.))) || any(greaterThan(q,vec2(1.)))) return vec4(0.);
    vec4 paint=texture(InkBrush,q);
    vec2 edge=min(q,1.-q);
    paint.a*=smoothstep(.0,.038,min(edge.x,edge.y));
    return paint;
}
vec3 stampInk(vec3 original,vec3 ray,float limit) {
    if(InkPose.z<.001)return original;
    float toward=dot(ray,Normal);
    if(abs(toward)<.034)return original;
    float d=dot(InkAnchor,Normal)/toward;
    if(d<2.7 || d>limit+.32)return original;
    vec3 p=ray*d-InkAnchor;
    vec2 k=vec2(dot(p,vec3(Normal.z,0.,-Normal.x)),p.y);
    float cr=cos(InkPose.w),sr=sin(InkPose.w);
    vec2 local=vec2(cr*k.x+sr*k.y,-sr*k.x+cr*k.y);
    vec2 q=vec2(.5+local.x/InkPose.x*InkCut.z,.5-local.y/InkPose.y);
    vec4 mainPaint=dryBrush(q);
    vec3 color=original;
    if(InkCut.y>.008) {
        // The two traces start at different times and shear independently, rather than outline the same card.
        vec2 r=q+vec2(-.15,.14)+(q.y-.5)*vec2(.24,-.045);
        vec4 trailing=dryBrush(r);
        float grain=texture(Weave,fract(q*vec2(1.7,1.3)+ImpulseSeed)).g;
        color=mix(color,mix(vec3(.085,.028,.089),trailing.rgb,.28),
                  trailing.a*InkCut.y*smoothstep(.27,.72,grain)*.76);
        if(InkCut.y>.32) {
            vec4 rising=dryBrush(q+vec2(.18,-.10)+(q.x-.4)*vec2(.095,.21));
            color=mix(color,rising.rgb*vec3(.59,.48,.66),rising.a*InkCut.y*.36);
        }
    }
    if(mainPaint.a>.001) {
        float amount=mainPaint.a*InkPose.z;
        // The high-contrast drawing is local to the ink silhouette and never a full-screen strobe.
        float white=smoothstep(.12,.79,max(mainPaint.r,max(mainPaint.g,mainPaint.b)));
        vec3 paper=mix(vec3(.013,.010,.021),vec3(.83,.72,.58),white);
        vec3 paint=mix(mainPaint.rgb,paper,InkCut.x);
        color=mix(color,paint,amount);
    }
    return color;
}
void main(){
    vec2 ndc=uv*2-1;
    vec3 ray=normalize(unproject(ndc,.91));
    float depth=texture(SceneDepth,uv).r;
    float limit=depth>.9996 ? 72.0 : min(72.0,length(unproject(ndc,depth*2-1)));
    vec3 color=texture(Scene,uv).rgb;
    // The painting replaces the real sky layer, never opaque walls, the boss, blocks, HUD or warning geometry.
    if(depth >= .999997) color=paintedSky(ray,color);
    vec3 remote=CameraLocal+ray*min(48.,limit);

    // A room-wide field, not tied to the boss's facing or the view yaw.
    // Fade out near the player, at floor level, and at the screen edges.
    float farEnough=smoothstep(9.5,24.,limit);
    float offFloor=smoothstep(.18,1.9,remote.y);
    float screenEdge=(1.-smoothstep(.83,1.,abs(ndc.x)))*(1.-smoothstep(.86,1.,abs(ndc.y)));
    float field=farEnough*offFloor*screenEdge*Distortion;
    if(field>.002 && depth<.999997) {
        vec2 coarse=flowAt(remote,BasinSeed,Clock);
        vec2 fine=flowAt(remote+vec3(3.2,6.8,-4.1),BasinSeed.yx,Clock*.74);
        // These folds move along different axes at different speeds; clear islands remain between them.
        float corridor=sin(remote.x*.242+remote.z*.103+remote.y*.55-Clock*.51+coarse.x*4.4);
        float crest=1.-smoothstep(.14,.84,abs(corridor));
        float broken=smoothstep(.23,.66,fine.y)*crest;
        vec2 curl=(coarse-.49)*2.+.41*vec2(corridor,sin(remote.z*.22-remote.x*.114+fine.x*5.+Clock*.26));
        vec2 delta=curl*field*(.011+.021*broken)*(.64+.43*Fog);
        vec3 bent=sampleBehind(uv+delta,color);
        if(broken>.09){
            vec2 smear=vec2(delta.x*.42+.002,delta.y*.25-.002)*field;
            bent=bent*.57+.25*sampleBehind(uv+delta+smear,bent)+.18*sampleBehind(uv+delta-smear,bent);
        }
        color=mix(color,bent,clamp(field*(.43+.48*broken),0.,.93));
    }

    // The impact rolls across several depth layers. Only distant visible pixels can smear.
    if(Strength>.003 && screenEdge>.015 && depth<.999997) {
        float den=dot(ray,Normal);
        float d=dot(Center,Normal)/(abs(den)<.025?.025:den);
        if(abs(den)>.025 && d>1.4 && d<limit+3.1){
            vec3 p=ray*d-Center;
            float x=dot(p,vec3(Normal.z,0,-Normal.x));
            vec2 turbulence=flowAt(p,ImpulseSeed,Clock*1.8);
            float lag=8.1*turbulence.x;
            float delayed=max(0.,Beat-lag);
            float localTime=smoothstep(-2.,2.2,Beat-lag)*(1.-smoothstep(6.,25.,delayed));
            float wrinkle=sin(x*.49+delayed*.63+turbulence.y*6.);
            float edge=3.35+3.2*max(0.,1.-abs(x)/23.)+.97*wrinkle;
            float wrapping=(1.-smoothstep(.25,5.8,abs(p.y-edge)))*(1.-smoothstep(18.,25.,abs(x)));
            float pulse=wrapping*Strength*localTime*screenEdge*mix(.52,1.,farEnough);
            if(pulse>.004){
                vec2 skew=vec2(sin(p.y*.91+x*.128-delayed*.76+turbulence.x*4.1),
                               cos(x*.37+delayed*.67+turbulence.y*5.))*vec2(.041,.027)*pulse;
                vec2 streak=normalize(vec2(.43+turbulence.x,1.07)+.49*ndc)*.062*pulse;
                vec3 soft=sampleBehind(uv+skew,color)*.31;
                soft+=sampleBehind(uv+skew+streak,color)*.18;
                soft+=sampleBehind(uv+skew-streak*.44,color)*.27;
                soft+=sampleBehind(uv+skew-streak,color)*.24;
                color=mix(color,soft,clamp(pulse*1.59,0.,.93));
            }
        }
    }

    // Depth-limited, animated ink haze. Nearby floor and map cues remain readable.
    float end=max(0.,limit-3.);
    if (end>4.0) {
        float sum=0.;
        float jitter=texture(Weave,fract(ray.xz*.37+vec2(ray.y*.2))).b*.5-.25;
        for(int i=0;i<5;i++) {
            float dist=4.+(end-4.)*(float(i)+.5+jitter)/5.;
            sum+=veil(CameraLocal+ray*dist);
        }
        float fog=1.-exp(-sum*.2*Fog*.079*(end-4.));
        float purple=texture(Weave,fract(remote.xz*.032+vec2(.014,-.008)*Clock+BasinSeed)).r;
        vec3 vapor=mix(vec3(.19,.215,.282),vec3(.36,.231,.405),purple);
        vapor+=vec3(.04,.035,.085)*Strength;
        color=mix(color,vapor,min(.77,fog));
    }
    fragColor=vec4(stampInk(color,ray,limit),1);
}
