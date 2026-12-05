package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** The void has weight and slow ragged edges. No lightning geometry or separate body. */
final class BlackFoxPossessionVisual {
    private static final int INK=0x100c1d, SOOT=0x231633, DUSK=0x493052, SHEEN=0xa16eab, COLD=0xaa8cce;

    static void transition(BlackFoxShadowVisual.Mesh m,float t,long seed) {
        // Three overlapping groups. Time offsets and curvature differ, and the edges of each packet
        // trail its leading end. The outer ends never grow from her or point back out.
        for(int i=0;i<11;i++) {
            double angle=i*2.39996+grain(seed,117+i)*.67;
            double start=22+(i/4)*12+7.2*grain(seed,201+i);
            double travel=15.8+9.4*grain(seed,221+i);
            var beat=BlackFoxPossessionBeat.packet(t,start,travel);
            if(beat.coverage()<.009 || beat.head()-beat.tail()<.013) continue;
            double reach=5.4+7.1*grain(seed,246+i);
            double rim=grain(seed,214+i);
            Vec3 outside=v(Math.cos(angle)*reach,.18+rim*2.83,Math.sin(angle)*reach);
            Vec3 near=v(outside.x*.54-outside.z*.26,.61+rim*1.50,outside.z*.54+outside.x*.26);
            Vec3 knot=v(outside.x*.17-outside.z*.12,2.18+rim*.54,outside.z*.17+outside.x*.12);
            Vec3 inward=v((grain(seed,310+i)-.5)*.72,1.10+rim*.73,(grain(seed,330+i)-.5)*.42);
            double width=1.32+1.89*grain(seed,280+i);
            packet(m,outside,near,knot,inward,beat.tail(),beat.head(),width,
                    beat.coverage()*(.69+.29*rim),i,seed);
        }
        if(t>57)echo(m,t,BlackFoxPossessionBeat.at(t).charge(),seed);
    }

    private static void packet(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,Vec3 c,Vec3 d,
                               double from,double to,double width,double alpha,int id,long seed) {
        // Paint the solid rounded core first. Around it, a separate broad washed skin
        // breaks up gently; the texture alone does not define the silhouette.
        int cells=14;
        int sides=12;
        Vec3[] ring=null;
        for(int k=0;k<=cells;k++){
            double u=k/(double)cells,p=from+(to-from)*u;
            Vec3 g=curve(a,b,c,d,p);
            Vec3 axis=curve(a,b,c,d,Math.min(1,p+.012)).subtract(curve(a,b,c,d,Math.max(0,p-.012))).normalize();
            Vec3 n=axis.cross(v(.08,1,0)).normalize();
            if(n.lengthSqr()<.01)n=v(1,0,0);
            Vec3 roll=axis.cross(n).normalize();
            double w=width*shape(u,p)*(.45+.097*Math.sin(u*11+id));
            Vec3[] next=new Vec3[sides];
            for(int j=0;j<sides;j++){
                double angle=j*2*Math.PI/sides+.40*Math.sin(u*5+id*.42);
                double worn=.87+.12*grain(seed,582+id*27+j)+.075*Math.sin(j*2.1+u*7.3+id);
                next[j]=g.add(n.scale(w*Math.cos(angle)*worn)).add(roll.scale(w*Math.sin(angle)*worn*.83));
            }
            if(ring!=null) for(int j=0;j<sides;j++){
                int l=(j+1)%sides;
                boolean lit=j>=2 && j<=4 || (j==9 && id%3==0);
                int rgb=lit?DUSK:(j%3==1?SOOT:INK);
                double shade=alpha*(lit?.87:.94)*(.60+.40*Math.sin(Math.PI*u));
                m.softMatter(rgb,shade,(k-1)/(double)cells,u,j/(double)sides,
                        (j+1)/(double)sides,ring[j],ring[l],next[l],next[j]);
            }
            ring=next;
        }
        for(int k=0;k<8;k++){
            double u=k/8.,w=(k+1)/8.;
            double p=from+(to-from)*u,q=from+(to-from)*w;
            Vec3 g=curve(a,b,c,d,p),h=curve(a,b,c,d,q);
            Vec3 n=h.subtract(g).normalize().cross(v(.08,1,0)).normalize();
            if(n.lengthSqr()<.01)n=v(1,0,0);
            double e=width*shape(u,p),f=width*shape(w,q);
            double side=id%2==0?1:-1;
            sheet(m,0,id%3==0?COLD:SHEEN,alpha*.48,u,w,
                    g.add(n.scale(side*e*.37)).add(0,e*.14,0),
                    h.add(n.scale(side*f*.37)).add(0,f*.17,0),n,e*.28,f*.24);
        }
    }
    private static double shape(double local,double world) {
        double bulge=.042+.958*Math.pow(Math.sin(local*Math.PI),.56)*(.65+.35*local);
        return bulge*(.34+.66*(1-world*world));
    }
    private static Vec3 curve(Vec3 a,Vec3 b,Vec3 c,Vec3 d,double t) {
        double x=1-t;return a.scale(x*x*x).add(b.scale(3*x*x*t)).add(c.scale(3*x*t*t)).add(d.scale(t*t*t));
    }
    private static void sheet(BlackFoxShadowVisual.Mesh m,int cell,int rgb,double a,double u,double w,
                              Vec3 p,Vec3 q,Vec3 n,double f,double g) {
        m.strokeSection(cell,rgb,a,u,w,p.subtract(n.scale(f)),p.add(n.scale(f)),
                q.add(n.scale(g)),q.subtract(n.scale(g)));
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
