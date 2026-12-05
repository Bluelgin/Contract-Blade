#!/usr/bin/env python3
"""Synthesize the original NeoForge Black Fox entrance from noise and oscillators.
Run with NumPy, SciPy and ffmpeg/libvorbis. No recorded samples or inputs.
"""
from pathlib import Path
import subprocess

import numpy as np
from scipy import signal

RATE = 44_100
ROOT = Path(__file__).resolve().parents[2]
TARGET = ROOT / "src/port/resources/assets/maid_weapon/sounds/black_fox/ritual"
CUES = ("gather", "trace", "tear_one", "tear_two", "tear_three", "stable")
LENGTHS = (1.3, 1.5, 1.3, 1.3, 1.6, .72)
BEAT_GAINS = (.22, .39, .56, .67, .79, .25)
TAU = 2 * np.pi


def sine(hz, t):
    return np.sin(TAU * (hz * t if np.ndim(hz) == 0 else np.cumsum(hz) / RATE))


def window(t, start, end, power=1):
    return np.clip((t - start) / (end - start), 0, 1) ** power


def band(rng, t, lo, hi):
    noise = signal.sosfilt(signal.butter(2, [lo, hi], fs=RATE, btype="bandpass", output="sos"),
                          rng.standard_normal(t.size))
    return noise / max(1e-6, np.std(noise))


def inhale(rng, t, duration, strength):
    # The packet narrows and brightens as if being pulled through a small opening.
    inwards = window(t, max(0, duration - .80), duration - .11, 2.3)
    choke = 1 - window(t, duration - .095, duration - .028, .74)
    tone = sine(63 + 107 * inwards**2, t) + .28 * sine(143 + 91 * inwards, t)
    air = .075 * band(rng, t, 270, 840) + .068 * band(rng, t, 950, 3150) * inwards
    wobble = .84 + .16 * sine(12 + 23 * inwards, t)
    return strength * inwards * choke * (wobble * air + .10 * tone)


def design(index, duration):
    rng = np.random.default_rng(6181 + index * 179)
    t = np.arange(round(RATE * duration)) / RATE
    rise = window(t, 0, .006)
    if index == 0:
        x = .15 * sine(95 - 28 * np.exp(-t * 3), t) * np.sin(np.pi * t / duration)**2
        x += inhale(rng, t, duration, .77)
    elif index == 1:
        wire = sine(2020 * np.exp(-t * 3.8) + 540, t) * np.exp(-t * 15)
        x = .21 * wire + .15 * np.exp(-t * 24) * band(rng, t, 1700, 8250)
        x += .17 * sine(297, t) * np.exp(-t * 6)
        x += inhale(rng, t, duration, 1.05)
    elif 2 <= index <= 4:
        n = index - 2
        # A near-field snap; four tiny tearing edges make it stretch, not explode.
        splits = 0
        for delay, level in [(.003, 1.0), (.031, .52), (.078, .37), (.132 + n * .016, .20)]:
            dt = np.maximum(0, t - delay)
            splits += level * window(t, delay, delay + .006) * np.exp(-dt * (76 - n * 11))
        grit = .19 * band(rng, t, 1200 - n * 180, 7800) + .16 * band(rng, t, 270, 1500)
        x = grit * splits
        drop = sine((119 - 5 * n) * np.exp(-t * 18) + 49 - n * 4, t)
        x += .43 * drop * rise * np.exp(-t * (9.2 - n * 1.05))
        crumple = (.59 + .41 * sine(31 - n * 4, t)**2) * np.exp(-t * (6.5 - n * 1.35))
        x += .21 * band(rng, t, 350, 1910) * crumple * window(t, .035, .073)
        outflow = window(t, .12, .23) * np.exp(-t * (4.2 - n * .52))
        x += (.13 * band(rng, t, 160, 560) + .094 * band(rng, t, 610, 3100)) * outflow
        for hz, amp in [(207, .058), (331, .049), (493, .029), (701, .018)]:
            x += amp * sine(hz * (.93 - n * .047) + 2.0 * sine(2.43 + n, t), t) * outflow
        if index < 4:
            x += inhale(rng, t, duration, .68 + n * .21)
        else:
            x += .04 * sine(105 - 21 * window(t, .37, 1.2), t) * window(t, .35, .53) * np.exp(-t)
    else:
        # A recessed after-ring: readable as "open", without another heavy hit.
        x = sum(a * sine(hz, t) * np.exp(-(4.4 + i * .94) * t) for i, (hz, a) in
                enumerate(((176, .16), (284, .18), (422, .095), (697, .049))))
        x += .032 * band(rng, t, 340, 1250) * np.exp(-t * 7)
    x = np.tanh(x * 1.32) * rise * (1 - window(t, duration - .052, duration))**1.5
    return np.asarray(x / max(.001, np.max(np.abs(x))) * BEAT_GAINS[index], dtype="<f4")


def encode(data, destination, codec):
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y",
                    "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "pipe:0",
                    "-map_metadata", "-1", "-c:a", codec, str(destination)],
                   input=data.tobytes(), check=True)


def main():
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview", type=Path, help="Also write a clean WAV assembly of the six cues.")
    args = parser.parse_args()
    TARGET.mkdir(parents=True, exist_ok=True)
    samples = []
    for i, (name, duration) in enumerate(zip(CUES, LENGTHS, strict=True)):
        sample = design(i, duration)
        samples.append(sample)
        encode(sample, TARGET / f"{name}.ogg", "libvorbis")
    if args.preview:
        encode(np.concatenate(samples), args.preview, "pcm_s16le")


if __name__ == "__main__":
    main()
