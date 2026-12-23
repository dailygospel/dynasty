#!/usr/bin/env python3
"""Lets fire and smoke move by themselves: a small simulation of hot gas, filmed into the flipbooks that spells are made of.

    python3 tools/art/fluid.py [preview.png]

One sheet of 8 x 8 pictures: a fireball in 32, a flame that burns for ever in 16, a cloud that unfolds in 16. Red is how hot it
is, green how much light the smoke catches, alpha how thick it is; the shader makes colours of that.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/textures/fx"
from effects import FINE, coarse  # noqa: E402

CELL = 128
N = 160


def gather(f, x, y):
    """Reads a field between its cells; outside there is nothing."""
    x, y = np.clip(x, 0, N - 1.001), np.clip(y, 0, N - 1.001)
    i, j = x.astype(int), y.astype(int)
    a, b = x - i, y - j
    return (f[j, i] * (1 - a) + f[j, i + 1] * a) * (1 - b) + (f[j + 1, i] * (1 - a) + f[j + 1, i + 1] * a) * b


def soft(shape, seed, cells):
    im = Image.fromarray((np.random.default_rng(seed).random((cells, cells)) * 255).astype(np.uint8)).resize(shape, Image.BICUBIC)
    return np.asarray(im, float) / 255


class Gas:
    """Velocities (u to the right, v up), heat and soot on a grid. Row 0 is the bottom."""

    def __init__(self, seed):
        self.u, self.v, self.heat, self.soot, self.press = (np.zeros((N, N)) for _ in range(5))
        self.j, self.i = np.mgrid[0:N, 0:N].astype(float)
        self.seed = seed

    def step(self, buoyancy, curl, cooling, fading, swell=None, drag=0.995):
        u, v = self.u, self.v
        # Eddies would die on so coarse a grid; what was lost is given back where they turn.
        w = np.gradient(v, axis=1) - np.gradient(u, axis=0)
        gy, gx = np.gradient(np.abs(w))
        n = np.hypot(gx, gy) + 1e-5
        u = u + curl * gy / n * w
        v = v - curl * gx / n * w + buoyancy * self.heat - 0.15 * buoyancy * self.soot * (self.heat < 0.1)
        div = (np.roll(u, -1, 1) - np.roll(u, 1, 1) + np.roll(v, -1, 0) - np.roll(v, 1, 0)) / 2
        if swell is not None:
            div = div - swell
        p = self.press * 0.6
        for _ in range(36):
            p = (np.roll(p, 1, 0) + np.roll(p, -1, 0) + np.roll(p, 1, 1) + np.roll(p, -1, 1) - div) / 4
            p[0], p[-1], p[:, 0], p[:, -1] = 0, 0, 0, 0
        self.press = p
        u = (u - (np.roll(p, -1, 1) - np.roll(p, 1, 1)) / 2) * drag
        v = (v - (np.roll(p, -1, 0) - np.roll(p, 1, 0)) / 2) * drag
        x, y = self.i - u, self.j - v
        self.u, self.v = gather(u, x, y), gather(v, x, y)
        self.heat = gather(self.heat, x, y)
        self.soot = gather(self.soot, x, y)
        burnt = np.minimum(self.heat, cooling * (0.25 + self.heat ** 2 * 1.6))
        self.heat = self.heat - burnt
        self.soot = np.clip(self.soot + burnt * 0.75 - fading, 0, 1.6)

    def picture(self, border=0.1):
        """Heat, light and thickness as one picture, fading towards the border of its cell."""
        light = np.clip(0.55 + (np.gradient(self.soot, axis=0) * -4 + np.gradient(self.soot, axis=1) * 2.5), 0, 1)
        thick = 1 - np.exp(-2.6 * self.soot - 4.2 * self.heat)
        a = (np.arange(N) + 0.5) / N * 2 - 1
        r = np.maximum(np.abs(a)[None], np.abs(a)[:, None])
        thick = thick * np.clip((1 - r) / border, 0, 1)
        out = np.dstack([np.clip(self.heat, 0, 1), light, np.zeros_like(light), np.clip(thick, 0, 1)])[::-1]
        return Image.fromarray((out * 255).astype(np.uint8), "RGBA").resize((CELL, CELL), Image.LANCZOS)


def scatter(g, seed, count, spread, size, low=0.45):
    """Many small balls of gas around the middle, no two alike, every one on its own way outwards."""
    rng = np.random.default_rng(seed)
    out = np.zeros((N, N))
    for k in range(count):
        a = k * 2.39996 + rng.uniform(-0.4, 0.4)
        d = spread * N * np.sqrt((k + 0.5) / count)
        x, y = N / 2 + d * np.cos(a), N * 0.47 + d * np.sin(a)
        r = np.hypot(g.i - x, g.j - y) / (size * N * rng.uniform(0.6, 1.3))
        ball = np.clip(1.25 - r, 0, 1) * rng.uniform(low, 1.25)
        out = np.maximum(out, ball)
        push = np.exp(-r ** 2) * rng.uniform(0.6, 1.5)
        g.u += push * np.cos(a)
        g.v += push * np.sin(a)
    return out


def fireball(frames=32):
    """It bursts, rolls up and goes out in smoke."""
    g = Gas(3)
    g.heat = scatter(g, 21, 26, 0.13, 0.05)
    g.u, g.v = g.u * 1.9, g.v * 1.9
    out = []
    for f in range(frames):
        for k in range(3):
            t = f * 3 + k
            swell = np.clip(g.heat, 0, 1) * max(0, 0.42 * (1 - t / 15)) * np.clip(2.6 * soft((N, N), 40 + t // 2, 26) - 0.5, 0, 2)
            g.u += (soft((N, N), 500 + t, 18) - 0.5) * 0.7 * np.clip(g.heat * 3, 0, 1)
            g.v += (soft((N, N), 700 + t, 18) - 0.5) * 0.7 * np.clip(g.heat * 3, 0, 1)
            g.step(0.024, 0.42, 0.0125 + 0.0001 * t, 0.003 + 0.00012 * t, swell, 0.975)
        out.append(g.picture())
    return out


def torch(frames=16, warm=70):
    """A flame that burns for ever: its end flows into its beginning."""
    g = Gas(8)
    film = []
    x = (g.i - N / 2) / N
    for t in range(warm + frames * 2 * 2):
        sway = 0.03 * np.sin(t * 0.33) + 0.02 * np.sin(t * 0.71 + 1)
        seat = np.exp(-(((x - sway) / 0.1) ** 2 + ((g.j / N - 0.12) / 0.05) ** 2))
        g.heat = np.maximum(g.heat, seat * (0.85 + 0.3 * soft((N, N), 100 + t, 10)))
        g.u += (soft((N, N), 300 + t, 7) - 0.5) * 0.5 * (g.j / N < 0.6)
        g.step(0.085, 0.3, 0.0125, 0.05, drag=0.988)
        if t >= warm and (t - warm) % 2 == 0:
            film.append((np.clip(g.heat, 0, 1), np.asarray(g.picture(), float)))
    film = [p for _, p in film]
    out = []
    for k in range(frames):
        w = k / frames
        out.append(Image.fromarray((film[k + frames] * (1 - w) + film[k] * w).astype(np.uint8), "RGBA"))
    return out


def cloud(frames=16):
    """Cold mist or dust: it unfolds and thins out."""
    g = Gas(12)
    g.soot = scatter(g, 33, 22, 0.13, 0.062)
    g.u, g.v = g.u * 1.5, g.v * 1.5
    out = []
    for f in range(frames):
        for k in range(4):
            t = f * 4 + k
            g.u += (soft((N, N), 900 + t, 14) - 0.5) * 0.5 * np.clip(g.soot * 3, 0, 1)
            g.v += (soft((N, N), 1100 + t, 14) - 0.5) * 0.5 * np.clip(g.soot * 3, 0, 1)
            g.step(0, 0.34, 0, 0.0006 + 0.00026 * t, np.clip(g.soot, 0, 1) * max(0, 0.2 * (1 - t / 14)) * np.clip(2.4 * soft((N, N), 1300 + t // 2, 22) - 0.4, 0, 2), 0.965)
        out.append(g.picture())
    return out


def main():
    from concurrent.futures import ProcessPoolExecutor
    with ProcessPoolExecutor(3) as pool:
        jobs = [pool.submit(f) for f in (fireball, torch, cloud)]
        pictures = [p for j in jobs for p in j.result()]
    sheet = Image.new("RGBA", (8 * CELL, 8 * CELL))
    for i, p in enumerate(pictures):
        sheet.paste(p, (i % 8 * CELL, i // 8 * CELL))
    # Filmed fine, shown in pixels as big as those of a block.
    sheet = coarse(sheet, FINE, alphas=3, greys=7)
    sheet.save(OUT / "flame.png")
    (OUT / "flame.png.mcmeta").write_text(json.dumps({"texture": {"blur": False}}) + "\n")
    values = np.asarray(sheet, float) / 255
    coloured(values)
    if len(sys.argv) > 1:
        preview(values).save(sys.argv[1])


def fire(s, body=(1, 0.54, 0.17)):
    """The colours that core/magic.fsh gives to a flame."""
    h, light = s[..., 0:1], s[..., 1:2]
    step = lambda lo, hi: np.clip((h - lo) / (hi - lo), 0, 1) ** 2 * (3 - 2 * np.clip((h - lo) / (hi - lo), 0, 1))  # noqa: E731
    body = np.array(body)
    c = np.array([0.17, 0.155, 0.15]) * (0.45 + light)
    c = c * (1 - step(0.02, 0.2)) + body ** 1.6 * 0.62 * step(0.02, 0.2)
    c = c * (1 - step(0.16, 0.5)) + body * step(0.16, 0.5)
    return c * (1 - step(0.45, 0.95)) + (body * 0.3 + 0.7) * step(0.45, 0.95)


def coloured(s):
    """Copies with the colours painted in, for shader packs, which do not run our shader. The bodies are those of Hues.java."""
    for name, body in (("fire", 0xFF8A2B), ("ley", 0x54A8F0), ("cold", None)):
        if body is None:
            c = np.repeat(np.clip(0.62 + 0.62 * s[..., 1:2], 0, 1), 3, 2)
        else:
            c = fire(s, [(body >> k & 255) / 255 for k in (16, 8, 0)])
        im = np.concatenate([c, s[..., 3:4]], 2)
        # The clouds are the last 16 pictures.
        if body is None:
            im[:6 * CELL // FINE] = 0
        else:
            im[6 * CELL // FINE:] = 0
        Image.fromarray((im * 255 + 0.5).astype(np.uint8)).save(OUT / f"flame_{name}.png", optimize=True)
        (OUT / f"flame_{name}.png.mcmeta").write_text(json.dumps({"texture": {"blur": False}}) + "\n")


def preview(s):
    """What core/magic.fsh makes of it, on grey."""
    a = s[..., 3:4]
    return Image.fromarray(((fire(s) * a + np.array([0.47, 0.6, 0.75]) * (1 - a)) * 255).astype(np.uint8))


if __name__ == "__main__":
    main()
