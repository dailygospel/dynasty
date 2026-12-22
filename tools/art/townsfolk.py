"""The people of the Ostrane and those who lie under it: everybody `people.py` dresses beyond outlaws and farmhands, and the
wanderer whom the player walks as. Each look is a recipe over people.py's bodies and clothes."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Ring, mix
from people import (BLUE, BROAD, DARK, GIANT, GREEN, HAZEL, LEAN, MAN, MATRON, PALE_BLUE, STOUT, WOMAN, Body, along, apron, beard, belt, boots, bracers, cap,
                    cape, coif, cuirass, face, greaves, hands, helmet, hood, kettle_hat, knife, long_hair, patches, pauldrons, quiver, ragged, shirt, short_hair,
                    shoulders, smooth, strap, tassets, trousers, trunk_bones, tunic)

GOLD = S.metal(S.BRASS, 3, 0.5)


def wheat(x=0.0, y=20.6, colour=None):
    """An ear of wheat, the badge of Ostrane."""
    rows = ("...x...", ".x.x.x.", ".xxxxx.", "x.xxx.x", "xx.x.xx", ".xxxxx.", "..xxx..", "...x...", "...x...", "...x...")
    return S.stamp(rows, x - 1.75, y, letter="x"), colour or S.even(S.BRASS, 0.7)


def surcoat(m, left, right, seed=0, low=5.6, badge=True, grow=0.52, sleeveless=True):
    """Parted in two colours over whatever protects the body."""
    a, b = S.cloth(left, 1, seed, 0.48), S.cloth(right, 1, seed + 1, 0.52)
    p = S.over(a, (lambda q, s: q[..., 0] >= 0, b), (S.band(low - 0.1, low + 0.7), S.even(S.BRASS, 0.5)))
    if badge:
        p = S.over(p, wheat())
    m.trunk(23.3, 11.8, p, grow)
    m.skirt(12.2, low, p, grow + 0.02, 0.7, keep=lambda k, s: s != FRONT or k < 1)
    return m


def robe(m, paint, trim=None, sleeves=True, grow=0.4, low=0.9, flare=0.62, wide=1.0, band=1.4):
    """Down to the feet, with sleeves that open towards the hand."""
    p = S.over(paint, (S.band(low - 0.1, low + band), trim)) if trim is not None else paint
    m.trunk(23.7, 11.8, p, grow)
    m.skirt(12.3, low, p, grow + 0.02, flare)
    if sleeves:
        cuff = S.over(paint, (S.band(13.0, 14.0), trim)) if trim is not None else paint
        flareout = lambda y: grow * 0.7 + wide * 0.95 * smooth((18.5 - y) / 5.2)  # noqa: E731
        m.mirrored(lambda: m.arm(22.9, 13.1, cuff, flareout, caps=(True, False), hang=0.5 * wide))
        m.mirrored(lambda: m.arm(14.2, 13.15, lambda q, s: paint(q, s) * 0.3, lambda y: flareout(y) - 0.12, caps=(True, True), hang=0.5 * wide))
    return m


def stole(m, paint, low=5.5, wide=1.1, grow=0.62, x=1.35):
    """Two bands from the neck down the front."""
    def one():
        pts, bones = [], []
        for y in (23.4, 21.5, 18.5, 15, 12.2, 9, low):
            a, b, z = along(m.trunk_outline, max(y, 11.4))
            t = max(0.0, (12 - y) / 6)
            pts.append((-x - (0.7 if y > 23 else 0), y, z + b + grow + 0.72 * t + (-0.5 if y > 23 else 0.08)))
            k = smooth((12.2 - y) / 5.5) * 0.92
            bones.append([("hips", 1 - k), ("leg_r", k)] if y < 12.2 else trunk_bones(y))
        m.lock(pts, [wide * 0.72] * len(pts), paint, bones, 0.16)
    return m.mirrored(one)


def collar(m, paint, grow=0.8, low=22.2):
    m.trunk(24.4, low, paint, lambda y: grow + 0.32 * (24.4 - y), caps=(True, True), extra=(23.4,))
    return m


def merchant(look, detail=1):
    """Good cloth, better fur, and a purse on either side."""
    m = Body(detail, **[STOUT, WOMAN][look])
    skin, hue = [S.TAN, S.SKIN][look], [S.BROWN_HAIR, S.RED_HAIR][look]
    main = S.cloth([S.WINE, S.FOREST][look], 1, 50 + look, 0.5, joints=(17,))
    gold = S.even(S.BRASS, 0.56)
    diaper = S.over(main, (lambda p, s: ((np.floor(p[..., 1] / 0.5).astype(int) + np.floor((p[..., 0] + p[..., 2]) / 0.5).astype(int)) % 6 == 0) & ((np.floor(p[..., 1] / 0.5).astype(int) - np.floor((p[..., 0] - p[..., 2]) / 0.5).astype(int)) % 6 == 0), gold))
    pelt = S.fur([S.BEAR, S.FOX][look], 7, 0.52)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.62, joints=(17,)))
    if look == 0:
        trousers(m, S.cloth(S.NIGHT, 0.8, 5, 0.46, joints=(6,)))
        tunic(m, S.over(diaper, (S.ahead(-0.5, 0.5, 5, 23), gold)), 5.2, 0.4, 0.9, main, 14.6, S.cloth(S.BRASS, 0.3, 3, 0.48))
        m.mirrored(lambda: m.arm(22.9, 17.6, main, lambda y: 0.5 + 0.35 * np.sin((y - 17.6) * 0.6), caps=(True, True)))
        boots(m, S.DARKHIDE, 5.2, S.leather(S.HIDE, 3, 0.56), 2)
    else:
        m.mirrored(lambda: m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4), 0.05))
        robe(m, diaper, S.cloth(S.BRASS, 0.3, 3, 0.48), wide=0.7)
        m.trunk(22.4, 14.2, S.over(S.cloth(S.OCHRE, 0.7, 4, 0.5), (S.every(S.ahead(-0.5, 0.5, 14, 22.4), 2, axis="up"), S.FOREST[1])), 0.52, keep=lambda k, s: s == FRONT)
        boots(m, S.HIDE, 2.2, seed=3)
    belt(m, S.DARKHIDE, S.BRASS, 12.5, 1.2, 0.62, 2, 4)
    m.lock([(-2.4, 23.6, 1.9), (-2.7, 21.6, 3.3), (-2.6, 18.8, 3.7 + 0.4 * (look == 0))], [1.1, 1.15, 0.8], pelt, "chest", 0.55, cut=0.3)
    m.lock([(2.4, 23.6, 1.9), (2.7, 21.6, 3.3), (2.6, 18.8, 3.7 + 0.4 * (look == 0))], [1.1, 1.15, 0.8], pelt, "chest", 0.55, cut=0.3)
    collar(m, pelt, 0.65, 22.6)
    m.lock([(-1.9, 23.2, 3.0), (-1.2, 21.0, 4.1), (0, 19.9, 4.35), (1.2, 21.0, 4.1), (1.9, 23.2, 3.0)], [0.26] * 5, GOLD, "chest", 0.8, small=True, side=(0, 0, 1))
    m.box((-0.6, 18.9, 4.0), (0.6, 20.1, 4.75), S.over(GOLD, (S.ahead(-0.5, 0.5, 19.2, 19.8), np.array([180, 34, 44.0]))), "chest", cut=0.3)
    hands(m, skin, look)
    if look == 0:
        face(m, skin, DARK, hue, 51, smile=True)
        beard(m, hue, 52, 1.0, 1.1)
        short_hair(m, hue, 53, nape=24.8, hat=True)
    else:
        face(m, skin, GREEN, hue, 54, woman=True, smile=True)
        long_hair(m, hue, 55, 20.5, fringe=False)
    felt = S.cloth([S.WINE, S.MADDER][look], 0.8, 9, 0.5)
    cap(m, felt, S.over(S.even(S.BRASS, 0.5), (S.every(S.band(30.6, 31.1), 3), S.even(S.WINE, 0.4))), slouch=[1.0, -1.2][look])
    k = [1, -1][look]
    m.lock([(3.8 * k, 31.6, 1.4), (4.6 * k, 34.0, 0.2), (4.7 * k, 35.6, -2.6), (4.0 * k, 35.4, -5.2)], [0.35, 0.9, 0.85, 0.08], S.over(S.even(S.LINEN, 0.7), (S.blots(0.3, 0.8, 4), S.LINEN[2])), "head", 0.14, side=(0, 0.6, 0.8))
    m.box((3.75 * k - 0.4, 30.8, 1.0), (3.75 * k + 0.7 * k + 0.4, 32.0, 2.1), GOLD, "head", cut=0.3, small=True)
    return m


def smith(look, detail=1):
    """Bare arms, burnt apron."""
    m = Body(detail, **dict(BROAD, arms=1.28, chest=1.14, shoulders=1.12))
    hue = S.BLACK_HAIR
    soot = lambda base, seed: S.over(base, (S.blots(0.22, 0.9, seed), lambda p, s: base(p, s) * 0.6))  # noqa: E731
    trousers(m, S.cloth(S.WOOL, 1, 3, 0.4, joints=(6,)))
    m.trunk(23.7, 11.5, S.cloth(S.SOOT, 1, 4, 0.52), 0.16)
    m.mirrored(lambda: m.arm(22.9, 12.9, soot(S.flesh(S.TAN, 5), 8), 0.0))
    m.mirrored(lambda: m.arm(22.9, 19.6, S.cloth(S.SOOT, 1, 4, 0.56), 0.35, caps=(True, True)))
    m.mirrored(lambda: m.arm(19.9, 19.0, S.cloth(S.SOOT, 0.4, 6, 0.7), 0.46, caps=(True, True)))
    hide = S.over(soot(S.leather(S.HIDE, 6, 0.42), 9), (S.every(S.band(19.8, 20.3), 2), S.TANNED[4]))
    apron(m, hide, low=3.2)
    m.box((-2.0, 13.8, along(m.trunk_outline, 15)[1] + 0.6), (2.0, 16.6, along(m.trunk_outline, 15)[1] + 1.05), S.over(S.leather(S.HIDE, 4, 0.5), (S.every(S.band(16.0, 16.5), 2), S.TANNED[4])), "torso", small=True)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.1, 0.9, 1)
    # Tongs through the belt.
    m.lock([(4.7, 13.6, 1.2), (5.0, 9.0, 0.4), (5.0, 6.0, 0.0)], [0.22, 0.24, 0.2], S.metal(S.IRON, 1), [("hips", 0.6), ("leg_l", 0.4)], 1.6, small=True)
    bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.46), (S.every(S.every(S.band(14, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.6, 0.36)
    boots(m, S.DARKHIDE, 4.6, S.leather(S.HIDE, 3, 0.4), 5, straps=2)
    hands(m, S.TAN, 3, S.leather(S.DARKHIDE, 5, 0.46))
    face(m, S.TAN, DARK, hue, 61, grim=1, warpaint=[(S.stamp(("..x", ".xx"), 1.5, 27.0, letter="x"), S.TAN[1])])
    beard(m, hue, 62, 2.6, 1.15, braided=True)
    m.crown(32.4, {FRONT: 31.4, FRONT_L: 31.2, FRONT_R: 31.2, LEFT: 29.6, RIGHT: 29.6, BACK_L: 27.4, BACK_R: 27.4, BACK: 26.6}, lambda p, s: S.hair(hue, 3)(p, s) * 0.55 + S.flesh(S.TAN, 3)(p, s) * 0.45, 0.12)
    m.loft([Ring((0, 30.8, 0), 3.9, 4.15, 0.36, "head"), Ring((0, 29.8, 0), 3.95, 4.2, 0.36, "head")], S.leather(S.HIDE, 6, 0.46), (False, False))
    return m


def priest(look, detail=1):
    m = Body(detail, **STOUT)
    white = S.cloth(S.LINEN, 1, 70, 0.64, joints=(17,))
    robe(m, white, S.over(S.cloth(S.WOAD, 0.4, 3, 0.5), (S.every(S.band(1.4, 1.9), 3), S.even(S.BRASS, 0.7))), wide=1.2)
    over_ = S.over(S.cloth(S.WOAD, 0.8, 71, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), S.even(S.BRASS, 0.6)), (S.ahead(-9, 9, 6.4, 7.0), S.even(S.BRASS, 0.7)))
    belt(m, S.TANNED, S.BRASS, 12.4, 0.7, 0.52, 1, tail=False)
    stole(m, over_, 4.2)
    collar(m, S.over(S.cloth(S.WOAD, 0.8, 7, 0.52), (S.band(22.9, 23.4), S.even(S.BRASS, 0.64))), 0.55, 22.5)
    m.box((-0.95, 19.0, 3.9), (0.95, 20.8, 4.5), S.over(GOLD, (S.stamp((".xx.", "xxxx", ".xx."), -1.0, 20.6, letter="x"), S.even(S.BRASS, 0.95))), "chest", cut=0.35)
    boots(m, S.HIDE, 2, seed=1)
    hands(m, S.PALE, 2)
    face(m, S.PALE, BLUE, S.GREY_HAIR, 72, old=1, smile=True)
    beard(m, S.GREY_HAIR, 73, 1.8, 1.05)
    short_hair(m, S.GREY_HAIR, 74, bald=True)
    return m


def reeve(look, detail=1):
    """Maud: sixty winters, one good coat, a ring of keys and a tally stick."""
    m = Body(detail, **MATRON)
    coat = S.cloth(S.WOAD, 1.1, 80, 0.48, joints=(17,))
    m.mirrored(lambda: m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4), 0.05))
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.6, joints=(17,)))
    m.trunk(23.4, 11.8, S.cloth(S.WOOL, 1, 5, 0.5), 0.2)
    m.skirt(12.4, 1.3, S.over(S.cloth(S.WOOL, 1.1, 5, 0.46), (S.band(1.2, 2.2), S.cloth(S.MADDER, 0.4, 3, 0.46))), 0.36, 0.7)
    trim = S.over(coat, (S.band(4.4, 5.4), S.cloth(S.OCHRE, 0.4, 2, 0.5)), (S.ahead(-1.0, 1.0, 0, 23), S.cloth(S.OCHRE, 0.4, 2, 0.5)))
    m.trunk(23.4, 11.8, trim, 0.46)
    m.skirt(12.2, 4.5, trim, 0.52, 0.95, keep=lambda k, s: s != FRONT or k < 1)
    m.mirrored(lambda: m.arm(22.9, 14.2, S.over(coat, (S.band(14.1, 15.0), S.cloth(S.OCHRE, 0.4, 2, 0.5))), 0.36, caps=(True, True)))
    pelt = S.fur(S.WOLF, 6, 0.54)
    collar(m, pelt, 0.75, 22.0)
    belt(m, S.HIDE, S.BRASS, 12.4, 1.1, 0.7, 1, 2)
    hang = [("hips", 0.6), ("leg_l", 0.4)]
    m.loft([Ring((3.4, 12.2, 3.3), 0.75, 0.16, 0.3, hang), Ring((3.4, 10.8, 3.6), 0.75, 0.16, 0.3, hang)], S.over(GOLD, (S.ahead(3.0, 4.0, 11.2, 11.8), S.WOAD[1])))
    for i, x in enumerate((2.9, 3.4, 3.9)):
        m.box((x - 0.17, 8.7 - 0.4 * (i % 2), 3.6), (x + 0.17, 10.9, 3.95), S.metal([S.IRON, S.BRASS, S.IRON][i], i), hang, small=True)
    m.box((-4.1, 8.6, 3.0), (-3.4, 13.4, 3.6), S.over(S.wood(S.STRAW, 2, 0.5), (S.every(S.band(8, 14), 2, 1, "up"), S.OAK[1])), [("hips", 0.6), ("leg_r", 0.4)], tilt=(0, 0, 8), small=True)
    boots(m, S.HIDE, 2.6, seed=3)
    hands(m, S.SKIN, 4)
    face(m, S.SKIN, GREEN, S.GREY_HAIR, 81, woman=True, old=1)
    long_hair(m, S.GREY_HAIR, 82, tied=True, part=-1, fringe=False)
    cap(m, S.cloth(S.MADDER, 0.9, 83, 0.48), S.cloth(S.MADDER, 0.5, 84, 0.36), slouch=-0.8, high=1.0)
    return m


def innkeeper(look, detail=1):
    m = Body(detail, **[STOUT, MATRON][look])
    skin, hue = [S.PALE, S.TAN][look], [S.RED_HAIR, S.BLACK_HAIR][look]
    linen = S.cloth(S.LINEN, 1, 90 + look, 0.6, joints=(17,))
    if look == 0:
        trousers(m, S.cloth(S.SOOT, 1, 4, 0.46, joints=(6,)))
        shirt(m, linen, puff=0.35)
        m.mirrored(lambda: m.arm(17.6, 16.4, linen, 0.55, caps=(True, True)))
        waistcoat = S.over(S.cloth(S.OCHRE, 1, 91, 0.48), (S.every(S.ahead(-0.5, 0.0, 12, 22), 3, axis="up"), S.even(S.BRASS, 0.8)))
        tunic(m, waistcoat, 8.6, 0.32, 0.5)
        apron(m, S.over(S.cloth(S.LINEN, 0.8, 92, 0.62), (S.blots(0.12, 1.2, 5), S.LINEN[2])), bib=False, low=3.6)
        boots(m, S.HIDE, 4.2, S.leather(S.TANNED, 3, 0.4), 2)
    else:
        m.mirrored(lambda: m.leg(4, 1.6, S.cloth(S.LINEN, 0.6, 3, 0.4), 0.05))
        shirt(m, linen, puff=0.4)
        gown = S.cloth(S.MADDER, 1.1, 93, 0.46)
        m.trunk(22.6, 11.8, S.over(gown, (S.every(S.ahead(-1.0, 1.0, 14, 21.5), 3, axis="up"), S.LINEN[5])), 0.3)
        m.skirt(12.3, 1.3, S.over(gown, (S.band(1.2, 2.0), S.cloth(S.OCHRE, 0.4, 3, 0.5))), 0.36, 0.8)
        apron(m, S.cloth(S.LINEN, 0.8, 94, 0.64), bib=False, low=3.2)
        boots(m, S.HIDE, 2.2, seed=3)
    belt(m, S.HIDE, S.BRASS, 12.6, 0.9, 0.88, 1, tail=False)
    # A cloth over the shoulder.
    m.lock([(-3.4, 19.6, -3.6), (-3.5, 23.2, -1.8), (-3.4, 23.4, 1.6), (-3.2, 19.8, 3.7)], [0.95, 0.9, 0.9, 1.0], S.over(S.cloth(S.LINEN, 0.8, 5, 0.66), (S.every(S.band(20.2, 20.7), 1), S.MADDER[4])), "chest", 0.25)
    hands(m, skin, look)
    if look == 0:
        face(m, skin, BLUE, hue, 95, smile=True)
        beard(m, hue, 96, 1.8, 1.15)
        short_hair(m, hue, 97, -1)
    else:
        face(m, skin, DARK, hue, 98, woman=True, smile=True)
        h = S.hair(hue, 5)
        m.crown(32.8, {FRONT: 31.0, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 27.4, RIGHT: 27.4, BACK_L: 26, BACK_R: 26, BACK: 25.6}, h, 0.5)
        for k in (-1, 1):
            m.lock([(0.2 * k, 31.6, 3.2), (1.4 * k, 31.0, 3.75), (2.9 * k, 29.9, 3.4), (3.6 * k, 28.6, 2.2)], [0.9, 1.0, 0.8, 0.12], h, "head", 0.45, small=True)
        m.loft([Ring((0, 35.2, -2.0), 0.9, 1.0, 0.36, "head"), Ring((0, 34.4, -2.1), 1.9, 1.9, 0.36, "head"), Ring((0, 32.8, -2.0), 1.8, 1.8, 0.36, "head"), Ring((0, 32.2, -1.8), 1.2, 1.2, 0.36, "head")], h)
        m.loft([Ring((0, 32.5, -0.4), 3.9, 4.4, 0.36, "head"), Ring((0, 31.3, 0), 4.2, 4.45, 0.36, "head")], S.cloth(S.LINEN, 0.6, 4, 0.66), (False, False))
    return m


def guard(look, detail=1):
    """The town watch: mail, a parted coat with the wheat of Ostrane, a kettle hat."""
    m = Body(detail, **[MAN, BROAD][look])
    skin, hue = [S.SKIN, S.TAN][look], [S.BROWN_HAIR, S.BLACK_HAIR][look]
    rings = S.mail(S.STEEL, 4, 0.34)
    trousers(m, S.cloth(S.WOOL, 1, 6, 0.4, joints=(6,)))
    m.trunk(23.7, 11.5, rings, 0.24)
    m.mirrored(lambda: m.arm(22.9, 15.0, rings, 0.3, caps=(True, True)))
    m.skirt(12.2, 6.6, rings, 0.3, 0.5)
    m.mirrored(lambda: m.arm(17, 13.2, S.quilt(S.WOOL, 3, 0.44), 0.12, caps=(True, True)))
    surcoat(m, S.MADDER, S.LINEN if look == 0 else S.OCHRE, 5, 7.6)
    belt(m, S.DARKHIDE, S.STEEL, 12.4, 1.1, 0.7, 1, look)
    pauldrons(m, S.metal(S.STEEL, 2, 0.42), 0.96, 2, rim=S.metal(S.STEEL, 2, 0.64))
    bracers(m, S.over(S.leather(S.HIDE, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.STEEL[4])), 16.2, 13.6, 0.44)
    greaves(m, S.leather(S.HIDE, 6, 0.46), rim=S.TANNED[4])
    boots(m, S.DARKHIDE, 5.0, seed=5)
    hands(m, skin, look, S.leather(S.HIDE, 4, 0.5))
    face(m, skin, [BLUE, DARK][look], hue, 100 + look, grim=look, stubble=hue)
    if look == 1:
        beard(m, hue, 5, 0.4, moustache=True)
    coif(m, rings)
    kettle_hat(m, S.metal(S.STEEL, 7, 0.46), S.metal(S.STEEL, 7, 0.66))
    return m


def levy(look, detail=1):
    """Yesterday a ploughman."""
    m = Body(detail, **[LEAN, MAN][look])
    skin, hue = [S.PALE, S.TAN][look], [S.BLOND_HAIR, S.BROWN_HAIR][look]
    trousers(m, S.cloth(S.WOOL, 1, 6, 0.4, joints=(6,)))
    quilt = S.quilt([S.OCHRE, S.LINEN][look], 3 + look, 0.44)
    m.trunk(23.6, 11.8, S.over(quilt, (S.every(S.ahead(-0.5, 0.5, 12, 23), 3, axis="up"), S.HIDE[1])), 0.42)
    m.skirt(12.2, 7.0, quilt, 0.46, 0.65)
    m.mirrored(lambda: m.arm(22.9, 13.8, quilt, 0.36, caps=(True, True)))
    m.trunk(24.4, 23.0, quilt, 0.6, caps=(True, True))
    belt(m, S.HIDE, S.IRON, 12.3, 1.0, 0.62, 1, look)
    sash = S.over(S.cloth(S.MADDER, 0.9, 7, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), S.MADDER[2]))
    strap(m, sash, True, 0.66, 1.0)
    boots(m, S.DARKHIDE, 3.4, S.leather(S.HIDE, 3, 0.5), 5)
    hands(m, skin, look)
    face(m, skin, [GREEN, HAZEL][look], hue, 110 + look, freckles=look == 0, stubble=hue if look else None)
    short_hair(m, hue, 111, hat=True)
    iron = S.metal(S.IRON, 7, 0.44, rust=0.3)
    hide = S.leather(S.HIDE, 5, 0.42)
    # A leather cap with an iron cross over it.
    m.loft([Ring((0, 33.8, -0.2), 1.6, 1.8, 0.36, "head"), Ring((0, 33.2, -0.2), 3.0, 3.2, 0.36, "head"), Ring((0, 30.8, 0), 4.05, 4.3, 0.36, "head")], hide, (True, False))
    m.loft([Ring((0, 31.4, 0), 4.2, 4.45, 0.36, "head"), Ring((0, 30.3, 0), 4.25, 4.5, 0.36, "head")], S.over(iron, (S.every(S.band(30.6, 31.1), 5), S.IRON[6])))
    m.lock([(0, 31.0, 4.35), (0, 33.4, 3.0), (0, 34.1, -0.2), (0, 33.4, -3.4), (0, 31.0, -4.4)], [0.5] * 5, iron, "head", 0.5)
    m.lock([(-4.2, 31.0, 0), (-3.1, 33.4, -0.1), (0, 34.05, -0.2), (3.1, 33.4, -0.1), (4.2, 31.0, 0)], [0.5] * 5, iron, "head", 0.5, side=(0, 0, 1))
    m.mirrored(lambda: m.lock([(-3.9, 30.4, 0.4), (-3.7, 27.0, 1.0), (-2.4, 24.4, 1.9), (0, 23.5, 2.6)], [0.4, 0.36, 0.3, 0.3], hide, "head", 0.4, small=True, side=(0, 0, 1)))
    return m


def footman(look, detail=1):
    """A lord's man in steel."""
    m = Body(detail, **BROAD)
    skin, hue = [S.SKIN, S.PALE][look], [S.BLOND_HAIR, S.BROWN_HAIR][look]
    steel, rim = S.metal(S.STEEL, 3, 0.44), S.metal(S.STEEL, 3, 0.7)
    rings = S.mail(S.STEEL, 5, 0.36)
    trousers(m, S.cloth(S.WINE, 1, 6, 0.42, joints=(6,)))
    m.trunk(23.7, 11.5, rings, 0.2)
    m.skirt(12.2, 6.2, rings, 0.28, 0.5)
    m.mirrored(lambda: m.arm(22.9, 13.4, rings, 0.24, caps=(True, True)))
    surcoat(m, S.MADDER, S.LINEN, 9 + look, 5.4)
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.2, 0.72, 1, look)
    pauldrons(m, steel, 1.08, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 18.0, steel, 0.42, caps=(True, True)))
    m.mirrored(lambda: m.loft([Ring((-6, 17.9, -0.4), 1.4, 1.5, 0.3, [("arm_r", 0.6), ("forearm_r", 0.4)]), Ring((-6.05, 17.0, -0.7), 2.1, 2.0, 0.36, [("arm_r", 0.5), ("forearm_r", 0.5)]), Ring((-6, 16.1, -0.4), 1.5, 1.6, 0.3, [("arm_r", 0.4), ("forearm_r", 0.6)])], steel, small=True))
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.2, 13.5, 0.46)
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
    hands(m, skin, look, S.metal(S.STEEL, 6, 0.4))
    face(m, skin, [BLUE, GREEN][look], hue, 120 + look, grim=1, stubble=hue)
    coif(m, rings)
    helmet(m, steel, rim=S.metal(S.BRASS, 4, 0.46), cheeks=look == 1, tip=True)
    return m


def captain(look, detail=1):
    m = Body(detail, **BROAD)
    steel, rim = S.metal(S.STEEL, 3, 0.48), S.metal(S.BRASS, 3, 0.5)
    trousers(m, S.cloth(S.SOOT, 1, 6, 0.42, joints=(6,)))
    rings = S.mail(S.STEEL, 5, 0.34)
    m.trunk(23.7, 11.5, rings, 0.2)
    m.mirrored(lambda: m.arm(22.9, 13.4, rings, 0.24, caps=(True, True)))
    red = S.cloth(S.MADDER, 1, 11, 0.48)
    m.skirt(12.4, 5.6, S.over(red, (S.band(5.5, 6.4), S.even(S.BRASS, 0.56))), 0.4, 0.75, keep=lambda k, s: s != FRONT or k < 1)
    cuirass(m, S.over(steel, wheat(0, 20.8, S.metal(S.BRASS, 3, 0.62))), rim)
    tassets(m, steel, rim=rim)
    belt(m, S.DARKHIDE, S.BRASS, 12.2, 1.1, 0.8, 1)
    pauldrons(m, steel, 1.16, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 17.8, steel, 0.42, caps=(True, True)))
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.4, 13.5, 0.48)
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
    cape(m, S.over(red, (S.band(2.4, 4.0), S.even(S.BRASS, 0.5))), 5.0, 2.6, S.cloth(S.SOOT, 0.8, 4, 0.36), S.fur(S.WOLF, 3, 0.52))
    m.mirrored(lambda: m.box((-3.6, 21.6, 2.4), (-2.2, 23.0, 3.6), GOLD, "chest", cut=0.35, small=True))
    hands(m, S.TAN, 1, S.metal(S.STEEL, 6, 0.42))
    face(m, S.TAN, PALE_BLUE, S.GREY_HAIR, 130, grim=1, scar=-2.5)
    beard(m, S.GREY_HAIR, 131, 0.8, 1.05)
    short_hair(m, S.GREY_HAIR, 132)
    return m


def lord(look, detail=1):
    m = Body(detail, **[STOUT, BROAD][look])
    skin, hue = [S.PALE, S.TAN][look], [S.GREY_HAIR, S.BLACK_HAIR][look]
    velvet, cloak = [(S.WINE, S.MADDER), (S.NIGHT, S.WOAD)][look]
    gold = S.even(S.BRASS, 0.62)
    base = S.cloth(velvet, 1, 140 + look, 0.5, joints=(17,))
    brocade = S.over(base, (lambda p, s: (np.floor(p[..., 1] / 0.5).astype(int) % 5 == 0) & ((np.floor((p[..., 0] + p[..., 2]) / 0.5).astype(int) + 2 * (np.floor(p[..., 1] / 2.5).astype(int) % 2)) % 5 == 0), gold),
                     (S.ahead(-0.75, 0.75, 4, 23), S.cloth(S.BRASS, 0.4, 5, 0.5)), (S.every(S.ahead(-0.5, 0.5, 5, 22), 4, axis="up"), S.BRASS[6]))
    trousers(m, S.cloth(S.SOOT, 0.8, 5, 0.46, joints=(6,)))
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.7, joints=(17,)))
    tunic(m, brocade, 4.4, 0.42, 0.9, base, 14.4, S.over(S.cloth(S.BRASS, 0.4, 3, 0.52), (S.every(S.band(4.8, 5.3), 2), S.MADDER[3])))
    m.mirrored(lambda: m.arm(22.9, 17.2, base, lambda y: 0.55 + 0.45 * np.sin((y - 17.2) * 0.55), caps=(True, True)))
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.2, 0.68, 1, 3)
    boots(m, S.DARKHIDE, 5.4, S.leather(S.TANNED, 4, 0.5), 2)
    ermine = S.over(S.fur(S.LINEN, 6, 0.68), (lambda p, s: S._hash(np.floor(p[..., 0] / 1.0).astype(int), np.floor(p[..., 1] / 1.0).astype(int), np.floor(p[..., 2] / 1.0).astype(int), 5) > 0.88, S.SOOT[1]))
    cape(m, S.over(S.cloth(cloak, 1, 141, 0.5), (S.band(1.0, 3.2), ermine)), 5.4, 1.6, S.cloth(S.LINEN, 0.7, 3, 0.4), None)
    shoulders(m, ermine, 0.5, 21.4)
    collar(m, ermine, 0.7, 23.0)
    chain = [(-2.6, 23.2, 2.9), (-2.0, 20.8, 4.0), (0, 19.5, 4.5), (2.0, 20.8, 4.0), (2.6, 23.2, 2.9)]
    m.lock(chain, [0.34] * 5, S.over(GOLD, (S.every(S.band(0, 40), 2, 1, "up"), S.BRASS[2])), "chest", 0.7, side=(0, 0, 1))
    m.box((-0.8, 18.2, 4.0), (0.8, 19.8, 4.8), S.over(GOLD, (S.ahead(-0.5, 0.5, 18.6, 19.4), [np.array([48, 150, 120.0]), np.array([190, 40, 50.0])][look])), "chest", cut=0.35)
    hands(m, skin, look, None if look == 0 else S.leather(S.DARKHIDE, 4, 0.5))
    face(m, skin, [BLUE, DARK][look], hue, 142 + look, old=look == 0, grim=look)
    beard(m, hue, 143, [2.6, 0.8][look], 1.08)
    long_hair(m, hue, 144, 22.4, fringe=False) if look == 0 else short_hair(m, hue, 144, nape=25, hat=True)
    # A circlet with points and stones.
    stones = S.over(GOLD, (S.every(S.band(30.8, 31.4), 5, 2), [np.array([190, 40, 50.0]), np.array([60, 110, 200.0])][look]))
    m.loft([Ring((0, 31.7, 0), 4.3, 4.55, 0.36, "head"), Ring((0, 30.4, 0), 4.2, 4.45, 0.36, "head")], stones, (False, False))
    m.loft([Ring((0, 30.4, 0), 4.05, 4.3, 0.36, "head"), Ring((0, 31.7, 0), 4.15, 4.4, 0.36, "head")], S.metal(S.BRASS, 2, 0.3), (False, False))
    for i in range(8):
        t = i / 8 * 2 * np.pi
        x, z = 4.05 * np.sin(t), 4.3 * np.cos(t)
        k = 1.0 if i % 2 == 0 else 0.6
        m.lock([(x, 31.5, z), (x * 1.03, 31.8 + 0.6 * k, z * 1.03), (x * 1.06, 31.8 + 1.7 * k, z * 1.06)], [0.7, 0.62, 0.08], GOLD, "head", 0.35, side=(np.cos(t), 0, -np.sin(t)), small=i % 2 == 1)
    return m


def magister(look, detail=1):
    """Corvane: ink on the fingers, stars on the hem, spectacles on the nose."""
    m = Body(detail, **LEAN)
    night = S.cloth(S.NIGHT, 1, 150, 0.48, joints=(17,))
    star = lambda p, s: (S._hash(np.floor(p[..., 0] / 0.5).astype(int), np.floor(p[..., 1] / 0.5).astype(int), np.floor(p[..., 2] / 0.5).astype(int), 9) > 0.986) & (p[..., 1] < 11)  # noqa: E731
    gold = S.even(S.BRASS, 0.64)
    robe(m, S.over(night, (star, S.BRASS[6])), S.over(S.cloth(S.WINE, 0.5, 3, 0.46), (S.every(S.band(1.5, 2.0), 3), gold)), wide=1.5, band=1.6)
    stole(m, S.over(S.cloth(S.WINE, 0.8, 151, 0.5), (S.every(S.band(0, 22), 5, 1, "up"), gold)), 6.4, 1.0)
    collar(m, S.cloth(S.WINE, 0.9, 7, 0.5), 0.7, 22.3)
    belt(m, S.HIDE, S.BRASS, 12.4, 0.9, 0.56, 1, tail=False)
    hang = [("hips", 0.6), ("leg_l", 0.4)]
    pages = S.over(S.even(S.BONE, 0.72), (S.every(S.band(0, 40), 2, 1, "up"), S.BONE[3]))
    m.box((3.7, 6.6, -1.2), (5.2, 10.8, 1.9), S.over(S.leather(S.MADDER, 4, 0.46), (lambda p, s: abs(s.n[1]) > 0.7, pages)), hang, tilt=(0, 0, -4))
    m.box((-5.0, 8.6, -0.6), (-4.0, 13.2, 0.5), S.even(S.BONE, 0.66), [("hips", 0.6), ("leg_r", 0.4)], tilt=(0, 0, 10), cut=0.4)
    boots(m, S.DARKHIDE, 2, seed=1)
    ink = S.over(S.flesh(S.PALE, 5), (S.band(9, 11.2), lambda p, s: S.flesh(S.PALE, 5)(p, s) * [0.5, 0.52, 0.72]))
    hands(m, S.PALE, 5, ink)
    face(m, S.PALE, PALE_BLUE, S.GREY_HAIR, 152, old=1)
    beard(m, S.GREY_HAIR, 153, 4.0, 0.86)
    long_hair(m, S.GREY_HAIR, 154, 22.5, fringe=False)
    cap(m, S.cloth(S.NIGHT, 0.8, 155, 0.46), S.over(S.cloth(S.WINE, 0.4, 3, 0.44), (S.every(S.band(30.6, 31.1), 4), gold)), slouch=0.5, high=1.2)

    def lens():
        z = along(m.head_outline, 27.3)[1] + along(m.head_outline, 27.3)[2]
        rim = S.over(S.plain((196, 220, 226)), (lambda p, s: (np.abs(p[..., 0] + 1.6) > 0.95) | (np.abs(p[..., 1] - 27.4) > 0.7), GOLD), (S.stamp((".x", "x."), -1.9, 28.0, letter="x"), np.array([246, 250, 250.0])))
        m.box((-2.85, 26.4, z + 0.2), (-0.4, 28.4, z + 0.55), rim, "head", cut=0.0)
        m.box((-3.75, 27.6, 0.2), (-3.45, 27.95, z + 0.3), GOLD, "head", small=True)
    m.mirrored(lens)
    m.box((-0.5, 27.4, 4.5), (0.5, 27.8, 4.8), GOLD, "head", small=True)
    return m


def odo(look, detail=1):
    """A pilgrim who has been robbed of all but his good humour."""
    m = Body(detail, **dict(STOUT, belly=0.8))
    sack = patches(S.cloth(S.WOOL, 1.2, 160, 0.42, joints=(17,)), S.HIDE, 6, 0.8)
    m.mirrored(lambda: m.leg(12.2, 1.4, S.flesh(S.PALE, 3), 0.0))
    m.trunk(23.6, 11.5, sack, 0.26)
    m.skirt(12.3, 5.2, sack, 0.36, 0.7)
    ragged(m, S.cloth(S.WOOL, 1.2, 160, 0.4), 5.4, 1.0, 3, 1.6)
    m.mirrored(lambda: m.arm(22.9, 13.2, S.flesh(S.PALE, 5), 0.0))
    m.mirrored(lambda: m.arm(22.9, 16.2, sack, 0.4, caps=(True, True)))
    rope = S.over(S.cloth(S.LINEN, 0.3, 4, 0.5), (S.every(S.band(0, 40), 2), S.LINEN[2]))
    m.trunk(13.2, 12.5, rope, 0.52, caps=(True, True))
    m.lock([(1.4, 12.8, 3.6), (1.7, 10.4, 4.1), (1.8, 7.6, 4.2)], [0.34, 0.34, 0.42], rope, ["torso", "hips", [("hips", 0.5), ("leg_l", 0.5)]], 0.9, small=True)
    boots(m, S.HIDE, 1.6, seed=2)
    hands(m, S.PALE, 5)
    face(m, S.PALE, BLUE, S.GREY_HAIR, 161, old=1, smile=True)
    beard(m, S.GREY_HAIR, 162, 2.2, 1.1)
    short_hair(m, S.GREY_HAIR, 163, bald=True)
    return m


def isolde(look, detail=1):
    """The last of the Grey Banner: a soldier's coat that has been mended by a soldier."""
    m = Body(detail, **WOMAN)
    hue = S.RED_HAIR
    trousers(m, S.cloth(S.SOOT, 0.9, 6, 0.46, joints=(6,)))
    rings, steel = S.mail(S.STEEL, 5, 0.36), S.metal(S.STEEL, 3, 0.42, dents=1.2)
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.52, joints=(17,)))
    m.mirrored(lambda: m.arm(22.9, 16.6, rings, 0.26, caps=(True, True)))
    grey = patches(S.quilt(S.GREY, 170, 0.46), S.SOOT, 8, 0.93)
    red = S.cloth(S.MADDER, 0.6, 3, 0.48)
    coat = S.over(grey, (S.ahead(-0.5, 0.5, 5, 23), S.SOOT[1]), (S.every(S.ahead(-1.0, 1.0, 13, 22.4), 4, axis="up"), S.STEEL[5]))
    m.trunk(23.4, 11.8, coat, 0.4)
    m.skirt(12.2, 5.8, S.over(grey, (S.band(5.7, 6.5), red)), 0.44, 0.85, keep=lambda k, s: s != FRONT or k < 1, inside=red)
    m.trunk(24.4, 23.0, red, 0.62, caps=(True, True))
    belt(m, S.HIDE, S.STEEL, 12.6, 1.1, 0.6, 2, 1)
    belt(m, S.HIDE, S.STEEL, 11.2, 0.8, 0.78, 0, 4, tail=False)
    knife(m, -4.4, 2)
    pauldrons(m, steel, 0.98, 3, right=False, rim=S.metal(S.STEEL, 3, 0.66))
    strap(m, S.leather(S.HIDE, 4, 0.46), True, 0.56, 0.6)
    bracers(m, S.over(S.leather(S.HIDE, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.TANNED[4])), 16.6, 13.6, 0.4)
    greaves(m, steel, rim=S.metal(S.STEEL, 3, 0.66))
    boots(m, S.HIDE, 5.6, S.leather(S.DARKHIDE, 3, 0.5), 5, straps=1)
    # The banner, rolled up on her back.
    m.lock([(-4.2, 24.6, -3.7), (0, 19.2, -4.3), (3.6, 14.4, -3.9)], [1.0, 1.15, 1.0], S.over(S.cloth(S.GREY, 0.8, 5, 0.62), (S.every(S.band(0, 40), 7, 2, "up"), red)), "chest", 0.9, cut=0.3)
    hands(m, S.SKIN, 5, S.leather(S.HIDE, 4, 0.5))
    face(m, S.SKIN, (108, 128, 142), hue, 171, woman=True, grim=0, scar=1.0)
    long_hair(m, hue, 172, braid=True)
    m.mirrored(lambda: m.lock([(-2.2, 31.6, 3.6), (-3.6, 29.6, 3.1), (-3.8, 27.0, 2.6), (-3.3, 24.8, 2.8)], [0.5, 0.6, 0.5, 0.08], S.hair(hue, 5), "head", 0.5, small=True))
    return m


def rook(look, detail=1):
    """Black feathers, a smile and the other half of the seal."""
    m = Body(detail, **LEAN)
    black = S.cloth(S.SOOT, 1, 180, 0.4, joints=(17,))
    feather = S.scales(S.BLACK_HAIR, 4, 0.42, 1.5, 1.5, S.NIGHT)
    robe(m, S.over(black, (S.band(0.9, 7.5), feather)), None, wide=0.7, low=1.4, flare=0.5)
    vest = S.over(S.leather(S.DARKHIDE, 7, 0.34), (S.ahead(-0.5, 0.5, 13, 23), S.WINE[3]), (S.every(S.ahead(-1, 1, 13, 22), 4, axis="up"), S.BRASS[5]))
    m.trunk(22.8, 12.6, vest, 0.56, caps=(True, True))
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.1, 0.72, 1, 3)
    knife(m, 4.6, 5)
    plume = S.hair(S.BLACK_HAIR, 5, 0.42, 22)
    # A mantle of quills.
    for row, (y, long, out) in enumerate(((21.4, 3.6, 0.5), (22.5, 3.2, 0.2), (23.5, 2.6, -0.2))):
        n = 16 - 2 * row
        for i in range(n if detail else 0):
            t = (i + 0.5 * (row % 2)) / n * 2 * np.pi
            x, z = np.sin(t) * (6.6 - 1.7 * row), np.cos(t) * (3.4 - 0.5 * row)
            hang = [("chest", 0.5), ("arm_r" if x < 0 else "arm_l", 0.5)] if abs(x) > 4.5 else "chest"
            m.lock([(x * 0.86, y + 0.7, z * 0.86), (x * (1.06 + 0.05 * out), y - long * 0.45, z * 1.1), (x * (1.12 + 0.06 * out), y - long, z * 1.16)], [0.6, 0.85, 0.08], plume, hang, 0.18, side=(np.cos(t), 0, -np.sin(t)))
    shoulders(m, S.cloth(S.BLACK_HAIR, 0.8, 3, 0.34), 0.0, 21.4)
    cape(m, feather, 4.8, 4.5, S.cloth(S.WINE, 0.8, 4, 0.4))
    m.box((-1.0, 18.6, 3.5), (1.0, 20.6, 4.3), S.over(GOLD, (S.stamp(("xx.", "xxx", ".xx"), -0.75, 20.3, letter="x"), S.BRASS[2])), "chest", cut=0.36)
    boots(m, S.DARKHIDE, 3, seed=1)
    hands(m, S.PALE, 5, S.leather(S.SOOT, 4, 0.4))
    face(m, S.PALE, GREEN, S.BLACK_HAIR, 181, smile=True)
    long_hair(m, S.BLACK_HAIR, 182, 22.5, fringe=False)
    felt = S.cloth(S.SOOT, 0.7, 5, 0.38)
    m.loft([Ring((0, 34.6, -0.3), 2.2, 2.4, 0.38, "head"), Ring((0, 34.0, -0.3), 3.2, 3.4, 0.38, "head"), Ring((0, 31.4, -0.1), 3.95, 4.2, 0.38, "head")], felt, (True, False))
    m.loft([Ring((0, 32.3, -0.1), 3.95, 4.2, 0.38, "head"), Ring((0, 31.4, -0.1), 4.1, 4.36, 0.38, "head")], S.cloth(S.WINE, 0.5, 3, 0.5))
    m.loft([Ring((0, 31.6, 0), 4.0, 4.3, 0.38, "head"), Ring((-0.2, 31.2, 0), 6.0, 6.2, 0.4, "head"), Ring((-0.4, 31.9, 0.1), 7.4, 7.0, 0.4, "head"), Ring((-0.4, 31.65, 0.1), 7.3, 6.9, 0.4, "head"), Ring((0, 30.9, 0), 3.9, 4.1, 0.38, "head")], felt, (False, False))
    for k, (dx, dz) in enumerate(((0, 0), (0.5, -0.8), (-0.4, 0.8))):
        m.lock([(4.0, 32.0, 0.4 + dz), (5.0 + dx, 35.0 - 0.5 * k, -0.8 + dz), (5.2 + dx, 37.0 - k, -3.4 + dz), (4.6 + dx, 37.2 - k, -6.0 + dz)], [0.3, 0.85, 0.8, 0.06], plume, "head", 0.14, side=(0, 0.6, 0.8), small=k > 0)
    return m


def vane(look, detail=1):
    """Gerard Vane, who sold the Grey Banner: its captain's armour, with the badge struck off."""
    m = Body(detail, **BROAD)
    iron, rim = S.metal(S.IRON, 3, 0.46, rust=0.4, dents=1.4), S.metal(S.IRON, 3, 0.66, rust=0.3)
    trousers(m, S.cloth(S.SOOT, 1, 6, 0.4, joints=(6,)))
    rings = S.mail(S.IRON, 5, 0.38)
    m.trunk(23.7, 11.5, rings, 0.2)
    m.mirrored(lambda: m.arm(22.9, 13.4, rings, 0.24, caps=(True, True)))
    grey = S.over(S.cloth(S.GREY, 1.1, 190, 0.38), (S.blots(0.2, 1.4, 3), S.cloth(S.MADDER, 0.5, 3, 0.2)))
    m.skirt(12.4, 5.4, grey, 0.4, 0.7, keep=lambda k, s: s != FRONT or k < 1)
    ragged(m, grey, 5.6, 1.0, 4, 1.8)
    struck = S.stamp(("x....x..", ".x..x.x.", "..xx...x", "..xx.x..", ".x..x...", "x....x.."), -1.5, 20.6, letter="x")
    cuirass(m, S.over(iron, (struck, S.IRON[0])), rim)
    tassets(m, iron, rim=rim)
    belt(m, S.HIDE, S.IRON, 12.2, 1.2, 0.8, 2)
    pauldrons(m, iron, 1.14, 3, rim=rim)
    m.mirrored(lambda: [m.lock([(-5.8 - 0.8 * i, 23.2 - 0.5 * i, 1.0 - 1.2 * i), (-6.3 - 1.1 * i, 25.2 - 0.6 * i, 1.0 - 1.5 * i)], [0.5, 0.05], rim, [("arm_r", 0.7), ("chest", 0.3)], 1, small=True) for i in range(2)])
    bracers(m, S.over(iron, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.4, 13.5, 0.48)
    greaves(m, iron, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=iron)
    cape(m, patches(S.cloth(S.SOOT, 1.1, 191, 0.42), S.GREY, 4, 0.94), 5.0, 3.0, S.cloth(S.MADDER, 0.8, 4, 0.34), S.fur(S.BEAR, 3, 0.46))
    hands(m, S.TAN, 1, S.leather(S.DARKHIDE, 6, 0.42))
    face(m, S.TAN, (150, 60, 44), S.GREY_HAIR, 192, grim=1, old=1, scar=1.0)
    beard(m, S.GREY_HAIR, 193, 2.4, 1.05)
    short_hair(m, S.GREY_HAIR, 194, -1, sides=29.4)
    return m


# ---- those who lie below

LEY = np.array([110, 244, 232.0])


def shining(colour=LEY):
    return S.plain(colour, True)


def veins(seed, wide=0.1):
    """Light runs under the skin in thin branching lines."""
    def f(p, s):
        a = S.noise(p, (2.2, 3.4, 2.2), seed)
        b = S.noise(p + 31, (5, 7, 5), seed + 1)
        return (np.abs(a - 0.5) < wide * 0.32) & (b > 0.56)
    return f


def dead_face(m, skin, seed, helm=False):
    """Hollow, lipless; no eyes, only what looks out of them."""
    face(m, skin, (30, 60, 60), S.SHROUD, seed, old=1, grim=1)
    # The face painted for the living is no use here: find it and paint another.
    base = S.over(S.flesh(skin, seed, 0.46), (S.blots(0.24, 1.2, seed), S.flesh(skin, seed, 0.32)))
    ring = S.stamp((".xxx.", "xxxxx", "xxxxx", "xxxx."), 0.5, 29.0, mirror=True, letter="x")
    pit = S.stamp((".xx.", "xxxx", ".xx."), 0.5, 28.5, mirror=True, letter="x")
    glow = S.stamp(("xx",), 1.0, 28.0, mirror=True, letter="x")
    crack = S.stamp(("...x", "..x.", "..xx", ".x..", "x..."), -3.0, 31.5, letter="x")
    cheek = lambda p, s: (s.n[2] > 0.1) & (np.abs(np.abs(p[..., 0]) - 2.6) < 0.8) & (p[..., 1] < 26.5) & (p[..., 1] > 24.6)  # noqa: E731
    teeth = S.stamp(("xxxxxx", "x.xx.x"), -1.5, 25.5, letter="x")
    mouth = S.stamp(("xxxxxxxx", "xxxxxxxx", ".xxxxxx."), -2.0, 25.75, letter="x")
    paint = S.over(base, (ring, S.flesh(skin, seed, 0.12)), (pit, np.array([6, 12, 16.0])), (crack, shining((70, 190, 180))), (cheek, S.flesh(skin, seed, 0.22)), (mouth, np.array([10, 18, 20.0])), (teeth, S.BONE[4]), (glow, shining((190, 255, 246))))
    for f in m.faces:
        if f.part in ("blink", "speak"):
            f.part = "gone"
        elif f.paint.__name__ == "f" and any(b == "head" for i in f.v for b, _ in m.bones[i]):
            f.paint = paint
    m.faces = [f for f in m.faces if f.part != "gone"]
    return m


def weeds(m, seed, spots, long=4.0):
    """River weed that has caught on it."""
    green = S.over(S.cloth(S.MOSS, 1, seed, 0.36), (S.blots(0.3, 0.7, seed), S.MOSS[4]))
    rng = np.random.default_rng(seed)
    for (x, y, z, bone) in spots:
        k = rng.uniform(0.7, 1.2)
        m.lock([(x, y, z), (x * 1.06 + rng.uniform(-0.4, 0.4), y - long * k * 0.5, z * 1.08), (x * 1.04 + rng.uniform(-0.6, 0.6), y - long * k, z * 1.04)], [0.5, 0.62, 0.08], green, bone, 0.3)
    return m


def barnacles(paint, seed, share=0.14):
    return S.over(paint, (S.blots(share, 0.8, seed), S.even(S.BONE, 0.5)), (S.blots(share * 0.4, 0.5, seed + 1), S.BONE[1]))


def drowned_sentinel(look, detail=1):
    """Stood guard when the water came, and was not relieved."""
    m = Body(detail, **[BROAD, LEAN][look])
    bronze = barnacles(S.metal(S.VERDIGRIS, 3 + look, 0.4, dents=1.5), 5 + look, 0.1)
    rim = S.metal(S.VERDIGRIS, 3, 0.66)
    hide = S.over(S.flesh(S.CLAY, 6, 0.42), (S.blots(0.25, 1.4, 6), S.flesh(S.CLAY, 6, 0.28)), (veins(7 + look), shining()))
    m.trunk(23.7, 10.0, hide, 0.0, caps=(False, True))
    m.mirrored(lambda: m.arm(22.9, 12.9, hide, 0.0))
    m.mirrored(lambda: m.leg(12.2, 1.5, hide, 0.0))
    m.trunk(22.8, 12.6, barnacles(S.scales(S.VERDIGRIS, 4 + look, 0.4, 1.5, 1.5, S.CLAY), 8, 0.06), 0.46, caps=(True, True))
    strips = S.over(S.leather(S.DARKHIDE, 5, 0.3), (S.every(S.band(0, 12), 3, 1), S.DARKHIDE[0]), (S.every(S.band(6.8, 7.3), 3), S.VERDIGRIS[4]))
    m.skirt(12.4, 6.6, strips, 0.5, 0.7)
    ragged(m, S.cloth(S.SHROUD, 1.2, 3, 0.36), 6.8, 1.0, look, 2.6)
    belt(m, S.DARKHIDE, S.VERDIGRIS, 12.3, 1.2, 0.68, 0, look)
    pauldrons(m, bronze, [1.1, 0.95][look], 3, right=True, left=look == 0, rim=rim)
    bracers(m, bronze, 16.4, 13.6, 0.44)
    greaves(m, bronze, rim=rim)
    boots(m, S.DARKHIDE, 1.6, seed=2)
    hands(m, S.CLAY, 3)
    dead_face(m, S.CLAY, 200 + look)
    if look == 0:
        helmet(m, bronze, rim=rim, cheeks=True)
        crest = S.over(S.hair(S.WINE, 5, 0.36, 40), (S.blots(0.3, 1, 4), S.even(S.MOSS, 0.3)))
        for i in range(6):
            t = i / 5
            m.lock([(0, 33.6 - 2.6 * t * t, 2.8 - 6.6 * t), (0, 35.4 - 3.0 * t * t, 2.4 - 7.6 * t), (0, 36.6 - 3.6 * t * t, 1.4 - 8.4 * t)], [0.5, 0.6, 0.08], crest, "head", 2.2)
        weeds(m, 3, [(-3.8, 23.4, 1.6, "chest"), (3.4, 22.6, 3.0, "chest"), (-6.6, 20.8, 1.8, "arm_r"), (3.9, 30.2, 1.0, "head"), (2.0, 13, 3.0, "hips")])
    else:
        h = S.over(S.hair(S.SHROUD, 5, 0.34), (S.blots(0.25, 1.0, 4), S.even(S.MOSS, 0.34)))
        m.crown(32.6, {FRONT: 31.2, FRONT_L: 30.4, FRONT_R: 30.4, LEFT: 27.0, RIGHT: 27.0, BACK_L: 24.8, BACK_R: 24.8, BACK: 24.4}, h, 0.4)
        for i, x in enumerate((-3.6, -2.6, 2.9, 3.7)):
            m.lock([(x * 0.6, 32.4, 1.6), (x, 30.4, 2.9), (x * 1.06, 26.6, 2.6), (x, 22.6 - (i % 2), 3.0)], [0.7, 0.8, 0.65, 0.08], h, ["head", "head", "head", "chest"], 0.4)
        weeds(m, 4, [(3.6, 23.4, 1.8, "chest"), (-3.0, 22.2, 3.0, "chest"), (6.6, 20.6, 1.6, "arm_l"), (-3.6, 32.0, -1.0, "head"), (-2.0, 13, 3.0, "hips")], 5)
        # Ribs where the armour has gone.
        m.box((0.4, 14.4, 2.3), (3.0, 17.4, 2.9), S.over(S.plain((10, 20, 22)), (S.every(S.ahead(0, 4, 14, 18), 2, 1, "up"), S.BONE[4])), "torso", small=True)
    return m


def drowned_acolyte(look, detail=1):
    """Still at prayer."""
    m = Body(detail, **LEAN)
    skin = S.over(S.flesh(S.CLAY, 6, 0.42), (veins(9), shining()))
    shroud = S.over(S.cloth(S.SHROUD, 1.3, 210, 0.42, joints=(17,)), (S.blots(0.16, 1.6, 5), S.cloth(S.MOSS, 0.8, 4, 0.3)))
    m.mirrored(lambda: m.leg(6, 1.2, skin, 0.0))
    m.mirrored(lambda: m.arm(17, 12.9, skin, 0.0))
    robe(m, shroud, S.cloth(S.CLAY, 0.6, 3, 0.34), wide=1.7, low=2.6)
    ragged(m, shroud, 2.9, 1.5, 5, 2.2)
    sigil = S.over(S.cloth(S.CLAY, 0.7, 4, 0.36), (S.every(S.band(3, 22), 6, 2, "up"), shining()), (S.blots(0.2, 1, 6), S.cloth(S.MOSS, 0.6, 3, 0.3)))
    stole(m, sigil, 5.0, 1.1, 0.66)
    belt(m, S.DARKHIDE, S.VERDIGRIS, 12.4, 0.8, 0.56, 1, tail=False)
    hood(m, shroud, lining=lambda p, s: shroud(p, s) * 0.25)
    hands(m, S.CLAY, 3)
    dead_face(m, S.CLAY, 211)
    m.lock([(-1.6, 23.0, 3.0), (0, 19.4, 3.9), (1.6, 23.0, 3.0)], [0.22] * 3, S.metal(S.VERDIGRIS, 3), "chest", 0.8, small=True, side=(0, 0, 1))
    m.lock([(0, 19.7, 4.1), (0, 18.6, 4.3), (0, 17.2, 4.1)], [0.5, 0.9, 0.95], S.over(S.metal(S.VERDIGRIS, 5, 0.5), (S.ahead(-0.5, 0.5, 17, 18), shining())), "chest", 0.9, cut=0.3)
    weeds(m, 7, [(-3.6, 23.0, 2.2, "chest"), (3.8, 22.0, 2.4, "chest"), (3.6, 31.0, 2.0, "head"), (-2.6, 12.6, 3.2, "hips"), (2.8, 11.6, 3.4, "hips")])
    return m


def warden(look, detail=1):
    """Keeper of the lower halls. He was large when he lived."""
    m = Body(detail, **dict(GIANT, shoulders=1.3, chest=1.3, arms=1.45))
    bronze = barnacles(S.metal(S.VERDIGRIS, 11, 0.42, dents=1.6), 12, 0.13)
    rim = S.metal(S.BRASS, 5, 0.4, rust=0.5)
    hide = S.over(S.flesh(S.CLAY, 6, 0.38), (veins(14, 0.14), shining()))
    m.trunk(23.7, 10.0, hide, 0.0, caps=(False, True))
    m.mirrored(lambda: m.arm(22.9, 12.9, hide, 0.0))
    m.mirrored(lambda: m.leg(12.2, 1.5, hide, 0.1))
    ring = lambda p, s: (s.n[2] > 0.3) & (np.abs(np.hypot(p[..., 0], p[..., 1] - 19.0) - 2.1) < 0.4)  # noqa: E731
    heart = lambda p, s: (s.n[2] > 0.3) & (np.hypot(p[..., 0], p[..., 1] - 19.0) < 0.8)  # noqa: E731
    cuirass(m, S.over(bronze, (ring, shining()), (heart, shining((200, 255, 250)))), rim, 13.0, ridge=0)
    m.skirt(12.6, 5.6, S.over(S.scales(S.VERDIGRIS, 4, 0.36, 2.0, 2.0, S.CLAY), (S.band(5.5, 6.2), rim)), 0.6, 0.9)
    ragged(m, S.cloth(S.SHROUD, 1.2, 3, 0.34), 5.8, 1.4, 6, 3.0)
    tassets(m, bronze, rim=rim)
    belt(m, S.DARKHIDE, S.VERDIGRIS, 12.2, 1.6, 0.95, 0)
    pauldrons(m, bronze, 1.5, 4, rim=rim)

    def spikes():
        for i, (x, y, z, h) in enumerate(((-6.0, 24.6, 0.8, 3.2), (-7.6, 24.0, -0.6, 2.6), (-6.4, 24.4, -2.0, 2.2), (-8.4, 23.0, 1.0, 1.6))):
            m.lock([(x, y - 0.8, z), (x * 1.03, y + h * 0.5, z), (x * 1.0, y + h, z * 1.1)], [0.75, 0.55, 0.05], S.even(S.BONE, 0.5), [("arm_r", 0.7), ("chest", 0.3)], 1, cut=0.3)
    m.mirrored(spikes)
    m.mirrored(lambda: m.arm(20.6, 17.8, bronze, 0.5, caps=(True, True)))
    bracers(m, S.over(bronze, (S.band(13.4, 14.1), rim), (S.band(15.8, 16.8), rim)), 16.8, 13.4, 0.55)
    greaves(m, bronze, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=2, metal=bronze)
    hands(m, S.CLAY, 3, bronze)
    cape(m, S.over(S.cloth(S.SHROUD, 1.3, 220, 0.36), (S.blots(0.24, 2.0, 5), S.cloth(S.MOSS, 0.8, 4, 0.26))), 6.4, 3.0, S.cloth(S.SHROUD, 0.8, 4, 0.2))
    # A great closed helm with a slit that shines.
    face(m, S.CLAY, (20, 20, 20), S.SHROUD, 1)
    m.faces = [f for f in m.faces if f.part not in ("blink", "speak") and not any(b == "head" for i in f.v for b, _ in m.bones[i])]
    slit = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 1] - 28.4) < 0.5) & (np.abs(p[..., 0]) < 3.4)  # noqa: E731
    holes = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 0]) > 0.9) & (np.abs(p[..., 0]) < 3) & (np.floor(p[..., 0] / 0.5).astype(int) % 2 == 0) & (np.floor(p[..., 1] / 0.5).astype(int) % 3 == 0) & (p[..., 1] < 27) & (p[..., 1] > 24.5)  # noqa: E731
    cross = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 0]) < 0.5) & (np.abs(p[..., 1] - 28.4) > 0.5)  # noqa: E731
    helm = S.over(bronze, (cross, rim), (S.band(29.6, 30.3), rim), (holes, S.VERDIGRIS[0]), (slit, shining((170, 255, 246))))
    m.loft([Ring((0, 34.4, -0.2), 2.2, 2.5, 0.34, "head"), Ring((0, 33.4, -0.2), 3.7, 4.0, 0.34, "head"), Ring((0, 30, 0), 4.3, 4.6, 0.34, "head"), Ring((0, 26.6, 0.1), 4.15, 4.6, 0.34, "head"), Ring((0, 23.6, 0.5), 3.1, 3.9, 0.34, "head")], helm)
    horn = S.over(S.even(S.BONE, 0.46), (S.blots(0.4, 1.0, 4), S.even(S.CLAY, 0.4)))
    m.mirrored(lambda: m.lock([(-4.0, 31.4, -0.4), (-6.0, 31.4, -0.8), (-7.4, 32.8, -0.6), (-7.6, 35.2, 0.6), (-6.6, 37.0, 2.0)], [1.1, 1.05, 0.85, 0.5, 0.05], horn, "head", 1.0, side=(0, 0, 1), cut=0.3))
    weeds(m, 9, [(-4.6, 23.6, 3.0, "chest"), (4.8, 23.0, 3.2, "chest"), (3.0, 23.4, 3.8, "chest"), (-8.4, 20.4, 1.6, "arm_r"), (8.6, 20.6, 1.2, "arm_l"), (3.6, 32.0, 3.0, "head"), (-3.0, 12.4, 4.0, "hips"), (3.2, 12.2, 4.0, "hips")], 5.5)
    return m


def prelate(look, detail=1):
    """The Drowned Prelate, vestments heavy with a thousand years of water."""
    m = Body(detail, **dict(LEAN, shoulders=1.12))
    skin = S.over(S.flesh(S.CLAY, 6, 0.44), (veins(19, 0.14), shining()))
    white = S.over(S.cloth(S.GREY, 1.3, 230, 0.56, joints=(17,)), (S.blots(0.2, 2.0, 5), S.cloth(S.CLAY, 0.9, 4, 0.34)))
    gold = S.metal(S.BRASS, 5, 0.42, rust=0.25)
    m.mirrored(lambda: m.arm(17, 12.9, skin, 0.0))
    robe(m, white, S.over(gold, (S.every(S.band(1.4, 2.0), 3), shining())), wide=2.0, low=0.9, flare=0.8, band=1.8)
    ragged(m, white, 1.4, 2.0, 5, 1.4)
    # The chasuble, stiff with gold thread, open at the sides.
    cope = S.over(S.cloth(S.WOAD, 0.9, 231, 0.36), (lambda p, s: ((np.floor(p[..., 1] / 0.5).astype(int) + np.floor((p[..., 0] + p[..., 2]) / 0.5).astype(int)) % 7 == 0) & (np.floor(p[..., 1] / 0.5).astype(int) % 2 == 0), S.even(S.BRASS, 0.44)))
    m.skirt(12.6, 4.6, S.over(cope, (S.band(4.5, 5.6), gold)), 0.7, 0.85, keep=lambda k, s: s in (FRONT, FRONT_L, FRONT_R, BACK, BACK_L, BACK_R))
    m.trunk(23.6, 12.4, cope, 0.66)
    cross = S.over(gold, (S.every(S.band(3, 22), 6, 2, "up"), shining()))
    pts = [(0, y, along(m.trunk_outline, max(y, 11.4))[1] + 0.84 + 0.92 * max(0.0, (12 - y) / 6)) for y in (22.6, 19, 15, 12, 8.5, 4.8)]
    m.lock(pts, [0.95] * 6, cross, ["chest", "chest", "torso", "hips", [("hips", 0.5), ("leg_r", 0.25), ("leg_l", 0.25)], [("hips", 0.3), ("leg_r", 0.35), ("leg_l", 0.35)]], 0.2)
    shoulders(m, S.over(cope, (S.band(20.8, 21.6), gold)), 0.7, 20.8)
    collar(m, gold, 0.8, 23.0)
    # A bell without a clapper on his breast.
    m.lock([(0, 20.9, 4.3), (0, 19.8, 4.6), (0, 18.4, 4.6), (0, 17.6, 4.6)], [0.35, 0.95, 1.15, 1.5], S.over(gold, (S.band(17.4, 18.1), shining())), "chest", 0.9, cut=0.34)
    boots(m, S.DARKHIDE, 1.6, seed=2)
    hands(m, S.CLAY, 3, S.over(S.flesh(S.CLAY, 3, 0.48), (veins(23, 0.2), shining())))
    dead_face(m, S.CLAY, 232)
    h = S.hair(S.SHROUD, 5, 0.42)
    m.crown(31.6, {LEFT: 26.0, RIGHT: 26.0, BACK_L: 23.8, BACK_R: 23.8, BACK: 23.6}, h, 0.4)
    m.mirrored(lambda: m.lock([(-3.4, 30.8, 1.8), (-4.1, 27.4, 1.8), (-4.0, 23.8, 2.2), (-3.4, 19.6, 3.2)], [0.8, 0.95, 0.8, 0.08], h, ["head", "head", [("head", 0.4), ("chest", 0.6)], "chest"], 0.4, side=(0, 0, 1)))
    beard(m, S.SHROUD, 6, 5.0, 0.86, moustache=False)
    # The mitre, split down the middle, with something burning in the gap.
    front = S.over(S.cloth(S.GREY, 0.8, 9, 0.6), (S.ahead(-0.75, 0.75), S.over(gold, (S.ahead(-0.5, 0.5, 32, 38), shining()))), (S.band(30, 31.6), gold), (S.blots(0.16, 1.2, 4), S.cloth(S.CLAY, 0.7, 4, 0.36)))
    for z, k in ((1.7, 1), (-1.9, -1)):
        m.loft([Ring((0, 38.6, z + 0.2 * k), 0.3, 0.3, 0.3, "head"), Ring((0, 36.2, z + 0.7 * k), 3.0, 0.75, 0.3, "head"), Ring((0, 33.4, z + 1.0 * k), 4.3, 1.4, 0.3, "head"), Ring((0, 30.2, z + 0.75 * k), 4.05, 1.9, 0.34, "head")], front)
    m.box((-2.4, 31, -1.4), (2.4, 35.6, 1.4), shining((150, 250, 242)), "head", taper=(0.4, 0.6))
    m.mirrored(lambda: m.lock([(-1.6, 31.0, -4.4), (-1.9, 27.0, -5.0), (-1.8, 21.0, -4.6)], [0.6, 0.7, 0.75], S.over(cope, (S.band(20.5, 22.4), gold)), ["head", "tail_1", "tail_2"], 0.18))
    cape(m, S.over(S.cloth(S.WOAD, 1.2, 233, 0.32), (S.blots(0.24, 2.0, 5), S.cloth(S.CLAY, 0.8, 4, 0.26)), (S.band(0.2, 2.0), gold)), 6.0, 1.0, S.cloth(S.SHROUD, 0.8, 4, 0.24))
    weeds(m, 11, [(-3.8, 23.6, 2.6, "chest"), (4.0, 22.6, 3.0, "chest"), (3.6, 34.0, 2.0, "head"), (-3.0, 11.6, 4.0, "hips"), (3.4, 10.4, 4.2, "hips")], 5)
    return m


# ---- the one the player walks as; a look for every past

PASTS = ("squire", "mage", "huntsman", "foundling", "sellsword", "pedlar")


def wanderer(look, detail=1):
    """Even looks are men, odd ones women; two for every past."""
    past, woman = PASTS[look // 2], look % 2 == 1
    m = Body(detail, **(WOMAN if woman else MAN))
    skin = [S.SKIN, S.PALE, S.TAN, S.SKIN, S.PALE, S.TAN, S.PALE, S.DEEP, S.TAN, S.SKIN, S.SKIN, S.TAN][look]
    hue = [S.BROWN_HAIR, S.RED_HAIR, S.BLACK_HAIR, S.BLOND_HAIR, S.BLOND_HAIR, S.BROWN_HAIR, S.BROWN_HAIR, S.BLACK_HAIR, S.BLACK_HAIR, S.BROWN_HAIR, S.RED_HAIR, S.BLACK_HAIR][look]
    eyes = [BLUE, GREEN, HAZEL, BLUE, GREEN, HAZEL, PALE_BLUE, DARK, DARK, GREEN, GREEN, DARK][look]
    linen = S.cloth(S.LINEN, 1, 3 + look, 0.56, joints=(17,))
    steel = S.metal(S.STEEL, 3, 0.42, dents=1.1)
    rim = S.metal(S.STEEL, 3, 0.64)
    trousers(m, S.cloth({"squire": S.SOOT, "mage": S.NIGHT, "huntsman": S.HIDE, "foundling": S.WOOL, "sellsword": S.SOOT, "pedlar": S.WOOL}[past], 1, 6, 0.44, joints=(6,)))
    glove = None
    if past == "squire":
        rings = S.mail(S.STEEL, 5, 0.36)
        shirt(m, linen)
        m.trunk(23.7, 11.5, rings, 0.22)
        m.mirrored(lambda: m.arm(22.9, 16.4, rings, 0.28, caps=(True, True)))
        m.skirt(12.2, 7.0, rings, 0.3, 0.5)
        blue, plain_ = S.cloth(S.WOAD, 1, 4, 0.48), S.cloth(S.WOAD, 0.8, 4, 0.36)
        # The badge has been picked off; its stitches show.
        ghost = S.stamp((".xxxx.", "x....x", "x....x", "x....x", ".x..x.", "..xx.."), -1.5, 20.6, letter="x")
        coat = S.over(blue, (ghost, S.WOAD[5]), (S.band(6.2, 7.0), plain_), (S.band(22.8, 23.4), plain_))
        m.trunk(23.3, 11.8, coat, 0.46)
        m.skirt(12.2, 6.3, coat, 0.5, 0.7, keep=lambda k, s: s != FRONT or k < 1)
        belt(m, S.HIDE, S.STEEL, 12.4, 1.1, 0.64, 1)
        pauldrons(m, steel, 0.95, 2, rim=rim)
        guard_ = S.over(S.leather(S.HIDE, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.STEEL[4]))
        glove = S.leather(S.HIDE, 4, 0.5)
        boots(m, S.DARKHIDE, 5.2, S.leather(S.HIDE, 3, 0.5), 2, straps=2)
        greaves(m, steel, rim=rim)
    elif past == "mage":
        coat = S.cloth(S.WINE, 1, 4, 0.46, joints=(17,))
        ember = S.over(S.cloth(S.OCHRE, 0.4, 3, 0.5), (S.every(S.band(0, 40), 3), S.BRASS[6]))
        shirt(m, linen)
        robe(m, coat, ember, wide=0.8, low=3.4, flare=0.6, band=0.9)
        belt(m, S.HIDE, S.BRASS, 12.4, 1.1, 0.6, 2)
        hang = [("hips", 0.6), ("leg_l", 0.4)]
        m.box((3.9, 7.4, -2.6), (5.3, 11.0, 0.2), S.over(S.leather(S.SOOT, 4, 0.5), (lambda p, s: abs(s.n[1]) > 0.7, S.even(S.BONE, 0.7))), hang)
        guard_ = S.over(S.cloth(S.LINEN, 0.5, 5, 0.5), (lambda p, s: ((p[..., 1] + 0.3 * p[..., 2]) % 1.0) < 0.4, S.LINEN[2]))
        boots(m, S.HIDE, 4.6, S.leather(S.DARKHIDE, 3, 0.5), 2)
        hood(m, S.cloth(S.WINE, 1.1, 8, 0.36), up=False)
    elif past == "huntsman":
        green = S.cloth(S.FOREST, 1.1, 4, 0.48, joints=(17,))
        shirt(m, linen)
        tunic(m, green, 6.8, 0.32, 0.6, green, 15.4, S.leather(S.HIDE, 2, 0.46), split=True)
        m.trunk(22.6, 12.6, S.over(S.leather(S.TANNED, 5, 0.4), (S.every(S.ahead(-1, 1, 13, 22), 3, axis="up"), S.DARKHIDE[2]), (S.ahead(-0.5, 0.5, 12, 23), S.DARKHIDE[1])), 0.48, caps=(True, True))
        belt(m, S.HIDE, S.BRASS, 12.2, 1.0, 0.64, 2)
        knife(m, -4.5, 3)
        quiver(m, 3)
        guard_ = S.over(S.leather(S.DARKHIDE, 3, 0.46), (S.every(S.band(13, 18), 3, 1, "up"), S.TANNED[4]))
        glove = S.leather(S.HIDE, 4, 0.5)
        boots(m, S.HIDE, 6.0, S.fur(S.BEAR, 3, 0.5), 2, straps=3)
        hood(m, S.cloth(S.FOREST, 1.1, 8, 0.38), up=False)
    elif past == "foundling":
        habit = S.cloth(S.LINEN, 1.1, 4, 0.5, joints=(17,))
        shirt(m, linen)
        robe(m, habit, S.cloth(S.WOAD, 0.5, 3, 0.46), wide=0.6, low=3.0, flare=0.55)
        blue = S.over(S.cloth(S.WOAD, 1, 5, 0.46), wheat(0, 19.5), (S.band(5.0, 5.7), S.even(S.BRASS, 0.56)))
        m.trunk(23.2, 11.8, blue, 0.6, keep=lambda k, s: s in (FRONT, BACK))
        m.skirt(12.2, 5.0, blue, 0.64, 0.66, keep=lambda k, s: s in (FRONT, BACK))
        belt(m, S.TANNED, S.BRASS, 12.4, 0.9, 0.78, 1)
        guard_ = S.over(S.leather(S.TANNED, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[2]))
        boots(m, S.HIDE, 4.4, seed=2, straps=2)
        shoulders(m, S.cloth(S.WOAD, 1.0, 8, 0.44), 0.35, 21.4)
        collar(m, S.cloth(S.LINEN, 0.8, 8, 0.6), 0.5, 23.0)
    elif past == "sellsword":
        shirt(m, S.cloth(S.MADDER, 1.1, 4, 0.44, joints=(17,)), puff=0.4)
        plates = S.over(S.leather(S.DARKHIDE, 5, 0.42), (S.every(S.every(S.band(12, 23), 4), 4, 1, "up"), S.BRASS[5]))
        m.trunk(23.0, 11.8, plates, 0.46, caps=(True, True))
        m.skirt(12.2, 7.6, S.over(plates, (S.band(7.5, 8.2), S.leather(S.TANNED, 3, 0.4))), 0.5, 0.6)
        belt(m, S.HIDE, S.IRON, 12.4, 1.2, 0.64, 2)
        knife(m, -4.5, 3)
        pauldrons(m, S.metal(S.IRON, 3, 0.46, rust=0.2, dents=1.3), 1.05, 3, right=False, rim=S.metal(S.IRON, 3, 0.7))
        strap(m, S.leather(S.HIDE, 4, 0.46), True, 0.6, 0.6)
        guard_ = S.metal(S.IRON, 4, 0.44, rust=0.2)
        glove = S.leather(S.DARKHIDE, 4, 0.5)
        boots(m, S.DARKHIDE, 5.6, S.leather(S.HIDE, 3, 0.5), 2, straps=2)
    else:
        coat = patches(S.cloth(S.OCHRE, 1.1, 4, 0.48, joints=(17,)), S.WOAD, 5, 0.86)
        shirt(m, linen)
        tunic(m, coat, 5.0, 0.4, 0.75, coat, 14.4, S.cloth(S.MADDER, 0.5, 2, 0.46), split=True)
        belt(m, S.HIDE, S.BRASS, 12.4, 1.1, 0.62, 2)
        scarf = S.cloth(S.MADDER, 1.2, 8, 0.5)
        m.trunk(24.7, 22.8, scarf, lambda y: 0.75 + 0.4 * (y - 23), caps=(True, True), extra=(23.8,))
        m.lock([(1.2, 23.4, 2.9), (1.6, 21.0, 3.7), (1.7, 17.6, 3.5)], [0.7, 0.85, 0.5], scarf, "chest", 0.4)
        guard_ = S.cloth(S.LINEN, 0.8, 5, 0.5)
        boots(m, S.HIDE, 4.8, S.leather(S.TANNED, 3, 0.5), 2)
        pack = S.over(S.leather(S.HIDE, 6, 0.44), (S.every(S.band(0, 40), 6, 1, "up"), S.DARKHIDE[2]))
        m.box((-3.0, 14.4, -5.6), (3.0, 21.6, -2.6), pack, "chest", cut=0.24, taper=(0.86, 0.8))
        m.lock([(-3.6, 22.4, -4.2), (3.6, 22.4, -4.2)], [1.1, 1.1], S.over(S.cloth(S.WOAD, 0.8, 5, 0.5), (S.every(S.band(0, 40), 3), S.WOAD[2])), "chest", 1.0, cut=0.34, side=(0, 0, 1))
        m.mirrored(lambda: m.lock([(-3.0, 15.4, -2.8), (-3.6, 19, 0), (-3.4, 23.2, 1.2), (-3.0, 22.6, -2.6)], [0.4] * 4, S.leather(S.DARKHIDE, 3, 0.5), "chest", 0.4, small=True))
    bracers(m, guard_, 16.2, 13.6, 0.4)
    hands(m, skin, 5, glove)
    face(m, skin, eyes, hue, 240 + look, woman=woman, stubble=None if woman or past in ("foundling", "mage") else hue, scar=1.0 if past == "sellsword" else None, freckles=past == "pedlar")
    if woman:
        long_hair(m, hue, 241 + look, tied=past in ("squire", "huntsman", "pedlar"), braid=past in ("sellsword", "foundling"), part=1 if look % 4 == 1 else -1)
    elif past == "mage":
        long_hair(m, hue, 241, 22.6)
        beard(m, hue, 242, 0.8, 0.8)
    else:
        short_hair(m, hue, 241 + look, part=1 if look % 4 == 0 else -1, sides=28.4 if past != "sellsword" else 29.6)
        if past in ("sellsword", "huntsman"):
            beard(m, hue, 243, 0.3, 0.7)
    return m


ROLES = {"merchant": (merchant, 2), "smith": (smith, 1), "priest": (priest, 1), "reeve": (reeve, 1), "innkeeper": (innkeeper, 2), "guard": (guard, 2),
         "levy": (levy, 2), "footman": (footman, 2), "captain": (captain, 1), "lord": (lord, 2), "magister": (magister, 1), "odo": (odo, 1),
         "isolde": (isolde, 1), "rook": (rook, 1), "vane": (vane, 1), "drowned_sentinel": (drowned_sentinel, 2), "drowned_acolyte": (drowned_acolyte, 1),
         "warden": (warden, 1), "prelate": (prelate, 1), "wanderer": (wanderer, 12)}
