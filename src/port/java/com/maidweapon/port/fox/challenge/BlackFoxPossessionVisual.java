package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** Authored silhouettes and directional lightning, all outside the damage and collision paths. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x221035, VIOLET=0x9362ee, COLD=0xd9c9ff, RUST=0xffc8a3;

    static void transition(BlackFoxShadowVisual.Mesh m,float time,long seed) {
        var p=BlackFoxPossessionBeat.at(time);
        if(p.admit()>.005)
            for(int i=0;i<5;i++) {
                double angle=(.66+i*.41)*Math.PI+grain(seed,27+i)*.39;
                double r=2.7+7.0*grain(seed,30+i)*(1-p.admit()*.29);
                var remote=v(Math.cos(angle)*r,.48+2.7*grain(seed,54+i),Math.sin(angle)*r);
                var inside=v((i-2)*.19,1.41+.18*(i%2),-.21);
                stream(m,remote,inside,1,p.admit()*(.66+.30*grain(seed,61+i)),time,seed,i);
            }
        if(p.reject()>.005) {
            double kick=smooth(43,54,time);
            for(int i=0;i<6;i++) {
                // The player's left is torn open; the flare remains clear on the opposite shoulder.
                double z=(i-2)*1.11+1.4*(grain(seed,73+i)-.5);
                var wrist=v(-.61,1.37+.20*(i%3),.36);
                var end=v(-2.6-(6.7+7.1*grain(seed,78+i))*kick,.4+3.1*grain(seed,87+i),z*(.55+.88*kick));
                stream(m,wrist,end,1.56,p.reject(),time,seed,11+i);
                if(i<3) arc(m,wrist,end,p.reject()*.82,time,seed,13+i,i==0?RUST:COLD);
            }
        }
        if(p.forced()>.005) {
            double turn=smooth(66,85,time);
            for(int i=0;i<7;i++) {
                double a=(i*.62+.08*grain(seed,102+i))*Math.PI*2;
                double r=(6.8+9.7*grain(seed,119+i))*(1-.56*turn);
                Vec3 remote=v(Math.cos(a)*r, .34+5.4*grain(seed,141+i),Math.sin(a)*r);
                Vec3 latch=v((i-3)*.15,1.39+.19*(i%3),-.41+.18*(i%2));
                stream(m,remote,latch,1.6,p.forced()*(.61+.39*grain(seed,167+i)),time,seed,28+i);
                if(i!=5) {
                    // Leakage is outbound after the contact, unlike the sweeping inbound ink.
                    var ground=v(remote.x*.79,.11,remote.z*.75);
                    float spark=(1-smooth(67+i*.33f,78+i*.9f,time))*p.forced();
                    arc(m,latch,ground,spark*(.74+.23*grain(seed,191+i)),time,seed,50+i,i==1?RUST:COLD);
                }
            }
        }
        echo(m,time,p.charge(),seed);
    }

    static void echo(BlackFoxShadowVisual.Mesh m,double time,double power,long seed) {
        if(power<.01)return;
        double beat=time-(Math.floor(time/29)*29);
        double flick=smooth(6,8,(float)beat)*(1-smooth(8.4f,12,(float)beat))*power;
        double flick2=smooth(17,19,(float)beat)*(1-smooth(19.3f,24,(float)beat))*power;
        if(flick>.008) arc(m,v(.22,1.52,-.27),v(1.67,.35,-2.01),flick*.7,time,seed,11,COLD);
        if(flick2>.008) arc(m,v(-.31,1.48,-.27),v(-1.63,.15,1.47),flick2*.51,time,seed,19,VIOLET);
        m.stroke(2,VIOLET,.26*power,-.46,.59,-.86,-1.69,.45,-.34,
                -2.37,1.09,-3.37,-1.73,1.67,-3.02);
    }

    static void collapse(BlackFoxShadowVisual.Mesh m,BlackFoxCollapseBeat b,long seed) {
        if(b.cut()+b.wake()<.002)return;
        double pulse=b.cut(),wake=b.wake();
        int count=12;
        for(int i=0;i<count;i++) {
            double x=-22.6+i*4.03+(grain(seed,51+i)-.50)*2.9;
            double span=2+3.2*grain(seed,71+i), high=2.2+6.4*grain(seed,91+i);
            double flash=pulse*(.37+.63*grain(seed,107+i));
            double z=.69+1.95*grain(seed,137+i)*(1+pulse);
            double top=high*(.54+.30*pulse+.53*wake);
            double side=(grain(seed,98+i)-.5)*3.5;
            // A broken vertical cross-section rises behind the tell, never a travelling object.
            m.stroke(1,INK,.75*flash+.34*wake,x-span,.22,z,x+span*.66,.18,z+2.5,
                    x+side+span*.68,top,z+2.9,x+side-span*.41,top*.82,z+.12);
            m.stroke(0,i%4==1?RUST:COLD,.75*flash+.33*wake,x-span*.6,.31,z,
                    x+span*.14,.55,z+.9,x+side+.72,top,z+1.1,x+side-.93,top*.8,z-.03);
            if(i%3==1 && flash>.05) arc(m,v(x,.48,z),v(x+side,top,z+4),flash*.72,b.age(),seed,i+47,COLD);
        }
    }

    private static void stream(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,double w,double op,double t,long seed,int i) {
        Vec3 n=b.subtract(a).normalize();
        Vec3 side=n.cross(v(0,1,0)).normalize();
        if(side.lengthSqr()<.01)side=v(1,0,0);
        double ripple=Math.sin(i*2.4+t*.18);
        Vec3 bend=a.lerp(b,.51).add(side.scale((.42+.86*grain(seed,i+332))*ripple))
                .add(0,.46+.4*grain(seed,i+340),0);
        brush(m,a,bend,b,side,w,INK,op*.86,1);
        brush(m,a.add(0,.16,0),bend.add(0,.31,0),b.add(0,.09,0),
                side,w*.78,VIOLET,op*.70,0);
        Vec3 vertical=n.cross(side).normalize();
        brush(m,a,bend.add(vertical.scale(.26)),b,vertical,w*.66,INK,op*.64,1);
    }
    private static void brush(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,Vec3 c,Vec3 n,double w,
                              int color,double opacity,int cell) {
        // Curved centerline sampled into a continuous strip so the mirrored sheets feel like pulled ink.
        for(int i=0;i<6;i++) {
            double u=i/6.,v=(i+1)/6.;
            Vec3 p=point(a,b,c,u),q=point(a,b,c,v);
            double wa=w*(.26+.64*Math.sin(Math.PI*u))*(1-.68*u);
            double wb=w*(.26+.64*Math.sin(Math.PI*v))*(1-.68*v);
            m.strokeSection(cell,color,opacity,u,v,p.subtract(n.scale(wa)),p.add(n.scale(wa)),
                    q.add(n.scale(wb)),q.subtract(n.scale(wb)));
        }
    }
    private static Vec3 point(Vec3 a,Vec3 b,Vec3 c,double t) {
        double q=1-t;return a.scale(q*q).add(b.scale(2*q*t)).add(c.scale(t*t));
    }
    private static void arc(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,double power,double t,long seed,int id,int color) {
        if(power<.012)return;
        long frame=seed^(long)Math.floor(t*.66)*0x9e3779b97f4a7c15L;
        Vec3 axis=b.subtract(a),base=axis.normalize(),side=base.cross(v(.15,1,.21)).normalize();
        if(side.lengthSqr()<.01)side=v(0,0,1);
        Vec3 up=base.cross(side).normalize();
        int pieces=8;
        Vec3 prev=a;
        for(int i=1;i<=pieces;i++){
            double u=i/(double)pieces;
            double shiver=axis.length()*.115*Math.sin(Math.PI*u);
            Vec3 next=a.lerp(b,u).add(side.scale(shiver*(2*grain(frame,id*19+i)-1)))
                    .add(up.scale(shiver*(2*grain(frame,id*21+i+201)-1)));
            wire(m,prev,next,.096,VIOLET,.28*power);
            wire(m,prev,next,.034,color,.95*power*(1-.34*u));
            if(i==3 || i==5){
                Vec3 fork=next.add(base.scale(.65)).add(side.scale(.9*(2*grain(frame,id*32+i)-1)))
                        .add(up.scale(.31+.65*grain(frame,id+i+551)));
                wire(m,next,fork,.027,color,power*.48);
            }
            prev=next;
        }
    }
    private static void wire(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,double w,int color,double power) {
        var axis=b.subtract(a).normalize();
        for(Vec3 up:new Vec3[]{v(0,1,0),v(1,0,0)}){
            var n=axis.cross(up).normalize().scale(w);
            Vec3 l=a.subtract(n),r=a.add(n),s=b.add(n),t=b.subtract(n);
            m.quad(l.x,l.y,l.z,r.x,r.y,r.z,s.x,s.y,s.z,t.x,t.y,t.z,color,power);
        }
    }
    private static Vec3 v(double x,double y,double z) {return new Vec3(x,y,z);}
    private BlackFoxPossessionVisual() { }
}
