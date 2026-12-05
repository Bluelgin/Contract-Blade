package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** The void has weight and slow ragged edges. No lightning geometry or separate body. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x100c1d, SOOT=0x1c1329, DUSK=0x493052, SHEEN=0xa16eab;
    private static final double TAU=Math.PI*2;
    private static final double SOURCE_X=-1.5, SOURCE_Z=.25;

    static void transition(BlackFoxShadowVisual.Mesh m,BlackFoxShadowVisual.Mesh from,float t,double floor,long seed) {
        if(t<12) {
            blink(from,t,false);
            blink(m,t,true);
        }
        var beat=BlackFoxPossessionBeat.at(t);
        double opening=BlackFoxPossessionBeat.aperture(t);
        if(opening>.002) mouth(m,t,floor,opening,seed);
        double tip=BlackFoxPossessionBeat.front(t);
        if(tip>.002 && t<BlackFoxPossessionBeat.FORCE)
            influx(m,t,floor,tip,1-beat.reach(),seed);
    }

    private static void blink(BlackFoxShadowVisual.Mesh m,float age,boolean arrival) {
        double fade=1-smooth(1,arrival?11:8,age);
        double shear=(arrival?-1:1)*(.13+age*.029);
        m.stroke(0,arrival?SHEEN:DUSK,fade*.75,
                -.50+shear,.14,-.10,.16+shear,.38,-.07,
                .48-shear,2.01,-.06,-.14-shear,1.88,-.10);
        m.stroke(1,SOOT,fade*.87,
                -.64-shear,.20,.15,.48-shear,.31,.28,
                .50+shear,1.81,.06,-.42+shear,2.02,.10);
    }

    private static void mouth(BlackFoxShadowVisual.Mesh m,float t,double floor,double open,long seed) {
        // A small split below the floating fox, not an arena-wide coating or another portal actor.
        int slices=25;
        double stretch=.40+.60*open;
        for(int i=0;i<slices;i++) {
            double u=i/(double)slices, v=(i+1)/(double)slices;
            var a=lip(u,t,floor,stretch,open,seed);
            var b=lip(v,t,floor,stretch,open,seed);
            var c=lip(u,t,floor,stretch,open,seed+41);
            var e=lip(v,t,floor,stretch,open,seed+41);
            m.quad(a.x,a.y,a.z,b.x,b.y,b.z,e.x,e.y,2*SOURCE_Z-e.z,
                    c.x,c.y,2*SOURCE_Z-c.z,0,Math.min(1,open*1.7));
        }
    }

    private static Vec3 lip(double u,float t,double floor,double stretch,double open,long seed) {
        double s=Math.sin(u*Math.PI);
        double split=1.52*(2*u-1)*stretch;
        double jag=(.5+grain(seed,340+(int)(u*25))*.5)*Math.pow(Math.max(0,s),.69);
        double width=open*jag*(.28+.49*s+.13*Math.sin(u*10+t*.14));
        return v(SOURCE_X+split,floor+.039,SOURCE_Z+width);
    }

    private static void influx(BlackFoxShadowVisual.Mesh m,float t,double floor,double tip,double drain,long seed) {
        // The leading end travels from the mouth to the host. The following body is a single feed.
        for(int i=0;i<3;i++) {
            double phase=TAU*grain(seed,251+i);
            double lag=i==0 ? 0 : .06+.024*i;
            double head=Math.clamp((tip-lag)/(1-lag),0,1);
            if(head<=drain+.002) continue;
            Vec3 mouth=v(SOURCE_X-.69+.58*i,floor+.07,SOURCE_Z-.25+.24*i);
            Vec3 lift=v(mouth.x-1.52+.71*i,1.84+i*.43,-.92+.11*i);
            Vec3 hook=v(-1.98+.89*i,2.03+.27*i,-.2-i*.46);
            Vec3 entry=v(-.035+.045*i,1.10+.10*i,.045-.049*i);
            for(int k=0;k<3;k++) {
                Vec3 pa=null,pb=null;
                for(int j=0;j<=18;j++) {
                    double u=drain+(head-drain)*j/18.;
                    double q=1-u, f=Math.sin(Math.PI*u);
                    Vec3 center=mouth.scale(q*q*q).add(lift.scale(3*q*q*u))
                            .add(hook.scale(3*q*u*u)).add(entry.scale(u*u*u))
                            .add(.14*f*Math.sin(5*u+t*.23+phase),
                                 .16*f*Math.sin(8*u-t*.31+phase),.22*f*Math.cos(6*u-t*.27+phase));
                    Vec3 tangent=lift.subtract(mouth).scale(q*q).add(hook.subtract(lift).scale(2*q*u))
                            .add(entry.subtract(hook).scale(u*u)).normalize();
                    Vec3 right=tangent.cross(v(0,0,1)).normalize();
                    Vec3 across=tangent.cross(right);
                    double roll=k*1.047+.27*f*Math.sin(t*.19+5*u+phase);
                    double r=(i==0?.61:i==1?.42:.31)*(.22+.95*f);
                    double edge=(.87+.24*Math.sin(9*u-t*.53+phase));
                    double taper=.51+.49*smooth(0,.19f,(float)(head-u));
                    if(tip>=1) taper=1;
                    var axis=right.scale(Math.cos(roll)*r*edge*taper)
                            .add(across.scale(Math.sin(roll)*r*edge*taper));
                    var a=center.subtract(axis.scale(.77));
                    var b=center.add(axis);
                    if(j>0) {
                        double prev=drain+(head-drain)*(j-1)/18.;
                        m.influxSheet(0,k==0 ? 1 : .88,prev,u,(i*3+k)*.10,pa,a,b,pb);
                    }
                    pa=a; pb=b;
                }
            }
        }
    }

    static void echo(BlackFoxShadowVisual.Mesh m,double t,double power,long seed) {
        if(power<.01)return;
        for(int i=0;i<3;i++){
            double phase=(t+i*13-Math.floor((t+i*13)/47)*47)/47;
            double a=power*.40*Math.pow(Math.sin(phase*Math.PI),1.7);
            double sign=i==1?-1:1,fan=.45+grain(seed,i+273);
            double drift=phase*fan;
            m.stroke(2,DUSK,a,sign*.17,.88,-.48,sign*.79,1.41,-.34,
                    sign*(1.36+drift),1.65+drift,-2.63-drift,
                    sign*(.7+drift),.80+drift,-3.43-drift);
            m.stroke(3,SHEEN,a*.65,sign*.49,1.12,-.49,sign*.79,1.37,-.32,
                    sign*(1.27+drift),1.43+drift,-2.02-drift,
                    sign*(.9+drift),1.1+drift,-2.82-drift);
        }
    }

    static void collapse(BlackFoxShadowVisual.Mesh m,BlackFoxCollapseBeat b,long seed) {
        if(b.cut()+b.wake()<.002)return;
        for(int i=0;i<12;i++) {
            double x=-22.6+i*4.03+(grain(seed,51+i)-.50)*2.9;
            double span=2+3.2*grain(seed,71+i), high=2.2+6.4*grain(seed,91+i);
            double cut=b.cut()*(.37+.63*grain(seed,107+i));
            double z=.72+2.23*grain(seed,137+i)*(1+b.cut());
            double top=high*(.54+.30*b.cut()+.53*b.wake());
            double lean=(grain(seed,98+i)-.5)*3.7;
            m.stroke(1,INK,.84*cut+.43*b.wake(),x-span,.22,z,x+span*.66,.18,z+2.5,
                    x+lean+span*.85,top,z+3.7,x+lean-span*.58,top*.83,z+.18);
            m.stroke(2,DUSK,.61*cut+.62*b.wake(),x-span*.87,.35,z,
                    x+span*.45,.64,z+1.6,x+lean+1.62,top,z+2.2,x+lean-1.91,top*.80,z-.06);
            m.stroke(3,SHEEN,.39*cut+.36*b.wake(),x-span*.58,.41,z,
                    x+span*.18,.38,z+.86,x+lean+.92,top*1.02,z+1.34,x+lean-.95,top*.88,z+.24);
        }
    }
    private static Vec3 v(double x,double y,double z) {return new Vec3(x,y,z);}
    private BlackFoxPossessionVisual() { }
}
