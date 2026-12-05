package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** The void has weight and slow ragged edges. No lightning geometry or separate body. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x100c1d, SOOT=0x231633, DUSK=0x493052, SHEEN=0xa16eab, COLD=0xaa8cce;

    private static final double TAU=Math.PI*2;
    private static final double[] MOUTH={-2.8,-1.7,-.85,.15,1.4,3,5.2,7.8};
    private static final double[] PROFILE={.01,.21,.76,1.0,.76,.48,.19,.018};

    static void transition(BlackFoxShadowVisual.Mesh m,float t,long seed) {
        var f=BlackFoxPossessionBeat.flood(t);
        if(f.cover()>.002) surge(m,t,f,seed);
        if(f.sink()>.002) throat(m,t,f.sink(),seed);
        if(t>58)echo(m,t,BlackFoxPossessionBeat.at(t).charge(),seed);
    }

    private static void surge(BlackFoxShadowVisual.Mesh m,float t,BlackFoxPossessionBeat.Flood f,long seed) {
        final int sides=48;
        var previous=bank(0,t,f,seed);
        for(int i=1;i<=sides;i++) {
            double u=i/(double)sides,v=(i-1)/(double)sides;
            var current=bank(u,t,f,seed);
            for(int k=1;k<MOUTH.length;k++) {
                double lip=k<4?.83:.72;
                m.floodSheet(SOOT,f.cover()*lip,v,u,(k-1)/7.,k/7.,
                        previous[k-1],current[k-1],current[k],previous[k]);
            }
            // Torn spray streaks follow the rolling lip rather than floating as separate pieces.
            double bias=TAU*grain(seed,127);
            double crest=.37+.63*smooth(-.73f,.63f,(float)Math.sin(TAU*v*5+bias-t*.28));
            double washed=smooth(1.5f,7.7f,f.front());
            double w=(i-1)%6/6.,q=w+1./6.;
            m.strokeSection(2,DUSK,f.cover()*.91*crest*washed,w,q,
                    previous[1].lerp(previous[2],.54).add(0,.13,0),
                    previous[3].lerp(previous[4],.64).add(0,.31,0),
                    current[3].lerp(current[4],.64).add(0,.30,0),
                    current[1].lerp(current[2],.54).add(0,.18,0));
            m.strokeSection(0,SHEEN,f.cover()*.54*crest*washed,w,q,
                    previous[2].add(0,.13,0),previous[3].lerp(previous[4],.33).add(0,.22,0),
                    current[3].lerp(current[4],.33).add(0,.25,0),current[2].add(0,.15,0));
            previous=current;
        }
        if(f.front()>2.8 && t>=BlackFoxPossessionBeat.BREACH) {
            // Longer wash strokes behind the crest make its travel legible across the tiled ground.
            for(int i=0;i<10;i++){
                double a=TAU*(i*.618034+grain(seed,286+i)*.068);
                double tail=Math.min(29,f.front()+3.1+7.3*grain(seed,311+i));
                double mouth=Math.min(tail-.32,f.front()+.61+.91*grain(seed,299+i));
                double w=.28+1.39*grain(seed,336+i);
                double dx=Math.cos(a),dz=Math.sin(a);
                m.stroke(2,COLD,.46*f.cover(),dx*tail-dz*w,.125,dz*tail+dx*w,
                        dx*tail+dz*w,.123,dz*tail-dx*w,
                        dx*mouth+dz*w*.48,.48,dz*mouth-dx*w*.48,
                        dx*mouth-dz*w*.47,.33,dz*mouth+dx*w*.47);
            }
        }
    }

    private static Vec3[] bank(double u,float time,BlackFoxPossessionBeat.Flood f,long seed) {
        double a=u*TAU, bias=TAU*grain(seed,172);
        double reach=f.front(), span=.18+.82*smooth(1,8,(float)reach);
        double crooked=span*(1.85*Math.sin(2*a+bias)+.86*Math.cos(3*a-bias*.47)
                           +.79*Math.sin(6*a+time*.27));
        double pile=.67+.33*Math.sin(2*a+bias-.49);
        double bank=(1.35+2.04*pile+.59*Math.sin(5*a+time*.18)+.21*Math.sin(9*a-time*.31))*f.crest()
                    *(.50+.50*smooth(.8f,7,(float)reach));
        double dx=Math.cos(a),dz=Math.sin(a);
        Vec3[] out=new Vec3[MOUTH.length];
        for(int k=0;k<out.length;k++){
            double r=Math.max(.12,reach+(crooked+MOUTH[k]) * span);
            double lift=.082+bank*PROFILE[k];
            out[k]=v(dx*r,lift,dz*r);
        }
        return out;
    }

    private static void throat(BlackFoxShadowVisual.Mesh m,float t,double squeeze,long seed) {
        // Short, curved material trails converge at the shoulders; no discharge leaves the host.
        for(int i=0;i<4;i++) {
            double phase=i*1.73+TAU*grain(seed,219), width=.58+.36*grain(seed,240+i);
            Vec3 lastA=null,lastB=null;
            for(int j=0;j<=11;j++){
                double u=j/11., r=(2.64+.59*grain(seed,263+i))*(1-u)*(.65+.35*squeeze);
                double a=phase+t*.17+u*(2.41+.29*i);
                double x=Math.cos(a)*r,z=Math.sin(a)*r;
                double y=.11+(1.26+.17*i)*u*u;
                var a0=v(x+Math.cos(a)*width*(1-u)*.61,y-.13,z+Math.sin(a)*width*(1-u)*.61);
                var b0=v(x-Math.cos(a)*width*(1-u)*.55,y+.45*(1-u),z-Math.sin(a)*width*(1-u)*.55);
                if(j>0) m.strokeSection(1,DUSK,.96*squeeze,(j-1)/11.,u,lastA,lastB,b0,a0);
                lastA=a0;lastB=b0;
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
