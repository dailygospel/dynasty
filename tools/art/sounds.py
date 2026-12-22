#!/usr/bin/env python3
"""Synthesises the sounds of a fight from noise, struck partials and envelopes. Nothing is sampled.

    python3 tools/art/sounds.py

Needs numpy and ffmpeg. Writes mono OGG at 44.1 kHz, three or four takes each, and sounds.json.
"""
import json
import subprocess
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
RATE = 44100


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def band(x, low, high):
    """Keeps a band of frequencies, with soft shoulders."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    s = np.fft.rfft(x)
    gain = 1 / (1 + (low / np.maximum(f, 1)) ** 6) / (1 + (f / high) ** 6)
    return np.fft.irfft(s * gain, len(x))


def hiss(rng, seconds, low, high):
    x = band(rng.standard_normal(int(seconds * RATE)), low, high)
    return x / (np.abs(x).max() + 1e-9)


def decay(x, seconds, attack=0.001):
    s = np.arange(len(x)) / RATE
    return x * np.exp(-s / seconds) * np.minimum(1, s / attack)


def bump(x, at, width):
    s = np.arange(len(x)) / RATE
    return x * np.exp(-((s - at) / width) ** 2)


def add(*parts):
    """Mixes (sound, delay in seconds, level)."""
    n = max(int(d * RATE) + len(x) for x, d, _ in parts)
    out = np.zeros(n)
    for x, d, g in parts:
        i = int(d * RATE)
        out[i:i + len(x)] += x * g
    return out


def struck(rng, seconds, base, partials, spread=0.012):
    """A struck bar or plate: partials that die the faster the higher they are."""
    s = t(seconds)
    out = np.zeros_like(s)
    for ratio, level, life in partials:
        f = base * ratio * (1 + rng.uniform(-spread, spread))
        beat = f * rng.uniform(1.002, 1.006)
        out += level * np.exp(-s / life) * (np.sin(2 * np.pi * f * s + rng.uniform(0, 6)) + 0.5 * np.sin(2 * np.pi * beat * s))
    return out * np.minimum(1, s / 0.0006)


def thud(rng, seconds, start, end, life):
    """A body or a board: a tone that drops as it dies."""
    s = t(seconds)
    f = end + (start - end) * np.exp(-s / 0.025)
    return np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.exp(-s / life) * np.minimum(1, s / 0.0015)


BLADE = [(1, 0.5, 0.16), (2.76, 0.8, 0.13), (5.4, 0.7, 0.09), (8.93, 0.5, 0.05), (13.3, 0.35, 0.03), (18.6, 0.2, 0.02)]
RING = [(1, 0.7, 0.55), (2.76, 0.8, 0.42), (5.4, 0.6, 0.26), (8.93, 0.35, 0.14), (13.3, 0.2, 0.07)]


def whoosh(rng, seconds, low, high, weight):
    """Air parting: a band that rises and falls with the speed of the blade."""
    s = t(seconds)
    x = np.zeros_like(s)
    steps = 7
    for i in range(steps):
        k = (i + 0.5) / steps
        speed = np.sin(np.pi * k) ** 1.3
        c = low + (high - low) * speed
        x += bump(hiss(rng, seconds, c * 0.7, c * 1.5), k * seconds, seconds / steps) * (0.25 + speed)
    return x + weight * bump(hiss(rng, seconds, 70, 240), seconds * 0.55, seconds * 0.2)


def swing(r):
    return whoosh(r, 0.24, 500, r.uniform(1900, 2400), 0.25)


def swing_heavy(r):
    return whoosh(r, 0.38, 260, r.uniform(1100, 1400), 0.9)


def hit(r):
    return add((thud(r, 0.2, 190, 75, 0.05), 0, 1), (decay(hiss(r, 0.16, 350, 2600), 0.026), 0, 0.75), (decay(hiss(r, 0.12, 1800, 6500), 0.012), 0.004, 0.35))


def hit_heavy(r):
    return add((thud(r, 0.34, 150, 48, 0.09), 0, 1.2), (decay(hiss(r, 0.26, 220, 1900), 0.05), 0, 0.85), (decay(hiss(r, 0.1, 1500, 5200), 0.016), 0.006, 0.4),
               (decay(hiss(r, 0.05, 900, 3000), 0.006), 0.035, 0.5))


def block_wood(r):
    f = r.uniform(170, 200)
    return add((struck(r, 0.3, f, [(1, 1, 0.06), (1.58, 0.7, 0.045), (2.4, 0.5, 0.03), (3.9, 0.3, 0.018)], 0.03), 0, 0.8), (thud(r, 0.2, 230, 90, 0.05), 0, 0.8),
               (decay(hiss(r, 0.12, 700, 4500), 0.014), 0, 0.7), (struck(r, 0.15, 2300, BLADE[:3]), 0, 0.06))


def block_steel(r):
    f = r.uniform(620, 760)
    return add((struck(r, 0.5, f, BLADE), 0, 0.55), (decay(hiss(r, 0.1, 2500, 9500), 0.009), 0, 0.9), (thud(r, 0.12, 260, 120, 0.03), 0, 0.35),
               (struck(r, 0.4, f * 1.37, BLADE[1:]), 0.008, 0.3))


def perfect(r):
    f = r.uniform(880, 930)
    return add((struck(r, 1.3, f, RING), 0, 0.6), (struck(r, 1.2, f * 1.5, RING), 0.004, 0.4), (decay(hiss(r, 0.08, 3000, 11000), 0.008), 0, 0.9), (thud(r, 0.25, 210, 70, 0.06), 0, 0.6))


def guard_break(r):
    return add((block_wood(r), 0, 1), (thud(r, 0.4, 130, 45, 0.12), 0, 1), (decay(hiss(r, 0.3, 500, 3200), 0.05), 0.02, 0.6),
               *[(decay(hiss(r, 0.05, 900, 5000), 0.006), 0.04 + r.uniform(0, 0.14), r.uniform(0.2, 0.5)) for _ in range(7)])


def wall(r):
    return add((struck(r, 0.4, r.uniform(1050, 1250), BLADE), 0, 0.4), (decay(hiss(r, 0.12, 1800, 9000), 0.014), 0, 0.8), (decay(hiss(r, 0.2, 400, 1600), 0.03), 0, 0.5))


def warning(r):
    """A short steely breath in: rises, so that it reads as something about to come."""
    s = t(0.34)
    x = np.sin(2 * np.pi * np.cumsum(1250 + 900 * (s / 0.34) ** 2) / RATE) * 0.16
    x += bump(hiss(r, 0.34, 2600, 7600), 0.26, 0.1) * 0.8 + struck(r, 0.34, 1660, RING[:3]) * 0.12
    return x * np.minimum(1, s / 0.05) * np.minimum(1, (0.34 - s) / 0.05)


def dodge(r):
    return add((whoosh(r, 0.28, 240, 900, 0.5), 0, 0.8), (decay(hiss(r, 0.16, 180, 1300), 0.035, 0.006), 0.17, 0.6))


def exhausted(r):
    """One hard breath out and in."""
    out, back = hiss(r, 0.42, 420, 1700), hiss(r, 0.36, 800, 2600)
    return add((bump(out, 0.13, 0.11), 0, 0.9), (bump(back, 0.18, 0.09), 0.42, 0.5))


def bow_draw(r):
    """Creaking yew: clicks that come closer together."""
    parts, at = [(bump(hiss(r, 0.95, 250, 900), 0.5, 0.35), 0, 0.12)], 0.02
    gap = 0.075
    while at < 0.85:
        parts.append((struck(r, 0.05, r.uniform(330, 520), [(1, 1, 0.012), (2.3, 0.6, 0.007), (4.1, 0.3, 0.004)], 0.05), at, r.uniform(0.3, 0.7)))
        at += gap * r.uniform(0.7, 1.3)
        gap = max(0.022, gap * 0.9)
    return add(*parts)


def bow_loose(r):
    f = r.uniform(125, 145)
    s = t(0.34)
    string = sum(np.sin(2 * np.pi * f * k * s) * np.exp(-s / (0.09 / k)) / k for k in range(1, 9))
    return add((string, 0, 0.6), (decay(hiss(r, 0.05, 900, 5000), 0.006), 0, 0.8), (whoosh(r, 0.22, 900, 3000, 0), 0.02, 0.35))


def arrow_hit(r):
    f = r.uniform(230, 280)
    s = t(0.4)
    hum = np.sin(2 * np.pi * 62 * s) * np.sin(2 * np.pi * 31 * s) * np.exp(-s / 0.1)
    return add((struck(r, 0.2, f, [(1, 1, 0.035), (2.1, 0.6, 0.02), (3.7, 0.3, 0.01)], 0.03), 0, 0.9), (decay(hiss(r, 0.08, 800, 5000), 0.008), 0, 0.8), (hum, 0.01, 0.3))


# sound: maker, takes, peak level, subtitle
SOUNDS = {
    "swing": (swing, 4, 0.5, "Blade swings"), "swing_heavy": (swing_heavy, 3, 0.7, "Heavy blow swings"),
    "hit": (hit, 4, 0.8, "Blow lands"), "hit_heavy": (hit_heavy, 3, 0.89, "Heavy blow lands"),
    "block_wood": (block_wood, 4, 0.8, "Shield takes a blow"), "block_steel": (block_steel, 4, 0.7, "Blades meet"),
    "perfect": (perfect, 3, 0.85, "Blow turned aside"), "guard_break": (guard_break, 3, 0.89, "Guard breaks"),
    "wall": (wall, 3, 0.55, "Blade strikes stone"), "warning": (warning, 3, 0.6, "Heavy blow coming"),
    "dodge": (dodge, 3, 0.5, "Someone dodges"), "exhausted": (exhausted, 3, 0.5, "Someone gasps for breath"),
    "bow_draw": (bow_draw, 3, 0.45, "Bow creaks"), "bow_loose": (bow_loose, 3, 0.7, "Arrow flies"),
    "arrow_hit": (arrow_hit, 3, 0.65, "Arrow strikes"),
}


def encode(x, path, channels=1, quality=5):
    """Writes OGG that comes out the same every time."""
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", str(channels), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact",
                    "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(quality), str(path)], input=pcm, check=True)


def finish(x, peak, drive=1.6):
    """A little saturation glues the layers and keeps the peak honest."""
    tail = min(len(x), int(0.012 * RATE))
    x[-tail:] *= np.linspace(1, 0, tail)
    x = np.tanh(drive * x / np.abs(x).max())
    return x / np.abs(x).max() * peak


def take(job):
    group, name, make, peak, drive, seed, i = job
    encode(finish(make(np.random.default_rng(seed + i)), peak, drive), OUT / f"sounds/{group}/{name}_{i + 1}.ogg")


def publish(group, sounds, seed=0, drive=1.6):
    """Renders a group of sounds and enters them into sounds.json and the subtitles."""
    (OUT / f"sounds/{group}").mkdir(parents=True, exist_ok=True)
    jobs, index, lang = [], {}, {}
    for n, (name, (make, takes, peak, subtitle)) in enumerate(sounds.items()):
        jobs += [(group, name, make, peak, drive, seed + 1000 * n, i) for i in range(takes)]
        index[f"{group}.{name}"] = {"sounds": [f"dynasty:{group}/{name}_{i + 1}" for i in range(takes)]}
        if subtitle:
            key = f"subtitles.dynasty.{group}.{name}"
            index[f"{group}.{name}"] = {"subtitle": key} | index[f"{group}.{name}"]
            lang[key] = subtitle
    with ProcessPoolExecutor() as pool:
        list(pool.map(take, jobs))
    enter(index, lang)
    print(group, len(jobs), "files")


def enter(index, lang):
    path = OUT / "sounds.json"
    known = json.loads(path.read_text()) if path.exists() else {}
    path.write_text(json.dumps(known | index, indent=2) + "\n")
    path = OUT / "lang/en_us.json"
    path.write_text(json.dumps(json.loads(path.read_text()) | lang, indent=2, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    publish("combat", SOUNDS)
