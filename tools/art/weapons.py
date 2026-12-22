#!/usr/bin/env python3
"""Builds DYNASTY's weapons and shields: item models with painted textures.

    python3 tools/art/weapons.py [preview.png]

Measures are blocks as seen in the hand of a player: the grip is the origin, a blade points up (+Y) and cuts towards the
knuckles, which here is ahead (+Z; the game's item space has it at -Z). A bow stands upright with the archer behind it.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import paint as P  # noqa: E402
from model import SIDES, Box, Sheet, draw, dump, num, texels  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
DENSITY = 32          # texels per block
T = 1 / DENSITY
SCALE = 8             # units of the item model per block; the display doubles it, because models end at 24 units from the grip
DRAWN = 0.9375        # everybody is drawn at this scale, so that reach in the data and length here differ by it


def b(x, y, z, paint, **k):
    """A box from ranges."""
    return Box((x[0], y[0], z[0]), (x[1], y[1], z[1]), paint, **k)


def blade(colours, bright, edges, fuller=0.0, seed=0, top=1.0):
    """Steel ground to an edge: a dark fuller in the middle, light along the edges."""
    def f(p, side, box):
        z, y = p[..., 2], p[..., 1]
        v = 0.52 + 0.24 * (P.noise(p, (0.3, 0.16, 0.3), seed) - 0.5) + 0.1 * (P.grain(p, seed, T) - 0.5)
        if side in ("east", "west"):
            v = np.where(np.abs(z) < fuller, v - 0.22, v)
            for e in edges:
                v = np.where((z - e(y)) * np.sign(e(y)) > -T * 1.05, v + bright, v)
        else:
            v = v + 0.3
        return P.ramp(colours, v)
    return f


def wrap(colours, seed=0):
    """A leather-bound grip: slanting turns of a strap."""
    def f(p, side, box):
        a = p[..., 2] if side in ("east", "west") else p[..., 0]
        k = np.floor((p[..., 1] + a * 0.5) / T).astype(int)
        v = 0.5 + np.where(k % 2 == 0, 0.2, -0.16) + 0.1 * (P.grain(p, seed, T) - 0.5)
        return P.ramp(colours, v)
    return f


def arming_sword():
    end = 1.15 / DRAWN
    steel = lambda w, s: blade(P.STEEL, 0.3, [lambda y: w, lambda y: -w], T * 0.6, s)  # noqa: E731
    brass = P.metal(P.BRASS, 3, 0.55, T)
    t = 0.018
    return [
        b((-t, t), (0.13, 0.62), (-0.047, 0.047), steel(0.047, 1)),
        b((-t * 0.9, t * 0.9), (0.62, end - 0.12), (-0.04, 0.04), steel(0.04, 1)),
        b((-t * 0.8, t * 0.8), (end - 0.12, end - 0.05), (-0.03, 0.03), steel(0.03, 2)),
        b((-t * 0.7, t * 0.7), (end - 0.05, end), (-0.0157, 0.0157), steel(0.02, 3)),
        b((-0.03, 0.03), (0.085, 0.13), (-0.145, 0.145), brass),
        b((-0.036, 0.036), (0.075, 0.12), (-0.175, -0.135), brass), b((-0.036, 0.036), (0.075, 0.12), (0.135, 0.175), brass),
        b((-0.024, 0.024), (-0.1, 0.085), (-0.03, 0.03), wrap(P.HIDE, 4)),
        b((-0.032, 0.032), (-0.17, -0.1), (-0.05, 0.05), brass), b((-0.04, 0.04), (-0.155, -0.115), (-0.032, 0.032), P.metal(P.MADDER, 5, 0.6, T)),
    ]


def falchion():
    end = 1.05 / DRAWN
    iron = lambda s: blade(P.IRON, 0.42, [lambda y: np.full_like(y, 0.1) if hasattr(y, "shape") else 0.1], 0, s)  # noqa: E731
    dull = P.metal(P.IRON, 8, 0.45, T, rust=0.35)
    t = 0.018

    def body(lo, hi, front, back, s):
        def f(p, side, box):
            v = 0.56 + 0.4 * (P.noise(p, (0.3, 0.09, 0.06), s) - 0.5) + 0.12 * (P.grain(p, s, T) - 0.5)
            if side in ("east", "west"):
                v = np.where(p[..., 2] > front - T * 1.05, v + 0.42, v)
                v = np.where(p[..., 2] < back + T * 1.05, v - 0.2, v)
            c = P.ramp(P.IRON, v)
            rust = P.noise(p, (0.2, 0.05, 0.05), s + 7) > 0.8
            return np.where(rust[..., None], P.ramp(P.RUST, v), c)
        return b((-t, t), (lo, hi), (back, front), f)

    return [
        body(0.11, 0.45, 0.045, -0.04, 1), body(0.45, 0.72, 0.062, -0.042, 2), body(0.72, 0.94, 0.082, -0.042, 3),
        body(0.94, end - 0.06, 0.082, -0.012, 4), body(end - 0.06, end, 0.074, 0.03, 5),
        b((-0.03, 0.03), (0.07, 0.11), (-0.1, 0.125), dull), b((-0.03, 0.03), (0.03, 0.07), (0.095, 0.125), dull),
        b((-0.024, 0.024), (-0.1, 0.07), (-0.03, 0.03), wrap(P.DARKHIDE, 6)),
        b((-0.03, 0.03), (-0.145, -0.1), (-0.04, 0.05), dull),
    ]


def greatsword():
    end = 1.65 / DRAWN
    steel = lambda w, s: blade(P.STEEL, 0.28, [lambda y: w, lambda y: -w], 0.02, s)  # noqa: E731
    iron = P.metal(P.IRON, 3, 0.62, T)
    brass = P.metal(P.BRASS, 5, 0.55, T)
    t = 0.022
    return [
        b((-0.026, 0.026), (0.14, 0.32), (-0.04, 0.04), P.leather(P.HIDE, 2, 0.45, unit=T)),
        b((-t, t), (0.32, 1.1), (-0.06, 0.06), steel(0.06, 1)), b((-0.024, 0.024), (0.3, 0.37), (-0.1, 0.1), iron),
        b((-t * 0.9, t * 0.9), (1.1, end - 0.14), (-0.052, 0.052), steel(0.052, 2)),
        b((-t * 0.8, t * 0.8), (end - 0.14, end - 0.05), (-0.038, 0.038), steel(0.038, 3)),
        b((-t * 0.7, t * 0.7), (end - 0.05, end), (-0.018, 0.018), steel(0.02, 4)),
        b((-0.032, 0.032), (0.09, 0.14), (-0.22, 0.22), iron), b((-0.04, 0.04), (0.08, 0.15), (-0.265, -0.21), brass),
        b((-0.04, 0.04), (0.08, 0.15), (0.21, 0.265), brass), b((-0.045, 0.045), (0.075, 0.155), (-0.05, 0.05), brass),
        b((-0.026, 0.026), (-0.12, 0.09), (-0.032, 0.032), wrap(P.MADDER, 4)), b((-0.032, 0.032), (-0.15, -0.12), (-0.038, 0.038), brass),
        b((-0.026, 0.026), (-0.36, -0.15), (-0.032, 0.032), wrap(P.MADDER, 7)),
        b((-0.045, 0.045), (-0.44, -0.36), (-0.05, 0.05), brass), b((-0.03, 0.03), (-0.465, -0.44), (-0.03, 0.03), iron),
    ]


def bearded_axe():
    top = 1.45 / DRAWN
    haft = P.wood(P.ASH, 1, 2, 0.42, T)
    iron = P.metal(P.IRON, 4, 0.5, T, rust=0.2)

    def head(front, s):
        def f(p, side, box):
            v = 0.42 + 0.35 * (P.noise(p, (0.3, 0.1, 0.1), s) - 0.5) + 0.1 * (P.grain(p, s, T) - 0.5)
            if side in ("east", "west"):
                v = np.where(p[..., 2] > front - 2 * T, v + 0.28, v)
                v = np.where(p[..., 2] > front - T, v + 0.25, v)
            elif side == "north":
                v = v + 0.45
            return P.ramp(P.STEEL if side == "north" else P.IRON, v)
        return f

    return [
        b((-0.026, 0.026), (-0.5, top - 0.1), (-0.032, 0.032), haft),
        b((-0.034, 0.034), (-0.12, 0.1), (-0.04, 0.04), wrap(P.DARKHIDE, 3)), b((-0.034, 0.034), (-0.42, -0.3), (-0.04, 0.04), wrap(P.DARKHIDE, 5)),
        b((-0.034, 0.034), (-0.54, -0.5), (-0.042, 0.042), iron),
        b((-0.05, 0.05), (top - 0.32, top - 0.08), (-0.06, 0.06), iron), b((-0.034, 0.034), (top - 0.26, top - 0.14), (-0.115, -0.06), iron),
        b((-0.026, 0.026), (top - 0.3, top - 0.09), (0.06, 0.16), head(9, 1)),
        b((-0.022, 0.022), (top - 0.4, top - 0.04), (0.16, 0.25), head(9, 2)),
        b((-0.017, 0.017), (top - 0.5, top), (0.25, 0.33), head(0.33, 3)),
        b((-0.03, 0.03), (top - 0.1, top - 0.04), (-0.035, 0.035), haft),
    ]


VERDIGRIS = P.hexes("1e2e2b", "2f4a43", "47695e", "658a7b", "8aac9b")
LEY = np.array([132, 255, 240.0])


def imperial_sword():
    """A legionary's straight blade. A line of ley still runs down the fuller."""
    end = 1.1 / DRAWN
    old = P.metal(VERDIGRIS, 21, 0.56, T, rust=0.12)
    lit = P.over(blade(VERDIGRIS, 0.24, [lambda y: 0.05, lambda y: -0.05], 0.0, 22),
                 (lambda p, s, x: (s in ("east", "west")) & (np.abs(p[..., 2]) < 0.012) & (P.grain(p, 23, T) > 0.12), LEY))
    return [
        b((-0.02, 0.02), (0.1, end - 0.16), (-0.052, 0.052), lit), b((-0.017, 0.017), (end - 0.16, end - 0.06), (-0.036, 0.036), lit),
        b((-0.014, 0.014), (end - 0.06, end), (-0.018, 0.018), lit),
        b((-0.034, 0.034), (0.05, 0.1), (-0.13, 0.13), old), b((-0.04, 0.04), (0.04, 0.11), (-0.16, -0.12), old), b((-0.04, 0.04), (0.04, 0.11), (0.12, 0.16), old),
        b((-0.024, 0.024), (-0.12, 0.05), (-0.03, 0.03), wrap(P.DARKHIDE, 24)), b((-0.036, 0.036), (-0.19, -0.12), (-0.042, 0.042), old),
    ]


def bell_maul():
    """A temple bell on a beam. The warden rang in more than the hours."""
    top = 1.62 / DRAWN
    haft = P.wood(P.OAK, 1, 31, 0.36, T)
    bronze = P.metal(P.hexes("2c2413", "4a3d1f", "6f5d31", "8f7d49", "b5a56e"), 32, 0.5, T, rust=0.0)
    green = P.over(bronze, (lambda p, s, x: P.noise(p, (0.09, 0.16, 0.09), 33) > 0.58, lambda p, s, x: P.metal(VERDIGRIS, 34, 0.55, T)(p, s, x)))
    ring = P.over(green, (lambda p, s, x: np.abs(((p[..., 1] * DENSITY) % 6) - 2.5) < 0.6, LEY))
    return [
        b((-0.034, 0.034), (-0.55, top - 0.02), (-0.04, 0.04), haft), b((-0.042, 0.042), (-0.14, 0.12), (-0.048, 0.048), wrap(P.DARKHIDE, 35)),
        b((-0.042, 0.042), (-0.5, -0.34), (-0.048, 0.048), wrap(P.DARKHIDE, 36)), b((-0.05, 0.05), (-0.6, -0.55), (-0.056, 0.056), green),
        b((-0.09, 0.09), (top - 0.5, top - 0.4), (-0.1, 0.1), ring), b((-0.13, 0.13), (top - 0.4, top - 0.22), (-0.14, 0.14), green),
        b((-0.16, 0.16), (top - 0.22, top - 0.1), (-0.17, 0.17), ring), b((-0.2, 0.2), (top - 0.1, top - 0.02), (-0.21, 0.21), green),
        b((-0.06, 0.06), (top - 0.02, top + 0.06), (-0.06, 0.06), bronze),
    ]


def crosier():
    """A staff that ends in a drowned crescent around a light."""
    top = 1.5 / DRAWN
    haft = P.metal(P.hexes("3f3a1c", "655c2c", "8d8242", "b3a860", "d8cf8c"), 41, 0.5, T, rust=0.1)
    return [
        b((-0.024, 0.024), (-0.62, top - 0.3), (-0.026, 0.026), haft), b((-0.036, 0.036), (-0.1, 0.1), (-0.038, 0.038), wrap(P.DARKHIDE, 42)),
        b((-0.04, 0.04), (top - 0.34, top - 0.28), (-0.05, 0.05), haft), b((-0.026, 0.026), (top - 0.28, top - 0.22), (-0.14, 0.14), haft),
        b((-0.026, 0.026), (top - 0.26, top), (0.12, 0.17), haft), b((-0.026, 0.026), (top - 0.26, top - 0.06), (-0.17, -0.12), haft),
        b((-0.026, 0.026), (top - 0.03, top + 0.02), (-0.02, 0.14), haft), b((-0.045, 0.045), (top - 0.17, top - 0.08), (-0.045, 0.045), P.flat(LEY)),
    ]


def bow(pull, arrow):
    """The limbs bend with the pull; the string follows the fingers. Ahead is where the arrow goes."""
    yew = P.wood(P.YEW, 1, 3, 0.55, T)
    horn = P.leather(P.BONE, 4, 0.6, unit=T)
    out = [
        b((-0.03, 0.03), (-0.1, 0.1), (-0.035, 0.03), wrap(P.HIDE, 2)), b((-0.035, 0.035), (0.095, 0.12), (-0.04, 0.035), P.leather(P.MADDER, 1, 0.6, unit=T)),
        b((-0.035, 0.035), (-0.12, -0.095), (-0.04, 0.035), P.leather(P.MADDER, 1, 0.6, unit=T)),
    ]
    tips = []
    for up in (1, -1):
        y, z, angle = 0.1, 0.0, 6 + 15 * pull
        for length, wide, more in ((0.2, 0.027, 8 + 11 * pull), (0.2, 0.025, 8 + 12 * pull), (0.18, 0.022, -4 + 8 * pull), (0.12, 0.02, -34 + 6 * pull)):
            a = math.radians(angle)
            ny, nz = y + math.cos(a) * length, z - math.sin(a) * length
            mid = ((y + ny) / 2 * up, (z + nz) / 2)
            paint = horn if length < 0.15 else yew
            half = length / 2 + 0.012
            out.append(Box((-wide, mid[0] - half, mid[1] - 0.022), (wide, mid[0] + half, mid[1] + 0.022), paint, turn=(-angle * up, 0, 0)))
            y, z = ny, nz
            angle += more
        tips.append((y * up, z))
    string = P.flat((226, 216, 190))
    # Full draw is where bow_draw in tools/anim/clips.py leaves the right hand.
    hand = tips[0][1] * (1 - pull) - 0.76 * pull
    for ty, tz in tips:
        dy, dz = abs(ty), hand - tz
        n = math.hypot(dy, dz)
        mid = (ty / 2, (tz + hand) / 2)
        angle = math.degrees(math.atan2(dz, dy)) * (1 if ty > 0 else -1)
        out.append(Box((-0.006, mid[0] - n / 2, mid[1] - 0.006), (0.006, mid[0] + n / 2, mid[1] + 0.006), string, turn=(-angle, 0, 0)))
    if arrow:
        out += [Box(q.lo + [0.036, 0.03, hand], q.hi + [0.036, 0.03, hand], q.paint) for q in shaft_along_z()]
    return out


FEATHER = P.over(P.cloth(P.LINEN, 0.3, 0.2, False, 3, 0.6, T), (lambda p, s, x: P.grain(p, 8, T) > 0.72, np.array([150, 60, 48.0])))


def shaft_along_z():
    ash, iron = P.wood(P.ASH, 2, 6, 0.6, T), P.metal(P.STEEL, 2, 0.6, T)
    return [
        b((-0.01, 0.01), (-0.01, 0.01), (0, 0.78), ash), b((-0.016, 0.016), (-0.016, 0.016), (0.78, 0.84), iron),
        b((-0.026, 0.026), (-0.006, 0.006), (0.8, 0.84), iron), b((-0.008, 0.008), (-0.008, 0.008), (0.84, 0.88), iron),
        b((-0.045, 0.045), (-0.003, 0.003), (0.03, 0.17), FEATHER), b((-0.003, 0.003), (-0.045, 0.045), (0.03, 0.17), FEATHER),
    ]


def arrow():
    """Points up, so that it lies in the hand and in the inventory like any weapon."""
    ash, iron = P.wood(P.ASH, 1, 6, 0.6, T), P.metal(P.STEEL, 2, 0.6, T)
    y = -0.3
    return [
        b((-0.012, 0.012), (y, y + 0.78), (-0.012, 0.012), ash), b((-0.018, 0.018), (y + 0.76, y + 0.84), (-0.018, 0.018), iron),
        b((-0.008, 0.008), (y + 0.78, y + 0.84), (-0.036, 0.036), iron), b((-0.01, 0.01), (y + 0.84, y + 0.9), (-0.016, 0.016), iron),
        b((-0.05, 0.05), (y + 0.03, y + 0.18), (-0.003, 0.003), FEATHER), b((-0.003, 0.003), (y + 0.03, y + 0.18), (-0.05, 0.05), FEATHER),
    ]


def shield_rows(outline, step, depth, face, back, rim, z=0.07):
    """A flat shield cut into rows; outline(y) is half its width there."""
    out = []
    ys = np.arange(outline.low, outline.high - 1e-6, step)
    for y in ys:
        w = max(round(outline(y + step / 2) / T) * T, 2 * T)

        def f(p, side, box, w=w, y=y):
            edge = np.abs(p[..., 0]) > w - T
            above, below = outline(y + step * 1.5), outline(y - step * 0.5)
            end = (p[..., 1] > y + step - T) & (np.abs(p[..., 0]) > above - T) | (p[..., 1] < y + T) & (np.abs(p[..., 0]) > below - T)
            c = face(p, side, box) if side == "north" else back(p, side, box) if side == "south" else rim(p, side, box)
            return np.where((edge | end)[..., None], rim(p, side, box), c) if side in ("north", "south") else c
        out.append(b((-w, w), (y, y + step), (z, z + depth), f))
    return out


class Round:
    def __init__(self, r):
        self.r, self.low, self.high = r, -r, r

    def __call__(self, y):
        return math.sqrt(max(0, self.r ** 2 - y ** 2))


class Heater:
    low, high = -0.4375, 0.34375

    def __call__(self, y):
        if y > -0.02:
            return 0.3
        return max(0, 0.3 * math.sqrt(max(0, 1 - ((-0.02 - y) / 0.425) ** 1.9)))


CLEAR_OF_THE_ARM = 0.12


def held_out(parts):
    """Moves a shield away from the fist, so that no knuckles or sleeve come through its face."""
    for p in parts:
        for v in (p.lo, p.hi, p.pivot):
            v[2] += CLEAR_OF_THE_ARM
    return parts


def round_shield():
    planks = P.wood(P.OAK, 1, 11, 0.5, T, boards=(0, 0.125))
    red = P.wood(P.MADDER, 1, 12, 0.5, T, boards=(0, 0.125))

    def face(p, side, box):
        x, y = p[..., 0], p[..., 1]
        a = np.arctan2(y, x) + 0.6 * np.hypot(x, y)
        painted = (np.floor((a + math.pi) / (math.pi / 4)).astype(int) % 2 == 0) & (P.noise(p, (0.05, 0.12, 1), 5) > 0.24)
        return np.where(painted[..., None], red(p, side, box), planks(p, side, box))

    iron = P.metal(P.IRON, 6, 0.5, T, rust=0.25)
    hide = P.leather(P.HIDE, 9, 0.4, unit=T)
    out = shield_rows(Round(0.375), 0.0625, 0.045, face, planks, hide)
    out += [b((-0.1, 0.1), (-0.0625, 0.0625), (0.115, 0.15), iron), b((-0.0625, 0.0625), (-0.1, 0.1), (0.115, 0.15), iron),
            b((-0.0625, 0.0625), (-0.0625, 0.0625), (0.15, 0.19), P.metal(P.IRON, 7, 0.68, T)),
            b((-0.32, 0.32), (-0.03, 0.03), (0.045, 0.07), P.wood(P.OAK, 0, 4, 0.35, T)), b((-0.03, 0.03), (-0.09, 0.09), (0.0, 0.05), hide)]
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4
        x, y = 0.27 * math.cos(a), 0.27 * math.sin(a)
        out.append(b((x - 0.0157, x + 0.0157), (y - 0.0157, y + 0.0157), (0.115, 0.13), iron))
    return out


def heater_shield():
    blue = P.over(P.wood(P.WOAD, 1, 3, 0.55, T), (lambda p, s, x: P.noise(p, (0.03, 0.03, 1), 8) > 0.86, np.array([70, 58, 44.0])))
    gold = P.wood(P.OCHRE, 1, 4, 0.78, T)

    def face(p, side, box):
        # Ostrane's bend: a river of gold across blue, with a star above and below.
        x, y = p[..., 0], p[..., 1]
        river = np.abs(y - 0.0 + x * 0.8 + 0.03 * np.sin(x * 16)) < 0.075
        star = lambda cx, cy: (np.abs(x - cx) + np.abs(y - cy) < 0.075) | (np.abs(x - cx) < 0.02) & (np.abs(y - cy) < 0.1) | (np.abs(y - cy) < 0.02) & (np.abs(x - cx) < 0.1)  # noqa: E731
        g = river | star(0.14, 0.17) | star(-0.1, -0.17)
        return np.where(g[..., None], gold(p, side, box), blue(p, side, box))

    steel = P.metal(P.STEEL, 6, 0.42, T)
    oak, hide = P.wood(P.OAK, 1, 4, 0.45, T, boards=(0, 0.15)), P.leather(P.HIDE, 9, 0.45, unit=T)
    out = shield_rows(Heater(), 0.0625, 0.045, face, oak, steel)
    return out + [b((-0.2, 0.2), (0.1, 0.15), (0.035, 0.07), hide), b((-0.03, 0.03), (-0.09, 0.09), (0.0, 0.05), hide), b((-0.2, 0.2), (-0.15, -0.1), (0.035, 0.07), hide)]


WEAPONS = {
    "imperial_sword": (imperial_sword(), "blade"), "bell_maul": (bell_maul(), "blade"), "crosier": (crosier(), "blade"),
    "arming_sword": (arming_sword(), "blade"), "falchion": (falchion(), "blade"), "greatsword": (greatsword(), "blade"), "bearded_axe": (bearded_axe(), "blade"),
    "round_shield": (held_out(round_shield()), "shield"), "heater_shield": (held_out(heater_shield()), "shield"), "hunting_arrow": (arrow(), "blade"),
    "hunting_bow": (bow(0, False), "blade"), "hunting_bow_1": (bow(0.35, True), "blade"), "hunting_bow_2": (bow(0.7, True), "blade"), "hunting_bow_3": (bow(1, True), "blade"),
}
# Item space looks from the figure's side: X and Z both turn round.
TURN = {"north": "north", "south": "south", "east": "west", "west": "east", "up": "up", "down": "down"}


def euler(m):
    """Angles of Minecraft's display transform (turns about z, then y, then x) for a matrix."""
    y = math.asin(max(-1, min(1, m[0, 2])))
    return [num(math.degrees(v)) for v in (math.atan2(-m[1, 2], m[2, 2]), y, math.atan2(-m[0, 1], m[0, 0]))]


def display(parts, kind):
    pts = np.array([q.matrix() @ (np.array([x, y, z]) - q.pivot) + q.pivot for q in parts for x in (q.lo[0], q.hi[0]) for y in (q.lo[1], q.hi[1]) for z in (q.lo[2], q.hi[2])])
    pts = pts * [-1, 1, -1]
    if kind == "shield":
        a, t = math.radians(180 + 24), math.radians(12)
        m = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
        m = np.array([[1, 0, 0], [0, math.cos(t), -math.sin(t)], [0, math.sin(t), math.cos(t)]]) @ m
    else:
        # The flat towards the viewer, the point up to the right.
        c = math.radians(-45)
        m = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]) @ np.array([[0, 0, 1], [0, 1, 0], [-1, 0, 0]])
    seen = pts @ m.T
    lo, hi = seen.min(0), seen.max(0)
    k = 15.6 / max(hi[0] - lo[0], hi[1] - lo[1]) / SCALE
    mid = (lo + hi) / 2 * k * SCALE
    gui = {"rotation": euler(m), "translation": [num(-mid[0]), num(-mid[1]), 0], "scale": [num(k)] * 3}
    held = {"scale": [16 / SCALE] * 3}
    flat = {"rotation": gui["rotation"], "translation": [num(-mid[0] * 0.75), num(-mid[1] * 0.75), 0], "scale": [num(k * 0.75)] * 3}
    return {"thirdperson_righthand": held, "thirdperson_lefthand": held, "firstperson_righthand": held, "firstperson_lefthand": held,
            "gui": gui, "ground": {"rotation": [90, 0, 0], "scale": [1.4] * 3}, "fixed": flat, "head": {"scale": [0, 0, 0]}}


def build(name, parts, kind):
    sheet, painted = None, []
    for q in parts:
        faces = {}
        for side in SIDES:
            if side not in q.skip:
                faces[side] = texels(q, side, DENSITY)
        painted.append(faces)
    for w, h in ((32, 32), (64, 32), (64, 64), (128, 64), (128, 128)):
        sheet = Sheet(w, h)
        # Equal sides share their place on the sheet.
        keys, index = {}, []
        for faces in painted:
            row = {}
            for side, im in faces.items():
                key = (im.shape, im.tobytes())
                if key not in keys:
                    keys[key] = (sheet.add(im.shape[1], im.shape[0]), im)
                row[side] = keys[key][0]
            index.append(row)
        try:
            spots, _ = sheet.pack()
            break
        except ValueError:
            continue
    pic = np.zeros((sheet.height, sheet.width, 4), np.uint8)
    for i, im in keys.values():
        u, v = spots[i]
        pic[v:v + im.shape[0], u:u + im.shape[1], :3] = im
        pic[v:v + im.shape[0], u:u + im.shape[1], 3] = 255
    elements, seen = [], []
    for q, row, faces in zip(parts, index, painted):
        lo, hi = [8 - q.hi[0] * SCALE, 8 + q.lo[1] * SCALE, 8 - q.hi[2] * SCALE], [8 - q.lo[0] * SCALE, 8 + q.hi[1] * SCALE, 8 - q.lo[2] * SCALE]
        e = {"from": [num(v) for v in lo], "to": [num(v) for v in hi]}
        if q.turn:
            e["rotation"] = {"origin": [num(8 - q.pivot[0] * SCALE), num(8 + q.pivot[1] * SCALE), num(8 - q.pivot[2] * SCALE)], "axis": "x", "angle": num(-q.turn[0])}
        e["faces"] = {}
        uv = {}
        for side, i in row.items():
            u, v = spots[i]
            h, w = faces[side].shape[:2]
            uv[side] = (u, v, w, h)
            box = [u * 16 / sheet.width, v * 16 / sheet.height, (u + w) * 16 / sheet.width, (v + h) * 16 / sheet.height]
            e["faces"][TURN[side]] = {"uv": [num(c) for c in box], "texture": "#0"}
        elements.append(e)
        seen.append((q, np.eye(3), np.zeros(3), uv))
    path = OUT / f"textures/item/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(pic).save(path)
    dump(OUT / f"models/item/{name}.json", {"textures": {"0": f"dynasty:item/{name}", "particle": f"dynasty:item/{name}"}, "display": display(parts, kind), "elements": elements})
    return seen, pic


def main():
    shots = []
    for name, (parts, kind) in WEAPONS.items():
        seen, pic = build(name, parts, kind)
        if not name[-1].isdigit():
            model = {"type": "minecraft:model", "model": f"dynasty:item/{name}"}
            if name == "hunting_bow":
                model = {"type": "minecraft:range_dispatch", "property": "dynasty:draw", "fallback": model, "entries": [
                    {"threshold": t, "model": {"type": "minecraft:model", "model": f"dynasty:item/{name}_{i}"}} for i, t in ((1, 0.08), (2, 0.45), (3, 0.92))]}
            dump(OUT / f"items/{name}.json", {"model": model})
        if len(sys.argv) > 1:
            kw = dict(size=(230, 420), zoom=200, back=(92, 98, 104))
            if kind == "shield":
                shots += [draw(seen, pic, yaw=25, centre=(0, 0, 0), **kw), draw(seen, pic, yaw=200, centre=(0, 0, 0), **kw)]
            else:
                shots.append(draw(seen, pic, yaw=68, pitch=8, centre=(0, 0.55 if "bow" not in name and "arrow" not in name else 0, -0.1), **kw))
    if shots:
        im = Image.new("RGB", (sum(s.width for s in shots), 420))
        x = 0
        for s in shots:
            im.paste(s, (x, 0))
            x += s.width
        im.save(sys.argv[1])
    print(f"{len(WEAPONS)} item models")


if __name__ == "__main__":
    main()
