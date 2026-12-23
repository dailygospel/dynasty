"""The people of the Ostrane and those who lie under it: everybody `people.py` dresses beyond outlaws and farmhands, and the
wanderer whom the player walks as. Each look is a recipe over people.py's bodies and clothes."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT, Ring, mix
from people import (BLUE, BROAD, DARK, GIANT, GREEN, HAZEL, LEAN, MAN, MATRON, PALE_BLUE, STOUT, WOMAN, Body, apron, beard, belt, boots, bracers, cap,
                    cape, coif, cuirass, face, greaves, hands, hat, helmet, hood, kettle_hat, knife, long_hair, patches, pauldrons, quiver, ragged, shirt, short_hair,
                    shoulders, strap, tassets, trousers, tunic)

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
        # Narrow above the elbow, a wide block below it, dark inside.
        cuff = S.over(paint, (S.band(13.0, 14.0), trim)) if trim is not None else paint
        out = grow * 0.7 + 0.4 * wide
        m.mirrored(lambda: m.arm(24, 16.5, paint, grow * 0.7, caps=(True, False)))
        m.mirrored(lambda: m.arm(17.5, 13, S.over(cuff, (lambda p, s: s.n[1] < -0.5, lambda p, s: paint(p, s) * 0.3)), out, caps=(True, True), hang=0.4 * wide))
    return m


def stole(m, paint, low=5.5, wide=1.1, grow=0.62, x=1.35):
    """Two bands from the neck down the front."""
    return m.mirrored(lambda: m.strip(-x - 0.35, wide * 0.75, 24, low, paint, grow + 0.1))


def collar(m, paint, grow=0.8, low=22.2):
    return m.trunk(24, low, paint, grow + 0.2, caps=(True, True))


def feather(m, paint, side=1, back=0.0, high=36, small=False):
    """Stuck in the band of a hat, and leaning back."""
    x = 5.4 * side
    return m.lock([(x, 31.5, 0.5 - back), (x * 1.04, high - 1.5, -2 - back), (x * 1.04, high, -5.5 - back)], [0.75] * 3, paint, "head", 0.17, side=(0, 0.6, 0.8), small=small)


def chain(m, paint, grow, low=20.0, wide=2.75):
    """Around the neck and down over the chest."""
    z = m.front(grow)
    return m.lock([(-wide, 24, z), (-wide * 0.7, low + 1.5, z), (0, low, z), (wide * 0.7, low + 1.5, z), (wide, 24, z)], [0.3] * 5, paint, "chest", 0.8, small=True, side=(0, 0, 1))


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
    m.mirrored(lambda: m.box((-3.75, 17, m.front(0.5)), (-1.75, 24, m.front(1.0)), pelt, "chest"))
    collar(m, pelt, 0.75, 22.5)
    chain(m, GOLD, 1.15)
    f = m.front(1.0)
    m.box((-1, 18.5, f), (1, 20.5, f + 0.6), S.over(GOLD, (S.ahead(-0.5, 0.5, 19, 20), np.array([190, 34, 44.0]))), "chest")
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
    feather(m, S.over(S.even(S.LINEN, 0.7), (S.blots(0.3, 0.8, 4), S.LINEN[2])), k)
    m.box((4.5 * k, 30.5, -0.25), (5.7 * k, 31.75, 1.25), GOLD, "head", small=True)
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
    m.box((-2, 14, m.front(0.5)), (2, 17, m.front(0.95)), S.over(S.leather(S.HIDE, 4, 0.5), (S.every(S.band(16.0, 16.5), 2), S.TANNED[4])), "torso", small=True)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.1, 0.9, 1)
    # Tongs hang from the belt.
    side = 2 * m.leg_outline[0][1] + 0.5
    for z in (-0.6, 0.35):
        m.box((side, 4.5, z), (side + 0.4, 11.5, z + 0.3), S.metal(S.IRON, 1), "leg_l", small=True)
    bracers(m, S.over(S.leather(S.DARKHIDE, 6, 0.46), (S.every(S.every(S.band(14, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.4, 13.6, 0.36)
    boots(m, S.DARKHIDE, 4.6, S.leather(S.HIDE, 3, 0.4), 5, straps=2)
    hands(m, S.TAN, 3, S.leather(S.DARKHIDE, 5, 0.46))
    face(m, S.TAN, DARK, hue, 61, grim=1, warpaint=[(S.stamp(("..x", ".xx"), 1.5, 27.0, letter="x"), S.TAN[1])])
    beard(m, hue, 62, 2.6, 1.15, braided=True)
    m.crown(32.4, {FRONT: 31.4, FRONT_L: 31.2, FRONT_R: 31.2, LEFT: 29.6, RIGHT: 29.6, BACK_L: 27.4, BACK_R: 27.4, BACK: 26.6}, lambda p, s: S.hair(hue, 3)(p, s) * 0.55 + S.flesh(S.TAN, 3)(p, s) * 0.45, 0.12)
    hat(m, [(4.3, 4.3, 29.5, 30.5)], S.leather(S.HIDE, 6, 0.46))
    return m


def priest(look, detail=1):
    m = Body(detail, **STOUT)
    white = S.cloth(S.LINEN, 1, 70, 0.64, joints=(17,))
    robe(m, white, S.over(S.cloth(S.WOAD, 0.4, 3, 0.5), (S.every(S.band(1.4, 1.9), 3), S.even(S.BRASS, 0.7))), wide=1.2)
    over_ = S.over(S.cloth(S.WOAD, 0.8, 71, 0.5), (S.every(S.band(0, 40), 6, 1, "up"), S.even(S.BRASS, 0.6)), (S.ahead(-9, 9, 6.4, 7.0), S.even(S.BRASS, 0.7)))
    belt(m, S.TANNED, S.BRASS, 12.4, 0.7, 0.52, 1, tail=False)
    stole(m, over_, 4.2)
    collar(m, S.over(S.cloth(S.WOAD, 0.8, 7, 0.52), (S.band(22.9, 23.4), S.even(S.BRASS, 0.64))), 0.55, 22.5)
    chain(m, GOLD, 0.75)
    m.box((-1.25, 17.5, m.front(0.6)), (1.25, 20, m.front(1.2)), S.over(GOLD, (S.stamp((".xx.", "xxxx", ".xx."), -1.0, 19.5, letter="x"), S.even(S.BRASS, 0.95))), "chest", cut=0.35)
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
    f = m.front(1.1)
    m.box((2, 9.5, f), (4, 11.5, f + 0.3), S.cut(GOLD, S.ahead(2.5, 3.5, 10, 11)), hang)
    for i, x in enumerate((2.0, 2.8, 3.6)):
        m.box((x, 7 - 0.5 * (i % 2), f + 0.1), (x + 0.4, 9.75, f + 0.5), S.metal([S.IRON, S.BRASS, S.IRON][i], i), hang, small=True)
    m.box((-4.2, 7.5, f), (-3.4, 12.5, f + 0.5), S.over(S.wood(S.STRAW, 2, 0.5), (S.every(S.band(7, 13), 2, 1, "up"), S.OAK[1])), [("hips", 0.6), ("leg_r", 0.4)], small=True)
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
    towel = S.over(S.cloth(S.LINEN, 0.8, 5, 0.66), (S.every(S.band(20.5, 21), 1), S.MADDER[4]))
    f, b = m.front(0.45), m.back(0.45)
    m.box((-3.75, 19.5, f), (-2, 24.5, f + 0.3), towel, "chest").box((-3.75, 20.5, b - 0.3), (-2, 24.5, b), towel, "chest").box((-3.75, 24.2, b), (-2, 24.5, f), towel, "chest")
    hands(m, skin, look)
    if look == 0:
        face(m, skin, BLUE, hue, 95, smile=True)
        beard(m, hue, 96, 1.8, 1.15)
        short_hair(m, hue, 97, -1)
    else:
        face(m, skin, DARK, hue, 98, woman=True, smile=True)
        h = S.hair(hue, 5)
        m.crown(33, {FRONT: 30, FRONT_L: 29, FRONT_R: 29, LEFT: 26, RIGHT: 26, BACK_L: 25, BACK_R: 25, BACK: 25}, h, 0.45, teeth=1.5, seed=7)
        m.box((-2, 32, -4), (2, 35, 0), h, "head").box((-1.25, 35, -3.25), (1.25, 35.75, -0.75), h, "head", small=True)
        hat(m, [(4.65, 4.65, 31, 32)], S.cloth(S.LINEN, 0.6, 4, 0.66))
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
    hat(m, [(4.55, 4.55, 30, 32.5), (3.5, 3.5, 32.5, 33.25)], hide)
    hat(m, [(4.75, 4.75, 29.75, 30.75)], S.over(iron, (S.every(S.band(30, 30.5), 5), S.IRON[6])))
    hat(m, [(0.5, 4.7, 30.5, 32.75), (4.7, 0.5, 30.5, 32.75), (0.5, 3.7, 32.75, 33.5), (3.7, 0.5, 32.75, 33.5)], iron)
    m.mirrored(lambda: m.box((-4.25, 24, 0.25), (-3.9, 30, 1.25), hide, "head", small=True))
    return m


def plates_at_the_elbow(m, paint):
    _, a, b, x = m.arm_outline[0]
    m.mirrored(lambda: m.box((-x - a - 0.7, 16, -b - 0.7), (-x + a + 0.2, 18, b - 1), paint, [("arm_r", 0.5), ("forearm_r", 0.5)], small=True))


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
    pauldrons(m, steel, 1.0, 2, rim=rim)
    plates_at_the_elbow(m, steel)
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
    pauldrons(m, steel, 1.14, 2, rim=rim)
    plates_at_the_elbow(m, steel)
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.7, 16.4), rim)), 16.4, 13.5, 0.48)
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
    cape(m, S.over(red, (S.band(2.4, 4.0), S.even(S.BRASS, 0.5))), 5.0, 2.6, S.cloth(S.SOOT, 0.8, 4, 0.36), S.fur(S.WOLF, 3, 0.52))
    m.mirrored(lambda: m.box((-3.75, 21.5, m.front(0.9)), (-2.25, 23, m.front(1.5)), GOLD, "chest", small=True))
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
    m.mirrored(lambda: m.arm(22.9, 17.2, base, 0.55, caps=(True, True)))
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.2, 0.68, 1, 3)
    boots(m, S.DARKHIDE, 5.4, S.leather(S.TANNED, 4, 0.5), 2)
    ermine = S.over(S.fur(S.LINEN, 6, 0.68), (lambda p, s: S._hash(np.floor(p[..., 0] / 1.0).astype(int), np.floor(p[..., 1] / 1.0).astype(int), np.floor(p[..., 2] / 1.0).astype(int), 5) > 0.88, S.SOOT[1]))
    cape(m, S.over(S.cloth(cloak, 1, 141, 0.5), (S.band(1.0, 3.2), ermine)), 5.4, 1.6, S.cloth(S.LINEN, 0.7, 3, 0.4), None)
    shoulders(m, ermine, 0.6, 20.5)
    collar(m, ermine, 0.95, 23.0)
    chain(m, S.over(GOLD, (S.every(S.band(0, 40), 2, 1, "up"), S.BRASS[2])), 1.1, 19.5)
    m.box((-1, 17.5, m.front(0.6)), (1, 19.75, m.front(1.4)), S.over(GOLD, (S.ahead(-0.5, 0.5, 18, 19), [np.array([48, 150, 120.0]), np.array([190, 40, 50.0])][look])), "chest", cut=0.35)
    hands(m, skin, look, None if look == 0 else S.leather(S.DARKHIDE, 4, 0.5))
    face(m, skin, [BLUE, DARK][look], hue, 142 + look, old=look == 0, grim=look)
    beard(m, hue, 143, [2.6, 0.8][look], 1.08)
    long_hair(m, hue, 144, 22.4, fringe=False) if look == 0 else short_hair(m, hue, 144, nape=25, hat=True)
    # A circlet with points and stones.
    stones = S.over(GOLD, (S.every(S.band(31, 31.5), 6, 2), [np.array([190, 40, 50.0]), np.array([60, 110, 200.0])][look]))
    hat(m, [(4.75, 4.75, 30.5, 32)], stones)
    for i, x in enumerate((-4.35, -2.2, 0, 2.2, 4.35)):
        high = 34 if i % 2 == 0 else 33
        for z in (-4.35, 4.35):
            hat(m, [(0.5, 0.4, 32, high, x, z)], GOLD)
            if abs(x) < 4:
                hat(m, [(0.4, 0.5, 32, high, z, x)], GOLD)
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
    m.box((4.9, 6.5, -1.5), (6.4, 11, 2), S.over(S.leather(S.MADDER, 4, 0.46), (lambda p, s: abs(s.n[1]) > 0.7, pages)), hang)
    m.box((-6, 7, -0.6), (-4.8, 11.5, 0.6), S.over(S.even(S.BONE, 0.66), (S.band(9, 9.5), S.MADDER[3])), [("hips", 0.6), ("leg_r", 0.4)])
    boots(m, S.DARKHIDE, 2, seed=1)
    ink = S.over(S.flesh(S.PALE, 5), (S.band(9, 11.2), lambda p, s: S.flesh(S.PALE, 5)(p, s) * [0.5, 0.52, 0.72]))
    hands(m, S.PALE, 5, ink)
    face(m, S.PALE, PALE_BLUE, S.GREY_HAIR, 152, old=1)
    beard(m, S.GREY_HAIR, 153, 4.0, 0.86)
    long_hair(m, S.GREY_HAIR, 154, 22.5, fringe=False)
    cap(m, S.cloth(S.NIGHT, 0.8, 155, 0.46), S.over(S.cloth(S.WINE, 0.4, 3, 0.44), (S.every(S.band(30.6, 31.1), 4), gold)), slouch=0.5, high=1.2)

    def lens():
        glass = S.ahead(-3, -1, 26.75, 28.25)
        m.box((-3.5, 26.25, 4), (-0.5, 28.75, 4.35), S.cut(GOLD, glass), "head")
        m.box((-4.65, 27.5, 0), (-4.5, 28, 4.35), GOLD, "head", small=True).box((-4.65, 27.5, 4.05), (-3.4, 28, 4.35), GOLD, "head", small=True)
    m.mirrored(lens)
    m.box((-0.5, 27.5, 4), (0.5, 28, 4.35), GOLD, "head", small=True)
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
    m.box((1.25, 6.5, m.front(0.75)), (2, 13, m.front(1.15)), rope, [("hips", 0.6), ("leg_l", 0.4)], small=True)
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
    m.box((-1.25, 11.5, m.back(3)), (1.25, 26, m.back(0.6)), S.over(S.cloth(S.GREY, 0.8, 5, 0.62), (S.every(S.band(0, 40), 7, 2, "up"), red)), "chest", (0, 0, 32), (0, 18.5, m.back(1.8)))
    hands(m, S.SKIN, 5, S.leather(S.HIDE, 4, 0.5))
    face(m, S.SKIN, (108, 128, 142), hue, 171, woman=True, grim=0, scar=1.0)
    long_hair(m, hue, 172, braid=True)
    return m


def rook(look, detail=1):
    """Black feathers, a smile and the other half of the seal."""
    m = Body(detail, **LEAN)
    black = S.cloth(S.SOOT, 1, 180, 0.4, joints=(17,))
    feathers = S.scales(S.BLACK_HAIR, 4, 0.42, 1.5, 1.5, S.NIGHT)
    robe(m, S.over(black, (S.band(0.9, 7.5), feathers)), None, wide=0.7, low=1.4, flare=0.5)
    vest = S.over(S.leather(S.DARKHIDE, 7, 0.34), (S.ahead(-0.5, 0.5, 13, 23), S.WINE[3]), (S.every(S.ahead(-1, 1, 13, 22), 4, axis="up"), S.BRASS[5]))
    m.trunk(22.8, 12.6, vest, 0.56, caps=(True, True))
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 1.1, 0.72, 1, 3)
    knife(m, 4.6, 5)
    plume = S.hair(S.BLACK_HAIR, 5, 0.42, 22)
    # A mantle of quills, two rows deep.
    shoulders(m, S.torn(feathers, 20.5, 2.5, 3), 0.2, 18.5)
    shoulders(m, S.torn(plume, 22, 2, 5), 0.5, 20.5)
    cape(m, feathers, 4.8, 4.5, S.cloth(S.WINE, 0.8, 4, 0.4))
    m.box((-1.25, 17, m.front(0.7)), (1.25, 19.5, m.front(1.3)), S.over(GOLD, (S.stamp(("xx.", "xxx", ".xx"), -0.75, 19, letter="x"), S.BRASS[2])), "chest")
    boots(m, S.DARKHIDE, 3, seed=1)
    hands(m, S.PALE, 5, S.leather(S.SOOT, 4, 0.4))
    face(m, S.PALE, GREEN, S.BLACK_HAIR, 181, smile=True)
    long_hair(m, S.BLACK_HAIR, 182, 22.5, fringe=False)
    felt = S.cloth(S.SOOT, 0.7, 5, 0.38)
    hat(m, [(4.6, 4.6, 31, 34), (3.5, 3.5, 34, 35, 0, -0.5)], felt)
    hat(m, [(4.8, 4.8, 31, 32.25)], S.cloth(S.WINE, 0.5, 3, 0.5))
    # A wide brim, turned up on one side.
    m.box((-7.5, 30.5, -7), (6, 31.25, 7), felt, "head").box((5.5, 30.6, -5.5), (6.25, 33, 5.5), felt, "head")
    black = S.over(plume, (S.blots(0.2, 1.0, 3), S.even(S.WINE, 0.5)))
    for k, (dz, high) in enumerate(((0, 38), (1.5, 36.5), (-1.25, 36.75))):
        feather(m, black, -1, -dz, high, small=k > 0)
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
    m.mirrored(lambda: m.box((-7, 25, -0.5), (-6, 27, 0.5), rim, "arm_r", small=True).box((-9.75, 23, -0.5), (-8.75, 25.5, 0.5), rim, "arm_r", small=True))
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
    # The face painted for the living is no use here.
    base = S.over(S.flesh(skin, seed, 0.46), (S.blots(0.24, 1.2, seed), S.flesh(skin, seed, 0.32)))
    ring = S.stamp((".xxxx.", "xxxxxx", "xxxxxx", "xxxxxx", ".xxxx."), 0.5, 29.0, mirror=True, letter="x")
    pit = S.stamp(("xxxx", "xxxx", "xxxx"), 1.0, 28.5, mirror=True, letter="x")
    glow = S.stamp(("xx", "xx"), 1.5, 28.0, mirror=True, letter="x")
    crack = S.stamp(("...x", "..x.", "..xx", ".x..", "x..."), -3.0, 31.5, letter="x")
    nose = S.ahead(-0.5, 0.5, 26, 27)
    cheek = lambda p, s: (s.n[2] > 0.1) & (np.abs(np.abs(p[..., 0]) - 3) < 0.5) & (p[..., 1] < 26.5) & (p[..., 1] > 24.5)  # noqa: E731
    teeth = S.stamp(("x.xx.x", "x.xx.x"), -1.5, 25.5, letter="x")
    mouth = S.stamp(("xxxxxxxx", "xxxxxxxx"), -2.0, 25.5, letter="x")
    paint = S.over(base, (ring, S.flesh(skin, seed, 0.12)), (pit, np.array([6, 12, 16.0])), (nose, S.flesh(skin, seed, 0.1)), (crack, shining((70, 190, 180))), (cheek, S.flesh(skin, seed, 0.22)), (mouth, np.array([10, 18, 20.0])), (teeth, S.BONE[4]),
                   (glow, shining((190, 255, 246))))
    for f in m.head:
        f.paint = paint
    m.faces = [f for f in m.faces if f.part not in ("blink", "speak")]
    return m


def weeds(m, seed, spots, long=4.0):
    """River weed that has caught on it."""
    green = S.over(S.cloth(S.MOSS, 1, seed, 0.36), (S.blots(0.3, 0.7, seed), S.MOSS[4]))
    rng = np.random.default_rng(seed)
    for (x, y, z, bone) in spots:
        k = rng.uniform(0.7, 1.2)
        # Flat against whatever it hangs from.
        out = {"chest": m.front(0.85), "hips": m.front(1.0), "head": 4.7}.get(bone)
        low = y - float(np.round(long * k * 2) / 2)
        if out is None:
            _, a, b, mid = m.arm_outline[0]
            m.box((np.sign(x) * (mid + a + 0.3), low, z - 0.75), (np.sign(x) * (mid + a + 0.55), y, z + 0.75), S.torn(green, low + 1, 1, seed), bone)
        elif bone == "head":
            m.box((np.sign(x) * out, low, z - 0.75), (np.sign(x) * (out + 0.25), y, z + 0.75), S.torn(green, low + 1, 1, seed), bone)
        else:
            m.box((x - 0.75, low, out), (x + 0.75, y, out + 0.25), S.torn(green, low + 1, 1, seed), bone)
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
        m.box((-0.75, 33.5, -4), (0.75, 36.5, 3), crest, "head").box((-0.75, 28, -6.25), (0.75, 35.5, -4), crest, "head")
        weeds(m, 3, [(-3.8, 23.4, 1.6, "chest"), (3.4, 22.6, 3.0, "chest"), (-6.6, 20.8, 1.8, "arm_r"), (3.9, 30.2, 1.0, "head"), (2.0, 13, 3.0, "hips")])
    else:
        h = S.over(S.hair(S.SHROUD, 5, 0.34), (S.blots(0.25, 1.0, 4), S.even(S.MOSS, 0.34)))
        m.crown(33, {FRONT: 30, FRONT_L: 28, FRONT_R: 29, LEFT: 25, RIGHT: 25, BACK_L: 24, BACK_R: 24, BACK: 24}, h, 0.45, teeth=2, seed=5)
        m.mirrored(lambda: m.box((-4.4, 20.5, 2.75), (-3, 28, 4.35), S.torn(h, 21.5, 1.0, 3), "head"))
        weeds(m, 4, [(3.6, 23.4, 1.8, "chest"), (-3.0, 22.2, 3.0, "chest"), (6.6, 20.6, 1.6, "arm_l"), (-3.6, 32.0, -1.0, "head"), (-2.0, 13, 3.0, "hips")], 5)
        # Ribs where the armour has gone.
        m.box((0.5, 14.5, m.front(0.3)), (3, 17.5, m.front(0.6)), S.over(S.plain((10, 20, 22)), (S.every(S.ahead(0, 4, 14, 18), 2, 1, "up"), S.BONE[4])), "torso", small=True)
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
    chain(m, S.metal(S.VERDIGRIS, 3), 1.0, 20)
    m.box((-1, 17, m.front(0.8)), (1, 20, m.front(1.8)), S.over(S.metal(S.VERDIGRIS, 5, 0.5), (S.ahead(-0.5, 0.5, 17.5, 18.5), shining())), "chest")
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

    m.mirrored(lambda: [m.box((x - 0.6, y, z - 0.6), (x + 0.6, y + h, z + 0.6), S.even(S.BONE, 0.5), "arm_r") for x, y, z, h in ((-6, 25, 1.5, 3), (-8, 25, 0, 2.5), (-6.25, 25, -1.75, 2))])
    m.mirrored(lambda: m.arm(20.6, 17.8, bronze, 0.5, caps=(True, True)))
    bracers(m, S.over(bronze, (S.band(13.4, 14.1), rim), (S.band(15.8, 16.8), rim)), 16.8, 13.4, 0.55)
    greaves(m, bronze, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=2, metal=bronze)
    hands(m, S.CLAY, 3, bronze)
    cape(m, S.over(S.cloth(S.SHROUD, 1.3, 220, 0.36), (S.blots(0.24, 2.0, 5), S.cloth(S.MOSS, 0.8, 4, 0.26))), 6.4, 3.0, S.cloth(S.SHROUD, 0.8, 4, 0.2))
    # A great closed helm with a slit that shines.
    face(m, S.CLAY, (20, 20, 20), S.SHROUD, 1)
    m.faces = [f for f in m.faces if not any(b == "head" for i in f.v for b, _ in m.bones[i])]
    slit = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 1] - 28.4) < 0.5) & (np.abs(p[..., 0]) < 3.4)  # noqa: E731
    holes = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 0]) > 0.9) & (np.abs(p[..., 0]) < 3) & (np.floor(p[..., 0] / 0.5).astype(int) % 2 == 0) & (np.floor(p[..., 1] / 0.5).astype(int) % 3 == 0) & (p[..., 1] < 27) & (p[..., 1] > 24.5)  # noqa: E731
    cross = lambda p, s: (s.n[2] > 0.2) & (np.abs(p[..., 0]) < 0.5) & (np.abs(p[..., 1] - 28.4) > 0.5)  # noqa: E731
    helm = S.over(bronze, (cross, rim), (holes, S.VERDIGRIS[0]), (slit, shining((170, 255, 246))))
    hat(m, [(4.75, 4.75, 23.75, 32.75), (3.5, 3.5, 32.75, 34)], helm)
    hat(m, [(5, 5, 29.5, 30.5)], rim)
    horn = S.over(S.even(S.BONE, 0.46), (S.blots(0.4, 1.0, 4), S.even(S.CLAY, 0.4)))
    m.mirrored(lambda: m.box((-7, 30.5, -1.25), (-4.5, 33, 1.25), horn, "head").box((-8.5, 31.5, -1), (-6.75, 35.5, 1), horn, "head").box((-8.25, 35.5, -0.5), (-7.25, 38, 1.25), horn, "head"))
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
    m.strip(0, 1.0, 24, 4.75, cross, 0.8)
    shoulders(m, S.over(cope, (S.band(20.8, 21.6), gold)), 0.7, 20.8)
    collar(m, gold, 0.8, 23.0)
    # A bell without a clapper on his breast.
    bell = S.over(gold, (S.band(16.75, 17.5), shining()))
    f = m.front(1.05)
    m.box((-0.5, 21, f), (0.5, 22, f + 1), bell, "chest").box((-1.25, 18.5, f), (1.25, 21, f + 1.75), bell, "chest").box((-1.75, 17, f), (1.75, 18.5, f + 2.25), bell, "chest")
    boots(m, S.DARKHIDE, 1.6, seed=2)
    hands(m, S.CLAY, 3, S.over(S.flesh(S.CLAY, 3, 0.48), (veins(23, 0.2), shining())))
    dead_face(m, S.CLAY, 232)
    h = S.hair(S.SHROUD, 5, 0.42)
    m.crown(31, {FRONT_L: 29, FRONT_R: 29, LEFT: 24, RIGHT: 24, BACK_L: 24, BACK_R: 24, BACK: 24}, h, 0.4, cap=False, teeth=1.5, seed=3)
    m.mirrored(lambda: m.box((-4.45, 18.5, 2.75), (-3.1, 28, 4.3), S.torn(h, 20, 1.5, 4), "head"))
    beard(m, S.SHROUD, 6, 5.0, 0.86, moustache=False)
    # The mitre, split down the middle, with something burning in the gap.
    front = S.over(S.cloth(S.GREY, 0.8, 9, 0.6), (S.ahead(-0.75, 0.75), S.over(gold, (S.ahead(-0.5, 0.5, 32, 38), shining()))), (S.band(30, 31.6), gold), (S.blots(0.16, 1.2, 4), S.cloth(S.CLAY, 0.7, 4, 0.36)))
    for k in (1, -1):
        hat(m, [(4.6, 1.75, 30, 34, 0, 2.85 * k), (3.5, 1.0, 34, 36, 0, 2.6 * k), (2.25, 0.9, 36, 37.5, 0, 2.5 * k), (1, 0.8, 37.5, 38.75, 0, 2.4 * k)], front)
    m.box((-4.2, 30, -1.2), (4.2, 33.5, 1.2), front, "head")
    m.box((-2.75, 33.5, -1), (2.75, 35.25, 1), shining((150, 250, 242)), "head")
    m.mirrored(lambda: m.box((-2.5, 24.5, -5.1), (-1, 31.5, -4.75), S.over(cope, (S.band(24.5, 25.5), gold)), "head").box((-2.5, 18, -5.0), (-1, 24.75, -4.7), S.over(cope, (S.band(18, 19.5), gold)), "tail_1"))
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
        m.box((4.75, 6.5, -1.75), (6.25, 11, 1.75), S.over(S.leather(S.SOOT, 4, 0.5), (lambda p, s: abs(s.n[1]) > 0.7, S.even(S.BONE, 0.7))), hang)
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
        m.trunk(24, 22.5, scarf, 1.0, caps=(True, True))
        m.box((1, 17, m.front(0.6)), (2.75, 23, m.front(1.0)), scarf, "chest")
        guard_ = S.cloth(S.LINEN, 0.8, 5, 0.5)
        boots(m, S.HIDE, 4.8, S.leather(S.TANNED, 3, 0.5), 2)
        pack = S.over(S.leather(S.HIDE, 6, 0.44), (S.every(S.band(0, 40), 6, 1, "up"), S.DARKHIDE[2]))
        b = m.back(0.5)
        m.box((-3, 13.5, b - 3), (3, 21.5, b), pack, "chest").box((-2, 14, b - 4), (2, 17.5, b - 3), pack, "chest", small=True)
        m.box((-4, 21.5, b - 2.75), (4, 24, b - 0.25), S.over(S.cloth(S.WOAD, 0.8, 5, 0.5), (S.every(S.band(0, 40), 5), S.HIDE[2])), "chest")
        m.mirrored(lambda: m.box((-3.5, 14, m.front(0.45)), (-2.75, 24, m.front(0.7)), S.leather(S.DARKHIDE, 3, 0.5), "chest", small=True).box((-3.5, 24, b), (-2.75, 24.75, m.front(0.7)), S.leather(S.DARKHIDE, 3, 0.5), "chest", small=True))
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
