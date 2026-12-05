package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** The void has weight and slow ragged edges. No lightning geometry or separate body. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x100c1d, SOOT=0x1c1329, DUSK=0x493052, SHEEN=0xa16eab;
    private static final double TAU=Math.PI*2;
    // Arrive at the torso from the flanks and the shoulder blades, at unequal angles and heights.
    private static final double[] ANGLES={.19,2.67,3.61,5.42};

    static void transition(BlackFoxShadowVisual.Mesh m,BlackFoxShadowVisual.Mesh from,float t,long seed) {
        if(t<12) {
            blink(from,t,false);
            blink(m,t,true);
        }
        var beat=BlackFoxPossessionBeat.at(t);
        if(beat.draw()>.002) draw(m,t,beat.draw(),seed);
        if(beat.intake()>.002) influx(m,t,beat,seed);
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

    private static void draw(BlackFoxShadowVisual.Mesh m,float t,float power,long seed) {
        // The anticipation only inclines the fog. No solid material reaches her body until intake.
        for(int i=0;i<ANGLES.length;i++) {
            double a=ANGLES[i]+.2*grain(seed,191+i), dx=Math.cos(a),dz=Math.sin(a);
            double r=8.6-2.7*power+2.9*grain(seed,197+i);
            m.stroke(2,DUSK,.43*power,
                    dx*r-dz*.81,1.90,dz*r+dx*.81,dx*r+dz*.94,3.1,dz*r-dx*.94,
                    dx*(r+4),3.7,dz*(r+4),dx*(r+5),2.1,dz*(r+5));
        }
    }

    private static void influx(BlackFoxShadowVisual.Mesh m,float t,BlackFoxPossessionBeat beat,long seed) {
        // Continuous, connected sheets with crossed sections: material has depth from different seats.
        // The UV coordinate increases AWAY from the body; shader advection travels the opposite way.
        for(int i=0;i<ANGLES.length;i++) {
            double az=ANGLES[i]+.42*(grain(seed,210+i)-.5);
            double length=(10.1+5.7*grain(seed,221+i))*beat.reach();
            double size=(i==2?.66:.92)+.40*grain(seed,229+i);
            double bend=(grain(seed,239+i)-.48)*1.1;
            double phase=TAU*grain(seed,251+i);
            for(int k=0;k<3;k++) {
                Vec3 pa=null,pb=null;
                double roll=k==0?.14:k==1?1.44:-.73;
                double offset=k*.123;
                for(int j=0;j<=15;j++) {
                    double u=j/15.;
                    double angle=az+bend*u+(.14*Math.sin(4*u+phase+t*.12)+offset)*u;
                    double r=length*Math.pow(u,1.14);
                    double dx=Math.cos(angle), dz=Math.sin(angle);
                    double y=1.16+.16*(i%3)+Math.min(1,length*.24)*u*(.70+1.28*grain(seed,265+i)
                            +.47*Math.sin(u*5+phase+t*.10));
                    double w=size*Math.min(1,length*.56)*(.11+2.0*Math.pow(u,.72))
                            *(.91+.20*Math.sin(u*8+phase+t*.165));
                    double tilt=roll+u*.32*Math.sin(5*u+phase);
                    Vec3 axis=v(-dz*Math.sin(tilt)*w,Math.cos(tilt)*w,dx*Math.sin(tilt)*w);
                    var center=v(dx*r,y,dz*r);
                    var a=center.subtract(axis.scale(.68));
                    var b=center.add(axis);
                    if(j>0) m.influxSheet(k==0 ? SOOT : DUSK,beat.intake()*(k==0 ? .97 : .58),
                            (j-1)/15.,u,(i*3+k)*.10,pa,a,b,pb);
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
