#!/usr/bin/env python3
"""Cuts the pictures and sounds that `WandererTour` leaves behind (chapter `reel`) into a video.

    python3 tools/verify/reel.py out.mp4 [folder with the pictures]

One picture is one tick, so the video runs at 20 frames a second. Every sound sits where the game played it, as loud and from the
side it came from; only the music is laid under each scene by hand, because the test harness turns the game's music off.
Needs ffmpeg, numpy and Pillow.
"""
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
SHOTS = Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT / "dynasty-mod/build/run/clientGameTest/screenshots"
OURS = ROOT / "dynasty-mod/src/main/resources/assets"
RATE = 48000
TICK = RATE // 20
WIDE, TALL = 1280, 720
# pictures, caption, music
SCENES = [("fly34", "Bramblemere, a village", "title"), ("fly46", "Harrowfield, the market town", "title"), ("spell0", "Firebolt", "title"),
          ("spell1", "Frost Lance", "title"), ("spell2", "Mend", "title"), ("seal", "The Vault of the Drowned Bell", "vault"),
          ("warden", "The Warden Below", "vault"), ("prelate", "The Drowned Prelate", "prelate")]
FADE = 8


def vanilla():
    """Where Gradle keeps Minecraft's own sounds: name to file."""
    out = {}
    for index in sorted((Path.home() / ".gradle/caches/fabric-loom/assets/indexes").glob("*.json")):
        for name, o in json.loads(index.read_text())["objects"].items():
            out[name] = index.parents[1] / "objects" / o["hash"][:2] / o["hash"]
    return out


class Sounds:
    def __init__(self):
        self.vanilla = vanilla()
        self.known = {}
        self.missing = set()

    def get(self, path):
        if path not in self.known:
            space, name = path.split(":", 1)
            file = OURS / space / name if space == "dynasty" else self.vanilla.get(f"{space}/{name}")
            if file is None or not file.exists():
                self.missing.add(path)
                self.known[path] = np.zeros((1, 2), np.float32)
            else:
                raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "2", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
                self.known[path] = np.frombuffer(raw, np.float32).reshape(-1, 2)
        return self.known[path]


def pitched(a, pitch):
    if abs(pitch - 1) < 0.004:
        return a
    at = np.arange(0, len(a) - 1, pitch)
    return np.stack([np.interp(at, np.arange(len(a)), a[:, c]) for c in (0, 1)], 1).astype(np.float32)


def lay(track, a, start, gain, right=0.0):
    a = a[:max(0, len(track) - start)]
    turn = (right + 1) * np.pi / 4
    track[start:start + len(a)] += a * gain * np.array([np.cos(turn), np.sin(turn)], np.float32) * np.sqrt(2)


def soundtrack(cuts, total):
    sounds = Sounds()
    track = np.zeros(((total + 40) * TICK, 2), np.float32)
    starts = {name: at for name, at, _, _ in cuts}
    lengths = {name: n for name, _, n, _ in cuts}
    air = {}
    for line in (SHOTS / "reel-sounds.txt").read_text().splitlines():
        frame, path, gain, right, pitch = line.split()
        scene, i = frame.rsplit("-", 1)
        if scene in starts and "/air/" in path:
            # What hums on without end is reported again every half second.
            air.setdefault(path, {})[starts[scene] + int(i)] = float(gain)
        elif scene in starts and int(i) < lengths[scene] and float(gain) > 0.01 and "/music/" not in path:
            lay(track, pitched(sounds.get(path), float(pitch)), (starts[scene] + int(i)) * TICK, float(gain) * 0.9, float(right) * 0.8)
    for path, heard in air.items():
        level = np.zeros(total + 40, np.float32)
        for at, gain in heard.items():
            level[at:at + 11] = np.maximum(level[at:at + 11], gain)
        level = np.convolve(np.repeat(level, 10), np.ones(100) / 100, "same")
        a = sounds.get(path)
        a = np.tile(a, (len(track) // len(a) + 1, 1))[:len(track)]
        track += a * np.interp(np.arange(len(track)), np.arange(len(level)) * TICK / 10, level)[:, None].astype(np.float32)
    k = 0
    while k < len(cuts):
        piece, first = cuts[k][3], cuts[k][1]
        while k < len(cuts) and cuts[k][3] == piece:
            last = cuts[k][1] + cuts[k][2]
            k += 1
        a = sounds.get(f"dynasty:sounds/music/{piece}.ogg")[:(last - first + 16) * TICK].copy()
        rise, fall = RATE // 2, RATE
        a[:rise] *= np.linspace(0, 1, rise)[:, None]
        a[-fall:] *= np.linspace(1, 0, fall)[:, None]
        lay(track, a, first * TICK, 0.5)
    if sounds.missing:
        print("not found:", sorted(sounds.missing))
    return np.tanh(track[:total * TICK] * 1.1) * 0.9


def main(out):
    font = ImageFont.truetype(str(OURS / "dynasty/font/cinzel.ttf"), 34)
    cuts, at = [], 0
    for name, caption, piece in SCENES:
        n = len(list(SHOTS.glob(f"reel-{name}-*.png")))
        if n:
            cuts.append((name, at, n, piece))
            at += n
    wav = SHOTS / "reel.f32"
    soundtrack(cuts, at).astype(np.float32).tofile(wav)
    ff = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{WIDE}x{TALL}", "-r", "20", "-i", "-",
                           "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", str(wav), "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p",
                           "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", out], stdin=subprocess.PIPE)
    captions = {name: caption for name, caption, _ in SCENES}
    for name, _, n, _ in cuts:
        for i in range(n):
            im = Image.open(SHOTS / f"reel-{name}-{i:04d}.png").convert("RGB")
            if im.size != (WIDE, TALL):
                im = im.resize((WIDE, TALL))
            if i < 44:
                d = ImageDraw.Draw(im, "RGBA")
                a = int(255 * min(1, i / 6, (44 - i) / 10))
                # Clear of the hotbar and of a great enemy's name.
                d.text((WIDE - 40, 150), captions[name], font=font, anchor="rs", fill=(244, 226, 178, a), stroke_width=2, stroke_fill=(20, 14, 8, a))
            dark = min(1, (i + 1) / FADE, (n - i) / FADE)
            if dark < 1:
                im = im.point(lambda v, k=dark: int(v * k))
            ff.stdin.write(im.tobytes())
    ff.stdin.close()
    if ff.wait() != 0:
        sys.exit("ffmpeg failed")
    wav.unlink()
    print(f"{out}: {at / 20:.1f} s, " + ", ".join(f"{name} {n}" for name, _, n, _ in cuts))


if __name__ == "__main__":
    main(sys.argv[1])
