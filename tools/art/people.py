#!/usr/bin/env python3
"""Builds DYNASTY's people: a body, what it wears and a painted texture for every look.

    python3 tools/art/people.py                          # write all looks for the game
    python3 tools/art/people.py preview.png [role ...]   # and draw them
    python3 tools/art/people.py --only role ...          # write some

A look is a recipe: it takes a Body and puts clothes on it. Clothes follow the body's own outline, a little further out, so
they fit whoever wears them. See figure.py for how shapes, skin weights and textures come about, and stuff.py for the paints.
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import stuff as S  # noqa: E402
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Figure, Ring, draw, finish, mix, skin, write  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"

# The outline of a grown man: height, half width, half depth, how far ahead.
TRUNK = [(23.8, 1.9, 1.7, -0.2), (23.1, 3.3, 2.0, -0.15), (22.3, 4.3, 2.35, 0), (20.4, 4.5, 2.7, 0.1), (18.6, 4.15, 2.5, 0.1), (16.6, 3.65, 2.2, 0),
         (14.6, 3.4, 2.05, 0), (12.8, 3.65, 2.15, 0), (11.4, 3.95, 2.3, 0), (10.0, 3.95, 2.25, 0)]
# Height, half width, half depth, how far out the middle lies.
ARM = [(22.9, 1.1, 1.3, 5.1), (22.3, 1.75, 1.8, 5.5), (21.1, 2.0, 2.0, 5.8), (19.4, 1.75, 1.85, 5.95), (17.9, 1.5, 1.65, 6), (17.0, 1.45, 1.6, 6),
       (16.1, 1.6, 1.7, 6), (14.9, 1.45, 1.5, 6), (13.5, 1.05, 1.15, 6), (13.0, 1.0, 1.1, 6)]
LEG = [(12.2, 1.95, 2.2, 1.95, 0), (10.5, 2.0, 2.3, 2, 0), (8.2, 1.8, 2.05, 2.05, 0), (6.7, 1.6, 1.75, 2.05, 0.05), (6.0, 1.52, 1.68, 2.05, 0.1),
       (5.2, 1.5, 1.65, 2.05, 0), (4.2, 1.6, 1.85, 2.05, -0.15), (2.6, 1.25, 1.4, 2.05, -0.1), (1.6, 1.1, 1.25, 2.05, 0)]
HEAD = [(32.1, 1.9, 2.1, -0.25), (31.6, 2.9, 3.1, -0.2), (30.6, 3.45, 3.7, -0.1), (29.3, 3.6, 3.85, 0), (28.2, 3.55, 3.7, 0), (26.7, 3.4, 3.6, 0.1),
        (25.3, 2.95, 3.35, 0.35), (24.2, 2.15, 2.75, 0.75), (23.7, 1.5, 1.6, 0.9)]


def along(profile, y):
    """The outline at a height."""
    if y >= profile[0][0]:
        return profile[0][1:]
    for (y0, *a), (y1, *b) in zip(profile, profile[1:]):
        if y >= y1:
            t = (y0 - y) / (y0 - y1)
            return tuple(mix(p, q, t) for p, q in zip(a, b))
    return profile[-1][1:]


def smooth(t):
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


def between(y, high, low, upper, lower):
    """Bones around a joint: all of the upper one above, all of the lower one below."""
    t = smooth((high - y) / (high - low))
    return [(upper, 1 - t), (lower, t)] if 0 < t < 1 else [(lower if t else upper, 1.0)]


def trunk_bones(y):
    if y > 23.4:
        return [("chest", 0.6), ("neck", 0.4)]
    if y > 14.5:
        return between(y, 18.6, 15.4, "chest", "torso")
    return between(y, 13.4, 11.4, "torso", "hips")


def arm_bones(y):
    if y > 22.6:
        return [("arm_r", 0.55), ("chest", 0.45)]
    if y > 15:
        return between(y, 18.1, 15.9, "arm_r", "forearm_r")
    return between(y, 13.9, 12.9, "forearm_r", "hand_r")


def leg_bones(y):
    if y > 8:
        return between(y, 13.0, 9.8, "hips", "leg_r")
    if y > 3:
        return between(y, 7.2, 4.9, "leg_r", "shin_r")
    return between(y, 2.4, 1.2, "shin_r", "foot_r")


class Body(Figure):
    """A person to dress. Widths scale the outline; `bust` rounds a woman's chest; `stoop` is for the old."""

    def __init__(self, detail=1, shoulders=1.0, chest=1.0, waist=1.0, hips=1.0, depth=1.0, arms=1.0, legs=1.0, head=1.0, jaw=1.0, bust=0.0, belly=0.0):
        super().__init__(detail)
        self.kind = dict(shoulders=shoulders, chest=chest, waist=waist, hips=hips, depth=depth, arms=arms, legs=legs, head=head, jaw=jaw, bust=bust, belly=belly)
        k = self.kind
        self.trunk_outline = []
        for y, a, b, z in TRUNK:
            w = shoulders if y > 21.5 else mix(chest, shoulders, (y - 18.6) / 3) if y > 18.6 else mix(waist, chest, max(0, y - 14.6) / 4) if y > 14.6 else mix(hips, waist, max(0, y - 11.4) / 3.2)
            front = k["bust"] * np.exp(-((y - 19.6) / 1.5) ** 2) + k["belly"] * np.exp(-((y - 14.6) / 2.6) ** 2)
            self.trunk_outline.append((y, a * w, b * depth + front / 2, z + front / 2))
        self.arm_outline = [(y, a * arms, b * arms, x - 1 + shoulders) for y, a, b, x in ARM]
        self.leg_outline = [(y, a * legs, b * legs, x, z) for y, a, b, x, z in LEG]
        self.head_outline = [(y, a * head * (jaw if y < 26 else 1), b * head, z) for y, a, b, z in HEAD]

    def trunk_outline_width(self, y):
        """Half the width and depth of the trunk, for what lies over it."""
        a, b, _ = along(self.trunk_outline, y)
        return a, b

    def heights(self, profile, top, bottom, extra=()):
        inner = [q[0] for q in profile if bottom + 0.25 < q[0] < top - 0.25]
        if not self.detail:
            inner = inner[1::3]
        return sorted({top, bottom, *inner, *extra}, reverse=True)

    # ---- parts of a body, and clothes along them; `grow` may depend on the height

    def trunk(self, top, bottom, paint, grow=0.0, cut=0.3, caps=(False, False), keep=None, extra=(), shift=0.0):
        g = grow if callable(grow) else lambda y: grow
        rings = []
        for y in self.heights(self.trunk_outline, top, bottom, extra):
            a, b, z = along(self.trunk_outline, y)
            rings.append(Ring((0, y, z + shift), a + g(y), b + g(y), cut, trunk_bones(y)))
        return self.loft(rings, paint, caps, keep)

    def arm(self, top, bottom, paint, grow=0.0, cut=0.32, caps=(False, False), extra=(), hang=0.0):
        """The right arm; wrap it in `mirrored` for both. `hang` lets a wide sleeve sag."""
        g = grow if callable(grow) else lambda y: grow
        old, self.group = self.group, "arm"
        rings = []
        for y in self.heights(self.arm_outline, top, bottom, extra):
            a, b, x = along(self.arm_outline, y)
            rings.append(Ring((-x, y, -hang * smooth((17 - y) / 4)), a + g(y), b + g(y) + hang * smooth((17 - y) / 4), cut, arm_bones(y)))
        self.loft(rings, paint, caps)
        self.group = old
        return self

    def leg(self, top, bottom, paint, grow=0.0, cut=0.32, caps=(False, False), extra=()):
        g = grow if callable(grow) else lambda y: grow
        rings = []
        for y in self.heights(self.leg_outline, top, bottom, extra):
            a, b, x, z = along(self.leg_outline, y)
            rings.append(Ring((-x, y, z), a + g(y), b + g(y), cut, leg_bones(y)))
        return self.loft(rings, paint, caps)

    def skirt(self, top, bottom, paint, grow=0.35, flare=0.6, cut=0.3, stiff=0.0, keep=None, inside=None, front=0.0):
        """Cloth around both legs. Every corner follows the leg it hangs over."""
        def hang(p):
            t = smooth((12.2 - p[1]) / 5.5) * (0.92 - stiff)
            r = smooth(0.5 - p[0] / 4.2)
            return [("hips", 1 - t), ("leg_r", t * r), ("leg_l", t * (1 - r))]
        rings = []
        n = max(2, round((top - bottom) / (2.4 if self.detail else 5)) + 1)
        for i in range(n):
            y = mix(top, bottom, i / (n - 1))
            a, b, z = along(self.trunk_outline, max(y, 11.4))
            t = max(0.0, (12 - y) / 6)
            rings.append(Ring((0, y, z + front * t), a + grow + flare * t, b + grow + flare * t * 1.15, cut, hang))
        self.loft(rings, paint, (False, False), keep)
        # The far side of the cloth, seen from below or through a slit.
        self.loft([Ring(r.at, r.a - 0.12, r.b - 0.12, r.cut, r.bones) for r in rings][::-1], inside or paint, (False, False),
                  keep and (lambda k, s: keep(n - 2 - k, s)))
        return self

    def crown(self, top, bottoms, paint, grow=0.4, cut=0.34, cap=True, shift=(0, 0), rows=None):
        """A cover for the head that reaches down differently on every side: hair, hoods, coifs. `bottoms` by side."""
        ys = sorted({top, *bottoms.values(), *(rows or (31.6, 30.6))}, reverse=True)
        ys = [y for y in ys if y <= top]
        g = grow if callable(grow) else lambda y: grow
        rings = []
        for y in ys:
            # Below the ears the skull is hidden: cloth and hair fall straight down from it.
            a, b, z = along(self.head_outline, max(y, 26.9))
            if y > 32.1:
                k = 1 - 0.35 * (y - 32.1)
                a, b = a * k, b * k
            rings.append(Ring((shift[0], y, z + shift[1]), a + g(y), b + g(y), cut, "head" if y > 24.6 else [("head", 0.6), ("chest", 0.4)]))
        low = {s: bottoms.get(s, 99) for s in range(8)}
        return self.loft(rings, paint, (cap, False), lambda k, s: ys[k + 1] >= low[s] - 1e-6)


# ---- faces

EYE = ("kkkk",
       "wIIw",
       "wiiw")


def face(m, tint, eyes, brow, seed=0, old=0, scar=None, woman=False, grim=0.0, stubble=None, freckles=False, smile=False, blood=False, lips=None, warpaint=None):
    """Head, nose, ears, neck and lids, with a face painted on. Eyes are four texels wide, brows sit on a ridge."""
    y = 28.0
    dark, deep = S.tone(tint, np.array(0.3)), S.tone(tint, np.array(0.16))
    light = S.tone(tint, np.array(0.86))
    white = np.array([236, 230, 216.0]) if not old else np.array([222, 210, 190.0])
    eyes = np.array(eyes, float)
    lash = S.tone(brow, np.array(0.12)) * 0.8
    skin = S.flesh(tint, seed)
    rose = np.array([196, 84, 72.0])
    lip = lips if lips is not None else S.tone(tint, np.array(0.40)) * 0.72 + rose * (0.34 if woman else 0.18)

    def blend(colour, k):
        return lambda p, s: skin(p, s) * (1 - k) + np.asarray(colour, float) * k
    hollow = lambda p, s: (s.n[2] > 0.2) & (np.abs(np.abs(p[..., 0]) - 2.9) < 0.6) & (p[..., 1] < 26.6) & (p[..., 1] > 24.9)  # noqa: E731
    cheek = lambda p, s: (s.n[2] > 0.2) & (np.abs(np.abs(p[..., 0]) - 2.25) < 0.8) & (p[..., 1] < 27.0) & (p[..., 1] > 26.0)  # noqa: E731
    bone = lambda p, s: (s.n[2] > 0.2) & (np.abs(np.abs(p[..., 0]) - 2.6) < 0.8) & (p[..., 1] < 27.5) & (p[..., 1] >= 27.0)  # noqa: E731
    layers = [
        (cheek, blend(rose, 0.22 if woman else 0.12)), (bone, blend(light, 0.4)),
        (S.ahead(-0.5, 0.5, 23.9, 24.5), blend(light, 0.16)),
        # Sockets, then eyes.
        (lambda p, s: (s.n[2] > 0.2) & (np.abs(np.abs(p[..., 0]) - 1.5) < 1.26) & (p[..., 1] >= y - 1.5) & (p[..., 1] < y + 1.0), blend(dark, 0.34 if not woman else 0.18)),
        *S.picture(EYE, 0.5, y + 0.5, {"k": lash, "w": white, "I": eyes * 0.62, "i": eyes}, mirror=True),
        # A spark in each eye, on the same side: that is what makes it look at you.
        (S.stamp(("x",), -2.0, y, letter="x"), np.array([250, 250, 246.0])), (S.stamp(("x",), 1.0, y, letter="x"), np.array([250, 250, 246.0])),
        (S.ahead(-1.0, 1.0, 25.0, 25.5), lip), (S.ahead(-0.5, 0.5, 24.5, 25.0), blend(light, 0.14)),
        (S.ahead(-1.0, 1.0, 25.5, 26.0), blend(dark, 0.3)),
    ]
    if woman:
        layers += [(S.ahead(-0.5, 0.5, 24.5, 25.0), lip * 0.6 + light * 0.4), (S.stamp(("x",), 2.5, y + 1.0, mirror=True, letter="x"), lash)]
    else:
        layers += [(hollow, blend(dark, 0.42 if old or grim else 0.26))]
    high = y + 1.0
    if woman:
        layers += [(S.stamp((".xxxx",), 0.5, high + 0.5, mirror=True, letter="x"), S.tone(brow, np.array(0.4)))]
    elif grim:
        layers += [(S.stamp(("..xxx", "xxxx.", "xx..."), 0.5, high + 1.0, mirror=True, letter="x"), S.tone(brow, np.array(0.3)))]
    else:
        layers += [(S.stamp((".xxxx", "x...x"), 0.5, high + 1.0, mirror=True, letter="x"), S.tone(brow, np.array(0.34)))]
    if smile:
        layers += [(S.stamp(("x",), 1.0, 26.0, mirror=True, letter="x"), lip)]
    if old:
        crease = blend(deep, 0.34)
        layers += [(S.ahead(-1.5, 1.5, 30.5, 31.0), crease), (S.stamp(("x", ".x", ".x"), 1.0, 26.5, mirror=True, letter="x"), crease),
                   (S.stamp(("xxx",), 1.0, y - 1.0, mirror=True, letter="x"), crease), (S.stamp(("x", ".", "x"), 3.0, y + 0.5, mirror=True, letter="x"), crease)]
    if freckles:
        layers += [(lambda p, s: cheek(p, s) & ((np.floor(p[..., 0] * 2).astype(int) + np.floor(p[..., 1] * 2).astype(int)) % 2 == 0), blend(np.array([150, 82, 48.0]), 0.4))]
    if stubble is not None:
        layers.insert(0, (lambda p, s: (p[..., 1] < 26.1) & (p[..., 2] > -0.6) & (s.n[1] < 0.8), lambda p, s: skin(p, s) * 0.62 + S.tone(stubble, np.full(p.shape[:-1], 0.3)) * 0.38))
    if warpaint is not None:
        layers += warpaint
    if scar is not None:
        x = scar
        layers += [(S.stamp(("x..", "x..", ".x.", ".x.", "..x", "..x", "..x"), x, 30.0, letter="x"), blend(np.array([226, 140, 124.0]), 0.75))]
    if blood:
        layers += [(S.stamp(("xx", "x.", "x.", "x."), 1.5, 31.0, letter="x"), np.array([110, 18, 16.0]))]
    paint = S.over(skin, *layers)

    rings = [Ring((0, q, z), a, b, 0.34 if q > 24.5 else 0.42, "head") for q, a, b, z in m.head_outline]
    if not m.detail:
        rings = [rings[i] for i in (1, 3, 6, 7)]
    m.loft(rings, paint)
    # The nose: a ridge between the eyes, a tip and the shadow under it.
    ahead = along(m.head_outline, 27)[1] + along(m.head_outline, 27)[2]
    big = 0.8 if woman else 1.15 if old else 1.0
    nose = S.over(S.flesh(tint, seed + 1, 0.66), (lambda p, s: s.n[1] < -0.5, deep), (lambda p, s: (p[..., 1] < 26.6) & (s.n[2] > 0.4), blend(rose, 0.16)))
    m.loft([Ring((0, 28.6, ahead - 0.15), 0.34, 0.3, 0.2, "head"), Ring((0, 27.2, ahead + 0.12 * big), 0.5, 0.55, 0.2, "head"), Ring((0, 26.3, ahead + 0.26 * big), 0.78 * big, 0.66 * big, 0.25, "head"),
            Ring((0, 25.95, ahead + 0.1), 0.6 * big, 0.5, 0.2, "head")], nose)
    # The ridge of the brow.
    if not woman:
        m.loft([Ring((0, 30.2, ahead - 0.45), 2.3, 0.4, 0.2, "head"), Ring((0, 29.45, ahead - 0.1), 2.55, 0.45, 0.2, "head"), Ring((0, 29.05, ahead - 0.35), 2.4, 0.4, 0.2, "head")], paint, small=True)
    ear = S.over(S.flesh(tint, seed + 2, 0.56), (lambda p, s: (abs(s.n[0]) > 0.6) & (np.abs(p[..., 1] - 27.6) < 0.55) & (np.abs(p[..., 2] + 0.35) < 0.4), deep))

    def ears():
        x = along(m.head_outline, 27.8)[0]
        m.loft([Ring((-x - 0.12, 28.9, -0.5), 0.3, 0.7, 0.3, "head"), Ring((-x - 0.32, 28.2, -0.45), 0.36, 0.95, 0.3, "head"), Ring((-x - 0.12, 26.8, -0.15), 0.26, 0.5, 0.3, "head")], ear, small=True)
    seen = len(m.faces)
    m.mirrored(ears)
    m.ears = m.faces[seen:]
    thick = 1.45 if woman else 1.85
    m.loft([Ring((0, 25.0, -0.4), thick, thick, 0.32, "head"), Ring((0, 23.6, -0.35), thick, thick, 0.32, [("neck", 0.5), ("chest", 0.5)]), Ring((0, 22.6, -0.25), thick * 1.25, thick * 1.1, 0.32, "chest")],
           S.flesh(tint, seed + 3, 0.5), (False, False))
    if m.detail:
        m.part = "blink"
        lid = S.over(S.flesh(tint, seed, 0.48), (S.band(y - 1.0, y - 0.5), lash))
        m.mirrored(lambda: m.box((-2.75, y - 1.0, ahead - 0.5), (-0.75, y + 0.5, ahead + 0.14), lid, "head"))
        m.part = "speak"
        m.box((-1.0, 24.5, ahead - 0.6), (1.0, 25.5, ahead + 0.2), S.over(S.plain((58, 14, 16)), (S.band(25.2, 25.6), np.array([214, 200, 180.0]))), "head")
        m.part = "body"
    return m


# ---- hands

def hands(m, tint, seed=0, glove=None):
    """A fist around a grip and an open hand; the game shows the one that fits."""
    base = glove or S.flesh(tint, seed + 5, 0.6)
    big = m.kind["arms"] * (1.1 if glove else 1.0)
    gaps = lambda p, s: ((p[..., 2] + 1.35) % 0.68 < 0.16)  # noqa: E731
    deep = (lambda p, s: base(p, s) * 0.62)
    old, m.group = m.group, "arm"

    def both():
        m.part = "fist_r"
        fist = S.over(base, (lambda p, s: gaps(p, s) & (p[..., 1] < 13.3) & ((s.n[0] < -0.5) | (s.n[1] < -0.5)), deep))
        m.loft([Ring((-6, 14.0, 0), 1.0 * big, 1.12 * big, 0.3, "hand_r"), Ring((-6.05, 13.3, 0), 1.22 * big, 1.36 * big, 0.24, "hand_r"), Ring((-6.05, 12.4, 0), 1.25 * big, 1.4 * big, 0.24, "hand_r"),
                Ring((-5.95, 11.8, 0), 0.95 * big, 1.3 * big, 0.2, "hand_r")], fist)
        m.loft([Ring((-4.95, 13.5, 0.5), 0.42, 0.45, 0.2, "hand_r"), Ring((-4.75, 12.7, 1.0), 0.45, 0.5, 0.2, "hand_r"), Ring((-5.3, 12.0, 1.35), 0.5, 0.36, 0.2, "hand_r")], base, small=True)
        m.part = "open_r"
        m.loft([Ring((-6, 13.9, 0), 0.85 * big, 1.1 * big, 0.3, "hand_r"), Ring((-6.05, 12.9, 0), 0.72 * big, 1.32 * big, 0.3, "hand_r"), Ring((-6.05, 11.7, 0), 0.62 * big, 1.32 * big, 0.25, "hand_r")], base, (True, False))
        fingers = S.over(base, (lambda p, s: gaps(p, s) & (abs(s.n[0]) > 0.5), deep))
        m.loft([Ring((-6.05, 11.7, 0), 0.62 * big, 1.32 * big, 0.25, "hand_r"), Ring((-5.9, 10.7, 0.05), 0.5 * big, 1.22 * big, 0.25, "hand_r"), Ring((-5.5, 9.8, 0.1), 0.4 * big, 1.0 * big, 0.25, "hand_r")], fingers, (False, True))
        m.loft([Ring((-5.8, 13.2, 1.2), 0.42, 0.45, 0.25, "hand_r"), Ring((-5.55, 12.2, 1.75), 0.4, 0.42, 0.25, "hand_r"), Ring((-5.3, 11.2, 1.75), 0.3, 0.32, 0.25, "hand_r")], base, small=True)
        m.part = "body"
    m.mirrored(both)
    m.group = old
    return m


# ---- hair and beards

def cover_ears(m):
    m.faces = [f for f in m.faces if not any(f is e for e in getattr(m, "ears", ()))]
    m.ears = []
    return m


def short_hair(m, colours, seed=0, part=1, thick=0.4, nape=25.8, sides=28.4, bald=False, hat=False):
    """Cropped at the sides, longer on top and swept to one side. Under a hat only what looks out from it."""
    h = S.hair(colours, seed)
    if bald:
        m.crown(29.6, {LEFT: 27.6, RIGHT: 27.6, BACK_L: 26.4, BACK_R: 26.4, BACK: 26.0}, h, thick * 0.8, cap=False, rows=(28.4,))
        return m
    m.crown(32.7, {FRONT: 30.6, FRONT_L: 30.6, FRONT_R: 30.6, LEFT: sides, RIGHT: sides, BACK_L: nape + 0.6, BACK_R: nape + 0.6, BACK: nape}, h, thick)
    if hat:
        for x, long in ((-2.4, 1.1), (-1.2, 0.7), (0.1, 0.9), (1.3, 1.2), (2.4, 1.0)):
            m.lock([(x, 30.6, 3.2), (x + 0.2 * part, 30.1, 3.75), (x + 0.6 * part, 29.9 - long * 0.7, 3.8)], [0.7, 0.75, 0.08], h, "head", 0.4, small=True)
    # The top is combed over from the parting: broad locks from the crown to the brow, each a little higher than the last.
    for i, (x, long, wide) in enumerate(((-2.5, 0.7, 0.8), (-1.25, 1.35, 1.0), (0.15, 1.5, 1.05), (1.5, 1.15, 0.95), (2.65, 1.5, 0.7)) if not hat else ()):
        x = x * part
        lift = 0.28 * (4 - i) / 4
        back = max(-2.5, min(2.5, x - 1.5 * part))
        m.lock([(back, 31.7 + lift, -2.2), (back, 32.5 + lift, -0.9), (max(-2.9, min(2.9, x - 0.9 * part)), 32.75 + lift, 1.2), (x - 0.2 * part, 32.0 + lift, 3.25), (x + 0.35 * part, 31.2, 4.0), (x + 0.75 * part, 31.0 - long * 0.75, 3.95)],
               [0.3, 0.9 * wide, 1.05 * wide, wide, 0.75 * wide, 0.08], h, "head", 0.42, small=True)
    # Behind the crown it falls back.
    for x, end in ((-2.2, 29.4), (-0.75, 28.6), (0.8, 28.8), (2.25, 29.5)) if not hat else ():
        m.lock([(x * 0.7, 32.7, -1.0), (x * 0.95, 32.0, -3.0), (x * 1.05, 30.4, -4.05), (x, end, -4.15)], [1.0, 1.1, 0.95, 0.12], h, "head", 0.4, small=True)
    for x in (-1.8, -0.6, 0.6, 1.8):
        m.lock([(x, 27.6, -3.6), (x, 26.2, -3.8), (x * 0.97, 25.0 + 0.2 * abs(x), -3.55)], [0.68, 0.62, 0.08], h, "head", 0.35, small=True)

    def temples():
        m.lock([(-3.5, 30.2, 1.9), (-3.62, 28.6, 1.75), (-3.5, 27.2, 1.6)], [0.75, 0.55, 0.12], h, "head", 0.45, small=True, side=(0, 0, 1))
    m.mirrored(temples)
    return m


def long_hair(m, colours, seed=0, length=20.5, part=1, tied=False, braid=False, fringe=True, curtains=True):
    """Falls over shoulders and back; or is gathered into a tail or a braid that swings."""
    h = S.hair(colours, seed)
    low = 25.4 if tied or braid else 24.4
    m.crown(32.75, {FRONT: 30.9, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 26.4, RIGHT: 26.4, BACK_L: low, BACK_R: low, BACK: low}, h, 0.5, rows=(31.6, 30.6, 28.2))
    z = 3.75
    if fringe:
        for x, long, lean in ((-2.6, 2.6, -0.5), (-1.3, 1.7, -0.6), (0.3, 1.5, 0.8), (1.6, 1.9, 1.0), (2.8, 2.8, 0.5)):
            x, lean = x * part, lean * part
            m.lock([(x * 0.5, 32.7, z - 1.5), (x * 0.9, 31.7, z + 0.35), (x + lean * 0.7, 31.5 - long * 0.6, z + 0.45), (x + lean, 31.3 - long, z - 0.05)], [0.8, 0.9, 0.7, 0.1], h, "head", 0.5, small=True)
    shoulder = [("head", 0.45), ("chest", 0.55)]
    if tied or braid:
        band = S.leather(S.HIDE, 2, 0.5)
        m.box((-0.75, 26.2, -5.2), (0.75, 27.5, -4.0), band, "head", cut=0.3)
        ys = (27.3, 25.8, 24.2, 22.6, 21.0, 19.4, 17.8, 16.6)
        rings = []
        for i, y in enumerate(ys):
            wide = (0.75, 1.15, 0.9, 1.1, 0.85, 1.0, 0.75, 0.16)[i] if braid else (0.7, 1.3, 1.45, 1.4, 1.25, 1.0, 0.7, 0.12)[i]
            z = (-4.7, -5.1, -5.2, -5.2, -5.1, -5.0, -4.9, -4.8)[i]
            rings.append(Ring((0, y, z), wide, wide * 0.72, 0.28, "head" if i == 0 else between(y, 23.6, 19.4, "tail_1", "tail_2")))
        m.loft(rings, h)
        return m
    for i, x in enumerate((-3.1, -1.9, -0.65, 0.65, 1.9, 3.1)):
        end = length + 0.8 * abs(x) * 0.5 + (0.5 if i % 2 else 0)
        m.lock([(x, 27, -3.9), (x * 1.08, 24.4, -4.2), (x * 1.1, (24.4 + end) / 2, -3.95), (x * 1.02, end, -3.7)], [0.95, 1.05, 0.9, 0.14], h, ["head", shoulder, "chest", "chest"], 0.5)

    def fall():
        m.lock([(-3.65, 29.6, 1.2), (-3.85, 27.2, 1.3), (-3.6, 25.0, 1.5), (-3.2, 23.0, 2.1)], [0.75, 0.9, 0.8, 0.14], h, ["head", "head", "head", shoulder], 0.5, side=(0, 0, 1))
        m.lock([(-3.75, 29.4, -1.2), (-3.95, 27, -1.4), (-3.8, 24.6, -1.6), (-3.6, 22.4, -2.0)], [0.95, 1.1, 0.95, 0.16], h, ["head", "head", shoulder, "chest"], 0.45, side=(0, 0, 1))
    if curtains:
        m.mirrored(fall)
    return m


def beard(m, colours, seed=0, long=1.5, full=1.0, moustache=True, forked=False, braided=False):
    """Grows from ear to ear around the chin; `long` is how far it hangs below it."""
    h = S.hair(colours, seed, 0.44, shine=25.6)
    ys = (26.6, 25.4, 24.3, 23.6)
    rings = [Ring((0, y, along(m.head_outline, y)[2] + 0.1), along(m.head_outline, y)[0] + 0.32 * full, along(m.head_outline, y)[1] + 0.36 * full, 0.34, "head") for y in ys]
    mouth = lambda p, s: S.ahead(-1.0, 1.0, 25.0, 25.5)(p, s)  # noqa: E731
    jaw = S.over(h, (mouth, S.plain((92, 40, 34))))
    m.loft(rings, jaw, (False, True), lambda k, s: s not in (BACK, BACK_L, BACK_R) and not (k == 0 and s in (FRONT, FRONT_L, FRONT_R)) and not (k == 0 and s in (LEFT, RIGHT) and False))
    hang = [("head", 0.8), ("chest", 0.2)]
    tufts = ((-0.75, 1.0), (0.75, 1.0)) if forked else ((-1.6, 0.6), (1.6, 0.6), (-0.65, 0.92), (0.65, 1.0))
    if long > 0:
        for x, k in tufts:
            end = 24.0 - long * k
            m.lock([(x, 24.6, 3.0), (x * 1.0, 24.0 - long * k * 0.35, 3.2), (x * 0.75, end, 3.0)], [1.05 * full, 0.9 * full, 0.16], h, ["head", "head", hang], 0.7)
    if braided:
        for y in (23.0 - long * 0.3, 23.0 - long * 0.62):
            m.box((-0.6, y - 0.3, 2.6), (0.6, y + 0.3, 3.9), S.metal(S.BRASS, 1), "head", small=True)
    if moustache:
        m.mirrored(lambda: m.lock([(0.1, 25.95, 4.1), (-1.0, 25.9, 4.1), (-1.9, 25.3, 3.7), (-2.3, 24.5, 3.3)], [0.36, 0.42, 0.36, 0.08], h, "head", 0.7, small=True, side=(0, 1, 0)))
    return m


# ---- clothes

def trousers(m, paint, low=1.6, grow=0.12):
    m.trunk(13.2, 10.0, paint, grow, caps=(False, True))
    return m.mirrored(lambda: m.leg(12.2, low, paint, grow))


def shirt(m, paint, sleeve=None, grow=0.1, wrist=13.3, puff=0.2, low=11.5, collar=None):
    """Trunk and sleeves; the sleeves gather at the wrist."""
    m.trunk(23.8, low, paint, grow)
    sleeve = sleeve or paint
    m.mirrored(lambda: m.arm(22.9, wrist, sleeve, lambda y: grow + puff * np.exp(-((y - 15.0) / 1.7) ** 2) + 0.4 * puff * np.exp(-((y - 20) / 2) ** 2), caps=(True, True)))
    if collar is not None:
        m.trunk(24.0, 23.0, collar, 0.32)
    return m


def tunic(m, paint, length=6.5, grow=0.34, flare=0.55, sleeves=None, wrist=13.6, trim=None, split=False, top=23.4, under=None):
    """Down to the thighs or further, over everything beneath. `trim` paints hem, cuffs and neck."""
    body = paint
    if trim is not None:
        body = S.over(paint, (S.band(length - 0.1, length + 1.0), trim), (S.band(22.9, 23.6), trim))
    m.trunk(top, 11.8, body, grow)
    keep = None
    if split:
        keep = lambda k, s: s != FRONT or k < 1  # noqa: E731
    m.skirt(12.2, length, body, grow + 0.02, flare, keep=keep, inside=under or (lambda p, s: paint(p, s) * 0.6))
    if sleeves is not None:
        arm = S.over(sleeves, (S.band(wrist - 0.1, wrist + 0.9), trim)) if trim is not None else sleeves
        m.mirrored(lambda: m.arm(22.9, wrist, arm, lambda y: grow * 0.8 + 0.12 * np.exp(-((y - 15.4) / 1.5) ** 2), caps=(True, True)))
    return m


def shoulders(m, paint, grow=0.5, low=20.6):
    """The yoke of a cape or a hood, over chest and upper arms."""
    def hang(p):
        t = smooth((abs(p[0]) - 3.2) / 2.2)
        return [("chest", 1 - 0.7 * t), ("arm_r" if p[0] < 0 else "arm_l", 0.7 * t)]
    wide, deep = m.trunk_outline_width(22.4)
    rings = [Ring((0, 24.4, -0.25), 2.5, 2.35, 0.32, [("chest", 0.75), ("neck", 0.25)]), Ring((0, 23.95, -0.1), 4.6, deep + 0.35, 0.3, hang), Ring((0, 23.35, 0), wide + 2.3 + grow * 0.5, deep + 0.5 + grow * 0.5, 0.26, hang),
             Ring((0, 22.2, 0), wide + 3.3 + grow * 0.6, deep + 0.65 + grow * 0.6, 0.26, hang), Ring((0, low, 0.05), wide + 3.6 + grow * 0.6, deep + 0.75 + grow * 0.6, 0.24, hang)]
    return m.loft(rings, paint, (False, True))


def hood(m, paint, up=True, lining=None, mantle=True, seed=0):
    """Deep, with a point behind; or thrown back upon the shoulders."""
    lining = lining or (lambda p, s: paint(p, s) * 0.45)
    if mantle:
        shoulders(m, paint)
    if not up:
        m.loft([Ring((0, 24.9, -2.6), 2.6, 1.6, 0.34, "chest"), Ring((0, 23.9, -3.3), 3.4, 1.9, 0.34, "chest"), Ring((0, 22.6, -3.5), 2.6, 1.5, 0.34, "chest"), Ring((0, 21.0, -3.3), 0.6, 0.6, 0.3, "chest")], paint)
        return m.trunk(24.6, 23.0, paint, lambda y: 0.7 + 0.5 * (y - 23), extra=(23.8,))
    cover_ears(m)
    m.crown(33.5, {FRONT: 31.7, FRONT_L: 31.0, FRONT_R: 31.0, LEFT: 23.4, RIGHT: 23.4, BACK_L: 23.2, BACK_R: 23.2, BACK: 23.2}, paint, lambda y: 0.75 if y > 25 else 1.1, rows=(32.4, 30.6, 28.2, 25.4))
    # The rim around the face, rolled outwards, and the peak behind.
    edge = [(-2.3, 23.2, 2.9), (-3.3, 25.0, 2.8), (-3.95, 27.4, 2.7), (-4.05, 29.6, 2.9), (-3.5, 31.6, 3.6), (-1.9, 32.8, 4.1), (0, 33.1, 4.3)]
    edge += [(-x, y, z) for x, y, z in reversed(edge[:-1])]
    m.lock(edge, [0.85] * len(edge), paint, ["chest"] + ["head"] * (len(edge) - 2) + ["chest"], 0.6, side=(0, 0, 1), cut=0.25)
    m.lock([(0, 32.4, -2.6), (0, 32.0, -4.2), (0, 29.8, -5.2), (0, 26.8, -5.0)], [2.9, 2.6, 1.6, 0.2], paint, "head", 0.6, cut=0.3)
    # Darkness within.
    m.crown(32.6, {LEFT: 24.2, RIGHT: 24.2, BACK: 24.2, BACK_L: 24.2, BACK_R: 24.2, FRONT_L: 31.0, FRONT_R: 31.0}, lining, 0.3, cap=False, rows=(30, 27))
    return m


def belt(m, colours=S.HIDE, buckle=S.BRASS, y=12.6, high=1.1, grow=0.5, pouch=0, seed=0, tail=True):
    """A strap with a buckle, a loose end and what hangs from it. `pouch` counts the bags."""
    strap = S.over(S.leather(colours, seed, 0.44), (S.every(S.band(y - 0.05, y + 0.45), 4), S.tone(colours, np.array(0.2))))
    m.trunk(y + high, y, strap, grow, caps=(True, True))
    a, b, z = along(m.trunk_outline, y + high / 2)
    f = z + b + grow
    gold = S.metal(buckle, seed, 0.5)
    hole = S.over(gold, (S.ahead(-0.5, 0.5, y + 0.25, y + high - 0.3), S.tone(colours, np.array(0.15))))
    m.box((-1.0, y - 0.25, f - 0.4), (1.0, y + high + 0.25, f + 0.3), hole, "torso", cut=0.0)
    if tail:
        m.lock([(1.4, y + high * 0.6, f + 0.1), (1.9, y - 0.8, f + 0.45), (2.0, y - 3.0, f + 0.5)], [0.45, 0.45, 0.35], strap, ["torso", "hips", [("hips", 0.5), ("leg_l", 0.5)]], 0.35, small=True)
    bag = S.over(S.leather(colours, seed + 4, 0.52), (S.every(S.band(9.5, 10.0), 2), S.LINEN[3]))
    for i in range(pouch):
        x = -(a + grow + 0.1) if i % 2 == 0 else a + grow + 0.1
        zz = 0.7 - 1.9 * (i // 2)
        hang = [("hips", 0.6), ("leg_r" if x < 0 else "leg_l", 0.4)]
        m.loft([Ring((x, y + 0.1, zz), 0.6, 0.95, 0.2, hang), Ring((x * 1.03, y - 1.0, zz), 0.8, 1.15, 0.25, hang), Ring((x * 1.03, y - 2.6, zz), 0.7, 1.05, 0.3, hang)], bag, small=i > 0)
        m.box((x * 1.03 - 0.86, y - 1.3, zz - 1.2), (x * 1.03 + 0.86, y - 0.5, zz + 1.2), S.leather(colours, seed + 5, 0.36), "hips", small=True)
    return m


def boots(m, colours=S.DARKHIDE, high=5.0, cuff=None, seed=0, straps=0, grow=0.28, toe=None, metal=None):
    """Shaft, foot and sole. `cuff` turns the top over; `toe` is another paint for the tip."""
    shaft = metal or S.over(S.leather(colours, seed, 0.44), *[(S.band(y, y + 0.55), S.leather(colours, seed + 3, 0.68)) for y in np.linspace(2.3, high - 1.2, straps)] if straps else [])
    foot = shaft if toe is None else S.over(shaft, (lambda p, s: p[..., 2] > 2.0, toe))
    sole = S.leather(S.DARKHIDE, seed + 1, 0.22)

    def one():
        if high > 1.8:
            m.leg(high, 1.5, shaft, lambda y: grow + 0.12 * smooth((y - high + 1.5) / 1.5), caps=(True, False))
        m.loft([Ring((-2.05, 2.2, -0.1), 1.35 + grow * 0.4, 1.5 + grow * 0.4, 0.3, [("shin_r", 0.5), ("foot_r", 0.5)]), Ring((-2.08, 1.5, 0.5), 1.42 + grow * 0.3, 2.35, 0.3, "foot_r"),
                Ring((-2.12, 0.9, 1.0), 1.5 + grow * 0.3, 2.95, 0.32, "foot_r"), Ring((-2.12, 0.45, 1.05), 1.5 + grow * 0.3, 3.0, 0.32, "foot_r")], foot, (True, False))
        m.loft([Ring((-2.12, 0.45, 1.05), 1.62 + grow * 0.3, 3.12, 0.32, "foot_r"), Ring((-2.12, 0.0, 1.05), 1.6 + grow * 0.3, 3.08, 0.32, "foot_r")], sole)
        if cuff is not None:
            m.leg(high + 0.35, high - 1.1, cuff, lambda y: grow + 0.32 + 0.12 * smooth((y - high + 1) / 1.2), caps=(True, True))
    return m.mirrored(one)


def bracers(m, paint, top=16.3, low=13.7, grow=0.42, both=True):
    one = lambda: m.arm(top, low, paint, lambda y: grow - 0.12 * smooth((top - y) / (top - low)), caps=(True, True))  # noqa: E731
    return m.mirrored(one) if both else one()


def cape(m, paint, wide=4.6, low=3.0, lining=None, collar=None, fall=1.0, clear=0.95):
    """Hangs from the shoulders on bones of its own, so that it drags behind whoever runs."""
    ys = [22.9, 21.4, 19, 16.5, 13.5, 10.5, 7.5, 5, low] if m.detail else [22.9, 16.5, 10.5, low]
    ys = [y for y in ys if y >= low]
    n = 7 if m.detail else 3
    grid, bones = [], []
    for y in ys:
        t = (22.9 - y) / 19
        w = wide * (0.86 + 0.42 * t)
        row, hung = [], []
        _, deep, mid = along(m.trunk_outline, max(y, 11.4))
        back = min(-2.75 - 0.9 * t * fall, mid - deep - clear - (0.05 * (12 - y) if y < 12 else 0))
        for i in range(n):
            u = i / (n - 1) * 2 - 1
            wave = 0.32 * np.cos(u * np.pi * 2.5) * t if m.detail else 0
            row.append((u * w, y - (0.5 * (1 - abs(u)) * 0 if y > low else 0.45 * np.cos(u * 6)), back - wave + (1.0 * abs(u) ** 2.5) * (1 - 0.6 * t)))
            hung.append([("chest", 1.0)] if y > 22 else between(y, 21.6, 20.6, "chest", "cape_1") if y > 19.5 else between(y, 18.0, 14.0, "cape_1", "cape_2") if y > 13 else between(y, 12.0, 8.0, "cape_2", "cape_3"))
        grid.append(row)
        bones.append(hung)
    m.sheet(grid, bones, paint, lining or (lambda p, s: paint(p, s) * 0.55))
    if collar is not None:
        m.trunk(24.3, 22.7, collar, lambda y: 0.6 + 0.25 * (24.3 - y), caps=(True, True))
    return m


def strap(m, paint, right_high=True, grow=0.45, wide=0.62, y0=22.9, y1=13.6):
    """Slung across chest and back."""
    k = 1 if right_high else -1
    for side in (1, -1):
        pts, bones = [], []
        for t in (0.0, 0.2, 0.45, 0.7, 1.0):
            y = mix(y0, y1, t)
            a, b, z = along(m.trunk_outline, y)
            x = mix(-3.2, 3.4, t) * k
            pts.append((x, y, z + side * (b + grow - 0.5 * max(0, abs(x) - 2.4))))
            bones.append(trunk_bones(y))
        m.lock(pts, [wide] * 5, paint, bones, 0.28, side=(1, 0.8 * k, 0))
    return m


def pauldrons(m, paint, big=1.0, layers=3, right=True, left=True, rim=None):
    """Plates over the shoulder, each sliding under the one above."""
    def one():
        old, m.group = m.group, "arm"
        for i in range(layers):
            y = 23.0 - i * 1.15
            k = big * (1 - 0.07 * i)
            p = paint if rim is None else S.over(paint, (S.band(y - 1.85, y - 1.35), rim))
            hang = [("arm_r", 0.62 + 0.16 * i), ("chest", 0.38 - 0.16 * i)] if i < 2 else "arm_r"
            m.loft([Ring((-5.35 - 0.12 * i, y + 0.45, 0), 1.25 * k, 1.5 * k, 0.32, hang), Ring((-5.75 - 0.1 * i, y - 0.35, 0), 2.25 * k, 2.35 * k, 0.32, hang), Ring((-5.95 - 0.08 * i, y - 1.8, 0), 2.45 * k, 2.5 * k, 0.32, hang)],
                   p, (i == 0, False))
        m.group = old
    if right and left:
        return m.mirrored(one)
    if right:
        one()
        return m
    before = len(m.faces)
    m.mirrored(one)
    m.faces = m.faces[:before] + [f for f in m.faces[before:] if f.like is not None]
    for f in m.faces[before:]:
        f.like = None
    return m


def cuirass(m, paint, rim=None, low=13.2, ridge=0.5):
    """Breast and back in one, with a ridge down the front."""
    p = paint if rim is None else S.over(paint, (S.band(22.4, 23.0), rim), (S.band(low - 0.05, low + 0.5), rim))
    m.trunk(23.0, low, p, 0.62, caps=(True, True))
    if ridge:
        pts, w = [], []
        for y, k in ((22.2, 0.3), (20.2, 1.0), (17.4, 0.9), (14.4, 0.4)):
            a, b, z = along(m.trunk_outline, y)
            pts.append((0, y, z + b + 0.62 - 0.45 + ridge * k * 0.6))
            w.append(1.5)
        m.lock(pts, w, paint, [trunk_bones(q[1]) for q in pts], 0.4, cut=0.45, small=True)
    return m


def tassets(m, paint, low=8.4, rim=None):
    """Plates over the thighs."""
    def one():
        for i in range(2):
            y = 12.2 - i * 1.6
            hang = [("hips", 0.55 - 0.3 * i), ("leg_r", 0.45 + 0.3 * i)]
            p = paint if rim is None else S.over(paint, (S.band(y - 2.0, y - 1.5), rim))
            m.loft([Ring((-2.7, y, 1.5), 1.6, 1.35, 0.3, hang), Ring((-2.85, y - 2.0, 1.65), 1.75, 1.5, 0.3, hang)], p)
    return m.mirrored(one)


def greaves(m, paint, knee=True, rim=None):
    def one():
        m.leg(5.6, 1.7, paint if rim is None else S.over(paint, (S.band(1.7, 2.2), rim)), 0.42, caps=(True, True))
        if knee:
            m.loft([Ring((-2.05, 7.3, 1.2), 1.1, 0.8, 0.3, [("leg_r", 0.6), ("shin_r", 0.4)]), Ring((-2.05, 6.3, 1.65), 1.55, 0.95, 0.3, [("leg_r", 0.5), ("shin_r", 0.5)]), Ring((-2.05, 5.0, 1.35), 1.1, 0.8, 0.3, [("leg_r", 0.3), ("shin_r", 0.7)])], paint)
    return m.mirrored(one)


def coif(m, paint, mantle=True, face_low=24.6):
    """A hood of rings around the face."""
    cover_ears(m)
    m.crown(32.8, {FRONT: 30.6, FRONT_L: 30.0, FRONT_R: 30.0, LEFT: 23.4, RIGHT: 23.4, BACK_L: 23.2, BACK_R: 23.2, BACK: 23.2}, paint, lambda y: 0.42 if y > 25 else 0.8, rows=(31.6, 30.6, 28.2, 25.4))
    m.lock([(-2.9, 29.8, 2.95), (-3.2, 27.2, 3.0), (-2.6, 25.0, 3.2), (-1.4, 23.7, 3.7), (0, 23.4, 3.9), (1.4, 23.7, 3.7), (2.6, 25.0, 3.2), (3.2, 27.2, 3.0), (2.9, 29.8, 2.95)], [0.62] * 9, paint, "head", 0.7, side=(0, 0, 1))
    if mantle:
        shoulders(m, paint, 0.35, 21.2)
    return m


def kettle_hat(m, paint, rim=None):
    crown = [Ring((0, 34.2, -0.1), 1.6, 1.8, 0.36, "head"), Ring((0, 33.7, -0.1), 3.0, 3.2, 0.36, "head"), Ring((0, 32.4, -0.1), 4.0, 4.25, 0.36, "head"), Ring((0, 30.7, 0), 4.25, 4.5, 0.36, "head")]
    m.loft(crown, paint, (True, False))
    brim = S.over(paint, (lambda p, s: (np.maximum(np.abs(p[..., 0]) / 6.4, np.abs(p[..., 2]) / 6.6) > 0.9), rim)) if rim else paint
    m.loft([Ring((0, 30.95, 0), 4.35, 4.6, 0.36, "head"), Ring((0, 29.7, 0), 6.4, 6.6, 0.38, "head"), Ring((0, 29.4, 0), 6.3, 6.5, 0.38, "head"), Ring((0, 30.4, 0), 4.0, 4.2, 0.36, "head")], brim, (False, False))
    return m


def helmet(m, paint, nasal=True, rim=None, plume=None, cheeks=False, tip=False):
    """A round helmet with a riveted band and a guard for the nose."""
    band = S.over(rim or paint, (S.every(S.band(30.2, 30.7), 4), S.STEEL[6])) if rim else S.over(paint, (S.every(S.band(30.2, 30.7), 4), S.STEEL[6]))
    m.loft([Ring((0, 34.6 if tip else 33.9, -0.2), 0.7 if tip else 1.5, 0.8 if tip else 1.7, 0.36, "head"), Ring((0, 33.5, -0.2), 2.6, 2.9, 0.36, "head"), Ring((0, 32.2, -0.15), 3.75, 4.0, 0.36, "head"), Ring((0, 30.6, 0), 4.1, 4.35, 0.36, "head")], paint, (True, False))
    m.loft([Ring((0, 31.0, 0), 4.3, 4.55, 0.36, "head"), Ring((0, 29.9, 0), 4.35, 4.6, 0.36, "head")], band)
    if nasal:
        m.loft([Ring((0, 30.6, 4.45), 0.7, 0.3, 0.2, "head"), Ring((0, 27.6, 4.6), 0.55, 0.3, 0.2, "head"), Ring((0, 26.2, 4.75), 0.95, 0.3, 0.2, "head")], rim or paint)
    if cheeks:
        m.mirrored(lambda: m.loft([Ring((-3.75, 30.2, 1.6), 0.4, 1.6, 0.2, "head"), Ring((-3.7, 27.4, 2.0), 0.4, 1.55, 0.2, "head"), Ring((-3.1, 25.0, 2.6), 0.4, 0.8, 0.2, "head")], paint))
    if plume is not None:
        m.lock([(0, 33.8, 1.0), (0, 36.2, 0.2), (0, 36.4, -2.4), (0, 34.6, -4.8), (0, 31.6, -5.6)], [0.5, 1.0, 1.25, 1.0, 0.2], plume, "head", 1.6)
    return m


def cap(m, paint, band=None, slouch=0.8, high=1.6):
    """Soft, pulled over one ear."""
    m.loft([Ring((0, 32.2 + high * 0.75, -0.6), 2.4, 2.6, 0.38, "head"), Ring((0.35 * slouch, 32.0 + high * 0.45, -0.4), 4.3, 4.5, 0.38, "head"), Ring((0.35 * slouch, 31.7, -0.2), 4.7, 4.9, 0.38, "head"), Ring((0, 30.8, 0), 4.05, 4.3, 0.36, "head")], paint)
    m.loft([Ring((0, 31.3, 0), 4.15, 4.4, 0.36, "head"), Ring((0, 30.3, 0), 4.2, 4.45, 0.36, "head")], band or paint)
    return m


def straw_hat(m, ribbon=S.MADDER, seed=0):
    straw = S.plait(S.STRAW, seed)
    m.loft([Ring((0, 34.3, -0.2), 2.6, 2.8, 0.38, "head"), Ring((0, 33.7, -0.2), 3.5, 3.7, 0.38, "head"), Ring((0, 31.6, -0.1), 3.95, 4.2, 0.38, "head")], straw, (True, False))
    m.loft([Ring((0, 32.5, -0.1), 3.95, 4.2, 0.38, "head"), Ring((0, 31.5, -0.1), 4.12, 4.36, 0.38, "head")], S.cloth(ribbon, 0.6, seed))
    m.loft([Ring((0, 31.8, 0), 4.1, 4.3, 0.38, "head"), Ring((0, 31.3, 0), 6.2, 6.4, 0.4, "head"), Ring((0.1, 30.7, 0.1), 7.5, 7.7, 0.4, "head"), Ring((0.1, 30.5, 0.1), 7.4, 7.6, 0.4, "head"), Ring((0, 31.2, 0), 3.9, 4.1, 0.38, "head")], straw, (False, False))
    return m


def apron(m, paint, bib=True, low=5.0):
    """Tied in front of the body; what is behind stays open."""
    front = lambda k, s: s in (FRONT, FRONT_L, FRONT_R)  # noqa: E731
    m.skirt(12.8, low, paint, 0.75, 0.6, keep=front)
    if bib:
        m.trunk(20.6, 12.4, paint, 0.6, keep=lambda k, s: s == FRONT)
        m.mirrored(lambda: m.lock([(-2.3, 20.5, 3.3), (-2.7, 22.6, 2.6), (-2.6, 23.7, 0.2), (-1.8, 22.4, -2.6)], [0.4] * 4, paint, "chest", 0.35, small=True))
    return m




# ---- who there is

MAN = dict()
BROAD = dict(shoulders=1.08, chest=1.08, waist=1.08, arms=1.12, legs=1.06)
LEAN = dict(shoulders=0.95, chest=0.94, waist=0.92, hips=0.95, arms=0.9, legs=0.92, depth=0.94)
STOUT = dict(shoulders=1.0, chest=1.08, waist=1.24, hips=1.12, depth=1.12, belly=1.3, arms=1.05, jaw=1.1)
GIANT = dict(shoulders=1.2, chest=1.2, waist=1.18, hips=1.1, depth=1.16, arms=1.34, legs=1.2, jaw=1.12)
WOMAN = dict(shoulders=0.87, chest=0.88, waist=0.84, hips=1.0, depth=0.92, arms=0.8, legs=0.9, head=0.97, jaw=0.9, bust=0.62)
MATRON = dict(shoulders=0.93, chest=0.98, waist=1.06, hips=1.12, depth=1.05, arms=0.92, legs=0.98, head=0.98, jaw=0.98, bust=0.8, belly=0.5)

BLUE, GREEN, HAZEL, DARK, PALE_BLUE = (74, 118, 158), (84, 128, 74), (128, 92, 46), (74, 48, 32), (140, 170, 184)


def patches(base, colour, seed, share=0.86):
    """Mended with squares of something else, and the stitches show."""
    def which(p, s):
        q = np.floor((p + [40, 0, 40]) / 2.5)
        return S._hash(q[..., 0].astype(int), q[..., 1].astype(int), q[..., 2].astype(int), seed) > share

    def seam(p, s):
        r = (p + [40, 0, 40]) % 2.5
        return which(p, s) & ((r[..., 1] < 0.5) | (r[..., 1] >= 2.0)) & (np.floor((p[..., 0] + p[..., 2]) * 2).astype(int) % 2 == 0)
    return S.over(base, (which, S.cloth(colour, 0.5, seed, 0.46)), (seam, S.LINEN[4]))


def ragged(m, paint, y, grow, seed=0, long=1.6):
    """A torn hem: strips of uneven length."""
    a, b, z = along(m.trunk_outline, max(11.4, y))
    rng = np.random.default_rng(seed)
    for i in range(12 if m.detail else 0):
        t = i / 12 * 2 * np.pi
        x, zz = np.sin(t) * (a + grow) * 0.98, z + np.cos(t) * (b + grow) * 0.98
        r = smooth(0.5 - x / 4.2)
        k = smooth((12.2 - y) / 5.5) * 0.92
        hang = [("hips", 1 - k), ("leg_r", k * r), ("leg_l", k * (1 - r))]
        m.lock([(x, y + 0.5, zz), (x * 1.03, y - long * rng.uniform(0.5, 1.2), zz * 1.03)], [0.95, 0.2], paint, hang, 0.2, side=(np.cos(t), 0, -np.sin(t)))
    return m


def knife(m, x=4.3, seed=0):
    side = "leg_l" if x > 0 else "leg_r"
    hang = [("hips", 0.6), (side, 0.4)]
    m.lock([(x, 12.6, 1.0), (x * 1.04, 10.6, 0.6), (x * 1.04, 7.8, 0.1)], [0.3, 0.32, 0.12], S.leather(S.DARKHIDE, seed), hang, 2.2, small=True, side=(1, 0, 0))
    m.lock([(x, 14.4, 1.4), (x, 12.6, 1.0)], [0.26, 0.3], S.wood(S.OAK, seed), "hips", 1.3, small=True)
    return m


def cutthroat(look, detail=1):
    """Worn wool, a laced jerkin and somebody else's knife."""
    m = Body(detail, **[MAN, LEAN, BROAD][look])
    wool = [S.MOSS, S.SOOT, S.MADDER][look]
    skin, hue = [S.SKIN, S.TAN, S.PALE][look], [S.BROWN_HAIR, S.BLACK_HAIR, S.RED_HAIR][look]
    cloth = S.cloth(wool, 1.1, look, 0.44, joints=(17,))
    linen = S.cloth(S.LINEN, 1.2, 7, 0.4, joints=(17,))
    trousers(m, patches(S.cloth([S.WOOL, S.DARKHIDE, S.SOOT][look], 1, 5 + look, 0.4, joints=(6,)), S.WOOL, 3 + look, 0.9))
    shirt(m, linen if look == 0 else cloth, puff=0.3)
    tunic(m, patches(cloth, S.HIDE if look != 1 else S.WOOL, 20 + look), 7.6, 0.3, 0.5)
    ragged(m, cloth, 7.7, 0.62, look, 1.3)
    hide = S.leather([S.HIDE, S.DARKHIDE, S.TANNED][look], 30 + look, 0.44)
    jerkin = S.over(hide, (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[0]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.LINEN[4]),
                    (S.every(S.band(22.3, 22.8), 2), S.LINEN[2]), (S.every(S.band(12.2, 12.7), 2), S.LINEN[2]))
    m.trunk(23.1, 12.2, jerkin, 0.5, caps=(True, True))
    m.skirt(12.4, 10.2, jerkin, 0.52, 0.4)
    belt(m, S.DARKHIDE, S.IRON, 12.4, 1.0, 0.72, 1, look)
    knife(m, 4.7, look)
    boots(m, S.DARKHIDE, 5.2, S.leather(S.HIDE, 8, 0.44), look, straps=2)
    bracers(m, S.over(S.leather(S.HIDE, look, 0.44), (S.every(S.band(13.5, 17), 3, 1, "up"), S.DARKHIDE[1])))
    hands(m, skin, look)
    if look == 0:
        face(m, skin, GREEN, hue, 1, scar=1.0, grim=1, stubble=hue)
        hood(m, S.cloth(S.FOREST, 1.2, 3, 0.4))
    elif look == 1:
        face(m, skin, DARK, hue, 2, grim=1)
        short_hair(m, hue, 2, -1)
        scarf = S.cloth(S.MADDER, 1.3, 9, 0.46)
        # A scarf over mouth and nose, knotted behind.
        m.crown(27.0, {FRONT: 23.6, FRONT_L: 23.6, FRONT_R: 23.6, LEFT: 23.6, RIGHT: 23.6, BACK: 23.6, BACK_L: 23.6, BACK_R: 23.6}, scarf, 0.55, cap=False, rows=(25.2,))
        m.lock([(-0.6, 25.6, -4.0), (-1.2, 23.6, -4.9), (-1.8, 21.2, -4.4)], [0.5, 0.8, 0.2], scarf, ["head", "tail_1", "tail_1"], 0.4).lock([(0.6, 25.6, -4.0), (1.0, 24.0, -5.1), (0.9, 22.2, -4.9)], [0.5, 0.7, 0.2], scarf, ["head", "tail_1", "tail_1"], 0.4)
        shoulders(m, S.cloth(S.SOOT, 1.2, 4, 0.5), 0.3, 21.4)
    else:
        face(m, skin, BLUE, hue, 3, grim=1, freckles=True)
        beard(m, hue, 3, 1.0)
        short_hair(m, hue, 4, nape=25.4, hat=True)
        kettle_hat(m, S.metal(S.IRON, 5, 0.42, rust=0.5, dents=1.2))
        shoulders(m, S.mail(S.IRON, 6, 0.36), 0.3, 21.0)
    return m


def brute(look, detail=1):
    """A wall with an axe: furs over padding, one plate of iron over the heart."""
    m = Body(detail, **GIANT)
    skin, hue = [S.TAN, S.PALE, S.SKIN][look], [S.BLACK_HAIR, S.RED_HAIR, S.GREY_HAIR][look]
    pelt = S.fur([S.BEAR, S.WOLF, S.FOX][look], 4 + look, 0.5)
    flesh = S.flesh(skin, 11 + look)
    ink = [None, np.array([44, 66, 88.0]), None][look]
    trousers(m, S.cloth([S.SOOT, S.HIDE, S.WOOL][look], 1.1, 8, 0.4, joints=(6,)), grow=0.2)
    padded = S.quilt([S.WOOL, S.OCHRE, S.WOAD][look], look, 0.42)
    m.trunk(23.6, 11.5, padded, 0.3)
    m.skirt(12.4, 7.2, padded, 0.45, 0.7)
    ragged(m, S.cloth([S.WOOL, S.OCHRE, S.WOAD][look], 1, 3, 0.38), 7.3, 0.95, look, 1.4)
    if look == 1:
        flesh = S.over(flesh, (lambda p, s: (p[..., 1] > 14.6) & (np.abs((p[..., 1] * 0.7 + 0.8 * np.sin(p[..., 2] * 2.2)) % 1.9 - 0.95) < 0.24), ink))
    if look == 2:
        m.mirrored(lambda: m.arm(22.9, 13.3, S.cloth(S.LINEN, 1.1, 5, 0.42, joints=(17,)), 0.25, caps=(True, True)))
    else:
        m.mirrored(lambda: m.arm(22.9, 13.0, flesh, 0.0, caps=(True, True)))
    bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.44), (S.every(S.every(S.band(14.0, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.4, 0.42)
    strap(m, S.over(S.leather(S.HIDE, 3, 0.5), (S.every(S.band(0, 40), 4, 1, "up"), S.DARKHIDE[1])), True, 0.42, 0.85)
    strap(m, S.leather(S.HIDE, 5, 0.42), False, 0.36, 0.7)
    plate = S.metal(S.IRON, 9, 0.44, rust=0.6, dents=1.3)
    a, b, z = along(m.trunk_outline, 20)
    m.box((-0.2, 17.8, z + b + 0.1), (3.6, 22.0, z + b + 0.85), S.over(plate, (S.stamp(("x......x", "........", "........", "........", "........", "........", "........", "x......x"), -0.2, 21.8, letter="x"), S.IRON[6])), "chest", tilt=(0, 0, -5), cut=0.25)
    belt(m, S.HIDE, S.IRON, 12.2, 1.5, 0.75, 2, look)
    # The beast lies over the shoulders; its paws hang down in front.
    shoulders(m, pelt, 0.7, 21.2)
    for i in range(11 if detail else 0):
        x = -7.2 + i * 1.44
        for zz, up in ((3.1, 0.3), (-3.2, -0.2)):
            zz = zz * (1.1 - 0.012 * x * x)
            hang = [("chest", 0.45), ("arm_r" if x < 0 else "arm_l", 0.55)] if abs(x) > 4.6 else "chest"
            m.lock([(x, 22.4, zz * 0.86), (x * 1.02, 21.2, zz * 1.02), (x * 1.03, 19.4 + up + 0.5 * (i % 2), zz * 1.04)], [0.95, 1.0, 0.12], pelt, hang, 0.5)
    m.mirrored(lambda: m.lock([(-2.6, 23.2, 2.6), (-2.2, 20.6, 3.9), (-2.0, 18.4, 4.0), (-1.9, 17.4, 4.3)], [1.0, 0.85, 0.8, 0.5], pelt, "chest", 0.5, cut=0.3))
    boots(m, S.HIDE, 5.4, pelt, look, straps=2, grow=0.36)
    hands(m, skin, look)
    if look == 0:
        face(m, skin, DARK, hue, 5, grim=1, warpaint=[(S.stamp(("xx", "xx", "xx", ".x"), 1.0, 27.0, mirror=True, letter="x"), np.array([34, 30, 36.0]))])
        beard(m, hue, 5, 3.4, 1.15, braided=True)
        h = S.hair(hue, 6)
        # Shaved but for a crest.
        for i in range(6):
            t = i / 5
            m.lock([(0, 31.4 - 1.0 * t * t * 3, 3.0 - 6.6 * t), (0, 33.7 - 2.6 * t * t, 2.9 - 7.2 * t), (0, 34.6 - 3.4 * t * t, 1.8 - 7.6 * t)], [0.85, 0.9, 0.2], h, "head", 1.6)
        m.crown(32.5, {LEFT: 30.0, RIGHT: 30.0, BACK_L: 28.5, BACK_R: 28.5, BACK: 27}, lambda p, s: S.flesh(skin, 3)(p, s) * 0.72, 0.1)
    elif look == 1:
        face(m, skin, PALE_BLUE, hue, 6, grim=1, warpaint=[(S.stamp(("x", "x", "x", "x", "x", "x", "x", "x"), 1.5, 30.0, mirror=True, letter="x"), ink)])
        beard(m, hue, 6, 2.8, 1.15, forked=True, braided=True)
        long_hair(m, hue, 6, 20.6, fringe=False)
        # The wolf's own head for a cap.
        m.crown(33.4, {FRONT: 31.2, FRONT_L: 30.8, FRONT_R: 30.8, LEFT: 29.4, RIGHT: 29.4, BACK_L: 27.0, BACK_R: 27.0, BACK: 26.0}, pelt, 0.85)
        m.lock([(0, 33.4, 2.6), (0, 33.6, 4.6), (0, 32.9, 6.4), (0, 32.3, 7.2)], [2.4, 1.9, 1.3, 0.9], S.over(pelt, (lambda p, s: p[..., 2] > 6.7, np.array([24, 20, 22.0]))), "head", 0.65, cut=0.25)
        m.mirrored(lambda: m.lock([(-2.3, 33.4, 0.4), (-2.9, 35.0, -0.1), (-3.0, 36.4, -0.5)], [0.95, 0.85, 0.1], pelt, "head", 0.5))
        m.mirrored(lambda: m.box((-1.75, 33.6, 3.6), (-1.0, 34.2, 4.6), S.plain((214, 160, 60)), "head", small=True))
        m.mirrored(lambda: m.lock([(-0.8, 32.2, 6.4), (-0.85, 31.3, 6.5)], [0.22, 0.05], S.even(S.BONE, 0.7), "head", 1, small=True))
    else:
        face(m, skin, HAZEL, hue, 7, grim=1, old=1, scar=-2.5)
        beard(m, hue, 7, 2.2, 1.2)
        iron = S.metal(S.IRON, 7, 0.44, rust=0.35)
        m.crown(30.6, {LEFT: 23.8, RIGHT: 23.8, BACK_L: 23.4, BACK_R: 23.4, BACK: 23.4}, S.mail(S.IRON, 4, 0.36), 0.62, cap=False, rows=(28, 25.4))
        helmet(m, iron, rim=S.metal(S.BRASS, 3, 0.4, rust=0.3), tip=True)
        horn = S.over(S.even(S.BONE, 0.52), (S.blots(0.4, 1.0, 4), S.even(S.BONE, 0.38)))
        m.mirrored(lambda: m.lock([(-3.9, 31.2, 0), (-5.6, 31.6, 0.1), (-7.0, 33.0, 0.3), (-7.2, 35.4, 0.5), (-6.7, 36.8, 0.6)], [0.95, 0.9, 0.72, 0.42, 0.06], horn, "head", 1.0, side=(0, 0, 1), cut=0.3))
    return m


def quiver(m, seed=0):
    """Slung across the back; the feathers show over the right shoulder."""
    hide = S.over(S.leather(S.HIDE, 12 + seed, 0.46), (S.every(S.band(0, 40), 5, 1, "up"), S.DARKHIDE[2]))
    frame_top, low = np.array([-3.4, 23.6, -4.2]), np.array([2.6, 13.6, -4.3])
    m.lock([frame_top, mix(frame_top, low, 0.5), low], [1.5, 1.4, 1.15], hide, "chest", 0.85, cut=0.3)
    m.lock([frame_top + [-0.3, 0.45, 0], frame_top + [0.25, -0.4, 0]], [1.7, 1.7], S.leather(S.DARKHIDE, 5, 0.6), "chest", 0.88, cut=0.3)
    shaft, up = S.even(S.OAK, 0.6), np.array([-0.52, 0.86, 0])
    for i, (x, z, h) in enumerate(((-0.7, 0.5, 2.6), (0.6, 0.6, 3.1), (0.1, -0.4, 2.8), (-0.6, -0.6, 2.3), (0.8, -0.3, 2.2))):
        at = frame_top + np.array([x * 0.86, x * 0.52, z])
        m.lock([at, at + up * h], [0.12, 0.12], shaft, "chest", 1, small=True)
        vane = S.even(S.MADDER if i % 2 else S.LINEN, 0.6)
        for side in ((1, 0, 0), (0, 0, 1)):
            m.lock([at + up * (h - 1.5), at + up * (h - 0.3), at + up * (h + 0.1)], [0.42, 0.42, 0.2], vane, "chest", 0.12, small=True, side=side)
    strap(m, S.leather(S.DARKHIDE, 3, 0.5), False, 0.62, 0.55)
    return m


def archer(look, detail=1):
    """A poacher with a grudge: light, hooded or feathered, one long bracer for the bow."""
    m = Body(detail, **[LEAN, WOMAN, LEAN][look])
    skin, hue = [S.SKIN, S.PALE, S.TAN][look], [S.BLOND_HAIR, S.BROWN_HAIR, S.BLACK_HAIR][look]
    wool = [S.WOOL, S.MOSS, S.RUSSET][look]
    trousers(m, S.cloth([S.FOREST, S.HIDE, S.SOOT][look], 1, 15 + look, 0.4, joints=(6,)))
    shirt(m, S.cloth(S.LINEN, 1.1, 17, 0.44, joints=(17,)))
    tunic(m, patches(S.cloth(wool, 1.1, 20 + look, 0.46, joints=(17,)), S.HIDE, 7 + look, 0.92), 7.2, 0.3, 0.6, S.cloth(wool, 1.1, 20 + look, 0.46, joints=(17,)) if look == 1 else None, split=True)
    vest = S.over(S.leather([S.TANNED, S.DARKHIDE, S.HIDE][look], 24 + look, 0.44), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.TANNED[5]))
    m.trunk(22.6, 12.6, vest, 0.46, caps=(True, True))
    belt(m, S.HIDE, S.BRASS, 12.0, 1.0, 0.62, 2, look)
    knife(m, -4.4, look)
    boots(m, S.HIDE, 6.0, S.leather(S.DARKHIDE, 9, 0.5), look, straps=3)
    old, m.group = m.group, "arm"
    before = len(m.faces)
    guard = S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 18), 3, 1, "up"), S.TANNED[4]))
    m.mirrored(lambda: m.arm(17.4, 13.5, guard, lambda y: 0.36, caps=(True, True)))
    # The bow arm needs it; the right one gets off with a cuff.
    m.faces = m.faces[:before] + [f for f in m.faces[before:] if f.like is not None]
    for f in m.faces[before:]:
        f.like = None
    m.group = old
    m.arm(15.0, 13.5, S.leather(S.HIDE, 5, 0.46), 0.34, caps=(True, True))
    hands(m, skin, look, S.leather(S.HIDE, 4, 0.5) if look != 2 else None)
    quiver(m, look)
    if look == 0:
        face(m, skin, BLUE, hue, 12, stubble=hue)
        short_hair(m, hue, 12, nape=24.8, hat=True)
        felt = S.cloth(S.FOREST, 0.7, 13, 0.46)
        # A bycocket: brim turned up behind, beak in front, a feather.
        m.loft([Ring((0, 34.4, -1.4), 1.0, 1.6, 0.34, "head"), Ring((0, 33.6, -0.9), 2.7, 3.2, 0.34, "head"), Ring((0, 31.0, -0.2), 4.1, 4.35, 0.36, "head")], felt, (True, False))
        m.loft([Ring((0, 32.3, -1.2), 4.75, 4.6, 0.36, "head"), Ring((0, 30.7, 0), 4.35, 4.6, 0.36, "head")], S.cloth(S.FOREST, 0.7, 14, 0.34), (False, False), lambda k, s: s not in (FRONT, FRONT_L, FRONT_R))
        m.lock([(0, 31.4, 3.6), (0, 31.1, 5.6), (0, 30.8, 7.6)], [3.6, 2.4, 0.2], S.cloth(S.FOREST, 0.7, 14, 0.4), "head", 0.12)
        m.lock([(3.9, 31.6, 1.2), (4.9, 34.2, -1.0), (5.0, 35.8, -4.2), (4.6, 35.4, -6.4)], [0.35, 0.8, 0.7, 0.08], S.over(S.even(S.MADDER, 0.6), (lambda p, s: p[..., 2] < -4.4, S.LINEN[5])), "head", 0.15, side=(0, 0.6, 0.8))
        hood(m, S.cloth(S.WOOL, 1.1, 19, 0.4), up=False)
    elif look == 1:
        face(m, skin, GREEN, hue, 13, woman=True, grim=0, warpaint=[(S.stamp(("xxx",), 1.0, 26.5, mirror=True, letter="x"), np.array([46, 58, 40.0]))])
        hood(m, S.cloth(S.FOREST, 1.2, 23, 0.44))
        h = S.hair(hue, 3)
        m.mirrored(lambda: m.lock([(-1.2, 32.0, 3.6), (-2.6, 30.4, 4.05), (-3.2, 27.6, 3.4), (-3.0, 24.6, 3.2), (-2.6, 21.8, 3.6)], [0.7, 0.75, 0.6, 0.6, 0.1], h, ["head", "head", "head", "head", "chest"], 0.5, small=True))
    else:
        face(m, skin, HAZEL, hue, 14, grim=1, stubble=hue)
        long_hair(m, hue, 14, tied=True)
        cloth = S.cloth(S.LINEN, 0.6, 3, 0.46)
        m.loft([Ring((0, 30.6, 0), 4.25, 4.5, 0.36, "head"), Ring((0, 29.6, 0), 4.3, 4.55, 0.36, "head")], cloth, (False, False))
        shoulders(m, S.leather(S.DARKHIDE, 24, 0.44), 0.3, 21.3)
    return m


def commoner(look, detail=1):
    """Farmhands, wives, lads and widows of the Ostrane."""
    kinds = [MAN, WOMAN, LEAN, WOMAN, LEAN, MATRON]
    m = Body(detail, **kinds[look])
    skin = [S.SKIN, S.PALE, S.TAN, S.TAN, S.PALE, S.SKIN][look]
    hue = [S.BROWN_HAIR, S.BLOND_HAIR, S.GREY_HAIR, S.BLACK_HAIR, S.RED_HAIR, S.GREY_HAIR][look]
    linen = S.cloth(S.LINEN, 1, 37 + look, 0.56, joints=(17,))
    if look in (1, 3, 5):
        gown = S.cloth([None, S.WOAD, None, S.MADDER, None, S.WOOL][look], 1.1, 31 + look, 0.48)
        trim = S.cloth([None, S.LINEN, None, S.OCHRE, None, S.WOAD][look], 0.4, 3, 0.56)
        m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4))
        m.mirrored(lambda: m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4), 0.05))
        shirt(m, linen, puff=0.32)
        m.trunk(22.9, 11.8, S.over(gown, (S.band(22.0, 22.6), trim)), 0.3)
        m.skirt(12.3, 1.3, S.over(gown, (S.band(1.2, 2.4), trim)), 0.36, 0.78)
        if look != 3:
            m.mirrored(lambda: m.arm(22.9, 16.4, gown, 0.32, caps=(True, True)))
        boots(m, S.HIDE, 2.4, seed=3)
        hands(m, skin, look)
        if look == 1:
            apron(m, S.cloth(S.LINEN, 0.9, 33, 0.62), low=3.4)
            belt(m, S.HIDE, S.BRASS, 13.2, 0.8, 0.72, 0, tail=False)
            face(m, skin, GREEN, hue, 21, woman=True, smile=True, freckles=True)
            coif_ = S.cloth(S.LINEN, 0.7, 34, 0.7)
            m.crown(32.9, {FRONT: 31.4, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 26.2, RIGHT: 26.2, BACK_L: 25, BACK_R: 25, BACK: 24.8}, coif_, 0.62)
            m.lock([(-2.6, 30.9, 3.6), (-3.9, 28.8, 2.2), (-3.4, 26.0, 1.7)], [0.5, 0.55, 0.3], coif_, "head", 0.5, small=True, side=(0, 0, 1))
            m.lock([(2.6, 30.9, 3.6), (3.9, 28.8, 2.2), (3.4, 26.0, 1.7)], [0.5, 0.55, 0.3], coif_, "head", 0.5, small=True, side=(0, 0, 1))
            h = S.hair(hue, 5, 0.5)
            m.lock([(-0.4, 32.0, 3.2), (-1.6, 31.2, 4.1), (-2.9, 29.6, 3.6)], [0.7, 0.85, 0.12], h, "head", 0.5, small=True).lock([(0.2, 32.0, 3.2), (1.5, 31.3, 4.1), (2.9, 29.8, 3.6)], [0.7, 0.9, 0.12], h, "head", 0.5, small=True)
            m.lock([(1.6, 25.6, -3.0), (2.8, 23.6, -1.6), (3.0, 21.4, 1.8), (2.6, 18.6, 3.3), (2.4, 16.8, 3.5)], [0.8, 0.85, 0.8, 0.7, 0.12], h, ["head", "chest", "chest", "chest", "chest"], 0.8, small=True)
        elif look == 3:
            belt(m, S.SOOT, S.STEEL, 12.8, 1.5, 0.5, 1, tail=False)
            face(m, skin, DARK, hue, 23, woman=True)
            long_hair(m, hue, 23, braid=True, part=-1)
            kerchief = S.over(S.cloth(S.OCHRE, 0.7, 5, 0.52), (lambda p, s: (np.floor(p[..., 0]).astype(int) % 2 == 0) & (np.floor(p[..., 2]).astype(int) % 2 == 0) & (np.floor(p[..., 1]).astype(int) % 2 == 0), S.LINEN[5]))
            m.crown(33.1, {FRONT: 31.6, FRONT_L: 31.0, FRONT_R: 31.0, LEFT: 29.6, RIGHT: 29.6, BACK_L: 28.6, BACK_R: 28.6, BACK: 28.0}, kerchief, 0.72)
        else:
            shawl = S.over(S.cloth(S.WOAD, 1.1, 9, 0.46), (S.every(S.band(20.4, 21.1), 2), S.LINEN[4]))
            shoulders(m, shawl, 0.45, 20.4)
            m.lock([(0.4, 22.6, 3.2), (0.8, 19.4, 4.1), (0.6, 15.8, 4.2)], [1.2, 1.4, 0.5], shawl, "chest", 0.3, cut=0.3)
            belt(m, S.HIDE, S.IRON, 12.8, 0.9, 0.5, 1)
            face(m, skin, PALE_BLUE, hue, 25, woman=True, old=1)
            wimple = S.cloth(S.LINEN, 0.8, 12, 0.62)
            m.crown(32.9, {FRONT: 31.0, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 24.0, RIGHT: 24.0, BACK_L: 23.2, BACK_R: 23.2, BACK: 23.2}, wimple, lambda y: 0.6 if y > 26 else 0.95)
            m.lock([(-3.2, 27.2, 2.6), (-2.4, 24.8, 3.2), (0, 23.7, 3.9), (2.4, 24.8, 3.2), (3.2, 27.2, 2.6)], [0.5, 0.55, 0.6, 0.55, 0.5], wimple, "head", 0.6, side=(0, 0, 1))
            m.lock([(-0.2, 31.9, 3.2), (-1.8, 31.2, 4.0), (-3.0, 29.8, 3.4)], [0.6, 0.7, 0.1], S.hair(hue, 5), "head", 0.5, small=True).lock([(0.2, 31.9, 3.2), (1.8, 31.2, 4.0), (3.0, 29.8, 3.4)], [0.6, 0.7, 0.1], S.hair(hue, 5), "head", 0.5, small=True)
        return m
    trousers(m, S.cloth([S.WOOL, None, S.SOOT, None, S.LINEN][look], 1, 38, 0.42, joints=(6,)))
    shirt(m, linen, puff=0.32)
    colour = [S.OCHRE, None, S.WOOL, None, S.MOSS][look]
    coat = S.over(S.cloth(colour, 1.1, 36 + look, 0.47, joints=(17,)), (S.ahead(-0.5, 0.5, 19.5, 24), S.cloth(S.LINEN, 0.6, 3, 0.55)), (S.every(S.ahead(-1.0, 1.0, 19.5, 22.6), 2, axis="up"), S.HIDE[3]))
    tunic(m, coat, 6.6, 0.36, 0.62, S.cloth(colour, 1.1, 36 + look, 0.47, joints=(17,)) if look == 0 else None, 15.6, S.cloth([S.MADDER, None, S.DARKHIDE, None, S.OCHRE][look], 0.4, 2, 0.46))
    belt(m, S.HIDE, S.IRON, 12.3, 1.0, 0.6, 1, look)
    winding = S.over(S.cloth(S.LINEN, 0.5, 6, 0.46), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.LINEN[1]))
    boots(m, S.DARKHIDE, 2.6, seed=5)
    m.mirrored(lambda: m.leg(6.0, 2.4, winding, 0.28, caps=(True, True)))
    hands(m, skin, look)
    if look == 0:
        face(m, skin, HAZEL, hue, 24, stubble=hue)
        short_hair(m, hue, 25, hat=True)
        straw_hat(m, S.MADDER, 26)
    elif look == 2:
        shoulders(m, S.leather(S.HIDE, 41, 0.46), 0.3, 21.4)
        face(m, skin, PALE_BLUE, hue, 26, old=1)
        beard(m, hue, 28, 2.8)
        long_hair(m, hue, 28, 22, fringe=False)
        cap(m, S.cloth(S.FOREST, 0.9, 29, 0.42), slouch=1.2)
    else:
        face(m, skin, GREEN, hue, 28, freckles=True, smile=True)
        short_hair(m, hue, 27, -1, sides=27.8)
        scarf = S.cloth(S.OCHRE, 1.2, 8, 0.5)
        m.trunk(24.7, 22.8, scarf, lambda y: 0.75 + 0.4 * (y - 23), caps=(True, True), extra=(23.8,))
        m.lock([(1.2, 23.4, 2.9), (1.6, 21.4, 3.5), (1.7, 19.0, 3.4)], [0.7, 0.8, 0.5], scarf, "chest", 0.4)
    return m


ROLES = {"cutthroat": (cutthroat, 3), "brute": (brute, 3), "archer": (archer, 3), "commoner": (commoner, 6)}


# ---- all of them

def make(job):
    """Builds one look and writes it; returns pictures of it if asked."""
    role, look, shots = job
    from soldiers import ROLES as SOLDIERS
    from townsfolk import ROLES as TOWNSFOLK
    recipe = {**ROLES, **TOWNSFOLK, **SOLDIERS}[role][0]
    name = f"{role}_{look}"
    meshes = []
    for detail, fine in ((1, 2), (0, 1)):
        m = recipe(look, detail)
        p, pic, shine = finish(m, fine)
        path = OUT / f"textures/entity/{name}{'' if detail else '_far'}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(pic).save(path)
        if shine.any():
            glow = pic.copy()
            glow[~shine] = 0
            Image.fromarray(glow).save(path.with_name(path.stem + "_glow.png"))
        meshes.append((m, p, (pic.shape[1], pic.shape[0])))
        if detail:
            seen = [draw([(p, m.faces, pic)], *view) for view in shots]
    write(OUT / f"people/{name}.json", meshes)
    a, b = meshes[0][0], meshes[1][0]
    return name, f"{name}: {len(a.faces)} faces, {meshes[0][2][0]}x{meshes[0][2][1]}; far {len(b.faces)}", seen


VIEWS = [((300, 470), -26, 7, 12.2, (0, 17.4, 0)), ((300, 470), 152, 7, 12.2, (0, 17.4, 0)), ((300, 470), -18, 3, 27, (0, 27, 0))]


def main():
    from soldiers import ROLES as SOLDIERS
    from townsfolk import ROLES as TOWNSFOLK
    args = sys.argv[1:]
    only = [a for a in args if not a.startswith("--") and not a.endswith(".png")]
    picture = next((a for a in args if a.endswith(".png")), None)
    jobs = [(role, look, VIEWS if picture else []) for role, (_, count) in {**ROLES, **TOWNSFOLK, **SOLDIERS}.items() if not only or role in only for look in range(count)]
    with ProcessPoolExecutor(4) as pool:
        done = list(pool.map(make, jobs))
    for _, line, _ in done:
        print(line)
    if picture:
        across = 3
        w, h = 900, 470
        im = Image.new("RGB", (w * across, h * -(-len(done) // across)))
        for i, (_, _, shots) in enumerate(done):
            for k, shot in enumerate(shots):
                im.paste(shot, (w * (i % across) + 300 * k, h * (i // across)))
        im.save(picture)


if __name__ == "__main__":
    main()
