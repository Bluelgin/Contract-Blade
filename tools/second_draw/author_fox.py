#!/usr/bin/env python3
"""Author two independent Bedrock fox rigs and their shared dye atlas. Python 3, no add-ons.
Coordinates are blocks (+Z forward, +Y up). Convert at export to the TLM 1.12 geometry convention.
"""
from math import atan2, degrees, hypot
from pathlib import Path
import json
import struct
import zlib

OUT = Path(__file__).resolve().parents[2] / 'src/port/resources/assets/maid_weapon'
# Ink/shadow, main tone, upper plane, edge. Last two tiles are reserved for the shared cut.
DYE = {
    'soot':    '090815 110e20 1c192e 2b2742',
    'pelt':    '121224 201d35 302c49 484264',
    'wave':    '1e1c36 30294d 46395f 645779',
    'ruff':    '24213f 413858 5b4f78 776a91',
    'quartz':  '463956 6c5c80 998aaa bcb4cc',
    'moon':    '807593 a899b6 d7cde0 f8edfa',
    'wisteria':'342443 593564 9a689e d39fd2',
    'thorn':   '20162d 412541 78355b b85380',
    'inside':  '070610 0b0818 0e0b1c 171023',
    'iris':    'ae5ace e093fe f7c2ff ffeaff',
    'halo':    '5d3b84 8156af b18ee3 e6caff',
    'pupil':   '1b0b2b 341849 532764 783990',
    'flint':   '17152c 2c2b45 4a4964 70728e',
    'claw':    '352d46 544561 8c7d9a ccc0db',
    'amber':   'ad5642 d5804b f9ba71 ffd797',
    'oath':    'ffa973 ffdb99 fff1bb fffdeb',
}
TILE, WIDTH, HEIGHT = 16, 128, 64
ORDER = list(DYE)
SIDES = [(-1, 'l'), (1, 'r')]
FACES = ('south', 'east', 'west', 'north', 'up', 'down')


def atlas():
    """First 16 tiles = brushed tufts, second 16 = lacquer."""
    ramp = {k: [bytes.fromhex(i) for i in v.split()] for k, v in DYE.items()}
    rows = []
    for y in range(HEIGHT):
        line = bytearray([0])
        for x in range(WIDTH):
            code = (y // TILE) * 8 + x // TILE
            ink, i, j = ORDER[code % 16], x % TILE, y % TILE
            if code < 16:
                stroke = (i + j // 3) % 16
                k = 2 if j < 3 else (0 if j >= 14 else 1)
                if j <= 1 and i in range(2, 13): k = 3 if j == 0 else 2
                if j < (3, 4, 6, 7, 5, 4, 3, 2, 2, 3, 5, 9, 7, 4, 3, 3)[stroke]: k = max(k, 2)
                if j >= (13, 12, 13, 14, 15, 13, 12, 12, 10, 11, 13, 14, 14, 14, 13, 12)[stroke]: k = 0
                if i == 0 and j not in (0, 1): k = min(k, 1)
            else:
                k = 2 if j < 7 else 1
                if j in (0, 1) or (i in (1, 2) and j < 5): k = 3
                if j > 13: k = 0
                if j == 7 and i < 9: k = 2
            if ink in ('iris', 'oath'): k = 3 if 2 <= j < 10 else (2 if 0 < j < 14 else 1)
            if ink == 'pupil': k = 0 if j < 13 else 2
            if ink == 'inside': k = int(j < 5)
            line.extend(ramp[ink][k])
        rows.append(line)

    def chunk(tag, buf):
        return struct.pack('>I', len(buf)) + tag + buf + struct.pack('>I', zlib.crc32(tag + buf))
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', WIDTH, HEIGHT, 8, 2, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b'')
    target = OUT / 'textures/entity/second_draw_fox.png'
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(png)


def vec(v):
    return [round(k, 5) if abs(k - round(k)) >= 1e-6 else int(round(k)) for k in v]


def uv(ink, flat=False):
    tile = ORDER.index(ink) + (16 if flat else 0)
    return {'uv': [tile % 8 * TILE, tile // 8 * TILE], 'uv_size': [TILE, TILE]}


class Rig:
    def __init__(self, name):
        self.name = name
        self.bones = {}
        self.bone('root', (0, 0, 0), None)

    def bone(self, name, pivot, parent='root'):
        assert name not in self.bones and (parent is None or parent in self.bones)
        x, y, z = pivot
        bone = {'name': name, 'pivot': vec((-16*x, 16*y, 16*z))}
        if parent: bone['parent'] = parent
        self.bones[name] = bone

    def box(self, bone, center, size, ink, rot=(0, 0, 0), *, top=None, under=None, face=None):
        x, y, z = center
        w, h, d = size
        assert min(size) > 0
        origin = vec(((-x-w/2)*16, (y-h/2)*16, (z-d/2)*16))
        data = {'origin': origin, 'size': vec(t*16 for t in size)}
        if any(rot):
            data['pivot'] = vec((-16*x, 16*y, 16*z))
            data['rotation'] = vec((-rot[0], -rot[1], rot[2]))
        uvmap = {}
        for side in FACES:
            shade = top if side == 'up' else under if side == 'down' else face if side == 'south' else None
            uvmap[side] = uv(shade or ink, min(size) < .09 or side in ('up', 'down'))
        data['uv'] = uvmap
        self.bones[bone].setdefault('cubes', []).append(data)

    def link(self, bone, start, end, width, depth, ink, *, overlap=.04, **params):
        mid = tuple((a+b)/2 for a, b in zip(start, end))
        x, y, z = (b-a for a, b in zip(start, end))
        size = (width, hypot(x, y, z) + overlap, depth)
        angles = (degrees(atan2(z, hypot(x, y))), 0, -degrees(atan2(x, y)))
        self.box(bone, mid, size, ink, angles, **params)

    def quill(self, bone, a, b, width, depth, ink, edge=None):
        joint = tuple(.27*x+.73*y for x, y in zip(a, b))
        self.link(bone, a, joint, width, depth, ink, top=edge or ink)
        self.link(bone, joint, b, width*.45, depth*.65, edge or ink, overlap=.02)

    def write(self):
        desc = dict(identifier='geometry.maid_weapon.second_draw_' + self.name, texture_width=WIDTH,
                    texture_height=HEIGHT,visible_bounds_width=12,visible_bounds_height=8,visible_bounds_offset=[0,3,0])
        doc = {'format_version':'1.12.0','minecraft:geometry':[dict(description=desc,bones=list(self.bones.values()))]}
        file = OUT / ('geo/second_draw_' + self.name + '.geo.json')
        file.parent.mkdir(parents=True, exist_ok=True)
        data = json.dumps(doc, separators=(',', ':')).encode() + b'\n'
        file.write_bytes(data)
        print(self.name,len(self.bones),'bones,',sum(len(b.get('cubes',[])) for b in self.bones.values()),
              'boxes,',len(data),'bytes,',len(zlib.compress(data)),'deflated')


def face(g, mask):
    """A split porcelain brow, swept kite ears and hooked lower lid. Both forms belong to one creature."""
    scale, lift, back = (1.45, 1.35, -1.13) if mask else (1, 0, 0)
    def loc(x,y,z): return x*scale,lift+y*scale,back+z*scale
    def cube(bone,x,y,z,w,h,d,ink,rot=(0,0,0),**kw):
        g.box(bone,loc(x,y,z),(w*scale,h*scale,d*scale),ink,rot,**kw)
    def lock(bone,a,b,w,d,ink,edge=None):
        g.quill(bone,loc(*a),loc(*b),w*scale,d*scale,ink,edge)
    g.bone('skull',loc(0,1.67,.26),'withers')
    g.bone('eyes',loc(0,1.73,1.01),'skull')
    g.bone('jaw',loc(0,1.32,.76),'skull')
    g.bone('diadem',loc(0,2.06,.7),'skull')
    cube('skull',0,1.71,.61,1.16,.86,.78,'pelt',top='wave',under='soot')
    cube('skull',0,1.76,.89,.88,.77,.41,'wave',(7,0,0),top='ruff',under='soot')
    cube('skull',0,1.55,1.129,.524,.355,.451,'pelt',(10,0,0),top='flint',under='inside')
    cube('skull',0,1.46,1.422,.38,.241,.503,'flint',(4,0,0),under='inside',top='wave')
    cube('skull',0,1.463,1.694,.237,.157,.128,'soot',(5,0,0),top='ruff',face='inside')
    cube('skull',0,1.393,1.696,.145,.06,.097,'inside')
    cube('skull',0,1.311,1.244,.369,.091,.781,'inside')
    cube('jaw',0,1.203,1.11,.478,.158,.714,'soot',(3,0,0),top='thorn')
    cube('jaw',0,1.192,1.489,.268,.128,.265,'quartz',(3,0,0),top='soot')
    cube('jaw',0,1.2,1.335,.385,.116,.26,'ruff')
    for s,side in SIDES:
        ear = 'ear_'+side
        g.bone(ear,loc(.385*s,2.04,.50),'skull')
        # A fan of tapering steps, with the pale inner tuft cutting across the lower corner.
        cube(ear,.536*s,2.222,.457,.524,.535,.283,'soot',(-13,6*s,-33*s),top='wave')
        cube(ear,.689*s,2.454,.366,.361,.332,.24,'pelt',(-13,6*s,-32*s),top='wave')
        cube(ear,.806*s,2.628,.299,.214,.246,.179,'wave',(-13,6*s,-31*s),top='ruff')
        cube(ear,.90*s,2.755,.254,.095,.161,.116,'flint',(-12,4*s,-32*s),top='quartz')
        cube(ear,.531*s,2.254,.611,.322,.397,.077,'thorn',(-13,6*s,-33*s))
        cube(ear,.678*s,2.443,.534,.172,.267,.059,'thorn',(-13,6*s,-32*s))
        cube(ear,.777*s,2.573,.46,.066,.171,.055,'wisteria',(-13,6*s,-31*s))
        cube(ear,.529*s,2.234,.656,.166,.272,.039,'wisteria',(-13,6*s,-33*s))
        lock(ear,(.421*s,2.069,.742),(.599*s,2.264,.69),.079,.067,'quartz','moon')
        cube('skull',.352*s,1.773,1.016,.536,.253,.211,'soot',(6,23*s,17*s),under='inside')
        cube('skull',.346*s,1.727,1.107,.512,.146,.075,'inside',(0,19*s,19*s))
        cube('eyes',.336*s,1.756,1.154,.414,.085,.047,'iris',(0,17*s,19*s))
        cube('eyes',.385*s,1.78,1.167,.04,.099,.045,'pupil',(0,16*s,10*s))
        cube('eyes',.351*s,1.803,1.181,.026,.026,.041,'iris',(0,17*s,19*s))
        cube('skull',.367*s,1.885,1.095,.468,.096,.137,'ruff',(4,24*s,20*s),top='quartz')
        cube('skull',.257*s,1.814,1.164,.186,.048,.051,'moon',(0,18*s,22*s))
        cube('skull',.426*s,1.599,1.10,.367,.118,.097,'quartz',(0,25*s,27*s),top='moon')
        cube('skull',.306*s,1.487,1.266,.176,.165,.296,'quartz',(4,20*s,9*s),top='moon')
        cube('skull',.197*s,1.425,1.475,.091,.093,.345,'moon',(3,19*s,0))
        cube('skull',.167*s,1.276,1.46,.06,.193,.083,'moon',(10,0,-7*s),under='quartz')
        cube('skull',.223*s,1.292,1.246,.052,.129,.074,'quartz',(8,0,1*s))
        cube('jaw',.181*s,1.28,1.333,.045,.109,.062,'claw')
        lock('skull',(.427*s,1.72,.813),(1.031*s,2.009,.30),.258,.313,'wave','ruff')
        lock('skull',(.432*s,1.59,.836),(1.062*s,1.419,.33),.30,.32,'ruff','quartz')
        lock('skull',(.416*s,1.489,.791),(.746*s,1.098,.45),.225,.23,'wave','flint')
        lock('skull',(.469*s,1.541,.941),((.913 if s==1 else .81)*s,1.67,.784),.087,.105,'quartz','moon')
        lock('skull',(.487*s,1.415,.839),(.778*s,1.272,.612),.076,.09,'wisteria','halo')
        lock('diadem',(.047*s,1.963,1.143),(.294*s,2.31,.78),.092,.123,'quartz','moon')
        lock('diadem',(.079*s,2.036,.997),(.166*s,2.45 if s>0 else 2.35,.464),.101,.171,'wave','ruff')
        if mask:
            lock('diadem',(.493*s,2.097,.133),(.934*s,2.336,-.516),.123,.132,'wisteria','halo')
            lock('diadem',(.723*s,2.232,-.270),(.822*s,2.559,-.709),.069,.08,'quartz','moon')
    cube('diadem',0,1.999,1.154,.133,.133,.067,'halo',(0,0,45))
    cube('diadem',0,1.993,1.193,.064,.064,.022,'iris',(0,0,45))
    cube('diadem',0,2.138,1.098,.038,.208,.062,'moon',(-31,0,0))


def paw(g,bone,x,y,z,k):
    def cube(xx,yy,zz,w,h,d,ink,rot=(0,0,0),**kw):
        g.box(bone,(x+xx*k,y+yy*k,z+zz*k),(w*k,h*k,d*k),ink,rot,**kw)
    cube(0,.22,0,.478,.277,.445,'pelt',(-9,0,0),top='wave')
    for i in (-1,0,1):
        cube(.176*i,.145,.178-.046*abs(i),.167,.224,.348,'wave',(-7,6*i,0),top='ruff',under='soot')
        cube(.18*i,.089,.379-.046*abs(i),.096,.111,.185,'claw',(19,8*i,0),top='quartz')


def mantle():
    g = Rig('mantle')
    g.bone('withers',(0,2.66,-.82))
    face(g,True)
    # The open sternum deliberately contains no cube in front of the human form.
    g.box('withers',(0,3.58,-1.278),(1.82,.559,.677),'pelt',(-16,0,0),top='wave')
    for s,side in SIDES:
        rib = 'ribs_'+side
        arm,hand = 'fore_'+side,'paw_'+side
        g.bone(rib,(.748*s,3.436,-.912),'withers')
        g.bone(arm,(1.35*s,2.55,-.63))
        g.bone(hand,(2.112*s,.98,.61),arm)
        g.bone('ash_'+side,(1.38*s,2.98,-.85),'withers')
        for i in range(3):
            start = ((.78+.025*i)*s,3.307-.332*i,-1.28)
            outer = ((1.464-.128*i)*s,2.946-.338*i,-.604)
            mid = ((1.32-.092*i)*s,2.637-.367*i,-.173)
            tip = ((.824-.044*i)*s,2.512-.369*i,.013)
            g.link(rib,start,outer,.174-.016*i,.195,'wave',top='quartz')
            g.link(rib,outer,mid,.144,.174,'ruff',top='quartz')
            g.quill(rib,mid,tip,.113,.105,'quartz','halo' if i==1 else 'moon')
        g.link(arm,(1.29*s,2.68,-.65),(2.132*s,1.775,-.394),.478,.541,'pelt',top='wave')
        g.link(arm,(2.134*s,1.792,-.394),(2.122*s,.957,.66),.419,.404,'wave',top='ruff')
        g.box(arm,(1.55*s,2.589,-.598),(.598,.543,.568),'ruff',(21,-14*s,-32*s),top='quartz')
        g.quill(arm,(1.423*s,2.837,-.582),(2.375*s,3.215,-1.268),.301,.37,'wave','ruff')
        g.quill(arm,(1.626*s,2.47,-.583),(2.571*s,2.69,-.961),.274,.237,'ruff','quartz')
        g.quill(arm,(2.158*s,1.093,.524),(2.62*s,2.015,.127),.163,.142,'ruff','quartz')
        g.quill(arm,(2.004*s,1.084,.695),(2.151*s,1.659,.284),.095,.128,'wisteria','halo')
        g.box(arm,(1.352*s,2.552,-.405),(.302,.302,.101),'halo',(0,0,45))
        g.box(arm,(1.354*s,2.539,-.339),(.197,.197,.084),'soot',(0,0,45))
        g.link(hand,(2.122*s,1.013,.64),(2.065*s,.621,.897),.405,.35,'pelt')
        paw(g,hand,2.068*s,.177,.962,1.34)
        trail='ash_'+side
        for i in (0, 2):
            a=((1.08+i*.214)*s,2.91-.217*i,-.902)
            b=((2.205+.241*i)*s,3.62-.41*i,-2.518+.25*i)
            c=((2.611+.225*i)*s,4.58-.587*i,-3.164+.15*i)
            g.link(trail,a,b,.238-i*.036,.302-i*.051,'pelt',top='wave')
            g.quill(trail,b,c,.167-i*.027,.187-i*.038,'wave','wisteria' if i==1 else 'ruff')
    return g


def full():
    g = Rig('void')
    g.bone('withers',(0,1.876,-.165))
    g.bone('spine',(0,1.72,-.577))
    g.bone('breach',(0,1.15,1.64))
    face(g,False)
    # A crescent spine and air underneath, rather than a single opaque block.
    g.box('spine',(0,1.812,-.49),(1.147,.684,1.649),'pelt',(2,0,0),top='wave',under='soot')
    g.box('spine',(0,1.671,-1.214),(1.282,.901,.857),'pelt',(10,0,0),top='wave',under='soot')
    g.box('withers',(0,1.896,.046),(1.398,.864,.836),'wave',(-8,0,0),top='ruff',under='soot')
    g.quill('withers',(0,2.078,.432),(0,2.62,-.585),.498,.246,'wave','ruff')
    for s,side in SIDES:
        fore,hand = 'fore_'+side,'paw_'+side
        hind,foot = 'hind_'+side,'foot_'+side
        g.bone(fore,(.914*s,1.776,.291))
        g.bone(hand,(1.103*s,.493,1.053),fore)
        g.bone(hind,(.624*s,1.585,-1.115))
        g.bone(foot,(.758*s,.535,-1.466),hind)
        g.box('withers',(.71*s,1.737,.171),(.503,.927,.795),'pelt',(29,0,20*s),top='wave')
        g.quill('withers',(.557*s,2.038,.094),(1.318*s,2.521,-.965),.392,.294,'wave','ruff')
        g.quill('withers',(.694*s,1.968,.101),(1.324*s,2.231,-.805),.32,.337,'ruff','quartz')
        g.quill('withers',(.727*s,1.646,.193),(1.493*s,1.926,-.596),.226,.242,'pelt','wave')
        g.quill('withers',(.584*s,1.79,.659),(.847*s,1.04,.595),.261,.264,'ruff','quartz')
        g.quill('withers',(.489*s,1.636,.612),(.295*s,.905,.46),.19,.198,'wave','ruff')
        for i in range(3):
            g.quill('spine',(.601*s,1.931,-.212-i*.343),(.658*s,1.263+.055*i,-.004-i*.316),
                    .095,.144,'ruff','wisteria' if i==0 else 'wave')
        g.link(fore,(.907*s,1.783,.315),(1.108*s,1.045,.434),.401,.54,'pelt',top='wave')
        g.link(fore,(1.108*s,1.088,.403),(1.105*s,.468,1.071),.326,.303,'pelt',top='wave')
        g.quill(fore,(1.191*s,.648,1.006),(1.373*s,1.463,.597),.152,.143,'ruff','quartz')
        g.quill(fore,(1.043*s,.595,1.112),(1.029*s,1.242,.671),.076,.121,'wisteria','halo')
        g.link(hand,(1.093*s,.536,1.042),(1.12*s,.216,1.226),.298,.307,'wave',under='soot')
        paw(g,hand,1.12*s,.004,1.22,1)
        g.link(hind,(.563*s,1.653,-1.279),(.763*s,1.022,-.795),.455,.699,'wave',top='ruff')
        g.link(hind,(.757*s,1.03,-.749),(.766*s,.503,-1.491),.262,.247,'pelt')
        g.link(foot,(.766*s,.539,-1.482),(.752*s,.239,-1.25),.18,.212,'wave')
        paw(g,foot,.755*s,.003,-1.164,.78)
    for s,side in [(-1,'l'),(0,'m'),(1,'r')]:
        pts=[(0,1.618,-1.501),(.686*s,1.605,-2.094),
             (1.359*s,1.94-.115*s,-2.457),(1.941*s,2.451-.29*s,-2.806),
             (2.389*s,2.653-.319*s,-2.694),(2.751*s,2.568-.391*s,-2.453)]
        if s==0:
            pts=[(0,1.727,-1.501),(0,2.006,-2.291),(.07,2.627,-2.906),
                 (.188,3.19,-3.164),(.068,3.673,-3.071),(-.274,3.943,-2.718)]
        parent='spine'
        for i,(a,b) in enumerate(zip(pts,pts[1:])):
            tail='tail_'+side+str(i)
            g.bone(tail,a,parent)
            w=[.373,.534,.626,.474,.254][i]
            coat=['pelt','pelt','wave','ruff','quartz'][i]
            g.link(tail,a,b,w,w*.88,coat,overlap=.091,top='ruff' if i<3 else 'moon')
            if i in (1,2,3):
                edge=(.16*(s or 1),-.115,.22)
                q=tuple(x+y for x,y in zip(a,edge))
                p=tuple(x+y for x,y in zip(b,edge))
                g.quill(tail,q,p,w*.22,w*.37,'wisteria' if i==2 else 'ruff','halo' if i==2 else 'quartz')
            if i==4:
                tip=(b[0]+(s or -1)*.215,b[1]-.209 if s else b[1]+.052,b[2]+.286)
                g.quill(tail,b,tip,.117,.14,'moon','halo')
            parent=tail
    # A broken seam, not a luminous bar. Each end sinks into the cheek/underjaw;
    # only the tiny hot central edge faces the player at the server's actual strike point.
    fracture = [
        (-.477,.778,.886),(-.327,.92,1.167),(-.205,.983,1.373),(-.142,1.072,1.521),
        (-.058,1.096,1.607),(0,1.15,1.639),(.082,1.217,1.611),(.175,1.263,1.542),
        (.238,1.356,1.37),(.38,1.427,1.14),(.51,1.539,.878)
    ]
    for i,(a,b) in enumerate(zip(fracture,fracture[1:])):
        w=[.031,.054,.089,.12,.145,.121,.099,.064,.049,.03][i]
        # Buried bevel, ember and hot core are at different depths, exposing a thin broken edge.
        buried=lambda p:(p[0],p[1],p[2]-.063)
        ember=lambda p:(p[0],p[1],p[2]-.017)
        g.link('breach',buried(a),buried(b),w+.03,.111,'inside',overlap=.035)
        g.link('breach',ember(a),ember(b),w*.8,.035,'amber' if 1<i<8 else 'thorn',overlap=.013)
        if 1<=i<=8:
            g.link('breach',a,b,w*.285,.025,'oath' if 2<=i<=7 else 'amber',overlap=.012)
    for a,b in [
        ((-.15,1.043,1.493),(-.33,1.038,1.251)),
        ((-.076,1.093,1.596),(-.11,.97,1.473)),
        ((.117,1.217,1.562),(.157,1.375,1.301)),
        ((.203,1.296,1.478),(.389,1.301,1.297))]:
        g.quill('breach',a,b,.026,.037,'amber','thorn')
    return g


if __name__=='__main__':
    atlas()
    for rig in (mantle(),full()):
        rig.write()
