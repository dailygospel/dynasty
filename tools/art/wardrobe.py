#!/usr/bin/env python3
"""The wardrobe of everybody without a name: faces, haircuts, beards, outfits, hats and what people carry, each a piece of its own.

    python3 tools/art/wardrobe.py                      # write all pieces and the table for the game
    python3 tools/art/wardrobe.py --only name ...      # write some
    python3 tools/art/wardrobe.py crowd.png role ...   # draw twelve people of every role

The game puts a person together from them, dyes cloth, hair and skin (S.DYE) and keeps to it for as long as they live: see
Wardrobe.java. A piece is a recipe like any other look, made on a Body; ROLES says who may wear what, and how often.
"""
import json
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import gear  # noqa: E402
import heraldry as H  # noqa: E402
import people as P  # noqa: E402
import soldiers  # noqa: E402
import stuff as S  # noqa: E402
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Ring, draw, finish, write  # noqa: E402
from people import (BROAD, GIANT, LEAN, MAN, MATRON, OUT, STOUT, WOMAN, Body, apron, beard, belt, boots, bracers, cape, coif, face, greaves, hands, hat, helmet,  # noqa: E402
                    hood, kettle_hat, knife, long_hair, on_top, patches, pauldrons, quiver, ragged, shirt, short_hair, shoulders, strap, trousers, tunic)
from townsfolk import GOLD, chain, collar, feather, plates_at_the_elbow, robe, stole, surcoat, wheat  # noqa: E402

SKIN, HAIR, EYES, A, B, C, D = (S.DYE[k] for k in S.SLOTS)
ARMS = (17,)

# ---- colours that go together. A slot takes its ramp from one of these; numbers are how often.

RAMPS = {
    # skin
    "rosy": S.ROSY, "pale": S.PALE, "fair": S.SKIN, "olive": S.OLIVE, "golden": S.GOLDEN, "tan": S.TAN, "umber": S.UMBER, "brown": S.DEEP, "ebony": S.EBONY,
    # hair
    "blond": S.BLOND_HAIR, "ash": S.ASH, "chestnut": S.CHESTNUT, "brown_hair": S.BROWN_HAIR, "auburn": S.AUBURN, "red": S.RED_HAIR, "black": S.BLACK_HAIR,
    "grey_hair": S.GREY_HAIR, "white": S.WHITE_HAIR,
    # cloth
    "wool": S.WOOL, "linen": S.LINEN, "madder": S.MADDER, "wine": S.WINE, "moss": S.MOSS, "forest": S.FOREST, "woad": S.WOAD, "night": S.NIGHT, "ochre": S.OCHRE,
    "russet": S.RUSSET, "soot": S.SOOT, "shroud": S.SHROUD, "grey": S.GREY, "teal": S.TEAL, "plum": S.PLUM, "sage": S.SAGE, "slate": S.SLATE, "brick": S.BRICK,
    "sand": S.SAND, "umbra": S.UMBRA, "rose": S.ROSE, "sky": S.SKY, "gold": S.BRASS,
    # hides
    "hide": S.HIDE, "darkhide": S.DARKHIDE, "tanned": S.TANNED, "bear": S.BEAR, "wolf": S.WOLF, "fox": S.FOX, "ram": S.RAM,
}


def eye(colour):
    """An iris has one colour; it is written as a ramp like all others."""
    return S.ramp(*["%02x%02x%02x" % tuple(int(min(255, c * k)) for c in colour) for k in (0.3, 0.65, 1, 1.25, 1.5)])


RAMPS |= {"eyes_blue": eye((74, 118, 158)), "eyes_green": eye((84, 128, 74)), "eyes_hazel": eye((128, 92, 46)), "eyes_brown": eye((92, 58, 34)), "eyes_dark": eye((56, 38, 30)),
          "eyes_grey": eye((128, 146, 156)), "eyes_amber": eye((168, 112, 40))}

DYES = {
    # Most of the Ostrane has been ploughed by the same families for ever, but the roads bring people from everywhere.
    "skin": {"rosy": 3, "pale": 3, "fair": 4, "olive": 3, "golden": 2, "tan": 3, "umber": 2, "brown": 2, "ebony": 2},
    "hair": {"blond": 3, "ash": 2, "chestnut": 4, "brown_hair": 5, "auburn": 2, "red": 2, "black": 5},
    "dark_hair": {"brown_hair": 2, "black": 7},
    "old_hair": {"grey_hair": 3, "white": 2},
    "eyes": {"eyes_blue": 3, "eyes_green": 2, "eyes_hazel": 3, "eyes_brown": 4, "eyes_dark": 2, "eyes_grey": 2, "eyes_amber": 1},
    "dark_eyes": {"eyes_brown": 3, "eyes_dark": 4, "eyes_hazel": 1, "eyes_amber": 1},
    "wool": {"wool": 2, "russet": 2, "moss": 2, "ochre": 2, "woad": 2, "madder": 2, "sage": 2, "slate": 1, "plum": 1, "teal": 2, "brick": 2, "forest": 1, "umbra": 1, "sand": 1},
    "gown": {"woad": 2, "madder": 2, "sage": 2, "plum": 2, "teal": 2, "brick": 2, "ochre": 1, "rose": 2, "moss": 1, "sky": 1, "russet": 1, "forest": 1},
    "fine": {"wine": 3, "forest": 2, "night": 2, "madder": 2, "plum": 3, "teal": 3, "woad": 2, "slate": 1, "brick": 1, "ochre": 1},
    "plain": {"wool": 2, "umbra": 2, "soot": 2, "grey": 1, "slate": 2, "moss": 1, "sand": 1, "russet": 1},
    "linen": {"linen": 5, "sand": 2, "sky": 1, "grey": 1, "rose": 1, "sage": 1, "ochre": 1},
    "trim": {"ochre": 3, "madder": 2, "linen": 3, "woad": 2, "soot": 1, "forest": 1, "wine": 1},
    "grim": {"soot": 3, "moss": 2, "russet": 2, "umbra": 3, "forest": 2, "shroud": 1, "wool": 2, "wine": 1, "slate": 2, "plum": 1, "brick": 1},
    "bright": {"madder": 4, "ochre": 2, "woad": 2, "forest": 1, "wine": 1, "teal": 1},
    "leather": {"hide": 4, "darkhide": 3, "tanned": 2},
    "pelt": {"bear": 3, "wolf": 3, "fox": 2, "ram": 1},
    "watch": {"linen": 1, "ochre": 1},
}

# ---- pieces

PIECES = {}


def piece(name, kind=None, covers=(), size=None, **dyes):
    """Registers a recipe. `kind` is the build it is made for, `covers` what it hides (crown, hair, beard, face), `dyes` name a group of
    colours for every slot; `size` tells which cut of an extra fits over an outfit."""
    def f(recipe):
        PIECES[name] = dict(recipe=recipe, kind=kind or MAN, covers=list(covers), size=size, dyes={k: v for k, v in dyes.items()})
        return recipe
    return f


def ghost(m, *what):
    """What a piece will be worn with: it only throws its shadow."""
    old, m.part = m.part, "ghost"
    grey = S.plain((0, 0, 0))
    if "head" in what:
        m.box((-4, 24, -4), (4, 32, 4), grey, "head")
    if "hair" in what:
        m.box((-4.4, 27, -4.4), (4.4, 32.4, 3), grey, "head")
    if "body" in what:
        m.trunk(24, 12, grey, 0.4, caps=(True, True))
        m.mirrored(lambda: m.arm(24, 12, grey, 0.2, caps=(True, True)))
    if "legs" in what:
        m.skirt(12, 1, grey, 0.4)
    m.part = old
    return m


# ---- faces

FACES = {}


def a_face(name, mild=True, **more):
    FACES[name] = dict(more, mild=mild)
    PIECES[f"face/{name}"] = dict(recipe=lambda m: (ghost(m, "body"), face(m, SKIN, EYES[3], HAIR, **more)), kind=WOMAN if more.get("woman") else MAN, covers=[], size=None, dyes={})


a_face("plain", seed=1)
a_face("ploughman", seed=2, brows="thick", nose=1, stubble=1)
a_face("cheerful", seed=3, smile=True, nose=1, mouth=1)
a_face("freckled", seed=4, freckles=True, brows="thin")
a_face("weary", seed=5, lids=True, stubble=1, nose=2)
a_face("round", seed=6, mouth=1, brows="thin", nose=1)
a_face("stern", seed=7, brows="thick", nose=2, stubble=1)
a_face("mole", seed=8, brows="flat", nose=2, mole=(1.5, 25.5), smile=True)
a_face("old", seed=9, old=1, brows="thick", nose=2)
a_face("old_kind", seed=10, old=1, smile=True, brows="thin", nose=1)
a_face("grim", False, seed=11, grim=1, stubble=1)
a_face("scarred", False, seed=12, grim=1, scar=1.0, stubble=1, nose=3)
a_face("cut", False, seed=13, brows="thick", scar=-2.5, nose=1, mouth=3)
a_face("broken", False, seed=14, grim=1, nose=3, mouth=3, stubble=1)
a_face("one_eyed", False, seed=15, grim=1, patch=1, scar=2.5, stubble=1)
a_face("sly", False, seed=16, lids=True, brows="grim", nose=2, mouth=3)
a_face("old_grim", False, seed=17, old=1, grim=1, scar=-2.5, nose=3)
a_face("painted", False, seed=18, grim=1, warpaint=[(S.stamp(("xx", "xx", "xx", ".x"), 1.0, 27.0, mirror=True, letter="x"), np.array([34, 30, 36.0]))])
a_face("woad", False, seed=19, grim=1, nose=1, warpaint=[(S.stamp(("x",) * 8, 1.5, 30.0, mirror=True, letter="x"), np.array([44, 66, 88.0])), (S.ahead(-0.5, 0.5, 29.5, 32), np.array([44, 66, 88.0]))])

a_face("w_plain", seed=31, woman=True)
a_face("w_smiling", seed=32, woman=True, smile=True, nose=1)
a_face("w_freckled", seed=33, woman=True, freckles=True, brows="thin", smile=True)
a_face("w_grave", seed=34, woman=True, brows="flat", nose=2)
a_face("w_full", seed=35, woman=True, mouth=1, nose=1)
a_face("w_lidded", seed=36, woman=True, lids=True, mouth=1, brows="thin")
a_face("w_mole", seed=37, woman=True, mole=(-2, 25.5), mouth=1)
a_face("w_old", seed=38, woman=True, old=1, brows="thin")
a_face("w_old_merry", seed=39, woman=True, old=1, smile=True, nose=1)
a_face("w_hard", False, seed=40, woman=True, brows="grim", scar=1.0)
a_face("w_camouflaged", False, seed=41, woman=True, brows="flat", nose=2, warpaint=[(S.stamp(("xxx",), 1.0, 26.5, mirror=True, letter="x"), np.array([46, 58, 40.0]))])
a_face("w_one_eyed", False, seed=42, woman=True, brows="flat", patch=-1)


# ---- hair

def haircut(name, woman=False):
    def f(recipe):
        PIECES[f"hair/{name}"] = dict(recipe=lambda m: (ghost(m, "head", "body"), recipe(m)), kind=WOMAN if woman else MAN, covers=[], size=None, dyes={})
        return recipe
    return f


def tuft(m, lo, hi, seed=0):
    return on_top(m, lambda: m.box(lo, hi, S.hair(HAIR, seed), "head"))


for i_, (name_, part_, style_, sides_, nape_) in enumerate((("swept", 1, 0, 28, 26), ("parted", -1, 1, 28, 25), ("tousled", 1, 2, 27, 25), ("cropped", -1, None, 29, 27))):
    def cut_(m, i=i_, part=part_, style=style_, sides=sides_, nape=nape_):
        short_hair(m, HAIR, 40 + i, part, nape=nape, sides=sides, style=style, hat=style is None)
    haircut(name_)(cut_)


@haircut("bald")
def _(m):
    # Nothing but a shadow above the ears.
    dark = S.flesh(SKIN, 3)
    m.crown(32.0, {LEFT: 28.0, RIGHT: 28.0, BACK_L: 27, BACK_R: 27, BACK: 26.5}, lambda p, s: dark(p, s) * 0.78, 0.06, cap=False)


@haircut("tonsure")
def _(m):
    short_hair(m, HAIR, 45, bald=True)


@haircut("bowl")
def _(m):
    h = S.hair(HAIR, 46)
    thick(m, {FRONT: 29.5, FRONT_L: 29.5, FRONT_R: 29.5, LEFT: 27.5, RIGHT: 27.5, BACK_L: 26.5, BACK_R: 26.5, BACK: 26.5}, h, 0.5, 0.5, 46)
    on_top(m, lambda: m.box((-4.25, 32, -4.25), (4.25, 33, 4.75), h, "head"))


@haircut("curls")
def _(m):
    # Small blocks all over.
    h = S.fur(HAIR, 47, 0.46)
    thick(m, {FRONT: 30, FRONT_L: 29.5, FRONT_R: 29.5, LEFT: 27, RIGHT: 27, BACK_L: 25.5, BACK_R: 25.5, BACK: 25.5}, h, 0.6, 1, 47)
    m.mirrored(lambda: m.box((-5.1, 28, -3), (-4.3, 31, 1), h, "head", small=True).box((-5, 26.5, -4), (-4.2, 29, -1.5), h, "head", small=True))

    def top():
        m.box((-4.5, 32, -4.5), (0, 33.75, 0.5), h, "head").box((-0.5, 32, -4), (4.5, 33.25, 1), h, "head")
        m.box((-3.5, 32, 0), (1, 33.5, 5.25), h, "head").box((0.75, 31.5, 0.5), (4.25, 33.75, 4.9), h, "head")
    on_top(m, top)


@haircut("shoulder")
def _(m):
    long_hair(m, HAIR, 48, 22.5, fringe=False)


@haircut("mane")
def _(m):
    long_hair(m, HAIR, 49, 20.5, part=-1)


@haircut("tied")
def _(m):
    long_hair(m, HAIR, 50, tied=True, curtains=False, fringe=False)


@haircut("crest")
def _(m):
    h, dark = S.hair(HAIR, 51), S.flesh(SKIN, 3)
    m.crown(32.0, {LEFT: 28, RIGHT: 28, BACK_L: 27, BACK_R: 27, BACK: 26}, lambda p, s: dark(p, s) * 0.76, 0.06, cap=False)
    m.box((-1, 26, -5.25), (1, 31.75, -3.5), h, "head")
    on_top(m, lambda: m.box((-1, 31.5, -5), (1, 34.5, 4.25), h, "head").box((-0.75, 34.5, -3.5), (0.75, 35.5, 2), h, "head"))


@haircut("braids")
def _(m):
    # Shaved at the sides, plaited on top, and down the back.
    h, dark = S.hair(HAIR, 52), S.flesh(SKIN, 3)
    m.crown(32.0, {LEFT: 28, RIGHT: 28, BACK_L: 27, BACK_R: 27, BACK: 26}, lambda p, s: dark(p, s) * 0.76, 0.06, cap=False)
    rows = S.over(h, (lambda p, s: np.floor(p[..., 0] + 40).astype(int) % 2 == 0, lambda p, s: h(p, s) * 0.62))
    on_top(m, lambda: m.box((-3, 31.75, -4.4), (3, 33, 4.4), rows, "head"))
    m.box((-2, 27, -5.1), (2, 32, -4), rows, "head")
    for k, (y, w) in enumerate(((27, 1.5), (24.75, 1.25), (22.5, 1.25), (20.25, 1.0))):
        m.box((-w, y - 2.25, -6 + 0.1 * (k % 2)), (w, y, -4.6 - 0.1 * (k % 2)), h, "head" if k == 0 else "tail_1" if k < 3 else "tail_2")
    m.box((-0.75, 17.25, -5.8), (0.75, 18, -4.8), GOLD, "tail_2", small=True)


@haircut("w_loose", True)
def _(m):
    long_hair(m, HAIR, 60, 19.5, part=-1)


@haircut("w_combed", True)
def _(m):
    long_hair(m, HAIR, 61, 20.5, fringe=False)


@haircut("w_tail", True)
def _(m):
    long_hair(m, HAIR, 62, tied=True)


@haircut("w_braid", True)
def _(m):
    long_hair(m, HAIR, 63, braid=True, part=-1)


def thick(m, low, h, grow, teeth, seed):
    """Hair that stands off the head. What a hat would press down is a part of its own."""
    on_top(m, lambda: m.crown(33, {s: max(y, 30) for s, y in low.items()}, h, grow))
    return m.crown(30, {s: y for s, y in low.items() if y < 30}, h, grow, cap=False, teeth=teeth, seed=seed)


def close(m, h, seed, side=26.5, back=25.5, left=29, right=29):
    """Combed close to the head, for everything that is pinned up."""
    return m.crown(33, {FRONT: 30, FRONT_L: left, FRONT_R: right, LEFT: side, RIGHT: side, BACK_L: back, BACK_R: back, BACK: back}, h, 0.45, teeth=1, seed=seed)


@haircut("w_bun", True)
def _(m):
    h = S.hair(HAIR, 64)
    close(m, h, 64)
    m.box((-2, 28, -7), (2, 32, -4.4), h, "head").box((-1.25, 28.75, -7.6), (1.25, 31.25, -6.9), h, "head", small=True)
    m.box((-1.5, 27.5, -6), (1.5, 28.1, -4.4), S.even(S.BONE, 0.6), "head", small=True)


@haircut("w_topknot", True)
def _(m):
    h = S.hair(HAIR, 65)
    close(m, h, 65, left=30, right=29)
    on_top(m, lambda: m.box((-2, 32, -4), (2, 35, 0), h, "head").box((-1.25, 35, -3.25), (1.25, 35.75, -0.75), h, "head", small=True))


@haircut("w_twins", True)
def _(m):
    # Two braids, in front of the shoulders.
    h = S.hair(HAIR, 66)
    close(m, h, 66, 25, 25, 29, 28)

    def one():
        for k in range(4):
            w = 0.9 - 0.15 * (k % 2)
            m.box((-3.6 - w, 23 - 2 * k, 2.6), (-3.6 + w, 25 - 2 * k, 4.1 + 0.15 * (k % 2)), h, [("head", 0.75 - 0.25 * k), ("chest", 0.25 + 0.25 * k)])
        m.box((-4.2, 16.3, 2.8), (-3, 17, 4.0), C_BAND, "chest", small=True)
    C_BAND = S.cloth(S.MADDER, 0.5, 3, 0.5)
    m.mirrored(one)


@haircut("w_wreath", True)
def _(m):
    # A braid laid around the head.
    h = S.hair(HAIR, 67)
    close(m, h, 67, 26, 25, 29.5, 29.5)
    band = S.over(h, (S.every(S.band(20, 40), 4, 1), lambda p, s: h(p, s) * 0.55))
    on_top(m, lambda: hat(m, [(4.9, 4.9, 31, 32.75), (3.6, 3.6, 32.5, 32.8)], band))


@haircut("w_bob", True)
def _(m):
    h = S.hair(HAIR, 68)
    thick(m, {FRONT: 30, FRONT_L: 29.5, FRONT_R: 29.5, LEFT: 24.5, RIGHT: 24.5, BACK_L: 24.5, BACK_R: 24.5, BACK: 24.5}, h, 0.6, 0.5, 68)
    m.mirrored(lambda: m.box((-4.7, 24.5, 2.5), (-3.6, 29.5, 4.7), h, "head", small=True))


@haircut("w_curls", True)
def _(m):
    h = S.fur(HAIR, 69, 0.46)
    thick(m, {FRONT: 30, FRONT_L: 29.5, FRONT_R: 29.5, LEFT: 24, RIGHT: 24, BACK_L: 24, BACK_R: 24, BACK: 24}, h, 0.7, 1, 69)
    m.mirrored(lambda: m.box((-5.6, 24.5, -3.5), (-4.5, 30.5, 2.5), h, "head").box((-5.1, 23.5, -4.9), (-2, 28, -2.5), h, "head", small=True))
    m.box((-4, 23, -6), (4, 30, -4.5), h, "head")
    on_top(m, lambda: m.box((-4.75, 32, -4.75), (0.25, 34, 1), h, "head").box((-0.5, 32, -4.25), (4.75, 33.5, 1.5), h, "head").box((-3.75, 32, 0), (3.5, 33.25, 5.1), h, "head"))


# ---- beards

for name_, more_ in {
    "short": dict(seed=70, long=0.4, full=0.7), "full": dict(seed=71, long=1.5, full=1.0), "broad": dict(seed=72, long=2.4, full=1.2), "long": dict(seed=73, long=3.6, full=0.9),
    "braided": dict(seed=74, long=3.0, full=1.15, braided=True), "forked": dict(seed=75, long=2.8, full=1.1, forked=True, braided=True), "clean_lip": dict(seed=76, long=1.6, full=1.0, moustache=False),
}.items():
    PIECES[f"beard/{name_}"] = dict(recipe=lambda m, more=more_: (ghost(m, "head", "body"), beard(m, HAIR, side=0.3, **more)), kind=MAN, covers=[], size=None, dyes={})


def beard_piece(name):
    def f(recipe):
        PIECES[f"beard/{name}"] = dict(recipe=lambda m: (ghost(m, "head", "body"), recipe(m)), kind=MAN, covers=[], size=None, dyes={})
    return f


@beard_piece("moustache")
def _(m):
    h = S.hair(HAIR, 77, 0.44, shine=25.6)
    m.box((-2, 25.5, 4), (2, 26.25, 4.6), h, "head")
    m.mirrored(lambda: m.box((-3, 24.5, 4), (-2, 26, 4.55), h, "head"))


@beard_piece("goatee")
def _(m):
    h = S.hair(HAIR, 78, 0.44, shine=25.6)
    m.box((-1.5, 25.5, 4), (1.5, 26, 4.5), h, "head", small=True)
    m.box((-1.5, 22.75, 3), (1.5, 24.75, 4.75), h, "head").box((-0.75, 21.75, 3.25), (0.75, 22.75, 4.5), h, "head")


@beard_piece("chops")
def _(m):
    h = S.hair(HAIR, 79, 0.44, shine=26)
    m.mirrored(lambda: m.box((-4.45, 24.5, 0.5), (-3.9, 28.5, 4.3), h, "head").box((-4.45, 24.5, 3.9), (-2, 26, 4.5), h, "head"))


# ---- outfits: the Ostrane at work

LINEN_SHIRT = lambda seed=0: S.cloth(S.LINEN, 1, 37 + seed, 0.56, joints=ARMS)  # noqa: E731


def outfit(name, kind, size="m", **dyes):
    """`size` says which cut of a scarf, a satchel or a cloak goes over it: m, w (narrow shoulders) or s (stout)."""
    def f(recipe):
        piece(f"outfit/{name}", kind, size=size, **dyes)(lambda m: (ghost(m, "head"), recipe(m)))
        return recipe
    return f


def windings(m, top=6.0):
    cloth = S.over(S.cloth(S.LINEN, 0.5, 6, 0.46), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.LINEN[1]))
    return m.mirrored(lambda: m.leg(top, 2.4, cloth, 0.28, caps=(True, True)))


def laced(base, y0, y1, seam=None, lace=S.LINEN[4], x=0.5):
    """Closed down the front with a cord."""
    return S.over(base, (S.ahead(-0.5, 0.5, y0, y1), seam if seam is not None else lambda p, s: base(p, s) * 0.45), (S.every(S.ahead(-x - 0.5, x + 0.5, y0 + 0.5, y1 - 0.5), 3, axis="up"), lace))


def petticoat(m):
    return m.mirrored(lambda: m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4), 0.05))


@outfit("farmer", MAN, a="wool", b="plain", c="trim", d="leather")
def _(m):
    cloth = S.cloth(A, 1.1, 36, 0.47, joints=ARMS)
    trousers(m, S.cloth(B, 1, 38, 0.42, joints=(6,)))
    shirt(m, LINEN_SHIRT(), puff=0.32)
    coat = S.over(cloth, (S.ahead(-0.5, 0.5, 19.5, 24), S.cloth(S.LINEN, 0.6, 3, 0.55)), (S.every(S.ahead(-1.0, 1.0, 19.5, 22.6), 2, axis="up"), S.HIDE[3]))
    tunic(m, coat, 6.6, 0.36, 0.62, cloth, 15.6, S.cloth(C, 0.4, 2, 0.46))
    belt(m, D, S.IRON, 12.3, 1.0, 0.6, 1, 0)
    boots(m, D, 2.6, seed=5)
    windings(m)
    hands(m, SKIN, 0)


@outfit("lad", LEAN, a="wool", b="plain", c="trim", d="leather")
def _(m):
    # Shirt sleeves under a short coat without any.
    trousers(m, patches(S.cloth(B, 1, 38, 0.44, joints=(6,)), C, 4, 0.92))
    shirt(m, LINEN_SHIRT(4), puff=0.32)
    coat = laced(S.cloth(A, 1.1, 40, 0.48), 12, 23)
    tunic(m, coat, 8.6, 0.36, 0.5, None, trim=S.cloth(C, 0.4, 2, 0.46))
    belt(m, D, S.IRON, 12.3, 1.0, 0.6, 1, 4)
    boots(m, D, 3.6, S.leather(S.HIDE, 3, 0.5), 5)
    hands(m, SKIN, 4)


@outfit("drover", MAN, a="linen", b="plain", c="trim", d="leather")
def _(m):
    # A fleece turned inside out against the wind.
    trousers(m, S.cloth(B, 1, 41, 0.44, joints=(6,)))
    shirt(m, S.cloth(A, 1, 42, 0.54, joints=ARMS), puff=0.35)
    fleece = S.fur(S.RAM, 8, 0.56)
    hide = S.leather(D, 9, 0.5)
    vest = S.over(hide, (S.ahead(-1.25, 1.25, 9, 24), fleece), (S.ahead(-0.5, 0.5, 9, 24), S.cloth(A, 0.8, 5, 0.42)), (S.band(8.5, 9.5), fleece))
    m.trunk(23.6, 11.8, vest, 0.46, caps=(True, True))
    m.skirt(12.2, 8.5, vest, 0.48, 0.5)
    m.mirrored(lambda: m.arm(24, 21.5, S.over(hide, (S.band(21.4, 22.4), fleece)), 0.4, caps=(True, True)))
    m.trunk(24, 22.75, fleece, 0.75, caps=(True, True))
    m.trunk(13.5, 12.5, S.cloth(C, 0.6, 4, 0.5), 0.62, caps=(True, True))
    m.box((1.5, 8.5, m.front(0.55)), (3, 13, m.front(0.95)), S.cloth(C, 0.6, 4, 0.5), [("hips", 0.6), ("leg_l", 0.4)], small=True)
    boots(m, D, 5.4, fleece, 5, straps=2)
    hands(m, SKIN, 1)


@outfit("craftsman", BROAD, a="linen", b="plain", c="wool", d="leather")
def _(m):
    # Sleeves rolled above the elbow, a waistcoat and an apron of hide.
    trousers(m, S.cloth(B, 1, 43, 0.42, joints=(6,)))
    cloth = S.cloth(A, 1, 44, 0.56, joints=ARMS)
    m.trunk(24, 11.5, cloth, 0.0)
    m.mirrored(lambda: m.arm(24, 12, S.flesh(SKIN, 5), 0.0))
    m.mirrored(lambda: m.arm(24, 17.5, cloth, 0.2, caps=(True, True)).arm(18.5, 17, S.cloth(A, 0.5, 6, 0.66), 0.42, caps=(True, True)))
    m.trunk(23.5, 11.8, laced(S.cloth(C, 1, 45, 0.48), 12, 22), 0.32, caps=(True, True))
    apron(m, S.over(S.leather(D, 6, 0.44), (S.every(S.band(19.75, 20.25), 2), S.TANNED[4]), (S.blots(0.14, 1.2, 4), S.leather(D, 7, 0.32))), low=4.2)
    m.box((-2, 14.5, m.front(0.5)), (2, 17, m.front(0.95)), S.over(S.leather(D, 4, 0.56), (S.every(S.band(16.5, 17), 2), S.TANNED[4])), "torso", small=True)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.0, 0.9, 1, 1)
    boots(m, D, 3.6, seed=5)
    hands(m, SKIN, 1)


@outfit("grandfather", LEAN, a="wool", b="plain", c="trim", d="leather")
def _(m):
    # One good coat, down to the shins, worn for thirty years.
    trousers(m, S.cloth(B, 1, 46, 0.42, joints=(6,)))
    shirt(m, LINEN_SHIRT(2))
    cloth = patches(S.cloth(A, 1.1, 47, 0.46, joints=ARMS), C, 9, 0.93)
    coat = S.over(cloth, (S.ahead(-0.5, 0.5, 3, 23), lambda p, s: cloth(p, s) * 0.5), (S.every(S.ahead(0.5, 1.0, 12, 22.5), 4, axis="up"), S.BONE[5]), (S.band(3.4, 4.2), S.cloth(C, 0.4, 2, 0.46)))
    tunic(m, coat, 3.5, 0.38, 0.6, cloth, 14.6, split=True)
    m.mirrored(lambda: m.arm(15.5, 13.8, S.cloth(C, 0.4, 2, 0.46), 0.42, caps=(True, True)))
    shoulders(m, S.leather(D, 41, 0.46), 0.3, 21.4)
    belt(m, S.HIDE, S.IRON, 12.3, 1.0, 0.62, 1, 2)
    boots(m, D, 3, seed=5)
    hands(m, SKIN, 2)


@outfit("gown_apron", WOMAN, "w", a="gown", b="linen", c="trim", d="leather")
def _(m):
    gown, trim = S.cloth(A, 1.1, 32, 0.48), S.cloth(C, 0.4, 3, 0.56)
    petticoat(m)
    shirt(m, LINEN_SHIRT(1), puff=0.32)
    m.trunk(22.9, 11.8, S.over(gown, (S.band(22.0, 22.9), trim)), 0.3)
    m.skirt(12.3, 1.3, S.over(gown, (S.band(1.2, 2.4), trim)), 0.36, 0.78)
    m.mirrored(lambda: m.arm(24, 16.4, S.over(gown, (S.band(16.4, 17.1), trim)), 0.32, caps=(True, True)))
    apron(m, S.over(S.cloth(B, 0.9, 33, 0.62), (S.band(3.4, 4.4), S.cloth(B, 0.6, 34, 0.46))), low=3.4)
    belt(m, D, S.BRASS, 13.2, 0.8, 0.72, 0, tail=False)
    boots(m, D, 2.4, seed=3)
    hands(m, SKIN, 1)


@outfit("bodice", WOMAN, "w", a="gown", b="wool", c="trim", d="leather")
def _(m):
    # Full linen sleeves, a laced bodice and a skirt in another colour.
    petticoat(m)
    shirt(m, LINEN_SHIRT(3), puff=0.4)
    m.mirrored(lambda: m.arm(14.4, 13.4, S.cloth(C, 0.4, 3, 0.5), 0.36, caps=(True, True)))
    skirt = S.cloth(A, 1.15, 52, 0.47)
    m.skirt(12.6, 1.3, S.over(skirt, (S.band(2.0, 2.6), S.cloth(C, 0.4, 3, 0.5)), (S.band(3.2, 3.8), S.cloth(C, 0.4, 3, 0.5))), 0.36, 0.86)
    m.trunk(21.5, 12.0, laced(S.cloth(B, 0.8, 53, 0.46), 13, 21.5), 0.4, caps=(True, True))
    f = m.front(0.4)
    m.mirrored(lambda: m.box((-3.25, 21, f - 0.4), (-2.25, 24.2, f), S.cloth(B, 0.6, 54, 0.44), "chest").box((-3.25, 24, m.back(0.3)), (-2.25, 24.4, f), S.cloth(B, 0.6, 54, 0.44), "chest", small=True))
    belt(m, D, S.STEEL, 12.4, 1.0, 0.55, 1, 3, tail=False)
    boots(m, D, 2.4, seed=3)
    hands(m, SKIN, 3)


@outfit("surcote", WOMAN, "w", a="gown", b="wool", c="trim", d="leather")
def _(m):
    # A long-sleeved kirtle; over it a sleeveless one, open at the sides.
    under, over_ = S.cloth(B, 1, 55, 0.48, joints=ARMS), S.cloth(A, 1.1, 56, 0.48)
    trim = S.cloth(C, 0.4, 3, 0.54)
    petticoat(m)
    m.trunk(24, 11.8, under, 0.14)
    m.skirt(12.4, 1.3, under, 0.3, 0.72)
    m.mirrored(lambda: m.arm(24, 13.4, S.over(under, (S.band(13.4, 14.2), trim)), 0.2, caps=(True, True)))
    panel = S.over(over_, (S.band(2.4, 3.4), trim), (lambda p, s: (np.abs(p[..., 0]) > 3.1) & (np.abs(s.n[2]) > 0.5) & (p[..., 1] < 21), trim), (S.band(23, 25), trim))
    m.trunk(23.8, 11.8, panel, 0.42, keep=lambda k, s: s in (FRONT, FRONT_L, FRONT_R, BACK, BACK_L, BACK_R))
    m.skirt(12.2, 2.4, panel, 0.46, 0.8, keep=lambda k, s: s in (FRONT, FRONT_L, FRONT_R, BACK, BACK_L, BACK_R))
    belt(m, D, S.BRASS, 12.6, 0.9, 0.64, 1, 2)
    boots(m, D, 2.4, seed=3)
    hands(m, SKIN, 5)


@outfit("widow", MATRON, "w", a="plain", b="wool", c="trim", d="leather")
def _(m):
    # Wool on wool, and an apron with stripes.
    gown = S.cloth(A, 1.1, 57, 0.46, joints=ARMS)
    petticoat(m)
    m.trunk(24, 11.8, laced(gown, 15, 23), 0.3)
    m.skirt(12.3, 1.3, S.over(gown, (S.band(1.2, 2.2), S.cloth(C, 0.4, 3, 0.5))), 0.36, 0.78)
    m.mirrored(lambda: m.arm(24, 13.6, S.over(gown, (S.band(13.6, 14.6), S.cloth(C, 0.4, 3, 0.5))), 0.3, caps=(True, True)))
    striped = S.over(S.cloth(B, 0.9, 58, 0.5), (S.every(S.band(3.4, 13), 5, 1, "up"), S.cloth(C, 0.4, 4, 0.56)))
    apron(m, striped, bib=False, low=3.4)
    belt(m, D, S.IRON, 12.8, 0.9, 0.86, 1)
    boots(m, D, 2.4, seed=3)
    hands(m, SKIN, 5)


@outfit("reaper", WOMAN, "w", a="gown", b="linen", c="bright", d="leather")
def _(m):
    # Skirt tucked up over the knee, sleeves rolled, bare calves.
    m.mirrored(lambda: m.leg(12, 1.6, S.flesh(SKIN, 7), 0.0))
    m.trunk(24, 11.5, S.cloth(B, 1, 59, 0.58), 0.1)
    m.mirrored(lambda: m.arm(24, 12, S.flesh(SKIN, 5), 0.0))
    m.mirrored(lambda: m.arm(24, 18, S.cloth(B, 1, 59, 0.58), 0.26, caps=(True, True)).arm(18.75, 17.5, S.cloth(B, 0.5, 6, 0.68), 0.44, caps=(True, True)))
    m.skirt(12.6, 4.4, S.cloth(S.LINEN, 1, 60, 0.54), 0.24, 0.6)
    skirt = S.cloth(A, 1.2, 61, 0.48)
    m.skirt(12.6, 6.4, skirt, 0.42, 0.86)
    m.mirrored(lambda: m.box((-4.9, 6.75, -1.5), (-4.2, 10.5, 1.5), skirt, "leg_r", small=True))
    m.trunk(22.5, 12, S.over(skirt, (S.band(21.75, 22.5), S.cloth(C, 0.4, 3, 0.5))), 0.32, keep=None)
    m.trunk(13.5, 12.25, S.cloth(C, 0.8, 62, 0.5), 0.6, caps=(True, True))
    m.box((-3.25, 7.5, m.front(0.6)), (-1.75, 13, m.front(1.0)), S.cloth(C, 0.8, 62, 0.5), [("hips", 0.6), ("leg_r", 0.4)], small=True)
    boots(m, D, 2.6, seed=3)
    hands(m, SKIN, 6)


# ---- trades

GILT = S.cloth(S.BRASS, 0.3, 3, 0.48)


def diapered(base):
    """Woven with small lozenges in gold thread."""
    y = lambda p: np.floor(p[..., 1] / 0.5).astype(int)  # noqa: E731
    return S.over(base, (lambda p, s: ((y(p) + np.floor((p[..., 0] + p[..., 2]) / 0.5).astype(int)) % 6 == 0) & ((y(p) - np.floor((p[..., 0] - p[..., 2]) / 0.5).astype(int)) % 6 == 0), S.even(S.BRASS, 0.56)))


def merchants_gold(m):
    f = m.front(1.0)
    chain(m, GOLD, 1.15)
    m.box((-1, 18.5, f), (1, 20.5, f + 0.6), S.over(GOLD, (S.ahead(-0.5, 0.5, 19, 20), np.array([190, 34, 44.0]))), "chest")


@outfit("mercer", STOUT, "s", a="fine", b="plain", c="pelt", d="leather")
def _(m):
    main = S.cloth(A, 1, 50, 0.5, joints=ARMS)
    pelt = S.fur(C, 7, 0.52)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.62, joints=ARMS))
    trousers(m, S.cloth(B, 0.8, 5, 0.46, joints=(6,)))
    tunic(m, S.over(diapered(main), (S.ahead(-0.5, 0.5, 5, 23), S.even(S.BRASS, 0.56))), 5.2, 0.4, 0.9, main, 14.6, GILT)
    m.mirrored(lambda: m.arm(22.9, 17.6, main, 0.75, caps=(True, True)))
    boots(m, D, 5.2, S.leather(S.HIDE, 3, 0.56), 2)
    belt(m, S.DARKHIDE, S.BRASS, 12.5, 1.2, 0.62, 2, 4)
    m.mirrored(lambda: m.box((-3.75, 17, m.front(0.5)), (-1.75, 24, m.front(1.0)), pelt, "chest"))
    collar(m, pelt, 0.75, 22.5)
    merchants_gold(m)
    hands(m, SKIN, 0)


@outfit("factor", MAN, a="fine", b="plain", c="trim", d="leather")
def _(m):
    # A traveller in trade: a long parted coat, buttoned, and a short cape over it.
    main = S.cloth(A, 1, 63, 0.48, joints=ARMS)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.62, joints=ARMS))
    trousers(m, S.cloth(B, 0.8, 5, 0.46, joints=(6,)))
    trim = S.cloth(C, 0.5, 64, 0.5)
    coat = S.over(main, (S.ahead(-0.5, 0.5, 4, 23), trim), (S.every(S.ahead(0.5, 1.0, 12, 22.5), 3, axis="up"), S.BRASS[6]))
    tunic(m, coat, 4.0, 0.4, 0.8, main, 14.4, trim, split=True)
    shoulders(m, S.over(S.cloth(C, 0.9, 65, 0.44), (S.band(20.25, 21), S.even(S.BRASS, 0.56))), 0.42, 20.25)
    m.box((-0.75, 22.25, m.front(0.7)), (0.75, 23.5, m.front(1.2)), GOLD, "chest", small=True)
    belt(m, D, S.BRASS, 12.4, 1.1, 0.64, 2, 4)
    boots(m, D, 5.6, S.leather(S.TANNED, 3, 0.5), 2)
    hands(m, SKIN, 1)


@outfit("draper", WOMAN, "w", a="fine", b="wool", c="pelt", d="leather")
def _(m):
    main = S.cloth(A, 1, 51, 0.5, joints=ARMS)
    pelt = S.fur(C, 7, 0.52)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.62, joints=ARMS))
    petticoat(m)
    robe(m, diapered(main), GILT, wide=0.7)
    m.trunk(22.4, 14.2, S.over(S.cloth(B, 0.7, 4, 0.5), (S.every(S.ahead(-0.5, 0.5, 14, 22.4), 2, axis="up"), S.BRASS[6])), 0.52, keep=lambda k, s: s == FRONT)
    boots(m, D, 2.2, seed=3)
    belt(m, S.DARKHIDE, S.BRASS, 12.5, 1.2, 0.62, 2, 4)
    m.mirrored(lambda: m.box((-3.75, 17, m.front(0.5)), (-1.75, 24, m.front(1.0)), pelt, "chest"))
    collar(m, pelt, 0.75, 22.5)
    merchants_gold(m)
    hands(m, SKIN, 1)


@outfit("spicer", MATRON, "w", a="fine", b="gown", c="trim", d="leather")
def _(m):
    # Two gowns, the upper one open in front to show the lower.
    under, main, trim = S.cloth(B, 1, 66, 0.52, joints=ARMS), S.cloth(A, 1.1, 67, 0.48), S.over(S.cloth(C, 0.4, 3, 0.5), (S.every(S.band(0, 40), 3), S.BRASS[6]))
    petticoat(m)
    m.trunk(24, 11.8, diapered(under), 0.2)
    m.skirt(12.4, 1.3, diapered(under), 0.32, 0.76)
    m.mirrored(lambda: m.arm(24, 13.4, under, 0.2, caps=(True, True)).arm(17.5, 13.75, S.over(main, (S.band(13.75, 14.75), trim)), 0.62, caps=(True, True)).arm(24, 17, main, 0.4, caps=(True, True)))
    panel = S.over(main, (S.band(1.4, 2.6), trim), (lambda p, s: (s.n[2] > 0.5) & (np.abs(p[..., 0]) < 2.6), trim))
    m.trunk(24, 11.8, panel, 0.44, keep=lambda k, s: s != FRONT)
    m.skirt(12.3, 1.5, panel, 0.48, 0.92, keep=lambda k, s: s != FRONT)
    belt(m, D, S.BRASS, 12.5, 1.0, 0.68, 1, 4)
    collar(m, S.cloth(S.LINEN, 0.8, 7, 0.66), 0.5, 23.0)
    chain(m, GOLD, 0.75, 19.0)
    boots(m, D, 2.2, seed=3)
    hands(m, SKIN, 5)


def towel(m):
    """Over the shoulder of everybody who serves."""
    cloth = S.over(S.cloth(S.LINEN, 0.8, 5, 0.66), (S.every(S.band(20.5, 21), 1), S.MADDER[4]))
    f, b = m.front(0.45), m.back(0.45)
    m.box((-3.75, 19.5, f), (-2, 24.5, f + 0.36), cloth, "chest").box((-3.75, 20.5, b - 0.3), (-2, 24.5, b), cloth, "chest").box((-3.75, 24.2, b), (-2, 24.5, f), cloth, "chest")


@outfit("host", STOUT, "s", a="wool", b="plain", c="linen", d="leather")
def _(m):
    linen = S.cloth(C, 1, 90, 0.6, joints=ARMS)
    trousers(m, S.cloth(B, 1, 4, 0.46, joints=(6,)))
    shirt(m, linen, puff=0.35)
    m.mirrored(lambda: m.arm(17.6, 16.4, linen, 0.55, caps=(True, True)))
    tunic(m, S.over(S.cloth(A, 1, 91, 0.48), (S.every(S.ahead(-0.5, 0.0, 12, 22), 3, axis="up"), S.even(S.BRASS, 0.8))), 8.6, 0.32, 0.5)
    apron(m, S.over(S.cloth(S.LINEN, 0.8, 92, 0.62), (S.blots(0.12, 1.2, 5), S.LINEN[2])), bib=False, low=3.6)
    boots(m, D, 4.2, S.leather(S.TANNED, 3, 0.4), 2)
    belt(m, D, S.BRASS, 12.6, 0.9, 0.88, 1, tail=False)
    towel(m)
    hands(m, SKIN, 0)


@outfit("hostess", MATRON, "w", a="gown", b="linen", c="trim", d="leather")
def _(m):
    petticoat(m)
    shirt(m, S.cloth(B, 1, 91, 0.6, joints=ARMS), puff=0.4)
    gown = S.cloth(A, 1.1, 93, 0.46)
    m.trunk(22.6, 11.8, laced(gown, 13.5, 22, lace=S.LINEN[5]), 0.3)
    m.skirt(12.3, 1.3, S.over(gown, (S.band(1.2, 2.0), S.cloth(C, 0.4, 3, 0.5))), 0.36, 0.8)
    apron(m, S.cloth(S.LINEN, 0.8, 94, 0.64), bib=False, low=3.2)
    boots(m, D, 2.2, seed=3)
    belt(m, D, S.BRASS, 12.6, 0.9, 0.88, 1, tail=False)
    towel(m)
    hands(m, SKIN, 1)


@outfit("smith", dict(BROAD, arms=1.28, chest=1.14, shoulders=1.12), a="plain", b="plain", d="leather")
def _(m):
    soot = lambda base, seed: S.over(base, (S.blots(0.22, 0.9, seed), lambda p, s: base(p, s) * 0.6))  # noqa: E731
    trousers(m, S.cloth(B, 1, 3, 0.4, joints=(6,)))
    m.trunk(23.7, 11.5, S.cloth(A, 1, 4, 0.52), 0.16)
    m.mirrored(lambda: m.arm(22.9, 12.9, soot(S.flesh(SKIN, 5), 8), 0.0))
    m.mirrored(lambda: m.arm(22.9, 19.6, S.cloth(A, 1, 4, 0.56), 0.35, caps=(True, True)))
    m.mirrored(lambda: m.arm(19.9, 19.0, S.cloth(A, 0.4, 6, 0.7), 0.46, caps=(True, True)))
    apron(m, S.over(soot(S.leather(D, 6, 0.42), 9), (S.every(S.band(19.8, 20.3), 2), S.TANNED[4])), low=3.2)
    m.box((-2, 14, m.front(0.5)), (2, 17, m.front(0.95)), S.over(S.leather(D, 4, 0.5), (S.every(S.band(16.0, 16.5), 2), S.TANNED[4])), "torso", small=True)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.1, 0.9, 1)
    # Tongs hang from the belt.
    side = 2 * m.leg_outline[0][1] + 0.5
    for z in (-0.6, 0.35):
        m.box((side, 4.5, z), (side + 0.4, 11.5, z + 0.3), S.metal(S.IRON, 1), "leg_l", small=True)
    bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.46), (S.every(S.every(S.band(14, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.6, 0.36)
    boots(m, S.DARKHIDE, 4.6, S.leather(S.HIDE, 3, 0.4), 5, straps=2)
    hands(m, SKIN, 3, S.leather(S.DARKHIDE, 5, 0.46))


@outfit("priest", STOUT, "s", a="linen")
def _(m):
    robe(m, S.cloth(A, 1, 70, 0.64, joints=ARMS), S.over(S.cloth(S.WOAD, 0.4, 3, 0.5), (S.every(S.band(1.4, 1.9), 3), S.even(S.BRASS, 0.7))), wide=1.2)
    belt(m, S.TANNED, S.BRASS, 12.4, 0.7, 0.52, 1, tail=False)
    stole(m, S.over(S.cloth(S.WOAD, 0.8, 71, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), S.even(S.BRASS, 0.6)), (S.ahead(-9, 9, 6.4, 7.0), S.even(S.BRASS, 0.7))), 4.2)
    collar(m, S.over(S.cloth(S.WOAD, 0.8, 7, 0.52), (S.band(22.9, 23.4), S.even(S.BRASS, 0.64))), 0.6, 22.5)
    chain(m, GOLD, 0.8)
    m.box((-1.25, 17.5, m.front(0.6)), (1.25, 20, m.front(1.2)), S.over(GOLD, (S.stamp((".xx.", "xxxx", ".xx."), -1.0, 19.5, letter="x"), S.even(S.BRASS, 0.95))), "chest")
    boots(m, S.HIDE, 2, seed=1)
    hands(m, SKIN, 2)


# ---- those who are paid to stand in the way

def watch(m, seed, low):
    """Mail, and the parted coat with the wheat of Ostrane over it."""
    rings = S.mail(S.STEEL, 4, 0.34)
    trousers(m, S.cloth(B, 1, 6, 0.4, joints=(6,)))
    m.trunk(23.7, 11.5, rings, 0.24)
    m.skirt(12.2, low - 1, rings, 0.3, 0.5)
    m.mirrored(lambda: m.arm(17, 13.2, S.quilt(S.WOOL, 3, 0.44), 0.12, caps=(True, True)))
    m.mirrored(lambda: m.arm(22.9, 15.0, rings, 0.3, caps=(True, True)))
    surcoat(m, S.MADDER, A, seed, low)


@outfit("watchman", MAN, a="watch", b="plain", d="leather")
def _(m):
    watch(m, 5, 7.6)
    belt(m, S.DARKHIDE, S.STEEL, 12.4, 1.1, 0.7, 1, 0)
    pauldrons(m, S.metal(S.STEEL, 2, 0.42), 0.96, 2, rim=S.metal(S.STEEL, 2, 0.64))
    bracers(m, S.over(S.leather(D, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.STEEL[4])), 16.2, 13.6, 0.44)
    greaves(m, S.leather(D, 6, 0.46), rim=S.TANNED[4])
    boots(m, S.DARKHIDE, 5.0, seed=5)
    hands(m, SKIN, 0, S.leather(D, 4, 0.5))


@outfit("warden_of_the_gate", BROAD, a="watch", b="plain", d="leather")
def _(m):
    # The same coat, longer, over padded sleeves, with a hood of leather against the rain.
    watch(m, 6, 5.0)
    m.mirrored(lambda: m.arm(22.9, 13.8, S.quilt(B, 5, 0.46), 0.42, caps=(True, True)))
    shoulders(m, S.over(S.leather(D, 8, 0.44), (S.band(20.5, 21), S.TANNED[4])), 0.34, 20.5)
    belt(m, S.DARKHIDE, S.STEEL, 12.4, 1.2, 0.72, 2, 1)
    bracers(m, S.over(S.metal(S.STEEL, 3, 0.44), (S.band(13.5, 14.1), S.STEEL[6])), 16.2, 13.6, 0.56)
    boots(m, S.DARKHIDE, 5.6, S.leather(D, 3, 0.5), 5, straps=2)
    hands(m, SKIN, 1, S.leather(D, 4, 0.5))


@outfit("levy", MAN, a="wool", b="plain", d="leather")
def _(m):
    # Yesterday a ploughman.
    trousers(m, S.cloth(B, 1, 6, 0.4, joints=(6,)))
    quilt = S.quilt(A, 3, 0.44)
    m.trunk(23.6, 11.8, S.over(quilt, (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.HIDE[1])), 0.42)
    m.skirt(12.2, 7.0, quilt, 0.46, 0.65)
    m.mirrored(lambda: m.arm(22.9, 13.8, quilt, 0.36, caps=(True, True)))
    m.trunk(24.4, 23.0, quilt, 0.6, caps=(True, True))
    belt(m, D, S.IRON, 12.3, 1.0, 0.62, 1, 0)
    strap(m, S.over(S.cloth(S.MADDER, 0.9, 7, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), S.MADDER[2])), True, 0.66, 1.0)
    boots(m, S.DARKHIDE, 3.4, S.leather(D, 3, 0.5), 5)
    hands(m, SKIN, 0)


@outfit("levy_jack", LEAN, a="linen", b="plain", c="wool", d="leather")
def _(m):
    # A jack of plates cut from an old saddle, over his Sunday shirt.
    trousers(m, S.cloth(B, 1, 6, 0.42, joints=(6,)))
    shirt(m, S.cloth(A, 1, 44, 0.54, joints=ARMS), puff=0.35)
    tunic(m, S.cloth(C, 1, 68, 0.46), 7.4, 0.3, 0.55)
    jack = S.over(S.leather(D, 9, 0.44), (S.every(S.every(S.band(12, 23), 4), 4, 1, "up"), S.IRON[6]), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[0]))
    m.trunk(23.4, 12, jack, 0.48, caps=(True, True))
    belt(m, S.HIDE, S.IRON, 12.0, 1.0, 0.66, 1, 1)

    m.arm(20.5, 19, S.cloth(S.MADDER, 0.6, 7, 0.5), 0.34, caps=(True, True))
    boots(m, S.DARKHIDE, 4.6, S.leather(D, 3, 0.5), 5, straps=1)
    hands(m, SKIN, 1)


@outfit("footman", BROAD, b="plain")
def _(m):
    # A lord's man in steel.
    steel, rim, rings = S.metal(S.STEEL, 3, 0.44), S.metal(S.STEEL, 3, 0.7), S.mail(S.STEEL, 5, 0.36)
    trousers(m, S.cloth(B, 1, 6, 0.42, joints=(6,)))
    m.trunk(23.7, 11.5, rings, 0.2)
    m.skirt(12.2, 6.2, rings, 0.28, 0.5)
    m.mirrored(lambda: m.arm(22.9, 13.4, rings, 0.24, caps=(True, True)))
    surcoat(m, S.MADDER, S.LINEN, 9, 5.4)
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.2, 0.72, 1, 0)
    pauldrons(m, steel, 1.0, 2, rim=rim)
    plates_at_the_elbow(m, steel)
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.2, 13.5, 0.46)
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
    hands(m, SKIN, 0, S.metal(S.STEEL, 6, 0.4))


# ---- outlaws

@outfit("robber", MAN, a="grim", b="plain", c="linen", d="leather")
def _(m):
    # Worn wool, a laced jerkin and somebody else's knife.
    cloth = S.cloth(A, 1.1, 0, 0.44, joints=ARMS)
    trousers(m, patches(S.cloth(B, 1, 5, 0.4, joints=(6,)), S.WOOL, 3, 0.9))
    shirt(m, S.cloth(C, 1.2, 7, 0.4, joints=ARMS), puff=0.3)
    tunic(m, patches(cloth, S.HIDE, 20), 7.6, 0.3, 0.5)
    ragged(m, cloth, 7.7, 0.62, 0, 1.3)
    jerkin = S.over(S.leather(D, 30, 0.44), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[0]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.LINEN[4]),
                    (S.every(S.band(22.3, 22.8), 2), S.LINEN[2]), (S.every(S.band(12.2, 12.7), 2), S.LINEN[2]))
    m.trunk(23.1, 12.2, jerkin, 0.5, caps=(True, True))
    m.skirt(12.4, 10.2, jerkin, 0.52, 0.4)
    belt(m, S.DARKHIDE, S.IRON, 12.4, 1.0, 0.72, 1, 0)
    knife(m, 4.7, 0)
    boots(m, S.DARKHIDE, 5.2, S.leather(S.HIDE, 8, 0.44), 0, straps=2)
    bracers(m, S.over(S.leather(S.HIDE, 0, 0.44), (S.every(S.band(13.5, 17), 3, 1, "up"), S.DARKHIDE[1])))
    hands(m, SKIN, 0)


@outfit("deserter", BROAD, a="grim", b="plain", c="bright", d="leather")
def _(m):
    # What is left of a soldier's coat over what is left of his mail.
    rings = S.mail(S.IRON, 6, 0.36)
    trousers(m, patches(S.cloth(B, 1, 7, 0.4, joints=(6,)), S.WOOL, 5, 0.9))
    m.trunk(24, 11.5, rings, 0.2)
    m.skirt(12.3, 8.0, S.torn(rings, 8.5, 1.5, 3), 0.3, 0.4)
    m.mirrored(lambda: m.arm(24, 13.4, S.quilt(A, 5, 0.42), 0.16, caps=(True, True)).arm(24, 17.5, S.torn(rings, 18.5, 1, 4), 0.32, caps=(True, False)))
    coat = patches(S.cloth(A, 1.1, 24, 0.44), S.HIDE, 22, 0.9)
    struck = S.stamp(("x....x", ".x..x.", "..xx..", ".x..x.", "x....x"), -1.5, 20.6, letter="x")
    m.trunk(23.3, 11.8, S.over(coat, (struck, S.LINEN[3])), 0.46)
    m.skirt(12.2, 6.5, S.torn(coat, 7.5, 2, 6), 0.5, 0.7, keep=lambda k, s: s != FRONT or k < 1)
    strap(m, S.over(S.leather(D, 3, 0.46), (S.every(S.band(0, 40), 4, 1, "up"), S.IRON[6])), False, 0.6, 0.7)
    belt(m, D, S.IRON, 12.3, 1.2, 0.68, 2, 3)
    m.arm(20.0, 18.75, S.cloth(C, 1, 8, 0.5), 0.5, caps=(True, True))
    pauldrons(m, S.metal(S.IRON, 5, 0.42, rust=0.5, dents=1.2), 0.98, 2, right=False, rim=S.metal(S.IRON, 5, 0.6, rust=0.3))
    boots(m, S.DARKHIDE, 5.4, seed=2, straps=1)
    bracers(m, S.metal(S.IRON, 4, 0.42, rust=0.4), 16.0, 13.75, 0.4)
    hands(m, SKIN, 2)


@outfit("footpad", LEAN, a="grim", b="plain", c="bright", d="leather")
def _(m):
    # A long coat with room underneath, and a row of small blades.
    trousers(m, S.cloth(B, 1, 9, 0.38, joints=(6,)))
    shirt(m, S.cloth(C, 1, 8, 0.42, joints=ARMS))
    main = S.cloth(A, 1.1, 25, 0.42, joints=ARMS)
    coat = S.over(main, (S.band(4, 5), lambda p, s: main(p, s) * 0.7))
    m.trunk(23.5, 11.8, coat, 0.4, keep=lambda k, s: s != FRONT)
    m.skirt(12.3, 4.2, S.torn(coat, 4.7, 0.8, 5), 0.46, 0.85, keep=lambda k, s: s != FRONT)
    m.trunk(22.5, 11.9, laced(S.leather(D, 31, 0.4), 12, 22), 0.24, keep=lambda k, s: s == FRONT)
    m.mirrored(lambda: m.arm(24, 13.6, main, 0.32, caps=(True, True)).arm(15.25, 13.6, S.leather(D, 5, 0.46), 0.5, caps=(True, True)))
    m.mirrored(lambda: m.box((-3.75, 18.5, m.front(0.2)), (-2, 24.2, m.front(0.75)), lambda p, s: main(p, s) * 1.2, "chest"))
    belt(m, S.DARKHIDE, S.BRASS, 12.2, 1.0, 0.64, 1, 5)
    strap(m, S.leather(S.HIDE, 6, 0.46), True, 0.62, 0.7)
    f = m.front(0.8)
    for x, y in ((-1.9, 20.6), (-0.6, 18.6), (0.7, 16.6)):
        m.box((x - 0.3, y - 1, f), (x + 0.3, y + 0.5, f + 0.35), S.metal(S.STEEL, 2, 0.5), "chest", small=True).box((x - 0.3, y + 0.5, f), (x + 0.3, y + 1.5, f + 0.4), S.wood(S.OAK, 3), "chest", small=True)
    knife(m, -4.6, 1)
    boots(m, D, 6.0, S.leather(S.DARKHIDE, 9, 0.5), 3, straps=2)
    hands(m, SKIN, 1, S.leather(S.DARKHIDE, 4, 0.42))


def bowman(m, seed):
    """One long bracer for the bow, a cuff for the other arm, a quiver and gloves."""
    old, m.group = m.group, "arm"
    before = len(m.faces)
    guard = S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 18), 3, 1, "up"), S.TANNED[4]))
    m.mirrored(lambda: m.arm(17.4, 13.5, guard, 0.36, caps=(True, True)))
    m.faces = m.faces[:before] + [f for f in m.faces[before:] if f.like is not None]
    for f in m.faces[before:]:
        f.like = None
    m.group = old
    m.arm(15.0, 13.5, S.leather(S.HIDE, 5, 0.46), 0.34, caps=(True, True))
    quiver(m, seed)


def poacher(m):
    # Light, quiet and the colour of whatever grows around it.
    wool = S.cloth(A, 1.1, 20, 0.46, joints=ARMS)
    trousers(m, S.cloth(B, 1, 15, 0.4, joints=(6,)))
    shirt(m, S.cloth(C, 1.1, 17, 0.44, joints=ARMS))
    tunic(m, patches(wool, S.HIDE, 7, 0.92), 7.2, 0.3, 0.6, None, split=True)
    m.trunk(22.6, 12.6, S.over(S.leather(D, 24, 0.44), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.TANNED[5])), 0.46, caps=(True, True))
    belt(m, S.HIDE, S.BRASS, 12.0, 1.0, 0.62, 2, 0)
    knife(m, -4.4, 0)
    boots(m, S.HIDE, 6.0, S.leather(S.DARKHIDE, 9, 0.5), 0, straps=3)
    hands(m, SKIN, 0, S.leather(S.HIDE, 4, 0.5))
    bowman(m, 0)


def stalker(m):
    # Cloth wound tight around the arms, a hide over the shoulders.
    wool = S.cloth(A, 1.1, 22, 0.44, joints=ARMS)
    trousers(m, patches(S.cloth(B, 1, 16, 0.42, joints=(6,)), S.HIDE, 6, 0.9))
    m.trunk(24, 11.5, wool, 0.0)
    wound = S.over(S.cloth(C, 0.6, 9, 0.44), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.HIDE[1]))
    m.mirrored(lambda: m.arm(24, 12, S.flesh(SKIN, 6), 0.0).arm(16.5, 13, wound, 0.12, caps=(True, True)))
    tunic(m, S.torn(wool, 7.8, 1.6, 7), 6.4, 0.3, 0.6, None)
    m.mirrored(lambda: m.arm(24, 19.5, S.torn(wool, 20.5, 1, 8), 0.3, caps=(True, False)))
    shoulders(m, S.torn(S.leather(D, 24, 0.44), 21.5, 1.5, 4), 0.3, 20)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.4, 0.6, 1, 2)
    knife(m, -4.4, 3)
    boots(m, S.HIDE, 4.4, S.fur(S.WOLF, 9, 0.5), 2, straps=2)
    hands(m, SKIN, 3)
    bowman(m, 2)


for name_, recipe_ in (("poacher", poacher), ("stalker", stalker)):
    outfit(name_, LEAN, a="grim", b="plain", c="linen", d="leather")(recipe_)
    outfit("w_" + name_, WOMAN, "w", a="grim", b="plain", c="linen", d="leather")(recipe_)


def beastly(m, pelt):
    """The beast lies over the shoulders; its paws hang down in front."""
    shoulders(m, S.torn(pelt, 21.5, 2.5, 1), 0.7, 19)
    m.mirrored(lambda: m.box((-3.75, 17.5, m.front(0.9)), (-1.75, 24, m.front(1.6)), pelt, "chest").box((-3.5, 16.75, m.front(0.95)), (-2, 17.5, m.front(1.5)), S.even(S.BONE, 0.5), "chest", small=True))


def breaker(m, padded, torn_, pelt):
    trousers(m, S.cloth(B, 1.1, 8, 0.4, joints=(6,)))
    m.trunk(23.6, 11.5, padded, 0.3)
    m.skirt(12.4, 7.2, padded, 0.45, 0.7)
    ragged(m, torn_, 7.3, 0.95, 1, 1.4)
    bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.44), (S.every(S.every(S.band(14.0, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.4, 0.42)
    belt(m, S.HIDE, S.IRON, 12.2, 1.5, 0.75, 2, 1)
    boots(m, S.HIDE, 5.4, pelt, 1, straps=2, grow=0.36)
    hands(m, SKIN, 1)


@outfit("breaker", GIANT, a="grim", b="plain", c="pelt")
def _(m):
    # A wall with an axe: furs over padding, one plate of iron over the heart.
    pelt = S.fur(C, 5, 0.5)
    m.mirrored(lambda: m.arm(22.9, 13.0, S.flesh(SKIN, 11), 0.0, caps=(True, True)))
    breaker(m, S.quilt(A, 1, 0.42), S.cloth(A, 1, 3, 0.38), pelt)
    strap(m, S.over(S.leather(S.HIDE, 3, 0.5), (S.every(S.band(0, 40), 4, 1, "up"), S.DARKHIDE[1])), True, 0.42, 0.85)
    strap(m, S.leather(S.HIDE, 5, 0.42), False, 0.36, 0.7)
    plate = S.metal(S.IRON, 9, 0.44, rust=0.6, dents=1.3)
    f = m.front()
    m.box((-0.2, 17.8, f + 0.1), (3.6, 22.0, f + 0.85), S.over(plate, (S.stamp(("x......x", "........", "........", "........", "........", "........", "........", "x......x"), -0.2, 21.8, letter="x"), S.IRON[6])), "chest", tilt=(0, 0, -5))
    beastly(m, pelt)


@outfit("inked", GIANT, a="grim", b="plain", c="pelt")
def _(m):
    # Pictures all over the arms, and hardly a shirt.
    ink = np.array([44, 66, 88.0])
    bare = S.flesh(SKIN, 12)
    drawn = S.over(bare, (lambda p, s: np.abs((p[..., 1] * 0.7 + 0.8 * np.sin(p[..., 2] * 2.2)) % 1.9 - 0.95) < 0.24, ink))
    breaker(m, S.over(S.leather(S.HIDE, 4, 0.42), (S.every(S.band(12, 24), 4, 1, "up"), S.DARKHIDE[1])), S.cloth(A, 1, 3, 0.4), S.fur(C, 6, 0.5))
    m.trunk(24, 19.5, S.over(bare, (S.stamp(("x..x..x", ".x.x.x.", "..xxx..", ".x.x.x.", "x..x..x"), -1.75, 22.5, letter="x"), ink)), 0.34, caps=(True, False))
    m.mirrored(lambda: m.arm(24, 13.0, drawn, 0.0, caps=(True, True)))
    m.mirrored(lambda: m.box((-3.75, 19, m.front(0.3)), (-2, 24.25, m.front(0.6)), S.leather(S.HIDE, 5, 0.44), "chest").box((-3.75, 24.0, m.back(0.5)), (-2, 24.75, m.front(0.6)), S.leather(S.HIDE, 5, 0.44), "chest").box((-3.75, 19, m.back(0.6)), (-2, 24.25, m.back(0.3)), S.leather(S.HIDE, 5, 0.44), "chest"))
    pelt = S.fur(C, 6, 0.5)
    m.skirt(12.6, 8, S.torn(pelt, 9, 1.5, 3), 0.9, 0.7)
    m.lock([(-2.5, 23.75, m.front(0.45)), (0, 21, m.front(0.7)), (2.5, 23.75, m.front(0.45))], [0.3] * 3, S.leather(S.DARKHIDE, 2), "chest", 0.8, small=True, side=(0, 0, 1))
    m.mirrored(lambda: m.box((-1.25, 20.25, m.front(0.7)), (-0.5, 21.75, m.front(1.0)), S.even(S.BONE, 0.7), "chest", small=True))


@outfit("ironback", GIANT, a="grim", b="plain", c="pelt")
def _(m):
    # Sleeves, and more iron than one man can have come by honestly.
    pelt, iron = S.fur(C, 7, 0.5), S.metal(S.IRON, 9, 0.44, rust=0.5, dents=1.3)
    rim = S.metal(S.IRON, 9, 0.62, rust=0.3)
    m.mirrored(lambda: m.arm(22.9, 13.3, S.quilt(A, 5, 0.42), 0.25, caps=(True, True)))
    breaker(m, S.mail(S.IRON, 4, 0.36), S.cloth(A, 1, 3, 0.38), pelt)
    m.trunk(22.5, 15, S.over(iron, (S.band(15, 15.6), rim), (S.band(18.5, 19), rim), (S.band(21.9, 22.5), rim)), 0.6, caps=(True, True))
    pauldrons(m, iron, 1.05, 3, rim=rim)
    m.trunk(24.5, 22.5, pelt, 0.95, caps=(True, True))


# ---- the one the player walks as: an outfit for every past, cut for a man and for a woman

def past(name, **dyes):
    def f(recipe):
        outfit(f"past_{name}", MAN, "m", **dyes)(recipe)
        outfit(f"w_past_{name}", WOMAN, "w", **dyes)(recipe)
    return f


@past("squire", a="cloak", b="plain", d="leather")
def _(m):
    steel, rim = S.metal(S.STEEL, 3, 0.42, dents=1.1), S.metal(S.STEEL, 3, 0.64)
    rings = S.mail(S.STEEL, 5, 0.36)
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, LINEN_SHIRT(1))
    m.trunk(23.7, 11.5, rings, 0.22)
    m.mirrored(lambda: m.arm(22.9, 16.4, rings, 0.28, caps=(True, True)))
    m.skirt(12.2, 7.0, rings, 0.3, 0.5)
    main, low = S.cloth(A, 1, 4, 0.48), S.cloth(A, 0.8, 4, 0.36)
    # The badge has been picked off; its stitches show.
    ghost_ = S.stamp((".xxxx.", "x....x", "x....x", "x....x", ".x..x.", "..xx.."), -1.5, 20.6, letter="x")
    coat = S.over(main, (ghost_, A[5]), (S.band(6.2, 7.0), low), (S.band(22.8, 23.4), low))
    m.trunk(23.3, 11.8, coat, 0.46)
    m.skirt(12.2, 6.3, coat, 0.5, 0.7, keep=lambda k, s: s != FRONT or k < 1)
    belt(m, D, S.STEEL, 12.4, 1.1, 0.64, 1)
    pauldrons(m, steel, 0.95, 2, rim=rim)
    boots(m, S.DARKHIDE, 5.2, S.leather(D, 3, 0.5), 2, straps=2)
    greaves(m, steel, rim=rim)
    bracers(m, S.over(S.leather(D, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.STEEL[4])), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5, S.leather(D, 4, 0.5))


@past("hedge_mage", a="cloak", b="plain", c="trim", d="leather")
def _(m):
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, LINEN_SHIRT(2))
    ember = S.over(S.cloth(C, 0.4, 3, 0.5), (S.every(S.band(0, 40), 3), S.BRASS[6]))
    robe(m, S.cloth(A, 1, 4, 0.46, joints=ARMS), ember, wide=0.8, low=3.4, flare=0.6, band=0.9)
    belt(m, D, S.BRASS, 12.4, 1.1, 0.6, 2)
    m.box((4.75, 6.5, -1.75), (6.25, 11, 1.75), S.over(S.leather(S.SOOT, 4, 0.5), (lambda p, s: abs(s.n[1]) > 0.7, S.even(S.BONE, 0.7))), [("hips", 0.6), ("leg_l", 0.4)])
    boots(m, D, 4.6, S.leather(S.DARKHIDE, 3, 0.5), 2)
    hood(m, S.cloth(A, 1.1, 8, 0.36), up=False)
    bracers(m, S.over(S.cloth(S.LINEN, 0.5, 5, 0.5), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2]) % 1.0) < 0.4, S.LINEN[2])), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5)


@past("huntsman", a="cloak", b="plain", d="leather")
def _(m):
    main = S.cloth(A, 1.1, 4, 0.48, joints=ARMS)
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, LINEN_SHIRT(3))
    tunic(m, main, 6.8, 0.32, 0.6, main, 15.4, S.leather(S.HIDE, 2, 0.46), split=True)
    m.trunk(22.6, 12.6, S.over(S.leather(D, 5, 0.4), (S.every(S.ahead(-1, 1, 13, 22), 3, axis="up"), S.DARKHIDE[2]), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1])), 0.48, caps=(True, True))
    belt(m, S.HIDE, S.BRASS, 12.2, 1.0, 0.64, 2)
    knife(m, -4.5, 3)
    quiver(m, 3)
    boots(m, S.HIDE, 6.0, S.fur(S.BEAR, 3, 0.5), 2, straps=3)
    hood(m, S.cloth(A, 1.1, 8, 0.38), up=False)
    bracers(m, S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 18), 3, 1, "up"), S.TANNED[4])), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5, S.leather(S.HIDE, 4, 0.5))


@past("foundling", a="cloak", b="plain", c="linen", d="leather")
def _(m):
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, LINEN_SHIRT(4))
    robe(m, S.cloth(C, 1.1, 4, 0.5, joints=ARMS), S.cloth(A, 0.5, 3, 0.46), wide=0.6, low=3.0, flare=0.55)
    front = S.over(S.cloth(A, 1, 5, 0.46), wheat(0, 19.5), (S.band(5.0, 5.7), S.even(S.BRASS, 0.56)))
    m.trunk(23.2, 11.8, front, 0.6, keep=lambda k, s: s in (FRONT, BACK))
    m.skirt(12.2, 5.0, front, 0.64, 0.66, keep=lambda k, s: s in (FRONT, BACK))
    belt(m, D, S.BRASS, 12.4, 0.9, 0.78, 1)
    boots(m, D, 4.4, seed=2, straps=2)
    shoulders(m, S.cloth(A, 1.0, 8, 0.44), 0.35, 21.4)
    collar(m, S.cloth(C, 0.8, 8, 0.6), 0.5, 23.0)
    bracers(m, S.over(S.leather(D, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[2])), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5)


@past("sellsword", a="cloak", b="plain", d="leather")
def _(m):
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, S.cloth(A, 1.1, 4, 0.44, joints=ARMS), puff=0.4)
    plates = S.over(S.leather(D, 5, 0.42), (S.every(S.every(S.band(12, 23), 4), 4, 1, "up"), S.BRASS[5]))
    m.trunk(23.0, 11.8, plates, 0.46, caps=(True, True))
    m.skirt(12.2, 7.6, S.over(plates, (S.band(7.5, 8.2), S.leather(S.TANNED, 3, 0.4))), 0.5, 0.6)
    belt(m, S.HIDE, S.IRON, 12.4, 1.2, 0.64, 2)
    m.trunk(13.4, 12.2, S.cloth(A, 0.8, 9, 0.5), 0.6, caps=(True, True))
    knife(m, -4.5, 3)
    pauldrons(m, S.metal(S.IRON, 3, 0.46, rust=0.2, dents=1.3), 1.05, 3, right=False, rim=S.metal(S.IRON, 3, 0.7))
    strap(m, S.leather(S.HIDE, 4, 0.46), True, 0.6, 0.6)
    boots(m, S.DARKHIDE, 5.6, S.leather(S.HIDE, 3, 0.5), 2, straps=2)
    bracers(m, S.metal(S.IRON, 4, 0.44, rust=0.2), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5, S.leather(S.DARKHIDE, 4, 0.5))


@past("pedlar", a="cloak", b="plain", c="bright", d="leather")
def _(m):
    coat = patches(S.cloth(A, 1.1, 4, 0.48, joints=ARMS), C, 5, 0.88)
    trousers(m, S.cloth(B, 1, 6, 0.44, joints=(6,)))
    shirt(m, LINEN_SHIRT(5))
    tunic(m, coat, 5.0, 0.4, 0.75, coat, 14.4, S.cloth(C, 0.5, 2, 0.46), split=True)
    belt(m, D, S.BRASS, 12.4, 1.1, 0.62, 2)
    scarf = S.cloth(C, 1.2, 8, 0.5)
    m.trunk(24, 22.5, scarf, 1.0, caps=(True, True))
    m.box((1, 17, m.front(0.6)), (2.75, 23, m.front(1.0)), scarf, "chest")
    boots(m, D, 4.8, S.leather(S.TANNED, 3, 0.5), 2)
    pack(m)
    bracers(m, S.cloth(S.LINEN, 0.8, 5, 0.5), 16.2, 13.6, 0.4)
    hands(m, SKIN, 5)


def pack(m, roll=None):
    hide = S.over(S.leather(S.HIDE, 6, 0.44), (S.every(S.band(0, 40), 6, 1, "up"), S.DARKHIDE[2]))
    straps = S.leather(S.DARKHIDE, 3, 0.5)
    b = m.back(0.6)
    m.box((-3, 13.5, b - 3), (3, 21.5, b), hide, "chest").box((-2, 14, b - 4), (2, 17.5, b - 3), hide, "chest", small=True)
    m.box((-4, 21.5, b - 2.75), (4, 24, b - 0.25), S.over(roll or S.cloth(S.WOAD, 0.8, 5, 0.5), (S.every(S.band(0, 40), 5), S.HIDE[2])), "chest")
    m.mirrored(lambda: m.box((-3.5, 14, m.front(0.45)), (-2.75, 24, m.front(0.8)), straps, "chest", small=True).box((-3.5, 24, b), (-2.75, 24.8, m.front(0.8)), straps, "chest", small=True))


DYES["cloak"] = {"woad": 1, "madder": 1, "forest": 1, "wine": 1, "ochre": 1, "teal": 1, "plum": 1, "slate": 1, "russet": 1, "moss": 1, "brick": 1, "soot": 1}


# ---- hats

def headwear(name, covers=("crown",), kind=None, **dyes):
    def f(recipe):
        piece(f"hat/{name}", kind, covers=covers, **dyes)(lambda m: (ghost(m, "head", *(["hair"] if "hair" not in covers else [])), recipe(m)))
        return recipe
    return f


@headwear("straw", a="bright")
def _(m):
    straw = S.plait(S.STRAW, 26)
    hat(m, [(4.6, 4.6, 31, 33.5), (3.5, 3.5, 33.5, 34.25)], straw)
    hat(m, [(4.8, 4.8, 31, 31.9)], S.cloth(A, 0.6, 26))
    hat(m, [(7.5, 7.5, 30.5, 31.25)], straw)


@headwear("felt", a="wool", b="trim")
def _(m):
    P.cap(m, S.cloth(A, 0.9, 29, 0.44), S.cloth(B, 0.5, 4, 0.46), slouch=1.2)


@headwear("tall_felt", a="wool", b="trim")
def _(m):
    # A cone of felt that has been slept in.
    felt = S.cloth(A, 0.8, 30, 0.44)
    hat(m, [(4.6, 4.6, 31, 33), (3.5, 3.5, 33, 34.75, 0, -0.25), (2.25, 2.25, 34.75, 36.25, 0.25, -0.75), (1.25, 1.25, 36.25, 37, 0.5, -1.5)], felt)
    hat(m, [(5.6, 5.6, 30.5, 31.25)], lambda p, s: felt(p, s) * 0.86)
    hat(m, [(4.75, 4.75, 31.25, 32)], S.cloth(B, 0.4, 5, 0.5))


@headwear("skullcap", a="linen")
def _(m):
    # A linen coif, tied under the chin.
    cloth = S.cloth(A, 0.7, 34, 0.6)
    m.crown(32.9, {FRONT: 31, FRONT_L: 30.5, FRONT_R: 30.5, LEFT: 27.5, RIGHT: 27.5, BACK_L: 26.5, BACK_R: 26.5, BACK: 26.5}, cloth, 0.68)
    m.mirrored(lambda: m.box((-4.72, 23.9, 0.25), (-4.5, 28, 1), cloth, "head", small=True))


@headwear("hood", ("hair",), a="wool")
def _(m):
    hood(m, S.cloth(A, 1.2, 3, 0.44), mantle=False)


@headwear("chaperon", a="fine", b="trim")
def _(m):
    # A hood worn as a hat: a rolled brim, and its tail down one side.
    felt, roll = S.cloth(A, 0.9, 31, 0.46), S.cloth(B, 0.8, 32, 0.46)
    hat(m, [(5.4, 5.4, 30.5, 32.25)], S.over(roll, (S.every(S.band(30, 33), 5, 1), lambda p, s: roll(p, s) * 0.7)))
    hat(m, [(4.5, 4.5, 32.25, 33.5, 0.5, -0.25), (3, 3.25, 33.5, 34.25, 1.25, -0.5)], felt)
    m.box((4.75, 25.5, -1.5), (5.75, 32.5, 1.5), felt, "head").box((4.6, 21, -1.25), (5.5, 25.5, 1.25), S.cloth(A, 0.9, 33, 0.42), "head", small=True)


@headwear("feathered", a="fine", b="trim")
def _(m):
    P.cap(m, S.cloth(A, 0.8, 9, 0.5), S.over(S.even(S.BRASS, 0.5), (S.every(S.band(30.6, 31.1), 3), S.even(B, 0.4))), slouch=1.0)
    feather(m, S.over(S.even(S.LINEN, 0.7), (S.blots(0.3, 0.8, 4), S.LINEN[2])), 1)
    m.box((4.5, 30.5, -0.25), (5.7, 31.75, 1.25), GOLD, "head", small=True)


@headwear("fur_hat", a="pelt", b="fine")
def _(m):
    hat(m, [(5.2, 5.2, 30.25, 32.25)], S.fur(A, 35, 0.5))
    hat(m, [(4.4, 4.4, 32.25, 33.5), (3.25, 3.25, 33.5, 34.25)], S.cloth(B, 0.8, 36, 0.48))


@headwear("kerchief", a="linen", b="bright")
def _(m):
    cloth = S.over(S.cloth(A, 0.7, 5, 0.54), (lambda p, s: (np.floor(p[..., 0]).astype(int) % 2 == 0) & (np.floor(p[..., 2]).astype(int) % 2 == 0) & (np.floor(p[..., 1]).astype(int) % 2 == 0), B[4]))
    m.crown(33.1, {FRONT: 31.6, FRONT_L: 31.0, FRONT_R: 31.0, LEFT: 29.6, RIGHT: 29.6, BACK_L: 28.6, BACK_R: 28.6, BACK: 28.0}, cloth, 0.78)
    m.box((-0.75, 26.5, -5.4), (0.75, 29, -4.7), cloth, "head", small=True)


@headwear("white_coif", a="linen")
def _(m):
    cloth = S.cloth(A, 0.7, 34, 0.68)
    m.crown(32.9, {FRONT: 31.4, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 26.2, RIGHT: 26.2, BACK_L: 25, BACK_R: 25, BACK: 24.8}, cloth, 0.8)
    hat(m, [(4.95, 1.0, 30.5, 33, 0, 4.1)], lambda p, s: cloth(p, s) * 1.04)


@headwear("wimple", ("hair",), a="linen", b="linen")
def _(m):
    cloth = S.cloth(A, 0.8, 12, 0.62)
    m.shell(cloth, lambda p, s: cloth(p, s) * 0.5, 0.6, 23.5, (3.5, 24.5, 31))
    hat(m, [(4.75, 4.75, 31, 32)], S.cloth(B, 0.5, 13, 0.5))
    veil = S.cloth(A, 1.0, 14, 0.56)
    m.wrap([Ring((0, 32, -4.9), 4.6, 0.3, 0, "head"), Ring((0, 25, -5.1), 4.6, 0.3, 0, "head"), Ring((0, 19.5, -5.2), 4.6, 0.3, 0, [("head", 0.4), ("chest", 0.6)])], veil)


@headwear("headband", (), a="bright")
def _(m):
    cloth = S.cloth(A, 0.6, 3, 0.48)
    m.wrap([Ring((0, 30.5, 0), 4.72, 4.72, 0, "head"), Ring((0, 29.5, 0), 4.72, 4.72, 0, "head")], cloth, (True, True))
    m.box((-1.25, 26.5, -5.4), (-0.25, 30.25, -4.9), cloth, "head", small=True)


@headwear("flowers", (), a="bright", b="linen")
def _(m):
    # A wreath of whatever grows by the road.
    green = S.fur(S.MOSS, 4, 0.56)
    m.wrap([Ring((0, 31.75, 0), 4.85, 4.85, 0, "head"), Ring((0, 31, 0), 4.85, 4.85, 0, "head")], green, (True, True))
    for k, (x, z) in enumerate(((-3.2, 4.8), (-0.8, 4.9), (1.8, 4.8), (4.8, 3), (4.9, 0), (4.8, -2.8), (-4.8, 2.4), (-4.9, -0.8), (-4.8, -3.4), (0, -4.9), (2.6, -4.8))):
        bloom = S.over(S.even(A if k % 2 else B, 0.7), (lambda p, s, x=x, z=z: (np.abs(p[..., 1] - 31.5) < 0.3) & (np.abs(p[..., 0] - x) + np.abs(p[..., 2] - z) < 0.8), S.BRASS[5]))
        m.box((x - 0.6, 30.9, z - 0.6), (x + 0.6, 32.1, z + 0.6), bloom, "head", small=k % 2 == 1)


@headwear("kettle")
def _(m):
    kettle_hat(m, S.metal(S.STEEL, 7, 0.46), S.metal(S.STEEL, 7, 0.66))
    m.mirrored(lambda: m.box((-4.5, 24, 0.25), (-4.1, 30, 1.25), S.leather(S.HIDE, 5), "head", small=True))


@headwear("kettle_and_coif", ("hair",))
def _(m):
    coif(m, S.mail(S.STEEL, 4, 0.34), mantle=False)
    kettle_hat(m, S.metal(S.STEEL, 7, 0.46), S.metal(S.STEEL, 7, 0.66))


@headwear("coif", ("hair",))
def _(m):
    coif(m, S.mail(S.STEEL, 4, 0.36), mantle=False)
    m.box((-4.45, 30.5, -4.45), (4.45, 31.5, 4.45), S.leather(S.HIDE, 3, 0.46), "head")


@headwear("nasal", ("hair",))
def _(m):
    coif(m, S.mail(S.STEEL, 4, 0.34), mantle=False)
    helmet(m, S.metal(S.STEEL, 3, 0.44), rim=S.metal(S.STEEL, 4, 0.62), tip=False)


@headwear("nasal_brass", ("hair",))
def _(m):
    coif(m, S.mail(S.STEEL, 5, 0.36), mantle=False)
    helmet(m, S.metal(S.STEEL, 3, 0.44), rim=S.metal(S.BRASS, 4, 0.46), tip=True)


@headwear("cheeks", ("hair",))
def _(m):
    coif(m, S.mail(S.STEEL, 5, 0.36), mantle=False)
    helmet(m, S.metal(S.STEEL, 3, 0.44), nasal=False, rim=S.metal(S.BRASS, 4, 0.46), cheeks=True, tip=True)


@headwear("leather_cap", d="leather")
def _(m):
    # With an iron cross over it.
    iron, hide = S.metal(S.IRON, 7, 0.44, rust=0.3), S.leather(D, 5, 0.42)
    hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 33.5)], hide)
    hat(m, [(4.8, 4.8, 29.75, 30.75)], S.over(iron, (S.every(S.band(30, 30.5), 5), S.IRON[6])))
    hat(m, [(0.5, 4.75, 30.5, 33), (4.75, 0.5, 30.5, 33), (0.5, 3.7, 33, 33.75), (3.7, 0.5, 33, 33.75)], iron)
    m.mirrored(lambda: m.box((-4.75, 24, 0.25), (-4.55, 30, 1.25), hide, "head", small=True))


@headwear("rusty_kettle")
def _(m):
    kettle_hat(m, S.metal(S.IRON, 5, 0.42, rust=0.5, dents=1.2))


@headwear("bycocket", a="grim", b="bright")
def _(m):
    # Brim turned up behind and at the sides, a beak in front, a feather.
    felt, dark = S.cloth(A, 0.7, 13, 0.46), S.cloth(A, 0.7, 14, 0.34)
    hat(m, [(4.6, 4.6, 30.5, 32.75), (3.25, 3.75, 32.75, 34, 0, -0.75)], felt)
    m.box((-3.75, 30.5, 4.6), (3.75, 31.1, 7), dark, "head").box((-2, 30.5, 7), (2, 31.1, 9), dark, "head")
    m.box((-5.2, 30.4, -5.2), (5.2, 33, -4.6), dark, "head")
    m.mirrored(lambda: m.box((-5.2, 30.4, -4.6), (-4.6, 32.25, 1.5), dark, "head"))
    m.lock([(5.4, 31.5, 0.5), (5.5, 34.5, -2), (5.5, 36, -5.5)], [0.6, 0.6, 0.6], S.over(S.even(B, 0.6), (lambda p, s: p[..., 2] < -4, S.LINEN[5])), "head", 0.2, side=(0, 0.6, 0.8))


@headwear("dark_hood", ("hair",), a="grim")
def _(m):
    hood(m, S.cloth(A, 1.2, 23, 0.4), mantle=False)


@headwear("scarf_mask", ("beard",), a="grim")
def _(m):
    # Over mouth and nose, knotted behind.
    scarf = S.cloth(A, 1.3, 9, 0.46)
    m.crown(27.0, {s: 23.6 for s in range(8)}, scarf, 0.78, cap=False)
    m.box((-1, 25, -5.5), (1, 26.75, -4.7), scarf, "head")
    m.box((-1.75, 21.5, -5.6), (-0.25, 25.5, -5.2), scarf, "tail_1").box((0.25, 22.5, -5.8), (1.5, 25.5, -5.4), scarf, "tail_1", small=True)


@headwear("bandana", a="bright")
def _(m):
    cloth = S.cloth(A, 0.9, 12, 0.46)
    m.crown(33, {FRONT: 30, FRONT_L: 30, FRONT_R: 30, LEFT: 29.5, RIGHT: 29.5, BACK_L: 28.5, BACK_R: 28.5, BACK: 28.5}, cloth, 0.7)
    m.box((3.75, 28, -5.6), (5, 30.5, -4.4), cloth, "head", small=True).box((3.75, 24.5, -5.4), (4.5, 28.25, -5), cloth, "head", small=True)


@headwear("wolf", c="pelt")
def _(m):
    # The beast's own head for a cap.
    pelt = S.fur(C, 5, 0.5)
    m.crown(33.4, {FRONT: 31.2, FRONT_L: 30.8, FRONT_R: 30.8, LEFT: 29.4, RIGHT: 29.4, BACK_L: 27.0, BACK_R: 27.0, BACK: 26.0}, pelt, 0.85)
    m.box((-2.5, 31.5, 4.75), (2.5, 34, 6), pelt, "head").box((-1.5, 31.5, 6), (1.5, 33.25, 8.25), S.over(pelt, (lambda p, s: (p[..., 2] > 7.5) & (p[..., 1] > 32.5), np.array([24, 20, 22.0]))), "head")
    m.mirrored(lambda: m.box((-4.25, 32.5, -1), (-2, 35.75, 0.25), S.over(pelt, (S.ahead(-3.5, -2.5, 33, 35), S.even(S.MADDER, 0.4))), "head"))
    m.mirrored(lambda: m.box((-2.25, 32.75, 5.5), (-1.25, 33.5, 6.1), S.plain((236, 176, 66)), "head", small=True))
    m.mirrored(lambda: m.box((-1.4, 30.75, 7.25), (-0.9, 31.5, 7.75), S.even(S.BONE, 0.8), "head", small=True))


@headwear("horned", ("hair",))
def _(m):
    m.crown(30.6, {LEFT: 23.8, RIGHT: 23.8, BACK_L: 23.4, BACK_R: 23.4, BACK: 23.4}, S.mail(S.IRON, 4, 0.36), 0.62, cap=False)
    helmet(m, S.metal(S.IRON, 7, 0.44, rust=0.35), rim=S.metal(S.BRASS, 3, 0.4, rust=0.3), tip=True)
    horn = S.over(S.even(S.BONE, 0.52), (S.blots(0.4, 1.0, 4), S.even(S.BONE, 0.38)))
    m.mirrored(lambda: m.lock([(-3.9, 31.2, 0), (-5.6, 31.6, 0.1), (-7.0, 33.0, 0.3), (-7.2, 35.4, 0.5), (-6.7, 36.8, 0.6)], [0.95, 0.9, 0.72, 0.42, 0.06], horn, "head", 1.0, side=(0, 0, 1)))


@headwear("bucket", ("crown", "hair"))
def _(m):
    # Hammered out of a cooking pot, with the handle still on.
    iron = S.metal(S.IRON, 11, 0.4, rust=0.6, dents=1.5)
    hat(m, [(4.7, 4.7, 29.5, 33.5)], iron)
    hat(m, [(4.95, 4.95, 29.25, 30)], S.metal(S.IRON, 11, 0.6, rust=0.4))
    m.mirrored(lambda: m.box((-5.4, 30.5, -0.5), (-4.6, 32, 0.5), S.metal(S.IRON, 2, 0.6), "head", small=True))
    m.crown(30, {LEFT: 25, RIGHT: 25, BACK_L: 25, BACK_R: 25, BACK: 25}, S.leather(S.DARKHIDE, 7, 0.4), 0.45, cap=False)


# ---- what people carry

CUTS = {"m": dict(BROAD), "w": dict(MATRON, belly=0.0), "s": dict(STOUT)}


def extra(name, cuts="mws", **dyes):
    """One recipe, cut for every size it is worn in."""
    def f(recipe):
        for size in cuts:
            piece(f"extra/{name}_{size}", CUTS[size], size=size, **dyes)(lambda m: (ghost(m, "head", "body", "legs"), recipe(m)))
        return recipe
    return f


def sling(m, paint, right_high=True, wide=0.5, grow=0.95):
    return strap(m, paint, right_high, grow, wide)


@extra("satchel", d="leather")
def _(m):
    hide = S.leather(D, 71, 0.46)
    sling(m, S.leather(D, 72, 0.36))
    x = m.trunk_outline[0][1] + 1.1
    m.box((x - 0.4, 8.5, -2.5), (x + 1.4, 13, 2.25), hide, [("hips", 0.7), ("leg_l", 0.3)])
    m.box((x - 0.3, 10.75, -2.7), (x + 1.7, 13.25, 2.45), S.over(S.leather(D, 73, 0.54), (lambda p, s: (np.abs(p[..., 2]) < 0.5) & (p[..., 1] < 11.75), S.BRASS[5])), [("hips", 0.7), ("leg_l", 0.3)])


@extra("scarf", a="bright")
def _(m):
    cloth = S.over(S.cloth(A, 1.2, 8, 0.5), (S.band(17, 17.5), lambda p, s: S.cloth(A, 1.2, 8, 0.5)(p, s) * 0.6))
    m.trunk(24.4, 22.6, cloth, 1.0, caps=(True, True))
    m.box((0.75, 17, m.front(0.8)), (2.5, 23, m.front(1.25)), cloth, "chest")


@extra("mantle", a="wool")
def _(m):
    # The hood is down.
    cloth = S.cloth(A, 1.1, 74, 0.44)
    shoulders(m, S.over(cloth, (S.band(20.5, 21), lambda p, s: cloth(p, s) * 0.66)), 0.62, 20.5)
    z = m.back(0.8)
    m.box((-3, 20.5, z - 2), (3, 24.75, z + 0.4), cloth, "chest").box((-2, 19.5, z - 1.5), (2, 20.5, z + 0.2), cloth, "chest", small=True)
    m.trunk(24.2, 22.8, cloth, 1.15, caps=(True, True))


@extra("shawl", "w", a="wool", b="trim")
def _(m):
    cloth = S.over(S.cloth(A, 1.1, 9, 0.46), (S.every(S.band(20.4, 21.1), 2), B[4]), (S.band(22.4, 22.9), S.cloth(B, 0.5, 4, 0.5)))
    shoulders(m, cloth, 0.6, 20.4)
    m.box((-1.25, 17.5, m.front(0.75)), (1.25, 21.5, m.front(1.15)), S.torn(cloth, 18, 0.5, 3), "chest")


@extra("cloak", a="wool", c="pelt")
def _(m):
    cape(m, S.cloth(A, 1.1, 75, 0.44), 5.0, 4.0, None, None, clear=1.1)
    m.trunk(24.3, 22.5, S.fur(C, 6, 0.5), 1.0, caps=(True, True))
    m.box((-0.75, 22, m.front(0.9)), (0.75, 23.5, m.front(1.5)), GOLD, "chest", small=True)


@extra("fine_cloak", a="fine", b="trim")
def _(m):
    cape(m, S.over(S.cloth(A, 1.0, 76, 0.48), (S.band(3.0, 4.2), S.even(S.BRASS, 0.5))), 5.0, 3.0, S.cloth(B, 0.8, 4, 0.4), None, clear=1.25)
    m.trunk(24.3, 22.8, S.cloth(A, 0.8, 77, 0.42), 1.1, caps=(True, True))
    m.mirrored(lambda: m.box((-3.75, 22, m.front(0.95)), (-2.25, 23.5, m.front(1.5)), GOLD, "chest", small=True))


@extra("basket", b="linen")
def _(m):
    # On the back, with the day's harvest.
    wicker, b = S.plait(S.STRAW, 6, 0.42), m.back(0.7)
    m.box((-3.25, 14, b - 4), (3.25, 22, b), wicker, "chest").box((-3.5, 21.5, b - 4.25), (3.5, 22.5, b + 0.1), S.plait(S.OAK, 6, 0.6), "chest")
    for k, (x, z, high, c) in enumerate(((-1.6, 1.2, 24, S.MOSS), (0.4, 2.6, 24.5, S.OCHRE), (1.8, 1.1, 23.75, S.MADDER), (-0.6, 0.9, 23.5, S.MOSS))):
        m.box((x - 0.9, 22, b - z - 0.9), (x + 0.9, high, b - z + 0.9), S.fur(c, k, 0.6), "chest", small=k > 1)
    straps = S.leather(S.HIDE, 3, 0.46)
    m.mirrored(lambda: m.box((-3.5, 15, m.front(0.7)), (-2.75, 24, m.front(1.0)), straps, "chest", small=True).box((-3.5, 24, b), (-2.75, 24.8, m.front(1.0)), straps, "chest", small=True))


@extra("pack", a="wool")
def _(m):
    pack(m, S.cloth(A, 0.8, 5, 0.5))


@extra("tools", "ms", d="leather")
def _(m):
    x = m.trunk_outline[0][1] + 1.0
    m.box((-x - 0.8, 9.5, -1.5), (-x + 0.4, 12.75, 1.5), S.leather(D, 78, 0.5), "hips")
    m.box((-x - 0.5, 5.5, -0.4), (-x + 0.2, 13, 0.4), S.wood(S.OAK, 3), [("hips", 0.6), ("leg_r", 0.4)])
    m.box((-x - 0.8, 13, -1.5), (-x + 0.5, 14.5, 1.0), S.metal(S.IRON, 4, 0.5), "hips")


@extra("keys", "ws")
def _(m):
    f, hang = m.front(1.15), [("hips", 0.6), ("leg_l", 0.4)]
    m.box((2, 9.5, f), (4, 11.5, f + 0.3), S.cut(GOLD, S.ahead(2.5, 3.5, 10, 11)), hang)
    for i, x in enumerate((2.0, 2.8, 3.6)):
        m.box((x, 7 - 0.5 * (i % 2), f + 0.1), (x + 0.4, 9.75, f + 0.5), S.metal([S.IRON, S.BRASS, S.IRON][i], i), hang, small=i != 1)


@extra("beads", "wm", a="bright")
def _(m):
    z = m.front(0.8)
    beads = S.over(S.even(A, 0.6), (S.every(S.band(0, 40), 2, 1, "up"), S.BRASS[4]))
    m.lock([(-2.5, 24, z), (-1.75, 21.5, z), (0, 20.25, z), (1.75, 21.5, z), (2.5, 24, z)], [0.4] * 5, beads, "chest", 0.8, side=(0, 0, 1))


@extra("sash", "mw", a="bright")
def _(m):
    cloth = S.over(S.cloth(A, 0.9, 7, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), A[1]))
    sling(m, cloth, True, 1.0)


@extra("rope", "m")
def _(m):
    rope = S.over(S.cloth(S.LINEN, 0.3, 4, 0.5), (S.every(S.band(0, 40), 2), S.LINEN[2]))
    sling(m, rope, True, 0.9)
    sling(m, rope, True, 0.6, 1.15)


@extra("waterskin", d="leather")
def _(m):
    x = m.trunk_outline[0][1] + 1.0
    m.box((-x - 0.9, 7.5, -1.5), (-x + 0.4, 11, 1.5), S.leather(D, 79, 0.52), [("hips", 0.7), ("leg_r", 0.3)])
    m.box((-x - 0.6, 11, -0.6), (-x + 0.2, 12.5, 0.6), S.leather(D, 80, 0.4), "hips").box((-x - 0.5, 12.5, -0.4), (-x + 0.1, 13.1, 0.4), S.wood(S.OAK, 3), "hips", small=True)


@extra("bandolier", "mw", d="leather")
def _(m):
    sling(m, S.over(S.leather(D, 81, 0.4), (S.every(S.band(0, 40), 5, 2, "up"), S.IRON[5])), False, 0.8)


@extra("beast", "mw", c="pelt")
def _(m):
    pelt = S.fur(C, 82, 0.5)
    shoulders(m, S.torn(pelt, 21.5, 2, 1), 0.62, 19.5)
    m.trunk(24.4, 22.8, pelt, 1.1, caps=(True, True))


@extra("mail_mantle", "m")
def _(m):
    shoulders(m, S.mail(S.IRON, 6, 0.36), 0.62, 21.0)


# ---- who wears what. Numbers are how often; "" is nothing at all.

# Two pieces that need the same place are never worn together.
PLACES = {"neck": ("outfit/mercer", "outfit/factor", "outfit/draper", "outfit/spicer", "outfit/priest", "outfit/drover", "outfit/grandfather", "outfit/warden_of_the_gate",
                   "extra/scarf", "extra/mantle", "extra/shawl", "extra/cloak", "extra/fine_cloak", "extra/beads", "extra/beast", "extra/mail_mantle"),
          "back": ("outfit/poacher", "outfit/stalker", "outfit/w_poacher", "outfit/w_stalker", "extra/cloak", "extra/fine_cloak", "extra/basket", "extra/pack", "extra/mantle"),
          "slung": ("outfit/levy", "outfit/deserter", "outfit/footpad", "outfit/breaker", "extra/satchel", "extra/sash", "extra/rope", "extra/bandolier", "extra/basket", "extra/pack",
                    "outfit/poacher", "outfit/stalker", "outfit/w_poacher", "outfit/w_stalker")}

MILD = {k: 1 for k, v in FACES.items() if v["mild"] and not v.get("woman") and not v.get("old")}
MILD_W = {k: 1 for k, v in FACES.items() if v["mild"] and v.get("woman") and not v.get("old")}
HARD = {k: 1 for k, v in FACES.items() if not v["mild"] and not v.get("woman") and not v.get("old") and k not in ("painted", "woad")}
OLD, OLD_W = {"old": 1, "old_kind": 1}, {"w_old": 1, "w_old_merry": 1}
CUTS_M = {"swept": 3, "parted": 3, "tousled": 3, "cropped": 3, "bowl": 2, "curls": 2, "shoulder": 1, "tied": 1, "bald": 1}
CUTS_OLD = {"tonsure": 3, "shoulder": 2, "bald": 2, "cropped": 1, "swept": 1}
CUTS_W = {"w_loose": 2, "w_combed": 2, "w_tail": 2, "w_braid": 2, "w_bun": 2, "w_topknot": 1, "w_twins": 2, "w_wreath": 1, "w_bob": 1, "w_curls": 2}
CUTS_W_OLD = {"w_bun": 3, "w_combed": 1, "w_wreath": 1, "w_tail": 1}
CUTS_ROUGH = {"tousled": 3, "cropped": 2, "bald": 2, "tied": 2, "mane": 2, "crest": 1, "braids": 1, "shoulder": 1}
BEARDS = {"": 9, "short": 3, "full": 3, "broad": 1, "clean_lip": 1, "moustache": 2, "goatee": 2, "chops": 1}
BEARDS_OLD = {"": 1, "full": 2, "long": 2, "broad": 1, "clean_lip": 1, "chops": 1}
BEARDS_ROUGH = {"": 4, "short": 3, "full": 3, "broad": 2, "braided": 1, "forked": 1, "goatee": 1, "moustache": 1}


def men(outfits, hats, wears, carries, faces=None, cuts=None, beards=None, old=0.2, **more):
    return dict(dict(outfits=outfits, hats=hats, wears=wears, carries=carries, faces=faces or MILD, hair=cuts or CUTS_M, beards=beards or BEARDS,
                     old=old, old_faces=OLD, old_hair=CUTS_OLD, old_beards=BEARDS_OLD), **more)


def women(outfits, hats, wears, carries, faces=None, cuts=None, old=0.2, **more):
    return dict(dict(outfits=outfits, hats=hats, wears=wears, carries=carries, faces=faces or MILD_W, hair=cuts or CUTS_W, beards={"": 1},
                     old=old, old_faces=OLD_W, old_hair=CUTS_W_OLD, old_beards={"": 1}), **more)


ROLES = {
    "commoner": {
        "men": men({"farmer": 3, "lad": 3, "drover": 2, "craftsman": 2, "grandfather": 1}, {"": 5, "straw": 3, "felt": 3, "tall_felt": 1, "skullcap": 1, "hood": 1, "chaperon": 1, "fur_hat": 1},
                   {"": 5, "scarf": 2, "mantle": 2, "cloak": 1, "sash": 1}, {"": 5, "satchel": 2, "basket": 1, "tools": 2, "waterskin": 2, "rope": 1, "pack": 1}),
        "women": women({"gown_apron": 3, "bodice": 3, "surcote": 2, "widow": 2, "reaper": 2}, {"": 7, "white_coif": 2, "kerchief": 3, "wimple": 1, "straw": 1, "flowers": 1, "hood": 1},
                       {"": 5, "shawl": 3, "scarf": 1, "beads": 2, "mantle": 1}, {"": 5, "satchel": 1, "basket": 2, "keys": 1, "waterskin": 1})},
    "merchant": {
        "men": men({"mercer": 1, "factor": 1}, {"": 2, "feathered": 3, "chaperon": 3, "fur_hat": 2}, {"": 1}, {"": 2, "satchel": 2, "keys": 1}, old=0.3),
        "women": women({"draper": 1, "spicer": 1}, {"": 3, "feathered": 2, "chaperon": 1, "fur_hat": 1, "wimple": 1}, {"": 1}, {"": 2, "satchel": 2, "keys": 1}, old=0.25)},
    "innkeeper": {
        "men": men({"host": 1}, {"": 3, "felt": 1, "skullcap": 1}, {"": 1}, {"": 1, "keys": 2}, old=0.3),
        "women": women({"hostess": 1}, {"": 3, "kerchief": 2, "white_coif": 1}, {"": 3, "beads": 1}, {"": 1, "keys": 2}, cuts={"w_topknot": 3, "w_bun": 2, "w_wreath": 1, "w_braid": 1}, old=0.25)},
    "smith": {"men": men({"smith": 1}, {"": 2, "headband": 2, "bandana": 1, "skullcap": 1}, {"": 1}, {"": 1}, cuts={"bald": 2, "cropped": 3, "tied": 2, "crest": 1, "braids": 1}, beards={"": 1, "full": 2, "broad": 3, "braided": 2, "short": 1})},
    "priest": {"men": men({"priest": 1}, {"": 1}, {"": 1}, {"": 1}, cuts={"tonsure": 1}, old=0.6)},
    "guard": {"men": men({"watchman": 1, "warden_of_the_gate": 1}, {"kettle": 3, "kettle_and_coif": 3, "nasal": 3, "coif": 1}, {"": 4, "scarf": 1}, {"": 3, "waterskin": 1, "satchel": 1},
                         faces={**HARD, **MILD}, beards=dict(BEARDS_ROUGH, braided=0, forked=0), cuts=CUTS_M, old=0.12, old_faces={"old_grim": 1, "old": 1})},
    "levy": {"men": men({"levy": 1, "levy_jack": 1}, {"": 1, "leather_cap": 4, "kettle": 2, "straw": 1, "felt": 1, "hood": 1, "bucket": 1}, {"": 3, "scarf": 1}, {"": 2, "waterskin": 1, "satchel": 1}, old=0.15)},
    "footman": {"men": men({"footman": 1}, {"nasal_brass": 1, "cheeks": 1}, {"": 1}, {"": 1}, faces={**HARD, **MILD}, old=0.05, old_faces={"old_grim": 1})},
    "cutthroat": {"men": men({"robber": 1, "deserter": 1, "footpad": 1}, {"": 3, "dark_hood": 3, "scarf_mask": 2, "bandana": 2, "rusty_kettle": 2, "bucket": 0.6, "felt": 1},
                             {"": 3, "mail_mantle": 1, "beast": 1, "scarf": 1}, {"": 3, "waterskin": 1, "rope": 1, "bandolier": 1}, faces=dict(HARD, painted=0.5, woad=0.5), cuts=CUTS_ROUGH, beards=BEARDS_ROUGH, old=0.08,
                             old_faces={"old_grim": 1})},
    "thief": {"men": men({"footpad": 2, "lad": 2, "drover": 1}, {"": 3, "dark_hood": 2, "scarf_mask": 2, "bandana": 2, "felt": 1}, {"": 4, "scarf": 2}, {"": 3, "satchel": 1, "rope": 1, "waterskin": 1},
                         faces=dict(HARD, weary=2, plain=1), cuts=CUTS_ROUGH, beards=BEARDS_ROUGH, old=0)},
    "hob": {"men": men({"watchman": 1}, {"skullcap": 1}, {"scarf": 1}, {"waterskin": 1}, old=1, old_faces={"old_grim": 1})},
    "hamo": {"men": men({"ironback": 1}, {"wolf": 1}, {"": 1}, {"bandolier": 1}, faces={"scarred": 1}, cuts={"mane": 1}, beards={"broad": 1}, old=0)},
    "archer": {
        "men": men({"poacher": 1, "stalker": 1}, {"": 2, "bycocket": 3, "dark_hood": 2, "headband": 1, "bandana": 1, "scarf_mask": 1}, {"": 1}, {"": 1}, faces=dict(HARD, ploughman=1, weary=1), cuts=CUTS_ROUGH, beards=BEARDS_ROUGH, old=0.05,
                   old_faces={"old_grim": 1}),
        "women": women({"w_poacher": 1, "w_stalker": 1}, {"": 3, "bycocket": 2, "dark_hood": 3, "headband": 2}, {"": 1}, {"": 1}, faces={"w_hard": 2, "w_camouflaged": 2, "w_one_eyed": 1, "w_grave": 1, "w_lidded": 1},
                       cuts={"w_tail": 3, "w_braid": 3, "w_bob": 1, "w_twins": 1, "w_curls": 1}, old=0)},
    "brute": {"men": men({"breaker": 1, "inked": 1, "ironback": 1}, {"": 4, "wolf": 1, "horned": 1, "bucket": 0.5}, {"": 1}, {"": 1}, faces=dict(HARD, painted=2, woad=2), cuts={"crest": 2, "bald": 3, "braids": 2, "mane": 2, "tied": 1},
                         beards={"": 1, "broad": 2, "braided": 3, "forked": 2, "full": 1}, old=0.12, old_faces={"old_grim": 1})},
}

# Soldiers of the six peoples have a chest of their own.
soldiers.enlist(sys.modules[__name__])
gear.enlist(sys.modules[__name__])

# What a player may choose from, in the order of the arrows on the screen; a character remembers places in these lists, so only add at the end.
WANDERER = {
    "pasts": ["squire", "hedge_mage", "huntsman", "foundling", "sellsword", "pedlar"],
    "skin": ["fair", "pale", "rosy", "golden", "olive", "tan", "umber", "brown", "ebony"],
    "hair_colour": ["brown_hair", "black", "chestnut", "auburn", "red", "blond", "ash", "grey_hair", "white"],
    "eyes": ["eyes_blue", "eyes_green", "eyes_hazel", "eyes_brown", "eyes_dark", "eyes_grey", "eyes_amber"],
    "cloth": list(DYES["cloak"]),
    "men": {"faces": ["plain", "ploughman", "cheerful", "freckled", "weary", "round", "stern", "mole", "old", "grim", "scarred", "cut", "broken", "one_eyed", "sly"],
            "hair": ["swept", "parted", "tousled", "cropped", "bowl", "curls", "shoulder", "mane", "tied", "crest", "braids", "tonsure", "bald"],
            "beards": ["", "short", "full", "broad", "long", "braided", "forked", "clean_lip", "moustache", "goatee", "chops"]},
    "women": {"faces": ["w_plain", "w_smiling", "w_freckled", "w_grave", "w_full", "w_lidded", "w_mole", "w_old", "w_hard", "w_camouflaged", "w_one_eyed"],
              "hair": ["w_loose", "w_combed", "w_tail", "w_braid", "w_bun", "w_topknot", "w_twins", "w_wreath", "w_bob", "w_curls"], "beards": [""]},
    # The first of each is what a character of that past looks like before anybody chooses.
    "cloths": {"squire": "woad", "hedge_mage": "wine", "huntsman": "forest", "foundling": "woad", "sellsword": "madder", "pedlar": "ochre"},
    "dyes": {"squire": {"b": "soot", "d": "hide"}, "hedge_mage": {"b": "night", "c": "ochre", "d": "hide"}, "huntsman": {"b": "hide", "d": "tanned"},
             "foundling": {"b": "wool", "c": "linen", "d": "tanned"}, "sellsword": {"b": "soot", "d": "darkhide"}, "pedlar": {"b": "wool", "c": "madder", "d": "hide"}},
}


# ---- making them

# Pieces are made apart from each other, so that some would lie in one plane by chance and flicker. Every kind grows by a hair of its own.
GROWTH = {"outfit": 0.0, "face": 0.0, "hair": 0.03, "beard": 0.06, "extra": 0.09, "hat": 0.12}


def grown(m, at, by):
    """Moves every face of a finished piece outwards."""
    way = np.zeros_like(at)
    for f in m.faces:
        for i in f.v:
            way[i] += f.n
    at = at + by * np.clip(np.round(way, 3), -1, 1)
    # Blocks that stood on one another now overlap a little: the one put on later goes in front.
    order = {id(f): i for i, f in enumerate(m.faces)}
    for _ in range(6):
        pushed = {}
        for f, g, out in m.clashes(at):
            later = f if order[id(f)] > order[id(g)] else g
            pushed[id(later)] = (later, out)
        for f, out in pushed.values():
            at[list(f.v)] += out * 0.04
        if not pushed:
            break
    return at


def bake(name):
    """Both meshes of a piece with their pictures: what is painted already, and what is dyed later."""
    p = PIECES[name]
    out = []
    for detail, fine in ((1, 2), (0, 1)):
        made = []
        for on in (False, True):
            S.marked(on)
            m = Body(detail, **p["kind"])
            p["recipe"](m)
            made.append(m)
        S.marked(False)
        at, pic, _, dyes = finish(made[0], fine, made[1], S.marked)
        out.append((made[0], grown(made[0], at, GROWTH[name.split("/")[0]]), pic, dyes))
    return out


def worn_by():
    """Pieces that belong to the soldiers of one people, and to which."""
    out = {}
    for role, both in ROLES.items():
        people = role.split("_")[0] if role.split("_")[0] in H.YOUNGER else {"levy": "ostrane", "footman": "ostrane"}.get(role)
        for pool in both.values() if people else ():
            out.update({f"outfit/{n}": people for n in pool["outfits"]} | {f"hat/{n}": people for n in pool["hats"] if n})
    return out


def store_younger(name):
    """The same piece in the colours of a younger house; nothing if it shows none."""
    with H.redyed(worn_by()[name]):
        fresh = bake(name)
    for (_, _, pic, dyes), far in zip(fresh, ("", "_far")):
        path = OUT / f"textures/entity/wardrobe/{name}{far}.png"
        with Image.open(path) as im:
            old = np.asarray(im)
        new = np.hstack([pic, dyes])
        if new.shape != old.shape:
            raise ValueError(f"{name} has another shape in other colours")
        if not far and np.array_equal(new, old):
            return f"{name}: the same in all houses"
        Image.fromarray(new).save(path.with_name(f"{path.stem.removesuffix('_far')}_cadet{far}.png"), optimize=True)
    return f"{name}: another picture"


def store(name):
    meshes = bake(name)
    for (m, at, pic, dyes), far in zip(meshes, ("", "_far")):
        path = OUT / f"textures/entity/wardrobe/{name}{far}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        # Left what is painted, right what is dyed.
        Image.fromarray(np.hstack([pic, dyes])).save(path, optimize=True)
    write(OUT / f"people/wardrobe/{name}.json", [(m, at, (pic.shape[1], pic.shape[0])) for m, at, pic, _ in meshes])
    a, b = meshes
    return f"{name}: {len(a[0].faces)} faces, {a[2].shape[1]}x{a[2].shape[0]}; far {len(b[0].faces)}"


def missing():
    """Names in the lists above that nobody has made."""
    for role, both in ROLES.items():
        for pool in both.values():
            for what, kind in dict(outfits="outfit", hats="hat", faces="face", old_faces="face", hair="hair", old_hair="hair", beards="beard", old_beards="beard").items():
                yield from (f"{role}: {kind}/{n}" for n in pool[what] if n and f"{kind}/{n}" not in PIECES)
            yield from (f"{role}: extra/{n}" for what in ("wears", "carries") for n in pool[what] if n and not any(f"extra/{n}_{c}" in PIECES for c in CUTS))
    yield from (f"{p}: dye {g}" for p, d in PIECES.items() for g in d["dyes"].values() if g not in DYES)
    yield from (f"{g}: ramp {r}" for g, d in DYES.items() for r in d if r not in RAMPS)
    for sex, w in (("men", ""), ("women", "w_")):
        yield from (f"outfit/{w}past_{p}" for p in WANDERER["pasts"] if f"outfit/{w}past_{p}" not in PIECES)
        yield from (f"{sex}: {kind}/{n}" for what, kind in dict(faces="face", hair="hair", beards="beard").items() for n in WANDERER[sex][what] if n and f"{kind}/{n}" not in PIECES)


def table():
    if wrong := list(missing()):
        raise SystemExit("Nobody has made these: " + ", ".join(wrong))
    pieces = {}
    for name, p in PIECES.items():
        kind = name.split("/")[0]
        plain_name = name.rsplit("_", 1)[0] if kind == "extra" else name
        pieces[name] = {k: v for k, v in dict(size=p["size"] if kind == "outfit" else None, covers=p["covers"], dyes=p["dyes"], places=[k for k, v in PLACES.items() if plain_name in v]).items() if v}
    return dict(ramps={k: ["%02x%02x%02x" % tuple(int(round(c)) for c in step) for step in v] for k, v in RAMPS.items()}, dyes=DYES, dark=["umber", "brown", "ebony"], pieces=pieces,
                cadet=[n for n in worn_by() if (OUT / f"textures/entity/wardrobe/{n}_cadet.png").exists()], roles=ROLES, wanderer=WANDERER)


# ---- to look at

def choose(rng, options):
    names = [k for k, w in options.items() if w > 0]
    w = np.array([options[k] for k in names], float)
    return names[rng.choice(len(names), p=w / w.sum())]


def somebody(role, sex, seed):
    """A person, as Wardrobe.java would put one together, though not the same one: (pieces, dyes by piece)."""
    rng = np.random.default_rng(seed)
    pool = ROLES[role][sex]
    old = rng.random() < pool["old"]
    pre = "old_" if old else ""
    skin = choose(rng, DYES[pool.get("skin", "skin")])
    dark = skin in ("umber", "brown", "ebony")
    own = {"skin": skin, "hair": choose(rng, DYES["old_hair" if old else pool.get("hair_colour", "dark_hair" if dark else "hair")]), "eyes": choose(rng, DYES[pool.get("eyes", "dark_eyes" if dark else "eyes")])}
    outfit_ = "outfit/" + choose(rng, pool["outfits"])
    names, taken = [outfit_], {k for k, v in PLACES.items() if outfit_ in v}
    size = PIECES[outfit_]["size"]
    hat_ = choose(rng, pool["hats"])
    covers = PIECES[f"hat/{hat_}"]["covers"] if hat_ else []
    names.append("face/" + choose(rng, pool[pre + "faces"]))
    if "hair" not in covers:
        names.append("hair/" + choose(rng, pool[pre + "hair"]))
    chin = choose(rng, pool[pre + "beards"])
    if chin and "beard" not in covers:
        names.append("beard/" + chin)
    if hat_:
        names.append("hat/" + hat_)
    for what in ("wears", "carries"):
        fits = {k: w for k, w in pool[what].items() if not k or f"extra/{k}_{size}" in PIECES and not any(f"extra/{k}" in PLACES[t] for t in taken)}
        x = choose(rng, fits)
        if x:
            names.append(f"extra/{x}_{size}")
            taken |= {k for k, v in PLACES.items() if f"extra/{x}" in v}
    used, dyes = set(), {}
    for n in names:
        dyes[n] = dict(own)
        for slot, group in PIECES[n]["dyes"].items():
            fresh = {k: w for k, w in DYES[group].items() if k not in used} or DYES[group]
            dyes[n][slot] = choose(rng, fresh)
            if slot != "d":
                used.add(dyes[n][slot])
    return names, dyes, covers


def scene(names, dyes, covers, baked, detail=1, at=(0, 0, 0)):
    out = []
    for n in names:
        m, p, pic, dye = baked[n][0 if detail else 1]
        look = S.dyed(pic, dye, {k: RAMPS[dyes[n][k]] if k in dyes[n] else np.zeros((7, 3)) for k in S.SLOTS})
        faces = [f for f in m.faces if not (f.part == "crown" and "crown" in covers)]
        out.append((p + np.array(at, float), faces, look))
    return out


def crowd(path, roles, each=12, view=(-24, 7), detail=1, seed=0, zoom=9.5):
    people_ = [somebody(role, list(ROLES[role])[k % len(ROLES[role])], seed + 97 * k) for role in roles for k in range(each)]
    with ProcessPoolExecutor(4) as pool:
        pics = list(pool.map(portrait, [(p, view, detail, zoom) for p in people_]))
    across = min(each, 12)
    w, h = pics[0].size
    im = Image.new("RGB", (w * across, h * -(-len(pics) // across)))
    for i, pic in enumerate(pics):
        im.paste(pic, (w * (i % across), h * (i // across)))
    im.save(path)


KEPT = {}  # pieces that this process has baked


def portrait(job):
    (names, dyes, covers), view, detail, zoom = job
    for n in names:
        if n not in KEPT:
            KEPT[n] = bake(n)
    return draw(scene(names, dyes, covers, KEPT, detail), (int(17 * zoom), int(41 * zoom)), view[0], view[1], zoom, (0, 18.2, 0))


def main():
    args = sys.argv[1:]
    picture = next((a for a in args if a.endswith(".png")), None)
    names = [a for a in args if not a.startswith("--") and not a.endswith(".png")]
    if picture:
        crowd(picture, names or list(ROLES), view=(152, 7) if "--back" in args else (-24, 7))
        return
    if "--table" not in args:
        with ProcessPoolExecutor(4) as pool:
            wanted = [n for n in PIECES if not names or any(n.startswith(x) for x in names)]
            for line in pool.map(store, wanted):
                print(line)
            for line in pool.map(store_younger, [n for n in wanted if n in worn_by()]):
                print(line)
    (OUT / "people/wardrobe.json").write_text(json.dumps(table(), separators=(",", ":")) + "\n")


if __name__ == "__main__":
    main()
