package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static java.lang.Math.*;

/**
 * Stateless brushwork for the second cut. Floor silhouettes, open seams and
 * inward teeth carry the information even in greyscale. Amber is hers; the void never gets it.
 * The shape functions also run against a headless vertex sink for footprint and cost tests.
 */
final class BlackFoxSecondCutInk {
    private static final int INK = 0x090819, INDIGO = 0x38255f, IRIS = 0x8853d2,
            VIOLET = 0xc395ff, EDGE = 0xebdcff, STEEL = 0xb7dbff, WHITE = 0xfff9ee,
            AMBER = 0xff9953, HONEY = 0xffd482, LIGHT = 0xffefc0;
    interface Vertex { void put(float x, float y, float z, int argb); }

    private final Vertex sink;
    private final double ox, oy, oz, co, si;
    private final P eye;

    BlackFoxSecondCutInk(Vertex sink, double ox, double oy, double oz, double yaw) {
        this.sink = sink;
        this.ox = ox; this.oy = oy; this.oz = oz;
        co = cos(yaw); si = sin(yaw);
        eye = p(localX(-ox, -oz, yaw), -oy, localZ(-ox, -oz, yaw));
    }

    record P(double x, double y, double z) {
        P add(double dx, double dy, double dz) { return p(x + dx, y + dy, z + dz); }
        P to(P q, double f) { return add((q.x - x) * f, (q.y - y) * f, (q.z - z) * f); }
        double distance(P q) { return sqrt(sq(x - q.x) + sq(y - q.y) + sq(z - q.z)); }
    }
    static P p(double x, double y, double z) { return new P(x, y, z); }
    static double sq(double x) { return x * x; }
    static double ease(double a, double b, double t) {
        double x = clamp((t - a) / (b - a), 0, 1);
        return x * x * (3 - 2 * x);
    }
    private void vertex(P v, int rgb, double alpha) {
        sink.put((float)(ox + v.x * co - v.z * si), (float)(oy + v.y), (float)(oz + v.z * co + v.x * si),
                rgb | (int)(clamp(alpha, 0, 1) * 255 + .5) << 24);
    }
    void tri(P a, P b, P c, int color, double aa, double ab, double ac) {
        if (max(aa, max(ab, ac)) < .004) return;
        vertex(a, color, aa); vertex(b, color, ab); vertex(c, color, ac);
    }
    private void quad(P a, P b, P c, P d, int color, double start, double end) {
        tri(a, b, c, color, start, start, end);
        tri(a, c, d, color, start, end, end);
    }
    private void floor(double x0, double x1, double z0, double z1, int color, double start, double end) {
        quad(p(x0,.049,z0), p(x1,.049,z0), p(x1,.049,z1), p(x0,.049,z1), color, start, end);
    }
    /** Ground strokes lie flat. Airborne cords orient only their width toward the viewer. */
    private void brush(P a, P b, double start, double end, int color, double alpha, boolean ground) {
        if (alpha < .004) return;
        double x = b.x - a.x, y = b.y - a.y, z = b.z - a.z;
        double nx = -z, ny = 0, nz = x;
        if (!ground) {
            double u = eye.x - a.x, v = eye.y - a.y, w = eye.z - a.z;
            nx = y*w - z*v; ny = z*u - x*w; nz = x*v - y*u;
            // Never draw a sheet across the local camera as a cord or shell passes it.
            double near = clamp((u*x + v*y + w*z) / max(1e-9, x*x + y*y + z*z), 0, 1);
            alpha *= ease(.14, .69, a.to(b, near).distance(eye));
        }
        double inv = .5 / max(1e-8, sqrt(nx*nx + ny*ny + nz*nz));
        start *= inv; end *= inv;
        quad(a.add(nx*start,ny*start,nz*start), a.add(-nx*start,-ny*start,-nz*start),
             b.add(-nx*end,-ny*end,-nz*end), b.add(nx*end,ny*end,nz*end), color, alpha, alpha);
    }
    private void ground(double x, double z, double xx, double zz, double width, int color, double alpha) {
        brush(p(x,.068,z), p(xx,.068,zz), width, width, color, alpha, true);
    }
    void thread(P a, P b, double w, double tip, int color, double k) {
        brush(a,b,w,tip,color,k,false);
    }

    /** Her wrist cuts across the arc. The ink under her feet holds the pose, then cuts along the lane. */
    void duet(double t) {
        if (t < 0 || t >= DUET_SECOND + 11) return;
        double hit = t - DUET.impact, echo = t - DUET_SECOND;
        double fan = (.47 + .53 * ease(0, 5, t)) * (1 - ease(0, 3, hit));
        double lane = (.55 + .45 * ease(-4, 1, hit)) * (1 - ease(0, 4, echo));
        double len = DUET_LENGTH, w = DUET_HALF;
        if (fan > .003) {
            P root = p(0,.043,0);
            P previous = arc(-DUET_ANGLE, DUET_RANGE, .043);
            for (int i = 1; i <= 32; i++) {
                double angle = DUET_ANGLE * (i / 16. - 1);
                P here = arc(angle, DUET_RANGE, .043);
                tri(root, previous, here, STEEL, .08*fan, .30*fan, .30*fan);
                brush(previous, here,.17,.17, STEEL,.25*fan,true);
                brush(previous, here,.055,.055, WHITE,.96*fan,true);
                previous = here;
            }
            for (int s = -1; s <= 1; s += 2)
                brush(root, arc(s * DUET_ANGLE, DUET_RANGE, .043), .025,.077, STEEL,fan,true);
        }
        if (lane > .003) {
            floor(-w,w,0,len,INK,.80*lane,.56*lane);
            double converge = ease(DUET.impact,DUET_SECOND,t);
            for (int s = -1; s <= 1; s += 2) {
                double edge = s*w;
                ground(edge,0,edge,len,.08,IRIS,.64*lane);
                ground(edge,0,edge,len,.024,VIOLET,.91*lane);
                // A ragged ink wash inside a fixed, sharp footprint, not moving side walls.
                for (int i = 0; i < 19; i++) {
                    double a = len*i/19, b = len*(i+1)/19;
                    double jag = .11+.28*sq(sin(8.6*i+s))+.08*cos(.27*t-i);
                    double lift = .13*sq(sin(i*2.93+s+.09*t))*converge;
                    P lo = p(edge,.068,a), hi = p(edge,.068,b);
                    P torn = p(edge-s*jag,.068+lift,min(len,b+.25));
                    quad(lo,hi,torn,p(edge-s*jag*.37,.067,a),IRIS,.75*lane,0);
                    if ((i+s)%3==0) {
                        brush(lo,torn,.051,0,EDGE,.89*lane,true);
                        tri(lo,p(edge-.08*s,.07,b),p(edge-.83*s,.065,min(len,b+.96)),VIOLET,.13*lane,.38*lane,0);
                    }
                }
                // The centre slit opens and brightens. Both ends remain in the original plane.
                double z0 = .18+2.9*(1-converge);
                P lo = p(.016*s,.093,z0), hi = p(.011*s,.093,len-.04);
                double width = .14+.51*(1-converge);
                quad(lo,hi,hi.add(s*width,0,0),lo.add(s*width*.46,0,0),IRIS,.47*lane,0);
                brush(lo,hi,.038,.012,EDGE,lane*(.16+.76*converge),true);
            }
            ground(-w,0,w,0,.024,VIOLET,lane);
            ground(-w,len,w,len,.036,EDGE,.94*lane);
            heldShadow(lane * ease(2,10,t));
        }
        if (hit >= -2 && hit < 7) wrist(hit);
        if (echo >= 0) split(echo);
    }
    private static P arc(double angle, double radius, double y) {
        return p(sin(angle)*radius,y,cos(angle)*radius);
    }
    private void heldShadow(double k) {
        if (k < .01) return;
        // Tip the ears towards the caster; the face looks out along the second cut.
        P chin = p(0,.097,4.34), bridge = p(0,.097,2.59);
        for (int s = -1; s <= 1; s += 2) {
            P ear = p(s*.76,.097,1.56+.09*s), cheek = p(s*.59,.097,3.3);
            P brow = p(s*.38,.097,2.85), crest = p(s*.88,.097,2.69);
            P arm = p(s*.92,.095,1.84), root = p(s*.12,.095,.11);
            quad(root,arm,cheek,bridge,INDIGO,.22*k,.71*k);
            tri(bridge,ear,cheek,INK,k,k,k);
            tri(cheek,bridge,chin,INK,k,k,k);
            tri(crest,brow,chin,INK,k,k,k);
            tri(ear,brow,cheek,IRIS,.92*k,.37*k,0);
            tri(ear,brow,p(s*.64,.099,2.61),EDGE,.92*k,0,.46*k);
            tri(brow,cheek,p(s*.107,.102,3.49),IRIS,0,.52*k,.92*k);
            brush(p(.112*s,.105,3.48),p(.58*s,.105,3.18),.14,.022,EDGE,.98*k,true);
            brush(crest,chin,.061,0,VIOLET,.89*k,true);
            tri(crest,arm,p(s*.92,.099,4.78),IRIS,.46*k,0,.15*k);
            brush(arm,root,.04,.012,VIOLET,.36*k,true);
        }
        // One stroke projects beyond the muzzle, like a blade held an instant too long.
        brush(p(-.58,.107,4.19),p(.75,.107,6.14),.15,0,IRIS,.87*k,true);
        brush(p(-.33,.111,4.48),p(.75,.111,6.14),.063,0,WHITE,.79*k,true);
    }
    private void wrist(double hit) {
        double k = ease(-2,0,hit)*(1-ease(1,7,hit));
        double end = ease(-2,1,hit);
        for (int i = 0; i < 26; i++) {
            double u = end*i/26, v = end*(i+1)/26;
            double a = DUET_ANGLE*(2*u-1), b = DUET_ANGLE*(2*v-1);
            P l = arc(a,DUET_RANGE-.11,1.34-.85*u);
            P r = arc(b,DUET_RANGE-.11,1.34-.85*v);
            double band = .18+.44*sin(u*PI);
            quad(l,r,arc(b,DUET_RANGE-.11-band,r.y+.17),arc(a,DUET_RANGE-.11-band,l.y+.17),
                    STEEL,.50*k,.02*k);
            thread(l,r,.055,.055,WHITE,.95*k);
            if (i%3!=1) {
                P streak = arc(a-.03, DUET_RANGE-.31,.84-.42*u);
                P endTip = arc(b-.32,DUET_RANGE-.18,.88-.42*v);
                thread(streak,endTip,.045,0,STEEL,.57*k);
            }
        }
    }
    private void split(double after) {
        double k = 1 - ease(.6,11,after);
        double rise = .23+.77*ease(0,2,after);
        for (int i = 0; i < 13; i++) {
            double z0 = i*DUET_LENGTH/13, z1 = (i+1)*DUET_LENGTH/13;
            double h = rise*(.34+.54*sin(i*PI/13)+.27*sin(i*4.319));
            P a = p(0,.083,z0), b = p(0,.083,z1), c = p(.26*h,h,min(DUET_LENGTH,z1+.24));
            tri(a,b,c,INK,.9*k,.84*k,.31*k);
            thread(a,c,.067,0,VIOLET,.89*k);
        }
        ground(0,0,0,DUET_LENGTH,.29,IRIS,.63*k);
        ground(0,0,0,DUET_LENGTH,.075,EDGE,k);
    }

    /** Two irregular, continuously inward wakes. No random respawn and no particle entities. */
    void feed(BlackFoxShadowPattern stage, double t, double clock) {
        double k = switch (stage) {
            case UNBOUND -> ease(BlackFoxPossessionBeat.INTAKE,BlackFoxPossessionBeat.FORCE,t);
            case OPEN -> 1-ease(5,15,t)+ease(OPEN.length-14,OPEN.length,t);
            case RELEASE -> 0;
            case DEVOUR -> 1-ease(BlackFoxVoidBeat.ROOT,BlackFoxVoidBeat.LOWER,t);
            default -> 1;
        };
        if (k < .004) return;
        for (int s = -1; s <= 1; s += 2) {
            P a = plume(s,0,clock);
            for (int i = 1; i <= 20; i++) {
                double start = (i-1)/20., u = i/20.;
                P b = plume(s,u,clock);
                double phase = TAU*(u*2-clock/(s < 0 ? 48 : 60.)+s*.17);
                double surge = sq(sq(max(0,cos(phase))));
                double alpha = k*ease(0,.24,u);
                P coatA = coat(a,s,start,clock), coatB = coat(b,s,u,clock);
                // Use common edges between samples, so fast bends don't leave holes in the flow.
                quad(a,b,coatB,coatA,INK,.86*alpha,0);
                quad(a,b,coatB.to(b,1.58),coatA.to(a,1.58),IRIS,(.34+.18*surge)*alpha,0);
                quad(a,b,coatB.to(b,.83),coatA.to(a,.83),VIOLET,(.48+.32*surge)*alpha,.034*alpha);
                if (surge > .01) {
                    P flareA = coatA.to(a,.34), flareB = coatB.to(b,.29);
                    thread(a,b,.066,.028,EDGE,surge*.69*alpha);
                    thread(flareA,flareB,.054,.005,IRIS,surge*.67*alpha);
                }
                if (i%4==1) {
                    double end = min(1,u+.24);
                    P wisp = coatA.add(s*.23,.54*cos(i*2.6+s),-.12);
                    P target = plume(s,end,clock);
                    tri(wisp,coatB,target,IRIS,0,.43*alpha,0);
                    thread(wisp,target,.046,0,VIOLET,.41*alpha);
                }
                a = b;
            }
        }
    }

    private static P coat(P a, int s, double u, double clock) {
        double w = .17 + sin(PI*u)*(.59 + .26*sin(18*u+s-clock*TAU/48));
        return a.add(s*w*.29,w,w*.32*cos(u*8+s));
    }

    private static P plume(int s, double u, double clock) {
        double f = 1-u, sway = sin(PI*u);
        double wave = u*9+s*2.3-clock*TAU/120;
        return p(s*(1.35+f*(5.41+s*.61)+sway*.19*sin(wave)),
                2.55+f*(1.68+s*.73)+sway*(1.36*sin(u*6.7+.53*s)-.25*cos(wave*1.5)),
                -.63-3.21*f+.75*sway*cos(wave));
    }

    /** The old half-field remains safe. Only the two remaining side panels can close. */
    void divert(BlackFoxShadowPattern stage, double t, boolean knot, double facing, double clock) {
        if (stage == OPEN) {
            if (t < 20) {
                cords(facing,clock,t);
                unpick(t);
            }
            return;
        }
        if (t < 0 || t >= DIVERT.impact + 12) return;
        double beat = t - DIVERT.impact, turn = t - DIVERT_TURN;
        double k = (.48+.52*ease(0,9,t))*(1-ease(0,8,beat));
        double gap = turn < 0 ? 0 : LANE_HALF;
        for (int s = -1; s <= 1; s += 2) {
            double inside = s*gap, end = s*ARENA_EDGE;
            floor(inside,end,MAW_SEAM,ARENA_EDGE,INDIGO,k*.43,k*.24);
            floor(inside,end,MAW_SEAM,ARENA_EDGE,IRIS,k*.18,k*.27);
            // Pigment pools along the broken seam; no violet crosses into the opened lane.
            for (int i=0;i<10;i++) {
                double z = MAW_SEAM+(ARENA_EDGE-MAW_SEAM)*i/10;
                double next = MAW_SEAM+(ARENA_EDGE-MAW_SEAM)*(i+1)/10;
                double width = .42+1.76*sq(sin(i*1.17+s*.32+t*TAU/96));
                P a = p(inside,.055,z), b = p(inside,.055,next);
                P fringe = p(inside+s*width,.075,min(ARENA_EDGE,next+1.61));
                tri(a,b,fringe,IRIS,.47*k,.74*k,0);
                tri(b,fringe,p(inside+s*(width+.45),.066,next-.33),INK,.76*k,0,.05*k);
                brush(a,fringe,.079,0,VIOLET,.58*k,true);
            }
            ground(inside,MAW_SEAM,end,MAW_SEAM,.14,VIOLET,k);
            ground(end,MAW_SEAM,end,ARENA_EDGE,.104,VIOLET,k*.8);
            ground(inside,ARENA_EDGE,end,ARENA_EDGE,.08,VIOLET,k*.8);
            // Inward fangs remain strictly outside the opening, even on the impact frame.
            double closing = 1 - ease(-42,0,beat);
            for (int i = 0; i < 9; i++) {
                double z = MAW_SEAM+.33+2.51*i;
                double x = s*(gap+.05+closing*(6.39+.77*sin(i*2.07+s)));
                double length = 2.36+.75*sin(i*5.3+s);
                double h = .062+(.38+.13*sin(i*3.14+s)+.24*cos(i*4.8))*ease(-8,0,beat);
                P tip = p(x,h,z+1.01);
                P back = p(x+s*length,.058,z+.13);
                tri(tip,back,p(x+s*length*.68,.056,z+1.89),INK,.86*k,.29*k,0);
                brush(tip,back,.098,0,VIOLET,.85*k,true);
                brush(tip,p(x+s*length*.69,.062,z+1.64),.045,0,EDGE,.57*k,true);
            }
        }
        if (turn < 0) return;
        path(k,turn);
        if (turn < 9) {
            // She pivots the second cut downward instead of letting it catch us.
            double a = 1-ease(2,9,turn);
            P origin = p(-.54,1.85,.41), end = p(.54,.084,5.1);
            thread(origin,end,.37,.034,AMBER,.34*a);
            thread(origin,end,.084,.01,LIGHT,.98*a);
        }
        if (beat >= 0 && beat < 10) clap(beat);
        if (knot && beat < 0) {
            cords(facing,clock,-1);
            loop(clock);
        }
    }
    private void path(double k, double turn) {
        if (k < .003) return;
        // Converging pinions, not chevrons across the entire lane. The walkable centre stays clear.
        floor(-LANE_HALF, LANE_HALF, MAW_SEAM, ARENA_EDGE, INK,.41*k,.29*k);
        for (int s = -1; s <= 1; s += 2) {
            double edge = s*LANE_HALF;
            ground(edge,MAW_SEAM,edge,ARENA_EDGE,.17,AMBER,.35*k);
            ground(edge,MAW_SEAM,edge,ARENA_EDGE,.051,LIGHT,.99*k);
            for (int i = 0; i < 7; i++) {
                double z = KNOT_Z+.7+2.93*i;
                double wave = .65+.28*cos(TAU*(i*.27+turn/32));
                P tip = p(s*1.12,.084,z);
                brush(tip,p(s*1.69,.084,z+1.1),.096,.014,HONEY,k*wave,true);
                brush(tip,p(s*1.25,.084,z+.82),.059,0,LIGHT,k*wave,true);
            }
        }
        if (turn < 12) {
            double nose = MAW_SEAM+(ARENA_EDGE-MAW_SEAM)*ease(0,10,turn);
            brush(p(0,.088,MAW_SEAM),p(0,.088,nose),.26,.035,LIGHT,.96*(1-ease(3,12,turn)),true);
        }
    }
    private void clap(double beat) {
        double k = 1-ease(0,10,beat);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 8; i++) {
            double z = MAW_SEAM+i*2.82;
            P a = p(s*(LANE_HALF+.12),.11,z+1.28);
            P b = p(s*(LANE_HALF+1.5+.75*sin(i*3.14+s)),.92+.61*cos(i*2.3+s),z+.36);
            P c = p(s*(LANE_HALF+2.65),.08,z+2.4);
            tri(a,b,c,INK,.63*k,.03*k,.36*k);
            thread(a,b,.11,0,EDGE,k);
        }
    }
    private static P knot() { return p(0,KNOT_Y,KNOT_Z); }

    /** Each strand runs from the real knot to the moving shoulder, not to the camera or target. */
    private void cords(double facing, double clock, double cut) {
        if (cut >= 16) return;
        double begin = cut < 0 ? 0 : ease(0,16,cut);
        double k = cut < 0 ? 1 : 1-ease(10,16,cut);
        for (int s = -1; s <= 1; s += 2) {
            P shoulder = p(s*1.35*cos(facing)+.63*sin(facing),2.55,s*1.35*sin(facing)-.63*cos(facing));
            P previous = threadAt(s,begin,clock,shoulder);
            for (int i = 1; i <= 16; i++) {
                double u = begin+(1-begin)*i/16;
                P q = threadAt(s,u,clock,shoulder);
                double pulse = sq(max(0,cos(TAU*(u-clock/40+s*.12))));
                double width = .081+.043*pulse;
                thread(previous,q,width*1.55,width*1.47,INK,k*.92);
                thread(previous,q,width,width*.87,IRIS,k*.86);
                thread(previous,q,.023,.019,EDGE,k*(.48+.45*pulse));
                if (cut >= 0 && i <= 4) {
                    thread(previous,q,.115/i,.082/i,HONEY,.98*k);
                    if (i == 1) thread(previous,previous.add(s*.56,.32,-.18),.091,0,LIGHT,k);
                }
                previous = q;
            }
        }
    }
    private static P threadAt(int s, double u, double clock, P shoulder) {
        double slack = sin(PI*u);
        return knot().to(shoulder,u).add(s*slack*(.43+.07*cos(u*9-clock*TAU/48)),
                -slack*(.32+.08*sin(u*11-clock*TAU/40)),0);
    }
    private void loop(double clock) {
        // Two satin folds and free ends around a dark centre; from the side the cords stay legible.
        double pulse = .5+.5*cos(clock*TAU/32);
        P at = knot();
        for (int s = -1; s <= 1; s += 2) {
            P last = at, edge = at;
            for (int i = 1; i <= 14; i++) {
                double a = i*PI/14, bulge = sin(a);
                P q = at.add(s*(.49+.036*pulse)*bulge,.24*sin(2*a)+.17*bulge,
                        s*.18*sin(2*a)+.15*bulge);
                P outer = q.add(.049*s*bulge,.066*cos(2*a),-.043);
                quad(last,q,outer,edge,AMBER,.89,.25);
                thread(last,q,.084,.080,INK,.93);
                thread(last,q,.043,.030,HONEY,.96);
                last = q;
                edge = outer;
            }
            P tip = at.add(s*(.34+.051*cos(clock*TAU/60)),-.53,.15);
            P mid = at.add(s*.15,-.43,.107);
            tri(at,tip,mid,AMBER,.96,.52,.81);
            thread(at,tip,.073,.014,HONEY,.93);
            thread(mid,tip.add(-.08*s,-.11,-.04),.051,0,WHITE,.82);
            P top = at.add(0,.37,.19), bottom = at.add(0,-.32,.21), side = at.add(s*.22,0,.25);
            tri(top,side,bottom,INK,.99,.97,.96);
            thread(top,side,.056,.038,LIGHT,.94);
            thread(side,bottom,.034,.027,HONEY,.95);
        }
        P a = at.add(-.12,-.18,.29), b = at.add(.12,.18,.29);
        thread(a,b,.21,.17,AMBER,.21+.24*pulse);
        thread(a,b,.068,.029,WHITE,1);
    }
    private void unpick(double t) {
        double push = ease(0,15,t), k = 1-ease(1,19,t);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 6; i++) {
                double z = KNOT_Z+(i-2)*.35;
                double x = s*(.18+push*(1.2+.94*sin(i*4.8+s)));
                P a = p(x,KNOT_Y+.44*cos(i*2.1+s)+push*.8,z-push*1.8);
                thread(a,a.add(-s*(.22+.26*push),-.21,.17),.047,0,i%3 == 0 ? WHITE : HONEY,k);
                P bend = a.add(-s*.18,-.23,.06);
                tri(a,bend,a.add(s*.397,.15,-.11),HONEY,.71*k,0,.06*k);
            }
            double edge = LANE_HALF+push*3;
            brush(p(s*.13,.09,KNOT_Z),p(s*edge,.09,KNOT_Z+6*push),.11,.012,HONEY,.57*k,true);
        }
    }

    /** Mirror the diagonal in the model without covering the slit that the player can actually strike. */
    void breach(double t) {
        if (t < MARK_START || t >= MARK_END) return;
        double breath = .5 + .5*cos((t - MARK_START)*TAU/18);
        P centre = p(0,MARK_Y,MARK_Z+.035);
        for (int s = -1; s <= 1; s += 2) {
            P end = centre.add(s*MARK_HALF_X,s*MARK_HALF_Y,0);
            P tip = end.add(s*(.071+.16*breath),s*(.053+.12*breath),.02);
            // The physical split in the muzzle owns the centre. Only glint at its fraying edges.
            thread(centre.to(end,.82),end,0,.018,HONEY,.52+.26*breath);
            thread(end,tip,.024,0,LIGHT,.62+.22*breath);
            thread(end,end.add(-s*.113,s*.031,.024),.016,0,HONEY,.66);
            thread(end,end.add(.009,-s*.104,.03),.013,0,HONEY,.74);
        }
    }

    /** The mark cracks outwards, peels to either side and clears her face before rescue. */
    void rescue(double t) {
        if (t < 0 || t > BlackFoxVoidBeat.RESCUE + 4) return;
        double cut = ease(0,4,t), peel = ease(3,BlackFoxVoidBeat.RESCUE,t);
        double k = 1-ease(5,BlackFoxVoidBeat.RESCUE+4,t);
        P centre = p(0,MARK_Y,MARK_Z+.058);
        for (int s = -1; s <= 1; s += 2) {
            P start = centre.add(s*peel*1.85,-s*peel*.23,0);
            P end = start.add(s*(MARK_HALF_X+1.12*cut),s*(MARK_HALF_Y+.62*cut),-.19);
            thread(start,end,.19,.012,AMBER,.46*k);
            thread(start,end,.053,.002,WHITE,k);
            for (int i = 0; i < 5; i++) {
                double reach = ease(i*.72,i*.72+4,t);
                double side = i%2 == 0 ? s : -s;
                double height = reach*(.29+.34*sq(sin(i*4.11+s)));
                P root = start.to(end,.083+i*.18+.053*sin(i*4.5+s));
                P joint = root.add(side*.19*reach,-side*height*.51,.021);
                P tip = joint.add(s*(.09+.22*cos(i*4.3))*reach,-side*height*.81,-reach*.088);
                thread(root,joint,.039,.022,HONEY,k);
                thread(joint,tip,.022,0,LIGHT,k);
                if (i%2==0) {
                    thread(joint,joint.add(.29*s*reach,-.04*side,.05),.016,0,HONEY,.92*k);
                    tri(joint,tip,root.add(.32*s,.05,-.13),AMBER,.42*k,0,.04*k);
                }
                if (t > 3) {
                    P shard = joint.add(s*(.12+.72*peel),sin(i*2.45)*.82*peel,peel*.35);
                    tri(shard,shard.add(s*.51,-side*.15,-.25),shard.add(s*.16,.37,-.02),
                            INDIGO,.61*k,0,.23*k);
                    thread(shard,shard.add(s*.32,-side*.12,-.16),.032,0,HONEY,.83*k);
                }
            }
        }
    }
}
