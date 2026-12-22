#!/usr/bin/env python3
"""Plays DYNASTY's music from the scores below on synthesised lute, whistle, fiddle, horns, choir, drums and bells.

    python3 tools/art/music.py [piece ...]

All pieces grow out of one tune, "The Bell Below": a fifth up from D and a slow way home. Needs numpy and ffmpeg.
"""
import re
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache

import numpy as np

from sounds import OUT, RATE, band, encode, enter
from soundscape import VOWELS, bell

STEPS = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}
CHORDS = {"Dm": "D F A", "C": "C E G", "F": "F A C", "Bb": "Bb D F", "Am": "A C E", "Gm": "G Bb D", "G": "G B D", "A": "A C# E", "D5": "D A D", "A5": "A E A", "Eb": "Eb G Bb"}


def pitch(name):
    m = re.fullmatch(r"([A-G])([#b]?)(-?\d)", name)
    return 440 * 2 ** ((STEPS[m[1]] + {"#": 1, "b": -1, "": 0}[m[2]] + 12 * (int(m[3]) - 4) - 9) / 12)


def notes(score):
    """Reads "D4:2 A4:1 -:1" as (name, start, length) in beats; "|" is only for the eye."""
    at, out = 0.0, []
    for word in score.replace("|", " ").split():
        name, length = word.split(":")
        if name != "-":
            out.append((name, at, float(length)))
        at += float(length)
    return out, at


# ---- instruments: each gives one note as mono sound

def stretch(n):
    return np.arange(n) / RATE


@lru_cache(4096)
def lute(f, seconds, seed=0):
    r = np.random.default_rng(seed)
    s = stretch(int(min(3.2, seconds + 1.4) * RATE))
    x = np.zeros_like(s)
    pick = r.uniform(0.16, 0.24)
    for h in range(1, min(26, int(9000 / f)) + 1):
        level = abs(np.sin(np.pi * h * pick)) / h ** 1.1
        life = 1.5 / (1 + 0.32 * h) * (220 / f) ** 0.35
        for d in (0.9994, 1.0007):
            x += 0.5 * level * np.exp(-s / life) * np.sin(2 * np.pi * f * h * d * np.sqrt(1 + 0.00006 * h * h) * s)
    snap = r.standard_normal(500) * np.exp(-np.arange(500) / 70)
    x[:500] += band(snap, 900, 5000) * 0.25
    return x * np.minimum(1, s / 0.002) * np.minimum(1, (s[-1] - s) / 0.2)


def sustained(f, seconds, rise, fall, vibrato, late, seed):
    """Time, envelope and phase of a held note."""
    s = stretch(int((seconds + fall) * RATE))
    env = np.minimum(1, s / rise) ** 1.4 * np.clip((seconds + fall - s) / fall, 0, 1) ** 1.6
    r = np.random.default_rng(seed)
    depth = vibrato * np.clip((s - late) / 0.4, 0, 1)
    drift = np.interp(s, np.linspace(0, s[-1] + 0.01, int(seconds * 7) + 3), r.standard_normal(int(seconds * 7) + 3)) * 0.0009
    return s, env, 2 * np.pi * np.cumsum(f * (1 + drift + depth * np.sin(2 * np.pi * r.uniform(4.9, 5.5) * s))) / RATE, r


@lru_cache(4096)
def whistle(f, seconds, seed=0):
    s, env, ph, r = sustained(f, seconds, 0.05, 0.09, 0.006, 0.25, seed)
    air = band(r.standard_normal(len(s)), f * 0.8, f * 3) * 0.3
    start = np.exp(-s / 0.03) * band(r.standard_normal(len(s)), 1500, 6000) * 0.4
    return (np.sin(ph) + 0.22 * np.sin(2 * ph + 0.4) + 0.1 * np.sin(3 * ph) + 0.03 * np.sin(4 * ph) + air + start) * env * 0.7


@lru_cache(4096)
def fiddle(f, seconds, seed=0):
    out = 0
    for i, d in enumerate((1, 1.0025, 0.9978)):
        s, env, ph, r = sustained(f * d, seconds, 0.09, 0.16, 0.0055, 0.2, seed + 31 * i)
        for h in range(1, min(22, int(8000 / f)) + 1):
            # The wooden body rings around these three.
            body = 1 + 1.6 * np.exp(-((f * h - 480) / 140) ** 2) + 1.3 * np.exp(-((f * h - 1150) / 300) ** 2) + 1.1 * np.exp(-((f * h - 2700) / 700) ** 2)
            out = out + body * np.sin(ph * h + r.uniform(0, 6)) * env / h ** 1.25
    return out * 0.16


@lru_cache(4096)
def strings(f, seconds, seed=0):
    out = 0
    for i, d in enumerate((1, 1.004, 0.9965, 1.0018, 0.9984)):
        s, env, ph, r = sustained(f * d, seconds, 0.45, 0.8, 0.004, 0.3, seed + 17 * i)
        for h in range(1, min(14, int(4200 / f)) + 1):
            out = out + np.sin(ph * h + r.uniform(0, 6)) * env / h ** 1.55
    return out * 0.13


@lru_cache(4096)
def bass(f, seconds, seed=0):
    """Low strings, bowed short and hard."""
    out = 0
    for i, d in enumerate((1, 1.005, 0.996)):
        s, env, ph, r = sustained(f * d, seconds * 0.8, 0.018, 0.1, 0, 1, seed + 7 * i)
        for h in range(1, min(24, int(3800 / f)) + 1):
            out = out + np.sin(ph * h + r.uniform(0, 6)) * env * (0.55 + 0.45 * np.exp(-s / 0.12)) / h ** 1.05
    return out * 0.2


@lru_cache(4096)
def horn(f, seconds, seed=0):
    out = 0
    for i, d in enumerate((1, 1.003, 0.9975)):
        s, env, ph, r = sustained(f * d, seconds, 0.1, 0.22, 0.003, 0.5, seed + 13 * i)
        for h in range(1, min(16, int(5000 / f)) + 1):
            out = out + np.sin(ph * h) * env ** (1 + 0.32 * h) / h ** 1.1
    return out * 0.2


@lru_cache(4096)
def choir(f, seconds, seed=0):
    out = 0
    r0 = np.random.default_rng(seed)
    vowel = VOWELS["uoa"[r0.integers(3)]]
    for i in range(6):
        s, env, ph, r = sustained(f * (1 + r0.uniform(-0.005, 0.005)), seconds, 0.5, 0.9, 0.006, 0.2, seed + 101 * i)
        for h in range(1, min(20, int(3600 / f)) + 1):
            gain = sum(g * np.exp(-((f * h - m) / w) ** 2) for m, w, g in zip(vowel, (130, 170, 260), (1, 0.5, 0.22))) + 0.03
            out = out + gain * np.sin(ph * h + r.uniform(0, 6)) * env / h ** 0.35
    return out * 0.14


@lru_cache(64)
def big_bell(f, seconds, seed=0):
    return bell(np.random.default_rng(seed), f, max(4, seconds)) * 0.5


def drum(kind, seed):
    r = np.random.default_rng(seed)
    if kind == "O":
        s = stretch(int(1.1 * RATE))
        f = 46 + 60 * np.exp(-s / 0.03)
        return np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.exp(-s / 0.3) * 1.3 + band(r.standard_normal(len(s)), 80, 900) * np.exp(-s / 0.035) * 0.9
    if kind == "o":
        s = stretch(int(0.5 * RATE))
        f = 92 + 50 * np.exp(-s / 0.02)
        return np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.exp(-s / 0.12) + band(r.standard_normal(len(s)), 200, 1800) * np.exp(-s / 0.02) * 0.7
    if kind == "x":
        s = stretch(int(0.2 * RATE))
        return band(r.standard_normal(len(s)), 900, 5200) * np.exp(-s / 0.03) * 1.0 + np.sin(2 * np.pi * 330 * s) * np.exp(-s / 0.03) * 0.35
    s = stretch(int(0.25 * RATE))
    jingle = sum(np.sin(2 * np.pi * f * s + r.uniform(0, 6)) for f in (5200, 6630, 7410, 8900)) * 0.09
    return (jingle + band(r.standard_normal(len(s)), 5000, 12000) * 0.5) * np.exp(-s / 0.05) * 0.5


# ---- the page

class Page:
    """A stretch of music being played into, with a dry and a hall side."""

    def __init__(self, bpm, beats, seed):
        self.beat = 60 / bpm
        self.n = int(beats * self.beat * RATE)
        self.over = 7 * RATE
        self.dry, self.hall = np.zeros((self.n + self.over, 2)), np.zeros((self.n + self.over, 2))
        self.r = np.random.default_rng(seed)

    def put(self, x, at, level, pan, wet, human=0.008):
        i = max(0, int((at * self.beat + self.r.uniform(-human, human)) * RATE))
        m = min(len(x), len(self.dry) - i)
        side = np.array([np.sqrt(1 - pan), np.sqrt(pan)]) * level
        self.dry[i:i + m] += x[:m, None] * side
        self.hall[i:i + m] += x[:m, None] * side * wet

    def tune(self, voice, score, at=0, level=0.5, pan=0.5, wet=0.4, up=1.0, hold=0.96):
        for name, start, length in notes(score)[0]:
            f = pitch(name) * up
            x = voice(f, round(length * self.beat * hold, 4), int(self.r.integers(4)))
            self.put(x, at + start, level * self.r.uniform(0.86, 1.05), pan, wet)

    def chords(self, voice, names, each, at=0, level=0.2, octave=3, wet=0.6, spread=0.5):
        for i, name in enumerate(names.split()):
            for k, note in enumerate(CHORDS[name].split()):
                f = pitch(note + str(octave))
                f *= 1 if k == 0 or f > pitch(CHORDS[name].split()[0] + str(octave)) else 2
                self.put(voice(f, round(each * self.beat, 4), k), at + i * each, level, 0.5 + spread * (k - 1) * 0.6, wet)

    def pick(self, names, each, pattern, step, at=0, level=0.4, octave=3, pan=0.35, wet=0.3):
        """Broken chords: digits are chord tones, counting on into the next octave."""
        for i, name in enumerate(names.split()):
            root = pitch(CHORDS[name].split()[0] + str(octave))
            tones = [pitch(n + str(octave)) for n in CHORDS[name].split()]
            tones = [f if f >= root else f * 2 for f in tones]
            for k, c in enumerate(pattern):
                if c != ".":
                    d = int(c)
                    self.put(lute(tones[d % 3] * 2 ** (d // 3), round(step * 2 * self.beat, 4), int(self.r.integers(4))), at + i * each + k * step, level * self.r.uniform(0.75, 1), pan, wet)

    def beats(self, pattern, step, times, at=0, level=0.6, wet=0.3):
        for i in range(times):
            for k, c in enumerate(pattern):
                if c in "OoxX*":
                    kind = {"X": "x"}.get(c, c)
                    self.put(drum(kind, int(self.r.integers(6))), at + (i * len(pattern) + k) * step, level * self.r.uniform(0.8, 1), {"O": 0.5, "o": 0.42, "x": 0.62, "*": 0.7}[kind], wet, 0.004)

    def ostinato(self, names, each, rhythm, step, at=0, level=0.4, octave=2):
        for i, name in enumerate(names.split()):
            root, _, fifth = CHORDS[name].split()
            for k, c in enumerate(rhythm):
                if c != ".":
                    f = pitch(root + str(octave)) * {"r": 1, "o": 2, "5": 1.5, "s": 2 ** (1 / 12), "7": 2 ** (10 / 12)}[c]
                    self.put(bass(f, round(step * self.beat, 4), int(self.r.integers(3))), at + i * each + k * step, level * (1 if k % 4 == 0 else 0.75), 0.5, 0.25, 0.003)

    def finish(self, seconds, loop):
        """Adds the hall, folds the tail over the start when the piece loops, and sets it to -18 LUFS."""
        n = int(seconds * RATE)
        s = np.arange(n) / RATE
        size = len(self.hall) + n
        out = self.dry.copy()
        for c in range(2):
            r = np.random.default_rng(90 + c)
            tail = (band(r.standard_normal(n), 150, 5000) * np.exp(-6.9 * s / seconds) + 0.7 * band(r.standard_normal(n), 100, 1400) * np.exp(-5 * s / seconds)) * np.minimum(1, s / 0.03)
            tail /= np.sqrt((tail ** 2).sum())
            out[:, c] += np.fft.irfft(np.fft.rfft(self.hall[:, c], size) * np.fft.rfft(tail, size), size)[:len(out)]
        if loop:
            out[:self.over] += out[self.n:]
            return out[:self.n]
        out[-RATE:] *= np.linspace(1, 0, RATE)[:, None]
        return out


A = "D4:2 A4:1 | G4:1.5 F4:.5 E4:1 | F4:2 D4:1 | C4:3 | D4:2 F4:1 | G4:1.5 A4:.5 C5:1 | A4:3 | A4:2 -:1"
B = "D5:2 C5:1 | A4:1.5 G4:.5 F4:1 | G4:2 E4:1 | C4:3 | F4:1.5 E4:.5 D4:1 | E4:2 C4:1 | D4:3 | D4:2 -:1"
CA, CB = "Dm C Dm C Bb C F A5", "Dm F C Am Bb C Dm D5"


def title():
    p = Page(76, 3 * 36, 1)
    p.chords(choir, "D5 D5 D5 D5", 3, 0, 0.32, 2)
    for i in (0, 2):
        p.put(big_bell(73.4, 6, 1), 3 * i, 0.5, 0.5, 0.7)
    p.tune(horn, A, 12, 0.5, 0.45, 0.7)
    p.chords(strings, CA, 3, 12, 0.3)
    p.pick(CA, 3, "024354", 0.5, 12, 0.2)
    p.tune(whistle, B, 36, 0.3, 0.6, 0.7)
    p.tune(fiddle, B, 36, 0.34, 0.35, 0.6)
    p.chords(strings, CB, 3, 36, 0.32)
    p.chords(choir, CB, 3, 36, 0.2)
    p.pick(CB, 3, "024354", 0.5, 36, 0.22)
    p.beats("O.....", 0.5, 8, 36, 0.4)
    p.tune(horn, A, 60, 0.55, 0.4, 0.7)
    p.tune(fiddle, A, 60, 0.3, 0.65, 0.6, 2)
    p.chords(strings, CA, 3, 60, 0.36)
    p.chords(choir, CA, 3, 60, 0.32)
    p.beats("O..oox", 0.5, 8, 60, 0.5)
    p.tune(horn, B[:B.index("F4:1.5 E4:.5 D4:1 | E4")], 84, 0.5, 0.45, 0.8)
    p.chords(choir, "Dm F C Am Bb C D5 D5", 3, 84, 0.3)
    p.chords(strings, "Dm F C Am Bb C D5 D5", 3, 84, 0.32)
    p.pick("Dm F C Am Bb C D5 D5", 3, "024354", 0.5, 84, 0.2)
    p.put(big_bell(73.4, 6, 1), 102, 0.55, 0.5, 0.7)
    return p.finish(3.2, True)


def road():
    p = Page(92, 3 * 44, 2)
    walk = "0.2435"
    p.pick("Dm C Dm C", 3, walk, 0.5, 0, 0.5)
    p.pick(CA, 3, walk, 0.5, 12, 0.45)
    p.tune(whistle, A, 12, 0.32, 0.6, 0.6, 2)
    p.pick(CB, 3, walk, 0.5, 36, 0.45)
    p.tune(whistle, B, 36, 0.3, 0.6, 0.6)
    p.chords(strings, CB, 3, 36, 0.2)
    c, bridge = "Gm Dm C F Gm Dm Am A5", "Bb4:2 A4:1 | F4:2 D4:1 | E4:1 G4:1 C5:1 | A4:3 | Bb4:1.5 C5:.5 D5:1 | A4:2 F4:1 | E4:1.5 F4:.5 G4:1 | A4:3"
    p.pick(c, 3, walk, 0.5, 60, 0.45)
    p.tune(fiddle, bridge, 60, 0.36, 0.38, 0.6)
    p.chords(strings, c, 3, 60, 0.24)
    p.beats("o...x.", 0.5, 8, 60, 0.22)
    p.pick(CA, 3, walk, 0.5, 84, 0.45)
    p.tune(fiddle, A, 84, 0.3, 0.36, 0.6)
    p.tune(whistle, A, 84, 0.26, 0.64, 0.6, 2)
    p.chords(strings, CA, 3, 84, 0.24)
    p.beats("o..oxx", 0.5, 8, 84, 0.24)
    p.pick("Dm Bb C Dm Dm Bb C D5", 3, walk, 0.5, 108, 0.42)
    p.chords(strings, "Dm Bb C Dm Dm Bb C D5", 3, 108, 0.22)
    return p.finish(2.4, False)


def fields():
    p = Page(66, 4 * 26, 3)
    c = "F C Dm Bb F C Bb C"
    tune = "A4:3 G4:1 | E4:2 G4:2 | F4:3 E4:1 | D4:4 | C4:1 F4:1 A4:2 | G4:3 E4:1 | F4:2 D4:2 | E4:4"
    p.chords(strings, "F C", 4, 0, 0.26)
    p.pick("F C", 4, "02435342", 0.5, 0, 0.36)
    p.pick(c, 4, "02435342", 0.5, 8, 0.36)
    p.tune(fiddle, tune, 8, 0.36, 0.42, 0.7)
    p.chords(strings, c, 4, 8, 0.24)
    p.pick(c, 4, "02435342", 0.5, 40, 0.36)
    p.tune(whistle, tune, 40, 0.28, 0.6, 0.8, 2)
    p.tune(horn, "F3:4 | E3:4 | D3:4 | D3:4 | F3:4 | E3:4 | D3:4 | C3:4", 40, 0.26, 0.4, 0.8)
    p.chords(strings, c, 4, 40, 0.28)
    d = "Dm Am Bb F Gm Dm C F"
    p.pick(d, 4, "02435342", 0.5, 72, 0.34)
    p.tune(fiddle, "D5:3 C5:1 | A4:4 | Bb4:2 D5:2 | C5:4 | Bb4:2 A4:1 G4:1 | A4:2 F4:2 | G4:2 E4:2 | F4:4", 72, 0.32, 0.42, 0.8)
    p.chords(strings, d, 4, 72, 0.28)
    return p.finish(3, False)


def hearth():
    p = Page(168, 6 * 48, 4)
    c1, c2 = "Dm Dm C C Dm Dm C Dm", "F F C C Dm Bb C Dm"
    jig1 = "D4:2 F4:1 A4:2 A4:1 | G4:1 A4:1 G4:1 F4:2 D4:1 | E4:2 G4:1 C5:2 G4:1 | E4:1 F4:1 E4:1 C4:3 | D4:2 F4:1 A4:2 A4:1 | D5:1 C5:1 A4:1 G4:1 F4:1 D4:1 | E4:1 F4:1 G4:1 E4:2 C4:1 | D4:3 D4:3"
    jig2 = "A4:2 C5:1 F5:2 C5:1 | A4:1 Bb4:1 A4:1 F4:3 | G4:2 C5:1 E5:2 C5:1 | G4:1 A4:1 G4:1 E4:3 | D5:2 A4:1 F4:2 A4:1 | Bb4:1 C5:1 D5:1 F5:3 | E5:1 D5:1 C5:1 G4:1 A4:1 E4:1 | D4:3 D4:3"
    strum = "024024"
    at = 0
    for i, (c, tune) in enumerate(((c1, jig1), (c2, jig2), (c1, jig1), (c2, jig2), (c1, jig1), (c2, jig2))):
        p.pick(c, 6, strum, 1, at, 0.36)
        if i in (0, 2, 3, 5):
            p.tune(whistle, tune, at, 0.26, 0.62, 0.35, 2 if i < 2 else 1, 0.8)
        if i in (1, 2, 4, 5):
            p.tune(fiddle, tune, at, 0.32, 0.36, 0.35, 1, 0.8)
        p.beats("o.xo*x" if i else "o..o..", 1, 8, at, 0.3, 0.15)
        at += 48
    return p.finish(1.2, False)


def night():
    p = Page(58, 3 * 26, 5)
    p.chords(strings, "Dm Bb F C Dm Bb Gm A5", 3, 0, 0.26)
    p.pick("Dm Bb F C Dm Bb Gm A5", 3, "0.4.5.", 0.5, 0, 0.4)
    p.tune(whistle, A, 24, 0.2, 0.6, 1.0)
    p.chords(choir, CA, 3, 24, 0.16)
    p.pick(CA, 3, "0.4.5.", 0.5, 24, 0.38)
    p.tune(lute, B, 48, 0.4, 0.45, 0.6)
    p.chords(strings, CB, 3, 48, 0.26)
    p.pick("D5 D5", 3, "0.4.5.", 0.5, 72, 0.3)
    return p.finish(3.5, False)


def vault():
    p = Page(50, 4 * 20, 6)
    p.chords(choir, "D5 D5 Eb D5 D5 Bb Gm A5 D5 Eb", 8, 0, 0.3, 2, 1.0)
    p.tune(bass, "D1:80", 0, 0.12, 0.5, 0.6)
    for at, f, g in ((0, 73.4, 0.5), (15, 77.8, 0.28), (24, 73.4, 0.4), (41, 110, 0.22), (48, 73.4, 0.45), (66, 77.8, 0.3)):
        p.put(big_bell(f, 7, 1), at, g, 0.5 + 0.3 * np.sin(at), 1.2)
    p.tune(strings, "-:8 D5:3 A5:1 | G5:2 F5:1 E5:1 | Eb5:8 | -:8 D5:2 F5:2 | E5:2 Eb5:2 | D5:8 | -:8 A4:3 Bb4:1 | A4:4 | Eb5:4 D5:4", 0, 0.16, 0.6, 1.3)
    p.tune(fiddle, "-:20 D6:4 -:16 Eb6:4 -:14 A5:4 G#5:4", 0, 0.05, 0.3, 1.6)
    return p.finish(5.5, True)


def battle():
    p = Page(138, 4 * 40, 7)
    c1, c2 = "Dm Dm Bb C Dm Dm F C", "Gm Gm Dm Dm Bb C A A5"
    run, war = "r.rrr.r5", "O.xo.oO.x.o.O.xx"
    p.ostinato("Dm " * 8, 4, run, 0.5, 0, 0.42)
    p.beats("O...o...O...o.oo", 0.25, 4, 0, 0.6)
    p.beats(war, 0.25, 4, 16, 0.6)
    at = 32
    call = "D4:1.5 A4:.5 A4:2 | G4:1 F4:1 E4:1 F4:1 | D4:3 F4:1 | E4:2 C4:2 | D4:1.5 A4:.5 D5:2 | C5:1 A4:1 G4:1 A4:1 | F4:2 A4:2 | G4:2 E4:2"
    p.ostinato(c1, 4, run, 0.5, at, 0.42)
    p.tune(horn, call, at, 0.5, 0.42, 0.45)
    p.chords(strings, c1, 4, at, 0.2)
    p.beats(war, 0.25, 8, at, 0.6)
    at = 64
    p.ostinato(c2, 4, "rorrror5", 0.5, at, 0.42)
    p.tune(fiddle, "D5:1 Bb4:1 G4:1 Bb4:1 | D5:2 C5:1 Bb4:1 | A4:1 F4:1 D4:1 F4:1 | A4:4 | Bb4:2 D5:2 | C5:2 E5:2 | C#5:2 E5:2 | A5:4", at, 0.42, 0.62, 0.4)
    p.chords(choir, c2, 4, at, 0.26)
    p.beats("O.xxo.xxO.xxo.oo", 0.25, 8, at, 0.6)
    at = 96
    p.ostinato(c1, 4, run, 0.5, at, 0.42)
    p.tune(horn, call, at, 0.5, 0.42, 0.45)
    p.tune(fiddle, call, at, 0.32, 0.65, 0.4, 2)
    p.chords(choir, c1, 4, at, 0.28)
    p.beats(war, 0.25, 8, at, 0.65)
    at = 128
    p.ostinato("Dm Dm Eb Eb Dm Dm A A", 4, "rrsrrr75", 0.5, at, 0.42)
    p.beats("O..O..O.O..O..oo", 0.25, 8, at, 0.65)
    p.chords(strings, "Dm Dm Eb Eb Dm Dm A A", 4, at, 0.26)
    p.tune(horn, "-:8 Bb3:4 G3:4 | -:8 | A3:4 C#4:4", at, 0.45, 0.4, 0.5)
    return p.finish(1.6, True)


def prelate():
    """The bell theme itself, in the teeth of the last hall."""
    p = Page(116, 3 * 64, 8)
    drive, war = "rr.r5.", "O.oxo.O.oxox"
    c3 = "Dm Eb Dm C Bb Gm A A5"
    for at in range(0, 192, 24):
        p.put(big_bell(73.4, 6, 1), at, 0.55, 0.5, 0.7)
    p.ostinato("Dm Dm Eb Dm Dm Dm Eb A", 3, drive, 0.5, 0, 0.42)
    p.beats("O.....o.O...", 0.25, 8, 0, 0.6)
    p.chords(choir, "D5 D5 Eb D5 D5 D5 Eb A5", 3, 0, 0.32)
    for at, cs, tune, lead in ((24, CA, A, horn), (48, CB, B, horn), (96, CA, A, choir), (120, CB, B, horn)):
        p.ostinato(cs, 3, drive, 0.5, at, 0.42)
        p.tune(lead, tune, at, 0.5, 0.45, 0.6)
        p.tune(fiddle, tune, at, 0.32, 0.64, 0.5, 2)
        p.chords(choir, cs, 3, at, 0.32)
        p.beats(war, 0.25, 8, at, 0.62)
    p.ostinato(c3, 3, "rrsrr7", 0.5, 72, 0.42)
    p.beats("O..O..O.o.oo", 0.25, 8, 72, 0.65)
    p.chords(strings, c3, 3, 72, 0.34, 4)
    p.chords(choir, c3, 3, 72, 0.34, 3)
    p.chords(choir, c3, 3, 144, 0.4, 3)
    p.tune(horn, "D4:3 | Eb4:3 | F4:3 | E4:3 | D4:3 | Bb3:3 | C#4:3 | E4:3", 144, 0.45, 0.4, 0.8)
    p.beats("O...........", 0.25, 8, 144, 0.7)
    p.ostinato("Dm Eb Dm Eb Bb C A A5", 3, "rrrrrr", 0.5, 168, 0.42)
    p.beats("O.xxo.xxO.xx", 0.25, 8, 168, 0.65)
    p.chords(choir, "Dm Eb Dm Eb Bb C A A5", 3, 168, 0.36, 3)
    return p.finish(2.4, True)


PIECES = {"title": title, "road": road, "fields": fields, "hearth": hearth, "night": night, "vault": vault, "battle": battle, "prelate": prelate}


def play(name):
    x = PIECES[name]()
    path = OUT / f"sounds/music/{name}.ogg"
    x *= 0.4 / np.abs(x).max()
    raw = subprocess.run(["ffmpeg", "-hide_banner", "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", "-", "-af", "ebur128", "-f", "null", "-"], input=x.astype("<f4").tobytes(), capture_output=True).stderr.decode()
    loud = float(re.findall(r"I:\s+(-?[\d.]+) LUFS", raw)[-1])
    x *= 10 ** ((-18 - loud) / 20)
    # Rounds off the few peaks that stand above -1 dB.
    peak = np.abs(x).max()
    x = np.where(np.abs(x) > 0.6, np.sign(x) * (0.6 + 0.29 * np.tanh((np.abs(x) - 0.6) / 0.29)), x)
    encode(x, path, 2, 4)
    return f"{name}: {len(x) / RATE:.0f} s, was {loud:.1f} LUFS, peak {peak:.2f}, {path.stat().st_size // 1024} KB"


if __name__ == "__main__":
    (OUT / "sounds/music").mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor(4) as pool:
        for line in pool.map(play, sys.argv[1:] or PIECES):
            print(line, flush=True)
    enter({f"music.{name}": {"sounds": [{"name": f"dynasty:music/{name}", "stream": True}]} for name in PIECES}, {})
