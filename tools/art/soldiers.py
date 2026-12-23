"""Soldiers of the six peoples, each known from afar by colour and helmet, and three companions with a story.

Every people arms five kinds of soldier: those who come with what they have, those who are paid, and the few whom a crown
trusts with its life; and two kinds of archer. Even looks are men, odd ones women. Recipes as in people.py."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Ring
from people import (BLUE, BROAD, DARK, GREEN, HAZEL, LEAN, MAN, PALE_BLUE, WOMAN, Body, beard, belt, between, boots, bracers, cape as cape_, coif, cuirass, face, greaves,
                    hands, hat, helmet, hood, kettle_hat, knife, long_hair, patches, pauldrons, quiver, shirt, short_hair, shoulders, strap, tassets, trousers, tunic)
from townsfolk import collar, feather, robe, stole, surcoat, wheat

SEA = S.ramp("101c2a", "21384f", "3a5f7e", "5d8bab", "97bcd0")
SUN = S.ramp("3c1c08", "7d4a12", "c08526", "e6b246", "f9dd8c")
SAND = S.ramp("54432e", "937a54", "c9ad7c", "e6d1a4", "f8ecce")
GROVE = S.ramp("0c1c12", "1a3a22", "2f5f35", "4f8a4c", "85b26f")
PURPLE = S.ramp("190d2a", "351c50", "5a3480", "8156a8", "b18dce")
CHALK = S.ramp("5f5a55", "9a948a", "cbc5b8", "e8e3d7", "faf7ef")
RUSTRED = S.ramp("2a0d08", "5d1f10", "9a3a1a", "c9602e", "e99a5c")
JET = S.ramp("08090d", "16181f", "2a2d37", "494e5c", "8a92a3")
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
        row = np.floor(p[..., 1] / 0.5 + 1e-3).astype(int)
        col = np.floor(flat_around(p, s) / 0.5 + 1e-3).astype(int) + 2 * ((row // 3) % 2)
        v = light + tip[row % 3, col % 4] + 0.18 * (S._hash(col // 4, row // 3, col * 0, seed) - 0.5)
        return S.tone(colours, S.lit(p, s, v) + 0.14 * s.edge)
    return f


def dyed(colours, seed=0, light=0.5, folds=1.0):
    return S.cloth(colours, folds, seed, light, joints=(17,))


def foliage(seed=0, hem=None):
    """Leaves laid over one another like tiles, no two of quite the same green. Below `hem` only their tips are left."""
    ramps = (GROVE, S.MOSS, S.FOREST, GROVE, S.MOSS, S.OCHRE)

    def leaf(p, s):
        v = np.floor(p[..., 1] / 0.5 + 1e-3).astype(int)
        u = np.floor(flat_around(p, s) / 0.5 + 1e-3).astype(int) + 2 * ((v // 3) % 2)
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
        return (a >= 0.5 / wide) & (np.floor(p[..., 1] / 0.5 + 1e-3).astype(int) % 6 == 3)
    return S.over(base, (gap, S.tone(colours, np.array(0.08))), (stud, tip))


def turban(m, paint, high=1.0, tail=True, jewel=None, low=30.0):
    """Wound around the head in blocks, each turn a little aside of the one below; the last crosses over the brow."""
    wound = S.over(paint, (lambda p, s: (abs(s.n[1]) < 0.5) & (np.floor((p[..., 1] + 0.25 * np.floor(flat_around(p, s) + 1e-3)) / 0.5 + 1e-3).astype(int) % 4 == 0), lambda p, s: paint(p, s) * 0.82))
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
        holes = S.over(visor, (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] > 24.5) & (p[..., 1] < 26.5) & (np.floor(p[..., 1] / 0.5).astype(int) % 2 == 0) & (np.floor(p[..., 0] / 0.5).astype(int) % 2 == 0), np.array([12, 10, 12.0])))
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
    plaited = S.over(h, (lambda p, s: np.floor(p[..., 1] / 0.5 + 1e-3).astype(int) % 3 == 0, lambda p, s: h(p, s) * 0.66))
    m.mirrored(lambda: m.wrap([Ring((-3.9, y, 3.5), 0.7, 1.05, 0, bone) for y, bone in ((top, "head"), (24, "head"), (low, "chest"))], plaited))
    return m.mirrored(lambda: m.box((-4.75, low + 0.5, 2.3), (-3.05, low + 1.25, 4.7), ring or GOLD, "chest", small=True))


def shoulder_straps(m, paint, x0, x1, low, grow, thick=0.35):
    """From the breast over the shoulders to the back."""
    f, b = m.front(grow), m.back(grow)
    return m.mirrored(lambda: m.box((-x1, low, f - 0.2), (-x0, 24.4, f + thick), paint, "chest").box((-x1, low, b - thick), (-x0, 24.4, b + 0.2), paint, "chest"))


def torc(m, metal=None, grow=0.55):
    metal = metal or S.metal(BRONZE, 5, 0.6)
    twist = S.over(metal, (lambda p, s: np.floor((p[..., 0] + p[..., 1]) / 0.5).astype(int) % 2 == 0, S.metal(BRONZE, 5, 0.38)))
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


def person(people, look, detail, seed, kinds=None):
    """Body, skin, hair and eyes as they run among a people; the odd look is a woman."""
    skins, hues, eyes = {
        "ostrane": ((S.SKIN, S.PALE), (S.BROWN_HAIR, S.BLOND_HAIR), (BLUE, GREEN)),
        "vaelmark": ((S.PALE, S.PALE), (S.BLOND_HAIR, S.RED_HAIR), (PALE_BLUE, BLUE)),
        "sarith": ((S.DEEP, S.TAN), (S.BLACK_HAIR, S.BLACK_HAIR), (HAZEL, GREEN)),
        "druhmar": ((S.SKIN, S.PALE), (S.RED_HAIR, S.RED_HAIR), (GREEN, BLUE)),
        "celestine": ((S.TAN, S.SKIN), (S.BLACK_HAIR, S.BROWN_HAIR), (HAZEL, DARK)),
        "grael": ((S.PALE, S.SKIN), (S.BLACK_HAIR, S.GREY_HAIR), (PALE_BLUE, DARK)),
    }[people]
    k = (look + seed) % 2 if people in ("ostrane", "celestine", "grael") else look
    m = Body(detail, **(kinds or (MAN, WARRIOR))[look])
    return m, skins[k], hues[k], eyes[k]


# ---- Ostrane: madder and cream, wheat on the breast

def ostrane(tier, bow, look, detail):
    seed = 400 + 10 * tier + look
    m, skin, hue, eye = person("ostrane", look, detail, tier, (LEAN if bow else BROAD, WARRIOR))
    if not bow:
        # A knight: harness from head to foot under a parted coat.
        steel, rim = S.metal(S.STEEL, seed, 0.5), S.metal(S.BRASS, 3, 0.52)
        trousers(m, S.cloth(S.WINE, 1, 6, 0.42, joints=(6,)))
        mail(m, S.STEEL, 5, 7.0)
        surcoat(m, [S.MADDER, S.LINEN][look], [S.LINEN, S.MADDER][look], seed, 4.4, badge=False, grow=0.6)
        cuirass(m, S.over(steel, wheat(0, 20.8, S.metal(S.BRASS, 3, 0.66))), rim, 14.8)
        belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.2, 0.82, 0)
        tassets(m, steel, rim=rim)
        pauldrons(m, steel, 1.2, 3, rim=rim)
        m.mirrored(lambda: m.arm(20.4, 17.8, steel, 0.44, caps=(True, True)))
        bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.9, 16.6), rim)), 16.6, 13.5, 0.52)
        greaves(m, steel, rim=rim)
        m.mirrored(lambda: m.leg(10.6, 7.0, steel, 0.4, caps=(True, True)))
        boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
        cape(m, S.over(S.cloth(S.MADDER, 1, seed, 0.5), (S.band(2.0, 3.4), THREAD)), 4.8, 2.4, S.cloth(S.LINEN, 0.8, 4, 0.5))
        hands(m, skin, look, S.metal(S.STEEL, 6, 0.44))
        if look == 0:
            # A great helm; brass bars in a cross over sight and breath.
            buried_head(m)
            coif(m, S.mail(S.STEEL, 5, 0.34))
            slit = S.over(steel, (S.ahead(-4, 4, 27.5, 28), np.array([10, 9, 12.0])),
                          (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 26.5) & (p[..., 1] > 24.5) & (np.abs(p[..., 0]) > 1) & (np.floor(p[..., 1] / 0.5).astype(int) % 2 == 0) & (np.floor(p[..., 0] / 0.5).astype(int) % 2 == 0), np.array([12, 11, 14.0])),
                          (S.every(S.band(31.5, 32), 4), S.STEEL[6]))
            hat(m, [(4.75, 4.75, 23.75, 32.75), (3.75, 3.75, 32.75, 33.75)], slit)
            m.box((-0.5, 24.25, 4.6), (0.5, 32.25, 5.15), rim, "head").box((-4.9, 28.25, 2.5), (4.9, 29, 5.05), rim, "head")
            plume(m, S.hair(S.MADDER, 5, 0.5, 40), 3.25, 6, 1, (0, 33.75, -0.5))
        else:
            face(m, skin, eye, hue, seed, woman=True)
            coif(m, S.mail(S.STEEL, 5, 0.36))
            helmet(m, steel, nasal=False, rim=rim, cheeks=True)
            # The visor is up: it stands over the brow like the bill of a bird.
            bill = S.over(steel, (lambda p, s: (abs(s.n[2]) < 0.5) & (abs(s.n[0]) < 0.5) & (np.floor(p[..., 0] / 0.5).astype(int) % 3 == 0) & (np.abs(p[..., 0]) < 3) & (p[..., 2] > 5), np.array([20, 20, 26.0])))
            m.box((-4, 31, 4.6), (4, 33.25, 6.25), bill, "head").box((-2.5, 31.25, 6.25), (2.5, 32.75, 7.25), bill, "head")
            m.mirrored(lambda: m.box((-5.1, 30, -0.75), (-4.6, 31.5, 0.75), rim, "head", small=True))
            plume(m, S.hair(S.LINEN, 5, 0.6, 40), 3.0, 6, 1, (0, 33.75, -1))
        return m
    linen = S.cloth(S.LINEN, 1, 17 + look, 0.54, joints=(17,))
    trousers(m, S.cloth([S.WOOL, S.SOOT][look], 1, 15, 0.44, joints=(6,)))
    shirt(m, linen, puff=0.3)
    if tier == 2:
        quilt = S.quilt(S.LINEN, seed, 0.5)
        half = S.over(quilt, (lambda p, s: p[..., 0] < 0, S.quilt(S.MADDER, seed, 0.46)), (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.HIDE[1]))
        m.trunk(23.6, 11.8, half, 0.42)
        m.skirt(12.2, 6.8, half, 0.46, 0.7, keep=lambda k, s: s != FRONT or k < 1)
        m.mirrored(lambda: m.arm(22.9, 17.4, S.quilt(S.MADDER, 3, 0.46), 0.4, caps=(True, True)))
        belt(m, S.HIDE, S.IRON, 12.2, 1.0, 0.64, 2, look)
        bracers(m, S.over(S.leather(S.HIDE, 3, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[1])), 16.4, 13.6, 0.4)
        boots(m, S.HIDE, 5.0, S.leather(S.DARKHIDE, 9, 0.5), look, straps=2)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
        quiver(m, look)
        if look == 0:
            face(m, skin, eye, hue, seed, stubble=hue)
            short_hair(m, hue, seed, nape=24.8, hat=True)
            hood(m, S.cloth(S.MADDER, 1.1, 19, 0.44), up=False)
            iron = S.metal(S.STEEL, 7, 0.44, dents=1.1)
            hat(m, [(4.6, 4.6, 30.5, 32.75), (3.5, 3.5, 32.75, 33.75)], iron)
            hat(m, [(4.8, 4.8, 30, 30.75)], S.over(iron, (S.every(S.band(30, 30.5), 4), S.STEEL[6])))
        else:
            face(m, skin, eye, hue, seed, woman=True, freckles=True)
            hood(m, S.over(S.cloth(S.MADDER, 1.2, 23, 0.46), (S.band(21, 21.9), THREAD)))
        return m
    # The longbow: a brigandine in the crown's colours, and a hat with a goose feather.
    red = S.cloth(S.MADDER, 0.7, seed, 0.48)
    studs = S.over(red, (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) % 3 == 0) & (np.floor(flat_around(p, s) / 0.5).astype(int) % 3 == 0), S.BRASS[6]), (S.ahead(-0.5, 0.5, 12, 23), S.HIDE[1]))
    mail(m, S.STEEL, 5, 6.4, 16.4)
    m.mirrored(lambda: m.arm(17.2, 13.3, linen, 0.3, caps=(True, True)))
    tunic(m, studs, 7.4, 0.46, 0.6, None, split=True, top=23.2)
    belt(m, S.DARKHIDE, S.BRASS, 12.2, 1.1, 0.72, 2, look)
    knife(m, 4.8, 3)
    pauldrons(m, S.metal(S.STEEL, 4, 0.46), 0.98, 2, right=False, rim=S.metal(S.STEEL, 4, 0.68))
    bracers(m, S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 18), 3, 1, "up"), S.BRASS[4])), 17.0, 13.5, 0.42)
    greaves(m, S.leather(S.HIDE, 6, 0.46), rim=S.BRASS[4])
    boots(m, S.DARKHIDE, 5.2, S.leather(S.HIDE, 9, 0.5), look)
    cape(m, S.over(S.cloth(S.FOREST, 1, seed, 0.44), (S.band(6.4, 7.4), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 4.2, 6.5)
    hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
    quiver(m, 2 + look)
    face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, stubble=None if look else hue)
    if look == 0:
        beard(m, hue, seed, 0.8)
        short_hair(m, hue, seed, nape=24.6, hat=True)
    else:
        long_hair(m, hue, seed, braid=True, fringe=False)
    hood(m, S.cloth(S.FOREST, 1.1, 19, 0.44), up=False)
    kettle_hat(m, S.metal(S.STEEL, 7, 0.46), S.metal(S.STEEL, 7, 0.7))
    feather(m, S.over(S.even(S.LINEN, 0.72), (lambda p, s: p[..., 2] < -4, S.MADDER[4])))
    return m


# ---- Vaelmark: sea blue, wolf and iron

def vaelmark(tier, bow, look, detail):
    seed = 440 + 10 * tier + 5 * bow + look
    m, skin, hue, eye = person("vaelmark", look, detail, tier, (LEAN if bow else BROAD if tier < 3 else dict(BROAD, shoulders=1.14, arms=1.2), WARRIOR))
    wolf = S.fur(S.WOLF, 4 + seed, 0.5)
    blue, wool = dyed(SEA, seed, 0.48), dyed(S.WOOL, seed, 0.48)
    iron = S.metal(S.IRON, seed, 0.5, rust=0.12)
    winding = S.over(S.cloth(S.WOOL, 0.5, 6, 0.46), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2] + 0.2 * p[..., 0]) % 1.0) < 0.36, S.WOOL[1]))
    border = S.over(S.cloth(S.OCHRE, 0.4, 3, 0.5), (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) + np.floor(np.abs(flat_around(p, s)) / 0.5).astype(int)) % 3 == 0, SEA[1]))
    trousers(m, S.cloth([S.SOOT, S.HIDE][look], 1, 8, 0.44, joints=(6,)), grow=0.2)

    def shoes():
        boots(m, S.HIDE, 3.0, wolf if tier > 1 else None, seed)
        m.mirrored(lambda: m.leg(6.3, 2.8, winding, 0.3, caps=(True, True)))

    def beard_of_a_man():
        if look == 0:
            beard(m, hue, seed, [1.8, 2.6, 3.2][tier - 1], 1.1, forked=tier == 2, braided=tier > 1)

    if tier == 1 or bow and tier == 2:
        shirt(m, S.cloth(S.LINEN, 1, 3, 0.52, joints=(17,)), puff=0.3)
        coat = S.over([blue, wool][bow], (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) % 8 == 0) & (p[..., 1] < 18), [S.WOOL, SEA][bow][3]))
        tunic(m, coat, 5.8, 0.36, 0.62, coat, 14.8, border)
        if bow:
            m.trunk(22.6, 12.6, S.over(S.leather(S.TANNED, seed, 0.42), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.TANNED[5])), 0.52, caps=(True, True))
            bracers(m, S.over(S.leather(S.HIDE, 3, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[1])), 16.6, 13.5, 0.44)
        else:
            m.trunk(22.4, 12.4, S.over(S.leather(S.HIDE, seed, 0.44), (S.every(S.every(S.band(13, 22), 4), 4, 1, "up"), S.IRON[6])), 0.5, caps=(True, True))
        belt(m, S.DARKHIDE, S.IRON, 12.0, 1.2, 0.74, 1 + bow, look)
        knife(m, -4.7, 3)
        shoes()
        hands(m, skin, look)
        face(m, skin, eye, hue, seed, woman=look == 1, freckles=look == 1)
        if bow:
            quiver(m, look)
            beard_of_a_man()
            hood(m, wolf)
        else:
            mantle(m, wolf, 0.4, 21.6, look)
            beard_of_a_man()
            if look:
                long_hair(m, hue, seed, braid=True, fringe=False)
            else:
                short_hair(m, hue, seed, nape=24.4, hat=True)
            hide = S.leather(S.DARKHIDE, 5, 0.46)
            hat(m, [(4.55, 4.55, 31, 33), (3.5, 3.5, 33, 34)], hide)
            hat(m, [(0.5, 4.75, 31, 33.25), (4.75, 0.5, 31, 33.25), (0.5, 3.7, 33.25, 34.25), (3.7, 0.5, 33.25, 34.25)], iron)
            hat(m, [(5.1, 5.1, 30, 31.75)], wolf)
        return m
    if tier == 2:
        # A huscarl: mail to the knee, rings of iron around the eyes.
        mail(m, S.IRON, 5, 5.0, 14.6, 0.4)
        m.mirrored(lambda: m.arm(16, 13.3, wool, 0.2, caps=(True, True)))
        m.trunk(22.6, 12.4, S.over(blue, (S.band(12.3, 13.3), border), (S.band(21.8, 22.7), border)), 0.46, caps=(True, True))
        m.skirt(12.4, 7.4, S.over(blue, (S.band(7.3, 8.4), border)), 0.48, 0.7, keep=lambda k, s: s != FRONT or k < 1)
        strap(m, S.leather(S.HIDE, 3, 0.48), True, 0.62, 0.7)
        belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.3, 0.74, 1, look)
        knife(m, -4.8, 3)
        bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.46), (S.every(S.every(S.band(14, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.5, 0.44)
        shoes()
        cape(m, S.over(blue, (S.band(3.4, 4.6), border)), 4.9, 3.6, S.cloth(S.SOOT, 0.8, 4, 0.4))
        mantle(m, wolf, 0.45, 21.6, look)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.48))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look)
        m.crown(30.6, {LEFT: 23.8, RIGHT: 23.8, BACK_L: 23.4, BACK_R: 23.4, BACK: 23.4}, S.mail(S.IRON, 4, 0.38), 0.62, cap=False, rows=(28, 25.4))
        beard_of_a_man()
        if look:
            braids(m, hue, 5, 18.5)
        helmet(m, iron, nasal=False, rim=S.metal(S.BRASS, 4, 0.48), tip=False)
        spectacles(m, iron)
        comb = S.metal(S.BRASS, 4, 0.5)
        m.box((-0.5, 33.25, -3.75), (0.5, 34.5, 3.75), comb, "head").box((-0.5, 30.5, 4.5), (0.5, 33.25, 5.1), comb, "head").box((-0.5, 28.5, -5.1), (0.5, 33.25, -4.5), comb, "head", small=True)
        return m
    if bow:
        # The wolf bow: under a white pelt, with its head for a cap.
        white = S.fur(WHITEFUR, seed, 0.5)
        mail(m, S.IRON, 5, 6.4, 16.2, 0.4)
        m.mirrored(lambda: m.arm(17, 13.3, blue, 0.26, caps=(True, True)))
        tunic(m, blue, 7.0, 0.42, 0.62, None, trim=border, split=True)
        m.trunk(22.4, 12.6, S.over(S.leather(S.DARKHIDE, seed, 0.44), (S.every(S.every(S.band(13, 22), 3), 3, 1, "up"), S.STEEL[6])), 0.56, caps=(True, True))
        belt(m, S.HIDE, S.BRASS, 12.0, 1.2, 0.78, 2, look)
        knife(m, 4.8, 3)
        bracers(m, S.over(S.leather(S.HIDE, 3, 0.46), (S.every(S.band(13, 17.4), 3, 1, "up"), S.STEEL[5])), 17.0, 13.5, 0.44)
        shoes()
        cape(m, white, 4.4, 5.6, S.leather(S.TANNED, 4, 0.4))
        quiver(m, look)
        hands(m, skin, look, S.leather(S.DARKHIDE, 4, 0.5))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, warpaint=[(S.stamp(("xxxxx", "x.x.x"), 0.5, 27.0, mirror=True, letter="x"), INK)])
        mantle(m, white, 0.4, 21.6, look)
        beard_of_a_man()
        beast_hood(m, white, (120, 180, 210))
        return m
    # Oathsworn: iron plates laced with blue, and a golden boar upon the helmet.
    plates = lamellar(S.IRON, SEA, seed, 0.52)
    gold = S.metal(S.BRASS, 4, 0.56)
    mail(m, S.IRON, 5, 4.8, 13.6, 0.38)
    m.trunk(22.8, 11.8, plates, 0.56, caps=(True, True))
    m.skirt(12.4, 6.4, plates, 0.6, 0.8, keep=lambda k, s: s != FRONT or k < 1)
    belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.4, 0.86, 1, look)
    strap(m, S.over(S.leather(S.HIDE, 3, 0.48), (S.every(S.band(0, 40), 4, 1, "up"), S.BRASS[5])), True, 0.76, 0.75)
    pauldrons(m, S.over(iron, (S.blots(0.0, 1, 1), iron)), 1.12, 3, rim=gold)
    bracers(m, S.over(iron, (S.band(13.5, 14.1), gold), (S.band(15.9, 16.6), gold)), 16.6, 13.5, 0.5)
    greaves(m, iron, rim=gold)
    boots(m, S.DARKHIDE, 4.6, wolf, 5)
    cape(m, S.fur(S.BEAR if look else S.WOLF, 8, 0.44), 5.1, 3.4, S.cloth(SEA, 0.8, 4, 0.4))
    mantle(m, S.fur(S.BEAR if look else S.WOLF, 8, 0.52), 0.7, 21.8, look, arms=False)
    hands(m, skin, look, S.metal(S.IRON, 6, 0.44))
    face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, scar=None if look else 1.0)
    m.crown(30.6, {LEFT: 23.8, RIGHT: 23.8, BACK_L: 23.4, BACK_R: 23.4, BACK: 23.4}, S.mail(S.IRON, 4, 0.38), 0.62, cap=False, rows=(28, 25.4))
    beard_of_a_man()
    if look:
        braids(m, hue, 5, 18.5, top=24.5)
    helmet(m, iron, nasal=False, rim=gold, cheeks=True)
    spectacles(m, gold)
    # The boar: snout over the brow, bristles down the back.
    m.box((-1, 33.5, -3.5), (1, 35.5, 2.5), gold, "head").box((-0.75, 33, 2.5), (0.75, 35, 4.75), gold, "head")
    m.box((-0.5, 32.75, 4.75), (0.5, 34, 6), S.over(gold, (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] > 33) & (p[..., 1] < 33.5), S.BRASS[1])), "head")
    m.box((-0.75, 30.75, -5.1), (0.75, 34.5, -3.5), gold, "head")
    m.mirrored(lambda: m.box((-1.1, 33, 4.5), (-0.6, 34.25, 5.25), S.even(S.BONE, 0.7), "head", small=True))
    m.mirrored(lambda: m.box((-1.25, 35, 1.25), (-0.5, 36.25, 2.25), gold, "head", small=True))
    # Bristles down its back.
    m.box((-0.25, 35.5, -3.25), (0.25, 36.75, 1), S.over(S.metal(S.BRASS, 4, 0.7), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(p[..., 2] / 0.5 + 1e-3).astype(int) % 2 == 0), S.BRASS[2])), "head")
    return m


# ---- Sarith: sun gold and white linen against the heat

def sarith(tier, bow, look, detail):
    seed = 480 + 10 * tier + 5 * bow + look
    m, skin, hue, eye = person("sarith", look, detail, tier, (LEAN if bow or tier == 1 else MAN, WARRIOR))
    white, sun = dyed(SAND, seed, 0.6, 1.2), dyed(SUN, seed, 0.5)
    hem = S.over(S.cloth(S.MADDER, 0.4, 3, 0.46), (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) + np.floor(np.abs(flat_around(p, s)) / 0.5).astype(int)) % 4 == 0, S.BRASS[6]))
    brocade = S.over(sun, (lambda p, s: ((np.floor(p[..., 1] / 0.5).astype(int) + np.floor(flat_around(p, s) / 0.5).astype(int)) % 8 == 0) & (np.floor(p[..., 1] / 0.5).astype(int) % 4 < 2), S.MADDER[3]), (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) % 8 == 4) & (np.floor(flat_around(p, s) / 0.5).astype(int) % 8 == 4), SAND[6]))
    brass = S.metal(S.BRASS, seed, 0.5)
    # Wide trousers, gathered above soft boots.
    pants = S.cloth([SAND, S.MADDER, S.NIGHT][tier - 1], 1.3, 8, 0.5, joints=(6,))
    m.trunk(13.2, 10.0, pants, 0.3, caps=(False, True))
    m.mirrored(lambda: m.leg(12.2, 4.0, pants, lambda y: 0.35 + 0.45 * np.exp(-((y - 6.2) / 1.8) ** 2), caps=(False, True)))
    boots(m, S.TANNED, 4.6, S.leather(S.MADDER, 3, 0.46), 2)
    # Their toes turn up.
    m.mirrored(lambda: m.box((-3, 0.25, 2.2), (-1, 1.25, 3.25), S.leather(S.TANNED, 3, 0.46), "foot_r").box((-2.5, 1, 2.75), (-1.5, 2, 3.4), S.leather(S.TANNED, 3, 0.56), "foot_r", small=True))

    def whiskers(long=0.6):
        if look == 0:
            beard(m, hue, seed, long, 0.96)

    if tier == 1 or bow and tier == 2:
        shirt(m, white, puff=0.5, grow=0.2)
        if bow:
            robe(m, white, hem, sleeves=False, low=4.0, flare=0.7, band=1.0)
            m.trunk(22.8, 12.4, S.over(S.leather(S.TANNED, seed, 0.5), (S.ahead(-0.75, 0.75, 12, 23), white), (S.every(S.band(12.4, 13.0), 2), S.BRASS[5])), 0.52, caps=(True, True))
            bracers(m, S.over(S.leather(S.HIDE, 3, 0.5), (S.every(S.band(13, 17), 3, 1, "up"), S.BRASS[4])), 16.8, 13.5, 0.44)
        else:
            quilt = S.over(S.quilt(SAND, seed, 0.56), (S.ahead(-0.5, 0.5, 6, 23), S.cloth(S.MADDER, 0.5, 3, 0.48)))
            m.trunk(23.6, 11.8, quilt, 0.44)
            m.skirt(12.2, 5.4, S.over(quilt, (S.band(5.3, 6.4), hem)), 0.48, 0.8, keep=lambda k, s: s != FRONT or k < 1)
            m.mirrored(lambda: m.arm(22.9, 17.6, S.over(quilt, (S.band(17.5, 18.4), hem)), 0.4, caps=(True, True)))
            bracers(m, S.leather(S.TANNED, 3, 0.46), 15.8, 13.5, 0.4)
        sash(m, [sun, S.cloth(S.MADDER, 1, 5, 0.48)][bow])
        knife(m, 4.7, 3)
        collar(m, white, 0.7, 22.6)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.5) if bow else None)
        face(m, skin, eye, hue, seed, woman=look == 1)
        if bow:
            quiver(m, look)
            veil(m, white)
        else:
            whiskers(1.0)
        if look and not bow:
            long_hair(m, hue, seed, braid=True, fringe=False)
        wound = [S.cloth(SAND, 1.5, 9, 0.62), S.cloth(SUN, 1.5, 9, 0.52)][(look + bow) % 2]
        if bow or not look:
            drape(m, wound)
        turban(m, wound, 0.9, jewel=(60, 150, 160) if bow else None)
        return m
    if bow:
        # The sun's own archers: brocade, scales of brass, a high turban around a helmet's point.
        shirt(m, white, puff=0.5, grow=0.2)
        robe(m, brocade, hem, sleeves=False, low=3.6, flare=0.75, band=1.2)
        scale = fish(S.BRASS, seed, 0.52)
        m.trunk(22.9, 12.4, scale, 0.54, caps=(True, True))
        m.mirrored(lambda: m.arm(22.9, 18.4, scale, 0.46, caps=(True, True)))
        sash(m, S.cloth(S.MADDER, 1, 5, 0.5))
        knife(m, 4.8, 3)
        bracers(m, S.over(brass, (S.band(13.5, 14.1), S.MADDER[3]), (S.band(16.1, 16.8), S.MADDER[3])), 16.8, 13.5, 0.46)
        cape(m, S.over(S.cloth(SAND, 1, 4, 0.6), (S.band(6.0, 7.2), hem)), 4.4, 6.0, S.cloth(SUN, 0.8, 4, 0.44))
        collar(m, brocade, 0.75, 22.4)
        quiver(m, look)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look)
        veil(m, S.cloth(SAND, 1.2, 9, 0.62))
        hat(m, [(3.5, 3.5, 32.5, 35), (2, 2, 35, 36), (1, 1, 36, 37), (0.4, 0.4, 37, 39)], brass)
        drape(m, S.cloth(SUN, 1.5, 9, 0.48))
        turban(m, S.cloth(SUN, 1.5, 9, 0.52), 0.55, jewel=(190, 40, 50))
        white_ = S.over(S.even(CHALK, 0.72), (S.band(37, 40), SUN[4]))
        m.box((-0.75, 32, 5.6), (0.75, 36, 5.9), white_, "head").box((-0.5, 36, 5.3), (0.5, 38, 5.6), white_, "head")
        return m
    plates = lamellar([S.STEEL, S.BRASS][tier - 2], [S.MADDER, SAND][tier - 2], seed, 0.5)
    shirt(m, white, puff=0.45, grow=0.2)
    mail(m, [S.STEEL, S.BRASS][tier - 2], 5, 6.0, 15.0, 0.42)
    if tier == 2:
        m.skirt(12.3, 4.6, S.over(sun, (S.band(4.5, 5.6), hem)), 0.4, 0.8, keep=lambda k, s: s != FRONT or k < 1)
        m.trunk(22.8, 12.2, plates, 0.5, caps=(True, True))
        m.skirt(12.4, 8.4, plates, 0.62, 0.7, keep=lambda k, s: s != FRONT or k < 1)
        disc = S.over(brass, (S.stamp((".xxxxxx.", "x......x", "x......x", "x......x", "x......x", "x......x", "x......x", ".xxxxxx."), -2, 21, letter="x"), S.BRASS[1]), (S.stamp((".xx.", "xxxx", "xxxx", ".xx."), -1, 20, letter="x"), S.MADDER[4]))
        m.box((-2, 17, m.front(0.4)), (2, 21, m.front(1.0)), disc, "chest")
        sash(m, S.cloth(S.MADDER, 1, 5, 0.48))
        pauldrons(m, S.metal(S.STEEL, 4, 0.48), 1.0, 2, rim=brass)
        bracers(m, S.over(S.metal(S.STEEL, 4, 0.48), (S.band(13.5, 14.1), brass), (S.band(15.9, 16.6), brass)), 16.6, 13.5, 0.46)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.48))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look)
        steel = S.over(S.metal(S.STEEL, seed, 0.5), (lambda p, s: (p[..., 1] > 31.8) & (np.floor(flat_around(p, s) + 0.5).astype(int) % 2 == 0), S.metal(S.STEEL, seed, 0.4)))
        coif(m, S.mail(S.STEEL, 5, 0.4))
        whiskers(1.6)
        hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 34), (2.25, 2.25, 34, 35), (1, 1, 35, 36), (0.4, 0.4, 36, 38.5)], steel)
        m.box((-0.5, 26, 4.3), (0.5, 30.5, 5.1), brass, "head")
        wrap = S.cloth([SAND, SUN][look], 1.5, 9, 0.6)
        hat(m, [(5.1, 5.1, 30.25, 31.75, 0.25, 0)], wrap)
        m.box((-3.5, 30.5, 4.8), (0, 32, 5.6), wrap, "head").box((-0.5, 31, 4.8), (2.5, 32.5, 5.6), wrap, "head", small=True)
        m.box((1, 25, -6), (3, 31.25, -5), wrap, "head").box((1.25, 20.5, -5.9), (2.75, 25.25, -5.2), wrap, "tail_1")
        return m
    # Immortals: nobody has ever seen one of their faces.
    gold = S.metal(S.BRASS, 4, 0.6)
    m.skirt(12.3, 3.2, S.over(white, (S.band(3.1, 4.6), hem)), 0.42, 0.9, keep=lambda k, s: s != FRONT or k < 1)
    m.trunk(22.9, 12.0, plates, 0.56, caps=(True, True))
    m.skirt(12.4, 7.0, plates, 0.66, 0.8, keep=lambda k, s: s != FRONT or k < 1)
    sash(m, S.cloth(S.MADDER, 1, 5, 0.5), y=11.7, grow=0.72)
    pauldrons(m, plates, 1.16, 3, rim=gold)
    bracers(m, S.over(gold, (S.every(S.band(14.4, 15.6), 3, 1), S.MADDER[3])), 16.8, 13.5, 0.5)
    greaves(m, gold, rim=S.BRASS[2])
    cape(m, S.over(S.cloth(CHALK, 1, 4, 0.6), (S.band(1.8, 3.6), hem)), 5.0, 2.0, S.cloth(S.MADDER, 0.8, 4, 0.44), None)
    shoulders(m, S.cloth(CHALK, 1, 4, 0.62), 0.2, 22.2)
    hands(m, skin, look, gold)
    buried_head(m)
    coif(m, S.mail(S.BRASS, 5, 0.42))
    lips = S.stamp((".xxxxxx.", "xxxxxxxx") if look == 0 else (".xx.", "xxxx"), -2.0 if look == 0 else -1.0, 25.5, letter="x")
    # Eyes of black glass under long brows; whoever is behind them is nobody's business.
    mask = S.over(gold, (S.stamp(("xxxxxx",), 0.5, 28.5, mirror=True, letter="x"), S.BRASS[2]), (S.stamp(("xxxx", "xxxx"), 1.0, 28.0, mirror=True, letter="x"), np.array([14, 9, 7.0])), (S.stamp(("x",), 1.5, 28.0, mirror=True, letter="x"), np.array([232, 226, 206.0])),
                  (S.stamp((".xxxxx", "xxx..."), 0.5, 30.0, mirror=True, letter="x"), S.BRASS[2]), (lips, S.BRASS[2]), (S.stamp(("xxxx",), 1.0, 27.0, mirror=True, letter="x"), S.BRASS[6]),
                  (lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 24.75) & (np.floor(p[..., 0] / 0.5).astype(int) % 2 == 0) & (look == 0), S.BRASS[2]))
    shell(m, mask)
    hat(m, [(4.7, 4.7, 30, 33), (3.5, 3.5, 33, 34.25), (2, 2, 34.25, 35.25), (0.75, 0.75, 35.25, 37)],
           S.over(gold, (lambda p, s: (p[..., 1] > 31.4) & (np.floor(flat_around(p, s) + 0.5).astype(int) % 2 == 0), S.metal(S.BRASS, 4, 0.46)), (S.every(S.band(30.5, 31.0), 3), S.MADDER[3])))
    for x, high in ((-4, 34.5), (-2, 36.5), (0, 38.5), (2, 36.5), (4, 34.5)):
        # Rays of the sun above the brow.
        m.box((x - 0.75, 31.25, 4.4), (x + 0.75, high - 1, 5.2), gold, "head").box((x - 0.4, high - 1, 4.5), (x + 0.4, high, 5.1), gold, "head", small=True)
    plume(m, S.hair(CHALK, 5, 0.6, 40), 3.0, 8.0, 1.0, (0, 34, -2))
    return m


# ---- Druhmar: green plaid, bronze and woad

def woad(kind):
    """Painted before every fight, never twice the same."""
    return [[(S.stamp(("xxxxx", ".....", "xxxx.", ".....", "xxx.."), 1.0, 26.5, mirror=True, letter="x"), INK), (S.ahead(-0.5, 0.5, 29, 32), INK)],
            # One half of the face; the eye looks out of it.
            [(lambda p, s: (s.n[2] > 0.5) & (p[..., 0] > 0) & ((p[..., 1] < 27) | (p[..., 1] > 28.5) | (p[..., 0] < 1) | (p[..., 0] > 3)) & ((p[..., 1] > 25.5) | (p[..., 0] > 1)), INK)],
            # A band across the eyes, its lower edge run.
            [(lambda p, s: (s.n[2] > 0.5) & (p[..., 1] < 29) & ((p[..., 1] > 28.5) | (p[..., 1] < 27) | (np.abs(p[..., 0]) < 1) | (np.abs(p[..., 0]) > 3)) & (p[..., 1] > 26.5 - 1.5 * (np.floor(np.abs(p[..., 0]) / 0.5).astype(int) % 3 == 2)), INK)],
            [(S.stamp(("x..x", "x..x", "x..x", "x..x", "x..."), 1.0, 27.0, mirror=True, letter="x"), INK), (S.ahead(-1, 1, 29.5, 30), INK)]][kind % 4]


def inked(skin, seed):
    """Rings and spirals of woad up the arms."""
    return S.over(S.flesh(skin, seed), (lambda p, s: (p[..., 1] > 15) & (np.abs((p[..., 1] * 0.8 + 0.7 * np.sin(p[..., 2] * 2.0 + p[..., 0])) % 2.2 - 1.1) < 0.25), INK))


def druhmar(tier, bow, look, detail):
    seed = 520 + 10 * tier + 5 * bow + look
    m, skin, hue, eye = person("druhmar", look, detail, tier, (LEAN if bow else BROAD if tier < 3 else dict(BROAD, shoulders=1.14, arms=1.2), WARRIOR))
    bronze, rim = S.metal(BRONZE, seed, 0.5), S.metal(BRONZE, 3, 0.7)
    check = plaid(GROVE, S.FOREST, S.OCHRE, seed, 0.5)
    rust = plaid(S.OCHRE, S.HIDE, GROVE, seed + 3, 0.46, 2.5)
    pelt = S.fur([S.BEAR, S.FOX][look], 5 + tier, 0.5)
    trousers(m, rust if tier < 3 else S.cloth(S.HIDE, 1, 6, 0.42, joints=(6,)), grow=0.18)

    def hair_and_beard(hat=False, long=1.6):
        if look == 0:
            beard(m, hue, seed, long, 1.08, forked=tier == 3, braided=tier > 1 and not bow)
            long_hair(m, hue, seed, 21, fringe=not hat, curtains=True)
        else:
            long_hair(m, hue, seed, braid=tier < 3, length=19.5, fringe=not hat)

    if not bow and tier == 1:
        # Bare arms, a length of the clan's cloth, and no fear worth mentioning.
        m.trunk(23.7, 11.5, S.cloth(S.LINEN, 1, 3, 0.5), 0.12)
        m.mirrored(lambda: m.arm(22.9, 12.9, inked(skin, seed), 0.0))
        m.trunk(22.6, 12.2, S.over(S.leather(S.HIDE, seed, 0.44), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1, 1, 13, 22), 3, axis="up"), S.TANNED[5])), 0.36, caps=(True, True))
        m.skirt(12.6, 6.2, check, 0.42, 0.8)
        m.mirrored(lambda: m.arm(20.2, 19.3, bronze, 0.22, caps=(True, True)))
        strap(m, check, True, 0.55, 1.35, 23.2, 13.2)
        fly(m, check, 2.5, 1.5, 7, 0.75)
        m.box((-3.75, 21.5, m.front(0.5)), (-2.25, 23, m.front(1.1)), rim, "chest", small=True)
        belt(m, S.HIDE, BRONZE, 12.2, 1.2, 0.6, 1, look)
        knife(m, -4.6, 3)
        bracers(m, S.over(S.leather(S.HIDE, 3, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[1])), 15.8, 13.4, 0.4)
        boots(m, S.HIDE, 4.6, pelt, seed, straps=2)
        torc(m, bronze)
        hands(m, skin, look)
        face(m, skin, eye, hue, seed, woman=look == 1, warpaint=woad(look), freckles=True)
        hair_and_beard()
        hat(m, [(4.65, 4.65, 29.5, 30.5)], S.over(S.leather(S.HIDE, 6, 0.46), (S.every(S.band(29.75, 30.25), 4), rim)))
        return m
    if not bow and tier == 2:
        shirt(m, check, puff=0.3, wrist=16.0)
        m.mirrored(lambda: m.arm(17.6, 12.9, inked(skin, seed), 0.0))
        m.skirt(12.6, 5.6, check, 0.42, 0.85)
        studs = S.over(S.leather(S.DARKHIDE, seed, 0.46), (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) % 4 == 0) & (np.floor(flat_around(p, s) / 0.5).astype(int) % 4 == 0), rim))
        m.trunk(22.9, 12.2, studs, 0.5, caps=(True, True))
        m.skirt(12.4, 9.0, studs, 0.62, 0.7)
        pauldrons(m, bronze, 1.0, 2, rim=rim)
        belt(m, S.HIDE, BRONZE, 12.0, 1.3, 0.76, 2, look)
        knife(m, -4.8, 3)
        bracers(m, S.over(bronze, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.4, 13.4, 0.42)
        boots(m, S.HIDE, 5.0, pelt, seed, straps=2)
        fly(m, check, -2.25, 1.75, 6, 1.0)
        torc(m, bronze)
        hands(m, skin, look)
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, warpaint=woad(2 + look))
        hair_and_beard(True, 2.2)
        # A bronze cap with a heron's wings.
        helmet(m, bronze, nasal=False, rim=rim)
        white = S.over(S.even(S.LINEN, 0.7), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor(p[..., 2] / 0.5 + 1e-3).astype(int) % 4 == 0), S.LINEN[3]), (lambda p, s: p[..., 2] < -4.5, S.LINEN[2]))
        # Three rows of feathers on either side, each reaching further back.
        for i, (y, a, b) in enumerate(((30.5, -2, 2), (32.5, -4, 1), (34.5, -6, -1))):
            m.mirrored(lambda i=i, y=y, a=a, b=b: m.box((-5.4 - 0.25 * i, y, a), (-4.75 - 0.25 * i, y + 2.25, b), white, "head", small=i == 1))
        return m
    if not bow:
        # Grovewardens go under antlers, and the wood goes with them.
        scale = fish(BRONZE, seed, 0.5)
        shirt(m, check, puff=0.3)
        m.skirt(12.6, 4.4, check, 0.42, 0.9)
        m.trunk(23.0, 12.0, scale, 0.52, caps=(True, True))
        m.skirt(12.4, 7.6, scale, 0.64, 0.75, keep=lambda k, s: s != FRONT or k < 1)
        belt(m, S.HIDE, BRONZE, 12.0, 1.4, 0.8, 1, look)
        pauldrons(m, bronze, 1.14, 3, rim=rim)
        ringed = S.over(bronze, (lambda p, s: np.floor(p[..., 1] / 0.5 + 1e-3).astype(int) % 4 == 0, S.tone(BRONZE, np.array(0.24))), (lambda p, s: np.floor(p[..., 1] / 0.5 + 1e-3).astype(int) % 4 == 1, rim))
        bracers(m, ringed, 16.8, 13.4, 0.5)
        greaves(m, ringed, rim=rim)
        boots(m, S.HIDE, 4.6, pelt, seed)
        cape(m, S.over(check, (S.band(2.6, 3.8), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 5.1, 2.8, S.fur(S.BEAR, 4, 0.36))
        leaf_mantle(m, seed)
        torc(m, S.metal(S.BRASS, 5, 0.6), 1.1)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.46))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, warpaint=woad(look))
        hair_and_beard(True, 3.0)
        helmet(m, bronze, nasal=look == 0, rim=rim, cheeks=True)
        antlers(m, 1.0, look)
        return m
    if tier == 2:
        green = dyed(GROVE, seed, 0.46)
        shirt(m, S.cloth(S.LINEN, 1, 3, 0.46, joints=(17,)), puff=0.3)
        tunic(m, patches(green, S.HIDE, 7 + look, 0.93), 6.6, 0.34, 0.65, green, 15.0, split=True)
        m.trunk(22.4, 12.6, S.over(S.leather(S.HIDE, seed, 0.44), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1]), (S.every(S.ahead(-1.0, 1.0, 14, 22.5), 3, axis="up"), S.TANNED[5])), 0.5, caps=(True, True))
        belt(m, S.DARKHIDE, BRONZE, 12.0, 1.0, 0.66, 2, look)
        knife(m, -4.5, look)
        bracers(m, S.over(S.leather(S.DARKHIDE, 3, 0.48), (S.every(S.band(13, 17), 3, 1, "up"), S.TANNED[4])), 17.0, 13.5, 0.4)
        boots(m, S.HIDE, 6.0, S.leather(S.DARKHIDE, 9, 0.5), look, straps=3)
        quiver(m, look)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
        face(m, skin, eye, hue, seed, woman=look == 1, warpaint=woad(3 - look), stubble=None if look else hue)
        if look == 0:
            beard(m, hue, seed, 0.9)
        cloak = leaves(seed)
        hood(m, cloak)
        cape(m, cloak, 4.4, 7.0)
        if look:
            m.crown(33, {FRONT: 30, FRONT_L: 28, FRONT_R: 29}, S.hair(hue, 3), 0.3, teeth=1.5, seed=4)
            braids(m, hue, 3, 19, top=24.5, ring=rim)
        return m
    # Greenbows: a coat of leaves, and the brow of a young stag.
    bronze_scale = fish(BRONZE, seed, 0.44)
    shirt(m, S.cloth(S.FOREST, 1, 3, 0.46, joints=(17,)), puff=0.3)
    tunic(m, S.over(dyed(GROVE, seed, 0.46), (S.band(6.0, 7.0), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 6.0, 0.36, 0.7, split=True)
    m.trunk(22.6, 12.4, bronze_scale, 0.5, caps=(True, True))
    belt(m, S.HIDE, BRONZE, 12.0, 1.2, 0.72, 2, look)
    knife(m, 4.8, look)
    bracers(m, S.over(bronze, (S.band(13.5, 14.1), rim), (S.band(16.2, 16.9), rim)), 17.0, 13.5, 0.42)
    boots(m, S.HIDE, 6.0, pelt, look, straps=3)
    quiver(m, look)
    cape(m, leaves(seed), 4.6, 4.6, S.cloth(S.HIDE, 0.8, 4, 0.36))
    leaf_mantle(m, seed)
    hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
    face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, warpaint=woad(2))
    if look == 0:
        beard(m, hue, seed, 1.6, braided=True)
    hood(m, foliage(seed + 1), mantle=False)
    antlers(m, 0.62, look, (3.5, 33.25, 1.5))
    return m


# ---- Celestine: purple and gold; the last who still march in step

def celestine(tier, bow, look, detail):
    seed = 560 + 10 * tier + 5 * bow + look
    m, skin, hue, eye = person("celestine", look, detail, tier, (LEAN if bow else MAN if tier < 3 else BROAD, WARRIOR))
    purple, chalk = dyed(PURPLE, seed, 0.5), dyed(CHALK, seed, 0.6)
    gold, steel = S.metal(S.BRASS, seed, 0.56), S.metal(S.STEEL, seed, 0.5)
    bronze = S.metal(BRONZE, seed, 0.52)
    trim = S.over(S.cloth(PURPLE, 0.4, 3, 0.5), (S.every(S.band(0, 40), 3), S.BRASS[5]))
    star = lambda p, s: (S._hash(np.floor(p[..., 0] / 0.5).astype(int), np.floor(p[..., 1] / 0.5).astype(int), np.floor(p[..., 2] / 0.5).astype(int), 9) > 0.985)  # noqa: E731

    def sandals():
        m.mirrored(lambda: m.leg(12.2, 1.5, S.flesh(skin, 3), 0.0))
        laces = S.over(S.flesh(skin, 3), (lambda p, s: ((p[..., 1] + 0.5 * np.abs(p[..., 0] + 2.05)) % 1.5) < 0.6, S.leather(S.HIDE, 3, 0.5)))
        m.mirrored(lambda: m.leg(6.2, 1.7, laces, 0.14, caps=(True, True)))
        boots(m, S.HIDE, 1.6, seed=3)

    m.trunk(13.2, 10.0, S.cloth(S.WINE, 0.8, 4, 0.4), 0.12, caps=(False, True))
    if bow:
        trousers(m, S.cloth(S.WINE if tier == 2 else S.NIGHT, 1, 6, 0.44, joints=(6,)))
        shirt(m, chalk, puff=0.35)
        if tier == 2:
            tunic(m, purple, 6.4, 0.36, 0.7, None, trim=trim)
            m.trunk(22.6, 12.4, S.over(S.leather(S.TANNED, seed, 0.46), (S.band(12.3, 13.0), S.BRASS[4]), (S.band(21.9, 22.7), S.BRASS[4])), 0.5, caps=(True, True))
            straps_below(m, strips(S.TANNED, S.BRASS[6], seed), 8.0, 0.56)
            boots(m, S.HIDE, 5.6, S.leather(S.TANNED, 9, 0.5), look, straps=3)
        else:
            tunic(m, S.over(dyed(S.NIGHT, seed, 0.5), (star, S.BRASS[6])), 5.4, 0.36, 0.8, None, trim=S.cloth(S.BRASS, 0.3, 3, 0.52))
            scale = fish(S.BRASS, seed, 0.52)
            m.trunk(22.8, 12.2, scale, 0.54, caps=(True, True))
            m.mirrored(lambda: m.arm(22.9, 18.8, scale, 0.46, caps=(True, True)))
            straps_below(m, strips(S.NIGHT, S.BRASS[6], seed), 7.6, 0.6)
            boots(m, S.DARKHIDE, 5.6, S.metal(S.BRASS, 9, 0.5), look)
            cape(m, S.over(dyed(S.NIGHT, seed, 0.44), (star, np.array([250, 240, 200.0])), (S.band(4.4, 5.6), S.cloth(S.BRASS, 0.3, 3, 0.52))), 4.7, 4.5, S.cloth(PURPLE, 0.8, 4, 0.44))
        belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.1, 0.78, 1, look)
        knife(m, -4.7, 3)
        bracers(m, S.over(S.leather(S.HIDE, 3, 0.48), (S.every(S.band(13, 17.4), 3, 1, "up"), S.BRASS[4])) if tier == 2 else S.over(gold, (S.band(15, 15.5), S.NIGHT[3])), 17.0, 13.5, 0.44)
        quiver(m, look)
        hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
        face(m, skin, eye, hue, seed, woman=look == 1, stubble=None if look else hue)
        if look:
            long_hair(m, hue, seed, tied=True, fringe=tier == 2)
        else:
            short_hair(m, hue, seed, hat=tier == 3)
        if tier == 2:
            # A band across the brow, and a scarf in the crown's colour.
            hat(m, [(4.75, 4.75, 29.5, 30.5)], S.over(bronze, (S.ahead(-0.5, 0.5, 29.5, 30.5), np.array([150, 90, 200.0]))))
            m.trunk(24.8, 22.8, purple, lambda y: 0.75 + 0.4 * (y - 23), caps=(True, True), extra=(23.8,))
            m.box((-3, 18.5, m.front(0.5)), (-1.25, 23, m.front(1.0)), S.over(purple, (S.band(18.5, 19), S.BRASS[5])), "chest")
        else:
            helmet(m, gold, nasal=False, rim=S.metal(S.STEEL, 3, 0.6))
            neck_guard(m, gold, 25.4, 1.2)
            # A star of eight points over the brow.
            star_ = S.stamp((".....x.....", ".....x.....", ".x...x...x.", "..x.xxx.x..", "...xxxxx...", "xxxxxxxxxxx", "...xxxxx...", "..x.xxx.x..", ".x...x...x.", ".....x.....", ".....x....."), -2.75, 35.5, letter="x")
            m.box((-2.75, 30, 4.8), (2.75, 35.5, 5.2), S.cut(S.metal(CHALK, 3, 0.7), lambda p, s: (abs(s.n[2]) < 0.5) | ~star_(p, s)), "head")
            plume(m, S.hair(CHALK, 5, 0.6, 40), 2.4, 6.0, 0.9)
        return m
    if tier == 1:
        shirt(m, chalk, puff=0.0, wrist=17.6, grow=0.24)
        m.mirrored(lambda: m.arm(18.4, 12.9, S.flesh(skin, 5), 0.0))
        quilt = S.quilt(CHALK, seed, 0.56)
        sandals()
        m.skirt(12.4, 6.4, S.over(chalk, (S.band(6.3, 7.4), trim)), 0.36, 0.8)
        m.trunk(23.4, 12.0, quilt, 0.42)
        m.trunk(20.4, 13.4, S.over(S.leather(S.HIDE, seed, 0.46), (S.every(S.every(S.band(13, 20), 3), 3, 1, "up"), S.BRASS[5])), 0.62, caps=(True, True))
        shoulder_straps(m, S.leather(S.HIDE, 4, 0.5), 2, 3.25, 19.5, 0.62)
        belt(m, S.HIDE, S.BRASS, 12.2, 1.1, 0.72, 1, look)
        m.trunk(24.8, 22.8, purple, lambda y: 0.7 + 0.4 * (y - 23), caps=(True, True), extra=(23.8,))
        bracers(m, S.leather(S.HIDE, 3, 0.48), 16.0, 13.4, 0.3)
        hands(m, skin, look)
        face(m, skin, eye, hue, seed, woman=look == 1, stubble=None if look else hue)
        if look:
            long_hair(m, hue, seed, tied=True, fringe=False)
        helmet(m, steel, nasal=False, rim=bronze)
        cheek_plates(m, steel, bronze)
        neck_guard(m, steel)
        return m
    shirt(m, purple, puff=0.0, wrist=17.2, grow=0.26)
    m.mirrored(lambda: m.arm(18.2, 12.9, S.flesh(skin, 5), 0.0))
    sandals()
    if tier == 2:
        m.skirt(12.4, 5.6, S.over(purple, (S.band(5.5, 6.6), S.cloth(S.BRASS, 0.3, 3, 0.52))), 0.36, 0.8)
        straps_below(m, strips(S.HIDE, S.BRASS[6], seed), 7.6, 0.5)
        bands(m, steel, 22.2, 13.0, 6, 0.4, S.BRASS[5])
        shoulder_straps(m, S.over(steel, (S.band(20, 20.5), S.BRASS[5])), 1.75, 3.75, 20, 0.6, 0.45)
        pauldrons(m, steel, 1.02, 3, rim=S.metal(S.STEEL, 3, 0.7))
        belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.2, 0.76, 0, look)
        knife(m, -4.7, 3)
        bracers(m, S.leather(S.HIDE, 3, 0.48), 16.0, 13.4, 0.32)
        greaves(m, bronze, rim=S.metal(BRONZE, 3, 0.72))
        hands(m, skin, look)
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look)
        m.trunk(24.4, 23.0, S.cloth(S.WINE, 0.8, 3, 0.48), 0.62, caps=(True, True))
        if look:
            long_hair(m, hue, seed, tied=True, fringe=False)
        helmet(m, bronze, nasal=False, rim=S.metal(S.BRASS, 4, 0.6))
        cheek_plates(m, bronze, S.metal(S.BRASS, 4, 0.66))
        neck_guard(m, bronze)
        crest(m, S.hair(PURPLE, 5, 0.52, 40), S.metal(S.BRASS, 4, 0.5))
        return m
    # Praetorians: a stronger man's chest in gold, a crest from ear to ear.
    m.skirt(12.4, 5.0, S.over(purple, (S.band(4.9, 6.2), S.cloth(S.BRASS, 0.3, 3, 0.54))), 0.36, 0.85)
    straps_below(m, strips(S.LINEN, S.BRASS[5], seed), 7.2, 0.52)
    muscle = S.over(gold, (S.stamp(("xxxxx....", "x...xxxxx"), 0.0, 19.2, mirror=True, letter="x"), S.BRASS[2]), (S.ahead(-0.25, 0.25, 13.6, 19.0), S.BRASS[2]), (S.ahead(-2.0, 2.0, 16.9, 17.4), S.BRASS[2]), (S.ahead(-1.9, 1.9, 15.2, 15.7), S.BRASS[2]),
                    (S.stamp(("x..x..x", ".x.x.x.", "..xxx..", "xxx.xxx", "..xxx..", ".x.x.x.", "x..x..x"), -1.75, 22.5, letter="x"), np.array([90, 52, 128.0])))
    cuirass(m, muscle, S.metal(S.BRASS, 3, 0.74), 13.0, 0.0)
    belt(m, S.WINE, S.BRASS, 12.4, 1.0, 0.86, 0, look, tail=False)
    pauldrons(m, gold, 1.14, 3, rim=S.metal(PURPLE, 3, 0.5))
    bracers(m, S.over(gold, (S.band(13.5, 14.1), S.BRASS[6]), (S.band(15.9, 16.6), S.BRASS[6]), (S.band(14.7, 15.2), PURPLE[3])), 16.6, 13.4, 0.44)
    greaves(m, gold, rim=S.metal(PURPLE, 3, 0.5))
    cape(m, S.over(S.cloth(PURPLE, 1, 4, 0.52), (S.band(1.8, 3.4), THREAD), (star, S.BRASS[5])), 5.2, 2.0, S.cloth(CHALK, 0.8, 4, 0.5))
    m.mirrored(lambda: m.box((-3.7, 21.8, 2.5), (-2.2, 23.2, 3.7), S.over(gold, (S.band(22.2, 22.8), np.array([150, 90, 200.0]))), "chest", cut=0.36, small=True))
    hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
    face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look)
    if look:
        long_hair(m, hue, seed, tied=True, fringe=False)
    m.trunk(24.4, 23.0, purple, 0.62, caps=(True, True))
    helmet(m, gold, nasal=False, rim=S.metal(S.BRASS, 4, 0.72))
    cheek_plates(m, gold, S.metal(S.BRASS, 4, 0.74))
    neck_guard(m, gold)
    crest(m, S.hair(PURPLE, 5, 0.54, 40), S.metal(S.BRASS, 4, 0.46), across=True, tall=3.0)
    return m


# ---- Grael: black steel and rust red

def grael(tier, bow, look, detail):
    seed = 600 + 10 * tier + 5 * bow + look
    m, skin, hue, eye = person("grael", look, detail, tier, (LEAN if bow else MAN if tier == 1 else BROAD, WARRIOR))
    black, edge = S.metal(JET, seed, 0.46, polish=1.3), S.metal(JET, 3, 0.74)
    red, dark = dyed(RUSTRED, seed, 0.48), dyed(JET, seed, 0.44)
    bear = S.fur(S.BEAR, 5 + tier, 0.46)
    trousers(m, S.cloth(S.SOOT, 1, 6, 0.4, joints=(6,)))
    if bow:
        # Long coats, wide hats and very little talk.
        shirt(m, S.cloth(S.LINEN, 1, 3, 0.4, joints=(17,)), puff=0.2)
        coat = S.over([red, dark][tier - 2], (S.ahead(-0.5, 0.5, 2, 23), JET[1]), (S.every(S.ahead(-1.25, 1.25, 12.5, 22.4), 4, axis="up"), [S.IRON, S.BRASS][tier - 2][5]))
        lining = [dark, red][tier - 2]
        m.trunk(23.4, 11.8, coat, 0.42)
        m.skirt(12.2, 3.2, S.over(coat, (S.band(3.1, 4.0), lining)), 0.46, 1.0, keep=lambda k, s: s != FRONT or k < 1, inside=lining)
        m.mirrored(lambda: m.arm(22.9, 14.0, S.over(coat, (S.band(13.9, 15.2), lining)), lambda y: 0.36 + 0.16 * (y < 15.3), caps=(True, True)))
        belt(m, S.DARKHIDE, S.IRON, 12.0, 1.2, 0.64, 2, look)
        knife(m, -4.7, 3)
        boots(m, S.DARKHIDE, 6.0, S.leather(S.HIDE, 9, 0.44), look, straps=2)
        if tier == 3:
            cuirass(m, black, edge, 14.6)
            pauldrons(m, black, 0.98, 3, right=False, rim=edge)
            cape(m, S.over(red, (S.band(5.0, 6.0), dark)), 4.5, 5.0, S.cloth(S.SOOT, 0.8, 4, 0.36))
        else:
            strap(m, S.over(S.leather(S.DARKHIDE, 3, 0.5), (S.every(S.band(0, 40), 5, 2, "up"), S.BRASS[3])), True, 0.6, 0.8)
        bracers(m, S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.IRON[5])), 15.8, 13.5, 0.5)
        quiver(m, look)
        hands(m, skin, look, S.leather(S.DARKHIDE, 4, 0.46))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, stubble=None if look else hue, scar=2.0 if tier == 3 and look else None)
        if look:
            long_hair(m, hue, seed, braid=tier == 2, length=20, fringe=False)
        else:
            long_hair(m, hue, seed, 22.6, fringe=False)
            if tier == 2:
                beard(m, hue, seed, 0.6)
        scarf = S.cloth([JET, RUSTRED][tier - 2], 1.3, 9, 0.46)
        if tier == 3:
            veil(m, scarf)
        m.trunk(24.8, 22.8, scarf, lambda y: 0.8 + 0.4 * (y - 23), caps=(True, True), extra=(23.8,))
        m.box((-2.75, 20, m.back(1.9)), (-1, 24.25, m.back(1.1)), scarf, "chest").box((-2.5, 17, m.back(1.85)), (-1.25, 20, m.back(1.25)), scarf, "tail_1")
        felt_hat(m, S.cloth([S.HIDE, JET][tier - 2], 0.6, 5, 0.42), S.cloth([RUSTRED, RUSTRED][tier - 2], 0.5, 3, 0.52), [-1, 1][look], [6.5, 7.0][tier - 2])
        k = [1, -1][look]
        plume_ = S.over(S.even(RUSTRED, 0.6), (lambda p, s: p[..., 2] < -4.4, JET[2])) if tier == 3 else S.over(S.even(S.WOLF, 0.6), (S.blots(0.4, 0.8, 4), S.WOLF[1]))
        feather(m, plume_, k, 0.0, 35 + tier)
        if tier == 3:
            feather(m, S.even(JET, 0.5), k, 1.5, 36, small=True)
        return m
    if tier == 1:
        # The march gives its people a coat, one plate and a direction.
        quilt = S.quilt(S.SOOT, seed, 0.56)
        m.trunk(23.6, 11.8, S.over(quilt, (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.IRON[5])), 0.42)
        m.skirt(12.2, 6.0, quilt, 0.46, 0.75, keep=lambda k, s: s != FRONT or k < 1)
        m.mirrored(lambda: m.arm(22.9, 13.8, quilt, 0.36, caps=(True, True)))
        strap(m, S.over(red, (S.every(S.band(0, 40), 6, 1, "up"), RUSTRED[2])), True, 0.64, 1.1)
        plate = S.metal(S.IRON, 9, 0.44, rust=0.5, dents=1.3)
        m.box((-2.0, 17.5, m.front(0.6)), (2.0, 21.5, m.front(1.3)), S.over(plate, (S.stamp(("x......x", "........", "........", "........", "........", "........", ".......", "x......x"), -2.0, 21.5, letter="x"), S.IRON[6])), "chest")
        pauldrons(m, plate, 1.06, 2, right=False)
        belt(m, S.DARKHIDE, S.IRON, 12.0, 1.2, 0.7, 1, look)
        knife(m, -4.7, 3)
        boots(m, S.DARKHIDE, 5.0, bear, seed, straps=2)
        hands(m, skin, look, S.leather(S.DARKHIDE, 4, 0.46))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, stubble=None if look else hue)
        if look:
            long_hair(m, hue, seed, braid=True, fringe=False)
        else:
            beard(m, hue, seed, 1.0)
            short_hair(m, hue, seed, nape=24.6, hat=True)
        m.trunk(24.4, 23.0, red, 0.66, caps=(True, True))
        hide = S.leather(S.DARKHIDE, 5, 0.46)
        hat(m, [(4.5, 4.5, 31.5, 34), (3, 3, 34, 35, 0, -0.5)], hide)
        hat(m, [(5.2, 5.2, 30, 32)], bear)
        m.mirrored(lambda: m.box((-5.1, 25.5, -2), (-4.1, 30.25, 1.5), S.cut(bear, m.bitten({side: 25.5 for side in range(8)}, 1.0, 3)), "head"))
        return m
    rings = mail(m, JET, 5, 6.0, 13.6, 0.52)
    if tier == 2:
        coat = S.over(red, (S.ahead(-0.5, 0.5, 4, 23), JET[2]), (S.band(5.0, 6.0), dark))
        m.trunk(23.3, 11.8, coat, 0.46)
        m.skirt(12.2, 5.0, coat, 0.5, 0.8, keep=lambda k, s: s != FRONT or k < 1, inside=dark)
        cuirass(m, black, edge, 15.6)
        belt(m, S.DARKHIDE, S.IRON, 12.2, 1.2, 0.74, 1, look)
        belt(m, S.DARKHIDE, S.IRON, 10.9, 0.9, 0.9, 0, 4, tail=False)
        knife(m, -4.9, 3)
        pauldrons(m, black, 1.06, 3, rim=edge)
        bracers(m, S.over(black, (S.band(13.5, 14.1), edge), (S.band(15.7, 16.4), edge)), 16.4, 13.5, 0.48)
        greaves(m, black, rim=edge)
        boots(m, S.DARKHIDE, 4.6, S.leather(S.HIDE, 3, 0.4), 5)
        hands(m, skin, look, S.leather(S.DARKHIDE, 4, 0.44))
        face(m, skin, eye, hue, seed, woman=look == 1, grim=1 - look, scar=-2.0 if look else None, stubble=None if look else hue)
        short_hair(m, hue, seed, hat=True)
        if look == 0:
            beard(m, hue, seed, 0.7)
        m.trunk(24.8, 22.6, rings, 0.7, caps=(True, True), extra=(23.8,))
        sallet(m, black, edge)
        return m
    # Blackguards: nothing shows but the slit, and that is only darkness too.
    glint = S.metal(S.BRASS, 3, 0.44, rust=0.3)
    m.skirt(12.4, 4.2, S.over(red, (S.band(4.1, 5.4), dark)), 0.46, 0.85, keep=lambda k, s: s != FRONT or k < 1, inside=dark)
    cuirass(m, S.over(black, (S.stamp((".x...x.", "xx...xx", "xxx.xxx", ".xxxxx.", "..xxx..", "...x..."), -1.75, 20.8, letter="x"), RUSTRED[4])), edge, 13.2, 0.8)
    tassets(m, black, rim=edge)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.3, 0.86, 0, look)
    pauldrons(m, black, 1.26, 3, rim=edge)
    # Spikes on the shoulders.
    m.mirrored(lambda: [m.box((-6.25 - 1.25 * i, 25.25, 0.25 - 1.25 * i), (-5.5 - 1.25 * i, 27.5 - 0.5 * i, 1 - 1.25 * i), edge, "arm_r", small=i == 1) for i in range(3)])
    m.mirrored(lambda: m.arm(20.4, 17.8, black, 0.46, caps=(True, True)))
    m.mirrored(lambda: m.box((-6.5, 16.5, -3.75), (-5.5, 17.5, -2.25), edge, [("arm_r", 0.5), ("forearm_r", 0.5)], small=True))
    bracers(m, S.over(black, (S.band(13.5, 14.1), edge), (S.band(16.0, 16.7), edge)), 16.7, 13.5, 0.54)
    m.mirrored(lambda: m.leg(10.6, 7.0, black, 0.42, caps=(True, True)))
    greaves(m, black, rim=edge)
    boots(m, S.DARKHIDE, 4, seed=5, metal=black)
    cape(m, S.over(S.cloth([RUSTRED, JET][look], 1.1, 4, 0.46), (S.band(1.8, 3.2), [dark, red][look])), 5.2, 2.0, S.cloth(S.SOOT, 0.8, 4, 0.34), None)
    mantle(m, S.fur(S.BLACK_HAIR, 4, 0.5), 0.3, 22.4, look)
    hands(m, skin, look, black)
    buried_head(m)
    m.trunk(24.8, 22.6, rings, 0.8, caps=(True, True), extra=(23.8,))
    sallet(m, black, edge if look == 0 else glint, visor=black)
    plume(m, S.hair([RUSTRED, S.WOLF][look], 5, 0.52, 40), 3.5, 8, 1, (0, 34.25, -1))
    return m


# ---- companions

def brannoc(look, detail=1):
    """A very large man with shavings in his beard."""
    m = Body(detail, **dict(BROAD, shoulders=1.18, chest=1.18, waist=1.14, arms=1.32, legs=1.16, depth=1.12, jaw=1.1))
    hue, skin = S.RED_HAIR, S.SKIN
    check = plaid(GROVE, S.FOREST, S.OCHRE, 700, 0.5)
    bear, bronze = S.fur(S.BEAR, 4, 0.5), S.metal(BRONZE, 5, 0.54)
    trousers(m, patches(S.cloth(S.HIDE, 1.1, 8, 0.44, joints=(6,)), S.WOOL, 5, 0.9), grow=0.2)
    m.trunk(23.7, 11.5, check, 0.24)
    m.mirrored(lambda: m.arm(22.9, 12.9, inked(skin, 11), 0.0))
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
    pattern = S.over(silk, (lambda p, s: ((np.floor(p[..., 1] / 0.5).astype(int) + np.floor(flat_around(p, s) / 0.5).astype(int)) % 7 == 0) & (np.floor(p[..., 1] / 0.5).astype(int) % 3 == 0), S.MADDER[3]))
    night = dyed(S.NIGHT, 722, 0.52)
    hem = S.over(S.cloth(S.BRASS, 0.4, 3, 0.54), (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) + np.floor(np.abs(flat_around(p, s)) / 0.5).astype(int)) % 3 == 0, S.NIGHT[2]))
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
    scarf = S.over(S.cloth(SUN, 1.2, 9, 0.52), (lambda p, s: (abs(s.n[1]) < 0.5) & (np.floor(p[..., 1] / 0.5).astype(int) % 5 == 0), S.MADDER[3]))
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


# ---- who there is

ROLES = {"brannoc": (brannoc, 1), "esmeray": (esmeray, 1), "evander": (evander, 1)}
for _people, _names in ((ostrane, (None, None, "knight", "bowman", "longbowman")), (vaelmark, ("bondi", "huscarl", "oathsworn", "hunter", "wolfbow")),
                        (sarith, ("guardsman", "ghulam", "immortal", "archer", "sunbow")), (druhmar, ("clansman", "warrior", "grovewarden", "forester", "greenbow")),
                        (celestine, ("auxiliary", "legionary", "praetorian", "sagittary", "starbow")), (grael, ("marcher", "reaver", "blackguard", "jaeger", "marksman"))):
    for (_tier, _bow), _name in zip(((1, False), (2, False), (3, False), (2, True), (3, True)), _names):
        if _name:
            ROLES[f"{_people.__name__}_{_name}"] = (lambda look, detail=1, a=_people, t=_tier, b=_bow: a(t, b, look, detail), 2)
