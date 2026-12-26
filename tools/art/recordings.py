#!/usr/bin/env python3
"""Builds every sound effect of the game from real recordings: cut, tuned, layered and set into a room.

    python3 tools/art/recordings.py [group or group.sound ...]

The recordings are in art-src/audio/recordings, all in the public domain (CC0); art-src/audio/SOURCES.md says who made them.
Needs numpy and an ffmpeg with rubberband. Writes OGG at 44.1 kHz, several takes each, sounds.json and the subtitles.
"""
import json
import os
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "dynasty-mod/src/main/resources/assets/dynasty"
RAW = Path(os.environ.get("RECORDINGS", ROOT / "art-src/audio/recordings"))
RATE = 44100


# ---- tools of the trade

@lru_cache(64)
def tape(number, channels=1):
    """A whole recording, as samples (and channels, if there is more than one)."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(RAW / f"{number}.ogg"), "-f", "f32le", "-ac", str(channels), "-ar", str(RATE), "-"],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).astype(float)
    return x if channels == 1 else x.reshape(-1, channels)


def level(x, peak=1.0):
    return x / (np.abs(x).max() + 1e-9) * peak


def edge(x, start=0.002, end=0.02):
    """Fades both ends, so that no cut clicks."""
    x = x.copy()
    a, b = min(len(x), int(start * RATE) + 1), min(len(x), int(end * RATE) + 1)
    x[:a] *= np.linspace(0, 1, a)
    x[-b:] *= np.linspace(1, 0, b) ** 1.5
    return x


def cut(number, at, seconds, end=0.03, tight=True):
    """A piece of a recording at full level. `tight` starts it just before it is first heard."""
    x = tape(number)[max(0, int((at - 0.02) * RATE)):int((at + seconds) * RATE)]
    if tight:
        loud = np.abs(x) > 0.12 * np.abs(x).max()
        x = x[max(0, int(loud.argmax()) - int(0.003 * RATE)):]
    return level(edge(x - x.mean(), 0.002, end))


def tune(x, by):
    """Plays it faster and higher, or slower and lower, like a tape."""
    n = int(len(x) / by)
    if by > 1:
        x = band(x, 0, 19000 / by)
    return np.interp(np.arange(n) * by, np.arange(len(x)), x)


def shift(x, pitch=1.0, slower=1.0, keep=True):
    """Changes pitch and length apart from each other; `keep` leaves the size of the throat as it is."""
    pcm = level(x, 0.9).astype("<f4").tobytes()
    f = f"rubberband=pitch={pitch}:tempo={1 / slower}:formant={'preserved' if keep else 'shifted'}:pitchq=quality"
    raw = subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-af", f, "-f", "f32le", "-"], input=pcm, capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)


def band(x, low=0, high=20000, steep=2):
    """Keeps a band of frequencies, with soft shoulders."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    gain = 1 / np.sqrt(1 + (low / np.maximum(f, 1)) ** (2 * steep)) / np.sqrt(1 + (f / high) ** (2 * steep))
    return np.fft.irfft(np.fft.rfft(x) * gain, len(x))


def fade(x, life, hold=0.0):
    """Dies away after `hold` seconds, to a third in `life`."""
    s = np.arange(len(x)) / RATE
    return x * np.exp(-np.maximum(0, s - hold) / life)


def swell(x, peak=0.85, power=1.6):
    """Rises until a share of its length, then falls."""
    k = np.linspace(0, 1, len(x))
    return x * np.where(k < peak, (k / peak) ** power, np.clip((1 - k) / (1 - peak), 0, 1))


def squash(x, drive):
    """Presses it, as tape does: thicker, and louder where it is quiet."""
    return np.tanh(drive * level(x)) / np.tanh(drive)


def mix(*parts):
    """Lays (sound, level, delay in seconds) over each other."""
    parts = [(p + (0,))[:3] for p in parts]
    out = np.zeros(max(int(d * RATE) + len(x) for x, _, d in parts))
    for x, g, d in parts:
        i = int(d * RATE)
        out[i:i + len(x)] += x * g
    return out


@lru_cache(16)
def walls(seconds, low, high):
    """How a hall of stone answers a clap: a few early echoes, then a tail whose highs die first."""
    r = np.random.default_rng(int(seconds * 100))
    n = int(seconds * RATE)
    s = np.arange(n) / RATE
    noise = r.standard_normal(n)
    tail = band(noise, low, high) * np.exp(-9 * s / seconds) + 0.7 * band(noise, low, high * 0.35) * np.exp(-6 * s / seconds)
    tail *= np.clip((s - 0.012) / 0.03, 0, 1)
    for _ in range(9):
        i = int(r.uniform(0.007, 0.055) * RATE)
        tail[i:i + 40] += r.uniform(-1, 1) * np.abs(tail).max() * 2.2 * np.hanning(40)
    return tail / np.sqrt((tail ** 2).sum())


def hall(x, seconds=1.2, wet=0.25, low=140, high=6500):
    ir = walls(seconds, low, high)
    size = len(x) + len(ir)
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(ir, size), size)
    y *= np.sqrt((x ** 2).sum() / ((y ** 2).sum() + 1e-9))
    out = y * wet * 1.6
    out[:len(x)] += x
    return edge(out, 0.0005, seconds * 0.3)


def pick(takes, i):
    return takes[i % len(takes)]


# ---- shelves of recordings: (number, start, length)

CLASH = [(815763, 0.09, 0.42), (815763, 1.99, 0.5), (815763, 3.86, 0.42), (815763, 5.83, 0.45)]
RING = [(397169, 1.85, 0.6), (397169, 6.65, 0.5), (397169, 15.96, 0.5), (397169, 23.28, 0.5), (397169, 25.11, 0.55), (397169, 19.28, 0.5)]
SHIELD = [(588277, 0.01, 0.3), (588277, 9.08, 0.3), (588277, 14.05, 0.3), (588277, 17.85, 0.25)]
PUNCH = [(503277, 0.32, 0.28), (503277, 1.89, 0.3), (503277, 3.43, 0.3), (503277, 5.08, 0.3)]
SLICE = [(504615, 0.07, 0.5), (395372, 0.12, 0.32), (395373, 0.20, 0.42), (385966, 0.24, 0.2)]
GORE = [(631895, 3.52, 0.5), (631895, 4.33, 0.3), (631895, 8.91, 0.28), (631895, 9.33, 0.6), (631895, 11.62, 0.14)]
BONE = [(574752, 0.36, 0.1), (574752, 1.19, 0.18), (574752, 2.52, 0.25), (574752, 7.05, 0.17)]
SWOOSH = [(263595, 0.02, 0.2), (263595, 0.54, 0.22), (263595, 1.07, 0.24), (263595, 1.55, 0.24)]
SWIPE = [(380488, 1.10, 0.34), (380488, 2.47, 0.36), (380488, 3.47, 0.3), (380488, 4.21, 0.24)]
DOOR = [(450793, 0.36, 0.26), (450793, 1.20, 0.3), (450793, 2.07, 0.26)]
FLAME = [(159725, 0.02, 0.85), (159725, 2.02, 0.85), (159725, 4.02, 0.85), (159725, 6.02, 0.8), (159725, 8.02, 0.8)]
ANVIL = [(321889, 0.19, 0.8), (321889, 2.54, 1.0), (321889, 14.41, 1.0), (321889, 17.66, 1.4), (321889, 23.74, 1.1)]
STEEL_SCRAPE = [(52199, 1.28, 0.24), (52199, 2.33, 0.3), (52199, 3.38, 0.24), (52199, 5.58, 0.38)]
PLATE = [(616492, 0.10, 0.25), (505669, 0.69, 0.25), (184343, 0.0, 0.36), (371353, 1.82, 0.2)]


def off(shelf, i, **how):
    return cut(*pick(shelf, i), **how)


def thump(i, by=1.0):
    """Weight under a blow."""
    return fade(band(tune(pick([cut(470084, 0.02, 0.6), cut(449955, 0, 0.32), cut(417994, 0.25, 0.7)], i), by), 70, 420), 0.11, 0.05)


def boom(seconds=1.6, by=1.0):
    return fade(tune(cut(408141, 0.01, 2.0, 0.6), by), seconds * 0.4, 0.05)[:int(seconds * RATE)]


# ---- a fight

def swing(r, i):
    air = tune(off(SWOOSH, i, tight=False), 1.12)
    return mix((air, 0.8), (band(off(SWIPE, i + 1, tight=False), 500), 0.45), (band(cut(60024, 0, 0.5, 0.2, tight=False), 1800), 0.09))


def swing_heavy(r, i):
    low = tune(off(SWIPE, i, tight=False), 0.66)
    return mix((low, 0.9), (tune(cut(475135, 0.09, 0.42), 0.9), 0.6), (tune(off(SWOOSH, i + 2, tight=False), 0.74), 0.6, 0.04), (band(cut(522701, 0.33, 0.6, 0.2), 700), 0.2))


def hit(r, i):
    return mix((squash(off(PUNCH, i), 2.2), 0.9), (off(SLICE, i), 0.55), (off(GORE, i), 0.4, 0.02), (thump(0), 0.45))


def hit_heavy(r, i):
    return mix((squash(tune(off(PUNCH, i + 1), 0.8), 2.6), 1), (tune(off(SLICE, i + 1), 0.86), 0.6), (off(BONE, i + 1), 0.55, 0.012), (cut(495118, 0.07, 0.3), 0.35, 0.03), (off(GORE, i + 3), 0.45, 0.05),
               (thump(0, 0.8), 0.9), (cut(504626, 0.12, 0.6), 0.4))


def hit_mail(r, i):
    """Steel on somebody in steel: it dents, and it hurts all the same."""
    return mix((squash(off(PUNCH, i), 2.2), 0.8), (off(PLATE, i), 0.55), (band(off(CLASH, i), 900), 0.4), (off(SLICE, i + 2), 0.2), (thump(1), 0.5), (band(off(PLATE, i + 1), 1500), 0.12, 0.09))


def block_wood(r, i):
    return mix((cut(370203, 0, 0.5), 0.7), (off(DOOR, i), 0.8), (off(SHIELD, i), 0.55), (cut(616493, 0.09, 0.2), 0.5), (thump(1), 0.5))


def block_steel(r, i):
    return hall(mix((off(CLASH, i), 0.9), (off(RING, i), 0.38), (band(cut(371353, [0.01, 0.58, 1.21, 1.82][i % 4], 0.12), 300), 0.35), (thump(1), 0.4)), 0.5, 0.12)


def perfect(r, i):
    ring = fade(cut(760636, 0, 1.4, 0.5), 0.45, 0.1)
    return hall(mix((tune(ring, [1, 0.94, 1.06][i % 3]), 0.8), (off(CLASH, i + 1), 0.7), (fade(tune(off(RING, i + 3), 0.8), 0.3), 0.3), (thump(0), 0.8)), 1.3, 0.28)


def guard_break(r, i):
    wood = pick([(443293, 0, 0.7), (66780, 0.01, 0.5), (434146, 0, 0.4)], i)
    return hall(mix((cut(*wood), 0.85), (cut(66772, 0.04, 0.8), 0.45, 0.02), (off(SHIELD, i), 0.5), (off(CLASH, i), 0.35), (thump(0, 0.75), 1)), 0.6, 0.15)


def wall(r, i):
    grit = pick([(155934, 0.72, 0.6), (155934, 28.34, 0.45), (155934, 14.47, 0.5)], i)
    return hall(mix((cut(431019, 0.04, 0.25), 0.7), (off(RING, i), 0.5), (band(off(STEEL_SCRAPE, i), 600), 0.22, 0.02), (cut(*grit), 0.2, 0.05)), 0.5, 0.15)


def warning(r, i):
    """Steel sings as it is drawn back."""
    x = pick([(770035, 0.28, 0.6), (788532, 0.17, 0.56), (107589, 0.01, 0.6)], i)
    return hall(mix((swell(tune(cut(*x, tight=False), 1.1), 0.55, 1.0), 0.8), (swell(tune(off(SWOOSH, i), 0.8)[::-1], 0.9), 0.25)), 0.5, 0.2)


def dodge(r, i):
    cloth = pick([(399588, 0.48, 0.5), (732161, 12.19, 0.6), (555307, 1.95, 0.35)], i)
    return mix((cut(*cloth), 0.7), (tune(off(SWOOSH, i + 1), 0.85), 0.5), (cut(504626, 0.88, 0.38), 0.5, 0.2), (band(cut(19291, 0.52, 0.6), 400), 0.25, 0.1))


def exhausted(r, i):
    a, b = pick([((33939, 1.55, 1.05), None), ((33939, 2.69, 0.95), None), ((677888, 0.09, 0.42), (33939, 4.74, 0.5))], i)
    return mix((cut(*a, 0.1), 0.9), *([(cut(*b, 0.1), 0.7, 0.45)] if b else []))


def bow_draw(r, i):
    by = [1, 0.92, 1.1][i % 3]
    return mix((tune(cut(490556, 0.01, 0.9, 0.1, tight=False), by), 0.9), (tune(cut(502504, 0.04, 0.45), by * 0.9), 0.25, 0.3))


def bow_loose(r, i):
    by = [1, 0.94, 1.06][i % 3]
    return mix((tune(cut(384918, 0.07, 0.2), by), 0.7), (tune(cut(536068, 0.03, 0.1), by), 0.6), (tune(cut(394180, 0.03, 0.5, 0.2), by), 0.7), (tune(cut(179996, 0.16, 0.14), by), 0.3))


def arrow_hit(r, i):
    return mix((cut(384914, 0.07, 0.2), 0.7), (tune(cut(205938, 0.05, 0.3), [1, 1.08, 0.93][i % 3]), 0.6), (cut(325267, 0.48, 0.12), 0.5), (thump(1), 0.5))


def fall(r, i):
    """Somebody goes down for good."""
    a = pick([(417994, 0.25, 0.75), (187136, 0.36, 0.45), (504626, 0.12, 0.9), (82027, 0, 0.35)], i)
    return mix((cut(*a), 0.9), (cut(*pick([(732161, 12.19, 0.5), (399588, 1.4, 0.5)], i)), 0.3, 0.05), (thump(0), 0.5))


def draw(r, i):
    """A blade leaves its sheath."""
    return cut(*pick([(581594, 0.30, 0.95), (107589, 0.01, 0.62), (395364, 0.2, 1.2)], i), 0.15)


def sheathe(r, i):
    return mix((cut(*pick([(788532, 0.17, 0.56), (770035, 0.28, 0.6)], i), tight=False)[::-1], 0.7), (cut(371190, 0.05, 0.2), 0.25, 0.5))


COMBAT = {"swing": (swing, 4, 0.55, "Blade swings"), "swing_heavy": (swing_heavy, 4, 0.75, "Heavy blow swings"),
          "hit": (hit, 5, 0.85, "Blow lands"), "hit_heavy": (hit_heavy, 4, 0.95, "Heavy blow lands"), "hit_mail": (hit_mail, 4, 0.88, "Blow lands on armour"),
          "block_wood": (block_wood, 4, 0.85, "Shield takes a blow"), "block_steel": (block_steel, 6, 0.8, "Blades meet"),
          "perfect": (perfect, 3, 0.9, "Blow turned aside"), "guard_break": (guard_break, 3, 0.95, "Guard breaks"),
          "wall": (wall, 3, 0.6, "Blade strikes stone"), "warning": (warning, 3, 0.55, "Heavy blow coming"),
          "dodge": (dodge, 3, 0.5, "Someone dodges"), "exhausted": (exhausted, 3, 0.55, "Someone gasps for breath"),
          "bow_draw": (bow_draw, 3, 0.45, "Bow creaks"), "bow_loose": (bow_loose, 3, 0.75, "Arrow flies"), "arrow_hit": (arrow_hit, 3, 0.75, "Arrow strikes"),
          "fall": (fall, 4, 0.7, "Someone falls"), "draw": (draw, 3, 0.5, "Blade is drawn"), "sheathe": (sheathe, 2, 0.4, "Blade is put away")}


# ---- magic

def glitter(at, seconds, by=1.0):
    return tune(cut(211624, at, seconds * by, seconds * 0.4, tight=False), by)


def choir(seconds, by=1.0):
    x = cut(274121, 0.26, 2.6, 0.5, tight=False)
    return shift(x, by, seconds / 2.6, keep=False)[:int(seconds * RATE)]


def fizzle(r, i):
    return mix((tune(cut(534702, 3.43, 0.5, 0.3), [1.3, 1.45, 1.2][i % 3]), 0.7), (cut(687010, 0.09, 0.05), 0.6), (tune(off(SWOOSH, i), 0.6), 0.3))


def gather_fire(r, i):
    roar = cut(534702, [0.3, 0.9, 1.5][i % 3], 0.6, tight=False)
    return mix((swell(roar), 0.8), (swell(cut(522705, 0.75, 0.6, tight=False)), 0.6), (cut(687010, 0.32, 0.4), 0.3), (swell(band(tune(cut(529244, 3 + i, 0.4, tight=False), 0.7), 0, 200)), 0.5))


def gather_frost(r, i):
    return mix((swell(cut(452645, [0.6, 2.2, 3.8][i % 3], 0.75, tight=False)), 0.7), (swell(cut(685253, 0.25, 0.75, tight=False)), 0.7), (swell(glitter(5.0, 0.7, 1.3)), 0.35))


def gather_light(r, i):
    return mix((swell(choir(1.05, [1, 1.122, 1][i % 3])), 0.7), (swell(glitter([0.2, 4.9, 8.7][i % 3], 1.0)), 0.5))


def gather_bell(r, i):
    x = tune(cut(76405, 0.01, 1.2, 0.2), 0.66)[::-1]
    return mix((swell(level(x[-int(0.95 * RATE):]), 0.95, 1.0), 0.8), (swell(band(cut(529244, 2 + 2 * i, 0.95, tight=False), 0, 300)), 0.6))


def cast_fire(r, i):
    return hall(mix((cut(442827, 0, 0.75, 0.3), 0.8), (cut(267887, 0.01, 0.85, 0.3), 0.6), (off(FLAME, i), 0.5, 0.02), (thump(0, 0.9), 0.6)), 0.7, 0.14)


def cast_frost(r, i):
    return hall(mix((cut(507466, 0.24, 0.3), 0.7), (tune(cut(422633, 0.28, 0.34), 1.15), 0.5), (tune(cut(263913, 0.08, 0.8, 0.4), [1.2, 1.3, 1.1][i % 3]), 0.5), (glitter([0.2, 4.9, 8.7][i % 3], 0.6, 1.4), 0.35), (thump(1), 0.35)), 1.0, 0.25, high=9000)


def cast_light(r, i):
    return hall(mix((cut(562292, 0, 0.8, 0.3), 0.6), (swell(choir(1.7, [1, 1.122, 0.89][i % 3]), 0.25), 0.6), (glitter([0.2, 4.9, 13.8][i % 3], 1.6), 0.45)), 1.8, 0.35)


def cast_bell(r, i):
    return hall(mix((fade(tune(cut(73678, 0, 2.6, 0.6), [0.84, 0.8, 0.88][i % 3]), 0.7, 0.1), 0.9), (boom(1.4), 0.8), (tune(off(SWIPE, i), 0.5), 0.4)), 1.8, 0.3)


def embers(seconds, at=5.8):
    return fade(cut(508110, at, seconds, 0.4, tight=False), seconds * 0.35)


def impact_fire(r, i):
    burst = pick([(431174, 0, 0.6), (336004, 0, 0.4), (843249, 0, 0.45), (431174, 0, 0.6)], i)
    return hall(mix((squash(tune(cut(*burst), [1, 0.85, 0.8, 0.88][i % 4]), 1.6), 0.9), (cut(124544, 0.1, 1.4, 0.6), 0.45), (tune(off(FLAME, i), 0.8), 0.7, 0.03), (boom(1.3), 0.4), (embers(1.6, 5.8 + 3 * i), 0.4, 0.15),
                    (band(cut(703247, 0.0, 1.0, 0.5), 300), 0.35, 0.03)), 1.0, 0.2)


def impact_frost(r, i):
    crack = pick([(329744, 4.93, 0.35), (329744, 6.28, 0.5), (422633, 0.28, 0.4), (329744, 5.62, 0.45)], i)
    return hall(mix((cut(*crack), 0.8), (tune(cut(263913, 0.08, 1.4, 0.5), [1, 1.1, 0.92, 1.04][i % 4]), 0.7), (cut(212698, 0.5, 0.55, 0.2), 0.4, 0.01), (thump(0), 0.8), (glitter(8.7, 0.7, 1.5), 0.2, 0.08)), 0.9, 0.22, high=9000)


def impact_light(r, i):
    return hall(mix((glitter([4.9, 13.8, 0.2][i % 3], 1.2), 0.6), (swell(choir(1.3, [1.122, 1, 1.26][i % 3]), 0.3), 0.5)), 1.6, 0.35)


def impact_bell(r, i):
    return hall(mix((fade(tune(cut(76405, 0.01, 1.8, 0.6), [0.8, 0.75, 0.86][i % 3]), 0.4, 0.05), 0.8), (boom(1.2), 0.9), (off(PUNCH, i), 0.5), (thump(0), 0.6)), 1.3, 0.28)


def spark(i, seconds, by=1.0):
    """A crackle of lightning, from a different place every time."""
    return tune(cut(398274, [0.2, 1.1, 1.9, 2.5][i % 4], seconds * by, seconds * 0.3, tight=False), by)


def stones(at, seconds, by=1.0):
    return tune(cut(703247, at, seconds * by, seconds * 0.5, tight=False), by)


def gather_storm(r, i):
    return mix((swell(spark(i, 0.7, [1.2, 1.35, 1.1][i % 3])), 0.55), (swell(cut(160421, 0.35, 0.65, tight=False)), 0.35), (swell(band(cut(529244, 2 + i, 0.7, tight=False), 0, 220)), 0.5))


def cast_storm(r, i):
    return hall(mix((tune(cut(136542, 0, 0.55, 0.2), [1, 0.9, 1.12][i % 3]), 0.8), (tune(cut(475094, 0.05, 1.1, 0.6), [1.15, 1, 1.25][i % 3]), 0.75), (spark(i + 1, 0.5), 0.4, 0.04), (thump(0, 0.8), 0.5)), 1.4, 0.22, high=9000)


def impact_storm(r, i):
    return hall(mix((tune(cut(136542, 0.1, 0.5, 0.25), [1.3, 1.15, 1.45, 1.05][i % 4]), 0.8), (tune(cut(160421, 0.6 + 0.2 * i, 0.5, 0.3), 1.2), 0.5, 0.02), (thump(1), 0.6), (boom(0.9), 0.3)), 1.0, 0.2, high=9000)


def gather_star(r, i):
    return mix((swell(tune(cut(534702, [0.3, 0.9, 1.5][i % 3], 0.7, tight=False), 0.7), 0.9), 0.6), (swell(band(cut(529244, 3 + i, 1.0, tight=False), 0, 260), 0.9), 0.8), (swell(choir(1.0, [0.75, 0.84, 0.7][i % 3]), 0.9), 0.45))


def cast_star(r, i):
    """It is heard long before it lands: a roar that falls."""
    fall = tune(cut(522705, 0.2, 1.5, 0.3, tight=False), [0.62, 0.56, 0.68][i % 3])
    return hall(mix((swell(fall[:int(1.5 * RATE)], 0.92, 2.2), 0.9), (swell(tune(cut(534702, 0.4, 1.0, tight=False), 0.68), 0.93, 2.4), 0.6), (swell(glitter(4.9, 1.4, 0.8), 0.8), 0.3)), 1.4, 0.25)


def impact_star(r, i):
    blast = pick([(431174, 0, 0.9), (336004, 0, 0.6), (843249, 0, 0.8)], i)
    return hall(mix((squash(tune(cut(*blast), [0.7, 0.62, 0.66][i % 3]), 2.0), 1.0), (cut(124544, 0.1, 2.0, 0.9), 0.7), (boom(2.0, 0.8), 0.9), (stones(0.0, 1.6), 0.5, 0.08), (tune(off(FLAME, i), 0.6), 0.6, 0.03), (embers(2.4, 5.8 + 3 * i), 0.4, 0.3)), 2.4, 0.3)


def gather_ward(r, i):
    return mix((swell(tune(cut(421829, 0.0, 1.0, 0.3, tight=False), [1.5, 1.68, 1.33][i % 3])), 0.6), (swell(cut(249818, 0.7, 0.8, tight=False)), 0.55), (swell(glitter(5.0, 0.8, 1.1)), 0.25))


def cast_ward(r, i):
    return hall(mix((tune(cut(249818, 1.0, 1.7, 0.8), [1, 1.12, 0.92][i % 3]), 0.8), (fade(tune(cut(421829, 0.0, 1.8, 0.8), [1.5, 1.68, 1.33][i % 3]), 0.6, 0.02), 0.55), (glitter([0.2, 4.9, 8.7][i % 3], 0.9, 1.2), 0.3), (thump(1, 0.8), 0.35)), 1.5, 0.3, high=8500)


def impact_ward(r, i):
    return hall(mix((tune(cut(249818, 2.9, 0.9, 0.5), [1.3, 1.15, 1.4][i % 3]), 0.7), (tune(cut(212698, 0.5, 0.55, 0.3), 1.2), 0.35), (thump(0), 0.8), (boom(1.1), 0.6), (glitter(8.7, 0.7, 1.4), 0.25, 0.05)), 1.3, 0.28, high=9000)


def gather_stone(r, i):
    return mix((swell(tune(cut(738784, [0.6, 1.6, 2.6][i % 3], 0.8, tight=False), 0.85)), 0.8), (swell(band(cut(529244, 2 + 2 * i, 0.8, tight=False), 0, 260)), 0.7))


def cast_stone(r, i):
    return hall(mix((tune(cut(743262, 0, 0.38, 0.1), [0.8, 0.9, 0.72][i % 3]), 0.6), (stones([0.0, 0.25, 0.1][i % 3], 0.8, 0.85), 0.7, 0.05), (cut(155934, [0.4, 1.4, 2.4][i % 3], 1.1, 0.6, tight=False), 0.45, 0.1), (thump(0, 0.8), 0.9), (boom(1.0), 0.4)), 0.9, 0.18)


def impact_stone(r, i):
    return hall(mix((stones([0.0, 0.2, 0.4][i % 3], 0.8), 0.7), (tune(cut(431019, 0, 0.3, 0.1), [0.8, 0.7, 0.9][i % 3]), 0.6), (thump(0, 0.8), 0.9), (cut(155934, 0.8 + i, 1.0, 0.6, tight=False), 0.35, 0.1)), 0.9, 0.18)


def gather_call(r, i):
    return mix((swell(choir(1.0, [0.6, 0.67, 0.56][i % 3])), 0.7), (swell(tune(cut(421829, 0.0, 1.0, 0.3, tight=False), 0.75)), 0.4), (swell(band(cut(529244, 4 + i, 1.0, tight=False), 0, 200)), 0.5))


def cast_call(r, i):
    return hall(mix((swell(choir(1.6, [0.67, 0.75, 0.6][i % 3]), 0.2), 0.6), (tune(cut(342204, 0.1, 0.9, 0.4), [0.7, 0.62, 0.78][i % 3]), 0.35, 0.05), (tune(off(SWOOSH, i), 0.55), 0.6), (boom(1.3), 0.45), (glitter(13.8, 0.9, 0.8), 0.25)), 2.0, 0.38)


def impact_call(r, i):
    return hall(mix((tune(cut(342204, [0.1, 0.8, 0.15][i % 3], 0.5, 0.2), [0.85, 0.95, 0.75][i % 3]), 0.6), (swell(choir(0.9, [0.75, 0.84, 0.67][i % 3]), 0.2), 0.35), (tune(off(SWOOSH, i), 0.7), 0.4)), 1.2, 0.3)


def inscribe(r, i):
    """Three taps of a small hammer, each answered by glass, and then the steel begins to sing."""
    taps = [(tune(off(RING, k), 1.6 + 0.2 * k), 0.4, 0.34 * k) for k in range(3)] + [(glitter([0.2, 4.9, 8.7][k], 0.7, 1.2), 0.3, 0.05 + 0.34 * k) for k in range(3)]
    return hall(mix(*taps, (swell(choir(2.6, 1), 0.35), 0.65, 0.7), (swell(tune(cut(421829, 0.0, 1.8, 0.8), 1.5), 0.3), 0.5, 0.8), (boom(1.6), 0.5, 1.05), (glitter(13.8, 1.8), 0.4, 1.0)), 2.6, 0.4)


def brand_fire(r, i):
    return mix((off(FLAME, i), 0.7), (tune(cut(442827, 0, 0.3, 0.15), [1.4, 1.55, 1.3][i % 3]), 0.4))


def brand_frost(r, i):
    return mix((tune(cut(507466, 0.24, 0.24), [1.4, 1.25, 1.55][i % 3]), 0.6), (glitter([0.2, 4.9, 8.7][i % 3], 0.35, 1.6), 0.35))


def brand_storm(r, i):
    return mix((spark(i, 0.3, [1.3, 1.5, 1.2][i % 3]), 0.8), (tune(cut(136542, 0.1, 0.25, 0.12), 1.6), 0.4))


def brand_light(r, i):
    return mix((glitter([0.2, 4.9, 13.8][i % 3], 0.5, 1.2), 0.6), (swell(choir(0.5, [1.12, 1, 1.26][i % 3]), 0.2), 0.4))


MAGIC = {"beacon": (lambda r, i: beacon(r, i), 2, 0.7, "A mage tower hums"), "inscribe": (inscribe, 1, 0.8, "Steel begins to sing"), "brand.fire": (brand_fire, 3, 0.45, "Emberbrand flares"), "brand.frost": (brand_frost, 3, 0.4, "Rimebrand crackles"),
         "brand.storm": (brand_storm, 3, 0.45, "Stormbrand sparks"), "brand.light": (brand_light, 3, 0.3, "Enchanted steel hums"),
         "fizzle": (fizzle, 3, 0.45, "Spell fizzles"),
         "gather.fire": (gather_fire, 3, 0.5, "Fire gathers"), "gather.frost": (gather_frost, 3, 0.45, "Frost gathers"), "gather.light": (gather_light, 3, 0.4, "Light gathers"), "gather.bell": (gather_bell, 3, 0.6, "Bronze hums"),
         "cast.fire": (cast_fire, 3, 0.8, "Firebolt flies"), "cast.frost": (cast_frost, 3, 0.7, "Frost lance flies"), "cast.light": (cast_light, 3, 0.55, "Wounds close"), "cast.bell": (cast_bell, 3, 0.88, "Bronze rings"),
         "impact.fire": (impact_fire, 4, 0.95, "Fire bursts"), "impact.frost": (impact_frost, 4, 0.88, "Ice shatters"), "impact.light": (impact_light, 3, 0.5, "Light settles"), "impact.bell": (impact_bell, 3, 0.9, "Force strikes"),
         "gather.storm": (gather_storm, 3, 0.45, "Lightning gathers"), "cast.storm": (cast_storm, 3, 0.9, "Lightning strikes"), "impact.storm": (impact_storm, 4, 0.75, "Lightning leaps"),
         "gather.star": (gather_star, 3, 0.55, "The sky hums"), "cast.star": (cast_star, 3, 0.75, "A star falls"), "impact.star": (impact_star, 3, 0.98, "A star strikes"),
         "gather.ward": (gather_ward, 3, 0.4, "Signs gather"), "cast.ward": (cast_ward, 3, 0.6, "A ward closes"), "impact.ward": (impact_ward, 3, 0.85, "A rune bursts"),
         "gather.stone": (gather_stone, 3, 0.5, "Stone stirs"), "cast.stone": (cast_stone, 3, 0.8, "Stone moves"), "impact.stone": (impact_stone, 3, 0.8, "Stone strikes"),
         "gather.call": (gather_call, 3, 0.45, "Something listens"), "cast.call": (cast_call, 3, 0.65, "Something answers"), "impact.call": (impact_call, 3, 0.55, "A spirit snarls")}


# ---- the vault

def great_bell(by=0.58, seconds=6.5):
    """The Drowned Bell: a real bell, played so slowly that it weighs forty tons."""
    x = tune(cut(73678, 0, 5.6, 1.2), by)[:int(seconds * RATE)]
    y = tune(cut(147913, 0.19, 5, 2), by * 1.04)[:int(seconds * RATE)]
    return mix((edge(x, 0.002, 1.5), 0.9), (edge(y, 0.002, 1.5), 0.35), (boom(1.8, 0.8), 0.6))


def toll(r, i):
    return hall(great_bell([0.58, 0.572, 0.588][i % 3]), 3.4, 0.32, 60, 3500)


def toll_far(r, i):
    return band(hall(great_bell([0.58, 0.572, 0.588][i % 3], 5), 4, 1.2, 50, 900), 35, 480)


def rumble(at, seconds, by=0.8):
    return band(tune(cut(529244, at, seconds * by, 0.3, tight=False), by), 25, 500)


def wave(r, i):
    water = pick([(436792, 0.01, 1.2), (442773, 0, 1.6), (316744, 0.01, 1.3)], i)
    return hall(mix((tune(cut(*water), 0.72), 0.8), (boom(1.8), 1), (rumble(2 + i, 1.8), 0.6), (tune(cut(442827, 0, 0.75), 0.6), 0.5)), 1.6, 0.25)


def wake(r, i):
    return hall(mix((tune(cut(687010, 0.32, 0.55), 0.85), 0.8), (tune(off(FLAME, i), 0.9), 0.3, 0.05), (glitter([4.9, 0.2, 8.7][i % 3], 0.9, 0.7), 0.35, 0.04), (thump(0), 0.4)), 1.6, 0.35)


def grind(at, seconds, by=0.85):
    return tune(cut(833925, at, seconds * by, 0.2, tight=False), by)


def seal(r, i):
    stone = cut(738784, 11.27, 1.2, 0.2, tight=False)
    return hall(mix((grind(0.1, 4.6), 0.9), (level(tune(cut(578490, 2.0, 4.0, 0.4, tight=False), 0.9)), 0.4), (tune(stone, 0.7), 0.4, 1.2), (tune(stone, 0.62), 0.4, 2.6), (great_bell(0.7, 3.5), 0.5), (swell(choir(4.2, 0.5), 0.7), 0.45, 0.2),
                    (rumble(1, 4.4), 0.5), *[(off(CLASH, k), 0.13, 0.6 + 0.42 * k) for k in range(7)], (cut(335976, 0, 2, 0.8), 0.6, 3.8), (boom(2, 0.8), 1, 3.8), (cut(703247, 0, 1.6, 0.8), 0.45, 3.82)), 2.8, 0.3)


def chain(at, seconds):
    return cut(199282, at, seconds, 0.12, tight=False)


def gate_shut(r, i):
    slam = tune(cut(335976, 0, 2.2, 0.9), [1, 0.93, 0.88][i % 3])
    return hall(mix((chain([4, 17, 31][i % 3], 0.6), 0.5), (slam, 0.95, 0.5), (boom(1.4, 0.9), 0.8, 0.5), (cut(434146, 0, 0.4), 0.3, 0.5), (band(chain([9, 23, 40][i % 3], 0.5), 800), 0.15, 0.62)), 1.6, 0.25)


def gate_open(r, i):
    return hall(mix((chain([4, 17, 31][i % 3], 1.7), 0.6), (grind([0.3, 1.2, 2.0][i % 3], 1.7), 0.6), (tune(cut(336888, 0.09 + 0.8 * i, 1.6, 0.2, tight=False), 0.85), 0.35), (tune(cut(335976, 0, 0.8, 0.4), 1.15), 0.4, 1.65), (thump(0), 0.6, 1.65)), 1.5, 0.25)


def rune(r, i):
    bowl = cut(421829, 0.02, 1.2, 0.2)
    return hall(mix((swell(tune(bowl, 1.5)[:int(0.9 * RATE)][::-1], 0.9), 0.6), (swell(glitter([0.4, 5.2, 9.2][i % 3], 0.9), 0.85), 0.5), (swell(rumble(4 + i, 0.9), 0.9), 0.4)), 0.9, 0.3)


def rune_burst(r, i):
    burst = pick([(336004, 0, 0.4), (843249, 0, 0.45), (431174, 0, 0.6)], i)
    return hall(mix((cut(*burst), 0.8), (boom(1.3), 0.9), (fade(tune(cut(76405, 0.01, 1, 0.4), 1.2), 0.25), 0.35), (tune(cut(263913, 0.08, 1), 1.2), 0.4), (cut(431019, 0.04, 0.2), 0.4)), 1.1, 0.28)


def ward(r, i):
    return hall(mix((fade(tune(cut(147913, 0.19, 1.6, 0.6), [2.1, 1.98, 2.25, 2.36][i % 4]), 0.22), 0.6), (off(CLASH, i), 0.45), (tune(off(RING, i), 0.7), 0.25), (thump(0), 0.6), (fade(cut(421829, 0.02, 0.9, 0.4), 0.3), 0.3)), 1.0, 0.32)


def ward_break(r, i):
    return hall(mix((cut(212698, 0.5, 0.6, 0.2), 0.8), (tune(cut(263913, 0.08, 1.5, 0.5), 0.8), 0.7), (fade(tune(cut(73678, 0, 1.8, 0.8), 1.3), 0.4), 0.5), (boom(1.5), 0.9), (glitter(8.7, 1.4, 0.8), 0.25, 0.1),
                    (tune(cut(329744, 4.93 + [0, 0.69, 1.35][i % 3], 0.4), 0.9), 0.5, 0.03)), 1.6, 0.3)


def growl(at, seconds, by=0.8):
    return shift(band(cut(366671, at, seconds, 0.25, tight=False), 110), by, 1.0, keep=False)


def rise(r, i):
    splash = pick([(316744, 0.01, 1.4), (210428, 0.02, 1.6), (442773, 0, 1.7)], i)
    return hall(mix((cut(*splash, 0.4), 0.8), (growl([0.3, 2.4, 4.6][i % 3], 1.4), 0.6, 0.2), (band(cut(235725, 6.11, 0.85, 0.3), 200), 0.3, 0.7)), 1.4, 0.3)


def drowned(r, i):
    a, by = pick([((445983, 0.02, 0.85), 0.78), ((445991, 0.02, 1.05), 0.76), ((559558, 0.5, 1.9), 0.85), ((366671, 2.4, 1.3), 0.78), ((559558, 2.6, 1.9), 0.8)], i)
    return hall(mix((shift(band(cut(*a, 0.2), 110), by, 1.15, keep=False), 0.9), (band(cut(235725, [6.11, 9.14, 11.81][i % 3], 0.6, 0.2), 200), 0.12, 0.2)), 1.4, 0.3)


def drowned_death(r, i):
    a, by = pick([((366671, 4.4, 1.8), 0.72), ((178313, 1.02, 1.7), 0.55), ((366671, 0.2, 1.8), 0.8)], i)
    splash = pick([(210428, 0.02, 1.8), (442773, 0, 1.8), (316744, 0.01, 1.4)], i)
    x = shift(band(cut(*a, 0.6), 110), by, 1.0, keep=False)
    return hall(mix((x * np.linspace(1, 0.35, len(x)), 0.9), (tune(cut(*splash, 0.5), 0.85), 0.6, 0.45), (cut(504626, 0.12, 0.6), 0.4, 0.5)), 1.7, 0.3)


def shard(r, i):
    bowl = tune(cut(421829, 0.02, 5, 2), 1.068)[:int(4.2 * RATE)]
    return hall(mix((bowl, 0.5), (tune(bowl, 1.5), 0.3, 0.2), (swell(choir(4.2, 1.122), 0.35), 0.6), (glitter(0.2, 2.9), 0.3, 0.2), (glitter(8.7, 3.0), 0.25, 1.4)), 2.8, 0.35)


def slam(r, i):
    grit = pick([(155934, 1.85, 1.6), (155934, 15.94, 1.6), (155934, 5.0, 1.6)], i)
    return hall(mix((squash(cut(703247, 0, 1.6, 0.8), 1.8), 0.8), (boom(1.8, 0.85), 1), (cut(504626, 0.12, 0.7), 0.6), (cut(431019, 0.04, 0.3), 0.5), (cut(*grit, 0.6), 0.3, 0.06)), 1.4, 0.24)


VAULT = {"toll": (toll, 3, 0.92, "Bell tolls"), "toll_far": (toll_far, 3, 0.6, "Bell tolls far below"), "wave": (wave, 3, 0.9, "Shockwave runs"), "wake": (wake, 3, 0.6, "Blue fire wakes"), "seal": (seal, 1, 0.92, "Great seal turns"),
         "gate_shut": (gate_shut, 3, 0.88, "Gate falls"), "gate_open": (gate_open, 3, 0.75, "Gate opens"), "rune": (rune, 3, 0.55, "Rune wakes"), "rune_burst": (rune_burst, 3, 0.9, "Rune bursts"),
         "ward": (ward, 4, 0.7, "Ward takes a blow"), "ward_break": (ward_break, 3, 0.92, "Ward breaks"), "rise": (rise, 3, 0.8, "Something rises from the water"), "drowned": (drowned, 5, 0.65, "Drowned one groans"),
         "drowned_death": (drowned_death, 3, 0.8, "Drowned one falls apart"), "shard": (shard, 1, 0.7, "Crown shard sings"), "slam": (slam, 3, 0.95, "Maul strikes stone")}


# ---- things

def strongbox(r, i):
    if i % 2:
        return mix((cut(271378, 2.14, 0.3), 0.6), (cut(202092, 0.67, 0.95), 0.7, 0.28), (cut(202092, 0.21, 0.3), 0.5, 0.1), (cut(174629, 6.44, 0.46), 0.15, 1.0))
    return mix((cut(371190, 0.05, 0.3), 0.6), (cut(271378, 4.67, 0.12), 0.5, 0.2), (cut(771164, 0.01, 1.05), 0.8, 0.3), (cut(174629, 5.20, 0.3), 0.15, 1.0))


def coin(r, i):
    a, b = pick([((174629, 0.16, 0.26), (565700, 0.13, 0.5)), ((174629, 3.89, 0.24), (565700, 0.5, 0.5)), ((174629, 5.20, 0.3), (565700, 0.3, 0.5)), ((174629, 6.44, 0.5), (565700, 0.7, 0.42))], i)
    return mix((cut(*a), 0.8), (cut(*b), 0.4, 0.05))


def drink(r, i):
    cork = cut(838968, 9.67, 0.24)
    gulps = [cut(187951, a, d) for a, d in ((0.26, 0.16), (0.78, 0.2), (1.25, 0.16), (1.77, 0.2))]
    return mix((cork, 0.6), *[(gulps[(i + k) % 4], 0.9, 0.42 + 0.33 * k) for k in range(3)])


def page(r, i):
    return cut(*pick([(256475, 1.77, 0.5), (256475, 3.77, 0.72), (256475, 5.97, 0.4), (256475, 8.03, 0.56), (449607, 8.59, 0.4)], i), 0.08)


ITEM = {"strongbox": (strongbox, 2, 0.7, "Strongbox opens"), "coin": (coin, 4, 0.5, "Coins clink"), "drink": (drink, 3, 0.55, "Someone drinks"), "page": (page, 5, 0.45, "Page turns")}


# ---- voices: men and women, each with throats of their own

MEN = {"hurt": [(442288, 0.68, 0.38), (442288, 1.98, 0.4), (442288, 2.68, 0.32), (457965, 0.40, 0.32), (457965, 4.58, 0.36), (457965, 6.53, 0.38), (457965, 10.27, 0.36), (547209, 0.01, 0.24)],
       "death": [(345456, 0.07, 0.75), (432057, 0.01, 0.9), (554443, 0.09, 0.72), (442288, 5.36, 0.68), (396801, 0.03, 1.3)],
       "cry": [(521830, 0.08, 1.15), (521832, 0.0, 0.75), (474651, 3.51, 0.64), (474651, 4.68, 0.45), (521831, 0.02, 1.7)],
       "effort": [(474651, 0.16, 0.44), (474651, 1.35, 0.36), (474651, 2.43, 0.3), (770124, 1.06, 0.24), (770124, 2.05, 0.3), (770124, 3.07, 0.33), (770124, 5.07, 0.34)]}
WOMEN = {"hurt": [(439515, 71.14, 0.35), (439515, 70.04, 0.33), (439515, 99.30, 0.36), (439515, 98.55, 0.32), (218190, 6.68, 0.32), (796094, 0.02, 0.28)],
         "death": [(439515, 92.96, 0.75), (439515, 72.49, 0.9), (439515, 54.33, 1.05), (439515, 53.28, 0.42)],
         "cry": [(439515, 2.54, 1.65), (439515, 15.71, 1.85), (439515, 32.69, 1.9), (439515, 88.54, 1.5)],
         "effort": [(439515, 25.86, 0.3), (439515, 46.06, 0.42), (439515, 52.10, 0.27), (439515, 64.01, 0.26), (439515, 71.91, 0.33), (439515, 100.07, 0.33)]}
HUMS = [(170781, 0.95, 0.7), (170781, 9.36, 0.66), (170781, 19.55, 0.52), (170781, 22.24, 0.4), (170781, 27.02, 0.48), (170781, 32.79, 0.45), (170779, 0.02, 0.74)]


def says(shelf):
    return lambda r, i: squash(band(cut(*pick(shelf, i), 0.08), 90), 1.3)


def murmur(r, i):
    return band(cut(*pick(HUMS, i), 0.1), 80)


def murmur_woman(r, i):
    """The same, from a smaller throat."""
    return shift(tune(cut(*pick(HUMS, i), 0.1), 1.17), 1.55, 1.1)


VOICE = {"hurt": (says(MEN["hurt"]), 8, 0.6, "Someone is hurt"), "death": (says(MEN["death"]), 5, 0.72, "Someone dies"), "cry": (says(MEN["cry"]), 5, 0.72, "Someone shouts"), "effort": (says(MEN["effort"]), 7, 0.5, "Someone strains"),
         "hurt_woman": (says(WOMEN["hurt"]), 6, 0.55, "Someone is hurt"), "death_woman": (says(WOMEN["death"]), 4, 0.66, "Someone dies"), "cry_woman": (says(WOMEN["cry"]), 4, 0.62, "Someone shouts"),
         "effort_woman": (says(WOMEN["effort"]), 6, 0.45, "Someone strains"), "murmur": (murmur, 7, 0.4, ""), "murmur_woman": (murmur_woman, 7, 0.4, "")}


# ---- interface: oak, paper, bronze and a little gold

def click(r, i):
    return mix((tune(cut(220200, 0, 0.14), [1, 0.94, 1.07][i % 3]), 0.9), (cut(321083, 0, 0.08), 0.4), (band(tune(cut(449955, 0, 0.2), 1.6), 60, 500), 0.3))


def tick(r, i):
    return tune(cut(321083, 0, 0.08), [1.5, 1.6, 1.42][i % 3])


def wheel(r, i):
    return mix((cut(59879, 0.60, 0.45), 0.5), (glitter([4.9, 0.2][i % 2], 0.6, 1.2), 0.35))


def refuse(r, i):
    knock = band(tune(cut(449955, 0, 0.3), [1.25, 1.15][i % 2]), 60, 2500)
    return mix((knock, 0.9), (tune(knock, 0.9), 0.8, 0.13))


def drum(by=1.0):
    return fade(tune(cut(408141, 0.01, 1.4, 0.4), by), 0.35, 0.05)


def horn(at=0.21, seconds=3.0, by=1.0):
    return edge(tune(cut(473601, at, seconds * by, 0.4, tight=False), by), 0.03, seconds * 0.4)


def quest(r, i):
    return hall(mix((horn(0.21, 2.4), 0.6), (drum(1.1), 0.8), (glitter(4.9, 1.6), 0.15, 0.3)), 2, 0.3)


def done(r, i):
    return hall(mix((cut(218354, 0.16, 3.2, 0.8), 0.8), (drum(1.0), 0.5), (cut(505063, 21.32, 1.05, 0.4), 0.3, 0.1)), 2, 0.25)


def level_up(r, i):
    return hall(mix((cut(505063, 26.72, 2.1, 0.6), 0.6), (swell(choir(2.6, 1.122), 0.35), 0.6, 0.1), (tune(cut(76405, 0.01, 2.6, 1), 1.0), 0.3), (glitter(13.8, 1.8), 0.25, 0.4), (drum(1.0), 0.5)), 2, 0.3)


def place(r, i):
    return hall(mix((horn(0.21, 3.2, 0.84), 0.6), (drum(0.8), 0.7), (tune(cut(76405, 0.01, 2.5, 1), 0.67), 0.2)), 2.6, 0.45)


def spell(r, i):
    return hall(mix((glitter(0.2, 2.6), 0.5), (cut(562292, 0, 0.8, 0.3), 0.4), (swell(choir(2.4), 0.4), 0.6), (cut(505063, 21.32, 1.05, 0.4), 0.3)), 2, 0.3)


def lost(r, i):
    return hall(mix((horn(0.21, 2.6, 0.7), 0.6), (drum(0.7), 1), (rumble(3, 2, 0.7), 0.3)), 2.2, 0.35)


def note(r, i):
    return mix((page(r, i), 0.5), (fade(tune(cut(421829, 0.02, 1.4, 0.6), [2.12, 2.38, 1.89][i % 3]), 0.25), 0.4, 0.05))


def begin(r, i):
    return hall(mix((great_bell(0.65, 6), 0.7), (horn(0.21, 5.4, 0.84), 0.5, 0.6), (swell(choir(5, 0.89), 0.5), 0.5, 0.4), (cut(218524, 0.14, 2.7, 0.8), 0.45, 2.4), (rumble(1, 4), 0.25)), 3, 0.35)


def bowl(pitch, seconds=0.9, life=0.3):
    """A singing bowl struck with a soft mallet, tuned to a pitch in hertz."""
    by = pitch / 275.9
    return edge(fade(tune(cut(421829, 0.02, seconds * by, 0.2, tight=False), by), life), 0.002, seconds * 0.4)


E4, G4, B4, C5, E5, G5, B5 = 329.6, 415.3, 493.9, 554.4, 659.3, 830.6, 987.8  # of E major, which the choir and the harp are in


def oath(r, i):
    """The bell, a blade laid on a shoulder, and a hall that answers in E major."""
    return hall(mix((great_bell(0.763, 5.5), 0.55), (great_bell(0.3815, 7), 0.4), (drum(0.7), 0.8), (tune(off(RING, 1), 0.8), 0.13, 1.1), (horn(0.21, 5.6, 1.042), 0.5, 0.7), (horn(0.21, 4.6, 1.561), 0.4, 1.7),
                    (swell(choir(5.2), 0.45), 0.75, 1.5), (drum(0.9), 0.6, 2.6), (tune(cut(218354, 0.16, 3.2, 0.8), 0.9766), 0.55, 2.6), (glitter(4.9, 2.4), 0.13, 2.9), (rumble(1, 5), 0.2)), 3.4, 0.4)


def coronation(r, i):
    """Three bells peal, gold comes to rest on a brow, and horns and a hall full of people answer in E major."""
    bells = [(great_bell(by, 6), k, at) for by, k, at in ((0.763, 0.5, 0.0), (0.9612, 0.34, 0.55), (1.1428, 0.3, 1.0), (0.763, 0.4, 2.6), (0.9612, 0.3, 3.2), (1.1428, 0.26, 3.8), (0.763, 0.3, 4.6))]
    people = [(swell(tune(cut(764267, at, 3.4, 0.6, tight=False), by), 0.3), k, to) for at, by, k, to in ((0.4, 1.0, 0.42, 2.9), (4.2, 0.94, 0.36, 3.4))]
    return hall(mix(*bells, *people, (tune(off(RING, 1), 0.62), 0.2, 1.1), (glitter(4.9, 1.6), 0.2, 1.15), (drum(0.7), 0.9, 2.6), (drum(0.9), 0.6, 3.1), (drum(0.7), 0.7, 3.6), (horn(0.21, 5.2, 1.042), 0.6, 2.6),
                    (horn(0.21, 4.4, 1.561), 0.5, 3.1), (horn(0.21, 3.6, 2.084), 0.3, 3.7), (swell(choir(5.6), 0.4), 0.7, 2.2), (rumble(1, 6), 0.2)), 3.6, 0.4)


def wedding(r, i):
    """Two small bells chase each other over a warm choir."""
    peal = [(great_bell([1.526, 1.9224, 2.2856, 1.9224][n % 4], 3), 0.24 + 0.05 * (n % 2), 0.36 * n) for n in range(12)]
    return hall(mix(*peal, (swell(choir(6), 0.4), 0.7, 0.5), (tune(cut(218354, 0.16, 3.2, 0.8), 0.9766), 0.6, 2.6), (glitter(4.9, 2.4), 0.2, 2.5), (horn(0.21, 4.4, 1.042), 0.2, 2.7)), 3.2, 0.4)


def rite(r, i):
    """A low bell, voices that rise until the air rings, and the sound of light let go."""
    return hall(mix((great_bell(0.5, 7), 0.55), (swell(choir(6.4, 0.75), 0.6), 0.75, 0.3), (swell(choir(5.4, 1.122), 0.75), 0.45, 1.0), (bowl(E4 / 2, 5, 2.4), 0.5, 0.2), (bowl(B4 / 2, 4, 2), 0.4, 1.6),
                    (swell(glitter(0.2, 4.2), 0.8), 0.35, 0.6), (drum(0.6), 0.9, 4.2), (glitter(4.9, 2.4), 0.25, 4.25), (rumble(1, 6), 0.3)), 3.6, 0.42)


def beacon(r, i):
    """One long breath of a tower that burns: a bowl, a chord without words, and stone that hums."""
    low = [E4 / 4, B4 / 8][i % 2]
    return hall(mix((swell(bowl(low * 2, 3.6, 3), 0.5), 0.6), (swell(choir(3.8, [0.75, 0.667][i % 2]), 0.5), 0.45), (swell(rumble(1 + i, 3.6), 0.5), 0.4), (swell(glitter(0.2 + i, 3), 0.6), 0.12, 0.3)), 2.6, 0.45)


def won(r, i):
    """Two notes up, and a cup set down on the table: agreed."""
    low, high = [(B4, E5), (G4, B4)][i % 2]
    cup = mix((tune(cut(220200, 0, 0.14), 0.8), 0.6), (band(tune(cut(449955, 0, 0.3), 1.3), 60, 1200), 0.6))
    return hall(mix((bowl(low), 0.6), (bowl(high, 1.3, 0.45), 0.8, 0.15), (bowl(high / 2, 1.3, 0.4), 0.35, 0.15), (cup, 0.55, 0.13)), 1.1, 0.22)


def unmoved(r, i):
    """Fingers drum on the table, and a note goes nowhere."""
    taps = [(0, 0.11, 0.21, 0.33), (0, 0.10, 0.22)][i % 2]
    tap = lambda k: mix((tune(cut(321083, 0, 0.08), 0.8 + 0.05 * k), 0.5), (band(tune(cut(449955, 0, 0.25), 1.9 - 0.08 * k), 190, 3000), 0.5))
    return hall(mix(*[(tap(k), 0.55 + 0.12 * k, at) for k, at in enumerate(taps)], (band(bowl(C5 / 2, 0.7, 0.13), 0, 1200), 0.4, taps[-1])), 0.7, 0.16)


def warm(r, i):
    """Somebody thinks better of you."""
    notes = [(E5, G5, B5), (B4, E5, G5)][i % 2]
    return hall(mix(*[(bowl(n, 1.1, 0.38), 0.6 - 0.08 * k, 0.1 * k) for k, n in enumerate(notes)], (bowl(notes[0] / 2, 1.3, 0.5), 0.35), (glitter([4.9, 0.2][i % 2], 0.8, 1.2), 0.1, 0.15)), 1.4, 0.28)


def cold(r, i):
    """Somebody thinks worse of you."""
    high, low = [(E5, C5), (C5, G4)][i % 2]
    return hall(mix((band(bowl(high, 0.7, 0.2), 0, 2500), 0.5), (band(bowl(low, 1.1, 0.3), 0, 1800), 0.6, 0.16), (band(bowl(low / 2, 1.1, 0.3), 0, 900), 0.45, 0.16), (thump(1, 0.8), 0.6, 0.16)), 1.2, 0.24, high=3000)


UI = {"click": (click, 3, 0.45, ""), "tick": (tick, 3, 0.25, ""), "wheel": (wheel, 2, 0.4, ""), "refuse": (refuse, 2, 0.45, ""), "begin": (begin, 1, 0.82, ""), "quest": (quest, 1, 0.65, ""), "done": (done, 1, 0.68, ""),
      "level": (level_up, 1, 0.68, ""), "place": (place, 1, 0.6, ""), "spell": (spell, 1, 0.65, ""), "lost": (lost, 1, 0.62, ""), "note": (note, 3, 0.4, ""),
      "oath": (oath, 1, 0.8, "An oath is sworn"), "crown": (coronation, 1, 0.85, "A crown is put on"), "wedding": (wedding, 1, 0.7, "Bells ring for a wedding"), "rite": (rite, 1, 0.8, "Magisters speak as one"), "won": (won, 2, 0.55, ""), "unmoved": (unmoved, 2, 0.5, ""), "warm": (warm, 2, 0.45, ""), "cold": (cold, 2, 0.45, "")}


# ---- a day's work

def hammer(r, i):
    return hall(mix((off(ANVIL, i), 0.9), (cut(521972, 0.01, 0.6), 0.25), (thump(1), 0.3)), 0.6, 0.15)


def hoe(r, i):
    return mix((cut(*pick([(503672, 4.04, 0.2), (503672, 6.32, 0.2), (503672, 9.45, 0.2)], i)), 0.8), (cut(*pick([(353907, 0.12, 0.3), (353907, 4.98, 0.3), (353907, 7.29, 0.22)], i)), 0.5, 0.02))


def broom(r, i):
    return cut(500023, *pick([(0.24, 0.4), (1.28, 0.36), (2.27, 0.34), (3.19, 0.36)], i), 0.08, tight=False)


LIFE = {"hammer": (hammer, 5, 0.7, "Hammer rings on an anvil"), "hoe": (hoe, 3, 0.55, "Hoe bites the earth"), "broom": (broom, 4, 0.4, "Broom sweeps")}


# ---- horses

EARTH = [(581833, 2.51, 0.2), (581833, 2.90, 0.2), (581833, 3.55, 0.2), (581833, 5.54, 0.2), (581833, 6.82, 0.2), (581833, 8.20, 0.2)]
CLOP = [(437103, 17.08, 0.24), (437103, 18.01, 0.26), (437103, 19.58, 0.24), (437103, 20.84, 0.24), (437103, 21.13, 0.24), (437103, 22.04, 0.24)]
COBBLES = [(479769, 4.51, 0.12), (479769, 5.21, 0.14), (479769, 5.54, 0.14), (479769, 7.19, 0.14), (479769, 12.08, 0.1), (479769, 9.47, 0.14)]
GRAVEL = [(527430, 4.92, 0.12), (527430, 7.31, 0.12), (527430, 9.58, 0.12), (527430, 4.77, 0.12), (527430, 7.58, 0.12), (159498, 3.28, 0.13)]


def hoof(i, by=1.0):
    """One hoof on earth: the thud of it, and what it throws up."""
    return mix((band(tune(off(EARTH, i), 0.72 * by), 60, 1400), 0.8), (band(off(GRAVEL, i), 700, 6000), 0.2, 0.006), (thump(i, 1.25 * by), 0.5))


def horse_walk(r, i):
    return mix((hoof(i, r.uniform(0.95, 1.1)), 0.9), (band(cut(*pick([(159498, 6.70, 0.2), (159498, 5.08, 0.16), (159498, 2.40, 0.2)], i)), 900, 7000), 0.14, 0.03))


def horse_stone(r, i):
    return hall(mix((tune(off(CLOP, i), r.uniform(0.92, 1.02)), 0.9), (off(COBBLES, i), 0.35), (thump(1, 1.3), 0.25)), 0.35, 0.1)


def horse_gallop(r, i):
    """Two beats of the four; the stride brings the rest."""
    lag = r.uniform(0.085, 0.115)
    return mix((hoof(i, 0.92), 0.8), (hoof(i + 2, 0.84), 1, lag), (off(COBBLES, i), 0.22), (off(COBBLES, i + 1), 0.28, lag), (band(off(GRAVEL, i + 3), 1200), 0.2, lag + 0.03))


def saddle(r, i):
    at = [1.0, 1.95, 2.95][i % 3]
    # A bird sings in this recording, above everything the leather has to say.
    return mix((band(cut(481831, at, 0.75, 0.2, tight=False), 160, 2400, 6), 0.9), (cut(*pick([(371190, 0.05, 0.2), (732161, 12.19, 0.5), (399588, 0.48, 0.5)], i)), 0.25, 0.1), (thump(1, 1.1), 0.3, 0.32))


def whistle(r, i):
    """Two fingers and a lot of breath: up, and then long and down."""
    call = tune(cut(617012, 0.02, 0.34, 0.06), [0.9, 0.95][i % 2])
    return hall(mix((edge(call[:int(0.16 * RATE)][::-1], 0.01, 0.03), 0.6), (shift(call, 1.12, 1.9, keep=False), 0.85, 0.21)), 1.5, 0.22, high=5200)


def horse_snort(r, i):
    x = pick([(531429, 0.18, 0.62), (538697, 4.93, 0.6), (538697, 7.74, 0.62), (437111, 6.17, 0.52), (479705, 20.22, 0.76)], i)
    return band(cut(*x, 0.15), 110, 8000)


def horse_idle(r, i):
    x = pick([(656661, 1.6, 1.75), (656661, 4.38, 0.55), (538697, 8.80, 1.0), (437110, 10.76, 1.66)], i)
    return band(cut(*x, 0.25), 120, 7000)


def neigh(x, by, end=0.3):
    return band(tune(cut(*x, end), by), 260, 6500)


def horse_hurt(r, i):
    x, by = pick([((521246, 0.42, 1.05), 0.94), ((479673, 4.29, 0.62), 0.92), ((437109, 7.00, 0.8), 0.9), ((437109, 5.90, 0.6), 0.88)], i)
    return hall(neigh(x, by), 0.7, 0.1)


def horse_death(r, i):
    x, by = pick([((479673, 16.04, 0.78), 0.72), ((437109, 7.00, 0.8), 0.7), ((521246, 0.42, 1.05), 0.74)], i)
    down = mix((off(pick([[(417994, 0.25, 0.75)], [(504626, 0.12, 0.9)]], i), 0), 1), (thump(0, 0.7), 0.9), (hoof(i, 0.8), 0.4, 0.2))
    return hall(mix((neigh(x, by, 0.6), 0.75), (tune(down, 0.8), 0.85, 0.75)), 0.7, 0.1)


HORSE = {"walk": (horse_walk, 6, 0.42, "Hooves tread"), "stone": (horse_stone, 6, 0.5, "Hooves clop on stone"), "gallop": (horse_gallop, 6, 0.62, "Horse gallops"),
         "saddle": (saddle, 3, 0.5, "Saddle creaks"), "whistle": (whistle, 2, 0.6, "Someone whistles for a horse"), "snort": (horse_snort, 5, 0.42, "Horse snorts"),
         "idle": (horse_idle, 4, 0.38, "Horse breathes"), "hurt": (horse_hurt, 4, 0.62, "Horse screams"), "death": (horse_death, 3, 0.75, "Horse goes down")}


# ---- war

def field(x, wet=0.3):
    """The open country answers late and dull: a wood, a hillside, and the hill behind it."""
    return mix((x, 1), (band(x, 120, 1500), wet, 0.31), (band(x, 120, 1000), wet * 0.6, 0.68), (band(x, 100, 650), wet * 0.4, 1.12))


def horn(at, seconds, by, by_mouth=856540):
    """A breath into a horn of cattle, as long as the player had it. Its rasp grows with the pressure, as brass and horn do."""
    x = tune(cut(by_mouth, at, seconds * by, 0.1, tight=False), by)
    k = np.linspace(0, 1, len(x))
    return edge(squash(x, 2.4) * np.minimum(1, 0.55 + k * 3), 0.03, 0.12)


def horn_charge(r, i):
    """Low and short, then a fifth above it, held until everybody runs."""
    by = [1, 0.944][i % 2]
    low, top = 0.5 * by, 0.954 * by
    return field(mix((horn(1.6, 0.62, low, 704440), 0.8), (horn(5.35, 0.5, top), 0.45, 0.06), (horn(1.5, 2.5, low, 704440), 0.9, 0.8), (horn(0.55, 2.0, top), 0.75, 0.84), (horn(2.2, 1.9, 2 * low, 704440), 0.35, 1.0)), 0.34)


def horn_reserve(r, i):
    """Twice, and a third time higher: there are more of us."""
    by = [1, 0.944][i % 2]
    return field(mix((horn(5.35, 0.32, 0.954 * by), 0.8), (horn(10.0, 0.32, 0.954 * by), 0.8, 0.44), (horn(2.0, 1.4, by, 704440), 0.75, 0.88), (horn(1.5, 1.4, 0.5 * by, 704440), 0.55, 0.88)), 0.34)


def horn_retreat(r, i):
    """Falls, and has not the breath to rise again."""
    by = [1, 0.944][i % 2]
    x = horn(2.0, 1.0, 0.75 * by, 704440)
    y = horn(3.0, 2.3, 0.595 * by, 704440)
    n = len(y)
    droop = np.cumsum(1 - 0.09 * np.clip((np.arange(n) / n - 0.65) / 0.35, 0, 1) ** 2)
    y = np.interp(droop, np.arange(n), y)
    return field(mix((x, 0.8), (y, 0.9, 1.02), (horn(0.55, 2.0, 0.567 * by), 0.35, 1.05)), 0.42)


def horn_short(r, i):
    return field(mix((horn(2.0, 0.2, 0.75, 704440), 0.7), (horn(3.0 + i, 1.0, 1.0, 704440), 0.85, 0.24), (horn(5.4, 0.9, 0.954), 0.3, 0.26)), 0.24)


def lance(r, i):
    """Ash wood bursts on somebody who had other plans."""
    wood = pick([(443293, 0, 0.7), (66780, 0.01, 0.5), (434146, 0, 0.4)], i)
    chips = pick([(66772, 0.04, 0.8), (66780, 0.1, 0.5), (443293, 0.12, 0.6)], i)
    return field(mix((squash(cut(*wood), 2), 1), (band(cut(*chips), 1200), 0.4, 0.05), (squash(off(PUNCH, i), 2.4), 0.8), (off(PLATE, i), 0.4), (off(SLICE, i), 0.35), (thump(0, 0.7), 1.1)), 0.12)


def trample(r, i):
    body = pick([(417994, 0.25, 0.7), (504626, 0.12, 0.9), (187136, 0.36, 0.45)], i)
    return mix((cut(*body), 0.9), (hoof(i, 0.8), 0.8, 0.02), (hoof(i + 1, 0.8), 0.7, 0.13), (squash(off(PUNCH, i + 1), 2.4), 0.6), (off(PLATE, i), 0.25, 0.06), (off(BONE, i), 0.25, 0.1), (thump(0, 0.75), 0.9))


def crowd(number, at, seconds, by=1.0):
    return shift(cut(number, at, seconds, 0.5, tight=False), by, keep=False) if by != 1 else cut(number, at, seconds, 0.5, tight=False)


def roar(r, i):
    """A whole line opens its mouth and runs."""
    at = [1.0, 3.4, 5.6][i % 3]
    return field(mix((swell(crowd(764267, at, 3.0), 0.25, 0.7), 0.9), (swell(crowd(764267, 9.4 - at, 3.0, 0.87), 0.3, 0.7), 0.6, 0.05), (swell(crowd(563011, 0.6 + 2.5 * i, 2.8, 0.94), 0.3, 0.8), 0.35, 0.1),
                     *[(says(MEN["cry"])(r, i + k), 0.28, 0.15 + 0.35 * k) for k in range(4)]), 0.2)


def victory(r, i):
    """Everybody who is still there, at once."""
    return field(mix((swell(crowd(480793, 6 + 5 * i, 5.5), 0.3, 0.6), 0.75), (swell(crowd(675103, 0.3 + 4 * i, 5.0), 0.25, 0.6), 0.7, 0.2), (swell(crowd(480793, 14 + 3 * i, 5.0, 0.9), 0.35, 0.6), 0.5, 0.5), (horn(2.0, 1.2, 1.0, 704440), 0.16, 0.9),
                     (horn(1.5, 1.6, 0.5, 704440), 0.2, 2.2), *[(off(SHIELD, k), 0.25, 0.6 + 0.42 * k + r.uniform(0, 0.03)) for k in range(9)]), 0.2)


def volley(r, i):
    """Twenty strings, not quite together."""
    air = [(tune(cut(394180, 0.03, 0.5, 0.2), r.uniform(0.85, 1.2)), r.uniform(0.15, 0.4), t) for t in np.sort(r.uniform(0.02, 0.42, 14))]
    strings = [(tune(cut(384918, 0.07, 0.2), r.uniform(0.85, 1.15)), r.uniform(0.2, 0.5), t) for t in np.sort(r.uniform(0, 0.34, 12))]
    return field(mix(*air, *strings, (swell(band(tune(cut(475135, 0.09, 0.42), 0.6), 500, 7000), 0.4), 0.4, 0.2)), 0.12)


def din(r, i):
    """A battle, heard from the next hill."""
    steel = [(off(CLASH if r.random() < 0.6 else RING, int(r.integers(12))), r.uniform(0.1, 0.4), t) for t in np.sort(r.uniform(0.2, 5.6, 26))]
    wood = [(off(SHIELD, int(r.integers(12))), r.uniform(0.15, 0.5), t) for t in np.sort(r.uniform(0.2, 5.6, 16))]
    men = [(says(MEN[["cry", "effort", "hurt"][int(r.integers(3))]])(r, int(r.integers(20))), r.uniform(0.15, 0.4), t) for t in np.sort(r.uniform(0.2, 5.0, 12))]
    x = mix((swell(crowd(563011, 1 + 4 * i, 6.2, 0.95), 0.5, 0.4), 0.45), *steel, *wood, *men)
    return field(band(x, 130, 2400), 0.4)


CREAK = [(502504, 0.04, 0.45), (336888, 0.09, 1.6), (336888, 0.89, 1.6)]
ROCKS = [(155934, 1.85, 1.6), (155934, 15.94, 1.6), (155934, 5.0, 1.6), (155934, 14.47, 1.4), (155934, 28.34, 1.2)]


def creak(i, by=0.7):
    """Green oak under a load."""
    n, at, seconds = pick(CREAK, i)
    return tune(cut(n, at, seconds, 0.2, tight=False), by)


def planks_burst(i, by=1.0):
    return tune(squash(cut(*pick([(443293, 0, 0.7), (66780, 0.01, 0.5), (66772, 0.04, 0.8)], i)), 2.2), by)


def ram(r, i):
    """Two tons of trunk and iron against two hands of oak."""
    door = tune(off(DOOR, i), 0.62)
    return field(mix((squash(door, 2.6), 0.9), (thump(1, 0.55), 1.2), (boom(1.1, 0.8), 0.8), (planks_burst(i, 0.72), 0.32, 0.012), (tune(cut(335976, 0, 1.2, 0.6), 0.8), 0.22, 0.01), (band(cut(199282, 4 + 9 * i, 0.7, 0.3, tight=False), 700), 0.12, 0.08)), 0.3)


def gate(r, i):
    """The bar goes, the hinges go, and everything lands on the cobbles."""
    x = mix((ram(r, i), 0.8), (planks_burst(0, 0.7), 0.9, 0.05), (planks_burst(1, 0.62), 0.7, 0.22), (planks_burst(2, 0.8), 0.6, 0.4), (creak(1, 0.6), 0.4, 0.3), (tune(cut(335976, 0, 2.2, 0.9), 0.74), 0.7, 0.85), (boom(1.8, 0.7), 1, 0.86),
            (tune(off(DOOR, i), 0.5), 0.7, 0.88), (planks_burst(2, 0.9), 0.35, 1.2), (cut(*pick(ROCKS, 3), 0.6), 0.2, 0.95))
    return field(x, 0.28)


def roll(r, i):
    """Solid wheels on turf, and an axle that has never seen fat."""
    turf = band(cut(*pick(ROCKS, i), 0.5), 90, 900)
    return mix((swell(turf, 0.5, 1), 0.55), (swell(creak(i, 0.52), 0.4, 1), 0.7, 0.05), (band(creak(i + 1, 0.8), 300, 3000), 0.3, 0.6), (thump(1, 0.6), 0.4, 0.35), (thump(1, 0.7), 0.3, 1.0))


def ladder(r, i):
    """Ash wood knocks against stone, twice, and lies still."""
    knock = tune(cut(325267, 0.48, 0.2), 0.7)
    return field(mix((knock, 0.9), (tune(off(SHIELD, i), 0.75), 0.6), (cut(431019, 0.04, 0.25), 0.35), (tune(off(SHIELD, i + 1), 0.85), 0.4, 0.16), (tune(knock, 1.1), 0.35, 0.17), (thump(1, 0.8), 0.6)), 0.16)


def topple(r, i):
    air = swell(band(tune(cut(475135, 0.09, 0.42), 0.4), 120, 2500), 0.8)
    hit = len(air) / RATE * 0.86
    return field(mix((creak(i, 0.8), 0.35), (air, 0.45), (thump(0, 0.6), 1, hit), (tune(off(SHIELD, i), 0.6), 0.7, hit), (planks_burst(i, 0.85), 0.5, hit + 0.02), (cut(*pick([(417994, 0.25, 0.7), (504626, 0.12, 0.9)], i)), 0.6, hit + 0.08)), 0.2)


def bridge(r, i):
    """Chains run, and a door for giants falls open."""
    return field(mix((cut(199282, [4, 17][i % 2], 0.75, 0.1, tight=False), 0.45), (creak(1, 0.75), 0.3), (tune(cut(335976, 0, 1.8, 0.9), 0.82), 0.5, 0.66), (tune(off(DOOR, i), 0.5), 1, 0.66), (boom(1.3, 0.8), 0.9, 0.66), (planks_burst(i, 0.8), 0.3, 0.68)), 0.26)


def stone(r, i):
    return field(mix((tune(cut(431019, 0.04, 0.3), 0.7), 0.9), (thump(0, 0.7), 1), (hoof(i, 0.7), 0.5), (cut(*pick(ROCKS, i), 0.5), 0.25, 0.04)), 0.12)


def trebuchet(r, i):
    """The pin is drawn: timber groans, the sling whips over, and the weight swings back and forth."""
    whip = swell(band(tune(cut(475135, 0.09, 0.42), 0.46), 90, 5000), 0.62)
    return field(mix((tune(off(SHIELD, i), 0.6), 0.7), (creak(i, 0.6), 0.6, 0.02), (whip, 1, 0.12), (tune(cut(394180, 0.03, 0.5, 0.2), 0.5), 0.4, 0.5), (tune(off(DOOR, i), 0.6), 0.8, 0.72), (thump(1, 0.6), 0.9, 0.72), (boom(1.0, 0.9), 0.4, 0.72),
                     (creak(i + 1, 0.55), 0.4, 1.0), (creak(i + 2, 0.5), 0.3, 1.9)), 0.26)


def impact(r, i):
    """A stone as heavy as an ox meets a wall."""
    return field(mix((squash(tune(cut(431019, 0.04, 0.3), 0.55), 3), 1), (boom(1.8, 0.72), 1.1), (thump(0, 0.5), 1.1), (squash(cut(703247, 0, 1.4, 0.8), 1.8), 0.5), (cut(*pick(ROCKS, i), 0.7), 0.5, 0.06), (tune(cut(*pick(ROCKS, i + 1), 0.7), 0.8), 0.3, 0.5)), 0.34)


def collapse(r, i):
    """It leans, it thinks about it, and then the whole of it comes at once."""
    rocks = [(tune(cut(*pick(ROCKS, k + i), 0.7), r.uniform(0.6, 0.95)), r.uniform(0.35, 0.7), t) for k, t in enumerate(np.sort(r.uniform(0.25, 2.2, 9)))]
    hits = [(tune(cut(431019, 0.04, 0.3), r.uniform(0.45, 0.8)), r.uniform(0.3, 0.7), t) for t in np.sort(r.uniform(0.3, 1.9, 9))]
    return field(mix((tune(cut(*pick(ROCKS, i), 0.4), 1.1), 0.35), *rocks, *hits, (boom(2.4, 0.6), 1.2, 0.45), (boom(2.0, 0.75), 0.9, 1.05), (thump(0, 0.45), 1, 0.5), (thump(0, 0.5), 0.9, 1.1)), 0.36)


# A horn holds its note, and is far louder to an ear than a blow with the same peak.
WAR = {"horn_charge": (horn_charge, 2, 0.38, "Horns call to the charge"), "horn_reserve": (horn_reserve, 2, 0.5, "Horns call up the reserve"), "horn_retreat": (horn_retreat, 2, 0.36, "Horn calls the retreat"),
       "horn_short": (horn_short, 2, 0.48, "Horn sounds"), "lance": (lance, 4, 0.95, "Lance shatters"), "trample": (trample, 4, 0.88, "Someone is ridden down"), "roar": (roar, 3, 0.8, "Soldiers roar"),
       "victory": (victory, 2, 0.8, "Soldiers cheer"), "volley": (volley, 3, 0.7, "Arrows fly"), "din": (din, 3, 0.6, "Battle rages far off"),
       "ram": (ram, 3, 0.95, "Battering ram strikes"), "gate": (gate, 2, 0.97, "Gate gives way"), "roll": (roll, 3, 0.5, "Heavy wheels roll"), "ladder": (ladder, 3, 0.75, "Ladder meets the wall"), "topple": (topple, 2, 0.85, "Ladder is pushed over"),
       "bridge": (bridge, 2, 0.92, "Siege tower lets down its bridge"), "stone": (stone, 3, 0.8, "Stone drops from the wall"), "trebuchet": (trebuchet, 3, 0.85, "Trebuchet lets go"), "impact": (impact, 3, 0.97, "Stone strikes the wall"),
       "collapse": (collapse, 2, 0.97, "Wall comes down")}



# ---- the air of places: stereo beds that loop

def bed(number, at, seconds, low=60, high=16000):
    x = tape(number, 2)
    n = int(seconds * RATE)
    x = np.concatenate([x[int(at * RATE):]] + [x] * (n // len(x) + 1))[:n]
    y = np.stack([band(x[:, c], low, high) for c in range(2)], 1)
    return y / (np.sqrt((y ** 2).mean()) + 1e-9)


def dotted(r, seconds, sounds, every, wet=0.6):
    """Single sounds now and then, somewhere to the left or the right."""
    n = int(seconds * RATE)
    out = np.zeros((n, 2))
    at = r.uniform(0, every)
    while at < seconds - 3:
        x = hall(sounds[r.integers(len(sounds))], 1.6, wet) * r.uniform(0.35, 1)
        i, m, pan = int(at * RATE), min(len(x), n - int(at * RATE)), r.uniform(0.15, 0.85)
        out[i:i + m] += x[:m, None] * np.sqrt([1 - pan, pan])
        at += r.exponential(every) + 0.4
    return out


def loop(x, seconds, over=3.0):
    """Cuts a bed so that its end flows into its beginning."""
    n, f = int(seconds * RATE), int(over * RATE)
    k = np.sqrt(np.linspace(0, 1, f))[:, None]
    out = x[:n].copy()
    out[:f] = x[:f] * k + x[n:n + f] * k[::-1]
    return out


def day(r, s):
    return bed(274175, 2, s, 120) + 0.5 * bed(723913, 0, s, 300)


def night(r, s):
    return bed(203598, 4, s, 90) + 0.25 * bed(719558, 0, s, 60, 5000)


def town(r, s):
    anvil = [band(off(ANVIL, k), 300, 5000) for k in range(4)]
    return 0.8 * bed(546676, 5, s, 120, 6500) + 0.45 * bed(578072, 0, s, 100) + 0.3 * bed(274175, 20, s, 1500) + 0.5 * dotted(r, s, anvil, 6, 0.8)


def vault(r, s):
    moan = [band(shift(cut(559558, 0.5, 3.6, 0.8), 0.7, 1.3, keep=False), 60, 900)]
    return bed(177958, 3, s, 80) + 0.9 * bed(553080, 3, s, 30, 1200) + 0.9 * dotted(r, s, moan, 16, 1.4)


def shore(r, s):
    return bed(412308, 6, s, 70, 7000) + 0.12 * bed(723913, 0, s, 300)


def heights(r, s):
    return bed(165526, 4, s, 90, 3500) + 0.35 * bed(335889, 60, s, 200, 5000)


def woods(r, s):
    return 0.8 * bed(335889, 40, s, 110) + 0.6 * bed(274175, 60, s, 700)


def sands(r, s):
    return bed(645305, 2, s, 140, 4500)


def marsh(r, s):
    return 0.8 * bed(447819, 8, s, 250, 5200) + 0.5 * bed(203598, 30, s, 120)


AIR = {"day": day, "night": night, "town": town, "vault": vault, "shore": shore, "heights": heights, "woods": woods, "sands": sands, "marsh": marsh}


# ---- into the game

def encode(x, path, channels=1, quality=5):
    """Writes OGG that comes out the same every time."""
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", str(channels), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact",
                    "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(quality), str(path)], input=pcm, check=True)


def lean(x, low, corner=105):
    """Takes weight from the lowest notes: they eat all the level, and most speakers cannot play them."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x) * (low + (1 - low) / (1 + (corner / np.maximum(f, 1)) ** 4)), len(x))


def heard(x):
    """How loud the loudest 50 ms are to an ear, in dB: A-weighted."""
    f = np.fft.rfftfreq(len(x), 1 / RATE) ** 2
    a = 1.26 * 12194 ** 2 * f ** 2 / ((f + 20.6 ** 2) * np.sqrt((f + 107.7 ** 2) * (f + 737.9 ** 2)) * (f + 12194 ** 2))
    y = np.fft.irfft(np.fft.rfft(x) * a, len(x)) ** 2
    w = min(len(y), int(0.05 * RATE))
    return 10 * np.log10(np.convolve(y, np.ones(w) / w, "same").max() + 1e-12)


def finish(x, peak, low=0.3):
    """Glues the layers with saturation until they carry, holds back what would pierce, and lets every sound die in peace."""
    full = lean(band(x, 32), low)
    k = int(len(full) * 0.35)
    full[-k:] *= np.cos(np.linspace(0, np.pi / 2, k)) ** 2
    aim = 20 * np.log10(peak) - 11
    for drive in (1.4, 2.2, 3.4, 5):
        x = level(squash(full, drive), peak)
        if heard(x) >= aim:
            break
    x *= min(1, 10 ** ((aim + 2.5 - heard(x)) / 20))
    e = np.abs(x) / np.abs(x).max()
    last = len(x) - int((e[::-1] > 0.004).argmax())
    return edge(x[:min(len(x), last + 400)], 0.0004, 0.03)


def take(job):
    group, name, i = job
    make, _, peak, _ = GROUPS[group][name]
    encode(finish(make(np.random.default_rng(i), i), peak, 0.5 if group in ("vault", "magic") else 0.3), OUT / f"sounds/{group}/{name}_{i + 1}.ogg", 1, 6)


def breathe(name):
    x = loop(AIR[name](np.random.default_rng(len(name)), 47), 44)
    # About -24 LUFS: felt more than heard.
    x = np.tanh(x / 4 / np.sqrt((x ** 2).mean()))
    encode((x * 0.055 / np.sqrt((x ** 2).mean())), OUT / f"sounds/air/{name}.ogg", 2, 4)


def enter(index, lang):
    path = OUT / "sounds.json"
    known = json.loads(path.read_text()) if path.exists() else {}
    path.write_text(json.dumps(known | index, indent=2) + "\n")
    path = OUT / "lang/en_us.json"
    path.write_text(json.dumps(json.loads(path.read_text()) | lang, indent=2, ensure_ascii=False) + "\n")


GROUPS = {"combat": COMBAT, "magic": MAGIC, "vault": VAULT, "item": ITEM, "voice": VOICE, "ui": UI, "life": LIFE, "horse": HORSE, "war": WAR}


def main(wanted):
    index, lang, jobs = {}, {}, []
    for group, sounds in GROUPS.items():
        (OUT / f"sounds/{group}").mkdir(parents=True, exist_ok=True)
        for name, (_, takes, _, subtitle) in sounds.items():
            if wanted and group not in wanted and f"{group}.{name}" not in wanted:
                continue
            for old in (OUT / f"sounds/{group}").glob(f"{name}_[0-9].ogg"):
                old.unlink()
            jobs += [(group, name, i) for i in range(takes)]
            entry = {"sounds": [f"dynasty:{group}/{name}_{i + 1}" for i in range(takes)]}
            if subtitle:
                key = f"subtitles.dynasty.{group}.{name}"
                lang[key] = subtitle
                entry = {"subtitle": key} | entry
            index[f"{group}.{name}"] = entry
    airs = [a for a in AIR if not wanted or "air" in wanted or f"air.{a}" in wanted]
    with ProcessPoolExecutor() as pool:
        done = [pool.submit(breathe, a) for a in airs]
        list(pool.map(take, jobs, chunksize=2))
        for d in done:
            d.result()
    index |= {f"air.{a}": {"sounds": [{"name": f"dynasty:air/{a}", "stream": True}]} for a in airs}
    enter(index, lang)
    print(len(jobs), "takes of", len(index) - len(airs), "sounds,", len(airs), "beds")


if __name__ == "__main__":
    main(sys.argv[1:])
