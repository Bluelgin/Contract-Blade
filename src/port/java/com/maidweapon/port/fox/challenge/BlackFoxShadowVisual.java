package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/** World-anchored ink, one depth-tested batch per encounter. No fake collisions or screen matte. */
@EventBusSubscriber(modid="maid_weapon",value=Dist.CLIENT)
public final class BlackFoxShadowVisual {
    private static final ResourceLocation BRUSH_ATLAS=ResourceLocation.parse(
            "maid_weapon:textures/fx/black_fox_brush_atlas.png");
    private static final ResourceLocation WEAVE=ResourceLocation.parse("maid_weapon:textures/fx/black_fox_void_weave.png");
    private static final int INK=0x100a20, NIGHT=0x1c1234, PLUM=0x614183, VIOLET=0x915cd8,
            LILAC=0xcdadff, ICE=0xcee8ff, GOLD=0xffbb8b, RED=0xc45185;
    private static ShaderInstance material;

    @EventBusSubscriber(modid="maid_weapon",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent public static void load(RegisterShadersEvent event) throws java.io.IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.parse("maid_weapon:black_fox_shadow"),DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> material=shader);
            BlackFoxShadowLens.load(event);
        }
    }

    private static java.util.List<BlackFoxBossEntity> visibleFoxes(Minecraft mc,Vec3 eye) {
        if(mc.level==null || !mc.level.dimension().equals(BlackFoxReturnPoint.ARENA)) return java.util.List.of();
        return mc.level.getEntitiesOfClass(BlackFoxBossEntity.class,new AABB(eye,eye).inflate(82,32,82),
                fox->fox.shadowMode() && FoxChallengeArena.contains(fox.shadowArena(),eye.x,fox.shadowArena().getY()+1,eye.z)
                        && eye.y>=fox.shadowArena().getY()-4 && eye.y<=fox.shadowArena().getY()+28);
    }

    /** Additive view-only recoil: no mouse, position, FOV or gameplay camera mutation. */
    @SubscribeEvent public static void domainRecoil(ViewportEvent.ComputeCameraAngles event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || !mc.level.dimension().equals(BlackFoxReturnPoint.ARENA)) return;
        float scale=mc.options.screenEffectScale().get().floatValue();
        if(scale<=0) return;
        Vec3 eye=event.getCamera().getPosition();
        for(var fox:visibleFoxes(mc,eye)) {
            var pattern=fox.shadowPattern();
            if(pattern!=UNBOUND && pattern!=DEVOUR) continue;
            float t=fox.shadowAge((float)event.getPartialTick());
            float distance=(float)eye.subtract(fox.shadowArenaCenter()).horizontalDistance();
            float beat=t-(pattern==DEVOUR?BlackFoxVoidBeat.SWALLOW:BlackFoxPossessionBeat.FORCE)-distance*.13f;
            float k=pattern==DEVOUR
                    ? scale*(float)(.67*smooth(0,1.4,beat)*(1-smooth(2,10,beat))*(1-.72*smooth(8,36,distance)))
                    : BlackFoxPossessionBeat.recoil(t,distance)*scale;
            event.setPitch(event.getPitch()+(float)Math.sin(beat*1.63)*2.85f*k);
            event.setYaw(event.getYaw()+(float)Math.sin(beat*2.03+.8)*.83f*k);
            event.setRoll(event.getRoll()+(float)Math.sin(beat*1.25)*1.39f*k);
            break;
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || material==null) return;
        var mc=Minecraft.getInstance();
        var eye=event.getCamera().getPosition();
        var nearby=visibleFoxes(mc,eye);
        if(nearby.isEmpty()) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var viewProj=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        var fox=nearby.getFirst();
        var stage=fox.shadowPattern(); float age=fox.shadowAge(partial);
        float beat=stage==MAW ? age-MAW.impact : stage==FOLD ? age-FOLD.impact : -1;
        double yaw=fox.shadowYaw();
        double ahead=stage==MAW ? 7+10*(1-smooth(0,19,beat)) : 8;
        var plane=fox.shadowCenter().add(-Math.sin(yaw)*ahead,0,Math.cos(yaw)*ahead).subtract(eye);
        var local=eye.subtract(Vec3.atBottomCenterOf(fox.shadowArena()).add(0,1,0));
        float fog=stage==MAW ? (float)(.67+.5*smooth(2,40,age)*(1-smooth(60,100,age))) :
            stage==UNBOUND ? (float)(.47+.15*smooth(12,BlackFoxPossessionBeat.INTAKE,age)+.12*smooth(BlackFoxPossessionBeat.FORCE-9,BlackFoxPossessionBeat.END,age)) :
            stage==RELEASE ? (float)(.58-.41*smooth(4,80,age)) : fox.shadowUnbound()?.74f:.47f;
        long basin=cell(fox.shadowArena().getX(),fox.shadowArena().getZ());
        long impulse=cast(basin,fox.shadowStartedAt());
        var sky=BlackFoxSkyBeat.at(stage,age,fox.shadowUnbound());
        var collapse=BlackFoxCollapseBeat.at(stage,age);
        var hunt=BlackFoxHuntMotion.at(stage,age);
        var domain=BlackFoxDomainBeat.at(stage,age,fox.shadowUnbound());
        var mind=BlackFoxMindBeat.at(stage,age,fox.shadowUnbound());
        if(fox.shadowVoid() && stage!=RELEASE)
            mind=new BlackFoxMindBeat(mind.world(),stage==DEVOUR ? mind.mark() : 0,mind.restored());
        Vec3 inkOrigin=fox.shadowCenter().subtract(eye);
        Vec3 placement=fox.getPosition(partial).subtract(eye);
        Vec3 tideOrigin=stage==UNBOUND ? fox.shadowArenaCenter().subtract(eye)
                : inkOrigin;
        BlackFoxShadowLens.draw(viewProj,plane,yaw,beat,local,fog,(mc.level.getGameTime()%1048576+partial)/20f,
                basin,impulse,sky,collapse,hunt,domain,mind,inkOrigin,tideOrigin,placement,
                Math.toRadians(fox.yBodyRot),stage==UNBOUND ? BlackFoxPossessionBeat.at(age) : null);
        var previous=RenderSystem.getShader();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(()->material);
        try {
            material.safeGetUniform("ViewProj").set(viewProj);
            material.setSampler("Weave",mc.getTextureManager().getTexture(WEAVE).getId());
            material.setSampler("BrushAtlas",mc.getTextureManager().getTexture(BRUSH_ATLAS).getId());
            material.safeGetUniform("Clock").set((mc.level.getGameTime()%2600+partial)*.05f);
            // Draw the solid model before haze/warnings. Writing depth here prevents far faces from painting over near ones.
            RenderSystem.depthMask(true);
            for(var visible:nearby) {
                if(!visible.shadowVoid()) continue;
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                drawVoidForm(visible,partial,eye,b);
                var batch=b.build();
                if(batch!=null) BufferUploader.drawWithShader(batch);
            }
            RenderSystem.depthMask(false);
            for(var visible:nearby) {
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                draw(visible,partial,eye,b);
                var batch=b.build();
                if(batch!=null) {
                    material.safeGetUniform("IntakeClock").set(visible.shadowPattern()==UNBOUND
                            ? visible.shadowAge(partial)*.05f : 0f);
                    BufferUploader.drawWithShader(batch);
                }
            }
        } finally {
            RenderSystem.depthMask(true); RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend();
            if(previous!=null) RenderSystem.setShader(()->previous);
        }
    }
    private static void drawVoidForm(BlackFoxBossEntity fox,float partial,Vec3 eye,BufferBuilder b) {
        var p=fox.shadowPattern();
        float t=fox.shadowAge(partial);
        Vec3 actual=fox.getPosition(partial);
        double localClock=fox.level().getGameTime()%2600+partial;
        if(fox.shadowVoid()){
            double heading=p==DEVOUR || p==RELEASE ? fox.shadowYaw() : Math.toRadians(fox.yBodyRot);
            var modelAt=actual;
            if(p==DEVOUR) {
                double run=BlackFoxVoidBeat.approach(t);
                modelAt=fox.shadowArenaCenter().add(-Math.sin(heading)*run,BlackFoxVoidBeat.rise(t),Math.cos(heading)*run);
            } else if(p==RELEASE) modelAt=fox.shadowCenter();
            Mesh form=new Mesh(b,modelAt.subtract(eye),heading,0);
            double stride=fox.getDeltaMovement().horizontalDistance()>.06 ? 1 : p==HUNT && t>=p.impact && t<=p.impact+8 ? .78 : 0;
            BlackFoxVoidForm.draw(form,p,t,(float)stride,localClock);
        }
    }

    private static void draw(BlackFoxBossEntity fox,float partial,Vec3 eye,BufferBuilder b) {
        var p=fox.shadowPattern();
        float t=fox.shadowAge(partial);
        Vec3 actual=fox.getPosition(partial);
        // Gentle cold halo under her feet, leaving the floor readable.
        Mesh body=new Mesh(b,actual.subtract(eye),Math.toRadians(fox.yBodyRot),0);
        fan(body,.025,0,0,1.7,-Math.PI,Math.PI,24,PLUM,.23,0);
        double localClock=fox.level().getGameTime()%2600+partial;
        var mind=BlackFoxMindBeat.at(p,t,fox.shadowUnbound());
        if(p==RELEASE) {
            double k=1-smooth(12,58,t);
            if(k>.002 && !fox.shadowUnbound()) tails(body,t,k,false);
            var broken=fox.shadowCenter().subtract(eye);
            purification(b,broken,t,mind.restored());
            return;
        }
        if (p==TETHER) {
            if(!fox.shadowUnbound()) tails(body,t,.23,false);
            var tether=fox.level().getEntitiesOfClass(BlackFoxCoreEntity.class,fox.getBoundingBox().inflate(5),
                    core->core.shadowTether()&&core.ownerId()==fox.getId()).stream().findFirst();
            if(tether.isPresent()) drawTether(b,eye,actual,tether.get().getPosition(partial),t);
            return;
        }
        double pulse=p==MAW?.22+.78*smooth(2,32,t):p==UNBOUND?.18+.34*smooth(40,64,t):
                p.attacks()? .19+.46*smooth(0,p.impact,t):.19;
        if(p.attacks() && t>p.impact) pulse*=1-.75*smooth(p.impact,p.length,t);
        if(!fox.shadowUnbound()) tails(body,t,pulse,false);
        long basin=cell(fox.shadowArena().getX(),fox.shadowArena().getZ());
        long scatter=cast(basin,fox.shadowStartedAt());

        if(p==UNBOUND) {
            var origin=fox.shadowCenter().subtract(eye);
            Mesh from=new Mesh(b,origin,fox.shadowYaw(),0);
            // Sources belong to the island, not to the fox's yaw or the player's camera.
            Mesh world=new Mesh(b,actual.subtract(eye),0,0);
            BlackFoxPossessionVisual.transition(body,world,from,t,fox.shadowArenaCenter().y-actual.y,scatter);
        }
        else if(fox.shadowUnbound() && !fox.shadowVoid()) BlackFoxPossessionVisual.echo(body,localClock,mind.mark(),basin);
        if (!p.attacks() || t>p.length) return;
        Mesh map=new Mesh(b,fox.shadowCenter().subtract(eye),fox.shadowYaw(),0);
        double after=t-p.impact;
        if(p==SWEEP) {
            double wind=smooth(1,13,t), recoil=1-smooth(0,16,after);
            fan(map,.045,0,0,SWEEP_RANGE,-SWEEP_ANGLE,SWEEP_ANGLE,36,PLUM,.24*wind*recoil,.09*recoil);
            arc(map,.067,0,0,SWEEP_RANGE,-SWEEP_ANGLE,SWEEP_ANGLE,35,.10,ICE,.83*wind*recoil);
            for(int s:new int[]{-1,1})
                line(map,0,.065,0,s*Math.sin(SWEEP_ANGLE)*SWEEP_RANGE,.065,Math.cos(SWEEP_ANGLE)*SWEEP_RANGE,
                        .05,LILAC,.65*wind*recoil);
            if(after>=0) claw(map,after,SWEEP_RANGE*.82,5,.7,0);
        } else if(p==SNARE) {
            double wind=smooth(1,15,t), recoil=1-smooth(0,22,after);
            fan(map,.047,0,0,SNARE_RADIUS,-Math.PI,Math.PI,38,PLUM,.38*wind*recoil,.16*wind*recoil);
            arc(map,.065,0,0,SNARE_RADIUS,-Math.PI,Math.PI,42,.105,LILAC,.88*wind*recoil);
            arc(map,.067,0,0,SNARE_RADIUS*(1-.72*smooth(10,p.impact,t)),-Math.PI,Math.PI,32,.07,GOLD,.7*wind*recoil);
            if(after>=0) for(int q=0;q<5;q++) {
                double a=q*Math.PI*2/5;
                Mesh strike=new Mesh(b,map.point(Math.sin(a)*2.4,0,Math.cos(a)*2.4),a,0);
                claw(strike,after,1.8,1.15,.66,q*.18);
            }
        } else if(p==HUNT) {
            double in=smooth(2,16,t), out=1-smooth(4,25,after);
            huntInk(map,BlackFoxHuntMotion.at(p,t),scatter);
            strip(map,0,HUNT_HALF,BlackFoxHuntMotion.START,HUNT_LENGTH,in*out,ICE);
        } else if(p==FOLD) {
            double in=smooth(2,15,t), out=1-smooth(4,31,after);
            for (int side:new int[]{-1,1}) {
                strip(map,side*FOLD_LANE,FOLD_HALF,-ARENA_EDGE,ARENA_EDGE,in*out,GOLD);
                if(after>=-8) for(int q=-6;q<=6;q++) {
                    double h=(after<0?.3:3.7)*(1-smooth(7,28,after));
                    double x=side*(FOLD_LANE+FOLD_HALF*(1-smooth(0,12,after)));
                    double z=q*3.5, f=.76*out;
                    map.tri(x,.08,z-1.8,x-side*2.5,h,z,x,.08,z+1.8,NIGHT,f*.86,f,f*.86);
                    map.tri(x,.09,z-1.8,x-side*2.5,h,z,x-side*2.1,h*.78,z+.27,GOLD,0,f,f*.29);
                    mist(map,x,.42+Math.abs(q%3)*.24,z,1.9,4.5,t+q*9,.45*f);
                }
            }
        } else {
            double build=smooth(2,24,t), veil=1-smooth(14,43,after);
            double far=Math.min(ARENA_EDGE,MAW_SEAM+ARENA_EDGE*smooth(10,36,t));
            map.quad(-ARENA_EDGE,.041,MAW_SEAM, ARENA_EDGE,.041,MAW_SEAM,
                      ARENA_EDGE,.041,far, -ARENA_EDGE,.041,far,PLUM,.34*build*veil,.22*build*veil);
            line(map,-ARENA_EDGE,.067,MAW_SEAM,ARENA_EDGE,.067,MAW_SEAM,.145,ICE,.92*build*veil);
            for(int s:new int[]{-1,1}) line(map,s*ARENA_EDGE,.06,MAW_SEAM,s*ARENA_EDGE,.06,far,.12,LILAC,.65*build*veil);
            line(map,-ARENA_EDGE,.06,far,ARENA_EDGE,.06,far,.085,LILAC,.55*build*veil);
            BlackFoxPossessionVisual.collapse(map,BlackFoxCollapseBeat.at(p,t),scatter);
        }
    }
    private static void strip(Mesh map,double x,double w,double f,double l,double a,int rim) {
        map.quad(x-w,.043,f,x+w,.043,f,x+w,.043,l,x-w,.043,l,PLUM,.33*a,.22*a);
        for(int sign:new int[]{-1,1}) {
            line(map,x+sign*w,.065,f,x+sign*w,.065,l,.09,rim,.91*a);
            for(int i=0;i<8;i++) {
                double z=f+(l-f)*i/8.;
                line(map,x+sign*w,.075,z,x+sign*w*.72,.075,z+.6,.053,rim,.69*a);
            }
        }
        line(map,x-w,.06,f,x+w,.06,f,.075,rim,.73*a);
        line(map,x-w,.06,l,x+w,.06,l,.075,rim,.73*a);
    }
    /** Brush sheets lie in the world, with real terrain occlusion; the warning is separate. */
    private static void huntInk(Mesh m,BlackFoxHuntMotion h,long seed) {
        float time=h.age();
        if(h.gather()>.002f) {
            // Only the shoulder and two sharp ears rise; the body stays crouched at the painted origin.
            double tilt=.33*(grain(seed,42)-.5);
            m.stroke(1,INK,.78*h.gather(),-.81,.13,.55, .62,.16,.71,
                    1.08,1.18,2.43, -.60,1.33,2.48);
            m.stroke(0,ICE,.60*h.gather(),-.89,.55,1.51, -.48,.32,1.20,
                    -.14,1.82+tilt,2.14, -.61,2.05+tilt,2.46);
            m.stroke(0,ICE,.46*h.gather(), .08,.47,1.58, .48,.31,1.29,
                    .76,1.49-tilt,2.42, .31,1.79-tilt,2.65);
        }
        if(h.body()>.002f) {
            double head=h.head(),heel=Math.max(BlackFoxHuntMotion.START,head-13);
            double wind=grain(seed,59)>.48 ? 1 : -1;
            m.stroke(1,NIGHT,.98*h.body(),-.88,.28,heel, .80,.39,heel,
                    .82,1.01,head, -.68,.95,head);
            m.stroke(1,INK,.94*h.body(),-.47,.15,heel, .44,.20,heel,
                     .62,1.64,head, -.90,1.40,head);
            m.stroke(0,ICE,.90*h.body(),-.13*wind,.49,heel,
                     .93*wind,.35,heel, 1.08*wind,1.04,head, -.14*wind,1.56,head);
            // The head pushes a tall, broken lip with opposite-length shoulders. Neither wing fills the screen.
            if(h.snap()>.002f) {
                double front=Math.min(HUNT_LENGTH,head+.7), back=Math.max(.55,head-5.2);
                m.stroke(1,NIGHT,.98*h.snap(),-1.25*wind,.23,back,.36*wind,.32,back,
                         1.38*wind,2.04,front-.85,-1.72*wind,2.88,front);
                m.stroke(0,ICE,.99*h.snap(),-1.52*wind,.41,back,-1.01*wind,.28,back+.1,
                         -.62*wind,2.51,front,-1.90*wind,3.05,front);
                m.stroke(3,LILAC,.76*h.snap(),.32*wind,.43,back+.58,1.3*wind,.40,back+.13,
                         1.74*wind,1.41,front-.57,.51*wind,2.19,front-.26);
                // A clipped cold edge spans the warned footprint exactly on the beat.
                m.stroke(0,ICE,.82*h.snap(),-1.1,.090,.55,.19,.096,.55,
                         .50,.104,HUNT_LENGTH,-.28,.10,HUNT_LENGTH);
                m.stroke(3,LILAC,.51*h.snap(),.18,.21,Math.max(.55,head-6),.55,.30,Math.max(.55,head-6),
                         .98,.74,head,.34,1.04,head);
            }
        }
        if(time<=0 || time>28)return;
        // The fog shingles rise and spread after the front. Two unequal banks, no radial burst.
        for(int side : new int[]{-1,1}) for(int i=0;i<(side<0?5:6);i++) {
            int k=i+(side<0?0:17);
            double z=1.15+i*4.05+(grain(seed,k+60)-.5)*1.52;
            float delay=(float)((side>0?1.55:0)+1.9*grain(seed,k+72));
            double op=h.wake((float)z,delay);
            if(op<.009) continue;
            double run=smooth(3+delay,21+delay,time-z*.085);
            double x=side*(1.05+(1.65+1.05*grain(seed,k+89))*run);
            double lift=(.55+3.52*grain(seed,k+122))*(.40+.60*Math.sin(Math.PI*run*.83));
            double reach=Math.min(HUNT_LENGTH,z+2.3+3*grain(seed,k+97));
            m.stroke(2,PLUM,.82*op, x-side*.45,.16,z, x+side*.82,.23,z+.12,
                     x+side*1.74,.77*lift,reach-.35, x+side*.18,1.20*lift,reach);
            m.stroke(2,LILAC,.54*op, x-side*.16,.25,z+.7, x+side*.46,.37,z+.54,
                     x+side*1.40,.66*lift,reach, x+side*.61,lift,reach-.31);
            if(i%2==side+1) m.stroke(3,ICE,.51*op*(1-run),x,.24,z+.31,x+side*.35,.43,z,
                    x+side*1.61,lift,reach-.17,x+side*1.12,1.24*lift,reach);
        }
    }
    private static void mist(Mesh m,double x,double y,double z,double w,double l,float t,double a) {
        if(a<.008)return;
        // Two angled veils fade at their edges. World fog fills behind them; this catches light near the impact.
        for (int n=0;n<2;n++) {
            double dx=Math.sin(t*.065+n*4.1)*1.9, dz=Math.cos(t*.055+n*.7)*2.2;
            double center=x+dx, back=z+dz, h=y+.85+Math.sin(t*.077+n)*.58;
            m.tri(center-w,y,back,center,h,back-l*.36,center+w,y,back+l*.68,
                    PLUM,0,a*.67,0);
            m.tri(center-w*.62,y+.38,back+l*.22,center-w*.15,h+.79,back-l*.21,center+w*.77,y+.28,back+l*.71,
                    LILAC,0,a*.42,0);
        }
    }
    private static void tails(Mesh mesh,double t,double power,boolean unbound) {
        int points=22;
        for(int tail=-1;tail<=1;tail++) {
            for(int j=0;j<points;j++) {
                double u=j/(double)points,v=(j+1)/(double)points;
                Vec3 a=tailPoint(t,tail,u,power,unbound), c=tailPoint(t,tail,v,power,unbound);
                double wa=tailWidth(u,power),wb=tailWidth(v,power);
                double shade= (.27+.65*power)*(1-.47*u);
                mesh.quad(a.x-wa,a.y,a.z, a.x+wa,a.y,a.z+.1, c.x+wb,c.y,c.z+.1,c.x-wb,c.y,c.z,
                        INK,shade,.8*shade);
                mesh.quad(a.x-wa,a.y+.08,a.z,a.x-wa*.65,a.y+.08,a.z,
                        c.x-wb*.65,c.y+.08,c.z,c.x-wb,c.y+.08,c.z,VIOLET,.59*shade,.15*shade);
                mesh.quad(a.x,a.y+.1,a.z,a.x,a.y+.6*wa,a.z+.2,
                        c.x,c.y+.6*wb,c.z+.2,c.x,c.y+.1,c.z,PLUM,.23*shade,.16*shade);
            }
        }
    }
    private static Vec3 tailPoint(double t,int side,double u,double p,boolean unbound) {
        return new Vec3(side*(.32+Math.pow(u,.8)*(1.2+2.1*p))+Math.sin(u*10+t*.18+side)*.36*u,
                .66+Math.sin(u*Math.PI*.86)*(.52+p*2.6)+(unbound ? u*u*.85 : 0),
                -.28-u*(1.3+5.1*p)+.47*Math.sin(u*9+t*.13+side)*u);
    }
    private static double tailWidth(double u,double p) {return (.2+.74*Math.sin(Math.PI*u))*(1-u*.85)*(.6+.8*p);}
    private static void purification(BufferBuilder b,Vec3 knot,float t,float restored) {
        if(t>36)return;
        Mesh m=new Mesh(b,knot,0,0);
        double fade=1-smooth(10,36,t),up=smooth(0,27,t);
        // Not a blast: the knot peels into separate pale fibers in place before the memory withdraws.
        for(int i=0;i<7;i++){
            double angle=6.283185*(i*.61803399),dx=Math.cos(angle),dz=Math.sin(angle);
            double r=.18+up*(1.02+i*.23),y=.21+up*(1.22+i*.19);
            m.stroke(3,i%3==0 ? GOLD : ICE,fade*(.71+.23*restored),
                    .12*dx,-.18,.12*dz,.18*dx,.06,.18*dz,
                    r*dx+.21*dz,y-.27,r*dz-.21*dx,
                    r*dx-.17*dz,y+.52,r*dz+.17*dx);
        }
    }
    private static void drawTether(BufferBuilder b,Vec3 eye,Vec3 entity,Vec3 at,double t) {
        var d=at.subtract(entity);
        Mesh mesh=new Mesh(b,entity.subtract(eye),Math.atan2(-d.x,d.z),0);
        double length=d.horizontalDistance();
        double phase=.75+.25*Math.sin(t*.28);
        for(int i=0;i<14;i++) {
            double u=i/14.,v=(i+1)/14.;
            double a=.8+.35*Math.sin(u*Math.PI)+d.y*u,bh=.8+.35*Math.sin(v*Math.PI)+d.y*v;
            double w=.16+.11*Math.sin(u*14+t*.33);
            mesh.quad(-w,a,u*length,w,a+.13,u*length,w,bh+.13,v*length,-w,bh,v*length,NIGHT,.91);
            mesh.quad(-.07,a+.06,u*length,.07,a+.12,u*length,.07,bh+.12,v*length,-.07,bh+.06,v*length,ICE,.82*phase);
        }
        for(int side:new int[]{-1,1}) {
            mesh.tri(0,.27+d.y,length,side*.64,.78+d.y,length,0,1.46+d.y,length,GOLD,.74,phase,.83);
            mesh.tri(0,.42+d.y,length-.04,side*.38,.78+d.y,length-.04,0,1.24+d.y,length-.04,INK,.95,.99,.95);
        }
    }
    private static void claw(Mesh mesh,double time,double depth,double width,double height,double seed) {
        double fade=1-smooth(6,25,time), walk=smooth(0,10,time);
        if(fade<.002)return;
        for(int i=0;i<20;i++) {
            double u=i/20.,v=(i+1)/20.;
            Vec3 a=clawPoint(u,depth,width,height,walk,seed);
            Vec3 b=clawPoint(v,depth,width,height,walk,seed);
            double aw=width*.52*Math.sin(Math.PI*u),bw=width*.52*Math.sin(Math.PI*v);
            mesh.quad(a.x-aw,a.y,a.z,a.x+aw,a.y+.08,a.z,b.x+bw,b.y+.08,b.z,b.x-bw,b.y,b.z,
                    INK,.76*fade,.70*fade);
            mesh.quad(a.x-aw,a.y+.061,a.z,a.x-aw+.08,a.y+.065,a.z,
                    b.x-bw+.08,b.y+.065,b.z,b.x-bw,b.y+.061,b.z,LILAC,.77*fade,.4*fade);
        }
    }
    private static Vec3 clawPoint(double u,double depth,double w,double h,double shift,double seed) {
        return new Vec3(Math.sin(u*5+seed)*w*(.2+.8*u),.09+h*Math.sin(u*Math.PI)*(.5+.5*shift),
                depth*(.20*shift+u*(.38+.43*shift)));
    }
    private static void fan(Mesh m,double y,double x,double z,double r,double low,double high,int n,int rgb,double a,double edge) {
        for(int k=0;k<n;k++) {
            double q=low+(high-low)*k/n,w=low+(high-low)*(k+1)/n;
            m.tri(x,y,z,x+Math.sin(q)*r,y,z+Math.cos(q)*r,x+Math.sin(w)*r,y,z+Math.cos(w)*r,rgb,a,edge,edge);
        }
    }
    private static void arc(Mesh m,double y,double x,double z,double r,double low,double high,int n,double w,int rgb,double a) {
        for(int k=0;k<n;k++) {
            double q=low+(high-low)*k/n,t=low+(high-low)*(k+1)/n;
            double s=Math.sin(q),c=Math.cos(q),v=Math.sin(t),h=Math.cos(t);
            m.quad(x+s*(r-w),y,z+c*(r-w),x+s*r,y,z+c*r,x+v*r,y,z+h*r,x+v*(r-w),y,z+h*(r-w),rgb,a);
        }
    }
    private static void line(Mesh m,double x,double y,double z,double xx,double yy,double zz,double w,int rgb,double a) {
        double l=Math.max(.001,Math.hypot(xx-x,zz-z)),nx=(zz-z)*w/l,nz=(x-xx)*w/l;
        m.quad(x+nx,y,z+nz,x-nx,y,z-nz,xx-nx,yy,zz-nz,xx+nx,yy,zz+nz,rgb,a);
    }
    private static double smooth(double a,double b,double v) {
        double u=Math.clamp((v-a)/(b-a),0,1);return u*u*(3-2*u);
    }
    private static double fract(double d) {return d-Math.floor(d);}
    record Mesh(BufferBuilder b,Vec3 at,double yaw,int ignored) {
        Vec3 point(double x,double y,double z) {
            return at.add(x*Math.cos(yaw)-z*Math.sin(yaw),y,x*Math.sin(yaw)+z*Math.cos(yaw));
        }
        void v(double x,double y,double z,int rgb,double a) {
            double c=Math.cos(yaw),s=Math.sin(yaw);
            b.addVertex((float)(at.x+x*c-z*s),(float)(at.y+y),(float)(at.z+x*s+z*c))
                    .setUv((float)(x*.093+z*.061),(float)(z*.068+y*.24))
                    .setColor(rgb>>16&255,rgb>>8&255,rgb&255,(int)(Math.clamp(a,0,1)*255));
        }
        void stroke(int cell,int rgb,double a,
                    double x,double y,double z,double xx,double yy,double zz,
                    double xxx,double yyy,double zzz,double xxxx,double yyyy,double zzzz) {
            strokeVertex(cell,0,0,x,y,z,rgb,a); strokeVertex(cell,0,1,xx,yy,zz,rgb,a);
            strokeVertex(cell,1,1,xxx,yyy,zzz,rgb,a);
            strokeVertex(cell,0,0,x,y,z,rgb,a); strokeVertex(cell,1,1,xxx,yyy,zzz,rgb,a);
            strokeVertex(cell,1,0,xxxx,yyyy,zzzz,rgb,a);
        }
        void formFace(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int rgb,double alpha) {
            influxVertex(a,0,3,rgb,alpha); influxVertex(b,0,3,rgb,alpha); influxVertex(c,0,3,rgb,alpha);
            influxVertex(a,0,3,rgb,alpha); influxVertex(c,0,3,rgb,alpha); influxVertex(d,0,3,rgb,alpha);
        }
        void influxSheet(int color,double alpha,double u,double v,double layer,
                         Vec3 p,Vec3 q,Vec3 r,Vec3 s) {
            influxVertex(p,u,layer,color,alpha); influxVertex(q,v,layer,color,alpha);
            influxVertex(r,v,layer+.075,color,alpha);
            influxVertex(p,u,layer,color,alpha); influxVertex(r,v,layer+.075,color,alpha);
            influxVertex(s,u,layer+.075,color,alpha);
        }
        private void influxVertex(Vec3 v,double along,double around,int color,double a) {
            Vec3 p=point(v.x,v.y,v.z);
            b.addVertex((float)p.x,(float)p.y,(float)p.z).setUv((float)along,112+(float)around)
                    .setColor(color>>16&255,color>>8&255,color&255,(int)(Math.clamp(a,0,1)*255));
        }
        void strokeSection(int cell,int color,double a,double u,double v,Vec3 p,Vec3 q,Vec3 r,Vec3 s) {
            strokeVertex(cell,u,0,p.x,p.y,p.z,color,a); strokeVertex(cell,u,1,q.x,q.y,q.z,color,a);
            strokeVertex(cell,v,1,r.x,r.y,r.z,color,a); strokeVertex(cell,u,0,p.x,p.y,p.z,color,a);
            strokeVertex(cell,v,1,r.x,r.y,r.z,color,a); strokeVertex(cell,v,0,s.x,s.y,s.z,color,a);
        }
        void strokeVertex(int cell,double u,int v,double x,double y,double z,int rgb,double a) {
            Vec3 p=point(x,y,z);
            b.addVertex((float)p.x,(float)p.y,(float)p.z).setUv((float)u,64+cell*2+v)
                    .setColor(rgb>>16&255,rgb>>8&255,rgb&255,(int)(Math.clamp(a,0,1)*255));
        }
        void tri(double x,double y,double z,double xx,double yy,double zz,double xxx,double yyy,double zzz,
                 int rgb,double a,double b,double c) {
            v(x,y,z,rgb,a);v(xx,yy,zz,rgb,b);v(xxx,yyy,zzz,rgb,c);
        }
        void quad(double x,double y,double z,double xx,double yy,double zz,double xxx,double yyy,double zzz,
                  double xxxx,double yyyy,double zzzz,int rgb,double a) {
            quad(x,y,z,xx,yy,zz,xxx,yyy,zzz,xxxx,yyyy,zzzz,rgb,a,a);
        }
        void quad(double x,double y,double z,double xx,double yy,double zz,double xxx,double yyy,double zzz,
                  double xxxx,double yyyy,double zzzz,int rgb,double a,double c) {
            tri(x,y,z,xx,yy,zz,xxx,yyy,zzz,rgb,a,a,c);
            tri(x,y,z,xxx,yyy,zzz,xxxx,yyyy,zzzz,rgb,a,c,c);
        }
    }
    private BlackFoxShadowVisual() { }
}
