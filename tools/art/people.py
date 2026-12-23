#!/usr/bin/env python3
"""Builds DYNASTY's people: a body, what it wears and a painted texture for every look.

    python3 tools/art/people.py                          # write all looks for the game
    python3 tools/art/people.py preview.png [role ...]   # and draw them
    python3 tools/art/people.py --only role ...          # write some

These are the bodies and the clothes; townsfolk.py dresses those who have a name, wardrobe.py everybody else.

A look is a recipe: it takes a Body with Minecraft's own proportions and puts clothes on it, in layers a little further out
than the body, so that they fit whoever wears them. See figure.py for how shapes, skin weights and textures come about, and stuff.py for the paints.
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

# A grown man, as Minecraft measures him: a head of 8x8x8, a body of 8x12x4, arms and legs of 4x12x4. Joints are the only heights at
# which anything bends.
HEAD_TOP, NECK, HIP = 32.0, 24.0, 12.0
WAIST, ELBOW, KNEE = (18.5, 17.0, 15.5, 14.0), (18.0, 17.0, 16.0), (7.0, 6.0, 5.0, 2.0)


def along(profile, y):
    """The outline at a height."""
    return profile[0][1:]


def smooth(t):
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


def between(y, high, low, upper, lower):
    """Bones around a joint: all of the upper one above, all of the lower one below."""
    t = min(1.0, max(0.0, (high - y) / (high - low)))
    return [(upper, 1 - t), (lower, t)] if 0 < t < 1 else [(lower if t else upper, 1.0)]


def trunk_bones(y):
    return between(y, 18.5, 15.5, "chest", "torso") if y > 14 else between(y, 14.0, 12.0, "torso", "hips")


def arm_bones(y):
    return between(y, 18.0, 16.0, "arm_r", "forearm_r") if y > 15 else between(y, 13.75, 12.75, "forearm_r", "hand_r")


def leg_bones(y):
    return between(y, 7.0, 5.0, "leg_r", "shin_r") if y > 3 else between(y, 2.0, 0.0, "shin_r", "foot_r")


def quarter(v):
    return float(np.floor(v * 4 + 0.5) / 4)


class Body(Figure):
    """A person to dress. The numbers say how much of a man's measure everything has; what comes out are blocks again, only a
    little wider or narrower."""

    def __init__(self, detail=1, shoulders=1.0, chest=1.0, waist=1.0, hips=1.0, depth=1.0, arms=1.0, legs=1.0, head=1.0, jaw=1.0, bust=0.0, belly=0.0):
        super().__init__(detail)
        self.kind = dict(shoulders=shoulders, chest=chest, waist=waist, hips=hips, depth=depth, arms=arms, legs=legs, head=head, jaw=jaw, bust=bust, belly=belly)
        wide, deep = max(4.0, quarter(2 * (chest + waist))), max(2.0, quarter(2 * depth + 0.3 * belly))
        arm, leg = max(1.5, quarter(2 * arms)), 2.0 if legs < 1.15 else quarter(2 * legs)
        # Half width, half depth, how far ahead (or aside) the middle lies.
        self.trunk_outline = [(NECK, wide, deep, quarter(0.3 * belly))]
        self.arm_outline = [(NECK, arm, max(2.0, arm), 6.0 if arm >= 2 else 4 + arm)]
        self.leg_outline = [(HIP, leg, max(2.0, leg), leg, 0.0)]
        self.head_outline = [(HEAD_TOP, 4.0, 4.0, 0.0)]
        self.hem = (0.4, 0.5)

    def trunk_outline_width(self, y):
        """Half the width and depth of the trunk, for what lies over it."""
        return self.trunk_outline[0][1:3]

    def front(self, grow=0.0):
        """Where the chest ends, with a layer of that thickness over it."""
        _, _, b, z = self.trunk_outline[0]
        return z + b + grow

    def back(self, grow=0.0):
        _, _, b, z = self.trunk_outline[0]
        return z - b - grow

    @staticmethod
    def level(grow, top, bottom):
        """Layers are of one thickness from top to bottom."""
        return float(np.mean([grow(y) for y in (top, (top + bottom) / 2, bottom)])) if callable(grow) else grow

    @staticmethod
    def heights(joints, top, bottom):
        return [top, *(y for y in joints if bottom + 0.2 < y < top - 0.2), bottom]

    # ---- parts of a body, and clothes along them; `grow` is how far off the body they are

    def trunk(self, top, bottom, paint, grow=0.0, cut=0.0, caps=(False, False), keep=None, extra=(), shift=0.0):
        g = self.level(grow, top, bottom)
        _, a, b, z = self.trunk_outline[0]
        if top > 23:
            top = NECK + (min(g, 0.6) if g > 0.2 else 0)
        if top > 14:
            bottom = max(bottom, HIP)
        return self.wrap([Ring((0, y, z + shift), a + g, b + g, 0, trunk_bones(y), split=3.0) for y in self.heights(WAIST, top, bottom)], paint, caps, keep)

    def arm(self, top, bottom, paint, grow=0.0, cut=0.0, caps=(False, False), extra=(), hang=0.0):
        """The right arm; wrap it in `mirrored` for both. `hang` lets a wide sleeve sag."""
        # Never quite in one plane with the trunk beside it.
        g = self.level(grow, top, bottom) + 0.03
        _, a, b, x = self.arm_outline[0]
        if top > 22:
            top, caps = NECK + 0.96 * g, (True, caps[1])
        old, self.group = self.group, "arm"
        self.wrap([Ring((-x, y, -hang * 0.5), a + g, b + g + hang * 0.5, 0, arm_bones(y)) for y in self.heights(ELBOW, top, bottom)], paint, caps)
        self.group = old
        return self

    def leg(self, top, bottom, paint, grow=0.0, cut=0.0, caps=(False, False), extra=()):
        """The right leg. Layers grow outwards and hardly inwards, so that the two do not run into each other."""
        g = self.level(grow, top, bottom)
        _, a, b, x, z = self.leg_outline[0]
        rings = [Ring((-x - g * 0.4, y, z), a + g * 0.6, b + g, 0, leg_bones(y)) for y in self.heights(KNEE, min(top, HIP), 0.0 if bottom < 2 else bottom)]
        return self.wrap(rings, paint, (True, True))

    def skirt(self, top, bottom, paint, grow=0.35, flare=0.6, cut=0.0, stiff=0.0, keep=None, inside=None, front=0.0):
        """Cloth around both legs: straight down, a little wider at the hem. Every corner follows the leg it hangs over."""
        def hang(p):
            t = min(1.0, max(0.0, (12.2 - p[1]) / 2.6)) * (0.96 - stiff)
            r = min(1.0, max(0.0, 0.5 - p[0] / 4))
            return [("hips", 1 - t), ("leg_r", t * r), ("leg_l", t * (1 - r))]
        _, a, b, z = self.trunk_outline[0]
        self.hem = (grow, flare)
        rings = []
        for y in self.heights((11.0, 9.6, 6.0, 3.0) if self.detail else (9.6, 4.0), top, bottom):
            t = 0.36 * flare * max(0.0, (12 - y) / 6)
            rings.append(Ring((0, y, z), a + grow + t, b + grow + t, 0, hang, split=2.0))
        self.wrap(rings, paint, (False, False), keep)
        # The far side of the cloth, seen from below or through a slit.
        n = len(rings)
        self.wrap([Ring(r.at, r.a - 0.1, r.b - 0.1, 0, r.bones, split=2.0) for r in rings][::-1], inside or paint, (False, False), keep and (lambda k, s: keep(n - 2 - k, s)))
        return self

    def strip(self, x, half, top, low, paint, grow, thick=0.15):
        """A band of cloth down the front, over trunk and skirt."""
        _, flare = self.hem
        rings = []
        for y in self.heights((*WAIST, 12.2, 9.6, 6.0), top, low):
            r = min(1.0, max(0.0, 0.5 - x / 4))
            t = min(1.0, max(0.0, (12.2 - y) / 2.6)) * 0.96
            hung = trunk_bones(y) if y > 12.2 else [("hips", 1 - t), ("leg_r", t * r), ("leg_l", t * (1 - r))]
            rings.append(Ring((x, y, self.front(grow + 0.36 * flare * max(0.0, (12 - y) / 6))), half, thick, 0, hung))
        return self.wrap(rings, paint)

    def crown(self, top, bottoms, paint, grow=0.4, cut=0.0, cap=True, shift=(0, 0), rows=None, teeth=0.0, seed=0):
        """A box around the head that reaches down differently on every side: hair, hoods, coifs. `bottoms` by side; `teeth` is how
        deep the pixels of its lower edge are bitten."""
        g = self.level(grow, top, 26)
        top = HEAD_TOP + g if top > 31 else top
        low = {s: bottoms.get(s, 99) for s in range(8)}
        # What reaches below the chin gives way there, not further up, when the head turns.
        ys = [y for y in sorted({top, *bottoms.values(), *([NECK] if min(bottoms.values()) < NECK else [])}, reverse=True) if y <= top]
        if teeth:
            paint = S.cut(paint, self.bitten(low, teeth, seed))
        rings = [Ring((shift[0], y, shift[1]), 4 + g, 4 + g, 0, "head" if y > 23.9 else [("head", 0.6), ("chest", 0.4)], split=2.0) for y in ys]
        return self.wrap(rings, paint, (cap, False), lambda k, s: ys[k + 1] >= low[s] - 1e-6)

    @staticmethod
    def bitten(low, teeth, seed):
        def f(p, s):
            if abs(s.n[1]) > 0.5:
                return np.zeros(p.shape[:-1], bool)
            x = p[..., 0]
            if s.n[2] > 0.5:
                edge = np.where(np.abs(x) < 2, low[FRONT], np.where(x > 0, low[FRONT_L], low[FRONT_R]))
            elif s.n[2] < -0.5:
                edge = np.where(np.abs(x) < 2, low[BACK], np.where(x > 0, low[BACK_L], low[BACK_R]))
            else:
                edge = np.full(p.shape[:-1], low[LEFT if s.n[0] > 0 else RIGHT], float)
            i = np.floor(np.where(abs(s.n[2]) > 0.5, x, p[..., 2]) + 1e-3).astype(int)
            bite = np.round(S._hash(i, i * 0 + int(round(2 * s.n[2] + s.n[0])), i * 0, seed) * teeth * 2) / 2
            return p[..., 1] < edge + bite
        return f

    def shell(self, paint, lining, grow, low, window, rim=0.5):
        """A box over the whole head with an opening in front: `window` is how far from the middle, from where up to where."""
        x, y0, y1 = window

        def opening(p, s):
            ax = np.abs(p[..., 0])
            # Its upper corners are stepped.
            return (s.n[2] > 0.5) & (p[..., 1] > y0) & ((ax < x) & (p[..., 1] < y1 - 1) | (ax < x - 1) & (p[..., 1] < y1))
        rings = [Ring((0, y, 0), 4 + grow, 4 + grow, 0, "head" if y > 23.9 else [("head", 0.6), ("chest", 0.4)]) for y in (HEAD_TOP + grow, NECK, low)]
        self.wrap(rings, S.cut(S.over(paint, (lambda p, s: opening(p + [0, 0, 0], s) | opening(p * [1, 1, 1] + [0.5, 0, 0], s) | opening(p - [0.5, 0, 0], s) | opening(p - [0, 0.5, 0], s), lambda p, s: paint(p, s) * 0.8)) if rim else paint, opening), (True, False))
        inner = [Ring((0, r.at[1] - (0.1 if i == 0 else 0), 0), r.a - 0.1, r.b - 0.1, 0, r.bones) for i, r in enumerate(rings)]
        return self.wrap(inner[::-1], S.cut(lining, lambda p, s: opening(p, type("Turned", (), {"n": -s.n})())), (False, True))


# ---- faces

def face(m, tint, eyes, brow, seed=0, old=0, scar=None, woman=False, grim=0.0, stubble=None, freckles=False, smile=False, blood=False, lips=None, warpaint=None,
         brows=None, lids=False, nose=0, mouth=0, patch=0, mole=None):
    """A head as every player has it, 8x8x8, and a face painted where Minecraft puts it: eyes in the fifth row, a white and an
    iris each, nose and mouth below. Two texels to the pixel leave room for lashes, lids and a line around the mouth.

    `brows` are "flat", "thin", "thick", "arched" or "grim"; `lids` half shut; `nose` 0 to 3: straight, broad, long, broken;
    `mouth` 0 to 3: straight, full, small, crooked; `patch` covers the eye on that side."""
    dark, deep = S.tone(tint, np.array(0.3)), S.tone(tint, np.array(0.14))
    light = S.tone(tint, np.array(0.9))
    white = np.array([240, 236, 226.0]) if not old else np.array([226, 216, 198.0])
    eyes = np.array(eyes, float)
    lash = S.tone(brow, np.array(0.1)) * 0.8
    skin = S.flesh(tint, seed)
    rose = np.array([204, 88, 74.0])
    lip = np.asarray(lips, float) if lips is not None else S.tone(tint, np.array(0.40)) * 0.7 + rose * (0.6 if woman else 0.16)

    def blend(colour, k):
        return lambda p, s: skin(p, s) * (1 - k) + np.asarray(colour, float) * k

    def spot(x0, x1, y0, y1):
        """The same patch on both sides of the nose."""
        return lambda p, s: (s.n[2] > 0.5) & (np.abs(p[..., 0]) >= x0) & (np.abs(p[..., 0]) < x1) & (p[..., 1] >= y0) & (p[..., 1] < y1)
    broad = (1.0, 1.5, 1.0, 1.0)[nose]
    tip = (26, 26, 25.5, 26)[nose]
    layers = [
        # Light on forehead, cheekbones and nose; shade at the temples and under the jaw.
        (S.ahead(-2, 2, 29.5, 31), blend(light, 0.22)), (spot(3.5, 4.1, 24, 32), blend(dark, 0.22)), (S.ahead(-4, 4, 24, 24.5), blend(dark, 0.3)),
        (spot(2, 3.5, 26, 26.5), blend(rose, 0.26 if woman else 0.14)), (spot(1.5, 3.5, 26.5, 27), blend(light, 0.3)),
        (S.ahead(-1, 1, tip, 28), blend(light, 0.34)), (S.ahead(-broad, broad, tip, tip + 0.5), blend(rose, 0.2)), (S.ahead(-broad, broad, tip - 0.5, tip), blend(dark, 0.26)),
        # Sockets, whites, irises: the upper half lies in the shadow of the lid.
        (spot(0.5, 3.5, 28, 28.5), blend(dark, 0.3)), (spot(1, 3, 27, 28), white), (spot(1, 3, 27.5, 28), white * 0.86),
        (spot(1, 2, 27, 28), eyes), (spot(1, 2, 27.5, 28), eyes * 0.55), (spot(1, 3, 28, 28.5), lash if woman or grim else blend(deep, 0.7)),
        (S.ahead(*((-1.0, 1.0), (-1.0, 1.0), (-0.5, 1.0), (-1.5, 1.0))[mouth], 25, 25.5), lip),
    ]
    if nose == 3:
        layers += [(S.ahead(-0.5, 1, 27.5, 28), blend(dark, 0.3)), (S.ahead(-1, 0, 26.5, 27), blend(dark, 0.24))]
    if mouth == 1:
        layers += [(S.ahead(-1.0, 1.0, 24.5, 25), lip * 1.18)]
    elif mouth == 3:
        layers += [(S.ahead(1.0, 1.5, 25.5, 26), lip)]
    if lids:
        layers += [(spot(1, 3, 27.5, 28), blend(dark, 0.36))]
    hair = S.tone(brow, np.array(0.3))
    brows = brows or ("grim" if grim else "arched" if woman else "flat")
    if woman:
        layers += [(spot(3, 3.5, 28, 28.5), lash), (S.ahead(-1.0, 1.0, 24.5, 25), blend(rose, 0.2))]
    else:
        layers += [(S.ahead(-1.5, 1.5, 24.5, 25), blend(dark, 0.2)), (spot(3, 3.5, 24.5, 26), blend(dark, 0.34 if old or grim else 0))]
    layers += {
        # Drawn down towards the nose.
        "grim": [(spot(0.5, 2, 28.5, 29), hair), (spot(1.5, 3.5, 29, 29.5), hair)],
        "flat": [(spot(1, 3.5, 29, 29.5), hair)],
        "thick": [(spot(0.5, 3.5, 29, 29.5), hair), (spot(1, 3, 29.5, 30), S.tone(brow, np.array(0.42)))],
        "thin": [(spot(1, 3, 29, 29.5), S.tone(brow, np.array(0.42)))],
        "arched": [(spot(1.5, 3, 29.5, 30), S.tone(brow, np.array(0.36))), (spot(1, 1.5, 29, 29.5), S.tone(brow, np.array(0.4))), (spot(3, 3.5, 29, 29.5), S.tone(brow, np.array(0.4)))],
    }[brows]
    if smile:
        layers += [(spot(1, 1.5, 25, 25.5), lip), (spot(1.5, 2, 25.5, 26), lip)]
    if old:
        crease = blend(deep, 0.24)
        layers += [(S.ahead(-2.5, 2.5, 30.5, 31), crease), (S.ahead(-1.5, 1.5, 31.5, 32), crease), (spot(1.5, 3, 26, 26.5), crease), (spot(1.5, 2, 25, 26), crease), (spot(3.5, 4, 27, 27.5), crease)]
    if freckles:
        layers += [(lambda p, s: spot(1.5, 3.5, 26, 27)(p, s) & ((np.floor(p[..., 0] * 2 + 0.01).astype(int) + np.floor(p[..., 1] * 2 + 0.01).astype(int)) % 2 == 0), blend(np.array([150, 82, 48.0]), 0.45))]
    if stubble is not None:
        def shadow(p, s):
            return (p[..., 1] < np.where((s.n[2] > 0.5) & (np.abs(p[..., 0]) < 3), 25, 26.5)) & (p[..., 2] > -0.5) & (s.n[1] < 0.8)
        layers.insert(0, (shadow, lambda p, s: skin(p, s) * 0.78 + np.array([10, 9, 10.0])))
    if warpaint is not None:
        layers += warpaint
    if scar is not None:
        layers += [(S.stamp(("x..", "x..", ".x.", ".x.", "..x", "..x", "..x"), scar + (0.5 if scar > 0 else -0.5), 30.0, letter="x"), blend(np.array([232, 150, 134.0]), 0.8))]
    if mole is not None:
        layers += [(S.ahead(mole[0], mole[0] + 0.5, mole[1], mole[1] + 0.5), deep)]
    if blood:
        layers += [(S.stamp(("xx", "x.", "x.", "x."), 1.5, 31.0, letter="x"), np.array([110, 18, 16.0]))]
    # An ear on either side, painted.
    layers += [(lambda p, s: (abs(s.n[0]) > 0.5) & (np.abs(p[..., 2] + 0.5) < 1) & (np.abs(p[..., 1] - 27.5) < 1.5), blend(light, 0.24)),
               (lambda p, s: (abs(s.n[0]) > 0.5) & (np.abs(p[..., 2] + 0.25) < 0.5) & (np.abs(p[..., 1] - 27.5) < 1), blend(dark, 0.5))]
    first = len(m.faces)
    m.wrap([Ring((0, HEAD_TOP, 0), 4, 4, 0, "head"), Ring((0, NECK, 0), 4, 4, 0, "head")], S.over(skin, *layers))
    m.head = m.faces[first:]
    if m.detail:
        m.part = "blink"
        lid = S.over(S.flesh(tint, seed, 0.5), (S.band(27, 27.5), lash))
        m.mirrored(lambda: m.box((-3, 27, 3.8), (-1, 28.5, 4.03), lid, "head"))
        m.part = "speak"
        m.box((-1, 24.5, 3.8), (1, 25.5, 4.03), S.over(S.plain((66, 16, 18)), (S.band(25, 25.5), np.array([226, 214, 196.0]))), "head")
        m.part = "body"
    if patch:
        hide = S.leather(S.DARKHIDE, 3, 0.36)
        m.box((0.75 * patch, 26.5, 4), (3.25 * patch, 28.75, 4.3), hide, "head")
        strap_ = lambda p, s: np.abs(p[..., 1] - 28.75 - 0.25 * patch * np.where(np.abs(s.n[2]) > 0.5, p[..., 0], 4 * np.sign(s.n[0])) * np.sign(s.n[2] or 1)) > 0.4  # noqa: E731
        m.wrap([Ring((0, 30.5, 0), 4.12, 4.12, 0, "head"), Ring((0, 27.0, 0), 4.12, 4.12, 0, "head")], S.cut(hide, strap_), (False, False))
    return m


# ---- hands

def hands(m, tint, seed=0, glove=None):
    """Where an arm ends: a block like the rest of it, bare or gloved."""
    base = glove or S.flesh(tint, seed + 5, 0.6)
    knuckles = S.over(base, (S.every(S.band(12.0, 12.5), 2), lambda p, s: base(p, s) * 0.8))
    return m.mirrored(lambda: m.arm(14.25 if glove else 14.0, 12, knuckles, 0.2 if glove else 0.01, caps=(True, True)))


# ---- hair and beards

def on_top(m, build):
    """Hair that stands up from the head; whoever puts on a hat presses it down."""
    old, m.part = m.part, "crown"
    build()
    m.part = old
    return m


def short_hair(m, colours, seed=0, part=1, thick=0.4, nape=25.8, sides=28.4, bald=False, hat=False, style=None):
    """Cropped at the sides, longer on top and swept to one side. Under a hat only what looks out from it."""
    h = S.hair(colours, seed)
    nape, sides = float(np.round(nape)), float(np.round(sides))
    if bald:
        return m.crown(29, {LEFT: 27, RIGHT: 27, BACK_L: 26, BACK_R: 26, BACK: 26}, h, 0.3, cap=False, teeth=1, seed=seed)
    # The parting: the hair falls low on one side of the brow and is swept off the other.
    left, right = (30, 29) if part > 0 else (29, 30)
    m.crown(33, {FRONT: 30, FRONT_L: left, FRONT_R: right, LEFT: sides, RIGHT: sides, BACK_L: nape, BACK_R: nape, BACK: nape}, h, 0.45 if not hat else 0.3, teeth=1.5, seed=seed)
    # In front of the ears.
    m.mirrored(lambda: m.box((-4.35, 27, 1.5), (-3.9, sides + 1, 3), h, "head", small=True))
    if not hat:
        x = 0.5 * part
        style = seed % 3 if style is None else style
        old, m.part = m.part, "crown"
        if style == 0:
            m.box((x - 3.5, 32, -2.5), (x + 3, 33.5, 5), h, "head")
            m.box((x - 2.5, 31, 4.2), (x + 1, 32.2, 5), h, "head", small=True)
        elif style == 1:
            m.box((-4, 32, -3.5), (4, 33, 4.9), h, "head")
        else:
            m.box((-3.5 + x, 32, 0), (3 + x, 33.5, 4.9), h, "head")
            m.box((-4, 32, -4), (4, 33, 0), h, "head")
        m.part = old
    return m


def long_hair(m, colours, seed=0, length=20.5, part=1, tied=False, braid=False, fringe=True, curtains=True):
    """Falls over shoulders and back; or is gathered into a tail or a braid that swings."""
    h = S.hair(colours, seed)
    gathered = tied or braid
    low = 25 if gathered else 23
    left, right = (30, 28) if part > 0 else (28, 30)
    if not fringe:
        left = right = 30
    m.crown(33, {FRONT: 30 if fringe else 31, FRONT_L: left, FRONT_R: right, LEFT: 26 if gathered else 23, RIGHT: 26 if gathered else 23, BACK_L: low, BACK_R: low, BACK: low}, h, 0.5, teeth=1.5, seed=seed)
    if gathered:
        band = S.leather(S.HIDE, 2, 0.5)
        m.box((-1, 27, -5.6), (1, 28.5, -4.3), band, "head")
        if curtains:
            # What has come loose at the temples.
            m.mirrored(lambda: m.box((-4.6, 25, 2.5), (-3.75, 29, 4.6), S.cut(h, m.bitten({s: 25 for s in range(8)}, 1.5, seed + 2)), "head", small=True))
        if braid:
            for i, (y, wide) in enumerate(((27.5, 1.25), (25.5, 1.0), (23.5, 1.25), (21.5, 1.0), (19.5, 1.25))):
                m.box((-wide, y - 2, -6.4 + 0.1 * (i % 2)), (wide, y, -4.6 - 0.1 * (i % 2)), h, "head" if i == 0 else "tail_1" if i < 3 else "tail_2")
            m.box((-0.75, 16.75, -6.0), (0.75, 17.5, -5.0), band, "tail_2", small=True)
            m.box((-1, 15.5, -6.2), (1, 16.75, -4.8), h, "tail_2")
        else:
            m.box((-1.5, 22.5, -6.6), (1.5, 29, -5), h, [("head", 0.5), ("tail_1", 0.5)])
            m.box((-1.25, 17.5, -6.4), (1.25, 22.5, -5.1), S.cut(h, m.bitten({s: 17.5 for s in range(8)}, 1.5, seed)), "tail_2")
        return m
    end = float(np.round(length * 2) / 2)
    tips = S.cut(h, m.bitten({s: end for s in range(8)}, 1.5, seed + 1))
    m.wrap([Ring((0, 25, -3.65), 3.9, 0.95, 0, "head"), Ring((0, 23.5, -3.65), 3.9, 0.95, 0, [("head", 0.4), ("chest", 0.6)]), Ring((0, end, -3.65), 3.9, 0.95, 0, "chest")], tips)
    if curtains:
        # On either side of the face, down in front of the shoulders.
        m.mirrored(lambda: m.wrap([Ring((-3.9, 29, 3.4), 0.75, 1.25, 0, "head"), Ring((-3.9, 24, 3.4), 0.75, 1.25, 0, "head"), Ring((-3.9, max(20.5, end), 3.4), 0.75, 1.25, 0, [("head", 0.5), ("chest", 0.5)])], tips))
    return m


def beard(m, colours, seed=0, long=1.5, full=1.0, moustache=True, forked=False, braided=False, side=9.0):
    """A block around the jaw and another hanging from it; `long` is how far it reaches below the chin, `side` how thick it may be on the cheeks."""
    h = S.hair(colours, seed, 0.44, shine=25.6)
    out = 0.34 + 0.2 * full
    mouth = S.over(h, (S.ahead(-1.0, 1.0, 25, 25.5), S.plain((92, 40, 34))))
    # Its upper edge climbs towards the ears.
    edge = lambda p, s: (s.n[2] > 0.5) & (p[..., 1] > np.where(np.abs(p[..., 0]) < 1, 25.5 if not moustache else 26, np.where(np.abs(p[..., 0]) < 3, 26, 27))) | (np.abs(s.n[0]) > 0.5) & (p[..., 1] > 27 - 1.0 * (p[..., 2] > 3))  # noqa: E731
    low = 24 - (0.5 if long > 0.5 else 0)
    wide = 4 + min(out, side)
    m.wrap([Ring((0, 27, 2 + out / 2), wide, 2 + out / 2, 0, "head"), Ring((0, low, 2 + out / 2), wide, 2 + out / 2, 0, "head")], S.cut(mouth, edge), (False, True))
    if long > 0.5:
        end = low - float(np.round(long * 2) / 2)
        z0, z1 = 2.4, 4 + out - 0.15
        for x0, x1, e in (((-3, -0.5, end), (0.5, 3, end)) if forked else ((-3, 3, end + (1 if long > 1.4 else 0)), (-2, 2, end) if long > 1.4 else (-3, 3, end))):
            deep = 0.12 if x1 == 2 else 0
            m.wrap([Ring(((x0 + x1) / 2, low + 0.02, (z0 + z1) / 2), (x1 - x0) / 2, (z1 - z0) / 2 - deep, 0, "head"), Ring(((x0 + x1) / 2, e, (z0 + z1) / 2), (x1 - x0) / 2, (z1 - z0) / 2 - deep, 0, "head")], h)
        if braided:
            for x in ((-1.75, 1.75) if forked else (0,)):
                w = 1.4 if forked else 2.15
                m.box((x - w, end + 0.5, z0 - 0.15), (x + w, end + 1.25, z1 + 0.15), S.metal(S.BRASS, 1), "head")
    if moustache:
        m.box((-2, 25.5, 4), (2, 26.25, 4 + out + 0.35), h, "head", small=True)
        if full > 0.9:
            m.mirrored(lambda: m.box((-3, 24.75, 4), (-2, 26, 4 + out + 0.3), h, "head", small=True))
    return m


# ---- clothes

def trousers(m, paint, low=1.6, grow=0.0):
    m.trunk(13.5, 12.0, paint, 0.05, caps=(False, True))
    return m.mirrored(lambda: m.leg(12.0, low, paint, 0.0))


def shirt(m, paint, sleeve=None, grow=0.1, wrist=13.3, puff=0.2, low=11.5, collar=None):
    """Trunk and sleeves; full sleeves are a block of their own over the forearm."""
    m.trunk(24, low, paint, 0.0)
    sleeve = sleeve or paint
    m.mirrored(lambda: m.arm(24, 13.25, sleeve, 0.07, caps=(True, True)))
    if puff >= 0.3:
        m.mirrored(lambda: m.arm(17.0, 13.75, sleeve, 0.25, caps=(True, True)))
    if collar is not None:
        m.trunk(24.0, 23.0, collar, 0.32)
    return m


def tunic(m, paint, length=6.5, grow=0.34, flare=0.55, sleeves=None, wrist=13.6, trim=None, split=False, top=23.4, under=None):
    """Down to the thighs or further, over everything beneath. `trim` paints hem, cuffs and neck."""
    body = paint
    if trim is not None:
        body = S.over(paint, (S.band(length - 0.1, length + 1.0), trim), (S.band(23, 25), trim))
    m.trunk(top, 11.8, body, grow)
    keep = None
    if split:
        keep = lambda k, s: s != FRONT or k < 1  # noqa: E731
    m.skirt(12.2, length, body, grow + 0.02, flare, keep=keep, inside=under or (lambda p, s: paint(p, s) * 0.6))
    if sleeves is not None:
        arm = S.over(sleeves, (S.band(wrist - 0.1, wrist + 0.9), trim)) if trim is not None else sleeves
        m.mirrored(lambda: m.arm(24, wrist, arm, grow * 0.8, caps=(True, True)))
    return m


def shoulders(m, paint, grow=0.5, low=20.6):
    """The yoke of a cape or a hood: a block over the chest and one over each upper arm."""
    m.trunk(24, low, paint, grow + 0.3, caps=(True, True))
    return m.mirrored(lambda: m.arm(24, low + 0.5, paint, grow + 0.15, caps=(True, True)))


def hood(m, paint, up=True, lining=None, mantle=True, seed=0):
    """Deep, with a fold behind; or thrown back upon the shoulders."""
    lining = lining or (lambda p, s: paint(p, s) * 0.45)
    if mantle:
        shoulders(m, paint)
    if not up:
        z = m.back(0.8)
        m.box((-3, 20.5, z - 2), (3, 24.75, z + 0.4), paint, "chest")
        m.box((-2, 19.5, z - 1.5), (2, 20.5, z + 0.2), paint, "chest", small=True)
        return m.trunk(24, 22.8, paint, 1.05, caps=(True, True))
    m.shell(paint, lining, 0.75, 23.5, (3.5, 23.4, 31.5))
    # Its rim stands out over the brow, and the cloth falls in a fold behind.
    m.box((-4.5, 31.5, 4.5), (4.5, 32.5, 5.5), paint, "head")
    m.mirrored(lambda: m.box((-4.5, 24.5, 4.5), (-3.5, 31.5, 5.25), S.over(paint, (lambda p, s: s.n[0] > 0.5, lining)), "head"))
    m.box((-3, 26.5, -6), (3, 32, -4.5), paint, "head")
    return m.box((-2, 25, -6.75), (2, 29.5, -5.8), paint, "head", small=True)


def belt(m, colours=S.HIDE, buckle=S.BRASS, y=12.6, high=1.1, grow=0.5, pouch=0, seed=0, tail=True):
    """A strap with a buckle, a loose end and what hangs from it. `pouch` counts the bags."""
    y, high = float(np.floor(y * 2) / 2), max(1.0, float(np.round(high * 2) / 2))
    strap = S.over(S.leather(colours, seed, 0.44), (S.every(S.band(y - 0.05, y + 0.45), 4), S.tone(colours, np.array(0.2))))
    m.trunk(y + high, y, strap, grow, caps=(True, True))
    f, b = m.front(grow), m.back(grow)
    gold = S.metal(buckle, seed, 0.5)
    m.box((-1.0, y - 0.25, f - 0.4), (1.0, y + high + 0.25, f + 0.3), S.over(gold, (S.ahead(-0.5, 0.5, y + 0.1, y + high - 0.1), S.tone(colours, np.array(0.15)))), trunk_bones(y + 0.5))
    if tail:
        m.box((1.25, y - 2.5, f - 0.1), (2, y + 0.5, f + 0.2), strap, "hips", small=True)
    bag = S.over(S.leather(colours, seed + 4, 0.52), (S.band(y - 1, y - 0.5), S.tone(colours, np.array(0.25))), (S.ahead(-3, -2.5, y - 1.5, y - 0.5), gold))
    for i in range(pouch):
        # One in front on the right, one behind on the left.
        x, z = (-2.75, f + 0.4) if i % 2 == 0 else (2.5, b - 0.4)
        m.box((x - 1, y - 2, z - 0.75), (x + 1, y + 0.25, z + 0.75), bag, "hips", small=i > 0)
    return m


def boots(m, colours=S.DARKHIDE, high=5.0, cuff=None, seed=0, straps=0, grow=0.28, toe=None, metal=None):
    """Shaft, foot and sole. `cuff` turns the top over; `toe` is another paint for the tip."""
    high = float(np.round(high * 2) / 2)
    shaft = metal or S.over(S.leather(colours, seed, 0.44), *[(S.band(y, y + 0.55), S.leather(colours, seed + 3, 0.68)) for y in np.round(np.linspace(2.0, high - 1.5, straps) * 2) / 2] if straps else [])
    foot = S.over(shaft if toe is None else S.over(shaft, (lambda p, s: (p[..., 2] > 1.0) & (p[..., 1] < 2), toe)), (S.band(-1, 0.5), S.leather(S.DARKHIDE, seed + 1, 0.2)))

    def one():
        m.leg(max(high, 1.5), 0, foot, grow)
        if cuff is not None:
            m.leg(high + 0.5, high - 1.0, cuff, grow + 0.25)
    return m.mirrored(one)


def bracers(m, paint, top=16.3, low=13.7, grow=0.42, both=True):
    one = lambda: m.arm(min(16.0, float(np.round(top * 2) / 2)), low, paint, max(0.3, grow), caps=(True, True))  # noqa: E731
    return m.mirrored(one) if both else one()


def cape(m, paint, wide=4.6, low=3.0, lining=None, collar=None, fall=1.0, clear=0.95):
    """A board of cloth, as Minecraft hangs it; on bones of its own, so that it drags behind whoever runs."""
    def hung(y):
        return [("chest", 1.0)] if y > 21 else between(y, 21.0, 19.0, "chest", "cape_1") if y > 18.5 else between(y, 18.0, 14.0, "cape_1", "cape_2") if y > 13 else between(y, 12.0, 8.0, "cape_2", "cape_3")
    half, z = float(np.round(min(6.0, max(5.0, wide)) * 2) / 2), m.back(clear)
    back = lining or (lambda p, s: paint(p, s) * 0.55)
    ys = [y for y in ((24, 21, 19, 16, 12, 8, 4) if m.detail else (24, 20, 14, 8)) if y > low + 1] + [low]
    m.wrap([Ring((0, y, z - 0.25 - 0.045 * (24 - y) * fall), half, 0.25, 0, hung(y)) for y in ys], S.over(paint, (lambda p, s: s.n[2] > 0.5, back)))
    if collar is not None:
        m.trunk(24, 22.5, collar, 0.9, caps=(True, True))
    return m


def strap(m, paint, right_high=True, grow=0.45, wide=0.62, y0=22.9, y1=13.6):
    """Slung across chest and back."""
    k = 1 if right_high else -1
    a = m.trunk_outline[0][1]
    for z in (m.front(grow) - 0.1, m.back(grow) + 0.1):
        top, low = np.array([-(a - 1.0) * k, 23.6, z]), np.array([(a - 1.0) * k, 13.2, z])
        middle = mix(top, low, 0.5)
        m.lock([top, middle], [wide] * 2, paint, "chest", 0.22 / wide).lock([middle, low], [wide] * 2, paint, [trunk_bones(middle[1]), trunk_bones(low[1])], 0.22 / wide)
    x = -(a - 1.0) * k
    return m.box((x - wide, 23.6, m.back(grow) - 0.1), (x + wide, 24 + grow, m.front(grow) + 0.1), paint, "chest", small=True)


def pauldrons(m, paint, big=1.0, layers=3, right=True, left=True, rim=None):
    """Plates over the shoulder, each stepping out from under the one above."""
    def one():
        old, m.group = m.group, "arm"
        _, a, b, x = m.arm_outline[0]
        for i in range(layers):
            out = 0.95 * big - 0.22 * i
            top = 24.9 + 0.6 * (big - 1) - 1.75 * i - (0.25 if i else 0)
            low = top - (2.0 if i == 0 else 1.75) - (0.25 if i == 0 else 0)
            p = paint if rim is None else S.over(paint, (S.band(low, low + 0.6), rim))
            m.box((-x - a - out, low, -b - out), (-x + a * 0.6 + 0.2 * i, top, b + out), p, "arm_r")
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
    """Breast and back in one; the breast stands out as a plate of its own."""
    p = paint if rim is None else S.over(paint, (S.band(23.5, 25), rim), (S.band(low - 0.3, low + 0.5), rim))
    m.trunk(24, low, p, 0.62, caps=(True, True))
    if ridge:
        a, f = m.trunk_outline[0][1], m.front(0.62)
        m.box((-a + 0.5, 17, f - 0.3), (a - 0.5, 23, f + 0.4), paint, "chest")
    return m


def tassets(m, paint, low=8.4, rim=None):
    """Plates over the thighs."""
    def one():
        for i in range(2):
            y = 12.5 - i * 2
            p = paint if rim is None else S.over(paint, (S.band(y - 2.5, y - 2.0), rim))
            m.leg(y, y - 2.5, p, 0.85 - 0.2 * i)
    return m.mirrored(one)


def greaves(m, paint, knee=True, rim=None):
    def one():
        m.leg(4.75, 1.5, paint if rim is None else S.over(paint, (S.band(1.5, 2.0), rim)), 0.42)
        if knee:
            _, a, b, x, z = m.leg_outline[0]
            m.box((-x - 1.5, 4.75, b - 0.3), (-x + 1.5, 7.25, b + 0.8), paint if rim is None else S.over(paint, (S.band(4.75, 5.25), rim)), [("leg_r", 0.5), ("shin_r", 0.5)])
    return m.mirrored(one)


def coif(m, paint, mantle=True, face_low=24.6):
    """A hood of rings around the face."""
    m.shell(paint, lambda p, s: paint(p, s) * 0.5, 0.35, 23.6, (3, 24.5, 31), rim=0)
    if mantle:
        shoulders(m, paint, 0.2, 21.2)
    return m


def hat(m, blocks, paint):
    """Blocks around the middle of the head: (half width, half depth, bottom, top[, aside, ahead])."""
    for a, b, low, top, *off in blocks:
        x, z = (*off, 0, 0)[:2]
        m.box((x - a, low, z - b), (x + a, top, z + b), paint, "head")
    return m


def kettle_hat(m, paint, rim=None):
    hat(m, [(4.6, 4.6, 30.5, 33), (3.5, 3.5, 33, 34)], paint)
    brim = S.over(paint, (lambda p, s: np.maximum(np.abs(p[..., 0]), np.abs(p[..., 2])) > 6, rim)) if rim else paint
    return hat(m, [(6.5, 6.5, 30, 30.75)], brim)


def helmet(m, paint, nasal=True, rim=None, plume=None, cheeks=False, tip=False):
    """An iron cap in two steps with a riveted band, a guard for the neck and one for the nose."""
    band = S.over(rim or paint, (S.every(S.band(30, 30.5), 4), S.STEEL[6]))
    hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 33.75)] + ([(1.5, 1.5, 33.75, 34.75), (0.5, 0.5, 34.75, 36)] if tip else []), paint)
    hat(m, [(4.8, 4.8, 29.75, 30.75)], band)
    m.box((-4.65, 26.5, -4.65), (4.65, 29.75, -2), paint, "head")
    if nasal:
        m.box((-0.5, 26.5, 4), (0.5, 30.75, 5.05), rim or paint, "head")
    if cheeks:
        m.mirrored(lambda: m.box((-4.65, 24.75, 0.5), (-4.05, 29.75, 4.65), paint, "head").box((-4.65, 24.75, 4.05), (-2.75, 29.75, 4.7), paint, "head"))
    if plume is not None:
        m.box((-0.75, 33.5, -4), (0.75, 36.5, 3), plume, "head")
        m.box((-0.75, 29, -6), (0.75, 35.5, -4), plume, "head")
    return m


def cap(m, paint, band=None, slouch=0.8, high=1.6):
    """Soft, pulled over one ear."""
    hat(m, [(4.6, 4.6, 30.5, 31.75)], band or paint)
    x = float(np.round(slouch))
    return hat(m, [(5.3, 5.15, 31.5, 32.5 + 0.5 * high, 0.5 * x, -0.25), (3.5, 3.5, 32.5, 33 + 0.5 * high, 0.75 * x, -0.75)], paint)


def straw_hat(m, ribbon=S.MADDER, seed=0):
    straw = S.plait(S.STRAW, seed)
    hat(m, [(4.6, 4.6, 31, 33.5), (3.5, 3.5, 33.5, 34.25)], straw)
    hat(m, [(4.8, 4.8, 31, 31.9)], S.cloth(ribbon, 0.6, seed))
    return hat(m, [(7.5, 7.5, 30.5, 31.25)], straw)


def apron(m, paint, bib=True, low=5.0):
    """Tied in front of the body; what is behind stays open."""
    front = lambda k, s: s in (FRONT, FRONT_L, FRONT_R)  # noqa: E731
    m.skirt(12.8, low, paint, 0.72, 0.6, keep=front)
    if bib:
        m.trunk(20.5, 12.4, paint, 0.6, keep=lambda k, s: s == FRONT)
        f = m.front(0.45)
        m.mirrored(lambda: m.box((-2.75, 20.25, f - 0.3), (-2, 24, f + 0.2), paint, "chest", small=True))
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
    """A torn hem below whatever skirt was put on last."""
    near, flare = m.hem
    m.skirt(y + 0.5, y - long, S.torn(paint, y, long, seed), near + 0.06, flare)
    m.hem = near, flare
    return m


def knife(m, x=4.3, seed=0):
    """Strapped to the thigh, under the hand."""
    side = "leg_l" if x > 0 else "leg_r"
    k = np.sign(x)
    out = m.leg_outline[0][1] * 2 + 0.4
    m.box((k * (out - 0.3), 4.5, -0.75), (k * (out + 0.4), 9, 0.75), S.over(S.leather(S.DARKHIDE, seed), (S.band(8, 8.5), S.metal(S.BRASS, seed))), side, small=True)
    m.box((k * (out - 0.2), 9, -0.5), (k * (out + 0.3), 11.5, 0.5), S.wood(S.OAK, seed), side, small=True)
    return m


def quiver(m, seed=0):
    """Slung across the back; the feathers show over the right shoulder."""
    hide = S.over(S.leather(S.HIDE, 12 + seed, 0.46), (S.every(S.band(0, 40), 5, 1, "up"), S.DARKHIDE[2]))
    z = m.back(1.75)
    pivot, lean = (0.5, 17, z), (0, 0, 28)
    m.box((-1.5, 13.5, z - 1.25), (1.5, 24, z + 1.25), hide, "chest", lean, pivot)
    m.box((-1.75, 23, z - 1.5), (1.75, 24.5, z + 1.5), S.leather(S.DARKHIDE, 5, 0.6), "chest", lean, pivot)
    for i, (x, dz, h) in enumerate(((-0.75, 0.5, 2.5), (0.6, 0.6, 3.25), (0, -0.6, 2.75))):
        m.box((x - 0.2, 24.5, z + dz - 0.2), (x + 0.2, 24.5 + h, z + dz + 0.2), S.even(S.OAK, 0.6), "chest", lean, pivot, small=True)
        m.box((x - 0.5, 25 + h - 1.75, z + dz - 0.5), (x + 0.5, 24.6 + h, z + dz + 0.5), S.even(S.MADDER if i % 2 else S.LINEN, 0.6), "chest", lean, pivot, small=True)
    strap(m, S.leather(S.DARKHIDE, 3, 0.5), True, 0.62, 0.5)
    return m


# Everybody without a name is put together from the pieces in wardrobe.py; those who have one are in townsfolk.py.
ROLES = {}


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
