#version 150
uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform sampler2D Weave;
uniform mat4 InverseViewProj;
uniform vec3 Center;
uniform vec3 Normal;
uniform vec3 CameraLocal;
uniform float Strength;
uniform float Beat;
uniform float Fog;
uniform float Clock;
in vec2 uv;
out vec4 fragColor;

vec3 unproject(vec2 ndc,float z) {
    vec4 r=InverseViewProj*vec4(ndc,z,1);
    return r.xyz/r.w;
}
vec2 clamped(vec2 p) { return clamp(p,vec2(.001),vec2(.999)); }
float veil(vec3 p){
    vec2 slow=vec2(.014,-.009)*Clock;
    vec2 wind=vec2(.045,.012)*Clock;
    float broad=texture(Weave,fract(p.xz*.028+slow+p.y*.045)).g;
    float rib=texture(Weave,fract(p.xz*.078-wind+vec2(p.y*.055))).r;
    float lobe=smoothstep(.24,.74,broad*.72+rib*.28);
    float altitude=smoothstep(-.18,.21,p.y)*(1.0-smoothstep(.54+broad*.2,2.6+broad*1.8,p.y));
    float roll=.51+.49*sin(p.x*.15+p.z*.13-.66*Clock+broad*3.1);
    return altitude*(.19+lobe*1.27)*(.48+.72*roll);
}
void main(){
    vec2 ndc=uv*2-1;
    vec3 ray=normalize(unproject(ndc,.91));
    float depth=texture(SceneDepth,uv).r;
    float limit=depth>.9996 ? 72.0 : min(72.0,length(unproject(ndc,depth*2-1)));
    vec3 color=texture(Scene,uv).rgb;

    // Refraction and blur use the same in-world impact plane. Depth rejects front silhouettes.
    if(Strength>.003) {
        float den=dot(ray,Normal);
        float d=dot(Center,Normal)/(abs(den)<.025?.025:den);
        if(abs(den)>.025 && d>.8 && d<limit+2.4){
            vec3 p=ray*d-Center;
            float x=dot(p,vec3(Normal.z,0,-Normal.x));
            float edge=3.7+2.2*max(0.,1.-abs(x)/22.)+.7*sin(x*.44-Beat*.8);
            float wrapping=(1.-smoothstep(.15,5.25,abs(p.y-edge)))*(1.-smoothstep(16.,24.,abs(x)));
            float pulse=wrapping*Strength;
            if(pulse>.004){
                vec2 skew=vec2(sin(p.y*.82+x*.13-Beat*.71),.42*cos(x*.44+Beat*.6))*.019*pulse;
                vec2 streak=normalize(vec2(.34,1.05)+.76*ndc)*.043*pulse;
                vec3 soft=texture(Scene,clamped(uv+skew)).rgb*.32;
                soft+=texture(Scene,clamped(uv+skew+streak)).rgb*.18;
                soft+=texture(Scene,clamped(uv+skew-streak*.5)).rgb*.24;
                soft+=texture(Scene,clamped(uv+skew-streak)).rgb*.26;
                color=mix(color,soft,clamp(pulse*1.42,0.,.89));
            }
        }
    }
    // Integrate five strata along visible sightline only. At the player's feet, contrast stays intact.
    float end=max(0.,limit-3.0);
    if (end>4.0) {
        float sum=0.;
        float jitter=texture(Weave,fract(ray.xz*.37+vec2(ray.y*.2))).b*.5-.25;
        for(int i=0;i<5;i++) {
            float dist=4.+(end-4.)*(float(i)+.5+jitter)/5.;
            sum+=veil(CameraLocal+ray*dist);
        }
        float fog=1.-exp(-sum*.2*Fog*.079*(end-4.));
        vec3 remote=CameraLocal+ray*min(45.,limit);
        float purple=texture(Weave,fract(remote.xz*.032+vec2(.014,-.008)*Clock)).r;
        vec3 vapor=mix(vec3(.19,.215,.282),vec3(.36,.231,.405),purple);
        vapor+=vec3(.04,.035,.085)*Strength;
        color=mix(color,vapor,min(.77,fog));
    }
    fragColor=vec4(color,1);
}
