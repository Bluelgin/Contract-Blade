package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** Lightweight cuboid model, modeled separately from the human form; visible from every seat. */
final class BlackFoxVoidForm {
    private static final int COAT=0x15121d, MANE=0x1c1726, MUZZLE=0x17131e,
            PAW=0x231c2b, EYE=0xcba6e8, INNER=0x06040a;
    private static final int[][] FACES={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private static final double[] SHADE={.72,.87,.51,1.13,.66,.97};

    static void draw(BlackFoxShadowVisual.Mesh m,BlackFoxShadowPattern p,float age,float walk,double clock) {
        boolean approach=p==DEVOUR;
        boolean death=p==RELEASE;
        double bite=approach?BlackFoxVoidBeat.jaw(age):p==SWEEP
                ? .61*smooth(6,SWEEP.impact-1,age)*(1-smooth(SWEEP.impact,SWEEP.impact+8,age)):0;
        double alpha=death?BlackFoxVoidBeat.release(age):approach?smooth(0,12,age):1;
        if(alpha<=.002)return;
        double lunge=p==HUNT?smooth(3,HUNT.impact,age)*(1-smooth(HUNT.impact+4,HUNT.impact+14,age)):0;
        double stamp=p==SNARE?smooth(7,SNARE.impact-2,age)*(1-smooth(SNARE.impact,SNARE.impact+8,age)):0;
        double flight=approach?1-smooth(BlackFoxVoidBeat.SWALLOW,BlackFoxVoidBeat.END,age):0;
        double sink=death?.64*smooth(0,15,age):0;
        double y=-.22*lunge+.08*Math.sin(clock*.13)-sink;
        double gait=walk*.57;
        box(m,Vec3.ZERO,0,y+1.54,-.29,1.55,1.0,2.87,0,COAT,alpha);
        box(m,Vec3.ZERO,0,y+1.76,.69,1.94,1.41,1.5,0,MANE,alpha);
        box(m,Vec3.ZERO,0,y+1.52,-1.67,1.53,1.07,1.06,0,COAT,alpha);
        legs(m,y,gait,clock,flight,lunge,stamp,alpha,death);
        head(m,y,bite,lunge,alpha,death);
        for(int i=-1;i<=1;i++)tail(m,i,y,clock,lunge,flight,alpha);
    }

    private static void head(BlackFoxShadowVisual.Mesh m,double y,double bite,double lunge,double a,boolean death) {
        var neck=new Vec3(0,y+1.68-.14*lunge,1.82+.18*lunge);
        box(m,neck,0,.045,.15,1.22,.85,.97,0,MANE,a);
        box(m,neck,0,-.11,.71,.86,.51,.69,-.03,MUZZLE,a);
        box(m,neck,0,-.17,1.09,.68,.33,.41,0,COAT,a);
        box(m,neck,0,-.23,.90,.72,.14,.67,0,INNER,a);
        var jaw=neck.add(0,-.32,.24);
        box(m,jaw,0,-.01,.51,.78,.18,1.06,.82*bite,PAW,a);
        for(int side:new int[]{-1,1}) {
            box(m,neck,side*.46,.70,.01,.24,.90,.42,-.19,COAT,a);
            box(m,neck,side*.46,1.12,.066,.17,.30,.27,-.20,MANE,a);
            if(!death) box(m,neck,side*.35,.144,.641,.27,.072,.05,0,EYE,a);
        }
    }

    private static void legs(BlackFoxShadowVisual.Mesh m,double y,double gait,double clock,double flight,
                             double lunge,double stamp,double a,boolean death) {
        for(int i=0;i<4;i++) {
            boolean front=i<2;
            int sign=i%2==0?-1:1;
            double stride=gait*Math.sin(clock*.74+(i==0||i==3?0:Math.PI));
            double pitch=stride+flight*(front?-.52:.74)+(front?-.3*lunge-.44*stamp:.33*lunge);
            double joint=death ? (front?-.6:.58) : (front?.04:-.22)+stride*.26+flight*.32;
            var hip=new Vec3(sign*(front?.71:.60),y+1.73,front?.90:-1.54);
            double width=front?.58:.53;
            box(m,hip,0,-.41,0,width,.97,.62,pitch,front?MANE:COAT,a);
            var hock=hip.add(new Vec3(0,-.78,0).xRot((float)pitch));
            double shin=pitch+joint;
            box(m,hock,0,-.38,0,width*.76,.82,.49,shin,COAT,a);
            var feet=hock.add(new Vec3(0,-.73,0).xRot((float)shin));
            box(m,feet,0,-.08,.16,width*.93,.26,.66,shin*.38,PAW,a);
        }
    }

    private static void tail(BlackFoxShadowVisual.Mesh m,int side,double y,double t,double lunge,double flight,double a) {
        var base=new Vec3(side*.46,y+1.56,-2.09);
        for(int j=0;j<3;j++) {
            double pitch=.66+(side==0?.27:0)+.16*j+.13*Math.sin(t*.17+side*.88-j*.67)
                    -.46*lunge-.59*flight;
            double yaw=side*(.43+.14*j)+.091*Math.sin(t*.19-j*.92);
            double length=1.11-j*.145, width=.64-j*.135;
            Vec3[] v=cube(0,0,-length*.45,width,width*.84,length);
            for(int i=0;i<v.length;i++) v[i]=v[i].xRot((float)pitch).yRot((float)yaw).add(base);
            paint(m,v,j==0?MANE:COAT,a);
            base=base.add(new Vec3(0,0,-length*.88).xRot((float)pitch).yRot((float)yaw));
        }
    }

    private static void box(BlackFoxShadowVisual.Mesh m,Vec3 pivot,double x,double y,double z,
                            double width,double height,double depth,double pitch,int color,double alpha) {
        Vec3[] v=cube(x,y,z,width,height,depth);
        for(int i=0;i<v.length;i++) v[i]=v[i].xRot((float)pitch).add(pivot);
        paint(m,v,color,alpha);
    }
    private static Vec3[] cube(double x,double y,double z,double w,double h,double d) {
        Vec3[] v=new Vec3[8];
        for(int i=0;i<8;i++) v[i]=new Vec3(x+((i&1)==0?-.5:.5)*w,y+((i&2)==0?-.5:.5)*h,z+((i&4)==0?-.5:.5)*d);
        return v;
    }
    private static void paint(BlackFoxShadowVisual.Mesh m,Vec3[] v,int c,double alpha) {
        for(int i=0;i<FACES.length;i++) {
            int[] f=FACES[i];
            double s=SHADE[i];
            int shade=((int)((c>>16&255)*s)<<16)|((int)((c>>8&255)*s)<<8)|(int)((c&255)*s);
            m.formFace(v[f[0]],v[f[1]],v[f[2]],v[f[3]],shade,alpha);
        }
    }
    private BlackFoxVoidForm() {}
}
