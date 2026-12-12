package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxInkVariation.*;
import static com.maidweapon.port.fox.challenge.BlackFoxSecondCutInk.*;
import static com.maidweapon.port.fox.challenge.BlackFoxVoidBeat.*;
import static java.lang.Math.*;

/**
 * The mantle devours its own flow. Everything grows from the existing shoulders,
 * not from the camera or a second arriving actor. No particle, shader or tick state.
 */
record BlackFoxGrowthInk(BlackFoxSecondCutInk pen, long seed) {
    private static final int SOOT = 0x0d0b20, WASH = 0x533684, IRIS = 0x9871ed,
            RIM = 0xd2bcff, GLINT = 0xf0e6ff;

    static float pressure(double t) {
        return (float) (ease(SWALLOW-1, SWALLOW+4, t) * (1-ease(LAND-.5, LAND+2, t)));
    }

    void draw(double t, double clock) {
        if (t < 0 || t >= END) return;
        if (t < LAND) {
            // The two streams already in the scene feed the first pulse instead of popping off.
            if (t < LOWER) pen.feed(BlackFoxShadowPattern.DEVOUR,t,clock);
            double drop = ease(LOWER,LAND,t);
            for (int s = -1; s <= 1; s += 2) {
                P shoulder = p(s*(1.35-.44*drop),2.55-.77*drop,-.63+.92*drop);
                if (t < SWALLOW-3) intake(s,shoulder,t);
                if (t > ROOT) carapace(s,shoulder,t,drop);
            }
            if (t > LOWER && t < SWALLOW+5) {
                for (int branch = -1; branch <= 1; branch++) tail(branch,t);
            }
            if (t > SWALLOW-6) compress(t);
        } else {
            touchdown(t-LAND);
        }
    }

    /** Successive siphons finish at the same hinge, then run down the lifted arm. */
    private void intake(int s, P hinge, double t) {
        for (int band = 0; band < 3; band++) {
            double lag = 3.7*band + (s < 0 ? 1.2 : 0);
            double age = t-lag;
            double k = ease(1,ROOT,age)*(1-ease(18,25,age));
            if (k < .005) continue;
            double start = ease(ROOT-2,25,age);
            double end = min(1,.24+ease(0,15,age));
            double phase = grain(seed,15+3*s+band)*TAU;
            double crest = ease(3,16,age);
            P a = null;
            for (int i=0; i<=14; i++) {
                double u = start+(end-start)*i/14., f=1-u;
                double turn = f*(3.1+1.25*band)+phase-.07*age;
                double billow = sin(u*PI);
                P b = hinge.add(s*f*(7.75-.80*band+.8*cos(phase))+s*.76*billow*cos(turn),
                        f*(band == 0 ? 2.4 : band == 1 ? -1.44 : .92)
                                +billow*(1.6*sin(turn)+.19*cos(turn*3.7)),
                        f*(-2.64+band*1.76)+1.08*billow*cos(turn));
                if (a != null) {
                    double wave = exp(-78*sq(u-crest)), width = k*(.10+(.32+.15*wave)*billow);
                    pen.thread(a,b,width,width*.92,SOOT,.82*k);
                    pen.thread(a,b,width*.40,width*.32,IRIS,(.32+.59*wave)*k);
                    pen.thread(a,b,.019+.061*wave,.018+.056*wave,RIM,k*(.42+.53*wave));
                    if (i%3 == 1) {
                        P fly = a.add(s*.68,.31*sin(turn*2),.21*cos(turn));
                        pen.thread(fly,b,0,.033,RIM,.80*k*billow);
                    }
                }
                a=b;
            }
        }
    }

    /** Overlapping shadows fold over the shoulders, then stitch down toward the forepaws. */
    private void carapace(int s, P shoulder, double t, double drop) {
        for (int i=0; i<5; i++) {
            double start = ROOT+3.86*i+(s<0 ? 1.16 : 0);
            double grow = ease(start,start+10,t);
            double k = grow*(1-ease(start+13,SWALLOW+5,t));
            if (k < .005) continue;
            double close = ease(start+3,start+13,t);
            double u = i*.25;
            P base = shoulder.add(-s*(.35-.32*u),.55-1.52*u,.48+.48*u);
            P joint = base.add(s*(1.22-.69*close),.56-.61*u-.42*close,-.27+.46*close);
            P tip = base.add(s*(1.67-1.13*close),.91-.95*u-.70*close,-.85+.94*close);
            P under = base.add(-s*.12,-.54,.10);
            P end = base.to(tip,grow);
            joint=base.to(joint,grow);
            pen.tri(base,joint,under,SOOT,.21*k,.94*k,.04*k);
            pen.tri(joint,end,under,WASH,.88*k,.38*k,.06*k);
            pen.thread(base,joint,.061,.035,IRIS,k);
            pen.thread(joint,end,.045,0,RIM,.96*k);
            pen.thread(under,joint,0,.017,RIM,k*.72);
        }
        double flight = ease(LOWER-3,SWALLOW+1,t);
        if (flight<=.001 || t>=SWALLOW+5) return;
        P start=shoulder.add(s*.30,.18,.36);
        P paw=p(s*(1.87-.75*drop),.20+.40*(1-drop),1.22);
        P last=start;
        for (int j=1; j<=14; j++) {
            double u=flight*j/14, bend=sin(u*PI), a=u*6.3-1.3;
            P here=start.to(paw,u).add(s*.51*bend*cos(a),.072*bend,.44*bend*sin(a)+.18);
            double flash=exp(-28*sq(flight-u))*(1-ease(SWALLOW-2,SWALLOW+5,t));
            pen.thread(last,here,.16,.15,IRIS,flash*.52);
            pen.thread(last,here,.059,.022,GLINT,flash*.94);
            last=here;
        }
    }

    /** A single pulse passes along each of the three tail roots, in birth order. */
    private void tail(int branch, double t) {
        double t0=LOWER+(branch==0 ? 0 : branch<0 ? 2.3 : 4.1);
        double tip=ease(t0,SWALLOW+1,t), fade=1-ease(SWALLOW-2,SWALLOW+5,t);
        if (tip <= .001 || fade<=.001) return;
        P root=p(0,1.65+.49*(1-ease(LOWER,SWALLOW,t)),-1.50);
        P last=root;
        for (int i=1;i<=15;i++) {
            double u=tip*i/15, curl=sin(u*PI), hook=ease(.64,1,u);
            P end=branch==0
                    ? root.add(.57*hook-.18*curl,2.39*u,-1.62*curl-1.06*u)
                    : root.add(branch*(3.12*u+.12*curl),(.87+.36*branch)*ease(.12,.88,u)+.41*hook,
                              -1.04*curl-.79*u);
            double k=fade*ease(0,.31,u)*(.21+.79*exp(-24*sq(tip-u)));
            pen.thread(last,end,.40,.31,SOOT,k*.76);
            pen.thread(last,end,.19,.14,IRIS,k*.80);
            pen.thread(last,end,.064,.039,RIM,k);
            if (i%3==0) {
                P flick=end.add(branch*.49+.15,.41+.13*cos(i),-.26);
                pen.thread(end,flick,.048,0,RIM,k*.68);
            }
            last=end;
        }
    }

    /** The last warm filament disappears. A low, tightening pool holds a beat before contact. */
    private void compress(double t) {
        double k = ease(SWALLOW-6,SWALLOW+2,t);
        double seal = ease(SWALLOW-4,SWALLOW+3,t);
        double warm = ease(SWALLOW-6,SWALLOW-3,t)*(1-seal);
        for (int side=-1;side<=1;side+=2) {
            P core=p(0,1.34,.53);
            P tip=core.add(side*.59*(1-seal),side*.64*(1-seal),.08);
            pen.thread(tip,core,0,.16,0xe68542,warm*.62);
            pen.thread(tip,core,0,.038,0xffe8b7,warm*.97);
        }
        double r=3.82-2.08*ease(SWALLOW-5,LAND-4,t);
        P centre=p(0,.042,0);
        for (int i=0;i<32;i++) {
            double a=TAU*i/32,b=TAU*(i+1)/32;
            P start=radial(a,r,.056), end=radial(b,r,.056);
            pen.tri(centre,start,end,SOOT,.89*k,.51*k,.51*k);
            double reach=grain(seed,61+i);
            P spike=radial(b-.23,r+.32+1.78*reach*(1-seal),.10+.34*(1-seal));
            pen.tri(start,end,spike,SOOT,.78*k,.88*k,0);
            if (i%3!=0) pen.thread(start,spike,.04,0,IRIS,k*(.27+.65*(1-seal)));
        }
    }

    private static P radial(double angle,double r,double height) {
        return p(sin(angle)*r,height,cos(angle)*r);
    }
    private P ripple(int i,double r,double swell) {
        double a=TAU*i/56;
        return radial(a,r*(1+.053*sin(3*a)+.029*sin(7*a+.36)),
                .082+.19*swell*sq(cos(a*4+.39)));
    }

    /** The wave is low, irregular and broken. The flecks originate at four planted paws. */
    private void touchdown(double after) {
        double age=after/(END-LAND), u=1-sq(1-age);
        double fade=1-ease(.23,1,age);
        double r=1.68+12.5*u;
        double swell=1-ease(.08,.77,age);
        P a=ripple(0,r,swell);
        for(int i=0;i<56;i++) {
            double angle=TAU*i/56;
            double tooth=grain(seed,140+i);
            P b=ripple(i+1,r,swell);
            P inner=radial(angle-.09,r*(.78-.17*tooth),.054);
            pen.tri(a,b,inner,SOOT,fade*.92,fade*.94,0);
            P fleck=radial(angle+.14,r+.24+.8*tooth,.06+.58*tooth*swell);
            pen.tri(a,b,fleck,WASH,fade*.89,fade*.39,0);
            pen.thread(a,b,.18,.18,IRIS,fade*.66);
            if (tooth>.15) {
                pen.thread(a,b,.062,.047,RIM,fade*.95);
                pen.thread(a,fleck,.088,0,IRIS,fade*.85);
            }
            if (tooth>.47) pen.thread(inner,a,0,.054,IRIS,fade);
            a=b;
        }
        for (int j=0;j<32;j++) {
            int s=(j&1)==0 ? 1 : -1;
            boolean fore=(j&2)==0;
            double angle=s*(.22+2.52*grain(seed,206+j));
            double d=grain(seed,271+j);
            double head=u*(1.16+2.87*d);
            double lift=4*age*(1-age)*(.45+1.06*grain(seed,334+j));
            P foot=p(s*(fore ? 1.12 : .75),.076,fore ? 1.22 : -1.16);
            P tip=foot.add(sin(angle)*head,lift,cos(angle)*head);
            P edge=tip.add(-s*.14,.095,.06);
            P heel=foot.to(tip,.51+.30*d);
            pen.tri(heel,edge,tip,SOOT,0,.83*fade,.94*fade);
            pen.thread(heel,tip,0,.061,j%4==0 ? GLINT : IRIS,fade);
        }
    }
}
