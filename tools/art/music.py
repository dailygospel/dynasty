#!/usr/bin/env python3
"""Plays DYNASTY's music from the scores below on sampled lute, recorder, fiddle, strings, horns, choir, drums and bells.

    python3 tools/art/music.py [piece ...]

All pieces grow out of one tune, "The Bell Below": a fifth up from D and a slow way home. The players come from MuseScore General,
a library of recorded instruments (MIT licence; Debian and Ubuntu ship it as musescore-general-soundfont). Needs numpy, ffmpeg and fluidsynth.
"""
import os
import re
import struct
import subprocess
import sys
import tempfile
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache
from pathlib import Path

import numpy as np

from recordings import OUT, RATE, band, encode, enter, great_bell

LIBRARY = Path(os.environ.get("SOUNDFONT", "/usr/share/sounds/sf3/MuseScore_General_Full.sf3"))
MUSIC = OUT / "sounds/music"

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


# ---- players

class Player:
    """
    How somebody plays an instrument of the library.

    `presets` are (bank, program, gain, octaves up) that play together. `swells` says that a held note can grow and fade,
    `vibrato` how much it trembles once it is held, `force` how hard notes are struck, `late` how long the instrument takes to speak.
    """

    def __init__(self, presets, gain=1.0, swells=False, vibrato=0, force=92, late=0.0, legato=0.0):
        self.presets, self.gain, self.swells, self.vibrato, self.force, self.late, self.legato = presets, gain, swells, vibrato, force, late, legato


lute = Player([(0, 24, 1, 0), (16, 25, 0.1, 0)], force=84)
harp = Player([(0, 46, 1, 0)], force=80)
whistle = Player([(17, 74, 1, 0), (17, 73, 0.4, 0)], 1, True, 14, late=0.02, legato=0.04)
fiddle = Player([(17, 40, 1, 0), (17, 110, 0.3, 0)], 1, True, 26, late=0.04, legato=0.05)
violins = Player([(21, 49, 1, 0), (26, 49, 0.6, 0)], 1, True, late=0.09, legato=0.08)
strings = Player([(17, 49, 1, 0), (41, 49, 0.35, 0)], 1, True, late=0.12, legato=0.25)
bass = Player([(40, 48, 1, 0), (50, 48, 0.7, 0)], force=112, late=0.02)
drone = Player([(51, 49, 1, 0), (41, 49, 0.6, 1)], 1, True, late=0.1, legato=0.5)
horn = Player([(17, 60, 1, 0), (17, 57, 0.35, 0)], 1, True, late=0.05, legato=0.05)
choir = Player([(17, 52, 1, 0), (17, 53, 0.6, 0)], 1, True, 8, late=0.12, legato=0.3)
timpani = Player([(0, 47, 1, 0)], force=112)
taiko = Player([(0, 116, 1, 0), (8, 116, 0.8, 0)], force=116)
hand = Player([(8, 117, 1, 0), (0, 116, 0.4, 1)], force=92)
kit = Player([(128, 48, 1, 0)], force=100)

# Everything beaten: player, key, share of the level, where it stands
BEATEN = {"O": [(taiko, 41, 0.36, 0.5)], "o": [(hand, 45, 0.55, 0.4)], "x": [(kit, 37, 0.5, 0.62), (hand, 57, 0.4, 0.6)], "*": [(kit, 54, 0.5, 0.7)],
          "T": [(timpani, 38, 0.45, 0.42)], "t": [(timpani, 45, 0.45, 0.42)], "C": [(kit, 49, 0.7, 0.58)], "S": [(kit, 59, 0.5, 0.45)]}


def varlen(n):
    out = [n & 127]
    while n := n >> 7:
        out.append(n & 127 | 128)
    return bytes(out[::-1])


def perform(player, bank, program, up, played, seconds, r):
    """Plays (key, start, length, force) on one instrument: stereo sound at the library's own level."""
    channel = 9 if bank == 128 else 0
    events = [(0, 0, bytes([0xB0 | channel, 0, bank if bank < 128 else 0])), (0, 1, bytes([0xC0 | channel, program])),
              (0, 2, bytes([0xB0 | channel, 91, 0])), (0, 2, bytes([0xB0 | channel, 93, 0])), (0, 2, bytes([0xB0 | channel, 2, 90]))]
    for key, start, length, force in played:
        key = int(key + 12 * up)
        at = max(0, start - player.late)
        length = max(0.05, length + player.legato)
        events.append((at, 4, bytes([0x90 | channel, key, int(np.clip(force, 1, 127))])))
        events.append((at + length, 3, bytes([0x80 | channel, key, 0])))
    if player.swells:
        # One bow, one breath: every note of the leading line grows into its middle and gives way at its end.
        for start, length, force in sorted({(p[1], p[2], p[3]) for p in played}):
            top, held = force, length > 0.7
            for k in np.linspace(0, 1, 14 if held else 5):
                shape = 0.72 + 0.28 * np.sin(np.pi * min(1, k * 0.9 + 0.12)) if held else 0.94 + 0.06 * np.sin(np.pi * k)
                events.append((max(0, start - player.late + k * length * 0.98), 2, bytes([0xB0 | channel, 2, int(np.clip(top * shape, 1, 127))])))
                if player.vibrato:
                    events.append((max(0, start + k * length * 0.98), 2, bytes([0xB0 | channel, 1, int(player.vibrato * np.clip((k * length - 0.25) / 0.5, 0, 1))])))
    events.sort(key=lambda e: e[:2])
    track, last = b"", 0
    for at, _, data in events:
        now = round(at * 960)
        track += varlen(now - last) + data
        last = now
    track += varlen(max(0, round(seconds * 960) - last)) + b"\xff\x2f\x00"
    # 480 ticks a beat at 120 beats a minute: 960 ticks a second.
    midi = b"MThd" + struct.pack(">IHHH", 6, 0, 1, 480) + b"MTrk" + struct.pack(">I", len(track)) + track
    with tempfile.TemporaryDirectory() as folder:
        score, sound = Path(folder, "score.mid"), Path(folder, "sound.raw")
        score.write_bytes(midi)
        subprocess.run(["fluidsynth", "-ni", "-q", "-g", "0.6", "-r", str(RATE), "-R", "0", "-C", "0", "-o", "synth.midi-bank-select=gs", "-o", "synth.polyphony=512", "-o", "synth.dynamic-sample-loading=1",
                        "-T", "raw", "-O", "float", "-E", "little", "-F", str(sound), str(LIBRARY), str(score)], check=True, capture_output=True)
        return np.fromfile(sound, "<f4").astype(float).reshape(-1, 2)


def loudness(x):
    """Of the loudest half second, to an ear."""
    m = x.mean(1)
    f = np.fft.rfftfreq(len(m), 1 / RATE) ** 2
    a = 1.26 * 12194 ** 2 * f ** 2 / ((f + 20.6 ** 2) * np.sqrt((f + 107.7 ** 2) * (f + 737.9 ** 2)) * (f + 12194 ** 2))
    y = np.fft.irfft(np.fft.rfft(m) * (0.35 + a), len(m)) ** 2
    w = RATE // 2
    c = np.cumsum(np.pad(y, (w, 0)))
    return np.sqrt((c[w:] - c[:-w]).max() / w)


@lru_cache(64)
def big_bell(f, seconds, seed=0):
    x = great_bell(0.58 * f / 73.4, max(5, seconds))
    return x / np.abs(x).max()


def key(f):
    return round(69 + 12 * np.log2(f / 440))


REFERENCE = 0.2


@lru_cache(64)
def tone(player):
    """How loud somebody is when they play a plain phrase, so that a level means the same for everybody."""
    if player in (timpani, taiko, hand, kit):
        phrase = [({timpani: 38, taiko: 41, hand: 45, kit: 37}[player], 0.1, 1, player.force)]
    elif player in (bass, drone):
        phrase = [(38, 0.1, 0.9, player.force), (45, 1, 1, player.force)]
    else:
        phrase = [(62, 0.1, 0.9, player.force), (69, 1, 0.9, player.force), (65, 2, 1, player.force)]
    r = np.random.default_rng(0)
    parts = [perform(player, b, p, up, phrase, 4, r)[:4 * RATE] * g for b, p, g, up in player.presets]
    n = min(map(len, parts))
    return loudness(sum(p[:n] for p in parts))


# ---- the page

class Page:
    """A stretch of music being played into, with a dry and a hall side."""

    def __init__(self, bpm, beats, seed):
        self.beat = 60 / bpm
        self.n = int(beats * self.beat * RATE)
        self.over = 7 * RATE
        self.dry, self.hall = np.zeros((self.n + self.over, 2)), np.zeros((self.n + self.over, 2))
        self.r = np.random.default_rng(seed)
        self.parts = {}

    def put(self, x, at, level, pan, wet):
        """Lays recorded sound in, such as a bell."""
        i = int(at * self.beat * RATE)
        m = min(len(x), len(self.dry) - i)
        side = np.array([np.sqrt(1 - pan), np.sqrt(pan)]) * level
        self.dry[i:i + m] += x[:m, None] * side
        self.hall[i:i + m] += x[:m, None] * side * wet

    def note(self, player, f, at, beats, level, pan, wet, accent=1.0, human=0.012):
        """Writes a note into somebody's part. Parts of one player at one level and place are played together."""
        start = max(0.0, at * self.beat + self.r.normal(0, human / 2))
        force = player.force * accent * self.r.uniform(0.93, 1.05)
        self.parts.setdefault((player, level, pan, wet), []).append((key(f), start, beats * self.beat, force))

    def tune(self, voice, score, at=0, level=0.5, pan=0.5, wet=0.4, up=1.0, hold=0.97):
        line = notes(score)[0]
        end = max(start + length for _, start, length in line)
        for name, start, length in line:
            # Phrases lean towards their middle, and strong beats a little forward.
            arch = 0.88 + 0.16 * np.sin(np.pi * ((start / end * 2) % 1)) + (0.04 if start % 1 == 0 else 0)
            self.note(voice, pitch(name) * up, at + start, length * hold, level, pan, wet, arch)

    def chords(self, voice, names, each, at=0, level=0.2, octave=3, wet=0.6, spread=0.5):
        for i, name in enumerate(names.split()):
            for k, n in enumerate(CHORDS[name].split()):
                f = pitch(n + str(octave))
                f *= 1 if k == 0 or f > pitch(CHORDS[name].split()[0] + str(octave)) else 2
                self.note(voice, f, at + i * each, each, level * 0.62, 0.5 + spread * (k - 1) * 0.5, wet)
            if voice is strings:
                # The basses walk below on the roots.
                self.note(drone, pitch(CHORDS[name].split()[0] + "2"), at + i * each, each, level * 0.5, 0.56, wet)

    def pick(self, names, each, pattern, step, at=0, level=0.4, octave=3, pan=0.35, wet=0.3, voice=lute):
        """Broken chords: digits are chord tones, counting on into the next octave."""
        for i, name in enumerate(names.split()):
            root = pitch(CHORDS[name].split()[0] + str(octave))
            tones = [pitch(n + str(octave)) for n in CHORDS[name].split()]
            tones = [f if f >= root else f * 2 for f in tones]
            for k, c in enumerate(pattern):
                if c != ".":
                    d = int(c)
                    # A plucked string rings on until the chord changes.
                    self.note(voice, tones[d % 3] * 2 ** (d // 3), at + i * each + k * step, each - k * step + 0.1, level, pan, wet, (1.05 if k == 0 else 0.84) * self.r.uniform(0.9, 1.06))

    def beats(self, pattern, step, times, at=0, level=0.6, wet=0.3):
        for i in range(times):
            for k, c in enumerate(pattern):
                for player, note, share, pan in BEATEN.get(c, ()):
                    self.note(player, 440 * 2 ** ((note - 69) / 12), at + (i * len(pattern) + k) * step, 1.5, level * share, pan, wet, 1 if k == 0 else self.r.uniform(0.74, 0.96), 0.008)

    def ostinato(self, names, each, rhythm, step, at=0, level=0.4, octave=2):
        for i, name in enumerate(names.split()):
            root, _, fifth = CHORDS[name].split()
            for k, c in enumerate(rhythm):
                if c != ".":
                    f = pitch(root + str(octave)) * {"r": 1, "o": 2, "5": 1.5, "s": 2 ** (1 / 12), "7": 2 ** (10 / 12)}[c]
                    self.note(bass, f, at + i * each + k * step, step * 0.62, level * 0.62, 0.55, 0.3, 1.08 if k % 4 == 0 else 0.86, 0.006)

    def perform(self):
        """Has everybody play their parts."""
        for (player, level, pan, wet), played in self.parts.items():
            for bank, program, gain, up in player.presets:
                x = perform(player, bank, program, up, played, len(self.dry) / RATE, self.r)[:len(self.dry)]
                x *= gain * level * player.gain * REFERENCE / tone(player)
                # Recorded in stereo: turned towards its place rather than narrowed to it.
                x *= np.sqrt(np.array([1 - pan, pan]) * 2)
                self.dry[:len(x)] += x
                self.hall[:len(x)] += x * wet

    def finish(self, seconds, loop):
        """Adds the hall, folds the tail over the start when the piece loops, and sets it to -18 LUFS."""
        self.perform()
        n = int(seconds * RATE)
        s = np.arange(n) / RATE
        size = len(self.hall) + n
        out = self.dry.copy()
        for c in range(2):
            r = np.random.default_rng(90 + c)
            tail = (band(r.standard_normal(n), 150, 5000) * np.exp(-6.9 * s / seconds) + 0.7 * band(r.standard_normal(n), 100, 1400) * np.exp(-5 * s / seconds)) * np.minimum(1, s / 0.03)
            tail /= np.sqrt((tail ** 2).sum())
            out[:, c] += np.fft.irfft(np.fft.rfft(self.hall[:, c], size) * np.fft.rfft(tail, size), size)[:len(out)]
        # The lowest octave is held back, or drums and basses would drown the tune.
        out = np.stack([out[:, c] - 0.5 * band(out[:, c], 0, 90) for c in range(2)], 1)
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
    p.pick(CB, 3, "024354", 0.5, 36, 0.22, voice=harp, pan=0.6)
    p.beats("O.....", 0.5, 8, 36, 0.4)
    p.tune(horn, A, 60, 0.55, 0.4, 0.7)
    p.tune(violins, A, 60, 0.42, 0.6, 0.6, 2)
    p.chords(strings, CA, 3, 60, 0.36)
    p.chords(choir, CA, 3, 60, 0.32)
    p.beats("O..oox", 0.5, 8, 60, 0.45)
    p.beats("C.....", 0.5, 1, 60, 0.3, 0.6)
    p.beats("T....t", 0.5, 8, 60, 0.4, 0.5)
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
    p.pick("Dm Bb F C Dm Bb Gm A5", 3, "0.4.5.", 0.5, 0, 0.4, voice=harp)
    p.tune(whistle, A, 24, 0.2, 0.6, 1.0)
    p.chords(choir, CA, 3, 24, 0.16)
    p.pick(CA, 3, "0.4.5.", 0.5, 24, 0.38, voice=harp)
    p.tune(lute, B, 48, 0.4, 0.45, 0.6)
    p.chords(strings, CB, 3, 48, 0.26)
    p.pick("D5 D5", 3, "0.4.5.", 0.5, 72, 0.3, voice=harp)
    return p.finish(3.5, False)


def vault():
    p = Page(50, 4 * 20, 6)
    p.chords(choir, "D5 D5 Eb D5 D5 Bb Gm A5 D5 Eb", 8, 0, 0.3, 2, 1.0)
    p.tune(drone, "D2:16 D2:16 D2:16 D2:16 D2:16", 0, 0.24, 0.5, 0.6)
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
    p.tune(violins, "D5:1 Bb4:1 G4:1 Bb4:1 | D5:2 C5:1 Bb4:1 | A4:1 F4:1 D4:1 F4:1 | A4:4 | Bb4:2 D5:2 | C5:2 E5:2 | C#5:2 E5:2 | A5:4", at, 0.5, 0.6, 0.4)
    p.chords(choir, c2, 4, at, 0.26)
    p.beats("O.xxo.xxO.xxo.oo", 0.25, 8, at, 0.6)
    at = 96
    p.ostinato(c1, 4, run, 0.5, at, 0.42)
    p.tune(horn, call, at, 0.5, 0.42, 0.45)
    p.tune(violins, call, at, 0.42, 0.62, 0.4, 2)
    p.chords(choir, c1, 4, at, 0.28)
    p.beats(war, 0.25, 8, at, 0.65)
    at = 128
    p.ostinato("Dm Dm Eb Eb Dm Dm A A", 4, "rrsrrr75", 0.5, at, 0.42)
    p.beats("O..O..O.O..O..oo", 0.25, 8, at, 0.65)
    p.chords(strings, "Dm Dm Eb Eb Dm Dm A A", 4, at, 0.26)
    p.tune(horn, "-:8 Bb3:4 G3:4 | -:8 | A3:4 C#4:4", at, 0.45, 0.4, 0.5)
    for at in (32, 64, 96, 128):
        p.beats("C", 1, 1, at, 0.32, 0.5)
        p.beats("tttttTTT", 0.25, 1, at - 2, 0.34, 0.4)
    p.beats("T...T...t...T.tt", 0.25, 32, 32, 0.34, 0.4)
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
        p.tune(violins, tune, at, 0.42, 0.62, 0.5, 2)
        p.beats("T....tT.t.tT", 0.25, 8, at, 0.36, 0.45)
        p.beats("C", 1, 1, at, 0.34, 0.6)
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
    path = MUSIC / f"{name}.ogg"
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
    MUSIC.mkdir(parents=True, exist_ok=True)
    with ProcessPoolExecutor(4) as pool:
        for line in pool.map(play, sys.argv[1:] or PIECES):
            print(line, flush=True)
    enter({f"music.{name}": {"sounds": [{"name": f"dynasty:music/{name}", "stream": True}]} for name in PIECES}, {})
