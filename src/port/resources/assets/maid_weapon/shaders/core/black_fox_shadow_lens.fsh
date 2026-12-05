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
uniform vec3 EarAnchor;
uniform vec4 EarPose;
uniform vec3 TailAnchor;
uniform vec4 TailPose;
uniform float TailReveal;
uniform vec3 BrushFlow;
uniform vec3 HuntOrigin; // camera-relative, never rotates with the camera
uniform vec4 DomainTide; // reach, inrush, shock, settled
uniform float DomainFill;
uniform vec4 Mind;    // landscape, gaze, recovery, eyelid
uniform vec3 MindFox; // fixed arena-local position, shared with the near threads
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
    vec3 from=viewPos-HuntOrigin;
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
    vec3 p=viewPos-HuntOrigin;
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
vec2 inkProject(vec3 anchor,vec4 pose,vec3 ray,float invToward,float limit) {
    float d=dot(anchor,Normal)*invToward;
    if(d<2.55 || d>limit+.30) return vec2(77.);
    vec3 p=ray*d-anchor;
    vec2 k=vec2(dot(p,vec3(Normal.z,0.,-Normal.x)),p.y);
    float c=cos(pose.w),s=sin(pose.w);
    return vec2(.5+(c*k.x+s*k.y)/pose.x*InkCut.z,.5-(-s*k.x+c*k.y)/pose.y);
}
bool projected(vec2 q){return q.x<76.;}

// Feathered source masks partition the original, unedited brush texture.
// The diagonal threshold keeps the ear bases with the face and the torn left sweep with the tail.
vec3 rigMask(vec2 q) {
    float body=smoothstep(.49,.68,q.x+.126*(.53-q.y));
    float muzzle=smoothstep(.43,.61,q.y+.13*(q.x-.70));
    return vec3(body*muzzle,body*(1.-muzzle),1.-body);
}
// Two uneven brush marks on the hanging tail plane. Using the same weave as the arena
// leaves broken, fibrous edges rather than new sprites, a radial ring or a full-screen flash.
vec3 brushWake(vec3 scene,vec2 q) {
    float action=max(BrushFlow.x,max(BrushFlow.y,BrushFlow.z));
    if(action<.002 || q.x<-.25 || q.x>1.05 || q.y<-.2 || q.y>1.08) return scene;
    float recede=smoothstep(3.,36.,Beat);
    float intake=smoothstep(-24.,-5.,Beat);
    vec2 grain=texture(Weave,fract(q*vec2(1.23,1.92)+ImpulseSeed+
                       vec2(.35*intake-.34*recede,.18*recede))).rg;
    float x=q.x;
    float fork=sin((x+.05)*5.5+ImpulseSeed.x)*.106+grain.r*.065;
    float y0=.66-.25*x+fork+.105*recede-.15*(1.-intake)*BrushFlow.x;
    float y1=.36+.22*x*x-fork*.68-.12*recede;
    float tear=sin(x*15.+grain.g*4.)*.018;
    float d0=abs(q.y-y0-tear);
    float d1=abs(q.y-y1+tear*.61);
    float reach=smoothstep(-.19,.29,x)*(1.-smoothstep(.50,.96,x));
    float holes=smoothstep(.23,.72,grain.g*.72+grain.r*.28);
    float pull=BrushFlow.x*(.68+.32*sin(x*13.-intake*6.+grain.r*2.));
    float dry=BrushFlow.z*(.46+.54*holes);
    float swell=(.062+.10*dry)*(.69+.31*grain.r);
    float wash=reach*((1.-smoothstep(.023,swell,d0))*(pull*.43+dry*.72)
                     +(1.-smoothstep(.014,swell*.55,d1))*dry*.49);
    // The rust-colored core stays narrow and brief; it breaks into irregular fibers behind the muzzle.
    float fiber=(1.-smoothstep(.004,.021+grain.r*.013,d0))*holes*reach;
    float splinter=(1.-smoothstep(.003,.011+grain.r*.009,d1))*holes*reach;
    float raw=BrushFlow.y*(.72*fiber+.28*splinter)+dry*(.25*fiber+.37*splinter)+pull*.13*fiber;
    vec3 ink=mix(vec3(.038,.025,.068),vec3(.28,.126,.24),holes);
    scene=mix(scene,ink,min(.55,wash));
    return scene+vec3(.51,.24,.157)*raw*(.56+.44*Distortion);
}
float ghostGate(vec3 dir, vec3 eye, vec3 at, float size, vec2 normal) {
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
    // The old hand-drawn MAW head, held at a distant world plane rather than glued to the view.
    if(Mind.y>.001 && ray.z>.046) {
        float d=(MindFox.z-CameraLocal.z)/ray.z;
        if(d>8.) {
            vec3 p=CameraLocal+ray*d-MindFox;
            vec2 q=vec2(.675+p.x/62.5,.515-p.y/37.);
            vec4 paint=dryBrush(q);
            float face=smoothstep(.37,.62,q.x+.085*(.57-q.y));
            float surface=paint.a*face*Mind.y;
            if(surface>.001) {
                float lamp=smoothstep(.34,.81,max(paint.r,max(paint.g,paint.b)));
                vec3 blue=vec3(.061,.038,.117)+paint.rgb*vec3(.72,.56,.83)*
                          mix(1.,.14,lamp*(1.-Mind.w));
                vec3 sharp=mix(blue*.96,vec3(.88,.66,.56),lamp*.78*Mind.w);
                wall=mix(wall,sharp,min(.98,surface));
                float air=smoothstep(-.14,.10,e)*(1.-smoothstep(.12,.42,e));
                wall+=vec3(.017,.002,.033)*air*surface;
            }
        }
    }
    // Her home survives only as a few incomplete, colored silhouettes, not the real arena walls.
    // Side memories face the other approach so turning around never exposes the original exterior.
    float nearGate=ghostGate(ray,CameraLocal,vec3(-8.4,-.68,35.),6.55,vec2(0.,1.));
    float east=ghostGate(ray,CameraLocal,vec3(40.,-.65,8.),5.7,vec2(.99,.12));
    float old=ghostGate(ray,CameraLocal,vec3(11.,-.15,-44.),7.1,vec2(-.15,-.99));
    float gates=max(nearGate,max(east*.60,old*.64));
    vec3 memory=mix(vec3(.37,.243,.43),vec3(.47,.306,.40),Mind.z);
    return mix(wall,memory,gates*.88);
}
vec3 stampInk(vec3 scene,vec3 ray,float limit) {
    if(max(InkPose.z,max(EarPose.z,TailPose.z))<.001)return scene;
    float toward=dot(ray,Normal);
    if(abs(toward)<.034)return scene;
    vec2 h=inkProject(InkAnchor,InkPose,ray,1./toward,limit);
    vec2 e=inkProject(EarAnchor,EarPose,ray,1./toward,limit);
    vec2 t=inkProject(TailAnchor,TailPose,ray,1./toward,limit);

    // Pin both joins around their shared roots. A tip moves on its own plane, not an exploded sticker.
    if(InkPose.z>.001&&projected(h)&&projected(e)) {
        float root=smoothstep(.31,.64,e.y);
        e=mix(e,h,root*.96*smoothstep(0.,.17,InkPose.z));
    }
    if(InkPose.z>.001&&projected(h)&&projected(t)) {
        float root=smoothstep(.35,.68,t.x);
        t=mix(t,h,root*.97*smoothstep(0.,.17,InkPose.z));
    }
    if(projected(t)) {
        float freely=smoothstep(.08,.48,.49-t.x);
        vec2 noise=texture(Weave,fract(t*vec2(1.4,1.9)+vec2(Clock*.034,-Clock*.017)+ImpulseSeed)).rg;
        t+=(noise-.5)*vec2(.074,.053)*freely;
    }

    if(projected(t)) scene=brushWake(scene,t);
    vec4 head=dryBrush(h);
    vec4 ears=dryBrush(e);
    vec4 tail=dryBrush(t);
    float headA=head.a*rigMask(h).x*InkPose.z;
    float earA=ears.a*rigMask(e).y*EarPose.z;
    // Reveal travels toward the face first; after impact the remaining wash retracts in the same direction.
    float irregular=texture(Weave,fract(t*vec2(2.1,1.2)+ImpulseSeed)).r;
    float tailEdge=TailReveal*.73 + .075*(irregular-.5);
    // Dry from the front inward with ragged lengthwise fibers instead of a straight alpha wipe.
    float dryGrain=(1.-smoothstep(.20,.61,irregular))*.086*BrushFlow.z;
    float tailA=tail.a*rigMask(t).z*TailPose.z*(1.-smoothstep(tailEdge-.10,tailEdge+.05,t.x+dryGrain));
    float total=headA+earA+tailA;
    if(total<.001)return scene;

    float eye=smoothstep(.30,.81,max(head.r,max(head.g,head.b)));
    vec3 baseHead=mix(head.rgb,head.rgb*(.22+.78*InkCut.y),eye);
    vec3 paper=mix(vec3(.013,.010,.021),vec3(.83,.72,.58),eye);
    vec3 face=mix(baseHead,paper,InkCut.x);
    vec3 pigment=(headA*face+earA*ears.rgb+tailA*tail.rgb)/total;
    return mix(scene,pigment,min(total,.985));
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

    // A short refractive shear follows Hunt's brush, only on distance, never on its floor guide.
    if(HuntField.x>=0. && HuntField.x<10. && depth<.999997 && Distortion>.001) {
        // Intersect the visible ray with the region around the moving front, not with the far wall's plane.
        vec3 center=HuntOrigin+Normal*(HuntField.y-1.1)+vec3(0.,1.65,0.);
        float at=dot(ray,center);
        vec3 p=huntLocal(ray*at);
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

    if(DomainFill>.001 && depth<.999997) {
        vec3 point=ray*limit;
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
        float y=point.y-HuntOrigin.y;
        float worldTexture=texture(Weave,fract((CameraLocal.xz+point.xz)*.061+BasinSeed)).r;
        cold+=vec3(.018,.012,.026)*worldTexture;
        float solid=1.-smoothstep(.34,3.12,y);
        color=mix(color,cold,DomainFill*stain.x*mix(.59,.88,solid));
        color+=vec3(.28,.12,.40)*stroke*DomainFill*(.51+.47*DomainTide.z);
    }

    if(Mind.x>.001) {
        vec3 local=CameraLocal+ray*limit;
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

    // Depth-limited, animated ink haze. Nearby floor and map cues remain readable.
    float end=max(0.,limit-3.);
    if (end>4.0) {
        float sum=0.;
        float jitter=texture(Weave,fract(ray.xz*.37+vec2(ray.y*.2))).b*.5-.25;
        for(int i=0;i<5;i++) {
            float dist=4.+(end-4.)*(float(i)+.5+jitter)/5.;
            vec3 samplePos=ray*dist;
            float d=veil(CameraLocal+samplePos);
            if(HuntField.x>-19.) d=huntFog(samplePos,d);
            if(DomainTide.y+DomainTide.z>.002) d=domainFog(samplePos,d);
            sum+=d;
        }
        float fog=1.-exp(-sum*.2*Fog*.079*(end-4.));
        float purple=texture(Weave,fract(remote.xz*.032+vec2(.014,-.008)*Clock+BasinSeed)).r;
        vec3 vapor=mix(vec3(.19,.215,.282),vec3(.36,.231,.405),purple);
        vapor=mix(vapor,vapor*vec3(.76,.72,1.05),DomainFill*DomainTide.w*.66);
        vapor+=vec3(.04,.035,.085)*Strength;
        color=mix(color,vapor,min(.77,fog));
    }
    fragColor=vec4(stampInk(color,ray,limit),1);
}
