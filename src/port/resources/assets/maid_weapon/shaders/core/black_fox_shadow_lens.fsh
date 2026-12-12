#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform sampler2D Weave;
uniform sampler2D Firmament;
uniform sampler2D InkBrush;
uniform vec3 SkyBeat;
uniform vec3 HuntOrigin; // camera-relative, never rotates with the camera
uniform vec4 DomainTide; // reach, inrush, shock, settled
uniform float DomainFill;
uniform vec3 Mind;    // landscape, embedded mark, recovery
uniform vec4 Collapse; // brace, hard cut, wake, age
uniform vec3 TideOrigin;
uniform vec3 BodyAt;
uniform vec2 BodyRight;
uniform vec3 Possession;
uniform float GrowthPressure;
uniform vec4 HuntField;  // relative age, ink-front distance, gather, pressure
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
// The event matrix contains Minecraft's walk-bob translation. A single
// unprojected point is NOT a direction: at z=.91 that pins the sky ~1 block away.
// Recover the optical centre in camera-relative coordinates. For P*V, the
// inverse depth column is V^-1 * (0,0,0,w), so this includes any lens offset.
vec3 lensOrigin() {
    vec4 column=InverseViewProj[2];
    return abs(column.w)>1e-6 ? column.xyz/column.w : vec3(0.);
}
vec3 viewRay(vec2 ndc,vec3 origin) {
    vec3 start=abs(InverseViewProj[2].w)>1e-6 ? origin : unproject(ndc,-1.);
    return normalize(unproject(ndc,.91)-start);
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
vec3 huntLocal(vec3 p){
    vec3 d=p-HuntOrigin;
    return vec3(dot(d,vec3(Normal.z,0.,-Normal.x)),d.y,dot(d,Normal));
}
float huntWindow(float z) {
    return smoothstep(.15,1.6,z)*(1.-smoothstep(24.4,28.8,z));
}
float huntFog(vec3 viewPos,float density){
    vec3 p=huntLocal(viewPos);
    float x=abs(p.x);
    float lengthMask=huntWindow(p.z);
    if(lengthMask<.001 || x>7.7 || p.y>5.7 || p.y<-.15)return density;
    float swept=1.-smoothstep(HuntField.y-.8,HuntField.y+1.1,p.z);
    // Both shoes of mist are slow; one shoulder of the wake breaks visibly later than the other.
    float sideLag=p.x>0.?1.6:0.;
    float age=HuntField.x-p.z*.11-sideLag;
    float easing=smoothstep(.0,7.9,age);
    float curl=sin(p.z*.62+ImpulseSeed.x*6.28);
    float shoulder=2.32+1.93*easing+curl*.39+sideLag*.32;
    float absY=abs(p.y-(.26+easing*(.95+.52*curl)));
    float rim=(1.-smoothstep(.19,1.50,abs(x-shoulder)))*
              (1.-smoothstep(.11,1.51,absY));
    float dry=(1.-smoothstep(1.33,3.23,x))*(1.-smoothstep(.20,1.51,p.y));
    float settle=smoothstep(.5,5.3,age)*(1.-smoothstep(15.,25.,age));
    float soot=texture(Weave,fract(p.xz*vec2(.17,.057)+ImpulseSeed+vec2(p.y*.14,easing*.22))).g;
    float pressure=HuntField.w*swept;
    return density*(1.-lengthMask*dry*(.31*HuntField.z+.83*pressure))
           + lengthMask*rim*pressure*settle*(.8+3.0*soot);
}
// A world-positioned front runs along the seams and up obstacles. The irregular arrival
// of three broad tongues prevents it from reading as a circular HUD vignette.
vec2 domainSurface(vec3 viewPos) {
    if(DomainTide.w>=.9999)return vec2(1.,0.);
    vec3 from=viewPos-TideOrigin;
    vec2 p=from.xz;
    float r=length(p);
    float lobes=abs(p.x*.76+p.y*.65)*.52+sin(p.x*.35)*1.8;
    vec2 detail=texture(Weave,fract(.051*p+BasinSeed+vec2(.032*from.y))).rg;
    vec2 world=CameraLocal.xz+viewPos.xz+.50;
    vec2 tile=abs(fract(world)-.5);
    float seam=smoothstep(.392,.495,max(tile.x,tile.y));
    float rock=clamp((from.y-.30)*1.62,0.,16.);
    float frontier=DomainTide.x-r+min(7.,lobes)-rock+5.3*(detail.g-.52)+1.42*seam;
    float colorIn=mix(smoothstep(-1.22,1.26,frontier),1.,DomainTide.w);
    float edge=(1.-smoothstep(.22,1.72,abs(frontier)))*(1.-DomainTide.w);
    return vec2(colorIn,edge*(.33+.67*detail.r)*(.49+.51*seam));
}
float domainFog(vec3 viewPos,float density){
    vec3 p=viewPos-TideOrigin;
    float r=length(p.xz);
    if(p.y<-.1 || p.y>6.8) return density;
    float drawIn=(1.-smoothstep(.12,1.35,p.y))*smoothstep(3.,14.,r)*DomainTide.y;
    float spiral=.56+.44*sin(p.x*.52-p.z*.36+Clock*5.7+.56*abs(p.y));
    float tower=(1.-smoothstep(1.4,6.9,r))*
        (1.-smoothstep(.23,1.32,abs(p.y-(1.55+.87*spiral))))*DomainTide.y;
    float radius=max(0.,DomainTide.x-4.7);
    float flank=(1.-smoothstep(1.4,6.4,abs(r-radius)))*
        (1.-smoothstep(.19,2.6,abs(p.y-.54-.36*spiral)))*DomainTide.z;
    return density*(1.-.53*drawIn)+tower*(.59+1.22*spiral)+flank*(.91+1.58*spiral);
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
    float domain=DomainFill*max(DomainTide.w,smoothstep(.21,.95,SkyBeat.x));
    // The old copper rim still catches light, but the swallowed sky lowers into a cold ink ceiling.
    float ceiling=smoothstep(-.19,.40,elev+.13*weather.r);
    vec3 dusk=paint*mix(vec3(.86,.76,1.14),vec3(.43,.46,.86),ceiling);
    dusk+=vec3(.042,.013,.059)*weather.r*(1.-ceiling)*hemisphere;
    paint=mix(paint,dusk,domain*.83);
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
float ghostGate(vec3 dir, vec3 at, float size, vec2 normal) {
    // These distant memories belong to the sky, not geometry just outside the arena.
    // Use the view from arena centre at standing height for the authored composition.
    const vec3 eye=vec3(0.,1.62,0.);
    vec2 tangent=vec2(normal.y,-normal.x);
    float den=dot(dir.xz,normal);
    if(abs(den)<.03)return 0.;
    float hit=dot(at.xz-eye.xz,normal)/den;
    if(hit<10.)return 0.;
    vec3 w=eye+dir*hit-at;
    vec2 p=vec2(dot(w.xz,tangent),w.y)/size;
    bool mirror=p.y<0.;
    float y=abs(p.y);
    float x=abs(p.x);
    if(x>1.8 || y>1.32)return 0.;
    float post=1.-smoothstep(.039,.085,abs(x-(.81-.10*y)));
    float crossbar=(1.-smoothstep(.027,.061,abs(y-.80)))*(1.-smoothstep(1.21,1.28,x));
    float roof=(1.-smoothstep(.046,.084,abs(y-1.02-.105*x*x)))*
               (1.-smoothstep(1.52,1.68,x));
    float ridge=(1.-smoothstep(.016,.048,abs(y-1.17-.068*x*x)))*
                (1.-smoothstep(1.59,1.73,x));
    float fade=smoothstep(.01,.10,y)*(1.-smoothstep(1.,1.09,y));
    float gap=texture(Weave,fract(vec2(p.x*.18,p.y*.24)+BasinSeed)).g;
    return max(post*fade,max(crossbar,max(roof,ridge*.83)))*(mirror?.19:1.)*(.57+.43*gap);
}
vec3 innerWorld(vec3 ray) {
    float a=atan(ray.x,ray.z);
    float e=atan(ray.y,length(ray.xz));
    vec2 n=texture(Weave,fract(vec2(a*.25-e*.24,e*.71+a*.033)+BasinSeed+vec2(.003,0)*Clock)).rg;
    vec2 src=vec2(.398+.24*sin(a+.48),.591-e*.69+n.r*.057);
    vec3 art=texture(Firmament,clamped(src)).rgb;
    float basin=exp(-abs(e+.022)*7.2);
    float pale=exp(-abs(e-.037+.027*sin(3.*a+n.g*2.8))*22.);
    float blank=1.-smoothstep(-.12,.60,e);
    vec3 wall=mix(vec3(.014,.018,.051),vec3(.073,.058,.136),n.r);
    wall+=art*vec3(.22,.19,.45)*(.37+.60*blank);
    wall+=vec3(.143,.103,.218)*basin*(.36+.64*n.g);
    wall+=vec3(.102,.127,.22)*pale*(.39+.61*n.r);
    // Her home survives only as a few incomplete, colored silhouettes, not the real arena walls.
    // Side memories face the other approach so turning around never exposes the original exterior.
    float nearGate=ghostGate(ray,vec3(-8.4,-.68,35.),6.55,vec2(0.,1.));
    float east=ghostGate(ray,vec3(40.,-.65,8.),5.7,vec2(.99,.12));
    float old=ghostGate(ray,vec3(11.,-.15,-44.),7.1,vec2(-.15,-.99));
    float gates=max(nearGate,max(east*.60,old*.64));
    vec3 memory=mix(vec3(.37,.243,.43),vec3(.47,.306,.40),Mind.z);
    return mix(wall,memory,gates*.88);
}
vec3 embeddedInk(vec3 color,vec3 point) {
    vec3 p=point-BodyAt;
    vec2 along=vec2(-BodyRight.y,BodyRight.x);
    float depthSide=dot(p.xz,along);
    float side=dot(p.xz,BodyRight);
    // Sample only pixels belonging to the body-sized world volume. No floating billboard.
    if(Mind.y<.002 || dot(p.xz,p.xz)>.51 || depthSide<-.06 || p.y<.65 || p.y>2.02)return color;
    vec2 q=vec2(.675+side*.61,.545-(p.y-1.38)*.52);
    vec4 paint=dryBrush(q);
    float body=(1.-smoothstep(.24,.57,abs(side)))*(1.-smoothstep(.28,.43,abs(p.y-1.38)));
    float marks=smoothstep(.33,.82,max(paint.r,max(paint.g,paint.b)));
    vec3 tint=mix(vec3(.13,.035,.23),vec3(.68,.40,.75),marks);
    return mix(color,tint,paint.a*body*Mind.y*(.28+.53*marks));
}
void main(){
    vec2 ndc=uv*2-1;
    vec3 origin=lensOrigin();
    vec3 ray=viewRay(ndc,origin);
    float depth=texture(SceneDepth,uv).r;
    float limit=depth>.9996 ? 72.0 : min(72.0,length(unproject(ndc,depth*2-1)-origin));
    vec3 surface=origin+ray*limit;
    vec3 color=texture(Scene,uv).rgb;
    // The painting replaces the real sky layer, never opaque walls, the boss, blocks, HUD or warning geometry.
    if(depth >= .999997) color=paintedSky(ray,color);
    vec3 remote=CameraLocal+origin+ray*min(48.,limit);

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

    // A short refractive shear follows Hunt's brush, only on distance, never on its floor guide.
    if(HuntField.x>=0. && HuntField.x<10. && depth<.999997 && Distortion>.001) {
        // Intersect the visible ray with the region around the moving front, not with the far wall's plane.
        vec3 center=HuntOrigin+Normal*(HuntField.y-1.1)+vec3(0.,1.65,0.);
        float at=dot(ray,center-origin);
        vec3 p=huntLocal(origin+ray*at);
        float span=huntWindow(p.z)*(1.-smoothstep(1.1,4.7,abs(p.x)));
        float focal=1.-smoothstep(1.8,7.3,abs(p.z-HuntField.y));
        float hold=1.-smoothstep(2.8,10.,HuntField.x);
        float shove=span*focal*hold*smoothstep(.42,1.6,p.y)*
                    (1.-smoothstep(3.,5.2,p.y))*smoothstep(5.,11.,limit)*screenEdge*Distortion;
        if(at>2.8 && at<limit-.8 && shove>.003) {
            float bentSide=sign(p.x)*sign(dot(ray,Normal));
            float crease=sin(p.z*.58 + p.y*.7+ImpulseSeed.y*6.28);
            vec2 offset=vec2(.023*bentSide+.006*crease,-.014+.009*crease)*shove;
            vec3 warped=.62*sampleBehind(uv+offset,color)+.38*sampleBehind(uv+offset*.52,color);
            color=mix(color,warped,min(.78,1.36*shove));
        }
    }

    // The impact rolls across several depth layers. Only distant visible pixels can smear.
    if(Strength>.003 && screenEdge>.015 && depth<.999997) {
        float den=dot(ray,Normal);
        float d=dot(Center-origin,Normal)/(abs(den)<.025?.025:den);
        if(abs(den)>.025 && d>1.4 && d<limit+3.1){
            vec3 p=origin+ray*d-Center;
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

    if(DomainFill>.001 && depth<.999997) {
        vec3 point=surface;
        vec2 stain=domainSurface(point);
        float stroke=stain.y;
        // The cracks refract once as the wave crosses them; near-floor guide lines are later draws.
        float recoil=stroke*DomainTide.z*Distortion*screenEdge*smoothstep(2.6,9.3,limit);
        if(recoil>.004) {
            vec2 flow=normalize(vec2(ndc.x+.19*BasinSeed.x+.015,.16+ndc.y*.58));
            vec2 step=flow*.035*recoil;
            vec3 bent=.49*sampleBehind(uv+step,color)+.32*sampleBehind(uv+step*.48,color)
                     +.19*sampleBehind(uv-step*.22,color);
            color=mix(color,bent,min(.84,recoil*2.1));
        }
        float value=dot(color,vec3(.27,.58,.15));
        vec3 cold=color*vec3(.47,.52,.86)+vec3(.032,.014,.087)*( .62+.46*value);
        float y=point.y-TideOrigin.y;
        float worldTexture=texture(Weave,fract((CameraLocal.xz+point.xz)*.061+BasinSeed)).r;
        cold+=vec3(.018,.012,.026)*worldTexture;
        float solid=1.-smoothstep(.34,3.12,y);
        color=mix(color,cold,DomainFill*stain.x*mix(.59,.88,solid));
        color+=vec3(.28,.12,.40)*stroke*DomainFill*(.51+.47*DomainTide.z);
    }

    if(Mind.x>.001) {
        vec3 local=CameraLocal+surface;
        float fromCell=max(abs(local.x),abs(local.z));
        // Anything beyond the real walkable square becomes memory scenery. Real fighters,
        // the floor inside the square, and the later world-space warnings retain their depth.
        float shell=depth>=.999997 ? 1. : smoothstep(23.98,25.12,fromCell);
        if(shell>.002) {
            vec3 memory=innerWorld(ray);
            color=mix(color,memory,Mind.x*shell);
        } else {
            float floorCover=1.-smoothstep(.14,1.01,abs(local.y));
            vec3 stone=color*vec3(.49,.62,1.10)+vec3(.018,.017,.063);
            // Broad near-floor reflections hint at a flooded memory, not a replaced collision plane.
            vec2 pool=texture(Weave,fract(local.xz*vec2(.073,.033)+BasinSeed+Clock*.004)).rg;
            float bank=smoothstep(.30,.75,pool.r)*smoothstep(3.,21.,limit)*(.52+.48*pool.g);
            stone+=vec3(.034,.023,.058)*bank;
            color=mix(color,stone,Mind.x*floorCover*.79);
        }
    }

    if(Collapse.x+Collapse.y+Collapse.z>.002) {
        vec3 base=surface-HuntOrigin;
        float side=dot(base,vec3(Normal.z,0.,-Normal.x));
        float inHalf=dot(base,Normal);
        float edgeNoise=texture(Weave,fract(vec2(side*.09,base.y*.17)+ImpulseSeed)).g;
        float affected=(smoothstep(.55,1.32,inHalf))*(1.-smoothstep(23.3,25.1,abs(side)));
        float torn=1.-smoothstep(.08,1.68,abs(inHalf-(.64+.31*edgeNoise)));
        float band=1.-smoothstep(2.,28.,max(0.,inHalf));
        if(affected>.001 || torn>.001) {
            float low=1.-smoothstep(.40,3.3,base.y);
            float weight=affected*(.48+.52*band);
            if(Collapse.y>.003 && Distortion>.004) {
                float warp=Collapse.y*weight*screenEdge*Distortion;
                vec2 n=vec2((edgeNoise-.46)*.062,-.047+.014*sin(side*.39));
                vec2 bend=n*warp;
                vec3 stage;
                if(depth>=.999997 && Mind.x>.025)
                    stage=innerWorld(viewRay((uv+bend)*2.-1.,origin));
                else stage=.65*sampleBehind(uv+bend,color)+.35*sampleBehind(uv+bend*.37,color);
                color=mix(color,stage,min(.86,warp*1.71));
            }
            color=mix(color,color*vec3(.46,.37,.71)+vec3(.031,.014,.063),
                weight*(.36*Collapse.x+.77*Collapse.y+.51*Collapse.z));
            float broken=smoothstep(.28,.65,edgeNoise);
            color+=vec3(.32,.17,.54)*torn*(.66*Collapse.y+.36*Collapse.z)*low*broken;
        }
    }
    if(Possession.y+Possession.z>.002 && depth<.999997) {
        vec3 p=surface-BodyAt-vec3(0.,1.18,0.);
        float distance=length(p*vec3(1.,1.32,1.));
        float power=Possession.y*.47+Possession.z*.22;
        float light=power*(1.-smoothstep(.40,3.8,distance));
        vec2 ash=texture(Weave,fract(p.xz*.092+BasinSeed+vec2(.04*p.y))).rg;
        // Bound the pressure tint to her body, rather than a traveling stain on the tiles.
        color=mix(color,color*(.46+.18*ash.g),light*.72);
    }

    // Depth-limited, animated ink haze. Nearby floor and map cues remain readable.
    float end=max(0.,limit-3.);
    float start=4.;
    if (end>start) {
        float sum=0.;
        float jitter=texture(Weave,fract(ray.xz*.37+vec2(ray.y*.2))).b*.5-.25;
        for(int i=0;i<5;i++) {
            float dist=start+(end-start)*(float(i)+.5+jitter)/5.;
            vec3 samplePos=origin+ray*dist;
            float d=veil(CameraLocal+samplePos);
            if(HuntField.x>-19.) d=huntFog(samplePos,d);
            if(DomainTide.y+DomainTide.z>.002) d=domainFog(samplePos,d);
            sum+=d;
        }
        float fog=1.-exp(-sum*.2*Fog*.079*(end-start));
        float purple=texture(Weave,fract(remote.xz*.032+vec2(.014,-.008)*Clock+BasinSeed)).r;
        vec3 vapor=mix(vec3(.19,.215,.282),vec3(.36,.231,.405),purple);
        vapor=mix(vapor,vapor*vec3(.76,.72,1.05),DomainFill*DomainTide.w*.66);
        vapor+=vec3(.04,.035,.085)*Strength;
        color=mix(color,vapor,min(.77,fog));
    }
    if(depth<.999997) color=embeddedInk(color,surface);
    // The instant before the paws land: hold the memory behind the beast in shadow.
    // Keep the actor's own silhouette, near ground and all later warnings unchanged.
    if(GrowthPressure>.001 && Distortion>.001) {
        float behind=smoothstep(-1.,3.6,limit-length(HuntOrigin-origin));
        float dim=GrowthPressure*behind*smoothstep(2.4,7.8,limit)*Distortion;
        color*=mix(vec3(1.),vec3(.48,.48,.65),dim);
    }
    fragColor=vec4(color,1);
}
