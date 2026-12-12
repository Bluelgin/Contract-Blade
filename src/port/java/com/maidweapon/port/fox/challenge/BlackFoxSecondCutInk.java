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

    private record P(double x, double y, double z) {
        P add(double dx, double dy, double dz) { return p(x + dx, y + dy, z + dz); }
        P to(P q, double f) { return add((q.x - x) * f, (q.y - y) * f, (q.z - z) * f); }
        double distance(P q) { return sqrt(sq(x - q.x) + sq(y - q.y) + sq(z - q.z)); }
    }
    private static P p(double x, double y, double z) { return new P(x, y, z); }
    private static double sq(double x) { return x * x; }
    private static double ease(double a, double b, double t) {
        double x = clamp((t - a) / (b - a), 0, 1);
        return x * x * (3 - 2 * x);
    }
    private void vertex(P v, int rgb, double alpha) {
        sink.put((float)(ox + v.x * co - v.z * si), (float)(oy + v.y), (float)(oz + v.z * co + v.x * si),
                rgb | (int)(clamp(alpha, 0, 1) * 255 + .5) << 24);
    }
    private void tri(P a, P b, P c, int color, double aa, double ab, double ac) {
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
    private void thread(P a, P b, double w, double tip, int color, double k) {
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
            floor(-w,w,0,len,INK,.87*lane,.70*lane);
            for (int s = -1; s <= 1; s += 2) {
                double edge = s*w;
                floor(edge,edge*.61,0,len,IRIS,.44*lane,.27*lane);
                ground(edge,0,edge,len,.18,IRIS,.45*lane);
                ground(edge,0,edge,len,.066,VIOLET,lane);
                for (int i = 0; i < 5; i++) {
                    double z = .32 + i*1.52;
                    tri(p(edge,.071,z),p(edge,.071,z+.55),p(s*(w-.30),.071,z+.69),
                            EDGE,.70*lane,.92*lane,0);
                }
            }
            ground(-w,0,w,0,.055,VIOLET,lane);
            ground(-w,len,w,len,.058,EDGE,lane);
            heldShadow(lane * ease(2,10,t));
            // Both thin ticks close together; neither the locked yaw nor the footprint moves.
            double remain = 1 - ease(DUET.impact,DUET_SECOND,t);
            for (int s = -1; s <= 1; s += 2)
                brush(p(.12*s*remain,.076,.17), p(.89*s*remain,.076,len-.07),
                        .015,.04,EDGE,lane*(.23+.61*(1-remain)),true);
        }
        if (hit >= -2 && hit < 7) wrist(hit);
        if (echo >= 0) split(echo);
    }
    private static P arc(double angle, double radius, double y) {
        return p(sin(angle)*radius,y,cos(angle)*radius);
    }
    private void heldShadow(double k) {
        if (k < .01) return;
        // A painted silhouette, not another entity: shoulders, two tipped ears and a held blade.
        for (int s = -1; s <= 1; s += 2) {
            P ear = p(s*.48,.075,3.52 + .12*s);
            P cheek = p(s*.37,.075,2.52);
            P crown = p(0,.075,3.13);
            tri(cheek, ear, crown, INK,k,k,k);
            tri(cheek, crown, p(0,.075,2.21), INK,k,k,k);
            tri(cheek, ear, p(s*.41,.075,2.91), VIOLET,.13*k,.97*k,.39*k);
            tri(p(0,.075,2.73), p(.81*s,.075,2.13),p(.16*s,.075,.25),INDIGO,.7*k,k,0);
            tri(p(0,.075,2.51), p(.73*s,.075,2.08),p(0,.075,.14),INK,k,k,.33*k);
            brush(p(.11*s,.078,2.65),p(.33*s,.078,2.79),.053,0,EDGE,k,true);
        }
        brush(p(-.53,.08,1.8),p(.99,.08,4.13),.102,0,IRIS,k,true);
        brush(p(-.34,.08,2.1),p(.99,.08,4.13),.035,0,EDGE,k,true);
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
            case RELEASE, DEVOUR -> 0;
            default -> 1;
        };
        if (k < .004) return;
        for (int s = -1; s <= 1; s += 2) {
            P previous = plume(s,0,clock);
            for (int i = 1; i <= 21; i++) {
                double u = i/21.;
                P pos = plume(s,u,clock);
                double curl = sin(PI*u);
                double phase = TAU*(u*2-clock/(s < 0 ? 48 : 60.) + s*.17);
                double surge = sq(sq(max(0,cos(phase))));
                double alpha = k*ease(0,.23,u);
                double w = .083 + (.14+.062*sin(u*18+s)+surge*.06)*curl;
                thread(previous,pos,w*1.38,w*1.26,INK,.80*alpha);
                thread(previous,pos,w,w*.74,IRIS,(.24+.30*surge)*alpha);
                thread(previous.add(0,w*.4,0),pos.add(0,w*.37,0),w*.16,w*.12,VIOLET,(.41+.54*surge)*alpha);
                if (surge > .02) thread(previous,pos,.07,.042,EDGE,surge*.87*alpha);
                previous = pos;
            }
        }
    }
    private static P plume(int s, double u, double clock) {
        double f = 1-u, sway = sin(PI*u);
        double wave = u*10+s*2.3-clock*TAU/120;
        return p(s*(1.35 + f*(4.65 + s*.51) + sway*.34*sin(wave)),
                2.55 + f*(2.8 + s*.75) - sway*(1.33+.22*cos(wave*1.5)),
                -.63 - 2.41*f + .44*sway*cos(wave));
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
            floor(inside,end,MAW_SEAM,ARENA_EDGE,INDIGO,k*.74,k*.56);
            floor(inside,end,MAW_SEAM,ARENA_EDGE,IRIS,k*.27,k*.43);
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
            ground(edge,MAW_SEAM,edge,ARENA_EDGE,.28,AMBER,.40*k);
            ground(edge,MAW_SEAM,edge,ARENA_EDGE,.073,LIGHT,.99*k);
            for (int i = 0; i < 7; i++) {
                double z = KNOT_Z+.7+2.93*i;
                double wave = .65+.28*cos(TAU*(i*.27+turn/32));
                P tip = p(s*.94,.084,z);
                brush(tip,p(s*1.51,.084,z+1.1),.096,.014,HONEY,k*wave,true);
                brush(tip,p(s*1.1,.084,z+.82),.059,0,LIGHT,k*wave,true);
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
        // A folded cord with a hollow crossing; the slit at its heart echoes her blade.
        double pulse = .5+.5*cos(clock*TAU/32);
        P at = knot();
        for (int s = -1; s <= 1; s += 2) {
            P last = at;
            for (int i = 1; i <= 16; i++) {
                double a = i*PI/16, bulge = sin(a);
                P q = at.add(s*(.45+.04*pulse)*bulge,.34*sin(2*a)+.07*s*bulge,
                        s*.16*sin(2*a)+.18*bulge);
                thread(last,q,.143,.142,INK,.98);
                thread(last,q,.084,.080,AMBER,.91);
                thread(last,q,.027,.027,LIGHT,.97);
                last = q;
            }
            P a = at.add(s*.12,s*.51,0);
            thread(a,at.add(-s*.16,s*.25,0),.105,0,HONEY,.94);
            thread(a,at.add(0,s*.27,s*.29),.048,0,WHITE,.86);
        }
        P a = at.add(-.22,-.26,.19), b = at.add(.22,.26,.19);
        thread(a,b,.35,.26,AMBER,.22+.19*pulse);
        thread(a,b,.10,.062,WHITE,1);
    }
    private void unpick(double t) {
        double push = ease(0,15,t), k = 1-ease(1,19,t);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 7; i++) {
                double z = KNOT_Z+(i-2)*.58;
                double x = s*(.18+push*(1.2+.94*sin(i*4.8+s)));
                P a = p(x,KNOT_Y+.44*cos(i*2.1+s)+push*.8,z-push*1.8);
                thread(a,a.add(-s*(.38+.36*push),-.31,.32),.057,0,i%3 == 0 ? WHITE : HONEY,k);
            }
            double edge = LANE_HALF+push*6;
            brush(p(s*.13,.09,KNOT_Z),p(s*edge,.09,KNOT_Z+12*push),.16,.012,HONEY,.75*k,true);
        }
    }

    /** Mirror the diagonal in the model without covering the slit that the player can actually strike. */
    void breach(double t) {
        if (t < MARK_START || t >= MARK_END) return;
        double breath = .5 + .5*cos((t - MARK_START)*TAU/18);
        P centre = p(0,MARK_Y,MARK_Z+.035);
        for (int s = -1; s <= 1; s += 2) {
            P end = centre.add(s*MARK_HALF_X,s*MARK_HALF_Y,0);
            P tip = end.add(s*(.10+.14*breath),s*(.06+.11*breath),.02);
            thread(centre,end,.115,.06,AMBER,.32+.12*breath);
            thread(centre,end,.037,.019,LIGHT,.97);
            thread(end,tip,.051,0,WHITE,.82);
            thread(end,end.add(-s*.25,s*.054,.04),.042,0,HONEY,.9);
            thread(end,end.add(.009,-s*.22,.058),.034,0,HONEY,.92);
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
            thread(start,end,.27,.03,AMBER,.49*k);
            thread(start,end,.067,.002,WHITE,k);
            for (int i = 0; i < 5; i++) {
                double reach = ease(i*.72,i*.72+4,t);
                double side = i%2 == 0 ? s : -s;
                P root = start.to(end,.12+i*.18);
                P joint = root.add(side*.21*reach,-side*.33*reach,.065);
                P tip = joint.add(s*(.12+.27*cos(i*4.3))*reach,-side*.19*reach,-reach*.17);
                thread(root,joint,.056,.032,HONEY,k);
                thread(joint,tip,.032,0,LIGHT,k);
                if (t > 3) {
                    P shard = joint.add(s*(.12+.72*peel),sin(i*2.45)*.82*peel,peel*.35);
                    tri(shard,shard.add(s*.51,-side*.15,-.25),shard.add(s*.16,.37,-.02),
                            INDIGO,.61*k,0,.23*k);
                    thread(shard,shard.add(s*.51,-side*.15,-.25),.047,0,HONEY,k);
                }
            }
        }
    }
}
