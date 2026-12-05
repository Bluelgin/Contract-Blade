package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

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
import org.joml.Matrix4f;

/** World-anchored ink, one depth-tested batch per encounter. No fake collisions or screen matte. */
@EventBusSubscriber(modid="maid_weapon",value=Dist.CLIENT)
public final class BlackFoxShadowVisual {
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

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || material==null) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || !mc.level.dimension().equals(BlackFoxReturnPoint.ARENA)) return;
        var eye=event.getCamera().getPosition();
        var nearby=mc.level.getEntitiesOfClass(BlackFoxBossEntity.class,new AABB(eye,eye).inflate(82,32,82),
                fox->fox.shadowMode() && FoxChallengeArena.contains(fox.shadowArena(),eye.x,fox.shadowArena().getY()+1,eye.z)
                        && eye.y>=fox.shadowArena().getY()-4 && eye.y<=fox.shadowArena().getY()+28);
        if(nearby.isEmpty()) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var viewProj=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        nearLens(nearby,eye,viewProj,partial);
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
            material.safeGetUniform("Clock").set((mc.level.getGameTime()%2600+partial)*.05f);
            for(var fox:nearby) {
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                draw(fox,partial,eye,b);
                var batch=b.build();
                if(batch!=null) BufferUploader.drawWithShader(batch);
            }
        } finally {
            RenderSystem.depthMask(true); RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend();
            if(previous!=null) RenderSystem.setShader(()->previous);
        }
    }
    private static void nearLens(java.util.List<BlackFoxBossEntity> nearby,Vec3 eye,Matrix4f viewProj,float partial) {
        for(var fox:nearby) {
            if(fox.shadowPattern()!=MAW) continue;
            float age=fox.shadowAge(partial)-MAW.impact;
            if(age<0 || age>=14) continue;
            double yaw=fox.shadowYaw();
            double ahead=9+8*(1-smooth(0,14,age));
            BlackFoxShadowLens.draw(viewProj,fox.shadowCenter().add(-Math.sin(yaw)*ahead,0,Math.cos(yaw)*ahead).subtract(eye),yaw,age);
            break;
        }
    }
    private static void draw(BlackFoxBossEntity fox,float partial,Vec3 eye,BufferBuilder b) {
        var p=fox.shadowPattern();
        float t=fox.shadowAge(partial);
        Vec3 actual=fox.getPosition(partial);
        // Gentle cold halo under her feet, leaving the floor readable.
        Mesh body=new Mesh(b,actual.subtract(eye),Math.toRadians(fox.yBodyRot),0);
        fan(body,.025,0,0,1.7,-Math.PI,Math.PI,24,PLUM,.23,0);
        if(p==RELEASE) {
            double k=1-smooth(15,69,t);
            if(k>.002) tails(body,t,k,true);
            return;
        }
        if (p==TETHER) {
            tails(body,t,.48,true);
            var tether=fox.level().getEntitiesOfClass(BlackFoxCoreEntity.class,fox.getBoundingBox().inflate(5),
                    core->core.shadowTether()&&core.ownerId()==fox.getId()).stream().findFirst();
            if(tether.isPresent()) drawTether(b,eye,actual,tether.get().position(),t);
            return;
        }
        double pulse=p==MAW?.22+.78*smooth(2,32,t):p==UNBOUND?.54+.46*smooth(0,36,t):
                p.attacks()? .19+.46*smooth(0,p.impact,t):.19;
        if(p.attacks() && t>p.impact) pulse*=1-.75*smooth(p.impact,p.length,t);
        tails(body,t,pulse,fox.shadowUnbound());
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
        } else {
            double build=smooth(2,24,t), veil=1-smooth(14,43,after);
            double far=Math.min(ARENA_EDGE,MAW_SEAM+ARENA_EDGE*smooth(10,36,t));
            map.quad(-ARENA_EDGE,.041,MAW_SEAM, ARENA_EDGE,.041,MAW_SEAM,
                      ARENA_EDGE,.041,far, -ARENA_EDGE,.041,far,PLUM,.34*build*veil,.22*build*veil);
            line(map,-ARENA_EDGE,.067,MAW_SEAM,ARENA_EDGE,.067,MAW_SEAM,.145,ICE,.92*build*veil);
            for(int s:new int[]{-1,1}) line(map,s*ARENA_EDGE,.06,MAW_SEAM,s*ARENA_EDGE,.06,far,.12,LILAC,.65*build*veil);
            line(map,-ARENA_EDGE,.06,far,ARENA_EDGE,.06,far,.085,LILAC,.55*build*veil);
            // A moving saffron fault travels away from the safe edge, then everything goes still.
            for(int i=0;i<11;i++) {
                double x=-22+i*4.4;
                double z=MAW_SEAM+Math.max(0,far-MAW_SEAM)*(.25+.67*fract(Math.sin(i*132.7)*6129));
                line(map,x,.071,MAW_SEAM,x+Math.sin(i*9)*2,.071,z,.09,VIOLET,.5*build*veil);
            }
            if(after>=-12 && after<=40) jaws(map,after,t);
        }
    }
    private static void jaws(Mesh mesh,double time,double clock) {
        // A short held slit followed by a discontinuous pose change, then a slower draw-back.
        double pose=time<0 ? .10+.13*smooth(-12,-4,time) : .99-.72*smooth(2,27,time);
        double visible=time<0 ? .68*smooth(-12,-4,time) : (1-smooth(14,39,time));
        if(visible<.001)return;
        int n=52;
        for(int j=0;j<n;j++) {
            double u=j*2.0/n-1,v=(j+1)*2.0/n-1;
            double x=u*22.1,w=v*22.1;
            double h0=jawHeight(u,pose),h1=jawHeight(v,pose);
            double z0=jawDepth(u,time),z1=jawDepth(v,time);
            double y0=.19+.22*Math.cos(u*10.0),y1=.19+.22*Math.cos(v*10.0);
            mesh.quad(x,y0,z0,w,y1,z1,w,h1,z1+1.45,x,h0,z0+1.45,INK,.84*visible,.33*visible);
            mesh.quad(x,h0-.19,z0+1.39,w,h1-.19,z1+1.39,w,h1,z1+1.46,x,h0,z0+1.46,
                    time<0 ? VIOLET : LILAC,.94*visible);
            // Teeth reach toward the floor in the danger half, away from the safe seam.
            if(j%2==0 && time>=0) {
                double tip= .7+2.7*Math.pow(1-Math.abs(u),.43);
                mesh.tri(x,h0,z0+.2,w,h1,z1+.2,(x+w)*.5,Math.max(.2,(h0+h1)*.5-tip*pose),(z0+z1)*.5-1.2,
                        NIGHT,.98*visible,.98*visible,.64*visible);
                mesh.tri(x,h0-.09,z0+.1,w,h1-.09,z1+.1,(x+w)*.5+.14,
                        Math.max(.2,(h0+h1)*.5-tip*pose),(z0+z1)*.5-1.25,LILAC,
                        .52*visible,.15*visible,.76*visible);
            }
            if(time>=0) {
                double smoke=Math.sin(j*.71+clock*.34)*.6+.7;
                mesh.quad(x,h0-.17,z0+1.7,w,h1-.17,z1+1.7,w,h1+smoke+1,z1+2.8,x,h0+smoke+1,z0+2.8,
                        VIOLET,.39*visible,0);
            }
        }
        if(time>=0) for(int side:new int[]{-1,1}) {
            double cx=side*6.7,y=jawHeight(side*.3,pose)*.63,z=jawDepth(side*.3,time)-.15;
            mesh.tri(cx-2.1,y+.36,z,cx+2.1,y+side*.25,z,cx+side*.3,y-.33,z-.35,GOLD,
                    .15*visible,.21*visible,.91*visible);
            mesh.tri(cx-.35,y+.38,z,cx+.40,y+.33,z,cx,y-.32,z-.38,ICE,.75*visible,.75*visible,visible);
        }
        // Jagged ears and two layered flows of smoke rise above the edge, not the player's feet.
        if(time>=0 && time<33) for(int side:new int[]{-1,1}) {
            double x=side*13.8,h=jawHeight(side*.62,pose),z=jawDepth(side*.62,time);
            mesh.tri(x-2.7,h-.22,z+1,x+2.7,h-.22,z+1,x+side*1.35,h+3.8*pose,z+2.4,INK,visible,visible,.94*visible);
            mesh.tri(x-2.7,h-.22,z+.99,x+side*1.35,h+3.8*pose,z+2.39,x+side*1.35-.45,h+2.88*pose,z+2.05,
                    VIOLET,0,.75*visible,.5*visible);
        }
        if(time>=0 && time<30) for(int q=0;q<11;q++) {
            double x=(q-5)*4.15;
            claw(new Mesh(mesh.b,mesh.point(x,0,MAW_SEAM+.3),mesh.yaw,0),time,12+2.9*Math.cos(q),2.5,1.4,q*.32);
        }
    }
    private static double jawDepth(double u,double time) {
        return 2.3+5.3*(1-u*u)+2.0*Math.sin(u*3.14)*Math.sin(Math.max(0,time)*.13)
                +9.5*(1-smooth(0,11,time));
    }
    private static double jawHeight(double u,double pose) {
        return .3+(5.5+4.4*Math.pow(1-Math.abs(u),.63)+.35*Math.sin(u*31))*pose;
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
    private record Mesh(BufferBuilder b,Vec3 at,double yaw,int ignored) {
        Vec3 point(double x,double y,double z) {
            return at.add(x*Math.cos(yaw)-z*Math.sin(yaw),y,x*Math.sin(yaw)+z*Math.cos(yaw));
        }
        void v(double x,double y,double z,int rgb,double a) {
            double c=Math.cos(yaw),s=Math.sin(yaw);
            b.addVertex((float)(at.x+x*c-z*s),(float)(at.y+y),(float)(at.z+x*s+z*c))
                    .setUv((float)(x*.093+z*.061),(float)(z*.068+y*.24))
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
