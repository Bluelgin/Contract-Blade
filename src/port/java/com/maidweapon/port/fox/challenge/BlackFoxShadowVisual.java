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
        var fox=nearby.getFirst();
        var stage=fox.shadowPattern(); float age=fox.shadowAge(partial);
        float beat=stage==MAW ? age-MAW.impact : stage==FOLD ? age-FOLD.impact : -1;
        double yaw=fox.shadowYaw();
        double ahead=stage==MAW ? 7+10*(1-smooth(0,19,beat)) : 8;
        var plane=fox.shadowCenter().add(-Math.sin(yaw)*ahead,0,Math.cos(yaw)*ahead).subtract(eye);
        var local=eye.subtract(Vec3.atBottomCenterOf(fox.shadowArena()).add(0,1,0));
        float fog=stage==MAW ? (float)(.67+.5*smooth(2,40,age)*(1-smooth(60,100,age))) :
            stage==UNBOUND ? (float)(.53+.61*smooth(4,45,age)) :
            stage==RELEASE ? (float)(.58-.41*smooth(4,80,age)) : fox.shadowUnbound()?.74f:.47f;
        long basin=cell(fox.shadowArena().getX(),fox.shadowArena().getZ());
        long impulse=cast(basin,fox.shadowStartedAt());
        BlackFoxShadowLens.draw(viewProj,plane,yaw,beat,local,fog,(mc.level.getGameTime()%4800+partial)/20f,basin,impulse);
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
            for(var visible:nearby) {
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                draw(visible,partial,eye,b);
                var batch=b.build();
                if(batch!=null) BufferUploader.drawWithShader(batch);
            }
        } finally {
            RenderSystem.depthMask(true); RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend();
            if(previous!=null) RenderSystem.setShader(()->previous);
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
        Mesh ruins=new Mesh(b,Vec3.atBottomCenterOf(fox.shadowArena()).add(0,1,0).subtract(eye),0,0);
        long basin=cell(fox.shadowArena().getX(),fox.shadowArena().getZ());
        long scatter=cast(basin,fox.shadowStartedAt());
        skyline(ruins,(fox.level().getGameTime()%2600+partial),p,t,fox.shadowUnbound(),basin);
        if(p==UNBOUND) for(int k=0;k<6;k++) {
            double angle=k*Math.PI/3;
            Mesh inrush=new Mesh(b,ruins.point(Math.sin(angle)*(14-9*smooth(5,47,t)),0,
                    Math.cos(angle)*(14-9*smooth(5,47,t))),angle,0);
            mist(inrush,0,.44,0,2.6,9,t+k*4,.34*smooth(4,19,t)*(1-smooth(37,58,t)));
        }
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
            strip(map,0,HUNT_HALF,.55,HUNT_LENGTH,in*out,ICE);
            double progress=after<0 ?.12*smooth(12,33,t):(.12+.88*smooth(0,10,after));
            double x=0, z=2+progress*(HUNT_LENGTH-3);
            double shown=(.43+.57*smooth(26,35,t))*out;
            hunter(map,z,shown,after,t);
            for (int q=-1;q<=1;q++)
                mist(map,q*1.27,.28,z-2.5,1.6,5.2,t+q*13,.38*shown);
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
            // A moving saffron fault travels away from the safe edge, then everything goes still.
            for(int i=0;i<11;i++) {
                double x=-22+i*4.4;
                double z=MAW_SEAM+Math.max(0,far-MAW_SEAM)*(.25+.67*fract(Math.sin(i*132.7)*6129));
                line(map,x,.071,MAW_SEAM,x+Math.sin(i*9)*2,.071,z,.09,VIOLET,.5*build*veil);
            }
            for(int i=-4;i<=4;i++)
                mist(map,i*5.3+7*(grain(scatter,21+i)-.5),.19+grain(scatter,10+i)*.7,
                        4+grain(scatter,33+i)*18,3+grain(scatter,91+i)*6,12,t+i*12,
                        .36*build*veil*(.45+.55*smooth(24,55,t)));
            if(after>=-12 && after<=45) {
                jaws(map,after,t,scatter);
                for(int i=0;i<10;i++) {
                    double localBeat=after-2-grain(scatter,104+i)*14;
                    if(localBeat<0) continue;
                    double h=(.22+grain(scatter,130+i)*2.9)*Math.sin(smooth(0,30,localBeat)*Math.PI*.87);
                    double x=(grain(scatter,141+i)-.5)*39;
                    mist(map,x,h+.7,5+(8+9*grain(scatter,198+i))*smooth(0,21,localBeat),
                            3.2+5.7*grain(scatter,220+i),4+8*grain(scatter,243+i),t+9*i,
                            .55*smooth(0,6,localBeat)*(1-smooth(8,36,localBeat)));
                }
            }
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
    /** Low running fox profile; it never chases a marked player after the lane is drawn. */
    private static void hunter(Mesh m,double z,double op,double after,float t) {
        double bend=Math.sin(t*.67)*.22;
        for(int side:new int[]{-1,1}) {
            m.tri(0,.43,z+2.15,side*2.4,1.4,z-.56,side*1.28,3.05+bend,z-.2,INK,op,op,.93*op);
            m.tri(side*1.13,2.07,z-.2,side*1.94,3.76+bend,z-1.08,side*2.38,1.59,z-.48,NIGHT,op,.97*op,.83*op);
            m.tri(side*.53,1.13,z+1.43,side*1.7,1.62,z+.31,side*.87,1.57,z+.96,ICE,.78*op,op,.82*op);
            m.tri(0,.42,z+2.18,side*1.69,.63,z-.26,side*2.3,.97,z-5.3,PLUM,.69*op,.46*op,0);
        }
    }
    private static void skyline(Mesh m,float t,BlackFoxShadowPattern p,float age,boolean unbound,long seed) {
        double open=unbound ? p==UNBOUND ? smooth(17,56,age):1 : .18;
        for(int k=0;k<4;k++) {
            double rootX=-33+k*19+(grain(seed,81+k)-.5)*23;
            double rootZ=31+grain(seed,95+k)*13;
            double rootY=11+grain(seed,119+k)*13;
            double span=13+grain(seed,157+k)*24;
            double ahead=(grain(seed,164+k)-.5)*16;
            double intensity=.18*open*(.53+grain(seed,k+173)*.7);
            // Offset rifts, irregular lengths and cut-out highlights, rather than one sine at the skyline.
            for(int i=0;i<24;i++) {
                double u=i/24.,v=(i+1)/24.;
                double x=rootX+u*span,xx=rootX+v*span;
                double y=rootY+6*tide(seed+17*k,u*3.75+t*.005)-u*3;
                double yy=rootY+6*tide(seed+17*k,v*3.75+t*.005)-v*3;
                double z=rootZ+u*ahead,zz=rootZ+v*ahead;
                double op=intensity*Math.sin(u*Math.PI)*(.38+tide(seed+211*k,u*8.4)*.82);
                m.quad(x,y,z,xx,yy,zz,xx,yy+2.7,zz+.8,x,y+2.7,z+.8,PLUM,op,0);
                if(tide(seed+99*k,u*6.3)>.52) m.quad(x,y-.08,z,xx,yy-.08,zz,xx,yy+.06,zz,x,y+.06,z,LILAC,op*1.5);
            }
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
    private static void jaws(Mesh mesh,double time,double clock,long seed) {
        double held=.08+.14*smooth(-12,-4,time);
        double visible=time<0 ? .62*smooth(-12,-4,time) : (1-smooth(15,41,time));
        if(visible<.001)return;
        int n=58;
        for(int j=0;j<n;j++) {
            double u=j*2.0/n-1,v=(j+1)*2.0/n-1;
            double x=u*22.1,w=v*22.1;
            double h0=jawHeight(u,time,held,seed),h1=jawHeight(v,time,held,seed);
            double z0=jawDepth(u,time,seed),z1=jawDepth(v,time,seed);
            double y0=.23+.36*tide(seed+92,u*5.3),y1=.23+.36*tide(seed+92,v*5.3);
            mesh.quad(x,y0,z0,w,y1,z1,w,h1,z1+1.45,x,h0,z0+1.45,INK,.77*visible,.49*visible);
            double flare=tide(seed+312,u*6.2+time*.045);
            double lip=.11+.48*flare*flare;
            if(flare>.35) mesh.quad(x,h0-lip,z0+1.38,w,h1-lip,z1+1.38,w,h1,z1+1.46,x,h0,z0+1.46,
                    time<0 || flare<.57 ? VIOLET : LILAC,(.27+.68*flare)*visible,.63*visible);
            if(time>=0) {
                double branch=1.2+3.2*tide(seed+76,u*4.6+clock*.019);
                mesh.quad(x,h0-.18,z0+1.45,w,h1-.18,z1+1.45,
                        w,h1+branch,z1+4.8,x,h0+branch,z0+4.8,PLUM,.63*visible,0);
                if(grain(seed,901+j)>.91) {
                    double chunk=.13+.35*grain(seed,422+j);
                    double vy=h0+.47+Math.sin(j*.79+clock*.32)*2.2, vx=x+Math.sin(clock*.4+j)*.65;
                    mesh.tri(vx-chunk,vy-chunk,z0+2.1,vx+chunk,vy,z0+3,
                            vx,vy+chunk*1.55,z0+2.6,LILAC,.03*visible,.44*visible,.06*visible);
                }
            }
        }
        if(time<0)return;
        // Long and short ink claws are hand-grouped around empty spaces, rather than a fence of triangles.
        double[] lobes={-19,-14.7,-12.1,-5.7,-3.9,2.7,8.1,11.2,17.6,20.1};
        for(int k=0;k<lobes.length;k++) {
            double x=lobes[k]+1.65*(grain(seed,911+k)-.5),u=x/22.1;
            double lag=grain(seed,781+k)*8.5;
            if(time<lag) continue;
            double rise=smooth(lag,lag+4,time);
            double height=jawHeight(u,time,held,seed);
            double z=jawDepth(u,time,seed)+.95;
            double width=.44+1.36*grain(seed,109+k), curl=(grain(seed,349+k)-.5)*3.4;
            double drop=(1.1+grain(seed,466+k)*5.2)*rise*(1-smooth(15,34,time));
            for(int i=0;i<9;i++) {
                double t=i/9.0,next=(i+1)/9.0;
                double w=width*(1-t*t),end=width*(1-next*next);
                double cx=x+t*t*curl,xx=x+next*next*curl;
                double y=Math.max(.25,height-drop*t),yy=Math.max(.25,height-drop*next);
                double zz=z-1.27*t*t,zn=z-1.27*next*next;
                double a=visible*(.94-.51*t);
                mesh.quad(cx-w,y,zz,cx+w,y,zz,xx+end,yy,zn,xx-end,yy,zn,NIGHT,a,.92*a);
                if(grain(seed,217+k)>.3)mesh.quad(cx-w,y,zz-.025,cx-w+.26*w,y,zz-.025,
                        xx-end+.26*end,yy,zn-.025,xx-end,yy,zn-.025,VIOLET,a*.73,a*.30);
            }
        }
        for(int side:new int[]{-1,1}) {
            double u=side*.32, cx=side*(6.7+.65*grain(seed,499+side));
            double y=jawHeight(u,time,held,seed)*.64,z=jawDepth(u,time,seed)-.18;
            double intensity=visible*smooth(side<0 ? 1:4,side<0 ? 7:10,time);
            mesh.tri(cx-2.1,y+.36,z,cx+2.1,y+side*.25,z,cx+side*.3,y-.33,z-.35,GOLD,
                    .10*intensity,.17*intensity,.91*intensity);
            mesh.tri(cx-.35,y+.38,z,cx+.40,y+.33,z,cx,y-.32,z-.38,ICE,.7*intensity,.7*intensity,intensity);
        }
        for(int k=0;k<6;k++) {
            double delay=grain(seed,702+k)*10;
            double x=(grain(seed,684+k)-.5)*40;
            if(time>=delay && time<31)
                claw(new Mesh(mesh.b,mesh.point(x,0,MAW_SEAM+.3),mesh.yaw,0),time-delay,
                        7+12*grain(seed,677+k),1.5+1.9*grain(seed,63+k),2.4,grain(seed,237+k)*4);
        }
    }
    private static double jawDepth(double u,double time,long seed) {
        return 2.3+5.3*(1-u*u)+4.7*(tide(seed+74,u*3.8+time*.033)-.5)
                +9.5*(1-smooth(0,11,time));
    }
    private static double jawHeight(double u,double time,double held,long seed) {
        double lag=tide(seed+144,u*3.0)*6.0;
        double rise=time<0 ? held : (.23+.77*smooth(lag,lag+4.4,time))*(1-.68*smooth(5+lag,27+lag,time));
        return .29+(4.7+4.55*Math.pow(1-Math.abs(u),.68)+2.55*(tide(seed,u*4.9)-.42))*rise;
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
