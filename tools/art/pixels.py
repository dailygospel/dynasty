"""Weapons drawn the way Minecraft draws them: a sprite on the diagonal, one texel to a sixteenth of a block, one pixel thick in the hand.

A sprite is lettered row by row, its upper right corner is the point. The same picture lies in the inventory and in the fist, where
it is turned until it stands upright; long weapons get a larger sprite, never smaller pixels. weapons.py makes the models.
"""
import numpy as np

import paint as P
from model import Box

PIXEL = 1 / 16

# Letters: outline, shade, middle, light, edge of steel; the same for the fittings; dark and light of the grip; a stone.
STEEL = dict(zip("oabcd", P.hexes("4b5662", "6f7b87", "a3afb9", "ccd6dc", "f4f9fb")))
WORN = dict(zip("oabcd", P.hexes("282a2e", "55595f", "7b8086", "a2a7ab", "cfd2d4")))
FITTINGS = dict(zip("fghi", P.hexes("3f2a12", "7d5522", "bb8936", "ebc667")))
GILT = dict(zip("fghi", P.hexes("5a3410", "a06c1c", "e0ab3c", "ffe9a0")))
INLAID = {"b": P.hexes("d9a441")[0]}  # a line of gold beside the ridge
GRIP = dict(zip("lm", P.hexes("3a2618", "6b4629")))
RED_GRIP = dict(zip("lm", P.hexes("4a1614", "8d2c26")))
STONE = dict(zip("xy", P.hexes("7c1d1f", "d0453c")))

ARMING_SWORD = """
.............odd
............odco
...........odco.
..........odco..
.........odbo...
........odco....
.......odbo.....
......odco......
.....odbo.......
.ff.odco........
.fifobo.........
..fhgo..........
...lhgf.........
.flmfghf........
fxyf..fif.......
.fxf...ff.......
"""


def grid(rows):
    """Letters by [height][distance to the right], counted from the lower left."""
    return [r for r in rows.split("\n") if r][::-1]


def picture(rows, *colours):
    """The sprite itself, for the inventory."""
    ramp = {k: v for c in colours for k, v in c.items()}
    g = grid(rows)
    out = np.zeros((len(g), len(g[0]), 4), np.uint8)
    for j, row in enumerate(g):
        for i, c in enumerate(row):
            if c != ".":
                out[len(g) - 1 - j, i] = (*ramp[c], 255)
    return out


def held(rows, grip, *colours):
    """The sprite as boxes, one for every run of pixels, standing upright with the grip (x, y in pixels) in the fist."""
    pic = picture(rows, *colours)[::-1, :, :3].astype(float)
    g = grid(rows)

    def paint(p, side, box):
        i = np.clip(np.floor(p[..., 2] / PIXEL + grip[0] + 1e-3).astype(int), 0, pic.shape[1] - 1)
        j = np.clip(np.floor(p[..., 1] / PIXEL + grip[1] + 1e-3).astype(int), 0, pic.shape[0] - 1)
        return pic[j, i]
    parts = []
    for j, row in enumerate(g):
        i = 0
        while i < len(row):
            n = i
            while n < len(row) and row[n] != ".":
                n += 1
            if n > i:
                parts.append(Box((-PIXEL / 2, (j - grip[1]) * PIXEL, (i - grip[0]) * PIXEL), (PIXEL / 2, (j + 1 - grip[1]) * PIXEL, (n - grip[0]) * PIXEL), paint, turn=(-45, 0, 0), pivot=(0, 0, 0)))
            i = max(n, i + 1)
    return parts


def arming_sword(rich=False):
    c = (STEEL | INLAID, GILT, RED_GRIP, STONE) if rich else (STEEL, FITTINGS, GRIP, STONE)
    return held(ARMING_SWORD, (3.0, 3.0), *c), picture(ARMING_SWORD, *c)


ROUND = """
....oooo....
..oorrwwoo..
.orrrrwwwwo.
.owrrrwwwro.
owwwrrwwrrro
owwwwggrrrro
orrrrggwwwwo
orrrwwrrwwwo
.orwwwrrrwo.
.owwwwrrrro.
..oowwrroo..
....oooo....
"""


def round_shield(rich=False):
    """Planks in red and bare oak, a rim of hide, an iron boss: twelve pixels across and one thick, like a banner on a barrel lid."""
    oak, red = (P.hexes("5a3c22", "805a35", "a1764a"), P.hexes("5e1a19", "8c2823", "b03f34"))
    if rich:
        oak = P.hexes("8a6420", "c39335", "ecc868")
    rim = (P.hexes("33231a", "4b3324", "624530"), P.hexes("6e4a16", "b8862c", "f0ce6e"))[rich]
    iron = (P.hexes("3a3d43", "6c7178", "a3a8ad", "d5d8da"), P.hexes("5a3410", "a06c1c", "e0ab3c", "ffe9a0"))[rich]
    g = grid(ROUND)
    n = len(g)

    def face(p, side, box):
        i = np.clip(np.floor(p[..., 0] / PIXEL + n / 2 + 1e-3).astype(int), 0, n - 1)
        j = np.clip(np.floor(p[..., 1] / PIXEL + n / 2 + 1e-3).astype(int), 0, n - 1)
        out = np.zeros(p.shape)
        plank = i // 3
        shade = 1 + (P._hash(plank, plank * 0, plank * 0, 3) > 0.5) * 1 - (i % 3 == 0) * 1
        for at in np.ndindex(i.shape):
            c = g[j[at]][i[at]]
            if side == "south" and c != "o":
                c = "w"
            tone = shade[at]
            out[at] = rim[2 if j[at] > n / 2 + 2 else 1 if j[at] > 2 else 0] if c == "o" else (red if c == "r" else oak)[tone]
        return out

    def boss(p, side, box):
        lit = (p[..., 1] > 0) * 1 + (p[..., 0] < 0) * 1 if side == "north" else np.full(p.shape[:-1], {"up": 3, "down": 0}.get(side, 1))
        return iron[np.clip(lit + (side == "north"), 0, 3)]
    z = 0.07
    parts = []
    for j, row in enumerate(g):
        w = (n - row.count(".")) / 2 * PIXEL
        parts.append(Box((-w, (j - n / 2) * PIXEL, z), (w, (j + 1 - n / 2) * PIXEL, z + PIXEL), face))
    hide = P.flat(rim[1])
    return parts + [Box((-2 * PIXEL, -2 * PIXEL, z + PIXEL), (2 * PIXEL, 2 * PIXEL, z + 2 * PIXEL), boss), Box((-PIXEL, -PIXEL, z + 2 * PIXEL), (PIXEL, PIXEL, z + 3 * PIXEL), boss),
                    Box((-PIXEL / 2, -1.5 * PIXEL, 0), (PIXEL / 2, 1.5 * PIXEL, z), hide)]
