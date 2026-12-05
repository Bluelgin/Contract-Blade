package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.grain;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** One broken side of a fox-shaped armature: sculpted strokes rather than another entity or armor model. */
final class BlackFoxOpenFrame {
    private static final int BLACK=0x1a1029, INK=0x362143, RIM=0x805e9b,
            LILAC=0xc4a3e6, SILVER=0xefddf1, COPPER=0xf3bb9f;

    static void draw(BlackFoxShadowVisual.Mesh m,BlackFoxDomainBeat p,BlackFoxShadowPattern pattern,
                     float t,double clock) {
        if(p.ribs()+p.claw()+p.face()<.005) return;
        boolean intro=pattern==UNBOUND;
        double accent=intro?1:pattern==MAW?.28:.65;
        double drift=.1*Math.sin(clock*.13);
        double a=accent*p.ribs();
        Vec3 spine=v(-1.1,1.1,-1.68);
        bone(m,spine,v(-2.12,3.68,-2.5),v(-1.63,5.1,-2.0),v(-.88,6.74+drift,-1.71),
                .55,BLACK,LILAC,a*.95);
        for(int j=0;j<4;j++){
            double shown=intro?BlackFoxDomainBeat.smooth(19+2.55f*j,33+1.4f*j,t):1;
            double y=1.9+1.01*j,len=3.7-.38*j;
            // Asymmetric ribs: three broken sweeps and one taller shoulder blade, open on the face side.
            bone(m,v(-1.35,y,-1.92),v(-3.22-j*.12,y+.62,-1.75),
                    v(-len,y+.67+.48*shown,-.05+j*.13),v(-len+.44,y-.55+.06*j,1.32-j*.36),
                    .36+.028*j,INK,j==3?LILAC:RIM,a*shown*(.62+.096*j));
        }
        if(p.claw()>.002) {
            double down=intro && t>=BlackFoxDomainBeat.LAND ?
                    1-BlackFoxDomainBeat.smooth(39,55,t) : 0;
            double palmY=2.93-2.54*down+.46*(1-p.claw())+drift*(1-down);
            double palmZ=1.7+1.4*down, palmX=3.95+.21*down;
            Vec3 shoulder=v(.04,5.30,-1.13), elbow=v(4.24,4.85,-.51), palm=v(palmX,palmY,palmZ);
            double op=accent*Math.min(1,p.claw()*2.36);
            bone(m,shoulder,v(1.97,5.88,-1.6),v(3.41,5.75,-.39),elbow,.82,BLACK,RIM,op);
            bone(m,elbow,v(4.69,4.21,.22),v(3.67,palmY+.92,palmZ-.37),palm,.86,INK,LILAC,op);
            // A torn ink web connects the knuckles, leaving the fingers and center of the frame open.
            m.stroke(1,INK,.86*op, palmX-1.05,palmY+.65,palmZ-.87,
                     palmX+.89,palmY+.83,palmZ-.95,palmX+1.19,palmY+.45,palmZ+1.51,
                     palmX-.95,palmY+.24,palmZ+1.36);
            // Four knuckles land into a torn, tilted fan, not a closed fist or a circle on the floor.
            for(int j=0;j<4;j++) {
                double n=j-1.72,l=1.47-.15*Math.abs(n)+.27*(j==1?1:0);
                Vec3 root=v(palmX+n*.48,palmY+.13+.09*j,palmZ-.17*Math.abs(n));
                Vec3 knee=v(palmX+n*.76,palmY+.72+.19*j,palmZ+l*.83);
                Vec3 tip=v(palmX+n*.88,down>.9?.07:palmY-.45+.11*j,palmZ+1.34*l);
                bone(m,root,root.add(n*.31,.69,.28),knee,tip,.28+.027*(3-j),BLACK,j==1?SILVER:LILAC,op);
            }
            bone(m,palm.add(-.43,.16,-.25),palm.add(-1.04,.54,.13),palm.add(-1.31,.16,.52),
                    palm.add(-1.41,-.35,.93),.25,INK,RIM,op);
            if(p.strike()>.001) {
                double flash=p.strike()*(1-BlackFoxDomainBeat.smooth(32,41,t)),x=palmX;
                m.stroke(1,BLACK,.94*flash,x-4.4,.075,palmZ-1.4,x-2.7,.076,palmZ+2.7,
                        x+3.52,.14,palmZ+3.58,x+4.2,.082,palmZ-.74);
                m.stroke(0,SILVER,.94*flash,x-3.3,.085,palmZ-1.9,x-2.6,.077,palmZ+1.6,
                        x+3.06,.44,palmZ+2.82,x+4.05,.17,palmZ-1.03);
                for(int k=0;k<3;k++){
                    double d=k-1.12;
                    m.stroke(3,k==1?SILVER:RIM,.79*flash,x+d*.81,.06,palmZ+1.31,
                             x+d*.81+.44,.14,palmZ+1.34,x+d*1.69+.66,.27,palmZ+4.6+k*.58,
                             x+d*1.69,.08,palmZ+4.75+k*.57);
                }
                m.stroke(3,LILAC,.63*flash,x-2.,.17,palmZ-.5,x-2.13,.27,palmZ+.18,
                        x+2.89,.74,palmZ+1.55,x+2.44,1.1,palmZ+1.16);
            }
        }
        if(p.face()>.002) {
            double o=accent*p.face(),y=6.22+drift,front=-.73;
            Vec3 brow=v(-.30,y+.74,front),ear=v(-2.62,y+2.09,front-.87),
                    temple=v(-3.08,y+.22,front-.49), cheek=v(-2.42,y-.54,front+.43),
                    muzzle=v(-.18,y-1.03,front+.91),chin=v(-.21,y-1.39,front+.46);
            // A single broken profile, with the missing half facing the body.
            plate(m,ear,temple,brow,INK,o*.94);
            plate(m,brow,temple,cheek,INK,o);
            plate(m,brow,cheek,muzzle,INK,o);
            plate(m,cheek,chin,muzzle,BLACK,o*.93);
            bone(m,brow,brow.add(-.69,.53,-.39),ear.add(.35,-.64,0),ear,.19,INK,LILAC,o);
            bone(m,ear,ear.add(-.52,-.31,.09),temple.add(-.31,.51,0),temple,.18,BLACK,RIM,o);
            bone(m,temple,temple.add(-.25,-.24,.37),cheek.add(-.23,.14,.04),muzzle,.20,BLACK,LILAC,o);
            m.stroke(1,0x54345f,o*.56,-2.79,y-.26,front+.20,-2.62,y+.42,front+.03,
                    -.46,y+.65,front+.31,-.31,y-.62,front+.83);
            double eye=accent*p.eye();
            if(eye>.002){
                // Four corners sit on the mask surface, not a glowing billboard through walls.
                m.quad(-2.25,y+.03,front+.21,-1.6,y+.21,front+.35,-.67,y+.12,front+.63,
                        -1.61,y-.03,front+.53,COPPER,eye,.68*eye);
                m.tri(-1.71,y+.09,front+.48,-1.25,y+.135,front+.58,-1.47,y+.015,front+.61,
                        SILVER,.89*eye,.91*eye,.65*eye);
            }
            m.stroke(3,RIM,.51*o, -3.78,y-.31,-1.86,-3.74,y+.55,-1.78,
                    -.41,y-.49,front+.05,-.39,y-.94,front);
        }
    }

    static void inrush(BlackFoxShadowVisual.Mesh m,BlackFoxDomainBeat p,float age,long seed) {
        for(int i=0;i<9;i++) {
            double angle=6.283185*(i*.61803399+grain(seed,120+i)*.16);
            double dx=Math.cos(angle),dz=Math.sin(angle);
            double late=3.4*grain(seed,135+i), spread=1.8+3.1*grain(seed,148+i);
            double start=(15+7*grain(seed,110+i))*(1-.76*BlackFoxDomainBeat.smooth(5,26,age-(float)late));
            double end=Math.max(1.05,start-6.8);
            if(p.pull()>.002)
                m.stroke(2,RIM,.65*p.pull(),dx*start-dz*spread,.21,dz*start+dx*spread,
                         dx*start+dz*spread,.68,dz*start-dx*spread,
                         dx*end+dz*.44,1.12,dz*end-dx*.44,dx*end-dz*.78,.26,dz*end+dx*.78);
            double time=age-BlackFoxDomainBeat.LAND-late;
            double rise=BlackFoxDomainBeat.smooth(1,12,(float)time);
            double wave=rise*(1-BlackFoxDomainBeat.smooth(12,25,(float)time));
            if(wave>.002) {
                double d=3+rise*(10+9*grain(seed,208+i)),e=d+spread;
                m.stroke(2,RIM,.67*wave,dx*d-dz*spread,.36,dz*d+dx*spread,
                         dx*d+dz*spread,.27,dz*d-dx*spread,
                         dx*e+dz*spread*.6,1.+rise*2.6,dz*e-dx*spread*.6,
                         dx*e-dz*spread*.5,1.4+rise*1.4,dz*e+dx*spread*.5);
            }
        }
    }

    /** Tapered cross-curves with exposed painted rims; no opaque shell hides the player cues. */
    private static void bone(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,Vec3 c,Vec3 d,
                             double width,int dark,int rim,double opacity) {
        if(opacity<.005)return;
        int steps=13;
        for(int i=0;i<steps;i++) {
            double u=i/(double)steps,w=(i+1)/(double)steps;
            Vec3 from=curve(a,b,c,d,u),to=curve(a,b,c,d,w);
            double f=width*radius(u),g=width*radius(w);
            Vec3 axis=to.subtract(from).normalize(),cross=axis.cross(v(.16,.29,1)).normalize();
            if(cross.lengthSqr()<.02)cross=axis.cross(v(1,0,0)).normalize();
            Vec3 crossY=axis.cross(cross).scale(.77);
            ribbon(m,from,to,cross,f,g,dark,opacity*.94);
            ribbon(m,from,to,crossY,f,g,dark,opacity*.92);
            Vec3 p=from.add(cross.scale(f*.58)),q=to.add(cross.scale(g*.58));
            double light=opacity*(.29+.49*Math.sin(.5+u*2.24));
            ribbon(m,p,q,cross,f*.23,g*.23,rim,light);
            Vec3 p2=from.add(crossY.scale(f*.52)),q2=to.add(crossY.scale(g*.52));
            ribbon(m,p2,q2,crossY,f*.20,g*.20,rim,light*.55);
        }
    }
    private static double radius(double t) {return .04+.96*Math.pow(Math.sin(Math.PI*t),.57);}
    private static Vec3 curve(Vec3 a,Vec3 b,Vec3 c,Vec3 d,double t) {
        double q=1-t; return a.scale(q*q*q).add(b.scale(3*q*q*t)).add(c.scale(3*q*t*t)).add(d.scale(t*t*t));
    }
    private static void ribbon(BlackFoxShadowVisual.Mesh m,Vec3 p,Vec3 q,Vec3 n,double a,double b,int rgb,double alpha) {
        Vec3 l=p.subtract(n.scale(a)),r=p.add(n.scale(a)),s=q.add(n.scale(b)),t=q.subtract(n.scale(b));
        m.quad(l.x,l.y,l.z,r.x,r.y,r.z,s.x,s.y,s.z,t.x,t.y,t.z,rgb,alpha);
    }
    private static void plate(BlackFoxShadowVisual.Mesh m,Vec3 a,Vec3 b,Vec3 c,int rgb,double alpha) {
        m.tri(a.x,a.y,a.z,b.x,b.y,b.z,c.x,c.y,c.z,rgb,alpha,alpha*.9,alpha*.94);
    }
    private static Vec3 v(double x,double y,double z) {return new Vec3(x,y,z);}
    private BlackFoxOpenFrame() { }
}
