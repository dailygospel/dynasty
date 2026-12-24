#!/usr/bin/env python3
"""Horses for war: one body in eight coats, its saddle and bridle, and what the six peoples hang on it.

    python3 tools/art/horses.py            # write them for the game
    python3 tools/art/horses.py OUT.png    # look at them

Built like DYNASTY's people from upright blocks, on the skeleton of tools/anim/horse.py, in whose resting pose it stands.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "anim"))
import figure as F  # noqa: E402
import heraldry as H  # noqa: E402
import horse as RIG  # noqa: E402
import stuff as S  # noqa: E402
from figure import Ring  # noqa: E402
from paint import noise  # noqa: E402

F.BONES = RIG.BONES
F.INDEX = {b: i for i, b in enumerate(RIG.BONES)}
OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/horses"
AT = RIG.PIVOT
TILT = 40  # degrees that the nose hangs

DUN = S.ramp("2c1d10", "6a4a29", "a87f4c", "cda671", "e8cd9f")
BAY = S.ramp("1a0b06", "42200f", "74401f", "9b6032", "c58c55")
RAVEN = S.ramp("07070a", "15141a", "272630", "43424f", "716f7d")
CHESTNUT = S.ramp("260d05", "5c260d", "954a1d", "bd6f31", "e0a261")
GREY = S.ramp("2f3138", "5d6068", "8f9296", "bcbdbc", "e2e1dc")
CREAM = S.ramp("4a2f12", "8c6229", "c79a4c", "e4c27a", "f6e1aa")
WHITE = S.ramp("565350", "8f8b85", "c6c1b8", "e6e2d9", "f8f5ee")
LIVER = S.ramp("120a08", "2f1a13", "523023", "744a37", "9f7259")
HORN = S.ramp("1b1512", "37302a", "5b5147", "857868", "b0a28c")
PINK = np.array([196, 140, 126.0])


class Coat:
    def __init__(self, body, mane, points=None, socks=0, blaze=None, dapples=0.0, patches=None, hoof=HORN):
        self.body, self.mane, self.points, self.socks, self.blaze, self.dapples, self.patches, self.hoof = body, mane, points, socks, blaze, dapples, patches, hoof


COATS = [
    Coat(BAY, RAVEN, points=RAVEN, blaze="star"), Coat(CHESTNUT, CHESTNUT, socks=0b0101, blaze="blaze"), Coat(RAVEN, RAVEN, blaze="star", socks=0b1000),
    Coat(GREY, WHITE, points=S.SLATE, dapples=1.0), Coat(CREAM, WHITE, socks=0b1111, blaze="stripe"), Coat(LIVER, LIVER, blaze="stripe", socks=0b0010),
    Coat(DUN, RAVEN, points=RAVEN), Coat(WHITE, S.WOLF, patches=LIVER, blaze="blaze", socks=0b1111),
]


def along(d):
    """A frame whose cross-sections lie across the direction d, which leads to the ring before."""
    y = F.unit(np.array(d, float))
    x = np.array([1.0, 0, 0])
    return np.column_stack([x, y, np.cross(x, y)])


def bump(p, centre, size):
    q = (p - np.array(centre)) / np.array(size)
    return np.exp(-(q ** 2).sum(axis=-1))


def coat(c, seed=0):
    """Short hair over muscle: light lies on shoulder, ribs and haunch, and runs down in between."""
    def f(p, s):
        x = np.abs(p[..., 0])
        q = np.stack([x, p[..., 1], p[..., 2]], axis=-1)
        v = 0.5 + 0.1 * (noise(p, (1.2, 0.9, 3.0), seed) - 0.5) + 0.12 * (noise(p, (4, 4, 4), seed + 1) - 0.5)
        v = v + 0.16 * bump(q, (5, 19, 9), (4, 3.4, 2.6)) + 0.14 * bump(q, (5, 20, -9), (4, 3.6, 3.6)) + 0.08 * bump(q, (5, 19, 0), (4, 2.5, 5))
        v = v - 0.14 * bump(q, (5, 17, 5.2), (4, 4.5, 1.1)) - 0.12 * bump(q, (5, 16, -4.8), (4, 4.5, 1.0))
        v = v - 0.12 * np.clip((15.5 - p[..., 1]) / 6, 0, 1) * (p[..., 1] > 9)
        body = c.body
        if c.dapples:
            spots = noise(p, (1.6, 1.4, 1.6), seed + 5)
            v = v + c.dapples * (0.26 * (spots > 0.62) - 0.08) * np.clip((p[..., 1] - 11) / 5, 0, 1)
        out = S.tone(body, S.lit(p, s, v))
        if c.patches is not None:
            m = noise(p + [3, 0, 0], (7, 6, 6.5), seed + 8) > 0.53
            out = np.where((m & (p[..., 1] > 7))[..., None], S.tone(c.patches, S.lit(p, s, v)), out)
        if c.points is not None:
            low = p[..., 1] + 1.6 * (noise(p, (1.2, 1.2, 1.2), seed + 3) - 0.5)
            out = np.where((low < 9.2)[..., None], S.tone(c.points, S.lit(p, s, v - 0.06)), out)
        for k, leg in enumerate(((-1, 1), (1, 1), (-1, -1), (1, -1))):
            if c.socks >> k & 1:
                here = (np.sign(p[..., 0]) == leg[0]) & ((p[..., 2] > 0) == (leg[1] > 0)) & (p[..., 1] + 1.0 * (noise(p, (0.9, 0.9, 0.9), 9) - 0.5) < 6.4)
                out = np.where(here[..., None], S.tone(WHITE, S.lit(p, s, v + 0.08)), out)
        return out
    return f


NOD = F.turn(TILT)


def on_head(p):
    """Places as they were before the head was tilted: Z along the nose, from the poll."""
    return (p - AT["head"]) @ NOD


def head_paint(c, seed=0):
    base = coat(c, seed + 20)

    def f(p, s):
        q = on_head(p)
        x, y, z = np.abs(q[..., 0]), q[..., 1], q[..., 2]
        n = NOD.T @ s.n
        out = base(p, s)
        v = 0.5 + 0.1 * (noise(p, (1.4, 1.4, 1.4), seed) - 0.5)
        dark = c.points if c.points is not None else c.body
        muzzle = z > 9.0
        out = np.where(muzzle[..., None], S.tone(dark, S.lit(p, s, v - (0.12 if dark is c.body else 0.0))), out)
        front = n[1] > 0.7
        if c.blaze and front:
            wide = {"star": np.where((z > 2.4) & (z < 4.4), 0.9, 0), "stripe": np.where(z < 9.6, 0.6, 0), "blaze": np.where(z > 1.4, 1.1 + 0.05 * z, 0)}[c.blaze]
            out = np.where((x < wide)[..., None], S.tone(WHITE, S.lit(p, s, v + 0.12)), out)
        if abs(n[0]) > 0.7:  # the side of the face
            jaw = np.clip((-1.2 - y) / 2, 0, 1) * (z < 5)
            out = out * (1 - 0.12 * jaw[..., None])
            eye = (z > 2.0) & (z < 4.0) & (y > 0.5) & (y < 2.0)
            lid = (z > 1.5) & (z < 4.5) & (y >= 2.0) & (y < 2.5)
            shine = (z > 3.0) & (z < 3.5) & (y > 1.5) & (y < 2.0)
            out = np.where(lid[..., None], out * 0.62, out)
            out = np.where(eye[..., None], np.array([26, 17, 14.0]), out)
            out = np.where((eye & (z < 2.5))[..., None], np.array([92, 58, 34.0]), out)
            out = np.where(shine[..., None], np.array([236, 240, 244.0]), out)
            nostril = (z > 10.0) & (z < 11.0) & (y > -0.6) & (y < 0.4)
            out = np.where(nostril[..., None], np.array([28, 16, 16.0]), out)
            mouth = (z > 8.6) & (y > -2.1) & (y < -1.6)
            out = np.where(mouth[..., None], out * 0.5, out)
        if n[2] > 0.7:
            out = np.where(((y > -2.1) & (y < -1.6))[..., None], out * 0.5, out)
        return out
    return f


def strands(c, seed=0):
    def f(p, s):
        a = noise(p, (0.6, 5, 0.6), seed)
        b = noise(p, (1.4, 3, 1.4), seed + 1)
        return S.tone(c.mane, S.lit(p, s, 0.44 + 0.5 * (a - 0.5) + 0.2 * (b - 0.5) + 0.1 * s.edge))
    return f


# ---- the body

def body(m, c):
    skin, near = coat(c), m.detail
    chest = [("breast", 1.0)]
    # The trunk, from the breast to the tail, one skin over the back.
    fr = along((0, 0, 1))
    rings = [Ring((0, 17.75, 14.0), 4.5, 4.75, 0, chest, fr), Ring((0, 18.0, 6.0), 5.25, 5.5, 0, chest, fr), Ring((0, 18.0, 1.0), 5.5, 5.5, 0, [("breast", 0.5), ("barrel", 0.5)], fr),
             Ring((0, 18.0, -4.5), 5.5, 5.5, 0, [("barrel", 0.6), ("croup", 0.4)], fr), Ring((0, 18.5, -8.0), 5.5, 5.25, 0, "croup", fr), Ring((0, 18.5, -13.75), 4.75, 5.0, 0, "croup", fr)]
    m.wrap(rings, skin)
    # Withers and rump stand a little higher than the back.
    m.box((-2.5, 21, 3.5), (2.5, 24.5, 10.5), skin, "breast", small=True)
    m.box((-3.5, 21, -12.75), (3.5, 24.25, -6.0), skin, "croup", small=True)
    m.box((-3.5, 14, 12), (3.5, 21, 14.75), skin, "breast", small=True)

    # The neck rises from between the shoulders.
    m.wrap([Ring((0, 29.6, 17.4), 2.25, 3.0, 0, [("crest", 0.5), ("head", 0.5)], along((0, 0.8, 0.6))), Ring((0, 26.0, 14.6), 2.5, 3.75, 0, [("neck", 0.4), ("crest", 0.6)], along((0, 0.78, 0.62))),
            Ring((0, 21.8, 11.6), 2.75, 4.5, 0, [("neck", 1.0)], along((0, 0.8, 0.6))), Ring((0, 17.6, 9.0), 3.25, 5.0, 0, [("breast", 0.7), ("neck", 0.3)], along((0, 0.85, 0.5)))], skin)
    head(m, c)
    # Mane: a ridge along the middle of the crest, parted there and falling as far on the left as on the right.
    hair = strands(c)
    spine = [np.array((0, 31.0, 14.9)), np.array((0, 26.6, 10.8)), np.array((0, 21.4, 6.3))]
    bones = [[("head", 0.5), ("crest", 0.5)], [("crest", 0.6), ("neck", 0.4)], [("neck", 1.0)]]
    if near:
        m.lock([p + (0, 0.5, -0.5) for p in spine], [1, 1, 1], hair, bones, depth=1.0)
        m.lock(spine, [2.5, 2.75, 3.0], hair, bones, depth=0.25)
        for i, drop in enumerate((2.25, 3.25, 3.0, 3.75, 3.0, 2.25)):
            t = 0.04 + 0.17 * i
            y, z, wide = 31.0 - 9.6 * t, 14.9 - 8.6 * t, 2.65 + 0.5 * t + 0.1 * (i % 2)
            hang = bones[0] if i == 0 else [("crest", 1.0)] if t < 0.5 else [("neck", 1.0)]
            m.mirrored(lambda: m.box((-wide, y - 0.8 - drop, z - 0.9), (-wide + 0.5, y + 0.3, z + 1.0), hair, hang))  # noqa: B023
    else:
        m.lock([p + (0, -0.7, 0.7) for p in spine], [2.5, 2.75, 3.0], hair, bones, depth=0.6)
    # Tail.
    m.lock([(0, 23.4, -13.2), (0, 22.4, -15.4), (0, 17.4, -16.4), (0, 11.0, -16.9), (0, 7.4, -17.1)], [1.75, 2.75, 3.5, 3.25, 2.0], hair,
           [[("dock", 1.0)], [("dock", 0.5), ("tail", 0.5)], [("tail", 0.4), ("switch", 0.6)], [("switch", 1.0)], [("switch", 1.0)]], depth=0.85)
    m.mirrored(lambda: legs(m, c, skin))


def head(m, c):
    paint, at = head_paint(c), AT["head"]
    lean = lambda lo, hi, bone="head", paint=paint, small=False: m.box(at + lo, at + hi, paint, bone, tilt=(TILT, 0, 0), pivot=at, small=small)  # noqa: E731
    lean((-2.5, -3.0, -1.5), (2.5, 3.0, 6.0))
    lean((-1.75, -2.5, 6.0), (1.75, 1.75, 11.25))
    hair = strands(c, 5)
    lean((-0.9, 3.0, -1.0), (0.9, 3.6, 2.4), paint=hair, small=True)  # forelock
    lean((-0.6, 2.9, 2.4), (0.6, 3.35, 3.9), paint=hair, small=True)
    ear = coat(c, 31)

    def one():
        x, y, z = AT["ear_r"]
        m.box((x - 0.95, y + 0.9, z - 0.7), (x + 0.45, y + 3.9, z + 0.3), ear, "ear_r", tilt=(8, 0, 6), pivot=(x, y, z))
        if m.detail:
            m.box((x - 0.6, y + 1.2, z + 0.2), (x + 0.15, y + 3.3, z + 0.42), lambda p, s: S.tone(c.body, S.lit(p, s, np.full(p.shape[:-1], 0.24))), "ear_r", tilt=(8, 0, 6), pivot=(x, y, z))
    m.mirrored(one)


def legs(m, c, skin):
    hoof = S.leather(c.hoof, 3, 0.46)
    a, s, h = AT["arm_r"], AT["shank_r"], AT["hoof_r"]
    # Front: the shoulder lies on the trunk, the arm hangs from it.
    m.box((-5.75, 13.5, 6.5), (-3.0, 21.5, 12.75), skin, [("breast", 0.65), ("arm_r", 0.35)])
    m.wrap([Ring((-3.2, 15.5, a[2] + 0.1), 2.25, 2.75, 0, "arm_r"), Ring((-3.1, 11.5, a[2] + 0.2), 1.75, 2.0, 0, "arm_r"), Ring((-3.0, s[1] + 0.6, s[2]), 1.5, 1.75, 0, [("arm_r", 0.5), ("shank_r", 0.5)]),
            Ring((-3.0, s[1] - 1.4, s[2]), 1.25, 1.5, 0, "shank_r"), Ring((-3.0, h[1] + 0.9, h[2] + 0.1), 1.25, 1.25, 0, "shank_r"), Ring((-3.0, 2.0, h[2] + 0.5), 1.5, 1.6, 0, "hoof_r")], skin)
    foot(m, hoof, skin, h, "hoof_r")
    # Behind: haunch, gaskin leaning back to the hock, cannon straight down.
    t, g, k, e = AT["thigh_r"], AT["gaskin_r"], AT["cannon_r"], AT["heel_r"]
    m.box((-6.0, 15.0, -13.0), (-3.0, 23.0, -5.25), skin, [("croup", 0.55), ("thigh_r", 0.45)])
    m.wrap([Ring((-3.4, 17.0, -8.6), 2.25, 4.0, 0, "thigh_r"), Ring((-3.3, 14.2, -8.6), 2.0, 3.25, 0, [("thigh_r", 0.5), ("gaskin_r", 0.5)]), Ring((-3.1, 11.6, -11.0), 1.5, 2.0, 0, "gaskin_r"),
            Ring((-3.0, k[1] + 0.4, k[2] - 0.1), 1.35, 1.75, 0, [("gaskin_r", 0.5), ("cannon_r", 0.5)]), Ring((-3.0, k[1] - 1.9, k[2] + 0.1), 1.25, 1.5, 0, "cannon_r"),
            Ring((-3.0, e[1] + 0.9, e[2] + 0.1), 1.25, 1.25, 0, "cannon_r"), Ring((-3.0, 2.0, e[2] + 0.5), 1.5, 1.6, 0, "heel_r")], skin)
    foot(m, hoof, skin, e, "heel_r")


def foot(m, hoof, skin, h, bone):
    m.box((-4.75, 0, h[2] - 1.5), (-1.25, 2.25, h[2] + 2.5), hoof, bone)
    if m.detail:
        m.box((-4.6, 1.75, h[2] - 1.7), (-1.4, 3.4, h[2] + 1.6), skin, bone)


# ---- saddle and bridle

LEATHER, STRAP = S.leather(S.HIDE, 12, 0.5), S.leather(S.DARKHIDE, 14, 0.5)
PADDED = S.quilt(S.LINEN, 4, 0.52)
IRON = S.metal(S.IRON, 5, 0.5)
BRASS = S.metal(S.BRASS, 6, 0.5)


def saddle(m):
    m.part = "saddle"
    seat = [("barrel", 0.75), ("breast", 0.25)]
    m.box((-3.25, 23.2, -4.0), (3.25, 24.6, 4.5), LEATHER, seat)
    m.box((-3.0, 24.4, -4.75), (3.0, 27.0, -3.5), LEATHER, seat)
    m.box((-2.0, 24.4, 4.0), (2.0, 26.75, 5.0), LEATHER, seat)
    if m.detail:
        m.box((-2.6, 26.75, -4.9), (2.6, 27.25, -3.35), BRASS, seat)
        m.box((-1.0, 26.5, 3.9), (1.0, 27.25, 5.2), BRASS, seat)
    m.box((-5.75, 12.25, 2.2), (5.75, 23.6, 3.4), STRAP, seat)  # girth

    def side():
        m.box((-6.1, 17.0, -2.0), (-5.6, 23.7, 3.6), LEATHER, seat)
        m.box((-6.1, 23.2, -2.0), (-3.0, 23.8, 3.6), LEATHER, seat)
        if m.detail:
            m.box((-6.9, 15.2, 1.6), (-6.5, 19.5, 2.2), STRAP, seat)
            m.box((-8.3, 14.25, 0.4), (-5.9, 14.65, 3.0), IRON, seat)
            m.box((-8.3, 14.6, 1.4), (-7.95, 16.4, 2.2), IRON, seat)
            m.box((-6.25, 14.6, 1.4), (-5.9, 16.4, 2.2), IRON, seat)
            m.box((-8.3, 16.3, 1.4), (-5.9, 16.65, 2.2), IRON, seat)
    m.mirrored(side)
    # Breast strap.
    m.box((-4.9, 17.5, 13.0), (4.9, 18.75, 15.1), STRAP, "breast", small=True)
    m.mirrored(lambda: m.box((-6.0, 17.5, 3.0), (-5.5, 18.75, 14.0), STRAP, "breast", small=True))
    bridle(m)
    m.part = "body"


def bridle(m):
    at = AT["head"]
    lean = lambda lo, hi, paint=STRAP: m.box(at + np.array(lo), at + np.array(hi), paint, "head", tilt=(TILT, 0, 0), pivot=at, small=True)  # noqa: E731
    lean((-2.05, -2.8, 7.2), (2.05, 2.05, 8.0))   # noseband
    lean((-2.8, -3.3, 0.0), (2.8, 3.3, 0.8))      # behind the ears and round the throat
    lean((-2.8, 1.6, 0.8), (2.8, 3.3, 1.4))       # brow

    def side():
        lean((-2.8, -1.2, 0.8), (-2.45, -0.5, 6.0))
        lean((-2.1, -1.6, 6.0), (-1.7, -0.9, 7.4))
        lean((-2.35, -2.1, 7.2), (-1.95, -1.1, 8.2), BRASS)
    m.mirrored(side)


def reins(m):
    """From the bit to the rider's left fist, or to the pommel when nobody holds them."""
    m.part = "reins"
    bit = AT["head"] + NOD @ np.array([-2.2, -1.6, 7.7])
    # Halfway they hang a little.
    hand = np.array([-0.5, 27.0, 5.0])
    middle = (bit + hand) / 2 + [-1.6, -2.4, 0]
    m.mirrored(lambda: m.lock([bit, middle, hand], [0.55, 0.55, 0.55], STRAP, [[("head", 1.0)], [("head", 0.35), ("neck", 0.25), ("breast", 0.4)], [("breast", 1.0)]], depth=0.4, small=True))
    m.part = "body"


# ---- colours

def trunk_cloth(livery, trim=True, low=6.0):
    """Cloth over a horse: parted in the livery's way, signs on haunch and shoulder, a border at the hem."""
    def f(p, s):
        side = abs(s.n[0]) > 0.7
        up = abs(s.n[1]) > 0.7
        u = p[..., 2] * -np.sign(s.n[0] or 1) if side else p[..., 0]
        v = p[..., 2] if up else 20 - p[..., 1]
        fold = 0.5 + 0.22 * (1 - np.abs(2 * noise(p, (1.6, 8, 1.6), 3) - 1) - 0.62) + 0.12 * (noise(p, (4, 9, 4), 5) - 0.5)
        second = H.parted(livery, u, v)
        light = S.lit(p, s, fold)
        out = np.where(second[..., None], S.tone(livery.second, light), S.tone(livery.field, light))
        if side:
            for z in (-9.5, 9.0):
                a, b = (p[..., 2] - z) * -np.sign(s.n[0]), 17.0 - p[..., 1]
                ring = np.hypot(a, b)
                out = np.where((ring < 4.4)[..., None], S.tone(livery.field, light), out)
                out = np.where(((ring >= 3.9) & (ring < 4.4))[..., None], S.tone(livery.sign, light + 0.06), out)
                out = np.where(H.sign(livery, a, b, 6.5)[..., None], S.tone(livery.sign, light + 0.14), out)
        if trim:
            hem = p[..., 1] < low + 1.0
            out = np.where(hem[..., None], S.tone(livery.sign, light + 0.05 + 0.12 * ((np.floor(u) % 2) - 0.5)), out)
        return out
    return f


def blanket(m, livery):
    """Under the saddle, for everybody who rides for somebody."""
    m.part = "blanket"
    paint = trunk_cloth(livery, low=14.5)
    seat = [("barrel", 0.75), ("breast", 0.25)]
    m.box((-5.85, 23.25, -5.5), (5.85, 23.85, 6.0), paint, seat)
    m.mirrored(lambda: m.box((-6.05, 14.5, -5.5), (-5.6, 23.8, 6.0), paint, seat))
    if m.detail:
        tassel = S.cloth(livery.sign, 0.5, 3, 0.52)
        m.mirrored(lambda: [m.box((-6.05, 13.4, z - 0.3), (-5.65, 14.5, z + 0.3), tassel, seat) for z in (-5.0, -2.7, -0.4, 1.9, 4.2)])
    m.part = "body"


def trapper(m, livery, armour=None):
    """Covers the whole horse but for the head and what the legs need. The hem swings with them."""
    m.part = "trapper"
    paint = armour or trunk_cloth(livery)
    n = 7
    fr = along((0, 0, 1))
    m.box((-5.75, 23.3, -14.2), (5.75, 23.95, -5.4), paint, "croup")
    m.box((-5.75, 23.3, 5.9), (5.75, 23.95, 10.0), paint, "breast")

    def flank(z0, z1, top, low, trunk, leg):
        rows = np.linspace(top, low, 5 if m.detail else 2)
        cols = np.linspace(z0, z1, n if m.detail else 2)
        grid, bones = [], []
        for i, y in enumerate(rows):
            t = (top - y) / (top - low)
            grid.append([(-6.3 - 0.9 * t ** 2 - (0.18 * (j % 2) if m.detail else 0) * t, y, z) for j, z in enumerate(cols)])
            w = 0.42 * t
            bones.append([[(trunk, 1 - w), (leg, w)]] * len(cols))
        # Seen from behind the wearer's right comes first; on a flank that is the front.
        m.sheet([row[::-1] for row in grid], [b[::-1] for b in bones], paint)

    def side():
        flank(-14.2, -5.4, 23.9, 6.0, "croup", "thigh_r")
        flank(5.0, 13.6, 23.9, 6.0, "breast", "arm_r")
    m.mirrored(side)
    # Across the breast, short enough for the knees.
    rows = [(23.0, 14.4), (18.5, 15.1), (13.5, 15.5)]
    m.sheet([[(x, y, z) for x in (6.3, 3, 0, -3, -6.3)] for y, z in rows], [[[("breast", 1.0)]] * 5] * 3, paint)
    m.sheet([[(x, y, z) for x in (-6.3, -3, 0, 3, 6.3)] for y, z in ((23.9, -14.3), (17, -14.9), (10.5, -15.4))], [[[("croup", 1.0)]] * 5] * 3, paint)
    # Neck.
    m.wrap([Ring((0, 29.0, 16.6), 2.75, 3.5, 0, [("crest", 0.7), ("head", 0.3)], along((0, 0.8, 0.6))), Ring((0, 26.0, 14.3), 3.0, 4.25, 0, [("neck", 0.4), ("crest", 0.6)], along((0, 0.78, 0.62))),
            Ring((0, 21.8, 11.3), 3.4, 5.1, 0, [("neck", 1.0)], along((0, 0.8, 0.6))), Ring((0, 18.6, 9.4), 4.0, 5.6, 0, [("breast", 0.7), ("neck", 0.3)], along((0, 0.85, 0.5)))], paint, caps=(True, False))
    m.part = "body"


def chanfron(m, livery):
    """Steel for the face, and for the crest of the neck."""
    m.part = "steel"
    at = AT["head"]
    steel = S.over(S.metal(S.STEEL, 7, 0.5), (lambda p, s: H.sign(livery, on_head(p)[..., 0], 3.2 - on_head(p)[..., 2], 3.6) & (float((NOD.T @ s.n)[1]) > 0.7), livery.sign[4]))
    rim = S.metal(S.BRASS, 8, 0.5)
    lean = lambda lo, hi, paint=steel, small=False: m.box(at + np.array(lo), at + np.array(hi), paint, "head", tilt=(TILT, 0, 0), pivot=at, small=small)  # noqa: E731
    lean((-2.6, 3.0, -0.6), (2.6, 3.5, 6.4))
    lean((-1.9, 1.7, 6.2), (1.9, 2.3, 10.2))
    lean((-1.95, 1.6, 9.9), (1.95, 2.4, 10.4), rim, True)

    def side():
        lean((-2.95, 2.3, -0.6), (-2.5, 3.4, 6.4))
        lean((-2.95, -1.0, -0.8), (-2.5, 3.4, 1.2))
        lean((-3.0, 2.1, 1.2), (-2.55, 2.5, 5.0), rim, True)
    m.mirrored(side)
    for k, (y, z, bone) in enumerate(((31.6, 13.6, [("crest", 0.6), ("head", 0.4)]), (28.7, 11.0, "crest"), (25.6, 8.6, "neck"))):
        m.box((-1.9, y - 1.7, z - 1.0), (1.9, y + 1.5, z + 1.6), steel if k else steel, bone, tilt=(-38, 0, 0))
    m.part = "body"


# ---- together

def finished(m, per_pixel=1):
    p, pic, _ = F.finish(m, per_pixel)
    return p, pic


def horse(coat, detail=1):
    m = F.Figure(detail)
    body(m, COATS[coat])
    saddle(m)
    reins(m)
    return m


def barding(name, detail=1):
    m = F.Figure(detail)
    livery = H.LIVERIES[name]
    # The body beneath throws its shadow but is not drawn.
    m.part = "ghost"
    m.box((-5.4, 12.6, -13.6), (5.4, 23.2, 13.8), STRAP, "barrel")
    m.part = "body"
    blanket(m, livery)
    scales = S.scales(S.BRASS, 3, 0.44, edge=S.BRASS) if livery.people == "celestine" else None
    trapper(m, livery, scaled(livery, scales) if scales else None)
    chanfron(m, livery)
    return m


def scaled(livery, scales):
    """The cataphracts' horses wear bronze instead of cloth, with a purple hem."""
    hem = trunk_cloth(livery)

    def f(p, s):
        return np.where((p[..., 1] < 9.0)[..., None], hem(p, s), scales(p, s))
    return f


def model(coat=0, tack=True, livery=None, parts=("body", "saddle", "reins", "blanket")):
    m = horse(coat)
    if not tack:
        m.faces = [f for f in m.faces if f.part == "body"]
    p, pic = finished(m)
    return (m, p, pic) if livery is None else (m, p, pic, *dressed(livery))


def dressed(livery):
    b = barding(livery)
    p, pic = finished(b)
    return b, p, pic


class Floor:
    __slots__ = ("v", "part", "uv", "lift")

    def __init__(self, v, uv):
        self.v, self.part, self.uv, self.lift = v, "floor", uv, 0


def floor():
    p = np.array([[-20, 0, -30], [-20, 0, 40], [20, 0, 40], [20, 0, -30]], float)
    pic = np.zeros((4, 4, 4), np.uint8)
    pic[:] = (86, 100, 70, 255)
    return p, [Floor([0, 1, 2, 3], [(0, 0), (0, 4), (4, 4), (4, 0)])], pic


def look(path):
    shots = []
    for i in range(len(COATS)):
        m, p, pic = model(i, tack=i % 2 == 0)
        shots.append(F.draw([floor(), (p, m.faces, pic)], (420, 400), yaw=118 if i % 4 < 2 else 40, pitch=10, zoom=9.5, centre=(0, 17, 3)))
    for i, name in enumerate(H.LIVERIES):
        m, p, pic, b, q, cloth = model((i * 3 + 1) % 8, livery=name)
        full = i % 2 == 0
        hidden = ("ghost", "open") + (("blanket",) if full else ("trapper", "steel"))
        shots.append(F.draw([floor(), (p, [f for f in m.faces], pic), (q, [f for f in b.faces if not f.part.startswith(hidden)], cloth)], (420, 400), yaw=62, pitch=12, zoom=9.5, centre=(0, 17, 3)))
    sheet = Image.new("RGB", (420 * 5, 400 * 3))
    for k, s in enumerate(shots):
        sheet.paste(s, (k % 5 * 420, k // 5 * 400))
    sheet.save(path)


def write():
    OUT.mkdir(parents=True, exist_ok=True)
    pictures = OUT.parent / "textures/entity/horse"
    pictures.mkdir(parents=True, exist_ok=True)

    def both(build, name, variants):
        meshes, sizes = [], set()
        for detail, per in ((1, 1), (0, 1)):
            for i, v in enumerate(variants):
                m = build(v, detail)
                p, pic = finished(m, per)
                if i == 0:
                    meshes.append((m, p, (pic.shape[1], pic.shape[0])))
                sizes.add((detail, pic.shape))
                Image.fromarray(pic).save(pictures / f"{name}_{v}{'' if detail else '_far'}.png")
        if len(sizes) != 2:
            raise ValueError(f"the pictures of {name} do not fit one mesh: {sizes}")
        F.write(OUT / f"{name}.json", meshes)
        print(name, [(len(m.faces), size) for m, _, size in meshes])
    both(horse, "horse", range(len(COATS)))
    both(barding, "barding", list(H.LIVERIES))


if __name__ == "__main__":
    look(sys.argv[1]) if len(sys.argv) > 1 else write()
