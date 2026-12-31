package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** The void has weight and slow ragged edges. No lightning geometry or separate body. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x100c1d, SOOT=0x1c1329, DUSK=0x493052, SHEEN=0xa16eab;
    private static final double TAU=Math.PI*2;
    private static final BlackFoxPossessionBeat.InflowSide[] SIDES=BlackFoxPossessionBeat.InflowSide.values();

    static void transition(BlackFoxShadowVisual.Mesh body,BlackFoxShadowVisual.Mesh world,
                           BlackFoxShadowVisual.Mesh from,float t,double floor,long seed) {
        if(t<12) {
            blink(from,t,false);
            blink(body,t,true);
        }
        if(t>=BlackFoxPossessionBeat.RISE && t<BlackFoxPossessionBeat.FORCE)
            influx(world,t,floor,1-BlackFoxPossessionBeat.at(t).reach(),seed);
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

    private static void influx(BlackFoxShadowVisual.Mesh m,float t,double floor,double drain,long seed) {
        // One connected route per compass direction; no local emitter and no ground sheet.
        for(int i=0;i<SIDES.length;i++) {
            var side=SIDES[i];
            double phase=TAU*grain(seed,251+i), bias=grain(seed,201+i);
            float head=BlackFoxPossessionBeat.front(t,side);
            if(head<=drain+.002) continue;
            for(int k=0;k<3;k++) {
                Vec3 pa=null,pb=null;
                double previous=drain;
                for(int j=0;j<=25;j++) {
                    float u=(float)(drain+(head-drain)*j/25.);
                    var path=side.point(u,floor,bias);
                    double life=Math.sin(Math.PI*u);
                    double run=u*14-t*.73+phase;
                    double ruffle=life*(.31*Math.sin(run)+.21*Math.sin(run*1.48+phase));
                    double split=k==2 ? life*.84*Math.sin(5*u+phase) : 0;
                    var center=path.add(-side.z*(ruffle+split),life*.46*Math.sin(u*15-t*.46+phase),side.x*(ruffle+split));
                    var tangent=side.point(Math.min(1,u+.006f),floor,bias)
                            .subtract(side.point(Math.max(0,u-.006f),floor,bias)).normalize();
                    var right=v(-side.z,0,side.x);
                    var vertical=tangent.cross(right).normalize();
                    double roll=k*1.047+.22*life*Math.sin(t*.21+u*6+phase);
                    double thick=((1.62+bias*.76)*Math.pow(1-u,.56)+.098)
                            *(k==2?.58:1)*(.83+.24*Math.sin(run)+.10*Math.sin(run*1.59));
                    double tip=head>=1?1:.36+.64*smooth(0,.11f,head-u);
                    var axis=right.scale(Math.cos(roll)*thick*tip).add(vertical.scale(Math.sin(roll)*thick*tip));
                    var a=center.subtract(axis.scale(.76));
                    var b=center.add(axis);
                    if(j>0) m.influxSheet(0,k==0 ? 1 : .88,previous,u,(i*3+k)*.10,pa,a,b,pb);
                    previous=u; pa=a; pb=b;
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
