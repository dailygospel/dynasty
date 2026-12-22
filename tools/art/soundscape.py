#!/usr/bin/env python3
"""Synthesises magic, the vault, voices, things, the interface and the air of places. Nothing is sampled.

    python3 tools/art/soundscape.py [group ...]

Builds on sounds.py; needs numpy and ffmpeg.
"""
import sys

import numpy as np

from sounds import BLADE, RATE, RING, add, band, bump, decay, encode, enter, hiss, publish, struck, t, thud, whoosh, OUT


def room(rng, x, seconds, wet, low=120, high=5200, before=0.012):
    """Puts a sound into a hall."""
    n = int(seconds * RATE)
    s = np.arange(n) / RATE
    tail = band(rng.standard_normal(n), low, high) * np.exp(-6.9 * s / seconds) * np.minimum(1, s / 0.004)
    # Highs die first, as they do between stone walls.
    tail += 0.6 * band(rng.standard_normal(n), low, high * 0.3) * np.exp(-5 * s / seconds)
    size = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(tail, size), size)
    y /= np.abs(y).max() + 1e-9
    return add((x / (np.abs(x).max() + 1e-9), 0, 1), (y, before, wet))


def glide(f0, f1, seconds, power=1.0):
    s = np.linspace(0, 1, int(seconds * RATE)) ** power
    return 2 * np.pi * np.cumsum(f0 * (f1 / f0) ** s) / RATE


def swell(x, peak):
    """Rises until a share of its length, then falls."""
    k = np.linspace(0, 1, len(x))
    return x * np.where(k < peak, (k / peak) ** 2, np.clip((1 - k) / (1 - peak), 0, 1) ** 1.5)


def crackle(rng, seconds, rate, low, high, level=1.0):
    """Many tiny snaps, as from burning wood or splitting ice."""
    x = np.zeros(int(seconds * RATE) + 4000)
    for at in np.cumsum(rng.exponential(1 / rate, int(rate * seconds * 2))):
        i = int(at * RATE)
        if i >= int(seconds * RATE):
            break
        n = rng.integers(120, 1100)
        x[i:i + n] += rng.standard_normal(n) * np.exp(-np.arange(n) / (n / 6)) * rng.uniform(0.15, 1) ** 2 * level
    return band(x, low, high)


def chime(rng, notes, life, gap=0.0, glassy=0.4):
    """Glass or small bells, one after the other."""
    parts = []
    for i, f in enumerate(notes):
        s = t(life * 5)
        x = np.exp(-s / life) * np.sin(2 * np.pi * f * s) + glassy * np.exp(-s / (life * 0.45)) * np.sin(2 * np.pi * f * 2.756 * s + 1) \
            + glassy * 0.5 * np.exp(-s / (life * 0.2)) * np.sin(2 * np.pi * f * 5.404 * s)
        parts.append((x * np.minimum(1, s / 0.002), i * gap * rng.uniform(0.9, 1.1), rng.uniform(0.8, 1)))
    return add(*parts)


def bell(rng, base, seconds):
    """A great bell: hum, prime, tierce, quint, nominal and the clang of the clapper."""
    s = t(seconds)
    x = np.zeros_like(s)
    for ratio, level, life in ((0.5, 0.9, 1), (1, 0.8, 0.62), (1.19, 0.75, 0.5), (1.5, 0.35, 0.36), (2, 1, 0.42), (2.52, 0.4, 0.22), (3.01, 0.42, 0.2), (4.1, 0.34, 0.13), (5.43, 0.26, 0.09),
                               (6.8, 0.18, 0.06), (8.2, 0.12, 0.04)):
        f = base * ratio
        for d in (1 - 0.0009, 1 + 0.0011):
            x += 0.5 * level * np.exp(-s / (life * seconds * 0.42)) * np.sin(2 * np.pi * f * d * s + rng.uniform(0, 6))
    return add((x * np.minimum(1, s / 0.004), 0, 1), (struck(rng, 0.5, base * 5.2, BLADE), 0, 0.35), (decay(hiss(rng, 0.2, 600, 6000), 0.02), 0, 0.5), (thud(rng, 0.5, 120, 44, 0.12), 0, 0.5))


VOWELS = {"a": (730, 1090, 2440), "e": (530, 1840, 2480), "i": (300, 2200, 2950), "o": (500, 880, 2400), "u": (320, 800, 2250), "m": (260, 900, 2200)}


def voice(rng, seconds, pitch, vowels, breath=0.15, rough=0.02, size=1.0, tilt=1.1):
    """A throat: harmonics of a moving pitch, shaped by the mouth."""
    s = t(seconds)
    k = np.linspace(0, 1, len(s))
    f0 = np.interp(k, np.linspace(0, 1, len(pitch)), pitch)
    wander = np.interp(k, np.linspace(0, 1, int(seconds * 60) + 2), rng.standard_normal(int(seconds * 60) + 2))
    f0 = f0 * (1 + rough * wander + 0.006 * np.sin(2 * np.pi * 5.6 * s))
    phase = 2 * np.pi * np.cumsum(f0) / RATE
    spots = np.linspace(0, 1, len(vowels))
    mouth = [np.interp(k, spots, [VOWELS[v][i] * size for v in vowels]) for i in range(3)]
    out = np.zeros_like(s)
    for h in range(1, int(4200 / min(pitch)) + 1):
        f = f0 * h
        gain = sum(g * np.exp(-((f - m) / w) ** 2) for m, w, g in zip(mouth, (110, 150, 210), (1, 0.55, 0.3))) + 0.02
        out += gain / h ** (tilt - 1) * np.sin(phase * h + rng.uniform(0, 1)) * (f < 9000)
    out /= np.abs(out).max() + 1e-9
    air = hiss(rng, seconds, 500, 5000)
    return out * (1 + 0.5 * rough * 10 * wander) + breath * air


# ---- magic

def fizzle(r):
    return add((swell(hiss(r, 0.35, 900, 5000), 0.15), 0, 0.7), (crackle(r, 0.4, 40, 1500, 9000), 0.02, 0.8), (np.sin(glide(520, 150, 0.32)) * np.exp(-t(0.32) / 0.09), 0, 0.5))


def gather_fire(r):
    roar = swell(hiss(r, 0.5, 90, 900), 0.8)
    return add((roar, 0, 1), (swell(hiss(r, 0.5, 1200, 5200), 0.85), 0, 0.35), (crackle(r, 0.5, 60, 1200, 8000), 0, 0.6), (swell(np.sin(glide(70, 190, 0.5, 2)), 0.85), 0, 0.6))


def gather_frost(r):
    shine = add(*[(swell(np.sin(glide(f, f * 1.25, 0.7, 2) + r.uniform(0, 6)), 0.85), 0, g) for f, g in ((1320, 0.2), (1980, 0.16), (2970, 0.1), (3960, 0.06))])
    return add((shine, 0, 1), (swell(hiss(r, 0.7, 3000, 11000), 0.85), 0, 0.5), (crackle(r, 0.68, 45, 3000, 12000), 0, 0.7), (swell(hiss(r, 0.7, 160, 520), 0.8), 0, 0.35))


def gather_light(r):
    root = 392
    x = add(*[(swell(np.sin(2 * np.pi * root * m * t(1.0) + r.uniform(0, 6)) * (1 + 0.15 * np.sin(2 * np.pi * 5 * t(1.0))), 0.8), 0, g) for m, g in ((1, 0.4), (1.5, 0.3), (2, 0.25), (3, 0.12))])
    return add((x, 0, 0.9), (swell(voice(r, 1.0, [196, 196], "uoa", 0.2, 0.01), 0.8), 0, 0.25), (chime(r, [root * m for m in (4, 5, 6, 8)], 0.16, 0.16), 0.1, 0.16))


def gather_bell(r):
    s = t(0.95)
    hum = sum(g * np.sin(2 * np.pi * 73 * m * s + r.uniform(0, 6)) for m, g in ((1, 1), (2.02, 0.5), (2.4, 0.4), (4.1, 0.2)))
    return add((swell(hum * (1 + 0.4 * np.sin(2 * np.pi * 9 * s)), 0.88), 0, 0.9), (swell(hiss(r, 0.95, 300, 2600), 0.9), 0, 0.3))


def cast_fire(r):
    return room(r, add((thud(r, 0.35, 180, 52, 0.1), 0, 1), (decay(hiss(r, 0.55, 200, 2200), 0.13, 0.008), 0, 1), (whoosh(r, 0.4, 400, 2600, 0.8), 0.01, 0.7), (crackle(r, 0.5, 70, 900, 8000), 0.03, 0.5)), 0.5, 0.25)


def cast_frost(r):
    return room(r, add((whoosh(r, 0.3, 900, 5200, 0.3), 0, 0.9), (struck(r, 0.6, r.uniform(1500, 1700), RING), 0, 0.35), (chime(r, [2637, 3951, 5274], 0.09, 0.018), 0, 0.3), (decay(hiss(r, 0.1, 3500, 13000), 0.012), 0, 0.8),
                       (thud(r, 0.2, 230, 80, 0.05), 0, 0.5)), 0.6, 0.3, high=9000)


def cast_light(r):
    f = 523.25
    return room(r, add((chime(r, [f, f * 1.25, f * 1.5, f * 2, f * 2.5, f * 3], 0.34, 0.055, 0.25), 0, 0.5), (swell(voice(r, 1.3, [261.6, 261.6], "oa", 0.2, 0.008), 0.25), 0, 0.3), (swell(voice(r, 1.3, [392, 392], "oa", 0.2, 0.008), 0.3), 0, 0.22),
                       (swell(hiss(r, 0.9, 2500, 9000), 0.2), 0, 0.14)), 1.6, 0.5)


def cast_bell(r):
    return room(r, add((bell(r, 98, 2.2), 0, 1), (thud(r, 0.6, 110, 34, 0.18), 0, 0.9), (whoosh(r, 0.5, 150, 800, 1), 0.02, 0.6)), 2.0, 0.4)


def impact_fire(r):
    return room(r, add((thud(r, 0.7, 150, 34, 0.2), 0, 1.3), (decay(hiss(r, 1.1, 90, 1500), 0.2, 0.002), 0, 1.1), (decay(hiss(r, 0.3, 1500, 9000), 0.035), 0, 0.8), (decay(crackle(r, 1.2, 60, 700, 9000), 0.5), 0.05, 0.8),
                       (decay(hiss(r, 0.9, 300, 2800), 0.28, 0.05), 0.04, 0.4)), 0.9, 0.35)


def impact_frost(r):
    bits = [(struck(r, 0.2, r.uniform(1800, 5200), [(1, 1, 0.03), (2.7, 0.6, 0.02), (5.1, 0.3, 0.01)], 0.1), r.uniform(0.005, 0.4) ** 1.4, r.uniform(0.1, 0.45)) for _ in range(26)]
    return room(r, add((thud(r, 0.3, 240, 70, 0.07), 0, 0.9), (decay(hiss(r, 0.35, 1800, 13000), 0.045), 0, 1.1), (struck(r, 0.7, r.uniform(1250, 1450), RING), 0, 0.3), *bits), 0.8, 0.3, high=10000)


def impact_light(r):
    return cast_light(r)


def impact_bell(r):
    return room(r, add((bell(r, 131, 1.2), 0, 0.8), (thud(r, 0.5, 130, 38, 0.14), 0, 1.2), (decay(hiss(r, 0.4, 150, 2400), 0.07), 0, 0.9)), 1.4, 0.4)


MAGIC = {"fizzle": (fizzle, 3, 0.5, "Spell fizzles"),
         "gather.fire": (gather_fire, 3, 0.45, "Fire gathers"), "gather.frost": (gather_frost, 3, 0.4, "Frost gathers"), "gather.light": (gather_light, 3, 0.4, "Light gathers"), "gather.bell": (gather_bell, 3, 0.6, "Bronze hums"),
         "cast.fire": (cast_fire, 3, 0.75, "Firebolt flies"), "cast.frost": (cast_frost, 3, 0.65, "Frost lance flies"), "cast.light": (cast_light, 3, 0.55, "Wounds close"), "cast.bell": (cast_bell, 3, 0.85, "Bronze rings"),
         "impact.fire": (impact_fire, 4, 0.89, "Fire bursts"), "impact.frost": (impact_frost, 4, 0.8, "Ice shatters"), "impact.light": (impact_light, 3, 0.5, "Light settles"), "impact.bell": (impact_bell, 3, 0.85, "Force strikes")}


# ---- the vault

def toll(r):
    return room(r, bell(r, r.uniform(64.6, 65.8), 6), 3.5, 0.45, high=3000)


def toll_far(r):
    x = band(bell(r, 65.4, 5), 30, 420)
    return room(r, x, 4, 0.9, high=700)


def wave(r):
    x = np.zeros(int(1.6 * RATE))
    for i in range(9):
        x += bump(hiss(r, 1.6, 90 + 40 * i, 600 + 260 * i), 0.08 + 0.15 * i, 0.17) * (1 - i / 11)
    return room(r, add((x, 0, 1), (thud(r, 0.9, 90, 28, 0.3), 0, 1.4), (np.sin(glide(320, 60, 1.4)) * np.exp(-t(1.4) / 0.5), 0, 0.25)), 1.6, 0.35)


def awake(r):
    return room(r, add((swell(hiss(r, 0.8, 200, 1600), 0.12), 0, 0.8), (swell(np.sin(glide(160, 330, 0.8)), 0.2), 0, 0.4), (chime(r, [587, 880, 1175], 0.3, 0.05), 0.02, 0.3), (thud(r, 0.3, 120, 55, 0.08), 0, 0.6)), 1.6, 0.5)


def grind(r, seconds, weight=1.0):
    """Stone over stone."""
    s = t(seconds)
    jag = np.interp(s, np.arange(0, seconds + 0.05, 0.045), r.uniform(0.25, 1, len(np.arange(0, seconds + 0.05, 0.045))))
    return hiss(r, seconds, 60, 380) * jag * weight + hiss(r, seconds, 500, 2600) * jag ** 3 * 0.35


def seal(r):
    parts = [(grind(r, 3.4) * np.minimum(1, t(3.4) / 0.4) * np.minimum(1, (3.4 - t(3.4)) / 0.5), 0.5, 1), (bell(r, 98, 3), 0, 0.5), (bell(r, 147, 3), 0.35, 0.35), (bell(r, 196, 3), 0.7, 0.3),
             (swell(voice(r, 4.0, [98, 98], "uoo", 0.2, 0.01), 0.6), 0.3, 0.4), (thud(r, 1.0, 80, 30, 0.3), 3.8, 1.3), (decay(hiss(r, 0.8, 100, 1400), 0.16), 3.8, 0.9)]
    parts += [(struck(r, 0.3, r.uniform(300, 420), BLADE), 0.6 + 0.42 * i, 0.4) for i in range(7)]
    return room(r, add(*parts), 2.8, 0.4)


def gate_shut(r):
    chain = [(struck(r, 0.2, r.uniform(900, 1700), BLADE), 0.02 + 0.05 * i, r.uniform(0.15, 0.35)) for i in range(9)]
    return room(r, add(*chain, (thud(r, 0.9, 110, 34, 0.24), 0.5, 1.5), (struck(r, 1.6, 210, RING), 0.5, 0.6), (decay(hiss(r, 0.5, 200, 3400), 0.07), 0.5, 1)), 1.8, 0.4)


def gate_open(r):
    chain = [(struck(r, 0.2, r.uniform(900, 1700), BLADE), 0.05 + 0.1 * i, r.uniform(0.15, 0.4)) for i in range(15)]
    return room(r, add(*chain, (grind(r, 1.7, 0.8), 0, 0.7), (thud(r, 0.5, 120, 50, 0.12), 1.65, 0.8), (struck(r, 0.8, 260, RING), 1.65, 0.3)), 1.6, 0.35)


def rune(r):
    s = t(0.9)
    x = sum(g * np.sin(2 * np.pi * f * s) for f, g in ((440, 0.5), (660, 0.35), (932, 0.3)))
    return room(r, add((swell(x * (1 + 0.6 * np.sin(2 * np.pi * (6 + 18 * s) * s)), 0.8), 0, 0.8), (chime(r, [1760, 1865], 0.12, 0.07), 0, 0.3)), 0.9, 0.35)


def rune_burst(r):
    return room(r, add((impact_bell(r), 0, 0.8), (np.sin(glide(1400, 90, 0.35)) * np.exp(-t(0.35) / 0.12), 0, 0.6), (decay(hiss(r, 0.5, 900, 9000), 0.06), 0, 0.9), (crackle(r, 0.6, 50, 1500, 9000), 0.03, 0.5)), 1.0, 0.35)


def ward(r):
    f = r.uniform(690, 740)
    return room(r, add((struck(r, 1.0, f, [(1, 1, 0.35), (1.5, 0.7, 0.3), (2.25, 0.5, 0.2), (4.2, 0.3, 0.08)]), 0, 0.7), (decay(hiss(r, 0.15, 2000, 9000), 0.016), 0, 0.6), (thud(r, 0.25, 260, 110, 0.06), 0, 0.5)), 1.0, 0.4)


def ward_break(r):
    return room(r, add((impact_frost(r), 0, 0.9), (bell(r, 196, 1.6), 0, 0.6), (np.sin(glide(1900, 200, 0.7)) * np.exp(-t(0.7) / 0.25), 0, 0.35), (thud(r, 0.6, 140, 36, 0.18), 0, 1)), 1.6, 0.4)


def water(r, seconds, rate):
    """Drops and gulps: short tones that rise as the bubble shrinks."""
    parts = []
    for at in np.cumsum(r.exponential(1 / rate, int(rate * seconds * 2))):
        if at > seconds:
            break
        d = r.uniform(0.03, 0.11)
        f = r.uniform(260, 1100)
        parts.append((np.sin(glide(f, f * r.uniform(1.3, 2.2), d)) * np.exp(-t(d) / (d / 3)), at, r.uniform(0.15, 0.8)))
    return add(*parts) if parts else np.zeros(100)


def rise(r):
    return room(r, add((swell(hiss(r, 1.3, 200, 2400), 0.3), 0, 0.7), (water(r, 1.2, 34), 0, 0.7), (voice(r, 1.3, [62, 88, 70], "uoa", 0.5, 0.05, 0.85), 0.15, 0.8)), 1.5, 0.4)


def drowned(r):
    p = r.uniform(58, 74)
    return room(r, add((swell(voice(r, 1.5, [p, p * 1.25, p * 0.9], r.choice(["uoa", "oau", "muo"]), 0.45, 0.06, 0.85), 0.4), 0, 1), (water(r, 1.3, 14), 0, 0.3)), 1.6, 0.4)


def drowned_death(r):
    return room(r, add((voice(r, 1.6, [130, 95, 52], "aou", 0.6, 0.07, 0.85) * np.linspace(1, 0, int(1.6 * RATE)), 0, 1), (water(r, 1.5, 40), 0.25, 0.8), (swell(hiss(r, 1.5, 300, 4000), 0.3), 0.2, 0.5)), 1.8, 0.45)


def shard(r):
    s = t(4)
    x = sum(g * np.sin(2 * np.pi * f * s + r.uniform(0, 6)) * (1 + 0.3 * np.sin(2 * np.pi * v * s)) for f, g, v in ((293.7, 0.6, 0.7), (440, 0.5, 1.1), (587.3, 0.4, 0.9), (880, 0.3, 1.7), (1174.7, 0.2, 2.3), (1480, 0.14, 1.3)))
    return room(r, add((swell(x, 0.3), 0, 0.8), (swell(voice(r, 4, [293.7, 293.7], "oao", 0.15, 0.006), 0.35), 0, 0.4), (swell(voice(r, 4, [440, 440], "oao", 0.15, 0.006), 0.4), 0, 0.3), (chime(r, [1175, 1480, 1760, 2349, 2960], 0.4, 0.22, 0.3), 0.2, 0.25)), 3, 0.5)


def slam(r):
    return room(r, add((thud(r, 1.1, 130, 28, 0.3), 0, 1.6), (decay(hiss(r, 0.7, 80, 1200), 0.11), 0, 1.2), (decay(hiss(r, 0.2, 1500, 8000), 0.02), 0, 0.7), (struck(r, 1.4, 180, RING), 0, 0.5),
                       *[(decay(hiss(r, 0.1, 500, 4000), 0.012), 0.05 + r.uniform(0, 0.5), r.uniform(0.1, 0.4)) for _ in range(14)]), 1.5, 0.35)


VAULT = {"toll": (toll, 3, 0.89, "Bell tolls"), "toll_far": (toll_far, 3, 0.6, "Bell tolls far below"), "wave": (wave, 3, 0.85, "Shockwave runs"), "wake": (awake, 3, 0.6, "Blue fire wakes"), "seal": (seal, 1, 0.89, "Great seal turns"),
         "gate_shut": (gate_shut, 3, 0.85, "Gate falls"), "gate_open": (gate_open, 3, 0.75, "Gate opens"), "rune": (rune, 3, 0.55, "Rune wakes"), "rune_burst": (rune_burst, 3, 0.85, "Rune bursts"),
         "ward": (ward, 4, 0.65, "Ward takes a blow"), "ward_break": (ward_break, 3, 0.89, "Ward breaks"), "rise": (rise, 3, 0.75, "Something rises from the water"), "drowned": (drowned, 4, 0.6, "Drowned one groans"),
         "drowned_death": (drowned_death, 3, 0.75, "Drowned one falls apart"), "shard": (shard, 1, 0.75, "Crown shard sings"), "slam": (slam, 3, 0.89, "Maul strikes stone")}


# ---- things and people

def strongbox(r):
    creak = [(struck(r, 0.07, r.uniform(280, 520), [(1, 1, 0.014), (2.3, 0.6, 0.008)], 0.05), 0.22 + 0.028 * i, r.uniform(0.2, 0.5)) for i in range(16)]
    return add((struck(r, 0.4, 820, BLADE), 0, 0.5), (thud(r, 0.2, 170, 80, 0.04), 0.02, 0.6), *creak, (thud(r, 0.4, 140, 60, 0.1), 0.72, 0.9), (chime(r, [2093, 2637, 3136], 0.1, 0.04), 0.76, 0.2))


def coin(r):
    return add(*[(struck(r, 0.35, r.uniform(2900, 4600), [(1, 0.8, 0.07), (1.53, 0.7, 0.05), (2.4, 0.4, 0.03)], 0.02), at, g) for at, g in zip(np.sort(r.uniform(0, 0.22, 6)), r.uniform(0.3, 1, 6))])


def drink(r):
    gulp = lambda: np.sin(glide(190, 340, 0.09)) * np.hanning(int(0.09 * RATE))
    return add((struck(r, 0.1, 900, [(1, 1, 0.02), (1.9, 0.5, 0.01)]), 0, 0.5), *[(gulp(), 0.18 + 0.24 * i, 0.9) for i in range(3)], (water(r, 0.7, 14), 0.15, 0.3), (swell(hiss(r, 0.4, 500, 2500), 0.3), 0.9, 0.3))


def page(r):
    x = np.zeros(int(0.42 * RATE))
    for at, g in ((0.08, 0.5), (0.18, 1), (0.3, 0.6)):
        x += bump(hiss(r, 0.42, 1300, 7500), at + r.uniform(-0.02, 0.02), 0.045) * g
    return add((x, 0, 1), (crackle(r, 0.36, 60, 1500, 8000), 0.03, 0.35))


ITEM = {"strongbox": (strongbox, 2, 0.7, "Strongbox opens"), "coin": (coin, 4, 0.5, "Coins clink"), "drink": (drink, 3, 0.55, "Someone drinks"), "page": (page, 4, 0.45, "Page turns")}


def hurt(r):
    p = r.uniform(140, 190)
    x = voice(r, 0.32, [p * 1.25, p * 1.4, p * 0.85], r.choice(["ao", "ea", "oa"]), 0.4, 0.05)
    return x * np.minimum(1, t(0.32) / 0.012) * np.exp(-t(0.32) / 0.14)


def death(r):
    p = r.uniform(135, 175)
    x = voice(r, 1.0, [p * 1.4, p * 1.3, p * 0.9, p * 0.55], r.choice(["aou", "eao"]), 0.5, 0.06)
    return x * np.minimum(1, t(1.0) / 0.015) * np.clip(1 - t(1.0), 0, 1) ** 1.3


def cry(r):
    p = r.uniform(165, 215)
    x = voice(r, 0.75, [p, p * 1.45, p * 1.5, p * 1.1], r.choice(["ea", "oa", "aa"]), 0.35, 0.06)
    return room(r, x * np.minimum(1, t(0.75) / 0.03) * np.minimum(1, (0.75 - t(0.75)) / 0.2), 0.5, 0.15)


def murmur(r):
    d = r.uniform(0.09, 0.15)
    p = r.uniform(118, 150)
    return voice(r, d, [p, p * r.uniform(0.9, 1.15)], r.choice(["ma", "mo", "eo", "au", "oe", "me"]), 0.12, 0.012, tilt=1.4) * np.hanning(int(d * RATE))


VOICE = {"hurt": (hurt, 5, 0.6, "Someone is hurt"), "death": (death, 4, 0.7, "Someone dies"), "cry": (cry, 4, 0.7, "Someone shouts"), "murmur": (murmur, 6, 0.4, "")}


# ---- interface: paper, oak, wax and a little gold

def click(r):
    return add((struck(r, 0.1, r.uniform(480, 540), [(1, 1, 0.016), (2.2, 0.5, 0.01), (4.4, 0.25, 0.005)], 0.02), 0, 0.9), (decay(hiss(r, 0.03, 1500, 7000), 0.004), 0, 0.4), (thud(r, 0.08, 180, 100, 0.02), 0, 0.5))


def tick(r):
    return struck(r, 0.08, r.uniform(1500, 1700), [(1, 1, 0.012), (2.6, 0.4, 0.006)], 0.02)


def wheel(r):
    return add((swell(hiss(r, 0.3, 700, 4200), 0.4), 0, 0.5), (chime(r, [587, 880], 0.12, 0.04), 0, 0.35))


def refuse(r):
    return add((thud(r, 0.16, 150, 90, 0.05), 0, 1), (thud(r, 0.18, 130, 75, 0.06), 0.11, 0.9), (struck(r, 0.1, 240, [(1, 1, 0.02), (1.41, 0.7, 0.02)]), 0, 0.3))


def horn(r, f, seconds):
    """A warm horn: harmonics that open as it swells."""
    s = t(seconds)
    env = np.minimum(1, s / 0.09) * np.minimum(1, (seconds - s) / (seconds * 0.45))
    ph = 2 * np.pi * f * s + 0.05 * np.sin(2 * np.pi * 5 * s)
    return sum(np.sin(ph * h) * env ** (1 + 0.35 * h) / h ** 1.15 for h in range(1, 12))


def quest(r):
    return room(r, add((horn(r, 146.8, 0.9), 0, 0.7), (horn(r, 220, 1.4), 0.32, 0.8), (horn(r, 293.7, 1.5), 0.34, 0.4), (chime(r, [880, 1175], 0.4, 0.12), 0.36, 0.14)), 1.6, 0.35)


def done(r):
    return room(r, add((thud(r, 0.4, 130, 55, 0.12), 0, 0.8), (horn(r, 220, 0.6), 0, 0.6), (horn(r, 293.7, 0.6), 0.18, 0.6), (horn(r, 370, 1.7), 0.36, 0.7), (horn(r, 146.8, 1.8), 0.36, 0.6), (chime(r, [1175, 1480, 1760], 0.45, 0.08), 0.38, 0.18)), 1.8, 0.35)


def level(r):
    return room(r, add((bell(r, 146.8, 2.4), 0, 0.5), (chime(r, [587, 740, 880, 1175, 1480], 0.5, 0.075, 0.3), 0, 0.4), (horn(r, 293.7, 1.6), 0.05, 0.4), (swell(voice(r, 1.8, [293.7, 293.7], "oa", 0.15, 0.006), 0.3), 0.05, 0.3)), 2, 0.4)


def place(r):
    return room(r, add((horn(r, 110, 1.9), 0, 0.7), (horn(r, 164.8, 1.9), 0.04, 0.5), (bell(r, 220, 2.2), 0, 0.22), (thud(r, 0.7, 80, 40, 0.25), 0, 0.6)), 2.2, 0.45)


def spell(r):
    return room(r, add((cast_light(r), 0, 0.6), (swell(hiss(r, 1.0, 1500, 8000), 0.5), 0, 0.2), (chime(r, [659, 988, 1319, 1976], 0.4, 0.09), 0.2, 0.3)), 1.6, 0.3)


def lost(r):
    return room(r, add((horn(r, 146.8, 0.7), 0, 0.6), (horn(r, 138.6, 1.6), 0.3, 0.7), (thud(r, 0.6, 90, 40, 0.2), 0, 0.8)), 1.6, 0.35)


def note(r):
    return add((page(r), 0, 0.5), (chime(r, [784, 1175], 0.14, 0.05), 0.06, 0.35))


def begin(r):
    return room(r, add((bell(r, 73.4, 5), 0, 0.7), (horn(r, 73.4, 4), 0.2, 0.6), (horn(r, 110, 4), 0.5, 0.5), (horn(r, 146.8, 4), 0.9, 0.5), (horn(r, 174.6, 3.8), 1.4, 0.45), (swell(voice(r, 4.6, [146.8, 146.8], "uoa", 0.2, 0.008), 0.5), 0.3, 0.4),
                       (thud(r, 1.0, 80, 36, 0.35), 0, 1)), 3, 0.45)


def oath(r):
    """Kneeling: a great bell, low horns that open into a major chord, and a hall full of people holding their breath."""
    choir = swell(voice(r, 5.4, [146.8, 146.8, 146.8], "uoa", 0.16, 0.006), 0.45)
    fifth = swell(voice(r, 5.0, [220, 220, 220], "uoa", 0.16, 0.006), 0.45)
    return room(r, add((bell(r, 73.4, 5.5), 0, 0.8), (thud(r, 1.2, 76, 34, 0.4), 0, 1), (horn(r, 73.4, 3.4), 0.1, 0.6), (horn(r, 110, 3.4), 0.7, 0.5), (horn(r, 146.8, 4.2), 1.3, 0.6),
                       (horn(r, 185, 4), 1.9, 0.5), (horn(r, 220, 3.8), 2.0, 0.45), (choir, 0.5, 0.5), (fifth, 1.4, 0.36), (struck(r, 1.6, 1240, RING), 1.32, 0.16),
                       (chime(r, [587, 740, 880, 1175], 0.7, 0.13), 2.0, 0.16)), 3.4, 0.5)


def won(r):
    """A nod: two warm notes up and a cup set down."""
    return room(r, add((horn(r, 220, 0.5), 0, 0.5), (horn(r, 277.2, 0.9), 0.16, 0.55), (chime(r, [880, 1109], 0.3, 0.1), 0.17, 0.22), (thud(r, 0.14, 210, 110, 0.03), 0, 0.5)), 1.0, 0.25)


def unmoved(r):
    """Fingers on a table, and a note that goes nowhere."""
    taps = [(thud(r, 0.12, 230, 130, 0.022), 0.085 * i, 0.55 + 0.12 * i) for i in range(4)]
    return room(r, add(*taps, (horn(r, 196, 0.7), 0.3, 0.32), (horn(r, 185, 0.8), 0.3, 0.26)), 0.8, 0.22)


def warm(r):
    return room(r, add((chime(r, [659, 831, 988], 0.34, 0.07, 0.25), 0, 0.5), (swell(voice(r, 0.6, [246.9, 277.2], "ma", 0.2, 0.01), 0.4), 0, 0.3)), 0.9, 0.25)


def cold(r):
    return room(r, add((chime(r, [622, 523], 0.26, 0.12, 0.2), 0, 0.42), (thud(r, 0.3, 110, 60, 0.09), 0.02, 0.6)), 0.9, 0.25)


UI = {"click": (click, 3, 0.45, ""), "tick": (tick, 3, 0.3, ""), "wheel": (wheel, 2, 0.4, ""), "refuse": (refuse, 2, 0.5, ""), "begin": (begin, 1, 0.8, ""), "quest": (quest, 1, 0.65, ""), "done": (done, 1, 0.7, ""),
      "level": (level, 1, 0.7, ""), "place": (place, 1, 0.6, ""), "spell": (spell, 1, 0.65, ""), "lost": (lost, 1, 0.6, ""), "note": (note, 3, 0.4, ""),
      "oath": (oath, 1, 0.8, "An oath is sworn"), "won": (won, 2, 0.55, ""), "unmoved": (unmoved, 2, 0.5, ""), "warm": (warm, 2, 0.45, ""), "cold": (cold, 2, 0.45, "")}


# ---- the air of places: stereo beds that loop

def loop(x, seconds, fade=3.0):
    """Cuts a bed so that its end flows into its beginning."""
    n, f = int(seconds * RATE), int(fade * RATE)
    k = np.sqrt(np.linspace(0, 1, f))[:, None]
    out = x[:n].copy()
    out[:f] = x[:f] * k + x[n:n + f] * k[::-1]
    return out


def bed(r, seconds, layers, events):
    """Slow noise with something happening in it now and then."""
    n = int(seconds * RATE)
    out = np.zeros((n, 2))
    s = np.arange(n) / RATE
    for low, high, level, drift in layers:
        for c in range(2):
            pts = int(seconds / drift) + 3
            out[:, c] += band(r.standard_normal(n), low, high) * np.interp(s, np.linspace(0, seconds, pts), r.uniform(0.35, 1, pts)) * level * 8
    for make, every, level in events:
        at = r.uniform(0, every)
        while at < seconds - 0.1:
            x = make(r)
            x = x / (np.abs(x).max() + 1e-9) * level * r.uniform(0.35, 1)
            i = int(at * RATE)
            m = min(len(x), n - i)
            pan = r.uniform(0.15, 0.85)
            out[i:i + m, 0] += x[:m] * np.sqrt(1 - pan)
            out[i:i + m, 1] += x[:m] * np.sqrt(pan)
            at += r.exponential(every) + 0.05
    return out


def bird(r):
    f = r.uniform(2400, 4200)
    parts, at = [], 0
    for _ in range(r.integers(2, 6)):
        d = r.uniform(0.05, 0.16)
        parts.append((np.sin(glide(f * r.uniform(0.85, 1.2), f * r.uniform(0.8, 1.3), d)) * np.hanning(int(d * RATE)), at, r.uniform(0.5, 1)))
        at += d + r.uniform(0.03, 0.12)
    return room(r, add(*parts), 0.9, 0.5, low=1200, high=8000)


def cricket(r):
    s = t(0.5)
    return np.sin(2 * np.pi * r.uniform(4100, 4700) * s) * (np.sin(2 * np.pi * 34 * s) > 0.2) * np.hanning(len(s))


def owl(r):
    return room(r, add((voice(r, 0.35, [390, 400], "uu", 0.1, 0.004, tilt=2.2) * np.hanning(int(0.35 * RATE)), 0, 0.7), (voice(r, 0.7, [400, 380], "uu", 0.1, 0.004, tilt=2.2) * np.hanning(int(0.7 * RATE)), 0.55, 1)), 1.8, 0.6, high=1500)


def chatter(r):
    parts, at = [], 0
    p = r.uniform(105, 230)
    for _ in range(r.integers(4, 11)):
        x = voice(r, r.uniform(0.09, 0.2), [p * r.uniform(0.9, 1.15), p * r.uniform(0.85, 1.1)], r.choice(["ma", "eo", "oa", "ie", "ao"]), 0.2, 0.015, tilt=1.5)
        parts.append((x * np.hanning(len(x)), at, r.uniform(0.5, 1)))
        at += len(x) / RATE + r.uniform(0, 0.06)
    return room(r, band(add(*parts), 150, 1800), 0.6, 0.6, high=2500)


def anvil(r):
    return room(r, add((struck(r, 0.8, r.uniform(1050, 1150), RING), 0, 0.8), (decay(hiss(r, 0.05, 2000, 9000), 0.005), 0, 0.6)), 0.7, 0.4)


def hammer(r):
    f = r.uniform(980, 1120)
    return room(r, add((struck(r, 1.1, f, RING), 0, 0.8), (struck(r, 0.3, f * 2.02, BLADE), 0, 0.3), (thud(r, 0.16, 210, 90, 0.03), 0, 0.7), (decay(hiss(r, 0.05, 2500, 10000), 0.006), 0, 0.7),
                       (struck(r, 0.5, f * 1.01, RING), r.uniform(0.13, 0.17), 0.16)), 0.6, 0.22)


def hoe(r):
    return add((thud(r, 0.2, 120, 55, 0.04), 0, 0.9), (decay(hiss(r, 0.12, 300, 2600), 0.02), 0, 0.7), (crackle(r, 0.3, 70, 400, 3200), 0.05, 0.5))


def broom(r):
    return add((swell(hiss(r, 0.42, 1400, 6500), 0.35), 0, 0.8), (crackle(r, 0.4, 130, 2200, 7500), 0.02, 0.5))


def drip(r):
    f = r.uniform(500, 1500)
    return room(r, np.sin(glide(f, f * 1.7, 0.05)) * np.exp(-t(0.05) / 0.014), 2.4, 0.7, high=6000)


def moan(r):
    return room(r, swell(voice(r, 2.6, [r.uniform(60, 90)] * 2 + [55], "uou", 0.5, 0.03, 0.8, 1.6), 0.5), 3, 0.9, high=900)


AIR = {"day": ([(120, 700, 0.35, 4), (900, 3800, 0.13, 3)], [(bird, 2.2, 0.12)]),
       "night": ([(90, 480, 0.4, 5), (600, 2200, 0.06, 4)], [(cricket, 0.7, 0.035), (owl, 17, 0.14)]),
       "town": ([(140, 900, 0.3, 4)], [(chatter, 0.9, 0.12), (anvil, 7, 0.07), (bird, 7, 0.05)]),
       "vault": ([(34, 130, 1.4, 6), (180, 620, 0.16, 4)], [(drip, 1.8, 0.2), (moan, 13, 0.2)])}


LIFE = {"hammer": (hammer, 4, 0.7, "Hammer rings on an anvil"), "hoe": (hoe, 3, 0.55, "Hoe bites the earth"), "broom": (broom, 3, 0.4, "Broom sweeps")}


def air():
    (OUT / "sounds/air").mkdir(parents=True, exist_ok=True)
    index = {}
    for n, (name, (layers, events)) in enumerate(AIR.items()):
        x = loop(bed(np.random.default_rng(700 + n), 43, layers, events), 40)
        # About -24 LUFS: felt more than heard.
        x *= 0.055 / np.sqrt((x ** 2).mean())
        encode(np.tanh(x), OUT / f"sounds/air/{name}.ogg", 2, 3)
        index[f"air.{name}"] = {"sounds": [{"name": f"dynasty:air/{name}", "stream": True}]}
    enter(index, {})
    print("air", len(AIR), "files")


if __name__ == "__main__":
    wanted = sys.argv[1:]
    for i, (group, sounds) in enumerate((("magic", MAGIC), ("vault", VAULT), ("item", ITEM), ("voice", VOICE), ("ui", UI), ("life", LIFE))):
        if not wanted or group in wanted:
            publish(group, sounds, 50000 * (i + 1), 1.25)
    if not wanted or "air" in wanted:
        air()
