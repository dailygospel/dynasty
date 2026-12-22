#!/usr/bin/env python3
"""Draws the particles of a fight: sparks, splinters, blood and the glint on a blade.

    python3 tools/art/effects.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"


def save(kind, frames):
    folder = OUT / "textures/particle"
    folder.mkdir(parents=True, exist_ok=True)
    for i, im in enumerate(frames):
        im.save(folder / f"{kind}_{i}.png")
    (OUT / "particles").mkdir(parents=True, exist_ok=True)
    (OUT / f"particles/{kind}.json").write_text(json.dumps({"textures": [f"dynasty:{kind}_{i}" for i in range(len(frames))]}) + "\n")


def dots(size, points):
    im = Image.new("RGBA", (size, size))
    for (x, y), c in points.items():
        if 0 <= x < size and 0 <= y < size:
            im.putpixel((x, y), c if len(c) == 4 else c + (255,))
    return im


def spark(i):
    hot, warm, edge = (255, 250, 220), (255, 206, 110), (226, 120, 40, 190)
    n = 2 + i
    p = {}
    for k in range(-n, n + 1):
        x, y = 4 + k * (1 if i % 2 else 0), 4 + (k if i < 2 else -k)
        p[(x, y)] = hot if abs(k) < n - 1 else warm if abs(k) < n else edge
    return dots(8, p)


def splinter(i):
    rng = random.Random(i)
    wood = [(68, 48, 32), (93, 67, 45), (119, 88, 60), (145, 112, 79)]
    p = {}
    for k in range(5 + i % 2):
        x, y = 1 + k, 2 + round(k * (0.3 + 0.25 * i))
        p[(x, y)] = wood[rng.randint(1, 3)]
        if 0 < k < 4:
            p[(x, y + 1)] = wood[rng.randint(0, 1)]
    return dots(8, p)


def blood(i):
    dark, mid, light = (84, 10, 12), (128, 16, 18), (166, 30, 28)
    shapes = [[(3, 3), (4, 3), (3, 4), (4, 4), (4, 5)], [(3, 2), (3, 3), (4, 3), (3, 4), (4, 4), (5, 4), (4, 5)], [(4, 3), (3, 4), (4, 4)], [(2, 3), (3, 3), (4, 3), (5, 4), (4, 4), (3, 4)]]
    s = shapes[i]
    return dots(8, {q: light if n == 0 else dark if n == len(s) - 1 else mid for n, q in enumerate(s)})


def glint():
    """A four-pointed star, warm at the rim: the reserved colour for a heavy blow on its way."""
    im = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            dx, dy = abs(x - 15.5) / 15.5, abs(y - 15.5) / 15.5
            star = max(0, 1 - (math.sqrt(dx) + math.sqrt(dy)))
            halo = max(0, 1 - math.hypot(dx, dy) * 1.6) ** 2 * 0.45
            v = min(1, star * 2.6 + halo)
            if v > 0.03:
                k = min(1, star * 3)
                im.putpixel((x, y), (255, round(196 + 56 * k), round(104 + 130 * k), round(255 * v)))
    return im


if __name__ == "__main__":
    save("spark", [spark(i) for i in range(4)])
    save("splinter", [splinter(i) for i in range(3)])
    save("blood", [blood(i) for i in range(4)])
    save("glint", [glint()])
