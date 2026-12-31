#!/usr/bin/env python3
"""Deterministic original, tileable RGB texture for the opaque Black Fox aperture."""
import math
from pathlib import Path
import random
import struct
import zlib

W, H = 128, 256
RNG = random.Random(54071)
GRIDS = {(w, h): [[RNG.random() for _ in range(w)] for _ in range(h)]
         for w, h in ((4, 6), (8, 12), (19, 28), (41, 69), (87, 109))}


def noise(x, y, key):
    w, h = key
    x, y = x*w, y*h
    ix, iy = math.floor(x), math.floor(y)
    u, v = x-ix, y-iy
    u, v = u*u*(3-2*u), v*v*(3-2*v)
    g = GRIDS[key]
    a, b = g[iy % h], g[(iy+1) % h]
    return (a[ix % w]*(1-u)+a[(ix+1) % w]*u)*(1-v)+(b[ix % w]*(1-u)+b[(ix+1) % w]*u)*v


def pigment(u, v):
    cloud = noise(u, v, (4, 6))
    warp = v+.28*(cloud-.5)+.10*math.sin(math.tau*u)
    x = u+.10*(noise(u, v, (8, 12))-.5)
    detail = .53*noise(x, warp, (8, 12))+.29*noise(x, warp, (19, 28))+.18*noise(x, warp, (41, 69))
    folds = .5+.5*math.sin(math.tau*(5*warp+2*u+.63*detail))
    vein = (1-abs(folds*2-1))**5*(detail**1.65)
    haze = max(0., detail-.37)**1.75
    grit = max(0.,noise(u,v,(87,109))-.88)*35
    return bytes(map(int, (min(255,8+136*haze+189*vein+grit),
                           min(255,2+33*haze+46*vein+grit*.42),
                           min(255,11+89*haze+117*vein+grit*.65))))


def chunk(kind, payload):
    body = kind+payload
    return struct.pack(">I", len(payload))+body+struct.pack(">I", zlib.crc32(body) & 0xffffffff)


def main():
    rows = b"".join(b"\x00"+b"".join(pigment(x/W,y/H) for x in range(W)) for y in range(H))
    png = (b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",W,H,8,2,0,0,0))
           +chunk(b"IDAT", zlib.compress(rows, 9))+chunk(b"IEND",b""))
    target = Path(__file__).resolve().parents[2] / "src/port/resources/assets/maid_weapon/textures/fx/black_fox_void_weave.png"
    target.parent.mkdir(parents=True,exist_ok=True)
    target.write_bytes(png)


if __name__ == "__main__":
    main()
