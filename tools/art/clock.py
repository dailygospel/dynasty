#!/usr/bin/env python3
"""The star clock: its picture in the inventory, one for each half hour, and its dial on the screen, one for each quarter.

    python3 tools/art/clock.py [preview.png]

A disc turns behind a brass case. The sun is painted on one half of it and the moon on the other, and whichever stands above
the horizon plate says whether it is day. Every picture is painted anew rather than turned, so that its pixels stay square.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import paint as P  # noqa: E402
from model import dump  # noqa: E402
from weapons import OUT  # noqa: E402

BRASS = P.hexes("3a2610", "7d5522", "bb8936", "ebc667", "fff0b0")
PLATE = P.hexes("14243a", "22415f", "33608a", "4a7fae")
NIGHT = P.hexes("0d1030", "1a2150", "2a3570")
DAY = P.hexes("3f7fc0", "68a8dc", "a4d4f0")
DUSK = P.hexes("7a3a5e", "d0683f", "f2b05a")
SUN = P.hexes("f09a28", "ffd84a", "fff6c0")
MOON = P.hexes("8f9cc0", "cfd8ec", "f8faff")
STARS = [(-0.5, 0.66), (0.62, 0.42), (0.36, 0.86), (-0.72, 0.28), (0.44, 0.64), (-0.4, 0.4), (0.86, 0.24)]
HOURS = 48
QUARTERS = 96
ACROSS = 12
"""Dials that stand side by side in the picture for the screen."""


def sky(x, y, noon, grain):
    """
    :param x: to the right, from the middle of the disc, whose edge is at 1
    :param y: upwards
    :param noon: how far the disc has turned since the sun stood at the top, 0 to 1
    :param grain: size of a pixel in the same measure
    :return: what is painted there
    """
    a = noon * math.tau
    # On the disc the sun is always up. It rises at the left.
    u, v = x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)
    for (cx, cy), size, ramp in (((0, 0.56), 0.27, SUN), ((0, -0.56), 0.25, MOON)):
        d = math.hypot(u - cx, v - cy)
        if d < size:
            if ramp is MOON and math.hypot(u - cx - 0.1, v - cy + 0.02) > size * 0.98:
                return ramp[0]
            return ramp[2] if d < size * 0.5 else ramp[1]
        if ramp is SUN and d < size + grain * 0.9:
            return ramp[0]
    if abs(v) < 0.16:
        return DUSK[1 + (v > 0.05) - (v < -0.05)]
    if v > 0:
        return DAY[2 if v < 0.36 else 1 if v < 0.75 else 0]
    # Two are enough where a pixel is a tenth of the sky.
    for sx, sy in STARS if grain < 0.15 else STARS[:2]:
        if max(abs(u - sx), abs(v + sy)) < grain * 0.5:
            return MOON[2]
    return NIGHT[2 if v > -0.36 else 1 if v > -0.75 else 0]


def dial(side, radius, rim, noon):
    """A disc in a brass ring, the lower part of it behind a blue plate."""
    im = np.zeros((side, side, 4), np.uint8)
    mid = side / 2
    level = round(mid + radius * 0.16)
    for j in range(side):
        for i in range(side):
            x, y = i + 0.5 - mid, mid - j - 0.5
            d = math.hypot(x, y)
            lit = (y - x) / max(d, 0.1)
            if d < radius:
                if j < level:
                    c = sky(x / radius, y / radius, noon, 1 / radius)
                elif j == level:
                    c = BRASS[3]
                else:
                    c = PLATE[2 if j == level + 1 else 1 if (i + j) % 4 else 3]
            elif d < radius + rim:
                c = BRASS[4 if lit > 1.2 else 3 if lit > 0.4 else 2 if lit > -0.7 else 1]
            elif d < radius + rim + 1:
                c = BRASS[0]
            else:
                continue
            im[j, i] = (*c.astype(np.uint8), 255)
    return im


def item(noon):
    """The dial with a ring at the top to hang it from."""
    im = np.zeros((16, 16, 4), np.uint8)
    im[2:16, 1:15] = dial(14, 5, 1, noon)
    for j, row in ((0, ".000."), (1, "03.20"), (2, "01320")):
        for i, c in enumerate(row):
            if c != ".":
                im[j, 5 + i + (1 if i > 2 else 0)] = (*BRASS[int(c)].astype(np.uint8), 255)
                if i == 2:
                    im[j, 8] = im[j, 7]
    return im


def face(noon):
    """The dial on the screen, with a hand that never moves and a mark for each of the hours that are up."""
    im = dial(32, 12, 2, noon)
    for k in range(-2, 3):
        a = k * math.pi / 6
        r = 13
        im[int(16 - r * math.cos(a)), int(16 + r * math.sin(a))] = (*BRASS[0].astype(np.uint8), 255)
    for j, half in ((1, 1), (2, 1), (3, 0)):
        im[j, 15 - half:17 + half] = (*P.hexes("c8322a")[0].astype(np.uint8), 255)
    return im


def main():
    folder = OUT / "textures/item"
    entries = []
    for n in range(HOURS):
        name = f"star_clock_{n:02d}"
        Image.fromarray(item(n / HOURS)).save(folder / f"{name}.png")
        dump(OUT / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dynasty:item/{name}"}})
        entries.append({"threshold": n - 0.5 if n else 0.0, "model": {"type": "minecraft:model", "model": f"dynasty:item/{name}"}})
    entries.append({"threshold": HOURS - 0.5, "model": entries[0]["model"]})
    dump(OUT / "items/star_clock.json", {"model": {"type": "minecraft:range_dispatch", "property": "minecraft:time", "source": "daytime", "wobble": False,
                                                   "scale": float(HOURS), "entries": entries}})
    sheet = Image.new("RGBA", (32 * ACROSS, 32 * (QUARTERS // ACROSS)))
    for n in range(QUARTERS):
        sheet.paste(Image.fromarray(face(n / QUARTERS)), (n % ACROSS * 32, n // ACROSS * 32))
    sheet.save(OUT / "textures/gui/star_clock.png")
    for size, folder in ((16, "emblem"), (12, "emblem/12")):
        icon = item(0.94) if size == 16 else dial(12, 4, 1, 0.94)
        Image.fromarray(icon).save(OUT / f"textures/gui/sprites/{folder}/clock.png")
    if len(sys.argv) > 1:
        board = Image.new("RGBA", (8 * 200, 2 * 200), (90, 100, 90, 255))
        for k in range(8):
            board.alpha_composite(Image.fromarray(item(k / 8)).resize((192, 192), Image.NEAREST), (k * 200, 0))
            board.alpha_composite(Image.fromarray(face(k / 8)).resize((192, 192), Image.NEAREST), (k * 200, 200))
        board.save(sys.argv[1])
    print(f"{HOURS} pictures of the clock and {QUARTERS} dials")


if __name__ == "__main__":
    main()
