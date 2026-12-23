"""Soldiers of the six peoples, each known from afar by colour and helmet, and three companions with a story.

Every people arms five kinds of soldier: those who come with what they have, those who are paid, and the few whom a crown
trusts with its life; and two kinds of archer. What a soldier wears is a piece in the wardrobe (wardrobe.py), dyed when
somebody puts it on: `enlist` hands it all over. The companions are drawn once, by recipes as in people.py."""
import numpy as np

import heraldry as H
import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Ring
from heraldry import CHALK, GROVE, JET, PURPLE, RUSTRED, SEA, SUN
from people import (BLUE, BROAD, DARK, GREEN, HAZEL, LEAN, MAN, PALE_BLUE, WOMAN, Body, beard, belt, between, boots, bracers, cape as cape_, coif, cuirass, face, greaves,
                    hands, hat, helmet, hood, kettle_hat, knife, long_hair, patches, pauldrons, quiver, shirt, short_hair, shoulders, strap, tassets, trousers, tunic)
from townsfolk import collar, feather, robe, stole, surcoat, wheat

SAND = S.ramp("54432e", "937a54", "c9ad7c", "e6d1a4", "f8ecce")
BRONZE = S.ramp("23130a", "553516", "8f6129", "c49246", "f0cf88")
WHITEFUR = S.ramp("6d6a68", "a5a19c", "d2cec7", "ece9e2", "fbfaf6")
INK = np.array([44, 82, 122.0])

WARRIOR = dict(WOMAN, shoulders=0.93, arms=0.88, legs=0.94)
GOLD = S.metal(S.BRASS, 3, 0.56)
THREAD = S.even(S.BRASS, 0.64)


def cape(m, paint, wide=4.6, low=3.0, lining=None, collar=None):
    """Hangs clear of the coats and plates that soldiers wear beneath."""
    return cape_(m, paint, wide, low, lining, collar, fall=2.0)


# ---- paints

def flat_around(p, s):
    return np.where(abs(s.n[2]) > 0.7, p[..., 0], np.where(abs(s.n[0]) > 0.7, p[..., 2], (p[..., 0] - np.sign(s.n[0] * s.n[2] or 1) * p[..., 2]) * 0.7))


def plaid(ground, stripe, thread, seed=0, light=0.5, size=3.0):
    """Woven in checks: broad stripes both ways, and a thin bright thread between them."""
    base, over = S.cloth(ground, 0.8, seed, light, joints=(17,)), S.cloth(stripe, 0.8, seed + 1, light)

    def f(p, s):
        u, v = (flat_around(p, s) / size) % 1.0, (p[..., 1] / size) % 1.0
        c, d = base(p, s), over(p, s)
        share = 0.5 * (u < 0.36) + 0.5 * (v < 0.36)
        c = c * (1 - share[..., None]) + d * share[..., None]
        line = ((u > 0.6) & (u < 0.6 + 0.5 / size)) | ((v > 0.6) & (v < 0.6 + 0.5 / size))
        return np.where(line[..., None], 0.45 * c + 0.55 * S.tone(thread, np.full(p.shape[:-1], 0.62)), c)
    return f


def lamellar(colours, lace, seed=0, light=0.46):
    """Upright plates in rows, laced to one another."""
    def f(p, s):
        u = flat_around(p, s)
        row = np.floor(p[..., 1] / 1.5 + 1e-3)
        t = p[..., 1] / 1.5 - row
        a = (u / 1.0) % 1.0
        k = np.floor(u).astype(int)
        v = light + 0.2 * (S._hash(k, row.astype(int), k * 0, seed) - 0.5) + 0.2 * (t - 0.4)
        v = np.where(a < 0.5, v + 0.12, v - 0.06)
        v = np.where(t > 0.99 - 0.34, v + 0.1, v)
        c = S.tone(colours, S.lit(p, s, v) + 0.2 * s.edge)
        gap = t < 0.34
        cord = S.tone(lace, S.lit(p, s, np.where(a < 0.5, 0.62, 0.3)))
        return np.where(gap[..., None], cord, c)
    return f


def fish(colours, seed=0, light=0.46):
    """Small scales with round tips, each half hidden by the two above it."""
    tip = np.array([[-0.26, 0.24, 0.24, -0.26], [-0.02, 0.08, 0.08, -0.02], [-0.12, -0.03, -0.03, -0.12]])

    def f(p, s):
        row = np.floor(p[..., 1] / s.fine + 1e-3).astype(int)
        col = np.floor(flat_around(p, s) / s.fine + 1e-3).astype(int) + 2 * ((row // 3) % 2)
        v = light + tip[row % 3, col % 4] + 0.18 * (S._hash(col // 4, row // 3, col * 0, seed) - 0.5)
        return S.tone(colours, S.lit(p, s, v) + 0.14 * s.edge)
    return f


def dyed(colours, seed=0, light=0.5, folds=1.0):
    return S.cloth(colours, folds, seed, light, joints=(17,))


def foliage(seed=0, hem=None):
    """Leaves laid over one another like tiles, no two of quite the same green. Below `hem` only their tips are left."""
    ramps = (GROVE, S.MOSS, S.FOREST, GROVE, S.MOSS, S.OCHRE)

    def leaf(p, s):
        v = np.floor(p[..., 1] / s.fine + 1e-3).astype(int)
        u = np.floor(flat_around(p, s) / s.fine + 1e-3).astype(int) + 2 * ((v // 3) % 2)
        return u // 4, v // 3, u % 4, v % 3

    def f(p, s):
        col, row, a, t = leaf(p, s)
        light = 0.52 + 0.24 * (S._hash(col, row, col * 0, seed) - 0.5) + np.where(a == 1, 0.1, 0) - np.where(t == 2, 0.12, 0)
        light = np.where((t == 0) & ((a == 0) | (a == 3)), 0.27, light)
        kind = (S._hash(col, row, col * 0, seed + 7) * (len(ramps) - 0.45)).astype(int)
        return np.select([(kind == i)[..., None] for i in range(len(ramps))], [S.tone(r, S.lit(p, s, light)) for r in ramps])

    def between_tips(p, s):
        _, _, a, t = leaf(p, s)
        return (abs(s.n[1]) < 0.5) & (p[..., 1] < hem + 0.5) & (t == 0) & ((a == 0) | (a == 3))
    return f if hem is None else S.cut(f, between_tips)


def leaves(seed=0):
    return S.over(S.cloth(GROVE, 1.1, seed, 0.44), (S.blots(0.22, 0.9, seed + 2), S.cloth(S.MOSS, 0.8, seed, 0.6)), (S.blots(0.14, 0.7, seed + 5), S.cloth(S.HIDE, 0.8, seed, 0.44)))


# ---- pieces

def mail(m, colours=S.STEEL, seed=5, low=6.6, wrist=13.4, light=0.36):
    rings = S.mail(colours, seed, light)
    m.trunk(23.7, 11.5, rings, 0.2)
    m.skirt(12.2, low, rings, 0.28, 0.5)
    m.mirrored(lambda: m.arm(22.9, wrist, rings, 0.24, caps=(True, True)))
    return rings


def bands(m, paint, top=22.0, low=13.0, count=6, grow=0.4, rim=None):
    """Hoops of plate, every other one standing out over its neighbours."""
    step = (top - low) / count
    for i in range(count):
        y = top - i * step
        p = S.over(paint, (S.band(y - step, y - step + 0.5), lambda q, s: paint(q, s) * 0.62))
        if rim is not None:
            p = S.over(p, (S.every(S.band(y - 1.0, y - 0.5), 6), rim))
        m.trunk(y, y - step, p, grow + 0.18 * (i % 2 == 0), caps=(True, True))
    return m


def straps_below(m, paint, low=7.4, grow=0.5, flare=0.7, over_=1.6):
    """A kilt of leather strips; the upper row covers the gaps of the lower."""
    m.skirt(12.4, low, paint, grow, flare)
    m.skirt(12.5, low + 2.2, paint, grow + 0.24, flare * over_ * 0.7)
    return m


def strips(colours, tip, seed=0, wide=1.5):
    base = S.leather(colours, seed, 0.46)

    def gap(p, s):
        return (flat_around(p, s) / wide) % 1.0 < 0.5 / wide

    def stud(p, s):
        a = (flat_around(p, s) / wide) % 1.0
        return (a >= 0.5 / wide) & (np.floor(p[..., 1] / s.fine + 1e-3).astype(int) % 6 == 3)
    return S.over(base, (gap, S.tone(colours, np.array(0.08))), (stud, tip))


def turban(m, paint, high=1.0, tail=True, jewel=None, low=30.0):
    """Wound around the head in blocks, each turn a little aside of the one below; the last crosses over the brow."""
    wound = S.over(paint, (lambda p, s: (abs(s.n[1]) < 0.5) & (np.floor((p[..., 1] + 0.25 * np.floor(flat_around(p, s) + 1e-3)) / s.fine + 1e-3).astype(int) % 4 == 0), lambda p, s: paint(p, s) * 0.82))
    hat(m, [(5.0, 5.0, low, low + 1.5), (5.5, 5.5, low + 1.5, low + 3, 0.25, -0.25), (4.5, 4.5, low + 3, low + 4, -0.25, -0.25)] + ([(2.5, 2.5, low + 4, low + 4.75, 0, -0.25)] if high > 0.7 else []), wound)
    for i in range(4):
        m.box((2 * i - 4, low + 0.25 + 0.5 * i, 4.5), (2 * i - 2, low + 1.75 + 0.5 * i, 5.75), paint, "head")
    if tail:
        m.box((1, 25, -6.1), (3, 31.5, -5.1), paint, "head").box((1.25, 21, -6), (3, 25.25, -5.3), paint, "tail_1").box((1.25, 18.5, -5.9), (2.75, 21, -5.4), paint, "tail_2")
    if jewel is not None:
        m.box((-1, low + 0.5, 5.5), (1, low + 2.5, 6.1), S.over(GOLD, (S.ahead(-0.5, 0.5, low + 1, low + 2), np.array(jewel, float))), "head")
    return m


def veil(m, paint):
    """Across nose and mouth, and down upon the chest."""
    m.crown(27.0, {side: 23.5 for side in range(8)}, paint, 0.5, cap=False)
    m.box((-1, 25.5, 4.2), (1, 27.25, 4.75), paint, "head")
    return m.trunk(24, 22.5, paint, 0.95, caps=(True, True))


def drape(m, paint):
    """The end of a headcloth, over the back of the head and the neck."""
    return m.crown(31, {LEFT: 26, RIGHT: 26, BACK_L: 23.5, BACK_R: 23.5, BACK: 23.5}, paint, 0.6, cap=False)


def plume(m, paint, tall=3.0, long=6.0, thick=1.0, base=(0, 33.75, -0.5)):
    """Hair or feathers that stand up from a helmet and fall behind it."""
    x, y, z = base
    w, end, mid = 1.0 if thick >= 1 else 0.75, float(np.round(y - long)), float(np.round(y - long * 0.4))
    m.box((x - 0.5, y - 0.5, z - 0.5), (x + 0.5, y + 1, z + 0.5), paint, "head")
    m.box((x - w, y + 0.75, -4.9), (x + w, y + tall, z + 1.25), paint, "head").box((x - w, y + 1.5, z + 1.25), (x + w, y + tall - 0.5, z + 2.25), paint, "head", small=True)
    m.box((x - w, mid, -6.4), (x + w, y + tall - 0.75, -4.9), paint, "head").box((x - w, mid - 2.5, -6.3), (x + w, mid, -5.0), paint, "tail_1")
    return m.box((x - w, end, -6.2), (x + w, mid - 2.5, -5.1), S.cut(paint, m.bitten({side: end for side in range(8)}, 1.5, 3)), "tail_2")


def crest(m, paint, holder, across=False, tall=2.75):
    """Bristles in a comb of metal, from brow to nape or from ear to ear, stepping down on either side."""
    def piece(a, b, foot, top, w, p):
        if across:
            m.mirrored(lambda: m.box((-b, foot, -w), (-a, top, w), p, "head"))
        else:
            for k in (1, -1):
                m.box((-w, foot, min(k * a, k * b)), (w, top, max(k * a, k * b)), p, "head")
    for a, b, foot, less in ((0, 3, 33.75, 0), (3, 4.5, 32.75, 0.5), (4.5, 6, 30.75 if across else 31.25, 1.75)):
        piece(a, b, foot, foot + 0.5, 1.0, holder)
        piece(a, b, foot + 0.5, 34.25 + tall - less, 0.75, paint)
    if not across:
        # Behind, it reaches down to the neck.
        m.box((-0.75, 27.5, -6), (0.75, 31.25, -4.9), S.cut(paint, m.bitten({side: 27.5 for side in range(8)}, 1.5, 5)), "head")
    return m


def neck_guard(m, paint, low=25.0, out=1.75):
    """A shelf of metal that keeps blows off the neck."""
    m.box((-4.7, low + 0.75, -5.1), (4.7, 29.75, -4.5), paint, "head")
    return m.box((-4.95, low, -4.75 - out), (4.95, low + 0.75, -2.5), paint, "head")


def cheek_plates(m, paint, rim=None):
    p = paint if rim is None else S.over(paint, (S.band(24.5, 25.0), rim))
    return m.mirrored(lambda: m.box((-4.65, 25, 0.5), (-4.05, 29.75, 4.65), paint, "head").box((-4.65, 24.5, 4.05), (-3, 27, 4.7), p, "head"))


def sallet(m, paint, rim=None, visor=None, tail=2.0):
    """Smooth and dark, with a long tail over the neck; `visor` closes it."""
    edge = rim or paint
    hat(m, [(4.6, 4.6, 29.5, 32.75), (3.5, 3.5, 32.75, 33.75)], paint)
    hat(m, [(4.8, 4.8, 29.25, 30)], edge)
    m.box((-4.65, 26, -4.65), (4.65, 29.5, 1), paint, "head")
    m.box((-4.95, 25.25, -4.75 - tail), (4.95, 26.25, 0), S.over(paint, (S.band(25.25, 25.75), edge)), "head")
    # A ridge along the skull.
    m.box((-0.5, 33.5, -3.75), (0.5, 34.5, 3.75), edge, "head").box((-0.5, 30, 4.5), (0.5, 33.25, 4.95), edge, "head", small=True).box((-0.5, 27, -4.95), (0.5, 33.25, -4.5), edge, "head", small=True)
    if visor is not None:
        slit = S.over(visor, (S.ahead(-3.5, 3.5, 27.5, 28), np.array([9, 7, 9.0])), (S.band(24, 24.5), edge), (S.band(28.5, 29.25), edge))
        m.box((-4.7, 24, 0.5), (4.7, 29.25, 5.0), slit, "head")
        holes = S.over(visor, (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] > 24.5) & (p[..., 1] < 26.5) & (np.floor(p[..., 1] / s.fine).astype(int) % 2 == 0) & (np.floor(p[..., 0] / s.fine).astype(int) % 2 == 0), np.array([12, 10, 12.0])))
        m.box((-2.5, 24, 4.9), (2.5, 27, 5.75), holes, "head")
        m.mirrored(lambda: m.box((-5.1, 28, -0.5), (-4.6, 29.5, 1), edge, "head", small=True))
    return m


def felt_hat(m, felt, band, side=1, wide=7.0):
    """Broad in the brim, which is turned up on one side."""
    hat(m, [(4.6, 4.6, 30.5, 33.5), (3.5, 3.5, 33.5, 34.5, 0, -0.5)], felt)
    hat(m, [(4.8, 4.8, 30.5, 31.75)], band)
    hat(m, [(wide, wide, 30, 30.75)], felt)
    x = side * (wide - 0.25)
    return m.box((x - 0.35, 30.5, -4), (x + 0.35, 32.25, 4), felt, "head")


def beast_hood(m, pelt, eyes=(214, 160, 60), nose=(24, 20, 22)):
    """The animal's own head, worn as a cap: it still looks out over the brow of whoever killed it."""
    m.crown(33.4, {FRONT: 31, FRONT_L: 30.5, FRONT_R: 30.5, LEFT: 24.5, RIGHT: 24.5, BACK_L: 23.5, BACK_R: 23.5, BACK: 23.5}, pelt, 0.85)
    m.box((-2.5, 31.5, 4.75), (2.5, 34, 6), pelt, "head").box((-1.5, 31.5, 6), (1.5, 33.25, 8.25), S.over(pelt, (lambda p, s: (p[..., 2] > 7.5) & (p[..., 1] > 32.5), np.array(nose, float))), "head")
    m.mirrored(lambda: m.box((-4.25, 32.5, -1), (-2, 35.75, 0.25), S.over(pelt, (S.ahead(-3.5, -2.5, 33, 35), S.even(S.MADDER, 0.5))), "head"))
    m.mirrored(lambda: m.box((-2.25, 32.75, 5.5), (-1.25, 33.5, 6.1), S.plain(eyes), "head", small=True))
    m.mirrored(lambda: m.box((-1.4, 30.75, 7.25), (-0.9, 31.5, 7.75), S.even(S.BONE, 0.8), "head", small=True))
    # Its jaws hang beside the wearer's cheeks.
    return m.mirrored(lambda: m.box((-4.95, 24, 3.75), (-3.75, 30.5, 5.0), pelt, "head"))


def mantle(m, pelt, grow=0.5, low=21.2, seed=0, arms=True):
    """Fur over the shoulders, with a ragged edge; without `arms` it ends where the plates on them begin."""
    low = float(np.round(low))
    if not arms:
        return m.trunk(24, low - 2, S.torn(pelt, low, 2.0, seed), grow + 0.3, caps=(True, True))
    return shoulders(m, S.torn(pelt, low, 2.0, seed), grow, low - 2)


def leaf_mantle(m, seed=0):
    """Two rows of leaves about the shoulders, their tips hanging free."""
    for low, grow in ((19.5, 0.55), (22.5, 0.9)):
        paint = foliage(seed + int(low), low)
        m.trunk(24, low, paint, grow + 0.2, caps=(True, False))
        m.mirrored(lambda: m.arm(24, low, paint, grow, caps=(True, False)))
    return m


def fly(m, paint, x, half, low, clear=0.9, top=24):
    """A narrow length of cloth down the back, that swings like a cape."""
    def hung(y):
        return [("chest", 1.0)] if y > 21 else between(y, 21.0, 19.0, "chest", "cape_1") if y > 18.5 else between(y, 18.0, 14.0, "cape_1", "cape_2") if y > 13 else between(y, 12.0, 8.0, "cape_2", "cape_3")
    z = m.back(clear)
    return m.wrap([Ring((x, y, z - 0.25 - 0.06 * (24 - y)), half, 0.25, 0, hung(y)) for y in (*(y for y in (top, 21, 19, 16, 12, 8) if y > low + 1), low)], paint)


def braids(m, colours, seed=0, low=18.5, top=28.0, ring=None):
    """One on either side of the face, down in front of the shoulders."""
    h = S.hair(colours, seed)
    plaited = S.over(h, (lambda p, s: np.floor(p[..., 1] / s.fine + 1e-3).astype(int) % 3 == 0, lambda p, s: h(p, s) * 0.66))
    m.mirrored(lambda: m.wrap([Ring((-3.9, y, 3.5), 0.7, 1.05, 0, bone) for y, bone in ((top, "head"), (24, "head"), (low, "chest"))], plaited))
    return m.mirrored(lambda: m.box((-4.75, low + 0.5, 2.3), (-3.05, low + 1.25, 4.7), ring or GOLD, "chest", small=True))


def shoulder_straps(m, paint, x0, x1, low, grow, thick=0.35):
    """From the breast over the shoulders to the back."""
    f, b = m.front(grow), m.back(grow)
    return m.mirrored(lambda: m.box((-x1, low, f - 0.2), (-x0, 24.4, f + thick), paint, "chest").box((-x1, low, b - thick), (-x0, 24.4, b + 0.2), paint, "chest"))


def torc(m, metal=None, grow=0.55):
    metal = metal or S.metal(BRONZE, 5, 0.6)
    twist = S.over(metal, (lambda p, s: np.floor((p[..., 0] + p[..., 1]) / s.fine).astype(int) % 2 == 0, S.metal(BRONZE, 5, 0.38)))
    f, b = m.front(grow), m.back(grow)
    m.mirrored(lambda: m.box((-3.25, 22.75, f - 0.2), (-1, 23.5, f + 0.5), twist, "chest").box((-1.5, 22.5, f - 0.1), (-0.75, 23.75, f + 0.75), metal, "chest"))
    return m.box((-3.25, 22.75, b - 0.5), (3.25, 23.5, b + 0.2), twist, "chest", small=True)


def antlers(m, big=1.0, seed=0, at=(4.0, 32.0, 0)):
    """Two beams with their tines, every branch a block."""
    horn = S.over(S.even(S.BONE, 0.5), (S.blots(0.4, 1.0, 4 + seed), S.even(S.BONE, 0.34)))
    x, y, z = at
    w = 0.5 if big > 0.8 else 0.4

    def bar(a, b, small=False):
        lo, hi = np.minimum(a, b) * big - w, np.maximum(a, b) * big + w
        m.box(lo + [-x, y, z], hi + [-x, y, z], horn, "head", small=small)

    def one():
        bar((0, 0, 0), (-2, 0, 0))
        bar((-2, 1, 0), (-2, 4.5, 0))
        bar((-2, 2, 1), (-2, 2, 2.25))
        bar((-2, 3, 2.25), (-2, 4, 2.25), True)
        bar((-3, 4.5, 0), (-3.75, 4.5, 0))
        bar((-3.75, 5.5, 0), (-3.75, 7.5, 0))
        bar((-2, 5.5, -1), (-2, 6.75, -1), True)
    return m.mirrored(one)


def spectacles(m, paint):
    """A guard for eyes and nose that hangs from the helmet's brow, as an owl looks."""
    rows = ("xxxxxxxxxxxxxxxx", "xx....xxxx....xx", "x......xx......x", "x......xx......x", "x......xx......x", "x......xx......x", "xx....xxxx....xx", ".xxxxxxxxxxxxxx.")
    there = S.stamp(rows, -4, 30, letter="x")
    m.box((-4, 26, 4.0), (4, 30, 4.6), S.cut(paint, lambda p, s: (s.n[2] > 0.5) & ~there(p, s)), "head")
    return m.box((-0.5, 25.75, 4.5), (0.5, 30, 5.1), paint, "head")


def shell(m, paint):
    """A mask over the whole face."""
    m.box((-4.4, 24, 3), (4.4, 30.5, 4.75), paint, "head")
    return m.box((-0.5, 26, 4.7), (0.5, 28.5, 5.4), S.over(paint, (lambda p, s: s.n[1] < -0.5, S.BRASS[1])), "head")


def buried_head(m):
    """For closed helmets: nobody sees the face, so nothing more than a dark shape is there."""
    return m.box((-4, 24, -4), (4, 32, 4), S.even(S.SOOT, 0.1), "head")


def beads(m, pts, paint, bones="chest", size=0.34):
    return m.lock(pts, [size] * len(pts), S.over(paint, (S.every(S.band(0, 40), 2, 1, "up"), S.BRASS[1])), bones, 0.9, small=True, side=(0, 0, 1))


def sash(m, paint, tails=True, y=11.75, high=1.75, grow=0.62):
    """Wound around the waist, its ends hanging down from a knot."""
    m.trunk(y + high, y, S.over(paint, (S.band(y + 0.75, y + 1.25), lambda p, s: paint(p, s) * 0.72)), grow + 0.1, caps=(True, True))
    if tails:
        f = m.front(grow + 0.1)
        m.box((1, y - 0.25, f - 0.2), (3.25, y + high, f + 0.6), paint, "torso")
        m.strip(1.6, 0.75, y + 0.5, y - 6, paint, grow + 0.3).strip(3.0, 0.5, y + 0.5, y - 4.5, S.over(paint, (lambda p, s: s.n[2] > 0, lambda p, s: paint(p, s) * 0.86)), grow + 0.2)
    return m


# ---- what differs from one soldier to the next

# Filled in when the game dresses somebody: hose, a second cloth, what they wear for pride, and leather. Metal and the colour
# of a people stay as they are, or nobody could tell in a fight who is who.
HOSE, CLOTH, PRIDE, LEATHER, SKIN = (S.DYE[slot] for slot in ("a", "b", "c", "d", "skin"))
STEEL, IRON, BLACK = S.metal(S.STEEL, 5, 0.5), S.metal(S.IRON, 5, 0.5, rust=0.12), S.metal(JET, 5, 0.46, polish=1.3)
BRONZED, EDGE = S.metal(BRONZE, 5, 0.5), S.metal(JET, 3, 0.74)
BRIGHT_BRONZE, BRIGHT_STEEL = S.metal(BRONZE, 3, 0.7), S.metal(S.STEEL, 3, 0.7)
LACES = (S.every(S.band(13, 17.5), 3, 1, "up"), S.DARKHIDE[1])


def hide(seed=3, light=0.46):
    return S.leather(LEATHER, seed, light)


def hose(m, folds=1.0):
    return trousers(m, S.cloth(HOSE, folds, 6, 0.44, joints=(6,)))


def gloves(m, light=0.48):
    return hands(m, SKIN, 4, S.leather(LEATHER, 4, light))


def laced(m, seed=5, light=0.44, grow=0.5):
    """A jerkin, closed in front."""
    paint = S.over(S.leather(LEATHER, seed, light), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.TANNED[5]))
    return m.trunk(22.5, 12.5, paint, grow, caps=(True, True))


def slit(k, s):
    """A skirt that is open in front."""
    return s != FRONT or k < 1


# Small things of their own; half of all soldiers carry one.

def scarf(m):
    wool = S.cloth(PRIDE, 1.2, 8, 0.5)
    m.trunk(24, 22.5, wool, 1.05, caps=(True, True))
    return m.box((1, 18.5, m.front(0.85)), (2.75, 23, m.front(1.3)), S.over(wool, (S.band(18.5, 19), lambda p, s: wool(p, s) * 0.6)), "chest")


def field_sign(m):
    """A broad sash from shoulder to hip and a band around each arm: worn when both sides dress alike."""
    wool = S.over(S.cloth(PRIDE, 0.9, 7, 0.54), (S.every(S.band(0, 40), 6, 1, "up"), PRIDE[1]))
    strap(m, wool, False, 1.0, 1.5)
    return m.mirrored(lambda: m.arm(20.75, 18.75, S.cloth(PRIDE, 0.6, 4, 0.55), 0.66, caps=(True, True)))


def armband(m):
    m.arm(20.5, 19, S.cloth(PRIDE, 0.6, 4, 0.52), 0.62, caps=(True, True))
    return m.box((-9.1, 17.5, -0.5), (-8.6, 19.5, 0.75), S.cloth(PRIDE, 0.6, 5, 0.46), "arm_r", small=True)


def bedroll(m):
    """Rolled up across the back, with two straps around it."""
    b = m.back(0.95)
    wool = S.over(S.cloth(PRIDE, 0.6, 8, 0.48), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(np.maximum(np.abs(p[..., 1] - 21.5), np.abs(p[..., 2] - b + 1.25)) / s.fine).astype(int) % 2 == 0), S.LINEN[4]))
    m.box((-4.25, 20.25, b - 2.5), (4.25, 22.75, b), wool, "chest")
    return m.mirrored(lambda: m.box((-3, 20.1, b - 2.65), (-2.25, 22.9, b + 0.1), hide(4), "chest"))


HIP = [("hips", 0.6), ("leg_l", 0.4)]


def waterskin(m):
    skin = S.over(hide(7, 0.5), (S.every(S.band(8.5, 9), 2), S.LINEN[4]))
    m.box((4.9, 7, -1.5), (6.4, 10, 1.5), skin, HIP)
    return m.box((5.25, 10, -0.5), (6, 11.25, 0.5), S.even(S.BONE, 0.6), HIP, small=True)


def satchel(m):
    strap(m, hide(4, 0.44), True, 0.95, 0.5)
    m.box((4.9, 7, -2), (6.5, 11, 2), hide(7, 0.5), HIP)
    return m.box((4.8, 9.25, -2.1), (6.65, 11.25, 2.1), S.over(hide(8, 0.58), (lambda p, s: (s.n[0] > 0.5) & (np.abs(p[..., 2]) < 0.5) & (p[..., 1] < 10), S.BRASS[5])), HIP, small=True)


def horn(m):
    bone = S.over(S.even(S.BONE, 0.54), (S.blots(0.4, 1.0, 4), S.even(S.BONE, 0.42)))
    m.box((4.9, 7.5, -2.25), (6.4, 9, -0.75), S.over(bone, (lambda p, s: s.n[2] < -0.5, S.BONE[0]), (lambda p, s: p[..., 2] < -1.75, S.BRASS[5])), HIP)
    return m.box((5, 7.75, -0.75), (6.1, 8.75, 1), bone, HIP).box((5.1, 8.25, 1), (5.9, 10, 1.75), bone, HIP).box((5.25, 10, 1.1), (5.75, 11.25, 1.6), S.metal(S.BRASS, 3, 0.56), HIP, small=True)


def rope(m):
    coil = S.over(S.cloth(S.LINEN, 0.4, 3, 0.44), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor(p[..., 2] / s.fine).astype(int)) % 3 == 0, S.LINEN[1]))
    return m.box((4.9, 7, -2), (5.9, 11, 2), S.cut(coil, lambda p, s: (abs(s.n[0]) > 0.5) & (np.abs(p[..., 1] - 9) < 1) & (np.abs(p[..., 2]) < 1)), HIP)


def amulet(m):
    f = m.front(0.95)
    cord = S.stamp(("x.......x", "xx.....xx", ".xx...xx.", "..xxxxx.."), -2.25, 22.5, letter="x")
    m.box((-2.25, 20.5, f), (2.25, 22.5, f + 0.25), S.cut(hide(3, 0.36), lambda p, s: (abs(s.n[2]) < 0.5) | ~cord(p, s)), "chest", small=True)
    return m.box((-0.75, 18.75, f - 0.1), (0.75, 20.5, f + 0.5), S.over(GOLD, (S.ahead(-0.25, 0.25, 19.25, 20), S.tone(PRIDE, np.array(0.7)))), "chest")


# Headgear for more than one people. `covers` in the table below says what of a head disappears under it.

def leather_cap(m):
    hat(m, [(4.6, 4.6, 30.25, 33), (3.5, 3.5, 33, 33.75)], hide(5))
    return hat(m, [(4.8, 4.8, 30, 31)], S.over(hide(6, 0.56), (S.every(S.band(30.25, 30.75), 4), S.BRASS[5])))


def headband(m):
    return hat(m, [(4.7, 4.7, 29.5, 30.5)], S.over(S.cloth(PRIDE, 0.5, 6, 0.5), (S.every(S.band(29.75, 30.25), 4), S.BRASS[5])))


# ---- Ostrane: madder and cream, wheat on the breast

def ostrane_knight(m):
    """Harness from head to foot under a parted coat."""
    rim = S.metal(S.BRASS, 3, 0.52)
    hose(m)
    mail(m, S.STEEL, 5, 7.0)
    surcoat(m, S.MADDER, CLOTH, 431, 4.4, badge=False, grow=0.6)
    cuirass(m, S.over(STEEL, wheat(0, 20.8, S.metal(S.BRASS, 3, 0.66))), rim, 14.8)
    belt(m, LEATHER, S.BRASS, 12.4, 1.2, 0.82, 0)
    tassets(m, STEEL, rim=rim)
    pauldrons(m, STEEL, 1.2, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 17.8, STEEL, 0.44, caps=(True, True)))
    bracers(m, S.over(STEEL, (S.band(13.5, 14.1), rim), (S.band(15.9, 16.6), rim)), 16.6, 13.5, 0.52)
    greaves(m, STEEL, rim=rim)
    m.mirrored(lambda: m.leg(10.6, 7.0, STEEL, 0.4, caps=(True, True)))
    boots(m, S.DARKHIDE, 4, seed=5, metal=STEEL)
    cape(m, S.over(S.cloth(S.MADDER, 1, 5, 0.5), (S.band(2.0, 3.4), THREAD)), 4.8, 2.4, S.cloth(CLOTH, 0.8, 4, 0.5))
    hands(m, SKIN, 0, S.metal(S.STEEL, 6, 0.44))
    return m


def great_helm(m):
    """Brass bars in a cross over sight and breath."""
    rim = S.metal(S.BRASS, 3, 0.52)
    coif(m, S.mail(S.STEEL, 5, 0.34))
    front = S.over(STEEL, (S.ahead(-4, 4, 27.5, 28), np.array([10, 9, 12.0])),
                   (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 26.5) & (p[..., 1] > 24.5) & (np.abs(p[..., 0]) > 1) & (np.floor(p[..., 1] / s.fine).astype(int) % 2 == 0) & (np.floor(p[..., 0] / s.fine).astype(int) % 2 == 0), np.array([12, 11, 14.0])),
                   (S.every(S.band(31.5, 32), 4), S.STEEL[6]))
    hat(m, [(4.75, 4.75, 23.75, 32.75), (3.75, 3.75, 32.75, 33.75)], front)
    m.box((-0.5, 24.25, 4.6), (0.5, 32.25, 5.15), rim, "head").box((-4.9, 28.25, 2.5), (4.9, 29, 5.05), rim, "head")
    return plume(m, S.hair(PRIDE, 5, 0.52, 40), 3.25, 6, 1, (0, 33.75, -0.5))


def visored_helm(m):
    """The visor is up: it stands over the brow like the bill of a bird."""
    rim = S.metal(S.BRASS, 3, 0.52)
    coif(m, S.mail(S.STEEL, 5, 0.36))
    helmet(m, STEEL, nasal=False, rim=rim, cheeks=True)
    bill = S.over(STEEL, (lambda p, s: (abs(s.n[2]) < 0.5) & (abs(s.n[0]) < 0.5) & (np.floor(p[..., 0] / s.fine).astype(int) % 3 == 0) & (np.abs(p[..., 0]) < 3) & (p[..., 2] > 5), np.array([20, 20, 26.0])))
    m.box((-4, 31, 4.6), (4, 33.25, 6.25), bill, "head").box((-2.5, 31.25, 6.25), (2.5, 32.75, 7.25), bill, "head")
    m.mirrored(lambda: m.box((-5.1, 30, -0.75), (-4.6, 31.5, 0.75), rim, "head", small=True))
    return plume(m, S.hair(PRIDE, 5, 0.56, 40), 3.0, 6, 1, (0, 33.75, -1))


def ostrane_bowman(m):
    hose(m)
    shirt(m, S.cloth(S.LINEN, 1, 17, 0.54, joints=(17,)), puff=0.3)
    half = S.over(S.quilt(CLOTH, 3, 0.5), (lambda p, s: p[..., 0] < 0, S.quilt(S.MADDER, 3, 0.46)), (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.HIDE[1]))
    m.trunk(23.6, 11.8, half, 0.42)
    m.skirt(12.2, 6.8, half, 0.46, 0.7, keep=slit)
    m.mirrored(lambda: m.arm(22.9, 17.4, S.quilt(S.MADDER, 3, 0.46), 0.4, caps=(True, True)))
    belt(m, LEATHER, S.IRON, 12.2, 1.0, 0.64, 2)
    bracers(m, S.over(hide(), LACES), 16.4, 13.6, 0.4)
    boots(m, LEATHER, 5.0, S.leather(S.DARKHIDE, 9, 0.5), 2, straps=2)
    gloves(m)
    return quiver(m)


def red_hood(m):
    return hood(m, S.over(S.cloth(S.MADDER, 1.2, 23, 0.46), (S.band(21, 21.9), THREAD)))


def iron_cap(m):
    hood(m, S.cloth(S.MADDER, 1.1, 19, 0.44), up=False)
    iron = S.metal(S.STEEL, 7, 0.44, dents=1.1)
    hat(m, [(4.6, 4.6, 30.5, 32.75), (3.5, 3.5, 32.75, 33.75)], iron)
    return hat(m, [(4.8, 4.8, 30, 30.75)], S.over(iron, (S.every(S.band(30, 30.5), 4), S.STEEL[6])))


def bycocket(m):
    """A felt hat with a beak and a feather."""
    felt, dark = S.cloth(S.MADDER, 0.7, 13, 0.46), S.cloth(S.MADDER, 0.7, 14, 0.34)
    hood(m, S.cloth(S.MADDER, 1.1, 19, 0.44), up=False)
    hat(m, [(4.6, 4.6, 30.5, 32.75), (3.25, 3.75, 32.75, 34, 0, -0.75)], felt)
    m.box((-3.75, 30.5, 4.6), (3.75, 31.1, 7), dark, "head").box((-2, 30.5, 7), (2, 31.1, 9), dark, "head").box((-5.2, 30.4, -5.2), (5.2, 33, -4.6), dark, "head")
    m.mirrored(lambda: m.box((-5.2, 30.4, -4.6), (-4.6, 32.25, 1.5), dark, "head"))
    return feather(m, S.even(PRIDE, 0.6))


def ostrane_longbowman(m):
    """A brigandine in the crown's colours."""
    hose(m)
    linen = S.cloth(S.LINEN, 1, 17, 0.54, joints=(17,))
    studs = S.over(S.cloth(S.MADDER, 0.7, 5, 0.48), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) % 3 == 0) & (np.floor(flat_around(p, s) / s.fine).astype(int) % 3 == 0), S.BRASS[6]), (S.ahead(-0.5, 0.5, 12, 23), S.HIDE[1]))
    shirt(m, linen, puff=0.3)
    mail(m, S.STEEL, 5, 6.4, 16.4)
    m.mirrored(lambda: m.arm(17.2, 13.3, linen, 0.3, caps=(True, True)))
    tunic(m, studs, 7.4, 0.46, 0.6, None, split=True, top=23.2)
    belt(m, LEATHER, S.BRASS, 12.2, 1.1, 0.72, 2)
    knife(m, -4.8, 3)
    pauldrons(m, S.metal(S.STEEL, 4, 0.46), 0.98, 2, right=False, rim=S.metal(S.STEEL, 4, 0.68))
    bracers(m, S.over(hide(), (S.every(S.band(13, 18), 3, 1, "up"), S.BRASS[4])), 17.0, 13.5, 0.42)
    greaves(m, hide(6), rim=S.BRASS[4])
    boots(m, LEATHER, 5.2, S.leather(S.HIDE, 9, 0.5), 2)
    cape(m, S.over(S.cloth(CLOTH, 1, 5, 0.44), (S.band(6.4, 7.4), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 4.2, 6.5)
    hood(m, S.cloth(CLOTH, 1.1, 19, 0.44), up=False)
    gloves(m)
    return quiver(m, 2)


def goose_feather_helm(m):
    kettle_hat(m, S.metal(S.STEEL, 7, 0.46), S.metal(S.STEEL, 7, 0.7))
    return feather(m, S.over(S.even(S.LINEN, 0.72), (lambda p, s: p[..., 2] < -4, S.MADDER[4])))


def archers_sallet(m):
    """Open in front, with a cloth wound around it."""
    sallet(m, STEEL, S.metal(S.BRASS, 3, 0.52), tail=1.25)
    return hat(m, [(5.0, 5.0, 30, 31.25)], S.cloth(PRIDE, 1.2, 4, 0.5))


# ---- Vaelmark: sea blue, wolf and iron

NORTH = dyed(SEA, 451, 0.48)
BORDER = S.over(S.cloth(S.OCHRE, 0.4, 3, 0.5), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor(np.abs(flat_around(p, s)) / s.fine).astype(int)) % 3 == 0, SEA[1]))
WINDING = S.over(S.cloth(S.WOOL, 0.5, 6, 0.46), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.WOOL[1]))
PELT = S.fur(PRIDE, 4, 0.5)


def wound_shoes(m, cuff=None):
    boots(m, LEATHER, 3.0, cuff, 5)
    return m.mirrored(lambda: m.leg(6.3, 2.8, WINDING, 0.3, caps=(True, True)))


def farmers_coat(m, coat, stripe):
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.52, joints=(17,)), puff=0.3)
    coat = S.over(coat, (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) % 8 == 0) & (p[..., 1] < 18), stripe))
    return tunic(m, coat, 5.8, 0.36, 0.62, coat, 14.8, BORDER)


def vaelmark_bondi(m):
    hose(m)
    farmers_coat(m, NORTH, S.WOOL[3])
    m.trunk(22.4, 12.4, S.over(hide(5, 0.44), (S.every(S.every(S.band(13, 22), 4), 4, 1, "up"), S.IRON[6])), 0.5, caps=(True, True))
    belt(m, LEATHER, S.IRON, 12.0, 1.2, 0.74, 1)
    knife(m, -4.7, 3)
    wound_shoes(m)
    hands(m, SKIN, 0)
    return mantle(m, PELT, 0.4, 21.6)


def fur_cap(m):
    hat(m, [(4.55, 4.55, 31, 33), (3.5, 3.5, 33, 34)], hide(5))
    hat(m, [(0.5, 4.75, 31, 33.25), (4.75, 0.5, 31, 33.25), (0.5, 3.7, 33.25, 34.25), (3.7, 0.5, 33.25, 34.25)], IRON)
    return hat(m, [(5.1, 5.1, 30, 31.75)], PELT)


def nasal_helm(m):
    return helmet(m, IRON, nasal=True, rim=S.metal(S.IRON, 3, 0.62))


def mail_curtain(m):
    """Rings that hang from the rim of a helmet over cheeks and neck."""
    return m.crown(30.6, {LEFT: 23.8, RIGHT: 23.8, BACK_L: 23.4, BACK_R: 23.4, BACK: 23.4}, S.mail(S.IRON, 4, 0.38), 0.62, cap=False)


def vaelmark_huscarl(m):
    """Mail to the knee under the blue coat."""
    hose(m)
    mail(m, S.IRON, 5, 5.0, 14.6, 0.4)
    m.mirrored(lambda: m.arm(16, 13.3, S.cloth(CLOTH, 1, 5, 0.48, joints=(17,)), 0.2, caps=(True, True)))
    m.trunk(22.6, 12.4, S.over(NORTH, (S.band(12.3, 13.3), BORDER), (S.band(21.8, 22.7), BORDER)), 0.46, caps=(True, True))
    m.skirt(12.4, 7.4, S.over(NORTH, (S.band(7.3, 8.4), BORDER)), 0.48, 0.7, keep=slit)
    strap(m, hide(3, 0.48), True, 0.62, 0.7)
    belt(m, LEATHER, S.BRASS, 12.0, 1.3, 0.74, 1)
    knife(m, -4.8, 3)
    bracers(m, S.over(hide(6), (S.every(S.every(S.band(14, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.5, 0.44)
    wound_shoes(m, PELT)
    cape(m, S.over(S.cloth(CLOTH, 1, 6, 0.46), (S.band(3.4, 4.6), BORDER)), 4.9, 3.6, S.cloth(S.SOOT, 0.8, 4, 0.4))
    mantle(m, PELT, 0.45, 21.6)
    return gloves(m)


def owl_helm(m):
    """Rings of iron around the eyes and a comb of brass."""
    comb = S.metal(S.BRASS, 4, 0.5)
    mail_curtain(m)
    helmet(m, IRON, nasal=False, rim=S.metal(S.BRASS, 4, 0.48))
    spectacles(m, IRON)
    return m.box((-0.5, 33.25, -3.75), (0.5, 34.5, 3.75), comb, "head").box((-0.5, 30.5, 4.5), (0.5, 33.25, 5.1), comb, "head").box((-0.5, 28.5, -5.1), (0.5, 33.25, -4.5), comb, "head", small=True)


def horned_helm(m):
    """Nobody wears horns in a shield wall, except those who mean to be seen."""
    mail_curtain(m)
    helmet(m, IRON, nasal=True, rim=S.metal(S.BRASS, 4, 0.48))
    bone = S.over(S.even(S.BONE, 0.54), (S.blots(0.4, 1.0, 4), S.even(S.BONE, 0.42)))
    return m.mirrored(lambda: m.box((-6.5, 31, -0.75), (-4.5, 32.5, 0.75), bone, "head").box((-7.25, 31.75, -0.6), (-6, 34.5, 0.6), bone, "head").box((-7, 34.5, -0.4), (-6.25, 36.25, 0.4), bone, "head"))


def vaelmark_oathsworn(m):
    """Iron plates laced with blue."""
    plates, gold = lamellar(S.IRON, SEA, 5, 0.52), S.metal(S.BRASS, 4, 0.56)
    hose(m)
    mail(m, S.IRON, 5, 4.8, 13.6, 0.38)
    m.trunk(22.8, 11.8, plates, 0.56, caps=(True, True))
    m.skirt(12.4, 6.4, plates, 0.6, 0.8, keep=slit)
    belt(m, LEATHER, S.BRASS, 12.0, 1.4, 0.86, 1)
    strap(m, S.over(hide(3, 0.48), (S.every(S.band(0, 40), 4, 1, "up"), S.BRASS[5])), True, 0.76, 0.75)
    pauldrons(m, IRON, 1.12, 3, rim=gold)
    bracers(m, S.over(IRON, (S.band(13.5, 14.1), gold), (S.band(15.9, 16.6), gold)), 16.6, 13.5, 0.5)
    greaves(m, IRON, rim=gold)
    boots(m, LEATHER, 4.6, PELT, 5)
    cape(m, S.fur(PRIDE, 8, 0.44), 5.1, 3.4, S.cloth(SEA, 0.8, 4, 0.4))
    mantle(m, PELT, 0.7, 21.8, arms=False)
    return hands(m, SKIN, 0, S.metal(S.IRON, 6, 0.44))


def boar_helm(m):
    """Snout over the brow, bristles down the back."""
    gold = S.metal(S.BRASS, 4, 0.56)
    mail_curtain(m)
    helmet(m, IRON, nasal=False, rim=gold, cheeks=True)
    spectacles(m, gold)
    m.box((-1, 33.5, -3.5), (1, 35.5, 2.5), gold, "head").box((-0.75, 33, 2.5), (0.75, 35, 4.75), gold, "head")
    m.box((-0.5, 32.75, 4.75), (0.5, 34, 6), S.over(gold, (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] > 33) & (p[..., 1] < 33.5), S.BRASS[1])), "head")
    m.box((-0.75, 30.75, -5.1), (0.75, 34.5, -3.5), gold, "head")
    m.mirrored(lambda: m.box((-1.1, 33, 4.5), (-0.6, 34.25, 5.25), S.even(S.BONE, 0.7), "head", small=True))
    m.mirrored(lambda: m.box((-1.25, 35, 1.25), (-0.5, 36.25, 2.25), gold, "head", small=True))
    return m.box((-0.25, 35.5, -3.25), (0.25, 36.75, 1), S.over(S.metal(S.BRASS, 4, 0.7), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(p[..., 2] / s.fine + 1e-3).astype(int) % 2 == 0), S.BRASS[2])), "head")


def raven_helm(m):
    """The other beast of their oaths: wings laid back along the skull."""
    gold = S.metal(S.BRASS, 4, 0.56)
    mail_curtain(m)
    helmet(m, IRON, nasal=True, rim=gold, cheeks=True)
    black = S.over(S.even(JET, 0.4), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(p[..., 2] / s.fine + 1e-3).astype(int) % 3 == 0), JET[1]))
    m.box((-1, 33.5, 0), (1, 35.25, 4), black, "head").box((-0.5, 33.75, 4), (0.5, 34.75, 5.75), gold, "head")
    m.mirrored(lambda: m.box((-1.1, 34.5, 2.5), (-0.9, 35, 3), S.plain((214, 160, 60)), "head", small=True))
    return m.mirrored(lambda: m.box((-5.25, 31, -3.5), (-4.65, 33.5, 1.5), black, "head").box((-5.4, 32.5, -6), (-4.8, 35, -1.5), black, "head"))


def vaelmark_hunter(m):
    hose(m)
    farmers_coat(m, dyed(CLOTH, 4, 0.48), SEA[3])
    laced(m, 5, 0.42, 0.52)
    bracers(m, S.over(hide(), LACES), 16.6, 13.5, 0.44)
    belt(m, LEATHER, S.IRON, 12.0, 1.2, 0.74, 2)
    knife(m, -4.7, 3)
    wound_shoes(m, PELT)
    hands(m, SKIN, 0)
    return quiver(m)


def pelt_hood(m):
    return hood(m, PELT)


def blue_cap(m):
    """Knitted, with a border of its own."""
    hood(m, PELT, up=False)
    hat(m, [(4.7, 4.7, 30, 32.5), (4.0, 4.0, 32.5, 33.5), (2.5, 2.5, 33.5, 34.25)], S.over(S.quilt(SEA, 3, 0.5), (S.band(30, 31), BORDER)))
    return hat(m, [(0.75, 0.75, 34.25, 35.25)], S.fur(WHITEFUR, 3, 0.6))


def vaelmark_wolfbow(m):
    """Under a white pelt."""
    white = S.fur(WHITEFUR, 5, 0.5)
    hose(m)
    mail(m, S.IRON, 5, 6.4, 16.2, 0.4)
    m.mirrored(lambda: m.arm(17, 13.3, NORTH, 0.26, caps=(True, True)))
    tunic(m, NORTH, 7.0, 0.42, 0.62, None, trim=BORDER, split=True)
    m.trunk(22.4, 12.6, S.over(hide(5, 0.44), (S.every(S.every(S.band(13, 22), 3), 3, 1, "up"), S.STEEL[6])), 0.56, caps=(True, True))
    belt(m, LEATHER, S.BRASS, 12.0, 1.2, 0.78, 2)
    knife(m, -4.8, 3)
    bracers(m, S.over(hide(), (S.every(S.band(13, 17.4), 3, 1, "up"), S.STEEL[5])), 17.0, 13.5, 0.44)
    wound_shoes(m, white)
    cape(m, white, 4.4, 5.6, S.leather(S.TANNED, 4, 0.4))
    mantle(m, white, 0.4, 21.6)
    gloves(m)
    return quiver(m)


def white_wolf(m):
    return beast_hood(m, S.fur(WHITEFUR, 5, 0.5), (120, 180, 210))


# ---- Sarith: sun gold and white linen against the heat

DESERT = dyed(SAND, 485, 0.6, 1.2)
HEM = S.over(S.cloth(S.MADDER, 0.4, 3, 0.46), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor(np.abs(flat_around(p, s)) / s.fine).astype(int)) % 4 == 0, S.BRASS[6]))


def desert_boots(m):
    """Wide trousers, gathered above soft boots whose toes turn up."""
    pants = S.cloth(HOSE, 1.3, 8, 0.5, joints=(6,))
    m.trunk(13.2, 12.0, pants, 0.3, caps=(False, True))
    m.mirrored(lambda: m.leg(12.2, 4.0, pants, 0.45, caps=(False, True)))
    boots(m, LEATHER, 4.6, S.leather(S.MADDER, 3, 0.46), 2)
    return m.mirrored(lambda: m.box((-3, 0.25, 2.2), (-1, 1.25, 3.25), hide(3), "foot_r").box((-2.5, 1, 2.75), (-1.5, 2, 3.4), hide(3, 0.56), "foot_r", small=True))


def sarith_guardsman(m):
    desert_boots(m)
    shirt(m, DESERT, puff=0.5)
    quilt = S.over(S.quilt(SAND, 5, 0.56), (S.ahead(-0.5, 0.5, 6, 23), S.cloth(CLOTH, 0.5, 3, 0.48)))
    m.trunk(23.6, 11.8, quilt, 0.44)
    m.skirt(12.2, 5.4, S.over(quilt, (S.band(5.3, 6.4), HEM)), 0.48, 0.8, keep=slit)
    m.mirrored(lambda: m.arm(22.9, 17.6, S.over(quilt, (S.band(17.5, 18.4), HEM)), 0.4, caps=(True, True)))
    bracers(m, hide(), 15.8, 13.5, 0.4)
    sash(m, S.cloth(CLOTH, 1, 5, 0.5))
    knife(m, -4.7, 3)
    collar(m, DESERT, 0.7, 22.6)
    return hands(m, SKIN, 0)


def wound_turban(m):
    return turban(m, S.cloth(PRIDE, 1.5, 9, 0.56), 0.9)


def draped_turban(m):
    wound = S.cloth(PRIDE, 1.5, 9, 0.56)
    drape(m, wound)
    return turban(m, wound, 0.9)


def iron_skull(m):
    """A cap of iron over a headcloth."""
    drape(m, S.cloth(PRIDE, 1.5, 9, 0.56))
    hat(m, [(4.6, 4.6, 30.5, 32.75), (3.5, 3.5, 32.75, 33.75), (0.75, 0.75, 33.75, 35)], S.metal(S.STEEL, 7, 0.46))
    return hat(m, [(5.0, 5.0, 29.5, 31)], S.cloth(PRIDE, 1.5, 4, 0.52))


def spired_helm(m):
    """Drawn out to a point, with a cloth around it against the sun."""
    steel = S.over(STEEL, (lambda p, s: (p[..., 1] > 31.8) & (np.floor(flat_around(p, s) + 0.5).astype(int) % 2 == 0), S.metal(S.STEEL, 5, 0.4)))
    coif(m, S.mail(S.STEEL, 5, 0.4))
    hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 34), (2.25, 2.25, 34, 35), (1, 1, 35, 36), (0.4, 0.4, 36, 38.5)], steel)
    m.box((-0.5, 26, 4.3), (0.5, 30.5, 5.1), GOLD, "head")
    wrap = S.cloth(PRIDE, 1.5, 9, 0.56)
    hat(m, [(5.1, 5.1, 30.25, 31.75, 0.25, 0)], wrap)
    m.box((-3.5, 30.5, 4.8), (0, 32, 5.6), wrap, "head").box((-0.5, 31, 4.8), (2.5, 32.5, 5.6), wrap, "head", small=True)
    return m.box((1, 25, -6), (3, 31.25, -5), wrap, "head").box((1.25, 20.5, -5.9), (2.75, 25.25, -5.2), wrap, "tail_1")


def mirror_helm(m):
    """Low and round, ringed with brass, a tuft of white on top."""
    coif(m, S.mail(S.STEEL, 5, 0.4))
    hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 34)], STEEL)
    hat(m, [(4.85, 4.85, 29.75, 30.75), (3.7, 3.7, 32.6, 33.1)], GOLD)
    m.box((-0.5, 26, 4.3), (0.5, 30.5, 5.1), GOLD, "head")
    return plume(m, S.hair(PRIDE, 5, 0.6, 40), 3.0, 7.0, 1.0, (0, 34, -1))


def sarith_ghulam(m):
    """Steel laced with red, and a mirror on the breast that throws the sun back."""
    plates, brass, steel = lamellar(S.STEEL, S.MADDER, 5, 0.5), S.metal(S.BRASS, 5, 0.5), S.metal(S.STEEL, 4, 0.48)
    desert_boots(m)
    shirt(m, DESERT, puff=0.45)
    mail(m, S.STEEL, 5, 6.0, 15.0, 0.42)
    m.skirt(12.3, 4.6, S.over(dyed(SUN, 5, 0.5), (S.band(4.5, 5.6), HEM)), 0.4, 0.8, keep=slit)
    m.trunk(22.8, 12.2, plates, 0.5, caps=(True, True))
    m.skirt(12.4, 8.4, plates, 0.62, 0.7, keep=slit)
    disc = S.over(brass, (S.stamp((".xxxxxx.", "x......x", "x......x", "x......x", "x......x", "x......x", "x......x", ".xxxxxx."), -2, 21, letter="x"), S.BRASS[1]), (S.stamp((".xx.", "xxxx", "xxxx", ".xx."), -1, 20, letter="x"), S.MADDER[4]))
    m.box((-2, 17, m.front(0.4)), (2, 21, m.front(1.0)), disc, "chest")
    sash(m, S.cloth(CLOTH, 1, 5, 0.48))
    pauldrons(m, steel, 1.0, 2, rim=brass)
    bracers(m, S.over(steel, (S.band(13.5, 14.1), brass), (S.band(15.9, 16.6), brass)), 16.6, 13.5, 0.46)
    return gloves(m)


def sarith_immortal(m):
    plates, gold = lamellar(S.BRASS, SAND, 5, 0.5), S.metal(S.BRASS, 4, 0.6)
    desert_boots(m)
    shirt(m, DESERT, puff=0.45)
    mail(m, S.BRASS, 5, 6.0, 15.0, 0.42)
    m.skirt(12.3, 3.2, S.over(DESERT, (S.band(3.1, 4.6), HEM)), 0.42, 0.9, keep=slit)
    m.trunk(22.9, 12.0, plates, 0.56, caps=(True, True))
    m.skirt(12.4, 7.0, plates, 0.66, 0.8, keep=slit)
    sash(m, S.cloth(CLOTH, 1, 5, 0.5), grow=0.72)
    pauldrons(m, plates, 1.16, 3, rim=gold)
    bracers(m, S.over(gold, (S.every(S.band(14.4, 15.6), 3, 1), S.MADDER[3])), 16.8, 13.5, 0.5)
    greaves(m, gold, rim=S.BRASS[2])
    cape(m, S.over(S.cloth(CHALK, 1, 4, 0.6), (S.band(1.8, 3.6), HEM)), 5.0, 2.0, S.cloth(CLOTH, 0.8, 4, 0.44))
    shoulders(m, S.cloth(CHALK, 1, 4, 0.62), 0.2, 22.2)
    return hands(m, SKIN, 0, gold)


def golden_mask(m, young=False):
    """Nobody has ever seen the face of an immortal: eyes of black glass under long brows, and rays of the sun above them."""
    gold = S.metal(S.BRASS, 4, 0.6)
    coif(m, S.mail(S.BRASS, 5, 0.42))
    lips = S.stamp((".xx.", "xxxx"), -1.0, 25.5, letter="x") if young else S.stamp((".xxxxxx.", "xxxxxxxx"), -2.0, 25.5, letter="x")
    mask = S.over(gold, (S.stamp(("xxxxxx",), 0.5, 28.5, mirror=True, letter="x"), S.BRASS[2]), (S.stamp(("xxxx", "xxxx"), 1.0, 28.0, mirror=True, letter="x"), np.array([14, 9, 7.0])), (S.stamp(("x",), 1.5, 28.0, mirror=True, letter="x"), np.array([232, 226, 206.0])),
                  (S.stamp((".xxxxx", "xxx..."), 0.5, 30.0, mirror=True, letter="x"), S.BRASS[2]), (lips, S.BRASS[2]), (S.stamp(("xxxx",), 1.0, 27.0, mirror=True, letter="x"), S.BRASS[6]),
                  (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 24.75) & (np.floor(p[..., 0] / s.fine).astype(int) % 2 == 0) & (not young), S.BRASS[2]))
    shell(m, mask)
    hat(m, [(4.7, 4.7, 30, 33), (3.5, 3.5, 33, 34.25), (2, 2, 34.25, 35.25), (0.75, 0.75, 35.25, 37)],
        S.over(gold, (lambda p, s: (p[..., 1] > 31.4) & (np.floor(flat_around(p, s) + 0.5).astype(int) % 2 == 0), S.metal(S.BRASS, 4, 0.46)), (S.every(S.band(30.5, 31.0), 3), S.MADDER[3])))
    for x, high in ((-4, 34.5), (-2, 36.5), (0, 38.5), (2, 36.5), (4, 34.5)):
        m.box((x - 0.75, 31.25, 4.4), (x + 0.75, high - 1, 5.2), gold, "head").box((x - 0.4, high - 1, 4.5), (x + 0.4, high, 5.1), gold, "head", small=True)
    return plume(m, S.hair(PRIDE, 5, 0.6, 40), 3.0, 8.0, 1.0, (0, 34, -2))


def young_mask(m):
    return golden_mask(m, True)


def sarith_archer(m):
    desert_boots(m)
    shirt(m, DESERT, puff=0.5)
    robe(m, DESERT, HEM, sleeves=False, low=4.0, flare=0.7, band=1.0)
    m.trunk(22.8, 12.4, S.over(hide(5, 0.5), (S.ahead(-0.75, 0.75, 12, 23), DESERT), (S.every(S.band(12.4, 13.0), 2), S.BRASS[5])), 0.52, caps=(True, True))
    bracers(m, S.over(hide(3, 0.5), (S.every(S.band(13, 17), 3, 1, "up"), S.BRASS[4])), 16.8, 13.5, 0.44)
    sash(m, S.cloth(CLOTH, 1, 5, 0.48))
    knife(m, -4.7, 3)
    collar(m, DESERT, 0.7, 22.6)
    gloves(m)
    return quiver(m)


def veiled_turban(m):
    wound = S.cloth(PRIDE, 1.5, 9, 0.56)
    veil(m, DESERT)
    drape(m, wound)
    return turban(m, wound, 0.9, jewel=(60, 150, 160))


def sarith_sunbow(m):
    """The sun's own archers: brocade and scales of brass."""
    sun, brass, scale = dyed(SUN, 5, 0.5), S.metal(S.BRASS, 5, 0.5), fish(S.BRASS, 5, 0.52)
    brocade = S.over(sun, (lambda p, s: ((np.floor(p[..., 1] / s.fine).astype(int) + np.floor(flat_around(p, s) / s.fine).astype(int)) % 8 == 0) & (np.floor(p[..., 1] / s.fine).astype(int) % 4 < 2), S.MADDER[3]), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) % 8 == 4) & (np.floor(flat_around(p, s) / s.fine).astype(int) % 8 == 4), SAND[6]))
    desert_boots(m)
    shirt(m, DESERT, puff=0.5)
    robe(m, brocade, HEM, sleeves=False, low=3.6, flare=0.75, band=1.2)
    m.trunk(22.9, 12.4, scale, 0.54, caps=(True, True))
    m.mirrored(lambda: m.arm(22.9, 18.4, scale, 0.46, caps=(True, True)))
    sash(m, S.cloth(CLOTH, 1, 5, 0.5))
    knife(m, -4.8, 3)
    bracers(m, S.over(brass, (S.band(13.5, 14.1), S.MADDER[3]), (S.band(16.1, 16.8), S.MADDER[3])), 16.8, 13.5, 0.46)
    cape(m, S.over(S.cloth(SAND, 1, 4, 0.6), (S.band(6.0, 7.2), HEM)), 4.4, 6.0, S.cloth(CLOTH, 0.8, 4, 0.44))
    collar(m, brocade, 0.75, 22.4)
    gloves(m)
    return quiver(m)


def sun_turban(m, veiled=True):
    """Wound around the point of a helmet, with an egret's feather."""
    if veiled:
        veil(m, S.cloth(SAND, 1.2, 9, 0.62))
    hat(m, [(3.5, 3.5, 32.5, 35), (2, 2, 35, 36), (1, 1, 36, 37), (0.4, 0.4, 37, 39)], S.metal(S.BRASS, 5, 0.5))
    drape(m, S.cloth(PRIDE, 1.5, 9, 0.5))
    turban(m, S.cloth(PRIDE, 1.5, 9, 0.54), 0.55, jewel=(190, 40, 50))
    egret = S.over(S.even(CHALK, 0.72), (S.band(37, 40), SUN[4]))
    return m.box((-0.75, 32, 5.6), (0.75, 36, 5.9), egret, "head").box((-0.5, 36, 5.3), (0.5, 38, 5.6), egret, "head")


def open_sun_turban(m):
    return sun_turban(m, False)


# ---- Druhmar: green plaid, bronze and woad

CHECK = plaid(CLOTH, S.FOREST, S.OCHRE, 5, 0.5)


def woad(kind):
    """Painted before every fight, never twice the same."""
    return [[(S.stamp(("xxxxx", ".....", "xxxx.", ".....", "xxx.."), 1.0, 26.5, mirror=True, letter="x"), INK), (S.ahead(-0.5, 0.5, 29, 32), INK)],
            # One half of the face; the eye looks out of it.
            [(lambda p, s: (s.n[2] > 0.5) & (p[..., 0] > 0) & ((p[..., 1] < 27) | (p[..., 1] > 28.5) | (p[..., 0] < 1) | (p[..., 0] > 3)) & ((p[..., 1] > 25.5) | (p[..., 0] > 1)), INK)],
            # A band across the eyes, its lower edge run.
            [(lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 29) & ((p[..., 1] > 28.5) | (p[..., 1] < 27) | (np.abs(p[..., 0]) < 1) | (np.abs(p[..., 0]) > 3)) & (p[..., 1] > 26.5 - 1.5 * (np.floor(np.abs(p[..., 0]) / s.fine).astype(int) % 3 == 2)), INK)],
            [(S.stamp(("x..x", "x..x", "x..x", "x..x", "x..."), 1.0, 27.0, mirror=True, letter="x"), INK), (S.ahead(-1, 1, 29.5, 30), INK)]][kind % 4]


def inked(seed=11, skin=None):
    """Rings and spirals of woad up the arms."""
    return S.over(S.flesh(SKIN if skin is None else skin, seed), (lambda p, s: (p[..., 1] > 15) & (np.abs((p[..., 1] * 0.8 + 0.7 * np.sin(p[..., 2] * 2.0 + p[..., 0])) % 2.2 - 1.1) < 0.25), INK))


def druhmar_clansman(m):
    """Bare arms, a length of the clan's cloth, and no fear worth mentioning."""
    hose(m)
    m.trunk(23.7, 11.5, S.cloth(S.LINEN, 1, 3, 0.5), 0.12)
    m.mirrored(lambda: m.arm(22.9, 12.9, inked(), 0.0))
    laced(m, 5, 0.44, 0.36)
    m.skirt(12.6, 6.2, CHECK, 0.42, 0.8)
    m.mirrored(lambda: m.arm(20.2, 19.3, BRONZED, 0.22, caps=(True, True)))
    strap(m, CHECK, True, 0.55, 1.35)
    fly(m, CHECK, 2.5, 1.5, 7, 0.75)
    m.box((-3.75, 21.5, m.front(0.5)), (-2.25, 23, m.front(1.1)), BRIGHT_BRONZE, "chest", small=True)
    belt(m, LEATHER, BRONZE, 12.2, 1.2, 0.6, 1)
    knife(m, -4.6, 3)
    bracers(m, S.over(hide(), LACES), 15.8, 13.4, 0.4)
    boots(m, LEATHER, 4.6, PELT, 5, straps=2)
    torc(m, BRONZED)
    return hands(m, SKIN, 0)


def druhmar_warrior(m):
    hose(m)
    shirt(m, CHECK, puff=0.3)
    m.mirrored(lambda: m.arm(17.6, 12.9, inked(), 0.1))
    m.skirt(12.6, 5.6, CHECK, 0.42, 0.85)
    studs = S.over(hide(5), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) % 4 == 0) & (np.floor(flat_around(p, s) / s.fine).astype(int) % 4 == 0), BRIGHT_BRONZE))
    m.trunk(22.9, 12.2, studs, 0.5, caps=(True, True))
    m.skirt(12.4, 9.0, studs, 0.62, 0.7)
    pauldrons(m, BRONZED, 1.0, 2, rim=BRIGHT_BRONZE)
    belt(m, LEATHER, BRONZE, 12.0, 1.3, 0.76, 2)
    knife(m, -4.8, 3)
    bracers(m, S.over(BRONZED, (S.band(13.5, 14.1), BRIGHT_BRONZE), (S.band(15.7, 16.4), BRIGHT_BRONZE)), 16.4, 13.4, 0.42)
    boots(m, LEATHER, 5.0, PELT, 5, straps=2)
    fly(m, CHECK, -2.25, 1.75, 6, 1.0)
    torc(m, BRONZED)
    return hands(m, SKIN, 0)


def heron_helm(m):
    """A bronze cap with three rows of feathers on either side, each reaching further back."""
    helmet(m, BRONZED, nasal=False, rim=BRIGHT_BRONZE)
    white = S.over(S.even(S.LINEN, 0.7), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(p[..., 2] / s.fine + 1e-3).astype(int) % 4 == 0), S.LINEN[3]), (lambda p, s: p[..., 2] < -4.5, S.LINEN[2]))
    for i, (y, a, b) in enumerate(((30.5, -2, 2), (32.5, -4, 1), (34.5, -6, -1))):
        m.mirrored(lambda i=i, y=y, a=a, b=b: m.box((-5.4 - 0.25 * i, y, a), (-4.75 - 0.25 * i, y + 2.25, b), white, "head"))
    return m


def bronze_helm(m):
    """A bronze cap with a horse's tail."""
    helmet(m, BRONZED, nasal=True, rim=BRIGHT_BRONZE, cheeks=True)
    return plume(m, S.hair(PRIDE, 5, 0.5, 40), 2.5, 7, 1, (0, 33.75, -1))


def druhmar_grovewarden(m):
    """They go under antlers, and the wood goes with them."""
    scale = fish(BRONZE, 5, 0.5)
    hose(m)
    shirt(m, CHECK, puff=0.3)
    m.skirt(12.6, 4.4, CHECK, 0.42, 0.9)
    m.trunk(23.0, 12.0, scale, 0.52, caps=(True, True))
    m.skirt(12.4, 7.6, scale, 0.64, 0.75, keep=slit)
    belt(m, LEATHER, BRONZE, 12.0, 1.4, 0.8, 1)
    pauldrons(m, BRONZED, 1.14, 3, rim=BRIGHT_BRONZE)
    ringed = S.over(BRONZED, (lambda p, s: np.floor(p[..., 1] / s.fine + 1e-3).astype(int) % 4 == 0, S.tone(BRONZE, np.array(0.24))), (lambda p, s: np.floor(p[..., 1] / s.fine + 1e-3).astype(int) % 4 == 1, BRIGHT_BRONZE))
    bracers(m, ringed, 16.8, 13.4, 0.5)
    greaves(m, ringed, rim=BRIGHT_BRONZE)
    boots(m, LEATHER, 4.6, PELT, 5)
    cape(m, S.over(CHECK, (S.band(2.6, 3.8), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 5.1, 2.8, S.fur(S.BEAR, 4, 0.36))
    leaf_mantle(m, 5)
    torc(m, S.metal(S.BRASS, 5, 0.6), 1.1)
    return gloves(m)


def stag_helm(m):
    helmet(m, BRONZED, nasal=True, rim=BRIGHT_BRONZE, cheeks=True)
    return antlers(m, 1.0)


def fawn_helm(m):
    """The same with leaves around it, and the antlers of a younger beast."""
    helmet(m, BRONZED, nasal=False, rim=BRIGHT_BRONZE, cheeks=True)
    hat(m, [(5.1, 5.1, 30.5, 32)], foliage(3, 30.5))
    return antlers(m, 0.75, 1, (4.0, 32.5, 0.5))


def druhmar_forester(m):
    green = dyed(GROVE, 5, 0.46)
    hose(m)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.46, joints=(17,)), puff=0.3)
    tunic(m, patches(green, S.HIDE, 7, 0.93), 6.6, 0.34, 0.65, green, 15.0, split=True)
    laced(m)
    belt(m, LEATHER, BRONZE, 12.0, 1.0, 0.66, 2)
    knife(m, -4.5)
    bracers(m, S.over(hide(3, 0.48), LACES), 17.0, 13.5, 0.4)
    boots(m, LEATHER, 6.0, S.leather(S.DARKHIDE, 9, 0.5), 2, straps=3)
    gloves(m)
    cape(m, leaves(5), 4.4, 7.0)
    return quiver(m)


def forest_hood(m):
    return hood(m, leaves(5))


def wreath(m):
    """Oak leaves around the brow, the hood thrown back."""
    hood(m, leaves(5), up=False)
    return hat(m, [(4.8, 4.8, 29.5, 31)], foliage(3, 29.5))


def druhmar_greenbow(m):
    """A coat of leaves over scales of bronze."""
    hose(m)
    shirt(m, S.cloth(S.FOREST, 1, 3, 0.46, joints=(17,)), puff=0.3)
    tunic(m, S.over(dyed(GROVE, 5, 0.46), (S.band(6.0, 7.0), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 6.0, 0.36, 0.7, split=True)
    m.trunk(22.6, 12.4, fish(BRONZE, 5, 0.44), 0.5, caps=(True, True))
    belt(m, LEATHER, BRONZE, 12.0, 1.2, 0.72, 2)
    knife(m, -4.8)
    bracers(m, S.over(BRONZED, (S.band(13.5, 14.1), BRIGHT_BRONZE), (S.band(16.2, 16.9), BRIGHT_BRONZE)), 17.0, 13.5, 0.42)
    boots(m, LEATHER, 6.0, PELT, 2, straps=3)
    cape(m, leaves(5), 4.6, 4.6, S.cloth(S.HIDE, 0.8, 4, 0.36))
    leaf_mantle(m, 5)
    gloves(m)
    return quiver(m)


def stag_hood(m):
    """The brow of a young stag."""
    hood(m, foliage(6), mantle=False)
    return antlers(m, 0.62, 0, (3.5, 33.25, 1.5))


# ---- Celestine: purple and gold; the last who still march in step

LAVENDER = np.array([150, 90, 200.0])
TRIM = S.over(S.cloth(PURPLE, 0.4, 3, 0.5), (S.every(S.band(0, 40), 3), S.BRASS[5]))
BRAID = S.cloth(S.BRASS, 0.3, 3, 0.52)


def starred(p, s):
    return S._hash(np.floor(p[..., 0] / s.fine).astype(int), np.floor(p[..., 1] / s.fine).astype(int), np.floor(p[..., 2] / s.fine).astype(int), 9) > 0.985


def sandals(m):
    """Bare legs, laced to below the knee."""
    m.trunk(13.2, 12.0, S.cloth(S.WINE, 0.8, 4, 0.4), 0.12, caps=(False, True))
    m.mirrored(lambda: m.leg(12.2, 1.5, S.flesh(SKIN, 3), 0.0))
    laces = S.cut(hide(3, 0.5), lambda p, s: ((p[..., 1] + 0.5 * np.abs(p[..., 0] + 2.05)) % 1.5) >= 0.6)
    m.mirrored(lambda: m.leg(6.2, 1.7, laces, 0.14))
    return boots(m, LEATHER, 1.6, seed=3)


def bare_arms(m, sleeve, wrist=17.5):
    m.trunk(24, 11.5, sleeve, 0.0)
    m.mirrored(lambda: m.arm(24, wrist, sleeve, 0.24, caps=(True, True)))
    return m.mirrored(lambda: m.arm(18.4, 12.9, S.flesh(SKIN, 5), 0.0))


def celestine_auxiliary(m):
    chalk = dyed(CHALK, 5, 0.6)
    bare_arms(m, chalk)
    sandals(m)
    m.skirt(12.4, 6.4, S.over(chalk, (S.band(6.3, 7.4), TRIM)), 0.36, 0.8)
    m.trunk(23.4, 12.0, S.quilt(CHALK, 5, 0.56), 0.42)
    m.trunk(20.4, 13.4, S.over(hide(5), (S.every(S.every(S.band(13, 20), 3), 3, 1, "up"), S.BRASS[5])), 0.62, caps=(True, True))
    shoulder_straps(m, hide(4, 0.5), 2, 3.25, 19.5, 0.62)
    belt(m, LEATHER, S.BRASS, 12.2, 1.1, 0.72, 1)
    m.trunk(24, 22.75, dyed(PURPLE, 5, 0.5), 0.9, caps=(True, True))
    bracers(m, hide(3, 0.48), 16.0, 13.4, 0.3)
    return hands(m, SKIN, 0)


def marching_helm(m):
    helmet(m, STEEL, nasal=False, rim=BRONZED)
    cheek_plates(m, STEEL, BRONZED)
    return neck_guard(m, STEEL)


def celestine_legionary(m):
    """Hoops of steel over purple."""
    purple = dyed(PURPLE, 5, 0.5)
    bare_arms(m, purple, 17.0)
    sandals(m)
    m.skirt(12.4, 5.6, S.over(purple, (S.band(5.5, 6.6), BRAID)), 0.36, 0.8)
    straps_below(m, strips(LEATHER, S.BRASS[6], 5), 7.6, 0.5)
    bands(m, STEEL, 22.0, 13.0, 6, 0.4, S.BRASS[5])
    shoulder_straps(m, S.over(STEEL, (S.band(20, 20.5), S.BRASS[5])), 1.75, 3.75, 20, 0.6, 0.45)
    pauldrons(m, STEEL, 1.02, 3, rim=BRIGHT_STEEL)
    belt(m, LEATHER, S.BRASS, 12.0, 1.2, 0.76, 0)
    knife(m, -4.7, 3)
    bracers(m, hide(3, 0.48), 16.0, 13.4, 0.32)
    greaves(m, BRONZED, rim=BRIGHT_BRONZE)
    m.trunk(24, 23.0, S.cloth(CLOTH, 0.8, 3, 0.48), 0.9, caps=(True, True))
    return hands(m, SKIN, 0)


def bronze_galea(m):
    gold = S.metal(S.BRASS, 4, 0.6)
    helmet(m, BRONZED, nasal=False, rim=gold)
    cheek_plates(m, BRONZED, gold)
    return neck_guard(m, BRONZED)


def crested_galea(m):
    bronze_galea(m)
    return crest(m, S.hair(PRIDE, 5, 0.52, 40), S.metal(S.BRASS, 4, 0.5))


def plumed_galea(m):
    bronze_galea(m)
    return plume(m, S.hair(PRIDE, 5, 0.52, 40), 3.0, 6.5, 1, (0, 33.75, -1))


def celestine_praetorian(m):
    """A stronger man's chest in gold."""
    purple, gold = dyed(PURPLE, 5, 0.5), S.metal(S.BRASS, 5, 0.56)
    violet = S.metal(PURPLE, 3, 0.5)
    bare_arms(m, purple, 17.0)
    sandals(m)
    m.skirt(12.4, 5.0, S.over(purple, (S.band(4.9, 6.2), BRAID)), 0.36, 0.85)
    straps_below(m, strips(CLOTH, S.BRASS[5], 5), 7.2, 0.52)
    muscle = S.over(gold, (S.stamp(("xxxxx....", "x...xxxxx"), 0.0, 19.2, mirror=True, letter="x"), S.BRASS[2]), (S.ahead(-0.25, 0.25, 13.6, 19.0), S.BRASS[2]), (S.ahead(-2.0, 2.0, 16.9, 17.4), S.BRASS[2]), (S.ahead(-1.9, 1.9, 15.2, 15.7), S.BRASS[2]),
                    (S.stamp(("x..x..x", ".x.x.x.", "..xxx..", "xxx.xxx", "..xxx..", ".x.x.x.", "x..x..x"), -1.75, 22.5, letter="x"), np.array([90, 52, 128.0])))
    cuirass(m, muscle, S.metal(S.BRASS, 3, 0.74), 13.0, 0.0)
    belt(m, S.WINE, S.BRASS, 12.4, 1.0, 0.86, 0, tail=False)
    pauldrons(m, gold, 1.14, 3, rim=violet)
    bracers(m, S.over(gold, (S.band(13.5, 14.1), S.BRASS[6]), (S.band(15.9, 16.6), S.BRASS[6]), (S.band(14.7, 15.2), PURPLE[3])), 16.6, 13.4, 0.44)
    greaves(m, gold, rim=violet)
    cape(m, S.over(S.cloth(PURPLE, 1, 4, 0.52), (S.band(1.8, 3.4), THREAD), (starred, S.BRASS[5])), 5.2, 2.0, S.cloth(CLOTH, 0.8, 4, 0.5))
    m.mirrored(lambda: m.box((-3.75, 21.75, 2.5), (-2.25, 23.25, 3.7), S.over(gold, (S.band(22.25, 22.75), LAVENDER)), "chest", small=True))
    m.trunk(24, 23.0, purple, 0.9, caps=(True, True))
    return gloves(m)


def golden_galea(m, across=True):
    gold = S.metal(S.BRASS, 5, 0.56)
    helmet(m, gold, nasal=False, rim=S.metal(S.BRASS, 4, 0.72))
    cheek_plates(m, gold, S.metal(S.BRASS, 4, 0.74))
    neck_guard(m, gold)
    return crest(m, S.hair(PRIDE, 5, 0.54, 40), S.metal(S.BRASS, 4, 0.46), across=across, tall=3.0)


def high_galea(m):
    return golden_galea(m, False)


def celestine_sagittary(m):
    purple = dyed(PURPLE, 5, 0.5)
    hose(m)
    shirt(m, dyed(CHALK, 5, 0.6), puff=0.35)
    tunic(m, purple, 6.4, 0.36, 0.7, None, trim=TRIM)
    m.trunk(22.6, 12.4, S.over(hide(5), (S.band(12.3, 13.0), S.BRASS[4]), (S.band(21.9, 22.7), S.BRASS[4])), 0.5, caps=(True, True))
    straps_below(m, strips(LEATHER, S.BRASS[6], 5), 8.0, 0.56)
    boots(m, LEATHER, 5.6, S.leather(S.TANNED, 9, 0.5), 2, straps=3)
    belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.1, 0.78, 1)
    knife(m, -4.7, 3)
    bracers(m, S.over(hide(3, 0.48), (S.every(S.band(13, 17.4), 3, 1, "up"), S.BRASS[4])), 17.0, 13.5, 0.44)
    m.trunk(24, 22.75, purple, 0.9, caps=(True, True))
    m.box((-3, 18.5, m.front(0.5)), (-1.25, 23, m.front(1.0)), S.over(purple, (S.band(18.5, 19), S.BRASS[5])), "chest")
    gloves(m)
    return quiver(m)


def brow_band(m):
    return hat(m, [(4.75, 4.75, 29.5, 30.5)], S.over(BRONZED, (S.ahead(-0.5, 0.5, 29.5, 30.5), LAVENDER)))


def bronze_cap(m):
    helmet(m, BRONZED, nasal=False, rim=S.metal(S.BRASS, 4, 0.6))
    return hat(m, [(0.75, 0.75, 33.75, 34.75)], S.metal(S.BRASS, 4, 0.6))


def celestine_starbow(m):
    """The night sky, and scales of gold over it."""
    night, scale, gold = dyed(S.NIGHT, 5, 0.5), fish(S.BRASS, 5, 0.52), S.metal(S.BRASS, 5, 0.56)
    hose(m)
    shirt(m, dyed(CHALK, 5, 0.6), puff=0.35)
    tunic(m, S.over(night, (starred, S.BRASS[6])), 5.4, 0.36, 0.8, None, trim=BRAID)
    m.trunk(22.8, 12.2, scale, 0.54, caps=(True, True))
    m.mirrored(lambda: m.arm(22.9, 18.8, scale, 0.46, caps=(True, True)))
    straps_below(m, strips(S.NIGHT, S.BRASS[6], 5), 7.6, 0.6)
    boots(m, LEATHER, 5.6, S.metal(S.BRASS, 9, 0.5), 2)
    cape(m, S.over(dyed(S.NIGHT, 6, 0.44), (starred, np.array([250, 240, 200.0])), (S.band(4.4, 5.6), BRAID)), 4.7, 4.5, S.cloth(CLOTH, 0.8, 4, 0.44))
    belt(m, LEATHER, S.BRASS, 12.0, 1.1, 0.78, 1)
    knife(m, -4.7, 3)
    bracers(m, S.over(gold, (S.band(15, 15.5), S.NIGHT[3])), 17.0, 13.5, 0.44)
    gloves(m)
    return quiver(m)


def star_helm(m):
    """A star of eight points over the brow."""
    gold = S.metal(S.BRASS, 5, 0.56)
    helmet(m, gold, nasal=False, rim=S.metal(S.STEEL, 3, 0.6))
    neck_guard(m, gold, 25.4, 1.2)
    star = S.stamp((".....x.....", ".....x.....", ".x...x...x.", "..x.xxx.x..", "...xxxxx...", "xxxxxxxxxxx", "...xxxxx...", "..x.xxx.x..", ".x...x...x.", ".....x.....", ".....x....."), -2.75, 35.5, letter="x")
    m.box((-2.75, 30, 4.8), (2.75, 35.5, 5.2), S.cut(S.metal(CHALK, 3, 0.7), lambda p, s: (abs(s.n[2]) < 0.5) | ~star(p, s)), "head")
    return plume(m, S.hair(PRIDE, 5, 0.6, 40), 2.4, 6.0, 0.9)


def cheeked_star_helm(m):
    star_helm(m)
    return cheek_plates(m, S.metal(S.BRASS, 5, 0.56), S.metal(S.STEEL, 3, 0.6))


# ---- Grael: black steel and rust red

RUST, DUSK = dyed(RUSTRED, 605, 0.48), dyed(JET, 605, 0.44)


def grael_marcher(m):
    """The march gives its people a coat, one plate and a direction."""
    quilt, plate = S.quilt(CLOTH, 5, 0.5), S.metal(S.IRON, 9, 0.44, rust=0.5, dents=1.3)
    hose(m)
    m.trunk(23.6, 11.8, S.over(quilt, (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.IRON[5])), 0.42)
    m.skirt(12.2, 6.0, quilt, 0.46, 0.75, keep=slit)
    m.mirrored(lambda: m.arm(22.9, 13.8, quilt, 0.36, caps=(True, True)))
    strap(m, S.over(RUST, (S.every(S.band(0, 40), 6, 1, "up"), RUSTRED[2])), True, 0.64, 1.1)
    m.box((-2.0, 17.5, m.front(0.6)), (2.0, 21.5, m.front(1.3)), S.over(plate, (S.stamp(("x......x", "........", "........", "........", "........", "........", "........", "x......x"), -2.0, 21.5, letter="x"), S.IRON[6])), "chest")
    pauldrons(m, plate, 1.06, 2, right=False)
    belt(m, LEATHER, S.IRON, 12.0, 1.2, 0.7, 1)
    knife(m, -4.7, 3)
    boots(m, LEATHER, 5.0, PELT, 5, straps=2)
    m.trunk(24, 23.0, RUST, 0.95, caps=(True, True))
    return gloves(m, 0.46)


def winter_cap(m):
    """Fur outside, fur inside, and flaps over the ears."""
    hat(m, [(4.5, 4.5, 31.5, 34), (3, 3, 34, 35, 0, -0.5)], hide(5))
    hat(m, [(5.2, 5.2, 30, 32)], PELT)
    return m.mirrored(lambda: m.box((-5.1, 25.5, -2), (-4.1, 30.25, 1.5), S.cut(PELT, m.bitten({side: 25.5 for side in range(8)}, 1.0, 3)), "head"))


def rusted_kettle(m):
    return kettle_hat(m, S.metal(S.IRON, 5, 0.42, rust=0.5, dents=1.2))


def rust_hood(m):
    return hood(m, RUST)


def grael_reaver(m):
    coat = S.over(RUST, (S.ahead(-0.5, 0.5, 4, 23), JET[2]), (S.band(5.0, 6.0), DUSK))
    hose(m)
    rings = mail(m, JET, 5, 6.0, 13.6, 0.52)
    m.trunk(23.3, 11.8, coat, 0.46)
    m.skirt(12.2, 5.0, coat, 0.5, 0.8, keep=slit, inside=DUSK)
    cuirass(m, BLACK, EDGE, 15.6)
    belt(m, LEATHER, S.IRON, 12.2, 1.2, 0.74, 1)
    belt(m, LEATHER, S.IRON, 10.9, 0.9, 0.9, 0, 4, tail=False)
    knife(m, -4.9, 3)
    pauldrons(m, BLACK, 1.06, 3, rim=EDGE)
    bracers(m, S.over(BLACK, (S.band(13.5, 14.1), EDGE), (S.band(15.7, 16.4), EDGE)), 16.4, 13.5, 0.48)
    greaves(m, BLACK, rim=EDGE)
    boots(m, LEATHER, 4.6, S.leather(S.HIDE, 3, 0.4), 5)
    m.trunk(24, 22.5, rings, 0.95, caps=(True, True))
    return gloves(m, 0.44)


def black_sallet(m):
    return sallet(m, BLACK, EDGE)


def black_kettle(m):
    coif(m, S.mail(JET, 5, 0.52), mantle=False)
    return kettle_hat(m, BLACK, EDGE)


def grael_blackguard(m):
    """Spikes on the shoulders, thorns at the elbows."""
    hose(m)
    rings = mail(m, JET, 5, 6.0, 13.6, 0.52)
    m.skirt(12.4, 4.2, S.over(RUST, (S.band(4.1, 5.4), DUSK)), 0.46, 0.85, keep=slit, inside=DUSK)
    cuirass(m, S.over(BLACK, (S.stamp((".x...x.", "xx...xx", "xxx.xxx", ".xxxxx.", "..xxx..", "...x..."), -1.75, 20.8, letter="x"), RUSTRED[4])), EDGE, 13.2, 0.8)
    tassets(m, BLACK, rim=EDGE)
    belt(m, LEATHER, S.IRON, 12.2, 1.3, 0.86, 0)
    pauldrons(m, BLACK, 1.26, 3, rim=EDGE)
    m.mirrored(lambda: [m.box((-6.25 - 1.25 * i, 25.25, 0.25 - 1.25 * i), (-5.5 - 1.25 * i, 27.5 - 0.5 * i, 1 - 1.25 * i), EDGE, "arm_r", small=i == 1) for i in range(3)])
    m.mirrored(lambda: m.arm(20.4, 17.8, BLACK, 0.46, caps=(True, True)))
    m.mirrored(lambda: m.box((-6.5, 16.5, -3.75), (-5.5, 17.5, -2.25), EDGE, [("arm_r", 0.5), ("forearm_r", 0.5)], small=True))
    bracers(m, S.over(BLACK, (S.band(13.5, 14.1), EDGE), (S.band(16.0, 16.7), EDGE)), 16.7, 13.5, 0.54)
    m.mirrored(lambda: m.leg(10.6, 7.0, BLACK, 0.42, caps=(True, True)))
    greaves(m, BLACK, rim=EDGE)
    boots(m, S.DARKHIDE, 4, seed=5, metal=BLACK)
    cape(m, S.over(S.cloth(CLOTH, 1.1, 4, 0.46), (S.band(1.8, 3.2), EDGE)), 5.2, 2.0, S.cloth(S.SOOT, 0.8, 4, 0.34))
    mantle(m, S.fur(S.BLACK_HAIR, 4, 0.5), 0.3, 22.4)
    m.trunk(24, 22.5, rings, 1.05, caps=(True, True))
    return hands(m, SKIN, 0, BLACK)


def closed_sallet(m, rim=None):
    """Nothing shows but the slit, and that is only darkness too."""
    sallet(m, BLACK, rim or EDGE, visor=BLACK)
    return plume(m, S.hair(PRIDE, 5, 0.52, 40), 3.5, 8, 1, (0, 34.25, -1))


def brazen_sallet(m):
    return closed_sallet(m, S.metal(S.BRASS, 3, 0.44, rust=0.3))


def long_coat(m, coat, lining, button):
    """Long coats and very little talk."""
    hose(m)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.4, joints=(17,)), puff=0.2)
    coat = S.over(coat, (S.ahead(-0.5, 0.5, 2, 23), JET[1]), (S.every(S.ahead(-1.25, 1.25, 12.5, 22.4), 4, axis="up"), button))
    m.trunk(23.4, 11.8, coat, 0.42)
    m.skirt(12.2, 3.2, S.over(coat, (S.band(3.1, 4.0), lining)), 0.46, 1.0, keep=slit, inside=lining)
    m.mirrored(lambda: m.arm(22.9, 14.0, S.over(coat, (S.band(13.9, 15.2), lining)), 0.4, caps=(True, True)))
    belt(m, LEATHER, S.IRON, 12.0, 1.2, 0.64, 2)
    knife(m, -4.7, 3)
    boots(m, LEATHER, 6.0, S.leather(S.HIDE, 9, 0.44), 2, straps=2)
    bracers(m, S.over(hide(), (S.every(S.band(13, 17), 3, 1, "up"), S.IRON[5])), 15.8, 13.5, 0.5)
    gloves(m, 0.46)
    return quiver(m)


def tied_scarf(m, wool):
    m.trunk(24, 22.75, wool, 1.0, caps=(True, True))
    return m.box((-2.75, 20, m.back(1.9)), (-1, 24.25, m.back(1.1)), wool, "chest").box((-2.5, 17, m.back(1.85)), (-1.25, 20, m.back(1.25)), wool, "tail_1")


def grael_jaeger(m):
    long_coat(m, RUST, DUSK, S.IRON[5])
    strap(m, S.over(hide(3, 0.5), (S.every(S.band(0, 40), 5, 2, "up"), S.BRASS[3])), True, 0.6, 0.8)
    return tied_scarf(m, S.cloth(CLOTH, 1.3, 9, 0.46))


def grael_marksman(m):
    long_coat(m, DUSK, RUST, S.BRASS[5])
    cuirass(m, BLACK, EDGE, 14.6)
    pauldrons(m, BLACK, 0.98, 3, right=False, rim=EDGE)
    cape(m, S.over(RUST, (S.band(5.0, 6.0), DUSK)), 4.5, 5.0, S.cloth(CLOTH, 0.8, 4, 0.36))
    return tied_scarf(m, S.cloth(RUSTRED, 1.3, 9, 0.46))


def hunters_hat(m, side=-1):
    """Wide, turned up on one side, a feather on the other."""
    felt_hat(m, S.cloth(LEATHER, 0.6, 5, 0.42), S.cloth(RUSTRED, 0.5, 3, 0.52), side, 6.5)
    return feather(m, S.over(S.even(PRIDE, 0.6), (S.blots(0.4, 0.8, 4), S.WOLF[1])), -side, 0.0, 37)


def other_hunters_hat(m):
    return hunters_hat(m, 1)


def marksmans_hat(m, side=-1):
    """Black, with two feathers, and a scarf over mouth and nose."""
    veil(m, S.cloth(RUSTRED, 1.3, 9, 0.46))
    felt_hat(m, S.cloth(JET, 0.6, 5, 0.42), S.cloth(RUSTRED, 0.5, 3, 0.52), side, 7.0)
    feather(m, S.over(S.even(PRIDE, 0.6), (lambda p, s: p[..., 2] < -4.4, JET[2])), -side, 0.0, 38)
    return feather(m, S.even(JET, 0.5), -side, 1.5, 36, small=True)


def other_marksmans_hat(m):
    return marksmans_hat(m, 1)


# ---- companions

def brannoc(look, detail=1):
    """A very large man with shavings in his beard."""
    m = Body(detail, **dict(BROAD, shoulders=1.18, chest=1.18, waist=1.14, arms=1.32, legs=1.16, depth=1.12, jaw=1.1))
    hue, skin = S.RED_HAIR, S.SKIN
    check = plaid(GROVE, S.FOREST, S.OCHRE, 700, 0.5)
    bear, bronze = S.fur(S.BEAR, 4, 0.5), S.metal(BRONZE, 5, 0.54)
    trousers(m, patches(S.cloth(S.HIDE, 1.1, 8, 0.44, joints=(6,)), S.WOOL, 5, 0.9), grow=0.2)
    m.trunk(23.7, 11.5, check, 0.24)
    m.mirrored(lambda: m.arm(22.9, 12.9, inked(11, skin), 0.0))
    m.mirrored(lambda: m.arm(22.9, 18.8, check, 0.34, caps=(True, True)))
    m.mirrored(lambda: m.arm(19.2, 18.3, S.cloth(S.OCHRE, 0.4, 6, 0.6), 0.46, caps=(True, True)))
    m.skirt(12.4, 6.4, check, 0.4, 0.75)
    # The apron of a carver, burnt with the marks of everything he has made.
    hide = S.over(S.leather(S.HIDE, 6, 0.46), (S.every(S.band(20.1, 20.6), 2), S.TANNED[4]), (S.stamp(("x.x", ".x.", "x.x"), 1.0, 18.5, letter="x"), S.DARKHIDE[1]), (S.stamp(("x..", "xx.", "x.x"), -2.5, 9.5, letter="x"), S.DARKHIDE[1]), (S.stamp((".x.", "x.x", "x.x"), 1.5, 8.0, letter="x"), S.DARKHIDE[1]))
    front = lambda k, s: s in (FRONT, FRONT_L, FRONT_R)  # noqa: E731
    m.skirt(12.8, 4.6, hide, 0.78, 0.6, keep=front)
    m.trunk(20.8, 12.4, hide, 0.6, keep=lambda k, s: s == FRONT)
    shoulder_straps(m, S.leather(S.HIDE, 6, 0.4), 2, 3, 20, 0.6)
    belt(m, S.DARKHIDE, BRONZE, 12.2, 1.4, 0.9, 1, 3)
    # A roll of chisels, a knife, and an otter that is nearly finished.
    f = m.front(0.95)
    for i, x in enumerate((-3.75, -3.0, -2.25)):
        m.box((x - 0.25, 13.5, f), (x + 0.25, 15.25, f + 0.5), S.wood([S.OAK, S.STRAW, S.OAK][i], i, 0.56), "torso", small=True)
        m.box((x - 0.15, 10.5, f + 0.1), (x + 0.15, 12.25, f + 0.4), S.metal(S.STEEL, i, 0.56), "torso", small=True)
    otter = S.wood(S.STRAW, 4, 0.5)
    m.box((2.25, 10, f), (3.75, 11.25, f + 1.1), S.over(otter, (S.stamp(("x.x",), 2.25, 11, letter="x"), S.DARKHIDE[1])), "hips").box((2.5, 8, f), (3.5, 10, f + 0.75), otter, "hips").box((2.75, 7, f), (3.25, 8, f + 0.4), otter, "hips", small=True)
    knife(m, -5.2, 2)
    mantle(m, bear, 0.75, 21, 3)
    fly(m, S.torn(bear, 12, 2.5, 5), 0, 3.5, 9.5, 1.2)
    bracers(m, S.over(S.leather(S.HIDE, 6, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[1])), 16.2, 13.4, 0.42)
    m.mirrored(lambda: m.arm(17.6, 16.8, bronze, 0.22, caps=(True, True)))
    boots(m, S.HIDE, 5.2, bear, 3, straps=2, grow=0.36)
    torc(m, bronze)
    hands(m, skin, 3)
    face(m, skin, GREEN, hue, 701, smile=True, freckles=True)
    beard(m, hue, 702, 4.0, 1.2, forked=True, braided=True)
    long_hair(m, hue, 703, 20.6, tied=True, part=-1)
    braids(m, hue, 6, 18.5, ring=bronze)
    shaving = S.wood(S.STRAW, 5, 0.7)
    for x, y in ((-1.25, 23.25), (0.75, 22.0)):
        m.box((x, y, 4.6), (x + 0.75, y + 0.5, 5.25), shaving, "head", small=True)
    return m


def esmeray(look, detail=1):
    """Gold thread, travel dust, and a map case where another would carry a second quiver."""
    m = Body(detail, **WARRIOR)
    skin, hue = S.DEEP, S.BLACK_HAIR
    linen, silk = S.cloth(SAND, 1.1, 720, 0.6, joints=(17,)), dyed(SUN, 721, 0.5)
    pattern = S.over(silk, (lambda p, s: ((np.floor(p[..., 1] / s.fine).astype(int) + np.floor(flat_around(p, s) / s.fine).astype(int)) % 7 == 0) & (np.floor(p[..., 1] / s.fine).astype(int) % 3 == 0), S.MADDER[3]))
    night = dyed(S.NIGHT, 722, 0.52)
    hem = S.over(S.cloth(S.BRASS, 0.4, 3, 0.54), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor(np.abs(flat_around(p, s)) / s.fine).astype(int)) % 3 == 0, S.NIGHT[2]))
    pants = S.cloth(SAND, 1.3, 8, 0.52, joints=(6,))
    m.trunk(13.2, 10.0, pants, 0.26, caps=(False, True))
    m.mirrored(lambda: m.leg(12.2, 4.4, pants, lambda y: 0.3 + 0.42 * np.exp(-((y - 6.6) / 1.7) ** 2), caps=(False, True)))
    shirt(m, linen, puff=0.5, grow=0.16)
    m.trunk(22.8, 12.0, pattern, 0.34, caps=(True, True))
    # A riding coat, open in front.
    coat = S.over(night, (S.band(4.2, 5.4), hem), (S.band(22.4, 23.6), hem))
    open_ = lambda k, s: s != FRONT  # noqa: E731
    m.trunk(23.6, 11.8, coat, 0.48, keep=open_)
    m.skirt(12.2, 4.3, coat, 0.52, 1.0, keep=open_, inside=S.cloth(S.WINE, 0.8, 4, 0.44))
    m.mirrored(lambda: m.strip(-2.4, 0.5, 23.5, 4.3, hem, 0.55))
    m.mirrored(lambda: m.arm(22.9, 17.4, S.over(night, (S.band(17.3, 18.4), hem)), 0.4, caps=(True, True)))
    sash(m, S.cloth(S.MADDER, 1.1, 5, 0.5), grow=0.56)
    belt(m, S.HIDE, S.BRASS, 11.4, 0.8, 0.84, 2, 1, tail=False)
    bracers(m, S.over(S.leather(S.TANNED, 3, 0.48), (S.every(S.band(13, 17), 3, 1, "up"), S.BRASS[5])), 16.6, 13.5, 0.44)
    boots(m, S.TANNED, 5.4, S.leather(S.HIDE, 3, 0.48), 5, straps=2)
    quiver(m, 1)
    # The map case, capped with brass, and one sheet that never fits.
    tube = S.over(S.leather(S.DARKHIDE, 7, 0.5), (S.every(S.band(0, 40), 9, 2, "up"), S.BRASS[5]))
    z = m.back(2.6)
    pivot, lean = (0.5, 17.5, z), (0, 0, -34)
    m.box((-0.75, 12, z - 1), (1.75, 24, z + 1), tube, "chest", lean, pivot).box((-1, 23.25, z - 1.25), (2, 24.5, z + 1.25), GOLD, "chest", lean, pivot)
    m.box((-0.25, 24.5, z - 0.6), (1.25, 26.5, z + 0.6), S.over(S.even(S.BONE, 0.72), (S.blots(0.3, 0.7, 5), S.BONE[3])), "chest", lean, pivot, small=True)
    # A compass on a chain, and brass dividers in the belt.
    f = m.front(0.8)
    beads(m, [(-1.75, 23.5, f), (-1.0, 21, f), (0, 19.25, f), (1.0, 21, f), (1.75, 23.5, f)], GOLD, size=0.25)
    m.box((-1, 17.5, f - 0.2), (1, 19.5, f + 0.5), S.over(GOLD, (S.ahead(-0.5, 0.5, 18.0, 19.0), CHALK[5]), (S.stamp(("x.", ".x"), -0.5, 19.0, letter="x"), S.MADDER[3])), "chest")
    m.mirrored(lambda: m.box((-3.75, 8.5, f), (-3.25, 12.5, f + 0.3), GOLD, "hips", small=True))
    hands(m, skin, 5, S.leather(S.TANNED, 4, 0.46))
    face(m, skin, (176, 122, 48), hue, 731, woman=True, lips=np.array([140, 62, 58.0]), warpaint=[(S.stamp(("x",), -0.25, 30.0, letter="x"), S.BRASS[5])])
    long_hair(m, hue, 732, braid=True, fringe=False)
    # A scarf over the crown of the head, thrown across one shoulder.
    scarf = S.over(S.cloth(SUN, 1.2, 9, 0.52), (lambda p, s: (abs(s.n[1]) < 0.5) & (np.floor(p[..., 1] / s.fine).astype(int) % 5 == 0), S.MADDER[3]))
    m.crown(33.1, {FRONT: 31.9, FRONT_L: 31.2, FRONT_R: 31.2, LEFT: 28.4, RIGHT: 28.4, BACK_L: 24.4, BACK_R: 24.4, BACK: 24.2}, scarf, 0.75)
    m.trunk(24.8, 22.6, scarf, lambda y: 0.75 + 0.35 * (24.8 - y), caps=(True, True), extra=(23.8,))
    m.box((1.5, 16, m.front(0.7)), (3.75, 23.5, m.front(1.3)), scarf, "chest").box((1.5, 23, m.back(1.4)), (3.75, 24.5, m.front(1.3)), scarf, "chest")
    m.box((-0.5, 30, 4.7), (0.5, 31.5, 5.1), S.over(GOLD, (S.ahead(-0.25, 0.25, 30.25, 30.75), S.MADDER[4])), "head", small=True)
    m.mirrored(lambda: m.box((-4.9, 24.75, -0.75), (-4.4, 26.25, 0.25), GOLD, "head", small=True))
    return m


def evander(look, detail=1):
    """Vestments with the gold picked out of them, and a bandage always within reach."""
    m = Body(detail, **MAN)
    skin, hue = S.TAN, S.BROWN_HAIR
    # Where the order's trim was, the cloth is a little less faded.
    ghost = S.cloth(CHALK, 0.9, 740, 0.66)
    chalk = S.cloth(CHALK, 1.1, 740, 0.52, joints=(17,))
    picked = S.over(chalk, (S.band(3.4, 4.8), ghost), (S.every(S.band(3.9, 4.4), 3), CHALK[2]), (S.ahead(-9, -1.6, 0, 23), chalk))
    under = S.cloth(PURPLE, 1, 741, 0.44, joints=(6, 17))
    trousers(m, under)
    shirt(m, under, puff=0.2)
    m.skirt(12.3, 2.4, under, 0.32, 0.6)
    m.trunk(23.6, 11.8, picked, 0.42)
    m.skirt(12.3, 3.5, picked, 0.46, 0.72, keep=lambda k, s: s != FRONT or k < 1, inside=S.cloth(PURPLE, 0.8, 3, 0.36))
    m.mirrored(lambda: m.arm(22.9, 15.6, S.over(chalk, (S.band(15.5, 16.6), ghost)), lambda y: 0.36 + 0.14 * max(0, 18 - y), caps=(True, True)))
    stole(m, S.over(S.cloth(PURPLE, 0.8, 5, 0.5), (S.stamp((".x.", "xxx", ".x."), 0.75, 9.0, mirror=True, letter="x"), PURPLE[5])), 6.4, 1.0, 0.6)
    # One shoulder still wears steel, and the arm below it is wrapped.
    steel = S.metal(S.STEEL, 743, 0.44, dents=1.3)
    pauldrons(m, steel, 1.04, 3, right=False, rim=S.metal(S.STEEL, 3, 0.66))
    winding = S.over(S.cloth(S.LINEN, 0.5, 6, 0.62), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.LINEN[2]))
    bracers(m, winding, 16.4, 13.4, 0.26)
    belt(m, S.HIDE, S.BRASS, 12.2, 1.1, 0.62, 1, 2)
    satchel = S.over(S.leather(S.TANNED, 7, 0.46), (S.every(S.band(10.6, 11.1), 2), S.LINEN[4]))
    hang = [("hips", 0.6), ("leg_l", 0.4)]
    cross = S.over(satchel, (lambda p, s: (s.n[0] > 0.6) & (((np.abs(p[..., 2] - 0.2) < 0.4) & (np.abs(p[..., 1] - 8.6) < 1.2)) | ((np.abs(p[..., 1] - 8.6) < 0.4) & (np.abs(p[..., 2] - 0.2) < 1.2))), S.MADDER[3]))
    m.box((4.2, 6.6, -1.9), (5.8, 11.4, 2.3), cross, hang, cut=0.2)
    m.box((4.1, 9.8, -2.1), (6.0, 11.7, 2.5), S.leather(S.TANNED, 8, 0.56), hang, cut=0.2, small=True)
    strap(m, S.leather(S.HIDE, 4, 0.48), True, 0.64, 0.6)
    f = m.front(0.6)
    for x, c in ((-3.5, S.MOSS), (-2.6, S.MADDER), (-1.7, S.WOAD)):
        m.box((x - 0.35, 10, f), (x + 0.35, 12, f + 0.7), S.over(S.even(c, 0.62), (S.band(11.5, 12), S.BONE[4])), "hips", small=True)
    # A roll of linen.
    m.box((-5.4, 9.5, -1), (-4.3, 11.5, 1), winding, "hips", small=True)
    boots(m, S.HIDE, 4.6, S.leather(S.TANNED, 3, 0.44), 2, straps=1)
    hood(m, S.cloth(PURPLE, 1.1, 8, 0.42), up=False)
    hands(m, skin, 3)
    face(m, skin, (112, 124, 134), hue, 751, stubble=hue)
    beard(m, hue, 752, 0.7, 0.98)
    short_hair(m, hue, 753)
    # Grey came early, at the temples.
    m.mirrored(lambda: m.box((-4.6, 27, 1), (-3.9, 30, 3.25), S.hair(S.GREY_HAIR, 5, 0.5), "head"))
    return m


# ---- who wears what

ALL = ("crown", "hair", "beard", "face")
HAIR = ("crown", "hair")
VEIL = ("crown", "hair", "beard")

# Colours that nobody but soldiers wears.
COLOURS = {"sea": SEA, "sun": SUN, "dune": SAND, "grove": GROVE, "purple": PURPLE, "chalk": CHALK, "rust": RUSTRED, "jet": JET, "bone": S.BONE, "straw": S.STRAW}

HIDES = "hide darkhide tanned"
FURS = "wolf bear fox"
DULL = "wool hide soot forest moss russet umbra slate"
BRIGHT = "madder ochre forest woad linen wine teal brick"
DESERT_HOSE = "linen dune ochre madder brick"
DESERT_CLOTH = "chalk madder ochre woad dune teal wine"
SASHES = "madder woad forest wine teal plum"

# Headgear: what it hides of a head, and the colours each of its dyes may have.
HATS = {
    "great_helm": (great_helm, ALL, dict(c="madder linen ochre jet woad")), "visored_helm": (visored_helm, HAIR, dict(c="madder linen ochre jet woad")),
    "red_hood": (red_hood, HAIR, {}), "iron_cap": (iron_cap, ("crown",), {}), "beaked_hat": (bycocket, ("crown",), dict(c=BRIGHT)),
    "goose_feather_helm": (goose_feather_helm, ("crown",), {}), "archers_sallet": (archers_sallet, ("crown",), dict(c=BRIGHT)),
    "northern_cap": (fur_cap, ("crown",), dict(c=FURS, d=HIDES)), "soldiers_cap": (leather_cap, ("crown",), dict(d=HIDES)), "northern_helm": (nasal_helm, ("crown",), {}),
    "owl_helm": (owl_helm, HAIR, {}), "horned_helm": (horned_helm, HAIR, {}), "boar_helm": (boar_helm, HAIR, {}), "raven_helm": (raven_helm, HAIR, {}),
    "pelt_hood": (pelt_hood, HAIR, dict(c=FURS)), "blue_cap": (blue_cap, ("crown",), dict(c=FURS)), "white_wolf": (white_wolf, HAIR, {}),
    "wound_turban": (wound_turban, ("crown",), dict(c=DESERT_CLOTH)), "draped_turban": (draped_turban, HAIR, dict(c=DESERT_CLOTH)), "iron_skull": (iron_skull, HAIR, dict(c=DESERT_CLOTH)),
    "spired_helm": (spired_helm, HAIR, dict(c="chalk sun madder woad teal")), "mirror_helm": (mirror_helm, HAIR, dict(c="chalk sun madder woad teal")),
    "golden_mask": (golden_mask, ALL, dict(c="madder chalk jet")), "young_mask": (young_mask, ALL, dict(c="madder chalk jet")),
    "veiled_turban": (veiled_turban, VEIL, dict(c=DESERT_CLOTH)), "sun_turban": (sun_turban, VEIL, dict(c="madder chalk woad wine teal")), "open_sun_turban": (open_sun_turban, HAIR, dict(c="madder chalk woad wine teal")),
    "clan_band": (headband, (), dict(c=BRIGHT)), "heron_helm": (heron_helm, ("crown",), {}), "bronze_helm": (bronze_helm, ("crown",), dict(c="wolf bear fox jet")),
    "stag_helm": (stag_helm, ("crown",), {}), "fawn_helm": (fawn_helm, ("crown",), {}), "forest_hood": (forest_hood, HAIR, {}), "wreath": (wreath, (), {}), "stag_hood": (stag_hood, HAIR, {}),
    "marching_helm": (marching_helm, ("crown",), {}), "bronze_cap": (bronze_cap, ("crown",), {}), "bronze_galea": (bronze_galea, ("crown",), {}), "crested_galea": (crested_galea, ("crown",), dict(c="purple wine chalk jet")),
    "plumed_galea": (plumed_galea, ("crown",), dict(c="purple wine chalk jet")), "golden_galea": (golden_galea, ("crown",), dict(c="purple chalk wine")), "high_galea": (high_galea, ("crown",), dict(c="purple chalk wine")),
    "brow_band": (brow_band, (), {}), "star_helm": (star_helm, ("crown",), dict(c="chalk purple sun")), "cheeked_star_helm": (cheeked_star_helm, ("crown",), dict(c="chalk purple sun")),
    "winter_cap": (winter_cap, ("crown",), dict(c=FURS, d=HIDES)), "eaten_kettle": (rusted_kettle, ("crown",), {}), "rust_hood": (rust_hood, HAIR, {}),
    "black_sallet": (black_sallet, ("crown",), {}), "black_kettle": (black_kettle, HAIR, {}), "closed_sallet": (closed_sallet, ALL, dict(c="rust wolf jet")), "brazen_sallet": (brazen_sallet, ALL, dict(c="rust wolf jet")),
    "hunters_hat": (hunters_hat, ("crown",), dict(c="wolf fox linen", d=HIDES)), "other_hunters_hat": (other_hunters_hat, ("crown",), dict(c="wolf fox linen", d=HIDES)),
    "marksmans_hat": (marksmans_hat, ("crown", "beard"), dict(c="rust linen bone")), "other_marksmans_hat": (other_marksmans_hat, ("crown", "beard"), dict(c="rust linen bone")),
}
# What they carry lies on top of their armour, so it has a cut of its own.
THINGS = {"kerchief": (scarf, dict(c=BRIGHT)), "armband": (armband, dict(c=BRIGHT)), "amulet": (amulet, dict(c="madder woad forest wine", d=HIDES)), "bedroll": (bedroll, dict(c=DULL, d=HIDES)), "flask": (waterskin, dict(d=HIDES)),
          "pouch": (satchel, dict(d=HIDES)), "horn": (horn, {}), "coil": (rope, {})}
# The colours of all arms there are, for the signs that both sides put on when they dress alike.
ARMS = {f"arms_{n}": livery.field for n, livery in H.LIVERIES.items()}

WATER, ROAD, WOODS = {"": 2, "flask": 1}, {"": 3, "flask": 1, "pouch": 1, "bedroll": 1, "coil": 1}, {"": 3, "flask": 1, "pouch": 1, "coil": 1, "horn": 1}
CHARM = {"": 3, "amulet": 1}

# Each soldier: the outfit, the body beneath it, headgear, small things around neck and arm, small things at the belt, colours.
SOLDIERS = {
    "ostrane_knight": (ostrane_knight, BROAD, {"great_helm": 1, "visored_helm": 1}, {"": 1}, {"": 1}, dict(a="soot wool wine", b="linen woad jet ochre", d=HIDES)),
    "ostrane_bowman": (ostrane_bowman, LEAN, {"red_hood": 1, "iron_cap": 1, "beaked_hat": 1}, {"": 2, "kerchief": 1}, ROAD, dict(a=DULL, b="linen ochre wool straw sage", d=HIDES)),
    "ostrane_longbowman": (ostrane_longbowman, MAN, {"goose_feather_helm": 1, "archers_sallet": 1}, {"": 2, "kerchief": 1, "armband": 1}, WOODS, dict(a=DULL, b="forest hide wool wine slate moss", d=HIDES)),
    "vaelmark_bondi": (vaelmark_bondi, MAN, {"": 1, "northern_cap": 2, "soldiers_cap": 1, "northern_helm": 2}, {"": 3, "amulet": 1, "armband": 1}, WOODS, dict(a=DULL, c=FURS, d=HIDES)),
    "vaelmark_huscarl": (vaelmark_huscarl, BROAD, {"owl_helm": 2, "horned_helm": 1, "northern_helm": 2}, CHARM, {"": 2, "horn": 1, "flask": 1}, dict(a=DULL, b="wine forest wool ochre soot teal", c=FURS, d=HIDES)),
    "vaelmark_oathsworn": (vaelmark_oathsworn, BROAD, {"boar_helm": 1, "raven_helm": 1}, CHARM, {"": 2, "horn": 1}, dict(a=DULL, c="bear wolf black", d=HIDES)),
    "vaelmark_hunter": (vaelmark_hunter, LEAN, {"": 1, "pelt_hood": 2, "blue_cap": 2, "soldiers_cap": 1}, {"": 1}, WOODS, dict(a=DULL, b="wool ochre hide forest madder sage teal", c=FURS, d=HIDES)),
    "vaelmark_wolfbow": (vaelmark_wolfbow, MAN, {"white_wolf": 2, "northern_helm": 1}, CHARM, {"": 2, "horn": 1, "flask": 1}, dict(a=DULL, d=HIDES)),
    "sarith_guardsman": (sarith_guardsman, MAN, {"wound_turban": 1, "draped_turban": 1, "iron_skull": 1}, CHARM, ROAD, dict(a=DESERT_HOSE, b=SASHES, d=HIDES)),
    "sarith_ghulam": (sarith_ghulam, MAN, {"spired_helm": 1, "mirror_helm": 1}, {"": 1}, {"": 2, "flask": 1, "horn": 1}, dict(a="linen dune madder woad", b=SASHES, d=HIDES)),
    "sarith_immortal": (sarith_immortal, MAN, {"golden_mask": 1, "young_mask": 1}, {"": 1}, {"": 1}, dict(a="dune linen madder", b="madder wine", d=HIDES)),
    "sarith_archer": (sarith_archer, LEAN, {"veiled_turban": 2, "draped_turban": 1, "wound_turban": 1}, CHARM, {"": 3, "flask": 1, "pouch": 1, "coil": 1}, dict(a=DESERT_HOSE, b=SASHES, d=HIDES)),
    "sarith_sunbow": (sarith_sunbow, MAN, {"sun_turban": 1, "open_sun_turban": 1}, CHARM, WATER, dict(a="linen dune madder", b="madder wine woad teal", d=HIDES)),
    "druhmar_clansman": (druhmar_clansman, MAN, {"": 3, "clan_band": 2, "soldiers_cap": 1}, CHARM, WOODS, dict(a="wool hide forest ochre umbra", b="grove ochre hide moss", c=FURS, d=HIDES)),
    "druhmar_warrior": (druhmar_warrior, BROAD, {"heron_helm": 1, "bronze_helm": 2}, CHARM, WOODS, dict(a="wool hide forest ochre umbra", b="grove ochre hide moss", c=FURS, d=HIDES)),
    "druhmar_grovewarden": (druhmar_grovewarden, BROAD, {"stag_helm": 1, "fawn_helm": 1}, CHARM, {"": 2, "horn": 1}, dict(a="wool hide forest umbra", b="grove ochre hide moss", c=FURS, d=HIDES)),
    "druhmar_forester": (druhmar_forester, LEAN, {"forest_hood": 2, "wreath": 1, "clan_band": 1}, {"": 1}, WOODS, dict(a="wool hide forest soot umbra", d=HIDES)),
    "druhmar_greenbow": (druhmar_greenbow, MAN, {"stag_hood": 2, "wreath": 1, "fawn_helm": 1}, {"": 1}, WOODS, dict(a="wool hide forest umbra", c=FURS, d=HIDES)),
    "celestine_auxiliary": (celestine_auxiliary, MAN, {"marching_helm": 3, "bronze_cap": 1, "soldiers_cap": 1}, CHARM, ROAD, dict(d="hide darkhide")),
    "celestine_legionary": (celestine_legionary, BROAD, {"crested_galea": 2, "plumed_galea": 1, "bronze_galea": 2}, {"": 1}, WATER, dict(b="wine linen ochre woad teal", d=HIDES)),
    "celestine_praetorian": (celestine_praetorian, BROAD, {"golden_galea": 1, "high_galea": 1}, {"": 1}, {"": 1}, dict(b="chalk wine night", d=HIDES)),
    "celestine_sagittary": (celestine_sagittary, LEAN, {"": 1, "brow_band": 2, "bronze_cap": 1}, {"": 1}, {"": 3, "flask": 1, "pouch": 1, "coil": 1}, dict(a="wine linen night wool plum", d=HIDES)),
    "celestine_starbow": (celestine_starbow, MAN, {"star_helm": 1, "cheeked_star_helm": 1}, CHARM, WATER, dict(a="night wine linen", b="purple chalk wine", d=HIDES)),
    "grael_marcher": (grael_marcher, MAN, {"winter_cap": 2, "eaten_kettle": 1, "rust_hood": 1}, {"": 1}, ROAD, dict(a="soot wool hide slate", b="soot wool hide jet umbra slate", c=FURS, d=HIDES)),
    "grael_reaver": (grael_reaver, BROAD, {"black_sallet": 1, "black_kettle": 1}, {"": 2, "armband": 1}, WATER, dict(a="soot jet wool", d=HIDES)),
    "grael_blackguard": (grael_blackguard, BROAD, {"closed_sallet": 1, "brazen_sallet": 1}, {"": 1}, {"": 1}, dict(a="soot jet", b="rust jet soot", d=HIDES)),
    "grael_jaeger": (grael_jaeger, LEAN, {"hunters_hat": 1, "other_hunters_hat": 1, "rust_hood": 1}, {"": 1}, WOODS, dict(a="soot wool hide slate", b="jet wool bone slate", d=HIDES)),
    "grael_marksman": (grael_marksman, LEAN, {"marksmans_hat": 1, "other_marksmans_hat": 1}, {"": 1}, {"": 2, "flask": 1, "horn": 1}, dict(a="soot jet", b="soot rust jet", d=HIDES)),
}

# The faces of a people: what is common among them, and the few whose grandparents came from elsewhere.
FOLK = {
    "vaelmark": dict(skin={"rosy": 5, "pale": 5, "fair": 4, "golden": 1, "umber": 0.5}, hair={"blond": 5, "ash": 3, "red": 2, "chestnut": 2, "auburn": 1, "black": 1}, eyes={"eyes_blue": 4, "eyes_grey": 3, "eyes_green": 2, "eyes_hazel": 1},
                     men=dict(cuts={"mane": 3, "braids": 3, "shoulder": 2, "tied": 2, "crest": 1, "tousled": 1}, beards={"": 1, "full": 3, "broad": 3, "braided": 2, "forked": 2, "long": 1}),
                     women=dict(cuts={"w_braid": 3, "w_twins": 3, "w_loose": 1, "w_wreath": 2, "w_tail": 1})),
    "sarith": dict(skin={"tan": 3, "umber": 4, "brown": 4, "ebony": 2, "golden": 2}, hair={"black": 6, "brown_hair": 1}, eyes={"eyes_dark": 4, "eyes_brown": 4, "eyes_amber": 2, "eyes_hazel": 1, "eyes_green": 0.5},
                   men=dict(cuts={"cropped": 3, "curls": 3, "bald": 2, "shoulder": 1}, beards={"": 2, "short": 3, "full": 3, "goatee": 2, "long": 1, "moustache": 1}), women=dict(cuts={"w_bun": 2, "w_tail": 2, "w_braid": 2, "w_curls": 2, "w_bob": 1})),
    "druhmar": dict(skin={"pale": 5, "rosy": 5, "fair": 3, "tan": 1, "brown": 0.5}, hair={"red": 5, "auburn": 3, "chestnut": 2, "brown_hair": 2, "black": 1}, eyes={"eyes_green": 4, "eyes_blue": 2, "eyes_hazel": 2, "eyes_grey": 1},
                    men=dict(cuts={"tousled": 2, "mane": 3, "braids": 2, "shoulder": 2, "tied": 1, "crest": 1}, beards={"": 3, "full": 3, "broad": 2, "braided": 1, "moustache": 1, "short": 1}),
                    women=dict(cuts={"w_loose": 3, "w_braid": 2, "w_twins": 1, "w_curls": 2, "w_wreath": 1})),
    "celestine": dict(skin={"olive": 5, "golden": 3, "tan": 3, "umber": 2, "fair": 1, "ebony": 1}, hair={"black": 5, "brown_hair": 4, "chestnut": 1}, eyes={"eyes_brown": 4, "eyes_hazel": 3, "eyes_dark": 2, "eyes_green": 1},
                      men=dict(cuts={"cropped": 4, "swept": 2, "curls": 3, "bald": 1}, beards={"": 7, "short": 2, "full": 1, "chops": 1}), women=dict(cuts={"w_bun": 3, "w_topknot": 1, "w_combed": 2, "w_tail": 2, "w_curls": 1})),
    "grael": dict(skin={"pale": 5, "fair": 3, "rosy": 1, "olive": 2, "umber": 1, "ebony": 0.5}, hair={"black": 5, "ash": 2, "brown_hair": 2, "grey_hair": 2, "white": 0.5}, eyes={"eyes_grey": 4, "eyes_blue": 2, "eyes_dark": 2, "eyes_amber": 1},
                  men=dict(cuts={"cropped": 3, "tousled": 2, "shoulder": 2, "bald": 2}, beards={"": 3, "short": 3, "full": 2, "chops": 2, "goatee": 1, "moustache": 1}), women=dict(cuts={"w_braid": 2, "w_bob": 2, "w_tail": 3, "w_bun": 1})),
}


def enlist(w):
    """Hands the soldiers' clothes, colours and faces to the wardrobe `w`, and tells it who wears them."""
    import riders
    hats_, soldiers_ = {**HATS, **riders.HATS}, {**SOLDIERS, **riders.RIDERS}
    w.RAMPS |= COLOURS | ARMS
    w.CUTS |= {"l": MAN, "h": BROAD}

    def dyes(slots):
        # A group of colours is called what it consists of.
        w.DYES.update({group: {ramp: 1 for ramp in group.split()} for group in slots.values()})
        return slots
    for name, (recipe, covers, slots) in hats_.items():
        # Cut for the broadest of those who wear it.
        kind = max((k for _, k, hats, *_ in soldiers_.values() if name in hats), key=lambda k: k.get("chest", 1.0))
        w.headwear(name, covers, kind, **dyes(slots))((lambda m, r=recipe: (buried_head(m), r(m))) if "face" in covers else recipe)
    for name, (recipe, slots) in THINGS.items():
        w.extra(name, "lh", **dyes(slots))(recipe)
    w.extra("field_sign", "mwslh", **dyes(dict(c=" ".join(ARMS))))(field_sign)
    for i in range(4):
        w.a_face(f"clan_{i}", False, seed=60 + i, grim=1, nose=i, warpaint=woad(i))
        w.a_face(f"w_clan_{i}", False, seed=64 + i, woman=True, brows=("flat", "grim")[i % 2], nose=i % 3, warpaint=woad(i))
    men = {**w.HARD, **w.MILD}
    women = {**w.MILD_W, "w_hard": 2, "w_grave": 2, "w_one_eyed": 0.5}
    for name, (recipe, kind, hats, wears, carries, slots) in soldiers_.items():
        w.outfit(name, kind, "h" if kind is BROAD else "l", **dyes(slots))(recipe)
        people = name.split("_")[0]
        folk = FOLK.get(people, {})
        own = {}
        for what in ("skin", "hair", "eyes"):
            if what in folk:
                w.DYES[f"{people}_{what}"] = folk[what]
                own["hair_colour" if what == "hair" else what] = f"{people}_{what}"
        clan = people == "druhmar"
        w.ROLES[name] = {
            "men": w.men({name: 1}, hats, wears, carries, faces={**men, **{f"clan_{i}": 7 for i in range(4) if clan}}, old=0.1, old_faces={"old_grim": 2, "old": 1}, **folk.get("men", {}), **own),
            "women": w.women({name: 1}, hats, wears, carries, faces={**women, **{f"w_clan_{i}": 5 for i in range(4) if clan}}, old=0.06, **folk.get("women", {}), **own)}


ROLES = {"brannoc": (brannoc, 1), "esmeray": (esmeray, 1), "evander": (evander, 1)}
