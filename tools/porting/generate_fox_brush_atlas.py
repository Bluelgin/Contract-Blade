#!/usr/bin/env python3
"""Rebuild the original grayscale black-fox masks without external artwork or deps.

Cells (top-left pixel origin): broken edge, ink body, rising fog, small ink chip.
Each 64px cell has four empty pixels of padding for bilinear filtering.
"""
from math import exp, sin
from pathlib import Path
from struct import pack
from zlib import compress, crc32


def bell(x, w):
    return exp(-(x / w)**2)


def smooth(a, b, x):
    q = min(1, max(0, (x - a) / (b - a)))
    return q * q * (3 - 2 * q)


def pigment(kind, u, v):
    long_fade = smooth(0, .30, u) * (1 - smooth(.87, 1, u))
    fiber = .52 + .48 * sin(57*u + 26*v + sin(21*u-17*v))
    if kind == 0:
        spine = .48 + .18*sin(4*u-.7) - .14*u
        fringe = .047 + .13 * u**2
        return long_fade * (bell(v-spine, fringe) * (.34+.65*fiber) +
                            .46*bell(v-spine+.12-.05*sin(16*u), .027) * fiber)
    if kind == 1:
        spine = .48 + .14*sin(5*u-.72)
        width = .10 + .24*smooth(.09,.64,u)
        return long_fade * bell(v-spine, width) * (.78 + .22*fiber)
    if kind == 2:
        hook = .69 - u*.39 + sin(u*6.6+.7)*.12
        curl = .54*bell(v-hook, .17+.14*u) + .38*bell(v-.63+.21*u, .19)
        return long_fade*curl*(.64+.36*sin(u*19+v*16)**2)
    crest = .46 + .18*u - .09*sin(8*u)
    return smooth(.05,.43,u) * (1-smooth(.82,1,u)) * bell(v-crest,.024+.12*sin(u*2.7))*(.39+.61*fiber)


def chunk(tag, payload):
    return pack('>I', len(payload)) + tag + payload + pack('>I', crc32(tag+payload))


def main():
    size = 128
    rows = bytearray()
    for y in range(size):
        rows.append(0)
        for x in range(size):
            ix, iy = x % 64, y % 64
            if ix < 4 or ix > 59 or iy < 4 or iy > 59:
                rows.append(0)
                continue
            u, v = (ix-4)/55, (iy-4)/55
            edge = smooth(0, .14, v)*(1-smooth(.86, 1, v))
            rows.append(round(255 * min(1, pigment(x//64+2*(y//64), u, v)*edge)))
    png = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', pack('>IIBBBBB',size,size,8,0,0,0,0)) +
           chunk(b'IDAT', compress(rows,9)) + chunk(b'IEND', b''))
    path = Path(__file__).resolve().parents[2] / 'src/port/resources/assets/maid_weapon/textures/fx/black_fox_brush_atlas.png'
    path.write_bytes(png)


if __name__ == '__main__':
    main()
