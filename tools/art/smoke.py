#!/usr/bin/env python3
"""Redraws Minecraft's smoke, dust and death puffs, which are a few big squares each, as painted billows.

    python3 tools/art/smoke.py
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/minecraft/textures/particle"


def billow(rng, size, lobes, spread, lobe):
    """Height of a cloud made of overlapping round lobes, 0..1, and the light on it from above."""
    y, x = np.mgrid[0:size, 0:size] / size - 0.5 + 0.5 / size
    high = np.zeros((size, size))
    light = np.zeros((size, size))
    for _ in range(lobes):
        a, d = rng.uniform(0, 2 * np.pi), spread * np.sqrt(rng.random())
        r = lobe * rng.uniform(0.65, 1.15)
        cx, cy = d * np.cos(a), d * np.sin(a)
        h = np.sqrt(np.clip(1 - ((x - cx) ** 2 + (y - cy) ** 2) / r ** 2, 0, None)) * r / lobe
        up = np.clip(0.5 - (y - cy) / r * 0.42 - (x - cx) / r * 0.16, 0, 1)
        light = np.where(h > high, up, light)
        high = np.maximum(high, h)
    return high, light


def image(shade, alpha):
    grey = np.clip(shade * 255, 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([grey, grey, grey, np.clip(alpha * 255, 0, 255).astype(np.uint8)]), "RGBA")


def steps(v, n):
    return np.round(v * n) / n


def dust():
    """Eight ages of a puff, 7 the youngest. These are drawn without transparency, so they fray instead of fading."""
    rng = np.random.default_rng(11)
    for age in range(8):
        k = (age + 1) / 8
        high, light = billow(rng, 32, 9, 0.05 + 0.2 * k, 0.09 + 0.13 * k)
        fray = rng.random((32, 32)) * (1 - k) * 0.55
        yield f"generic_{age}", image(0.72 + 0.28 * steps(light, 4), (high > 0.12 + fray) * 1.0)


def smoke():
    """Twelve soft billows for the smoke of open fires."""
    for i in range(12):
        rng = np.random.default_rng(40 + i)
        high, light = billow(rng, 64, 46, 0.31, 0.1)
        soft = lambda v, r: np.asarray(Image.fromarray((np.clip(v, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r))) / 255
        body = soft(high, 3.2) * 0.75 + high * soft(high, 1) * 0.25
        yield f"big_smoke_{i}", image(0.68 + 0.32 * steps(soft(light, 1.6), 10), np.clip(body * 1.25 - 0.1, 0, 1) * 0.7)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, im in [*dust(), *smoke()]:
        im.save(OUT / f"{name}.png")


if __name__ == "__main__":
    main()
