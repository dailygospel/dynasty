#!/usr/bin/env python3
"""Builds DYNASTY's people: GeckoLib models on the standard skeleton, each with its own clothes, face and painted texture.

    python3 tools/art/people.py [preview.png [role ...]]

One texel per pixel of the model, like the player's skin. A look is a list of garments; garments are functions that add
boxes to bones. Elbows, knees and waist get a ring that turns halfway, so that a bent limb has no gap.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import paint as P  # noqa: E402
from model import SIDES, Box, Sheet, draw, dump, num, texels  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
# bone: parent, pivot. The same as dev.dynasty.combat.anim.Bone, plus the rings.
BONES = {
    "root": (None, (0, 0, 0)), "hips": ("root", (0, 12, 0)), "torso": ("hips", (0, 12, 0)), "chest": ("torso", (0, 17, 0)), "waist": ("torso", (0, 17, 0)),
    "neck": ("chest", (0, 24, 0)), "head": ("neck", (0, 24, 0)),
    "arm_r": ("chest", (-6, 22, 0)), "elbow_r": ("arm_r", (-6, 17, 0)), "forearm_r": ("arm_r", (-6, 17, 0)), "hand_r": ("forearm_r", (-6, 13, 0)),
    "arm_l": ("chest", (6, 22, 0)), "elbow_l": ("arm_l", (6, 17, 0)), "forearm_l": ("arm_l", (6, 17, 0)), "hand_l": ("forearm_l", (6, 13, 0)),
    "leg_r": ("hips", (-2, 12, 0)), "knee_r": ("leg_r", (-2, 6, 0)), "shin_r": ("leg_r", (-2, 6, 0)), "foot_r": ("shin_r", (-2, 1.5, 0)),
    "leg_l": ("hips", (2, 12, 0)), "knee_l": ("leg_l", (2, 6, 0)), "shin_l": ("leg_l", (2, 6, 0)), "foot_l": ("shin_l", (2, 1.5, 0)),
}
SHEET = 128


class Person:
    def __init__(self):
        self.boxes = []

    def add(self, bone, lo, size, paint, grow=0.0, turn=None, pivot=None):
        hi = [a + s for a, s in zip(lo, size)]
        self.boxes.append((bone, Box(lo, hi, paint, turn=turn, pivot=pivot, grow=grow)))
        return self

    def both(self, bone, lo, size, paint, grow=0.0, turn=None, pivot=None):
        """The same on the right (as given) and mirrored on the left."""
        self.add(bone + "_r", lo, size, paint, grow, turn, pivot)
        self.add(bone + "_l", (-lo[0] - size[0], lo[1], lo[2]), size, paint, grow, turn and (turn[0], -turn[1], -turn[2]), pivot and (-pivot[0], pivot[1], pivot[2]))
        return self


# ---- the body

def face(skin, eyes, brow, seed, beard=None, scar=False, old=False, tired=True, woman=False):
    """Eyes two texels wide with a lid above, a shadow under brow and cheek, a mouth; a woman's face is lit where a man's is hollow."""
    base = P.flesh(skin, seed)

    def at(x, y):
        return lambda p, side, box: (side == "north") & (np.floor(p[..., 0]) == x) & (np.floor(p[..., 1]) == y)

    def row(xs, y):
        return lambda p, side, box: (side == "north") & np.isin(np.floor(p[..., 0]), xs) & (np.floor(p[..., 1]) == y)
    white = np.array([226, 216, 200.0])
    decals = [
        (row((-3, 2), 28), white), (row((-2, 1), 28), eyes),
        (row((-3, -2, 1, 2), 29), brow[1]),
        (row((-1, 0), 25), skin[0] * 0.92), (row((-2, 1), 25), skin[1]),
        (row((-4, 3), 26), skin[1]), (row((-4, 3), 25), skin[1]),
    ]
    if woman:
        rose = np.array([186, 92, 80.0])
        smooth = P.over(base, *((row(range(-4, 4), y), skin[3]) for y in (24, 25, 26, 27)))
        return P.over(smooth,
                      (row((-3, 2), 28), white), (row((-2, 1), 28), eyes),
                      (row((-3, -2, 1, 2), 29), brow[1] * 0.6 + skin[2] * 0.4 if old else brow[1]),
                      (row((-3, 2), 26), skin[3] * 0.8 + rose * 0.2), (row((-1, 0), 25), skin[2] * 0.45 + rose * 0.55),
                      (row((-4, 3), 24), skin[2]), (row((-1, 0), 24), skin[3] * 0.96),
                      *([(row((-4, 3), 28), skin[2]), (row((-2, 1), 30), skin[2]), (row((-3, 2), 27), skin[2])] if old else []),
                      *([(at(1, y), np.array([214, 140, 122.0])) for y in (26, 27, 29, 30)] if scar else []))
    if tired:
        decals.append((row((-3, -2, 1, 2), 27), skin[1] * 1.02))
    if scar:
        decals += [(at(1, y), np.array([214, 140, 122.0])) for y in (26, 27, 29, 30)]
    if old:
        decals += [(row((-2, 1), 30), skin[2] * 0.97), (at(-3, 26), skin[1]), (at(2, 26), skin[1])]
    if beard is not None:
        stubble = P.hair(beard, seed, 0.45)
        decals.insert(0, (lambda p, side, box: (side != "up") & (p[..., 1] < 26) & (p[..., 2] > 0) & (P.grain(p, seed + 4) > 0.3), stubble))
    return P.over(base, *decals)


def head(m, paint, skin, seed=0, ears=True, nose=2):
    m.add("head", (-4, 24, -4), (8, 8, 8), paint)
    m.add("head", (-1, 26, 4), (2, nose, 1), P.flesh(skin, seed, 0.72), 0.02 if nose == 2 else -0.1)
    if ears:
        m.add("head", (-5, 26, -1), (1, 3, 2), P.flesh(skin, seed + 1, 0.5), -0.05).add("head", (4, 26, -1), (1, 3, 2), P.flesh(skin, seed + 1, 0.5), -0.05)
    m.add("neck", (-2, 23, -2), (4, 2, 4), P.flesh(skin, seed + 2, 0.4), 0.1)


def limb(m, bone, joint, lower, x, y, h, low, paint, lower_paint, joint_paint=None, grow=0.0, lower_grow=0.0, width=4):
    m.both(bone, (x, y, -2), (width, h, 4), paint, grow)
    m.both(joint, (x, low[0] + low[1] - 1, -2), (width, 2, 4), joint_paint or paint, max(grow, lower_grow) - 0.06)
    m.both(lower, (x, low[0], -2), (width, low[1], 4), lower_paint, lower_grow)


def body(m, chest, belly, sleeve, forearm, skin, legs, shins, grow=0.0, arm_grow=0.0, hand=None):
    """A clothed trunk with limbs; every cloth may be another."""
    m.add("chest", (-4, 17, -2), (8, 7, 4), chest, grow)
    m.add("waist", (-4, 16, -2), (8, 2, 4), belly, grow - 0.05)
    m.add("torso", (-4, 12, -2), (8, 5, 4), belly, grow)
    limb(m, "arm", "elbow", "forearm", -8, 17, 7, (14, 3), sleeve, forearm, sleeve, arm_grow, 0.0)
    m.both("hand", (-8, 12, -2), (4, 3, 4), hand or P.flesh(skin, 9, 0.6), -0.12)
    m.both("hand", (-5, 12, 1), (1, 2, 1), hand or P.flesh(skin, 9, 0.68), 0.1)
    limb(m, "leg", "knee", "shin", -4, 6, 6, (1, 5), legs, shins, legs, 0.02, 0.0)


def boots(m, colours, high=4, cuff=None, seed=0):
    paint = P.leather(colours, seed, 0.5)
    m.both("foot", (-4, 0, -2), (4, 2, 5), P.over(paint, (lambda p, s, x: p[..., 1] < 1, colours[0])), 0.12)
    m.both("shin", (-4, 1, -2), (4, high, 4), paint, 0.22)
    if cuff is not None:
        m.both("shin", (-4, high, -2), (4, 2, 4), cuff, 0.45)


def skirt(m, paint, length=5, grow=0.3):
    """The lower part of a tunic, split between the legs, so that it walks with them."""
    m.both("leg", (-4, 12 - length, -2), (4, length, 4), paint, grow)
    m.add("hips", (-4, 11, -2), (8, 2, 4), paint, grow + 0.05)


def belt(m, colours, buckle=P.BRASS, y=12, grow=0.42, pouch=True, seed=0):
    m.add("torso", (-4, y, -2), (8, 2, 4), P.leather(colours, seed, 0.55), grow)
    m.add("torso", (-1, y, 2), (2, 2, 1), P.metal(buckle, seed, 0.65), -0.1)
    if pouch:
        m.add("hips", (-5, 9, -1), (1, 3, 3), P.leather(colours, seed + 1, 0.6, stitch=True), 0.15)


def bracers(m, colours, seed=0, unit_grow=0.3):
    m.both("forearm", (-8, 14, -2), (4, 3, 4), P.leather(colours, seed, 0.5, stitch=True), unit_grow)


def hood(m, paint, up=True, mantle=True):
    """A hood with a face opening, and the shoulder cape that comes with it."""
    if up:
        m.add("head", (-4, 32, -4), (8, 1, 8), paint, 0.55).add("head", (-5, 24, -4), (1, 8, 7), paint, 0.1).add("head", (4, 24, -4), (1, 8, 7), paint, 0.1)
        m.add("head", (-4, 24, -5), (8, 8, 1), paint, 0.55).add("head", (-4, 31, 4), (8, 1, 1), paint, 0.35)
        m.add("head", (-2, 28, -7), (4, 4, 2), paint, 0.1, turn=(-24, 0, 0))
        m.add("head", (-5, 23, 2), (1, 3, 2), paint, 0.2).add("head", (4, 23, 2), (1, 3, 2), paint, 0.2)
    else:
        m.add("chest", (-4, 23, -4), (8, 2, 3), paint, 0.3)
    if mantle:
        m.add("chest", (-5, 21, -3), (10, 3, 6), paint, 0.12).add("chest", (-3, 23, -3), (6, 2, 6), paint, 0.05)


def hair(m, colours, seed=0, back=6, top=0.35, fringe=True, sides=5):
    h = P.hair(colours, seed)
    m.add("head", (-4, 30, -4), (8, 2, 8), h, top)
    m.add("head", (-4, 32 - back, -4), (8, back, 2), h, top - 0.02)
    m.add("head", (-4, 32 - sides, -3), (1, sides, 4), h, top - 0.05).add("head", (3, 32 - sides, -3), (1, sides, 4), h, top - 0.05)
    if fringe:
        m.add("head", (-3, 30, 3), (3, 2, 1), h, top + 0.05, turn=(0, 0, 8)).add("head", (1, 30, 3), (3, 1, 1), h, top + 0.05)


def beard(m, colours, seed=0, long=2, wide=3):
    h = P.hair(colours, seed, 0.55)
    m.add("head", (-4, 24, 1), (1, 3, 3), h, 0.12).add("head", (3, 24, 1), (1, 3, 3), h, 0.12)
    m.add("head", (-3, 24, 4), (6, 1, 1), h, 0.1).add("head", (-2, 26, 4), (4, 1, 1), h, 0.08)
    m.add("head", (-wide, 24 - long, 2), (2 * wide, long, 3), h, 0.0)
    if long > 2:
        m.add("head", (-1, 24 - long - 2, 3), (2, 2, 2), h, 0.0)


# ---- outlaws: worn wool, patched leather, stolen iron

def patched(base, colour, seed):
    """Square patches with stitches."""
    def test(p, s, x):
        q = np.floor((p + [40, 0, 40]) / 3)
        return P._hash(q[..., 0].astype(int), q[..., 1].astype(int), q[..., 2].astype(int), seed) > 0.86
    return P.over(base, (test, P.cloth(colour, 0.2, 0.2, False, seed)))


def cutthroat(look):
    m = Person()
    wool = [P.MOSS, P.SOOT, P.MADDER][look]
    skin = [P.SKIN, P.TAN, P.PALE][look]
    hue = [P.BROWN_HAIR, P.BROWN_HAIR, P.RED_HAIR][look]
    tunic = patched(P.cloth(wool, seed=look), P.HIDE if look != 1 else P.WOOL, 20 + look)
    hose = P.cloth([P.WOOL, P.DARKHIDE, P.SOOT][look], 0.3, seed=5 + look, light=0.42)
    linen = P.cloth(P.LINEN, 0.35, 0.2, seed=7, light=0.4)
    body(m, tunic, tunic, linen if look == 0 else tunic, linen, skin, hose, hose, 0.05, 0.03)
    # A leather jerkin, laced in front.
    jerkin = P.over(P.leather([P.HIDE, P.DARKHIDE, P.HIDE][look], 30 + look, 0.52, stitch=True),
                    (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1), P.DARKHIDE[0]),
                    (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1) & (np.floor(p[..., 1] + p[..., 0]) % 2 == 0), P.LINEN[1]))
    m.add("chest", (-4, 17, -2), (8, 7, 4), jerkin, 0.3)
    m.add("waist", (-4, 16, -2), (8, 2, 4), jerkin, 0.26)
    m.add("torso", (-4, 13, -2), (8, 4, 4), jerkin, 0.3)
    skirt(m, tunic, 4, 0.28)
    belt(m, P.DARKHIDE, P.IRON, seed=look, grow=0.46)
    m.add("hips", (4, 8, -1), (1, 5, 1), P.leather(P.HIDE, 4), 0.25).add("hips", (4, 12, -1), (1, 2, 1), P.wood(P.OAK), 0.05)  # a knife
    boots(m, P.DARKHIDE, 4, P.leather(P.HIDE, 8, 0.45), look)
    bracers(m, P.HIDE, look)
    if look == 0:
        head(m, face(skin, np.array([64, 82, 60.0]), hue, 1, beard=hue, scar=True), skin, 1, ears=False)
        hood(m, P.cloth(P.MOSS, 0.4, 0.2, seed=3, light=0.4))
    elif look == 1:
        cloth = P.cloth(P.MADDER, 0.4, 0.15, seed=9, light=0.5)
        head(m, face(skin, np.array([52, 38, 28.0]), hue, 2), skin, 2)
        hair(m, hue, 2, back=7)
        # A scarf over mouth and nose, knotted behind, with its corner on the breast.
        m.add("head", (-4, 24, -4), (8, 3, 8), cloth, 0.4).add("head", (-1, 24, 4), (2, 3, 1), cloth, 0.35)
        m.add("chest", (-2, 21, 2), (4, 3, 1), cloth, 0.2, turn=(6, 0, 0)).add("head", (-1, 24, -6), (2, 2, 2), cloth, 0.0)
        m.add("chest", (-5, 22, -3), (10, 2, 6), P.cloth(P.SOOT, 0.4, seed=4), 0.15)
    else:
        head(m, face(skin, np.array([88, 110, 128.0]), hue, 3), skin, 3)
        beard(m, hue, 3, 1)
        # A dented kettle hat, somebody else's once.
        iron = P.metal(P.IRON, 5, 0.52, rust=0.3)
        m.add("head", (-4, 30, -4), (8, 3, 8), iron, 0.4).add("head", (-3, 33, -3), (6, 1, 6), iron, 0.35)
        m.add("head", (-6, 29, -6), (12, 1, 12), iron, 0.05).add("head", (-1, 34, -4), (2, 1, 8), iron, -0.1)
        m.add("chest", (-5, 21, -3), (10, 3, 6), P.mail(P.RUST, 6), 0.1)
        hair(m, hue, 4, back=6, top=0.2, fringe=False)
    return m


def brute(look):
    m = Person()
    skin = [P.TAN, P.PALE, P.SKIN][look]
    hue = [P.BROWN_HAIR, P.RED_HAIR, P.GREY_HAIR][look]
    pelt = [P.FUR, P.WOLF, P.FUR][look]
    flesh = P.flesh(skin, 11 + look, 0.6)
    ink = np.array([62, 78, 92.0])
    tattoo = P.over(flesh, (lambda p, s, x: np.abs(((p[..., 1] + 0.9 * np.abs(p[..., 2])) % 4) - 1.5) < 0.6, ink)) if look == 1 else flesh
    padded = P.over(P.cloth([P.WOOL, P.OCHRE, P.WOAD][look], 0.25, 0.14, seed=look, light=0.44),
                    (lambda p, s, x: (s not in ("up", "down")) & (np.floor(p[..., 0] + p[..., 2] + 40) % 3 == 0), [P.WOOL, P.OCHRE, P.WOAD][look][0] * 1.1))
    hose = P.cloth(P.SOOT if look != 2 else P.WOOL, 0.3, seed=8, light=0.42)
    body(m, padded, padded, tattoo if look != 2 else P.cloth(P.LINEN, 0.35, seed=5, light=0.35), flesh, skin, hose, hose, 0.35, 0.3)
    skirt(m, padded, 5, 0.42)
    # Straps across the chest, a plate of iron over the heart.
    strap = P.leather(P.DARKHIDE, 3, 0.6, stitch=True)
    m.add("chest", (-1, 15, 2), (2, 11, 1), strap, -0.1, turn=(0, 0, 38), pivot=(0, 20.5, 2.5)).add("chest", (-1, 15, -3), (2, 11, 1), strap, -0.1, turn=(0, 0, -38), pivot=(0, 20.5, -2.5))
    m.add("chest", (0, 19, 2), (4, 4, 1), P.metal(P.IRON, 9, 0.5, rust=0.35), 0.15)
    belt(m, P.HIDE, P.IRON, 12, 0.62, True, look)
    m.add("torso", (-4, 14, -2), (8, 1, 4), P.leather(P.DARKHIDE, 2), 0.55)
    # A pelt over the shoulders.
    m.add("chest", (-6, 22, -3), (12, 3, 6), P.fur(pelt, 4 + look), 0.2).add("chest", (-5, 17, -4), (10, 6, 1), P.fur(pelt, 5 + look, 0.42), 0.2)
    m.both("arm", (-9, 21, -3), (5, 3, 6), P.fur(pelt, 6 + look), 0.0)
    boots(m, P.HIDE, 4, P.fur(pelt, 7, 0.55), look)
    m.both("forearm", (-8, 14, -2), (4, 3, 4), P.over(P.leather(P.DARKHIDE, 6, 0.5), (lambda p, s, x: (np.floor(p[..., 1]) == 15) & (np.floor(p[..., 0] + p[..., 2] + 40) % 2 == 0), P.IRON[4])), 0.42)
    head(m, face(skin, np.array([58, 44, 34.0]), hue, 5 + look, beard=hue, scar=look == 2, old=look == 2), skin, 5, nose=2)
    if look == 0:
        beard(m, hue, 5, 4)
        m.add("head", (-1, 31, -4), (2, 3, 9), P.hair(hue, 6, 0.6), 0.1).add("head", (-1, 25, -6), (2, 8, 2), P.hair(hue, 7), 0.05)  # a shaved head with a crest
    elif look == 1:
        beard(m, hue, 6, 3)
        hair(m, hue, 6, back=8, sides=6)
        # The wolf's own head for a cap.
        m.add("head", (-4, 32, -4), (8, 2, 8), P.fur(pelt, 11, 0.6), 0.45).add("head", (-2, 32, 4), (4, 2, 3), P.fur(pelt, 12, 0.7), 0.1)
        m.add("head", (-4, 34, -1), (2, 2, 1), P.fur(pelt, 13, 0.4), 0.05).add("head", (2, 34, -1), (2, 2, 1), P.fur(pelt, 13, 0.4), 0.05)
        m.add("head", (-1, 33, 7), (2, 1, 1), P.flat((28, 24, 24)), -0.1)
    else:
        beard(m, hue, 7, 2)
        iron = P.metal(P.IRON, 7, 0.5, rust=0.2)
        m.add("head", (-4, 30, -4), (8, 3, 8), iron, 0.42).add("head", (-3, 33, -3), (6, 1, 6), iron, 0.3)
        m.add("head", (-1, 26, 4), (2, 5, 1), iron, 0.18).add("head", (-4, 30, -4), (8, 1, 8), P.metal(P.BRASS, 7, 0.5), 0.55)
        m.add("head", (-4, 24, -4), (8, 6, 2), P.mail(P.IRON, 4), 0.35)
    return m


def archer(look):
    m = Person()
    skin = [P.SKIN, P.PALE, P.TAN][look]
    hue = [P.BLOND_HAIR, P.BROWN_HAIR, P.BROWN_HAIR][look]
    wool = [P.WOOL, P.MOSS, P.OCHRE][look]
    tunic = P.cloth(wool, seed=20 + look, light=0.48)
    linen = P.cloth(P.LINEN, 0.35, 0.2, seed=17, light=0.42)
    hose = P.cloth([P.MOSS, P.WOOL, P.WOAD][look], 0.3, seed=15 + look, light=0.4)
    body(m, tunic, tunic, tunic if look == 1 else linen, linen, skin, hose, hose, 0.12, 0.05)
    skirt(m, tunic, 5, 0.3)
    belt(m, P.HIDE, P.BRASS, seed=look, grow=0.36)
    boots(m, P.HIDE, 5, P.leather(P.DARKHIDE, 9, 0.5), look)
    # A guard on the bow arm, a glove on the other.
    m.add("forearm_l", (4, 14, -2), (4, 3, 4), P.leather(P.DARKHIDE, 3, 0.55, stitch=True), 0.35)
    m.add("hand_r", (-8, 12, -2), (4, 3, 4), P.leather(P.HIDE, 4, 0.55), 0.0)
    # The quiver, slanting across the back, held by a strap.
    strap = P.leather(P.DARKHIDE, 3, 0.6)
    tilt, pin = (0, 0, 28), (0, 19, -4)
    m.add("chest", (-2, 13, -6), (4, 10, 3), P.leather(P.HIDE, 12, 0.5, stitch=True), 0.05, tilt, pin).add("chest", (-2, 22, -6), (4, 1, 3), P.leather(P.DARKHIDE, 5, 0.7), 0.25, tilt, pin)
    feather = P.cloth(P.LINEN, 0.3, 0.3, False, 5, 0.75)
    red = P.cloth(P.MADDER, 0.3, 0.3, False, 5, 0.7)
    for i, (x, z, h, c) in enumerate(((-2, -5, 3, feather), (0, -6, 4, feather), (1, -4, 3, red), (-1, -4, 2, feather))):
        m.add("chest", (x, 23, z), (1, h, 1), c, -0.12, tilt, pin)
    m.add("chest", (-1, 15, 2), (1, 11, 1), strap, -0.1, (0, 0, -40), (0, 20.5, 2.5))
    head(m, face(skin, [np.array([74, 104, 130.0]), np.array([70, 92, 58.0]), np.array([60, 42, 30.0])][look], hue, 12 + look, beard=hue if look == 2 else None), skin, 12, ears=look != 1)
    if look == 0:
        hair(m, hue, 12, back=7)
        # A felt cap with a turned-up brim and a feather.
        felt = P.cloth(P.MOSS, 0.25, 0.15, False, 13, 0.5)
        m.add("head", (-4, 31, -4), (8, 2, 8), felt, 0.5).add("head", (-3, 33, -4), (6, 1, 7), felt, 0.3)
        m.add("head", (-5, 31, -5), (10, 1, 9), P.cloth(P.MOSS, 0.2, 0.1, False, 14, 0.34), 0.15).add("head", (4, 31, -5), (1, 4, 3), P.cloth(P.MADDER, 0.5, 0.2, False, 3, 0.7), -0.2, turn=(-28, 0, -8))
        hood(m, P.cloth(P.WOOL, 0.35, seed=19, light=0.36), up=False)
    elif look == 1:
        hood(m, P.cloth(P.SOOT, 0.4, 0.2, seed=23, light=0.5))
        m.add("head", (-3, 30, 3), (6, 1, 1), P.hair(hue, 3), 0.1)
    else:
        hair(m, hue, 14, back=6, sides=4)
        band = P.cloth(P.LINEN, 0.3, 0.1, False, 3, 0.45)
        m.add("head", (-4, 29, -4), (8, 1, 8), band, 0.44).add("head", (-1, 25, -6), (1, 5, 1), band, 0.1).add("head", (0, 26, -6), (1, 4, 1), band, 0.05)
        m.add("chest", (-5, 21, -3), (10, 3, 6), P.leather(P.DARKHIDE, 24, 0.5, stitch=True), 0.12)
    return m


# ---- Ostrane's own people

def commoner(look):
    m = Person()
    skin = [P.SKIN, P.PALE, P.TAN][look]
    hue = [P.BROWN_HAIR, P.BLOND_HAIR, P.GREY_HAIR][look]
    if look == 1:
        # A long woad gown under a linen apron, hair in a coif.
        gown = P.cloth(P.WOAD, 0.36, 0.1, seed=31, light=0.55)
        body(m, gown, gown, gown, P.cloth(P.LINEN, 0.3, seed=32, light=0.55), skin, gown, gown, 0.02, 0.1)
        m.both("leg", (-4, 6, -2), (4, 6, 4), gown, 0.55)
        m.both("shin", (-4, 2, -2), (4, 5, 4), gown, 0.75)
        m.add("hips", (-4, 10, -2), (8, 3, 4), gown, 0.5)
        apron = P.cloth(P.LINEN, 0.3, 0.1, seed=33, light=0.66)
        m.both("leg", (-4, 5, 2), (4, 7, 1), apron, 0.12).add("torso", (-3, 13, 2), (6, 4, 1), apron, -0.05).add("chest", (-3, 17, 2), (6, 4, 1), apron, -0.05)
        belt(m, P.HIDE, P.BRASS, 13, 0.3, False)
        boots(m, P.HIDE, 3, seed=3)
        head(m, face(skin, np.array([84, 112, 92.0]), hue, 21, tired=False, woman=True), skin, 21, ears=False, nose=1)
        coif = P.cloth(P.LINEN, 0.25, 0.1, False, 34, 0.74)
        m.add("head", (-4, 31, -4), (8, 1, 7), coif, 0.5).add("head", (-4, 25, -4), (8, 6, 4), coif, 0.46).add("head", (-4, 25, 0), (1, 6, 2), coif, 0.4).add("head", (3, 25, 0), (1, 6, 2), coif, 0.4)
        m.add("head", (-3, 30, 3), (6, 2, 1), P.hair(hue, 5, 0.6), 0.2).add("chest", (-5, 22, -3), (10, 2, 6), P.cloth(P.MADDER, 0.35, seed=35, light=0.5), 0.05)
        return m
    tunic = P.cloth([P.OCHRE, None, P.WOOL][look], 0.32, 0.1, seed=36 + look, light=0.5)
    linen = P.cloth(P.LINEN, 0.35, 0.1, seed=37, light=0.58)
    hose = P.cloth([P.WOOL, None, P.SOOT][look], 0.3, seed=38, light=0.42)
    trim = P.over(tunic, (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1) & (p[..., 1] > 20), P.LINEN[3]))
    body(m, trim, tunic, tunic, linen, skin, hose, P.cloth(P.LINEN, 0.3, 0.2, seed=39, light=0.35), 0.12, 0.12)
    skirt(m, tunic, 6, 0.32)
    belt(m, P.HIDE, P.IRON, 12, 0.38, True)
    boots(m, P.DARKHIDE, 2, seed=5)
    # Strips of linen wound round the shins.
    m.both("shin", (-4, 3, -2), (4, 3, 4), P.over(P.cloth(P.LINEN, 0.2, 0.15, False, 6, 0.45), (lambda p, s, x: np.floor(p[..., 1] + 0.3 * p[..., 2]) % 2 == 0, P.LINEN[1])), 0.14)
    head(m, face(skin, [np.array([92, 66, 42.0]), None, np.array([80, 98, 110.0])][look], hue, 24 + look, old=look == 2, tired=look == 2), skin, 24)
    if look == 0:
        hair(m, hue, 25, back=6)
        straw = P.wood(P.STRAW, 0, 26, 0.55)
        m.add("head", (-4, 32, -4), (8, 2, 8), straw, 0.15).add("head", (-6, 31, -6), (12, 1, 12), straw, 0.2).add("head", (-7, 31, -4), (14, 1, 8), straw, 0.1)
        m.add("head", (-4, 32, -4), (8, 1, 8), P.cloth(P.MADDER, 0.2, 0.1, False, 27, 0.5), 0.28)
    else:
        beard(m, hue, 28, 3)
        hair(m, hue, 28, back=8, top=0.25)
        m.add("head", (-4, 31, -4), (8, 2, 8), P.cloth(P.MOSS, 0.25, 0.1, False, 29, 0.45), 0.42).add("head", (-5, 31, -3), (3, 2, 6), P.cloth(P.MOSS, 0.25, 0.1, False, 29, 0.4), 0.2)
        m.add("chest", (-5, 20, -3), (10, 4, 6), P.leather(P.HIDE, 41, 0.55, stitch=True), 0.08)
    return m


ROLES = {"cutthroat": cutthroat, "brute": brute, "archer": archer, "commoner": commoner}


def export(name, m):
    sheet = Sheet(SHEET, SHEET)
    spots = [sheet.add(int(2 * (s[0] + s[2])), int(s[1] + s[2])) for s in (q.hi - q.lo for _, q in m.boxes)]
    where, rows = sheet.pack()
    pic = np.zeros((SHEET, SHEET, 4), np.uint8)
    cubes, seen = {}, []
    for (bone, q), i in zip(m.boxes, spots):
        u, v = where[i]
        w, h, d = (int(c) for c in q.hi - q.lo)
        # The game's box layout: top and bottom above, then right side, front, left side, back.
        at = {"up": (u + d, v), "down": (u + d + w, v), "east": (u, v + d), "north": (u + d, v + d), "west": (u + d + w, v + d), "south": (u + 2 * d + w, v + d)}
        uv = {}
        for side in SIDES:
            im = texels(q, side, 1)
            x, y = at[side]
            pic[y:y + im.shape[0], x:x + im.shape[1], :3] = im
            pic[y:y + im.shape[0], x:x + im.shape[1], 3] = 255
            uv[side] = (x, y, im.shape[1], im.shape[0])
        cube = {"origin": [num(q.lo[0]), num(q.lo[1]), num(-q.hi[2])], "size": [w, h, d], "uv": [u, v]}
        if q.grow:
            cube["inflate"] = num(q.grow)
        if q.turn:
            a, b, c = q.turn
            cube["pivot"] = [num(q.pivot[0]), num(q.pivot[1]), num(-q.pivot[2])]
            cube["rotation"] = [num(a), num(-b), num(-c)]
        cubes.setdefault(bone, []).append(cube)
        seen.append((q, np.eye(3), np.zeros(3), uv))
    bones = []
    for bone, (parent, pivot) in BONES.items():
        entry = {"name": bone, "pivot": [num(pivot[0]), num(pivot[1]), num(-pivot[2])]}
        if parent:
            entry["parent"] = parent
        if bone in cubes:
            entry["cubes"] = cubes[bone]
        bones.append(entry)
    # What shines in the dark gets a mask of its own.
    glow = pic.copy()
    lit = (pic[..., 1] > 200) & (pic[..., 2] > 190) & (pic[..., 0] < 170) & (pic[..., 1].astype(int) - pic[..., 0] > 70)
    glow[~lit] = 0
    if len(m.boxes) > 250:
        raise ValueError(f"{name}: {len(m.boxes)} boxes")
    dump(OUT / f"geckolib/models/entity/{name}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.dynasty.{name}", "texture_width": SHEET, "texture_height": SHEET, "visible_bounds_width": 4, "visible_bounds_height": 3,
                        "visible_bounds_offset": [0, 1.5, 0]}, "bones": bones}]})
    path = OUT / f"textures/entity/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(pic).save(path)
    if lit.any():
        Image.fromarray(glow).save(path.with_name(f"{name}_glowmask.png"))
    return seen, pic, rows


def main():
    from soldiers import ROLES as SOLDIERS
    from townsfolk import ROLES as TOWNSFOLK, commoner as more
    looks = [(role, look, lambda make=make, look=look: make(look)) for role, make in ROLES.items() for look in range(3)]
    looks += [("commoner", look, lambda look=look: more(look)) for look in range(3, 6)]
    looks += [(role, look, lambda make=make, look=look: make(look)) for role, (make, count) in {**TOWNSFOLK, **SOLDIERS}.items() for look in range(count)]
    only = set(sys.argv[2:])
    shots = []
    for role, look, make in looks:
        if only and role not in only:
            continue
        name = f"{role}_{look}"
        m = make()
        seen, pic, rows = export(name, m)
        print(f"{name}: {len(m.boxes)} boxes, {rows} rows")
        if len(sys.argv) > 1:
            shots.append([draw(seen, pic, size=(250, 400), yaw=yaw, pitch=8, zoom=9.6, centre=(0, 18, 0)) for yaw in (-28, 150)])
    if shots:
        across = 4
        im = Image.new("RGB", (500 * across, 400 * -(-len(shots) // across)))
        for i, pair in enumerate(shots):
            for k, shot in enumerate(pair):
                im.paste(shot, (500 * (i % across) + 250 * k, 400 * (i // across)))
        im.save(sys.argv[1])


if __name__ == "__main__":
    main()
