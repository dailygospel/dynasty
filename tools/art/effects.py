#!/usr/bin/env python3
"""Draws the particles of a fight (sparks, splinters, blood, the glint on a blade) and the sheet all magic is made of.

    python3 tools/art/effects.py
"""
import json
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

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


GLINT = """
................
.......a........
.......a........
.......b........
.......b........
......bcb.......
.....bcdcb......
.aabbcdedcbbaa..
.....bcdcb......
......bcb.......
.......b........
.......b........
.......a........
.......a........
................
................
"""


def glint():
    """The flash of a heavy blow: a star with four rays, in Minecraft's pixels."""
    warm = {"a": (150, 96, 40, 255), "b": (238, 178, 88, 255), "c": (255, 226, 150, 255), "d": (255, 246, 214, 255), "e": (255, 255, 255, 255), ".": (0, 0, 0, 0)}
    im = Image.new("RGBA", (16, 16))
    im.putdata([warm[c] for c in GLINT.replace("\n", "")])
    return im


# ---- magic: one sheet of greys, coloured and lit in the game. Cells of 64 pixels; two circles of 256 below them.

CELL = 64


def field(n=CELL):
    a = (np.arange(n) + 0.5) / n * 2 - 1
    x, y = np.meshgrid(a, a)
    return x, y, np.hypot(x, y)


def noise(n, seed, octaves=4):
    """Soft cloudy noise, 0 to 1."""
    rng = np.random.default_rng(seed)
    out = np.zeros((n, n))
    for o in range(octaves):
        c = 3 * 2 ** o
        im = Image.fromarray((rng.random((c, c)) * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)
        out += np.asarray(im, float) / 255 / 2 ** o
    return (out - out.min()) / (out.max() - out.min())


def grey(light, alpha=None):
    """Light alone is white and lives in the alpha channel; smoke has greys of its own."""
    if alpha is None:
        light, alpha = np.ones_like(light), light
    v = (np.clip(light, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(np.dstack([v, v, v, (np.clip(alpha, 0, 1) * 255).astype(np.uint8)]), "RGBA")


def drawn(points, blur=1.2, n=CELL):
    im = Image.new("L", (n * 4, n * 4))
    ImageDraw.Draw(im).polygon([(x * n * 4, y * n * 4) for x, y in points], fill=255)
    return np.asarray(im.filter(ImageFilter.GaussianBlur(blur * 4)).resize((n, n), Image.LANCZOS), float) / 255


def tongue(seed):
    """A lick of flame, pointing up."""
    x, y, _ = field()
    n = noise(CELL, seed) - 0.5
    t = (1 - y) / 2
    wide = 0.62 * np.sqrt(np.clip(t, 0, 1)) * (1 - t) ** 0.8 * 1.9
    body = np.clip((wide - np.abs(x + n * 0.5 * t)) / 0.22, 0, 1)
    return grey(body * (0.55 + 0.45 * (1 - t)) * np.clip((1 - np.abs(y)) * 6, 0, 1))


def puff(seed):
    _, _, r = field()
    n = noise(CELL, seed)
    a = np.clip((0.95 - r - (1 - n) * 0.45) * 2.2, 0, 1)
    return grey(0.55 + 0.45 * n, a)


def flake():
    im = Image.new("L", (256, 256))
    d = ImageDraw.Draw(im)
    for k in range(6):
        a = math.radians(60 * k)
        c, s = math.cos(a), math.sin(a)
        d.line([128, 128, 128 + 104 * c, 128 + 104 * s], fill=255, width=12)
        for u in (52, 80):
            for b in (-1, 1):
                e = a + b * math.radians(52)
                d.line([128 + u * c, 128 + u * s, 128 + u * c + 28 * math.cos(e), 128 + u * s + 28 * math.sin(e)], fill=230, width=8)
    core = np.asarray(im.filter(ImageFilter.GaussianBlur(3)).resize((64, 64), Image.LANCZOS), float) / 255
    halo = np.asarray(im.filter(ImageFilter.GaussianBlur(20)).resize((64, 64), Image.LANCZOS), float) / 255
    return grey(core + halo * 0.7)


def cells():
    x, y, r = field()
    yield grey(np.clip(1 - r, 0, 1) ** 2.4)  # 0 glow
    ray = np.exp(-np.abs(x) * 26) * np.clip(1 - np.abs(y), 0, 1) ** 1.6 + np.exp(-np.abs(y) * 26) * np.clip(1 - np.abs(x), 0, 1) ** 1.6
    yield grey(ray + np.clip(1 - r * 1.5, 0, 1) ** 3)  # 1 star
    yield grey(np.exp(-((r - 0.8) / 0.07) ** 2) + np.exp(-((r - 0.74) / 0.2) ** 2) * 0.35 * (r < 0.95))  # 2 ring
    yield grey(np.clip(1.15 - r * 2.2, 0, 1) + np.clip(1 - r, 0, 1) ** 3 * 0.8)  # 3 ember
    shard = drawn([(0.5, 0.03), (0.63, 0.42), (0.55, 0.97), (0.42, 0.6), (0.38, 0.3)], 0.5)
    yield grey(shard * (0.62 + 0.38 * (x < 0.02)) + np.asarray(Image.fromarray((shard * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(5)), float) / 255 * 0.5)  # 4 shard
    yield puff(5)  # 5, 6 smoke
    yield puff(23)
    yield grey(np.exp(-(y * 7) ** 2) * np.clip((x + 1) / 2, 0, 1) ** 1.4 * np.clip((1 - x) * 5, 0, 1))  # 7 streak, head to the right
    yield tongue(1)  # 8, 9, 10 flame
    yield tongue(7)
    yield tongue(12)
    yield flake()  # 11
    yield grey(np.clip((0.52 - np.hypot(x, y - 0.25)) * 8, 0, 1) + np.clip((0.42 * (y + 0.95) - np.abs(x)) * 5, 0, 1) * (y < 0.25) * (y > -0.95))  # 12 drop
    n = noise(CELL, 40)
    yield grey(np.exp(-((y + 0.42 * np.sin(x * 3.2 + 0.6)) * 5) ** 2) * np.clip(1 - np.abs(x), 0, 1) * (0.5 + 0.8 * n))  # 13 wisp
    yield grey(np.clip(1.1 - r * 3.4, 0, 1))  # 14 mote
    fork = Image.new("L", (256, 256))
    d = ImageDraw.Draw(fork)
    rng = random.Random(5)
    px, py = 128, 4
    while py < 250:
        qx, qy = max(40, min(216, px + rng.randint(-34, 34))), py + rng.randint(18, 34)
        d.line([px, py, qx, qy], fill=255, width=9)
        if rng.random() < 0.4:
            d.line([qx, qy, qx + rng.choice((-1, 1)) * rng.randint(24, 50), qy + rng.randint(10, 34)], fill=170, width=5)
        px, py = qx, qy
    core = np.asarray(fork.filter(ImageFilter.GaussianBlur(3)).resize((64, 64)), float) / 255
    yield grey(core * 1.3 + np.asarray(fork.filter(ImageFilter.GaussianBlur(14)).resize((64, 64)), float) / 255 * 0.8)  # 15 arc


def circle():
    """A circle of imperial signs."""
    n = 1024
    im = Image.new("L", (n, n))
    d = ImageDraw.Draw(im)
    c = n / 2
    for r, w in ((500, 10), (470, 4), (352, 6), (300, 3)):
        d.ellipse([c - r, c - r, c + r, c + r], outline=255, width=w)
    rng = random.Random(77)
    for k in range(20):
        a = math.radians(18 * k)
        u = (math.cos(a), math.sin(a))
        v = (-u[1], u[0])
        at = lambda p, q: (c + (411 + p) * u[0] + q * v[0], c + (411 + p) * u[1] + q * v[1])
        d.line([at(-34, 0), at(34, 0)], fill=255, width=9)
        for _ in range(3):
            p, q = rng.choice((-30, -12, 8, 28)), rng.choice((-26, 26))
            d.line([at(p, 0), at(p + rng.choice((-16, 0, 16)), q)], fill=255, width=8)
    for k in range(2):
        pts = [(c + 296 * math.cos(math.radians(90 * i + 45 * k)), c + 296 * math.sin(math.radians(90 * i + 45 * k))) for i in range(4)]
        d.line(pts + pts[:1], fill=210, width=5)
    core = np.asarray(im.resize((256, 256), Image.LANCZOS), float) / 255
    halo = np.asarray(im.filter(ImageFilter.GaussianBlur(26)).resize((256, 256), Image.LANCZOS), float) / 255
    return grey(core + halo * 0.9)


def surge():
    """A ring of force seen from above: hard at the rim, ragged behind it."""
    x, y, r = field(256)
    n = noise(256, 9, 5)
    a = np.arctan2(y, x)
    ragged = np.interp((a / math.tau * 256) % 256, np.arange(256), noise(256, 3)[60])
    tail = np.clip((r - 0.45 - ragged * 0.25) / 0.45, 0, 1) ** 2 * (r < 0.93) * (0.4 + 0.6 * n)
    return grey(np.exp(-((r - 0.92) / 0.025) ** 2) + tail * 0.8)


FINE = 4  # Magic is drawn large and then set in pixels as big as those of a block.


def coarse(im, n, alphas=4, greys=6):
    """The same picture in pixels: a cell of `n` times fewer, with few shades and clear edges."""
    a = np.asarray(im, float) / 255
    h, w = a.shape[0] // n, a.shape[1] // n
    a = a[:h * n, :w * n].reshape(h, n, w, n, 4)
    weight = a[..., 3:4]
    total = weight.sum((1, 3))
    rgb = (a[..., :3] * weight).sum((1, 3)) / np.maximum(total, 1e-6)
    alpha = total / n ** 2
    out = np.concatenate([np.round(rgb * greys) / greys, np.round(np.clip(alpha * 1.12, 0, 1) * alphas) / alphas], -1)
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), "RGBA")


def magic():
    sheet = Image.new("RGBA", (512, 512))
    for i, im in enumerate(cells()):
        sheet.paste(im, (i % 8 * CELL, i // 8 * CELL))
    sheet.paste(circle(), (0, 256))
    sheet.paste(surge(), (256, 256))
    sheet = coarse(sheet, FINE)
    folder = OUT / "textures/fx"
    folder.mkdir(parents=True, exist_ok=True)
    sheet.save(folder / "magic.png")
    (folder / "magic.png.mcmeta").write_text(json.dumps({"texture": {"blur": False}}) + "\n")
    return sheet


def cut():
    """What a blade leaves in the air. Left is long ago, right is now; the tip runs along the top."""
    w, h = 256, 128
    u, v = np.meshgrid((np.arange(w) + 0.5) / w, (np.arange(h) + 0.5) / h)
    rng = np.random.default_rng(12)
    lines = np.zeros(h)
    for _ in range(34):  # wind, drawn out along the way
        lines += rng.uniform(0.15, 1) * np.exp(-((np.arange(h) / h - rng.uniform(0, 1) ** 1.4) / rng.uniform(0.004, 0.022)) ** 2)
    torn = np.clip(noise(256, 4, 3)[:h, :] * 1.6 - 0.25, 0, 1)
    edge = np.exp(-((v - 0.045) / 0.02) ** 2)
    body = (1 - v) ** 1.7
    last = np.clip((u - 0.86) / 0.14, 0, 1) ** 2 * (0.35 + 0.65 * body)
    a = u ** 1.3 * (edge * 1.0 + body * (0.16 + 0.62 * np.clip(lines, 0, 1)[:, None] * (0.35 + 0.65 * torn))) + last * 0.5
    im = coarse(grey(a), 8)
    im.save(OUT / "textures/fx/cut.png")
    (OUT / "textures/fx/cut.png.mcmeta").write_text(json.dumps({"texture": {"blur": False, "clamp": True}}) + "\n")
    return im


def dimmed(name, sheet):
    """A copy for shader packs. They reckon light as it is in nature, where a glow of half the strength is a fifth as bright,
    and draw it many times brighter than ours: without this, the faintest haze is a solid disc. Glow.java does the rest."""
    a = np.asarray(sheet, float) / 255
    a[..., :3] *= a[..., 3:4] ** 0.3
    folder = OUT / "textures/fx"
    Image.fromarray((a * 255 + 0.5).astype(np.uint8), "RGBA").save(folder / f"{name}_dimmed.png")
    (folder / f"{name}_dimmed.png.mcmeta").write_text((folder / f"{name}.png.mcmeta").read_text())


def plan():
    """One face of a block that is only planned: a faint pane with a bright rim."""
    n = 32
    x, y = np.meshgrid(np.arange(n), np.arange(n))
    rim = np.minimum(np.minimum(x, y), n - 1 - np.maximum(x, y))
    im = grey(np.choose(np.minimum(rim, 2), [1.0, 0.62, 0.5]))
    im.save(OUT / "textures/fx/plan.png")
    (OUT / "textures/fx/plan.png.mcmeta").write_text(json.dumps({"texture": {"blur": False, "clamp": True}}) + "\n")
    return im


if __name__ == "__main__":
    dimmed("magic", magic())
    dimmed("cut", cut())
    plan()
    save("spark", [spark(i) for i in range(4)])
    save("splinter", [splinter(i) for i in range(3)])
    save("blood", [blood(i) for i in range(4)])
    save("glint", [glint()])
