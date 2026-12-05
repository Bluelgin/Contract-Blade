#!/usr/bin/env python3
"""Rebuild the approved Black Fox Foley B audition as six positional assets.

Pass a directory containing the four listed Freesound CC0 HQ previews named by
ID (<id>.mp3). Nothing is fetched automatically. See BLACK_FOX_VOID_RITUAL.md.
Requires NumPy, SciPy and ffmpeg with libvorbis.
"""
import argparse
from pathlib import Path
from fractions import Fraction
import numpy as np
from scipy import signal
import subprocess as sp
FS=44100
def read(path):
    return np.frombuffer(sp.check_output(['ffmpeg','-v','error','-i',path,'-ar',str(FS),'-ac','1','-f','f32le','-']),dtype='<f4').copy()
def filtered(x,lo,hi):
    return signal.sosfilt(signal.butter(2,[lo,hi],btype='bandpass',fs=FS,output='sos'),x)
def take(x,start,end,rate=1):
    x=x[int(start*FS):int(end*FS)]
    if rate!=1:
        ratio=Fraction(rate).limit_denominator(100)
        x=signal.resample_poly(x,ratio.denominator,ratio.numerator)
    return x
def edge(x,ms=15):
    a=max(2,min(len(x)//4,int(FS*ms/1000)))
    x=x.copy()
    x[:a]*=np.sin(np.linspace(0,np.pi/2,a))**2
    x[-a:]*=np.cos(np.linspace(0,np.pi/2,a))**2
    return x
def level(x,gain):
    return x*(gain/max(1e-6,np.max(np.abs(x))))
CUES=(('gather',0,1.3),('trace',1.3,2.8),('tear_one',2.8,4.1),
      ('tear_two',4.1,5.4),('tear_three',5.4,7.0),('stable',7.0,7.72))
ROOT=Path(__file__).resolve().parents[2]
TARGET=ROOT/'src/port/resources/assets/maid_weapon/sounds/black_fox/ritual'
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('sources',type=Path)
args=parser.parse_args()
b=np.zeros(round(FS*7.72))
rng=np.random.default_rng(512299)
fast,long,paper,metal=(read(str(args.sources/(n+'.mp3'))) for n in ('591195','591527','529217','119465'))
def add(dst,at,x,gain,lo=80,hi=7500,ms=9):
    sample=edge(level(filtered(x,lo,hi),gain),ms)
    start=round(at*FS); end=min(len(dst),start+len(sample))
    dst[start:end]+=sample[:end-start]
def noise(length):
    return rng.normal(0,1,int(length*FS))
# Quiet texture instead of a resonant pitch sweep. A scrape then a deliberate pause.
t=np.arange(round(FS*1.8))/FS
pre=np.sin(np.pi*t/1.8)**1.6
add(b,.05,filtered(noise(1.8),180,1180)*pre,.040,130,1250)
add(b,1.304,take(paper,1.27,1.53,1.30),.154,260,5600,4)
add(b,1.320,take(metal,.22,.52,1.17),.055,410,3400,10)
# Three distinct material cuts. Layer a tiny hard nick, body, and filtered tail.
# Stable broadband low frequency gives weight without a falling oscillator tone.
for i,at in enumerate((2.8,4.1,5.4)):
    if i==0: cloth=take(fast,.068,.43,1.03)
    if i==1: cloth=np.concatenate((take(fast,.089,.278,.88),edge(take(long,.240,.510,.87),21)))
    if i==2: cloth=take(long,.024,1.043,.83)
    tc=np.arange(len(cloth))/FS
    cloth*=np.exp(-tc*(3.1-i*.64))
    add(b,at,cloth,(.44,.55,.62)[i],(150,132,106)[i],5200,5)
    sl=((4.60,4.767),(2.505,2.823),(5.80,6.12))[i]
    add(b,at+.004,take(paper,*sl,.90),(.14,.16,.22)[i],440,5950,5)
    ts=np.arange(int(FS*(.34+i*.08)))/FS
    # A short low pressure transient, not a sine sweeper or electronic squeak.
    body=filtered(noise(len(ts)/FS+1/FS)[:len(ts)],54,185)
    body=(.7*body + .3*filtered(noise(len(ts)/FS+1/FS)[:len(ts)],115,260))
    body*=np.exp(-ts*(22-i*3))*np.minimum(1,ts/.009)
    add(b,at+.02,body,(.13,.17,.20)[i],43,226,5)
    tail_len=.40+i*.21
    tt=np.arange(int(FS*tail_len))/FS
    tail=filtered(noise(tail_len),195,975)*(np.sin(np.pi*np.minimum(1,tt/tail_len))**1.2)
    add(b,at+.16,tail,(.04,.054,.086)[i],132,1680,25)
    if i<2:
        # Short material tension before the next beat; ends before the visible jump.
        friction=take(long,.60+i*.2,.96+i*.2,1.08)[::-1]
        add(b,at+.88,friction,.037+i*.013,200,1600,45)
# End with filtered returning air, no doorbell cue or additional pop.
ot=np.arange(int(FS*.58))/FS
add(b,7.0,noise(.58)*np.exp(-3.7*ot),.038,160,830,25)
# Use the approved comparison's level, independent of the previous assets.
b=edge(b)
b*=.035406863037521684/max(1e-8,np.sqrt(np.mean(b*b)))
assert np.max(np.abs(b))<.94, "Unexpected input level; use the checked CC0 previews."
TARGET.mkdir(parents=True,exist_ok=True)
for name,start,end in CUES:
    sample=edge(b[round(start*FS):round(end*FS)],3).astype('<f4')
    sp.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','f32le','-ar',str(FS),
            '-ac','1','-i','pipe:0','-map_metadata','-1','-c:a','libvorbis','-q:a','5',
            str(TARGET/(name+'.ogg'))],input=sample.tobytes(),check=True)
