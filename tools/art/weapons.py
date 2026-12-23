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
import pixels  # noqa: E402
from model import SIDES, Box, Sheet, draw, dump, num, texels  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
DENSITY = 64          # texels per block
T = 1 / DENSITY
SCALE = 8             # units of the item model per block; the display doubles it, because models end at 24 units from the grip
ZOOM = 1              # of the preview
DRAWN = 0.9375        # everybody is drawn at this scale, so that reach in the data and length here differ by it


def b(x, y, z, paint, **k):
    """A box from ranges."""
    return Box((x[0], y[0], z[0]), (x[1], y[1], z[1]), paint, **k)


def edge_between(points, y):
    """Half the width of a blade at a height, from a list of (height, half width)."""
    ys, ws = zip(*points)
    return np.interp(y, ys, ws)


def ground(colours, front, back, middle=0.0, groove=0.0, groove_to=9.0, seed=0, lit=None):
    """Forged and ground steel. front and back are lists of (height, distance of the edge): towards each of them runs a bevel that
    catches the light, and down the middle a groove with a dark and a bright lip."""
    def f(p, side, box):
        z, y = p[..., 2], p[..., 1]
        flat = side in ("east", "west")
        v = 0.5 + 0.12 * (P.noise(p, (0.3, 0.22, 0.012), seed) - 0.5) + 0.16 * (P.noise(p, (0.3, 0.12, 0.2), seed + 3) - 0.5) + 0.05 * (P.grain(p, seed, T) - 0.5)
        if not flat:
            return P.ramp(colours, v + (0.38 if side in ("north", "south") else 0.2))
        f_, b_ = edge_between(front, y), edge_between(back, y)
        half = (f_ - b_) / 2
        bevel = np.minimum(0.42 * half, 0.026)
        # One side of the ridge is turned to the light and the other away from it.
        v = v + np.where(z > (f_ + b_) / 2 + middle, 0.07, -0.07)
        for d, sharp in ((f_ - z, 1.0), (z - b_, 0.85)):
            v = np.where(d < bevel, v + 0.13 * sharp, v)
            v = np.where((d >= bevel) & (d < bevel + T), v - 0.13, v)
            v = np.where(d < T * 1.05, v + 0.24 * sharp, v)
            nick = (P.noise(p, (0.3, 0.02, 0.3), seed + 11) > 0.9) & (d < T * 1.05)
            v = np.where(nick, v - 0.4, v)
        if groove:
            g = z - (f_ + b_) / 2
            inside = (np.abs(g) < groove) & (y < groove_to)
            v = np.where(inside, v - 0.24, v)
            v = np.where((g > groove) & (g < groove + T) & (y < groove_to), v + 0.16, v)
        c = P.ramp(colours, v)
        if lit is not None:
            glows = (np.abs(z - (f_ + b_) / 2) < T) & (y < groove_to) & (P.noise(p, (0.3, 0.05, 0.3), seed + 5) > 0.3)
            c = np.where(glows[..., None], lit, c)
        return c
    return f


def steel(low, high, front, back, thick, paint, ridge=0.5, step=0.05):
    """A blade cut into slices: thin at the edges, thicker along the ridge, narrowing without visible steps."""
    out = []
    y = low
    while y < high - 1e-6:
        near = high - y
        n = min(near, step if near > 0.22 else T * 2)
        mid = y + n / 2
        f, b_ = float(edge_between(front, mid)), float(edge_between(back, mid))
        taper = 1 - 0.35 * (mid - low) / (high - low)
        out.append(b((-thick * 0.42 * taper, thick * 0.42 * taper), (y, y + n), (b_, f), paint))
        c, h = (f + b_) / 2, (f - b_) / 2 * ridge
        if h > T:
            out.append(b((-thick * taper, thick * taper), (y, y + n), (c - h, c + h), paint))
        y += n
    return out


def even(points):
    return points, [(y, -w) for y, w in points]


def wheel(y, r, half, paint, z=0.0):
    """A round pommel."""
    out = []
    for k, (w, h) in enumerate(((1, 0.42), (0.82, 0.72), (0.42, 1))):
        out.append(b((-half * (1 - 0.06 * k), half * (1 - 0.06 * k)), (y - r * h, y + r * h), (z - r * w, z + r * w), paint))
    return out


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
    brass, dark = P.metal(P.BRASS, 3, 0.55, T), P.metal(P.BRASS, 9, 0.34, T)
    front, back = even([(0.1, 0.05), (end - 0.2, 0.037), (end - 0.07, 0.026), (end, 0.003)])
    return steel(0.13, end, front, back, 0.016, ground(P.STEEL, front, back, groove=0.011, groove_to=0.72, seed=1)) + [
        b((-0.022, 0.022), (0.128, 0.165), (-0.03, 0.03), dark),
        b((-0.028, 0.028), (0.088, 0.13), (-0.07, 0.07), brass),
        b((-0.024, 0.024), (0.094, 0.128), (-0.125, -0.07), brass), b((-0.024, 0.024), (0.094, 0.128), (0.07, 0.125), brass),
        b((-0.028, 0.028), (0.1, 0.14), (-0.165, -0.125), brass), b((-0.028, 0.028), (0.1, 0.14), (0.125, 0.165), brass),
        b((-0.022, 0.022), (0.132, 0.156), (-0.176, -0.15), brass), b((-0.022, 0.022), (0.132, 0.156), (0.15, 0.176), brass),
        b((-0.022, 0.022), (-0.1, 0.09), (-0.028, 0.028), wrap(P.HIDE, 4)), b((-0.026, 0.026), (0.07, 0.09), (-0.032, 0.032), dark), b((-0.026, 0.026), (-0.108, -0.09), (-0.032, 0.032), dark),
        *wheel(-0.15, 0.052, 0.027, brass), b((-0.034, 0.034), (-0.168, -0.132), (-0.018, 0.018), P.metal(P.MADDER, 5, 0.6, T)),
    ]


def falchion():
    end = 1.05 / DRAWN
    dull = P.metal(P.IRON, 8, 0.45, T, rust=0.35)
    front = [(0.1, 0.045), (0.45, 0.052), (0.75, 0.082), (0.92, 0.094), (1.02, 0.088), (end - 0.03, 0.07), (end, 0.045)]
    back = [(0.1, -0.04), (0.9, -0.042), (1.0, -0.018), (end, 0.036)]
    forged = ground(P.IRON, front, [(y, z - 0.2) for y, z in back], seed=2)
    rusty = P.over(forged, (lambda p, s, x: P.noise(p, (0.2, 0.05, 0.05), 7) > 0.84, P.metal(P.RUST, 9, 0.5, T)))
    return steel(0.11, end, front, back, 0.018, rusty, ridge=0.62) + [
        b((-0.028, 0.028), (0.072, 0.11), (-0.095, 0.12), dull), b((-0.024, 0.024), (0.03, 0.074), (0.098, 0.124), dull), b((-0.024, 0.024), (0.1, 0.13), (-0.105, -0.08), dull),
        b((-0.022, 0.022), (-0.1, 0.075), (-0.028, 0.028), wrap(P.DARKHIDE, 6)), b((-0.026, 0.026), (0.055, 0.075), (-0.032, 0.032), dull),
        b((-0.028, 0.028), (-0.135, -0.1), (-0.036, 0.046), dull), b((-0.024, 0.024), (-0.15, -0.13), (-0.02, 0.058), dull),
    ]


def greatsword():
    end = 1.65 / DRAWN
    iron, brass, dark = P.metal(P.IRON, 3, 0.62, T), P.metal(P.BRASS, 5, 0.55, T), P.metal(P.BRASS, 9, 0.34, T)
    front, back = even([(0.3, 0.062), (end - 0.3, 0.049), (end - 0.1, 0.036), (end, 0.004)])
    return steel(0.32, end, front, back, 0.02, ground(P.STEEL, front, back, groove=0.014, groove_to=1.05, seed=1)) + [
        b((-0.024, 0.024), (0.14, 0.32), (-0.038, 0.038), P.leather(P.HIDE, 2, 0.45, unit=T)),
        b((-0.022, 0.022), (0.3, 0.335), (-0.098, 0.098), iron), b((-0.018, 0.018), (0.33, 0.37), (-0.112, -0.076), iron), b((-0.018, 0.018), (0.33, 0.37), (0.076, 0.112), iron),
        b((-0.03, 0.03), (0.092, 0.138), (-0.11, 0.11), iron), b((-0.026, 0.026), (0.098, 0.136), (-0.2, 0.2), iron),
        b((-0.03, 0.03), (0.104, 0.146), (-0.235, -0.195), iron), b((-0.03, 0.03), (0.104, 0.146), (0.195, 0.235), iron),
        *wheel(0.134, 0.034, 0.034, brass, -0.25), *wheel(0.134, 0.034, 0.034, brass, 0.25),
        b((-0.04, 0.04), (0.078, 0.152), (-0.046, 0.046), brass), b((-0.045, 0.045), (0.1, 0.13), (-0.02, 0.02), P.metal(P.MADDER, 5, 0.6, T)),
        b((-0.024, 0.024), (-0.12, 0.09), (-0.03, 0.03), wrap(P.MADDER, 4)), b((-0.03, 0.03), (-0.15, -0.12), (-0.036, 0.036), brass),
        b((-0.024, 0.024), (-0.36, -0.15), (-0.03, 0.03), wrap(P.MADDER, 7)), b((-0.028, 0.028), (-0.37, -0.35), (-0.034, 0.034), dark),
        *wheel(-0.41, 0.05, 0.036, brass), b((-0.018, 0.018), (-0.475, -0.455), (-0.018, 0.018), iron),
    ]


def bearded_axe():
    top = 1.45 / DRAWN
    haft = P.wood(P.ASH, 1, 2, 0.42, T)
    cheek, bite = P.IRON, P.STEEL
    iron = P.metal(P.IRON, 4, 0.5, T, rust=0.2)
    # The outline of the head, from the eye to the edge: how far it reaches up and down.
    upper = [(0.05, top - 0.12), (0.12, top - 0.1), (0.22, top - 0.05), (0.33, top)]
    lower = [(0.05, top - 0.26), (0.12, top - 0.28), (0.18, top - 0.34), (0.23, top - 0.43), (0.28, top - 0.5), (0.33, top - 0.53)]

    def forged(p, side, box):
        z, y = p[..., 2], p[..., 1]
        v = 0.44 + 0.34 * (P.noise(p, (0.3, 0.1, 0.1), 1) - 0.5) + 0.1 * (P.grain(p, 1, T) - 0.5)
        if side in ("east", "west"):
            hi, lo = edge_between(upper, z), edge_between(lower, z)
            d = 0.33 - z
            v = np.where(d < 0.05, v + 0.2, v)
            v = np.where((d >= 0.05) & (d < 0.05 + T), v - 0.14, v)
            v = np.where(d < T * 1.05, v + 0.25, v)
            v = np.where((hi - y < T * 1.5) | (y - lo < T * 1.5), v + 0.12, v)
            line = (np.abs(z - 0.2) < T) & (P.noise(p, (0.3, 0.03, 0.3), 5) > 0.2)  # a scratched line, the smith's only vanity
            v = np.where(line, v - 0.25, v)
        edge = side == "north" and box.hi[2] > 0.329
        return P.ramp(bite if edge else cheek, v + 0.45 if edge else v)

    head = []
    z = 0.05
    while z < 0.33 - 1e-6:
        n = min(0.33 - z, T * 1.5)
        thick = 0.032 - 0.024 * (z - 0.05) / 0.28
        head.append(b((-thick, thick), (float(edge_between(lower, z + n / 2)), float(edge_between(upper, z + n / 2))), (z, z + n), forged))
        z += n
    return head + [
        b((-0.024, 0.024), (-0.5, top - 0.1), (-0.03, 0.03), haft),
        b((-0.031, 0.031), (-0.12, 0.1), (-0.037, 0.037), wrap(P.DARKHIDE, 3)), b((-0.031, 0.031), (-0.42, -0.3), (-0.037, 0.037), wrap(P.DARKHIDE, 5)),
        b((-0.032, 0.032), (-0.53, -0.5), (-0.04, 0.04), iron), b((-0.026, 0.026), (-0.545, -0.53), (-0.034, 0.034), iron),
        b((-0.044, 0.044), (top - 0.3, top - 0.09), (-0.054, 0.054), iron), b((-0.038, 0.038), (top - 0.33, top - 0.06), (-0.04, 0.04), iron),
        b((-0.034, 0.034), (top - 0.26, top - 0.13), (-0.1, -0.05), iron), b((-0.04, 0.04), (top - 0.245, top - 0.145), (-0.12, -0.1), iron),
        b((-0.026, 0.026), (top - 0.08, top - 0.035), (-0.032, 0.032), haft),
    ]


VERDIGRIS = P.hexes("1e2e2b", "2f4a43", "47695e", "658a7b", "8aac9b")
LEY = np.array([132, 255, 240.0])


def imperial_sword():
    """A legionary's straight blade. A line of ley still runs down the groove."""
    end = 1.1 / DRAWN
    old = P.metal(VERDIGRIS, 21, 0.56, T, rust=0.12)
    front, back = even([(0.08, 0.05), (0.4, 0.046), (end - 0.28, 0.056), (end - 0.1, 0.034), (end, 0.003)])
    return steel(0.1, end, front, back, 0.019, ground(VERDIGRIS, front, back, groove=0.016, groove_to=end - 0.16, seed=22, lit=LEY)) + [
        b((-0.032, 0.032), (0.052, 0.1), (-0.1, 0.1), old), b((-0.028, 0.028), (0.058, 0.108), (-0.135, 0.135), old), *wheel(0.085, 0.03, 0.036, old, -0.145), *wheel(0.085, 0.03, 0.036, old, 0.145),
        b((-0.036, 0.036), (0.06, 0.092), (-0.014, 0.014), P.flat(LEY)),
        b((-0.022, 0.022), (-0.12, 0.055), (-0.028, 0.028), wrap(P.DARKHIDE, 24)), b((-0.028, 0.028), (-0.14, -0.118), (-0.034, 0.034), old), *wheel(-0.17, 0.042, 0.032, old),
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


def shaft(low, high, thick, paint, grips=()):
    """A pole of ash, an eighth of a turn of it shaved flat, thinner towards the point."""
    out, y, n = [], low, 0
    while y < high - 1e-6:
        end = min(high, y + 0.55)
        t = thick * (1 - 0.22 * (n * 0.55) / (high - low))
        out.append(b((-t, t), (y, end), (-t * 0.62, t * 0.62), paint))
        out.append(b((-t * 0.62, t * 0.62), (y, end), (-t, t), paint))
        y, n = end, n + 1
    for lo, hi, colours, seed in grips:
        out.append(b((-thick * 1.18, thick * 1.18), (lo, hi), (-thick * 1.18, thick * 1.18), wrap(colours, seed)))
    return out


def spear():
    """A footman's spear: a leaf of steel on ash, two lugs to stop a boar or a horse."""
    end = 1.75 / DRAWN
    ash, iron = P.wood(P.ASH, 1, 51, 0.46, T), P.metal(P.IRON, 52, 0.52, T)
    front, back = even([(end - 0.42, 0.022), (end - 0.34, 0.052), (end - 0.24, 0.058), (end - 0.1, 0.034), (end, 0.004)])
    return shaft(-0.82, end - 0.5, 0.026, ash, ((-0.13, 0.12, P.DARKHIDE, 53),)) + steel(end - 0.42, end, front, back, 0.017, ground(P.STEEL, front, back, seed=54), ridge=0.3) + [
        b((-0.03, 0.03), (end - 0.62, end - 0.4), (-0.03, 0.03), iron), b((-0.036, 0.036), (end - 0.64, end - 0.6), (-0.036, 0.036), iron),
        b((-0.012, 0.012), (end - 0.52, end - 0.49), (-0.085, 0.085), iron), b((-0.012, 0.012), (end - 0.51, end - 0.46), (-0.098, -0.075), iron), b((-0.012, 0.012), (end - 0.51, end - 0.46), (0.075, 0.098), iron),
        b((-0.029, 0.029), (-0.9, -0.8), (-0.029, 0.029), iron), b((-0.014, 0.014), (-0.97, -0.9), (-0.014, 0.014), iron),
    ]


def lance():
    """For the arm of a rider: twice as thick as a spear where the fist sits behind its iron plate."""
    end = 2.79 / DRAWN
    ash, iron, brass = P.wood(P.ASH, 1, 61, 0.5, T), P.metal(P.STEEL, 62, 0.46, T), P.metal(P.BRASS, 63, 0.5, T)
    front, back = even([(end - 0.24, 0.02), (end - 0.17, 0.034), (end - 0.08, 0.024), (end, 0.004)])
    band = lambda y, h, w, paint: b((-w, w), (y, y + h), (-w, w), paint)  # noqa: E731
    return shaft(-0.74, -0.14, 0.046, ash) + shaft(0.12, end - 0.3, 0.043, ash) + steel(end - 0.24, end, front, back, 0.018, ground(P.STEEL, front, back, seed=64), ridge=0.4) + [
        band(-0.14, 0.26, 0.032, wrap(P.MADDER, 65)), band(-0.17, 0.035, 0.052, brass), band(0.1, 0.03, 0.062, brass), band(0.125, 0.03, 0.105, iron), band(0.15, 0.03, 0.082, iron), band(0.175, 0.04, 0.058, iron),
        band(end - 0.34, 0.12, 0.036, iron), band(end - 0.36, 0.03, 0.042, brass), band(-0.8, 0.07, 0.052, iron), band(0.9, 0.03, 0.043, brass), band(1.7, 0.03, 0.04, brass),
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
    out = shield_rows(Round(0.375), 0.03125, 0.045, face, planks, hide)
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
    out = shield_rows(Heater(), 0.03125, 0.045, face, oak, steel)
    return out + [b((-0.2, 0.2), (0.1, 0.15), (0.035, 0.07), hide), b((-0.03, 0.03), (-0.09, 0.09), (0.0, 0.05), hide), b((-0.2, 0.2), (-0.15, -0.1), (0.035, 0.07), hide)]


def weapons():
    return {
        "imperial_sword": (imperial_sword(), "blade"), "bell_maul": (bell_maul(), "blade"), "crosier": (crosier(), "blade"),
        "arming_sword": (arming_sword(), "blade"), "falchion": (falchion(), "blade"), "greatsword": (greatsword(), "blade"), "bearded_axe": (bearded_axe(), "blade"),
        "spear": (spear(), "blade"), "lance": (lance(), "blade"),
        "round_shield": (held_out(round_shield()), "shield"), "heater_shield": (held_out(heater_shield()), "shield"), "hunting_arrow": (arrow(), "blade"),
        "hunting_bow": (bow(0, False), "blade"), "hunting_bow_1": (bow(0.35, True), "blade"), "hunting_bow_2": (bow(0.7, True), "blade"), "hunting_bow_3": (bow(1, True), "blade"),
    }


BRIGHT = P.hexes("4d5866", "74828f", "9cabb7", "c3d0d9", "eef5f8")
GOLD = P.hexes("5a3a10", "8f641f", "c4922f", "e6bb50", "fbe59a")
INLAY = np.array([238, 194, 92.0])


def rich():
    """The same weapons as a master makes them, from grade 2 on: bright steel with a line of gold let into it, gilt fittings, no rust."""
    global ground
    plain, metal = ground, P.metal
    ramps = {k: getattr(P, k) for k in ("STEEL", "IRON", "RUST", "BONE", "HIDE", "DARKHIDE", "YEW")}
    P.STEEL, P.IRON, P.RUST = BRIGHT, BRIGHT.copy(), BRIGHT.copy()
    P.BONE, P.HIDE, P.DARKHIDE, P.YEW = GOLD, P.MADDER, P.WOAD, P.hexes("2e150d", "4a2315", "6b361f", "8c4d2d", "ad6a42")
    fittings = (P.STEEL, P.IRON, P.BRASS, VERDIGRIS)

    def gilt(colours, *args, rust=0, **k):
        return metal(GOLD if any(colours is c for c in fittings) else colours, *args, **k)

    def inlaid(colours, *args, lit=None, **k):
        return plain(colours, *args, **{"groove_to": 0.72, **k}, lit=INLAY if lit is None else lit)

    P.metal, ground = gilt, inlaid
    try:
        return {f"{k}_rich": v for k, v in weapons().items() if k != "hunting_arrow"}
    finally:
        P.metal, ground = metal, plain
        for k, v in ramps.items():
            setattr(P, k, v)


WEAPONS = weapons() | rich()
# Those that already keep to one pixel to a sixteenth of a block, see pixels.py: density, and the sprite that lies in the inventory.
ICONS = {}
for name_, rich_ in (("arming_sword", False), ("arming_sword_rich", True)):
    parts_, ICONS[name_] = pixels.arming_sword(rich_)
    WEAPONS[name_] = parts_, "blade"
for name_, rich_ in (("round_shield", False), ("round_shield_rich", True)):
    WEAPONS[name_] = held_out(pixels.round_shield(rich_)), "shield"
PIXELLED = {"arming_sword", "round_shield"}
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
    density = 16 if name.removesuffix("_rich") in PIXELLED else DENSITY
    sheet, painted = None, []
    for q in parts:
        faces = {}
        for side in SIDES:
            if side not in q.skip:
                faces[side] = texels(q, side, density)
        painted.append(faces)
    for w, h in ((32, 32), (64, 32), (64, 64), (128, 64), (128, 128), (256, 128), (256, 256)):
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


def look(name, make=""):
    """What an item is drawn with; a bow bends as it is drawn."""
    model = {"type": "minecraft:model", "model": f"dynasty:item/{name}{make}"}
    if name == "hunting_bow":
        model = {"type": "minecraft:range_dispatch", "property": "dynasty:draw", "fallback": model, "entries": [
            {"threshold": t, "model": {"type": "minecraft:model", "model": f"dynasty:item/{name}_{i}{make}"}} for i, t in ((1, 0.08), (2, 0.45), (3, 0.92))]}
    if f"{name}{make}" in ICONS:
        flat = {"type": "minecraft:model", "model": f"dynasty:item/{name}{make}_icon"}
        model = {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": flat}], "fallback": model}
    return model


def graded(plain, better):
    """Superb and Masterwork pieces show it."""
    return {"type": "minecraft:range_dispatch", "property": "dynasty:grade", "fallback": plain, "entries": [{"threshold": 2, "model": better}]}


def main():
    shots = []
    for name, (parts, kind) in WEAPONS.items():
        seen, pic = build(name, parts, kind)
        if name in ICONS:
            Image.fromarray(ICONS[name]).save(OUT / f"textures/item/{name}_icon.png")
            dump(OUT / f"models/item/{name}_icon.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dynasty:item/{name}_icon"}})
        if f"{name}_rich" in WEAPONS and not name[-1].isdigit():
            dump(OUT / f"items/{name}.json", {"model": graded(look(name), look(name, "_rich"))})
        elif name == "hunting_arrow":
            dump(OUT / f"items/{name}.json", {"model": look(name)})
        if len(sys.argv) > 1:
            kw = dict(size=(230 * ZOOM, 420 * ZOOM), zoom=200 * ZOOM, back=(92, 98, 104))
            if kind == "shield":
                shots += [draw(seen, pic, yaw=25, centre=(0, 0, 0), **kw), draw(seen, pic, yaw=200, centre=(0, 0, 0), **kw)]
            else:
                shots.append(draw(seen, pic, yaw=68, pitch=8, centre=(0, 0.55 if "bow" not in name and "arrow" not in name else 0, -0.1), **kw))
    if shots:
        im = Image.new("RGB", (sum(s.width for s in shots), 420 * ZOOM))
        x = 0
        for s in shots:
            im.paste(s, (x, 0))
            x += s.width
        im.save(sys.argv[1])
    print(f"{len(WEAPONS)} item models")


if __name__ == "__main__":
    main()
