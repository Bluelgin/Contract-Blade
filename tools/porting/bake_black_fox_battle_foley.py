#!/usr/bin/env python3
"""Bake original positional combat stems (48 kHz mono). Only local project-owned/CC0 Foley is sampled."""
from pathlib import Path
import subprocess
import numpy as np
from scipy.signal import butter, sosfilt, resample_poly

RATE = 48000
ROOT = Path(__file__).resolve().parents[2]
SOUNDS = ROOT / "src/port/resources/assets/maid_weapon/sounds/black_fox"
OUT = SOUNDS / "battle"
RNG = np.random.default_rng(843138)

def timeline(seconds):
    return np.arange(round(seconds * RATE), dtype=np.float64) / RATE

def noise(t, low, high):
    signal = sosfilt(butter(3, [low, high], btype="bandpass", fs=RATE, output="sos"), RNG.standard_normal(t.size))
    return signal / max(.01, np.max(np.abs(signal)))

def in_out(t, attack, release):
    return np.clip(t / attack, 0, 1)**1.3 * np.clip((t[-1] - t) / release, 0, 1)**1.6

def transient(t, freq, decay):
    return np.sin(2*np.pi*(freq*t + 8*(1-np.exp(-t*12))/12)) * np.exp(-t*decay) * np.minimum(1, t*720)

def composite(name, ratio=(1, 1)):
    data = subprocess.check_output([
        "ffmpeg", "-v", "error", "-i", str(SOUNDS / "ritual" / (name+".ogg")),
        "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"
    ])
    return resample_poly(np.frombuffer(data,dtype="<f4"), *ratio)

def overlay(dst, value, at, gain):
    start=round(at*RATE)
    n=min(dst.size-start,value.size)
    if n>0:
        dst[start:start+n]+=value[:n]*gain

def bake(name, waveform, target):
    waveform=waveform - np.mean(waveform)
    n=round(.019*RATE)
    waveform[-n:]*=np.linspace(1,0,n)
    waveform[:240]*=np.linspace(0,1,240)
    waveform=np.tanh(waveform*1.45)
    waveform *= target/max(.01,np.max(np.abs(waveform)))
    subprocess.run([
        "ffmpeg","-loglevel","error","-y","-f","f32le","-ar",str(RATE),"-ac","1","-i","-",
        "-map_metadata","-1","-c:a","libvorbis","-q:a","4",str(OUT/(name+".ogg"))
    ],input=waveform.astype("<f4").tobytes(),check=True)

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    trace=composite("trace",(6,5))
    dirt=composite("tear_two",(7,6))
    rip=composite("tear_three",(7,5))

    t=timeline(2.68)
    w=(noise(t,45,240)*.52+noise(t,205,895)*.29+noise(t,770,2370)*.067)
    w*=in_out(t,1.65,.48)*(.77+.23*np.sin(2*np.pi*2.9*t)**2)
    overlay(w,trace,.77,.18)
    w[-11520:]*=np.linspace(1,0,11520)**2
    bake("inhale",w,.33)

    t=timeline(1.75)
    w=.80*transient(t,48,5.2)+.49*transient(t,86,9.4)+.19*transient(t,144,17)
    w+=.68*noise(t,74,1730)*np.exp(-t*10.0)+.22*noise(t,630,7200)*np.exp(-t*55.0)
    w+=noise(t,135,760)*.30*in_out(t,.16,.82)*np.exp(-t*1.7)
    overlay(w,rip,.022,.49)
    overlay(w,dirt,.26,.12)
    bake("maw",w,.88)

    t=timeline(2.15)
    w=(noise(t,48,315)*.57+noise(t,250,1380)*.32+noise(t,800,3700)*.031)
    w*=in_out(t,.24,1.36)*(.65+.35*np.cos(2*np.pi*3.25*t)**2)
    overlay(w,dirt,.71,.12)
    bake("fog_wash",w,.40)

    t=timeline(.71)
    w=transient(t,107,12)*.34+noise(t,181,2470)*.54*in_out(t,.045,.54)
    overlay(w,dirt,.026,.21)
    bake("tail",w,.68)

    t=timeline(1.11)
    w=transient(t,103,9)*.5+noise(t,150,1600)*.78*in_out(t,.12,.92)
    overlay(w,trace,.06,.25)
    bake("rush",w,.68)

    t=timeline(1.4)
    w=transient(t,65,11)*.43+noise(t,55,1650)*.47*np.exp(-t*9.0)
    overlay(w,dirt,.03,.33)
    overlay(w,dirt[::-1],.42,.16)
    bake("fold",w,.76)

    t=timeline(1.47)
    w=(.36*transient(t,420,10)+.22*transient(t,790,19)+.12*transient(t,1280,26))
    w+=noise(t,225,4640)*.34*np.exp(-t*24)
    overlay(w,trace,.04,.14)
    bake("sever",w,.64)

if __name__=="__main__":
    main()
