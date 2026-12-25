"""Those who keep the places under the land: what burnt with the empire's vaults, who was laid in the barrows, what the blight made
of the miners, the trolls, the shades about the ley wells and the brothers who went on praying. Recipes as in townsfolk.py."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT
from people import (BROAD, GIANT, LEAN, STOUT, Body, beard, belt, boots, bracers, cape, cuirass, face, greaves, hands, hat, helmet, hood, patches, pauldrons, ragged,
                    short_hair, shoulders, strap, tassets, trousers)
from townsfolk import chain, collar, dead_face, robe, shining, stole, veins

EMBER, COAL = (255, 142, 44), (255, 214, 130)
CINDER = S.ramp("0c0909", "1d1614", "332a27", "4f4440", "756962")
GRAVE = S.ramp("1a1510", "3a3024", "5f513d", "8a785b", "b7a583")
SICK = S.ramp("14160c", "2f351b", "56602f", "87924a", "bdc57c")
BOIL = (196, 240, 74)
TROLL = S.ramp("131a1a", "2a3a38", "48605a", "6c877c", "9db4a2")
NIGHTSKIN = S.ramp("0c0d24", "1b2050", "343c86", "5b69b6", "98a8e2")
STAR = (190, 170, 255)
CANDLE = (255, 226, 150)


def bare(m, hide, trunk=True):
    """A body with nothing on yet."""
    if trunk:
        m.trunk(23.7, 10.0, hide, 0.0, caps=(False, True))
    m.mirrored(lambda: m.arm(22.9, 12.9, hide, 0.0))
    return m.mirrored(lambda: m.leg(12.2, 1.5, hide, 0.0))


def charred(seed, light=0.36, glow=EMBER, wide=0.13):
    """Burnt black, and still burning inside."""
    return S.over(S.flesh(CINDER, seed, light), (S.blots(0.22, 1.2, seed), S.flesh(CINDER, seed, light - 0.14)), (veins(seed + 1, wide), shining(glow)))


def ribs(m, x0, x1, y0, y1, glow=None):
    """Where neither armour nor flesh is left."""
    dark = S.plain((16, 11, 9)) if glow is None else shining(glow)
    return m.box((x0, y0, m.front(0.3)), (x1, y1, m.front(0.6)), S.over(dark, (S.every(S.ahead(-9, 9, y0, y1 + 1), 2, 1, "up"), S.BONE[4])), "torso", small=True)


# ---- the ashen, in the vaults of the empire

def ash_sentinel(look, detail=1):
    """Stood guard when the fire came, and was not relieved."""
    m = Body(detail, **[BROAD, LEAN][look])
    bronze, rim = S.metal(S.IRON, 3 + look, 0.34, rust=0.35, dents=1.5), S.metal(S.BRASS, 3, 0.52, rust=0.35)
    bare(m, charred(6 + look))
    m.trunk(22.8, 12.6, S.over(S.scales(S.IRON, 4 + look, 0.32, 1.5, 1.5, CINDER), (veins(31 + look, 0.09), shining(EMBER))), 0.46, caps=(True, True))
    strips = S.over(S.leather(S.DARKHIDE, 5, 0.26), (S.every(S.band(0, 12), 3, 1), S.DARKHIDE[0]), (S.every(S.band(6.8, 7.3), 3), S.BRASS[3]))
    m.skirt(12.4, 6.6, strips, 0.5, 0.7)
    ragged(m, S.over(S.cloth(S.MADDER, 1.2, 3, 0.3), (S.blots(0.3, 1.2, 5), S.cloth(CINDER, 1, 4, 0.3))), 6.8, 1.0, look, 2.6)
    belt(m, S.DARKHIDE, S.BRASS, 12.3, 1.2, 0.68, 0, look)
    pauldrons(m, bronze, [1.1, 0.95][look], 3, right=look == 0, left=True, rim=rim)
    bracers(m, bronze, 16.4, 13.6, 0.44)
    greaves(m, bronze, rim=rim)
    boots(m, S.DARKHIDE, 1.6, seed=2)
    hands(m, CINDER, 3)
    dead_face(m, CINDER, 300 + look, light=COAL, cracks=EMBER, hollow=(24, 8, 4))
    if look == 0:
        helmet(m, bronze, rim=rim, cheeks=True)
        crest = S.over(S.hair(S.MADDER, 5, 0.36, 40), (S.band(35.6, 40), shining(EMBER)))
        m.box((-0.75, 33.5, -4), (0.75, 36.5, 3), crest, "head").box((-0.75, 28, -6.25), (0.75, 35.5, -4), crest, "head")
    else:
        helmet(m, bronze, rim=rim)
        ribs(m, 0.5, 3, 14.5, 17.5, EMBER)
        cape(m, S.torn(S.over(S.cloth(S.MADDER, 1.2, 33, 0.3), (S.band(0, 9), S.cloth(CINDER, 1, 4, 0.3))), 9, 3.0, 4), 4.6, 6.0, S.cloth(CINDER, 0.8, 4, 0.2))
    return m


def ash_acolyte(look, detail=1):
    """Fed the fire until it asked for more."""
    m = Body(detail, **LEAN)
    skin = charred(9, 0.4)
    cloth = S.over(S.cloth(S.WINE, 1.3, 310, 0.34, joints=(17,)), (S.band(0, 6.5), S.cloth(CINDER, 1, 4, 0.32)))
    m.mirrored(lambda: m.leg(6, 1.2, skin, 0.0))
    m.mirrored(lambda: m.arm(17, 12.9, skin, 0.0))
    robe(m, cloth, S.over(S.cloth(CINDER, 0.6, 3, 0.3), (S.every(S.band(0, 40), 5), shining(EMBER))), wide=1.7, low=2.6)
    ragged(m, cloth, 2.9, 1.5, 5, 2.2)
    stole(m, S.over(S.cloth(S.OCHRE, 0.7, 4, 0.36), (S.every(S.band(3, 22), 5, 2, "up"), shining(COAL))), 5.0, 1.1, 0.66)
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 0.8, 0.56, 1, tail=False)
    hood(m, cloth, lining=lambda p, s: cloth(p, s) * 0.25)
    hands(m, CINDER, 3, charred(41, 0.4, wide=0.3))
    dead_face(m, CINDER, 311, light=COAL, cracks=EMBER, hollow=(24, 8, 4))
    chain(m, S.metal(S.BRASS, 3, 0.4), 1.0, 20)
    m.box((-1, 17, m.front(0.8)), (1, 20, m.front(1.8)), S.over(S.metal(S.IRON, 5, 0.4), (S.ahead(-0.5, 0.5, 17.5, 19.5), shining(COAL))), "chest")
    return m


def exarch(look, detail=1):
    """Exarch of an imperial vault. The crown told him to keep the furnaces lit."""
    m = Body(detail, **dict(BROAD, shoulders=1.2, chest=1.16, arms=1.25))
    iron, gold = S.metal(S.IRON, 11, 0.32, rust=0.3, dents=1.6), S.metal(S.BRASS, 5, 0.52, rust=0.15)
    bare(m, charred(14, 0.34, wide=0.2))
    heart = lambda p, s: (s.n[2] > 0.3) & (np.abs(p[..., 0]) + np.abs(p[..., 1] - 18.8) < 1.6)  # noqa: E731
    ring = lambda p, s: (s.n[2] > 0.3) & (np.abs(np.abs(p[..., 0]) + np.abs(p[..., 1] - 18.8) - 2.8) < 0.5)  # noqa: E731
    cuirass(m, S.over(iron, (veins(51, 0.1), shining(EMBER)), (ring, gold), (heart, shining(COAL))), gold, 13.0, ridge=0)
    red = S.over(S.cloth(S.MADDER, 1.2, 320, 0.36), (S.band(3.8, 5.2), gold))
    m.skirt(12.6, 3.9, red, 0.6, 0.9)
    ragged(m, S.cloth(CINDER, 1.2, 3, 0.3), 4.2, 1.2, 6, 2.4)
    tassets(m, iron, rim=gold)
    belt(m, S.DARKHIDE, S.BRASS, 12.2, 1.6, 0.95, 0)
    pauldrons(m, S.over(iron, (veins(52, 0.12), shining(EMBER))), 1.4, 4, rim=gold)
    bracers(m, S.over(iron, (S.band(13.4, 14.1), gold), (S.band(15.8, 16.8), gold)), 16.8, 13.4, 0.55)
    greaves(m, iron, rim=gold)
    boots(m, S.DARKHIDE, 4, seed=2, metal=iron)
    hands(m, CINDER, 3, charred(43, 0.36, wide=0.3))
    cape(m, S.torn(S.over(red, (S.band(0, 5), S.cloth(CINDER, 1, 4, 0.28)), (S.band(4.6, 5.2), shining(EMBER))), 3, 2.4, 6), 6.4, 1.0, S.cloth(S.WINE, 0.8, 4, 0.2))
    dead_face(m, CINDER, 321, light=(255, 244, 200), cracks=EMBER, hollow=(40, 12, 4))
    # A crown of nine tapers that never burn down.
    hat(m, [(4.7, 4.7, 30, 32), (4.4, 4.4, 32, 33)], S.over(gold, (S.every(S.band(30.8, 31.6), 3), shining(EMBER))))
    for x, z in ((-4, 4), (-2, 4.4), (0, 4.6), (2, 4.4), (4, 4), (-4.4, 0), (4.4, 0), (-3, -4.2), (3, -4.2)):
        high = 36 + (1.5 if x == 0 else 0.5 if abs(x) == 2 else 0)
        m.box((x - 0.5, 32.5, z - 0.5), (x + 0.5, high, z + 0.5), S.over(S.even(S.BONE, 0.5), (S.band(high - 1.1, 40), shining(COAL))), "head")
    return m


# ---- the barrow folk

def _dust(seed, light=0.44):
    return S.over(S.flesh(GRAVE, seed, light), (S.blots(0.3, 1.0, seed), S.flesh(GRAVE, seed, light - 0.16)))


def barrow_thrall(look, detail=1):
    """Went into the mound with a king, and was not asked."""
    m = Body(detail, **[dict(), LEAN][look])
    bare(m, _dust(3 + look))
    ribs(m, -3, 3, 14, 20)
    iron = S.metal(S.RUST, 4, 0.42, rust=0.8, dents=1.5)
    wool = S.over(patches(S.cloth([S.MOSS, S.RUSSET][look], 1.3, 330 + look, 0.34), S.UMBRA, 3 + look, 0.86), (S.blots(0.2, 1.0, 7), S.cloth(GRAVE, 1, 3, 0.3)))
    m.skirt(12.4, 6.0, wool, 0.42, 0.7)
    ragged(m, wool, 6.4, 1.0, look, 3.0)
    belt(m, S.HIDE, S.RUST, 12.3, 1.2, 0.62, 0, look)
    if look == 0:
        m.trunk(23.6, 17, S.torn(S.mail(S.RUST, 5, 0.32), 19, 2.5, 4), 0.36)
        m.mirrored(lambda: m.arm(22.9, 17.4, S.mail(S.RUST, 5, 0.32), 0.3, caps=(True, True)))
        shoulders(m, S.torn(S.fur(S.BEAR, 3, 0.34), 20.5, 2, 3), 0.5, 20)
    else:
        strap(m, S.leather(S.DARKHIDE, 4, 0.4), True, 0.4, 0.9)
        pauldrons(m, iron, 0.9, 3, right=True, left=False, rim=iron)
    m.mirrored(lambda: m.leg(6.4, 1.6, S.over(S.cloth(S.LINEN, 0.6, 4, 0.26), (S.every(S.band(0, 7), 2, 1, "up"), S.DARKHIDE[2])), 0.26))
    boots(m, S.DARKHIDE, 1.6, seed=2)
    hands(m, GRAVE, 3)
    dead_face(m, S.BONE, 331 + look, light=(236, 196, 96), cracks=(60, 44, 26), hollow=(18, 12, 8))
    if look == 0:
        helmet(m, iron, rim=S.metal(S.BRASS, 3, 0.3, rust=0.6))
    else:
        short_hair(m, S.GREY_HAIR, 7, bald=True)
    beard(m, [S.RED_HAIR, S.GREY_HAIR][look], 332 + look, 3.4, 0.8)
    return m


def barrow_bowman(look, detail=1):
    """Still has arrows."""
    m = barrow_thrall(1, detail)
    hood(m, S.torn(S.cloth(S.FOREST, 1.2, 340, 0.3), 23, 1.5, 4), lining=S.cloth(S.FOREST, 0.6, 3, 0.1))
    return m


def barrow_king(look, detail=1):
    """Sleeps in his ship with everything he ever took."""
    m = Body(detail, **dict(GIANT, shoulders=1.18, chest=1.16, arms=1.26))
    bare(m, _dust(9, 0.42))
    ribs(m, -3.2, 3.2, 14, 18, (120, 200, 170))
    gold, iron = S.metal(S.BRASS, 5, 0.52, rust=0.12), S.metal(S.IRON, 7, 0.36, rust=0.35, dents=1.4)
    rings = S.over(S.mail(S.IRON, 5, 0.36), (S.every(S.band(0, 40), 6, 1, "up"), S.BRASS[3]))
    m.trunk(23.7, 17.5, S.torn(rings, 19, 1.5, 4), 0.34)
    m.mirrored(lambda: m.arm(22.9, 15.6, rings, 0.3, caps=(True, True)))
    m.skirt(12.6, 5.0, S.over(S.cloth(S.NIGHT, 1.2, 350, 0.38), (S.band(5, 6.4), gold)), 0.6, 0.9)
    ragged(m, S.cloth(S.NIGHT, 1.2, 3, 0.3), 5.4, 1.2, 6, 2.6)
    belt(m, S.HIDE, S.BRASS, 12.2, 1.8, 0.9, 1)
    shoulders(m, S.torn(S.fur(S.BEAR, 3, 0.42), 19, 2.5, 3), 0.9, 18.5)
    cape(m, S.torn(S.fur(S.BEAR, 5, 0.34), 3, 3, 4), 6.4, 1.5, S.cloth(S.WINE, 0.8, 4, 0.26))
    chain(m, gold, 1.5, 18.5, 3.2)
    m.box((-1.25, 16.5, m.front(1.3)), (1.25, 19, m.front(1.9)), S.over(gold, (S.ahead(-0.5, 0.5, 17.2, 18.3), shining((120, 220, 190)))), "chest")
    bracers(m, S.over(gold, (S.every(S.band(13, 17), 2, 1, "up"), S.BRASS[2])), 16.6, 13.4, 0.5)
    greaves(m, iron, rim=gold)
    boots(m, S.DARKHIDE, 4, seed=2)
    hands(m, GRAVE, 3)
    dead_face(m, S.BONE, 351, light=(150, 255, 214), cracks=(70, 160, 130), hollow=(10, 18, 14))
    beard(m, S.WHITE_HAIR, 352, 5.5, 1.1)
    m.crown(31, {FRONT_L: 30, FRONT_R: 30, LEFT: 22, RIGHT: 22, BACK_L: 21, BACK_R: 21, BACK: 21}, S.hair(S.WHITE_HAIR, 5, 0.44), 0.42, cap=False, teeth=2, seed=3)
    # Helm and crown in one, with the horns of an aurochs.
    hat(m, [(4.7, 4.7, 29.5, 32.8), (3.4, 3.4, 32.8, 34)], S.over(iron, (S.band(29.5, 30.9), gold), (S.ahead(-0.5, 0.5, 30, 40), gold)))
    for x, z in ((-3.5, 4.4), (0, 4.6), (3.5, 4.4)):
        m.box((x - 0.6, 30.5, z), (x + 0.6, 33 if x else 34, z + 0.7), S.over(gold, (S.band(31, 32), shining((120, 220, 190)))), "head")
    horn = S.over(S.even(S.BONE, 0.44), (S.blots(0.4, 1.0, 4), S.even(S.BONE, 0.3)))
    m.mirrored(lambda: m.box((-7.5, 31, -1.1), (-4.4, 33.2, 1.1), horn, "head").box((-9, 32, -0.9), (-7.2, 36, 0.9), horn, "head").box((-8.7, 36, -0.4), (-7.7, 38.5, 1.2), horn, "head"))
    return m


# ---- the blighted

def _sick(seed, light=0.44):
    return S.over(S.flesh(SICK, seed, light), (S.blots(0.26, 1.2, seed), S.flesh(S.PLUM, seed, light - 0.1)), (veins(seed, 0.14), shining(BOIL)))


def growth(m, spots, seed=0):
    """What grows on them: knots of crystal and rot."""
    rng = np.random.default_rng(seed)
    for x, y, z, bone, big in spots:
        for _ in range(3):
            dx, dy, dz = rng.uniform(-0.8, 0.8, 3) * big
            r = big * rng.uniform(0.35, 0.65)
            m.box((x + dx - r, y + dy - r, z + dz - r), (x + dx + r, y + dy + r * 1.6, z + dz + r), S.over(S.even(S.PLUM, 0.4), (S.blots(0.42, 0.7, seed), shining(BOIL))), bone,
                  tuple(rng.uniform(-24, 24, 3)), (x + dx, y + dy, z + dz), small=True)
    return m


def blighted_miner(look, detail=1):
    """Dug where he was told to."""
    m = Body(detail, **[dict(), STOUT][look])
    skin = _sick(5 + look)
    bare(m, skin)
    trousers(m, patches(S.cloth(S.UMBRA, 1, 6, 0.36, joints=(6,)), S.SOOT, 4, 0.88))
    shirt_ = S.over(patches(S.cloth([S.LINEN, S.SLATE][look], 1.2, 360 + look, 0.3, joints=(17,)), S.HIDE, 5, 0.9), (S.blots(0.24, 1.4, 6), S.cloth(S.SOOT, 1, 3, 0.26)))
    m.trunk(23.4, 11.8, shirt_, 0.24)
    m.mirrored(lambda: m.arm(22.9, 18.5, S.torn(shirt_, 19.5, 1.5, 4), 0.3, caps=(True, False)))
    apron = S.leather(S.HIDE, 6, 0.34)
    m.strip(0, 2.6, 21, 6.4, apron, 0.44)
    belt(m, S.DARKHIDE, S.IRON, 12.4, 1.1, 0.62, 1)
    strap(m, S.leather(S.DARKHIDE, 4, 0.4), look == 0, 0.5, 0.7)
    boots(m, S.DARKHIDE, 5, seed=3)
    hands(m, SICK, 3)
    dead_face(m, SICK, 361 + look, light=(236, 255, 150), cracks=BOIL, hollow=(14, 16, 6))
    leather = S.leather(S.TANNED, 5, 0.36)
    hat(m, [(4.7, 4.7, 30, 32.6), (3.6, 3.6, 32.6, 33.6)], leather)
    # A stub of candle on the cap.
    m.box((-0.5, 32, 4.4), (0.5, 34, 5.4), S.over(S.even(S.BONE, 0.6), (S.band(33.2, 40), shining(BOIL))), "head")
    growth(m, [[(-6.5, 23.5, 0, "arm_r", 1.5), (3, 21, m.back(0.6), "chest", 1.6)], [(6.8, 22.5, 0, "arm_l", 1.7), (-2.5, 22, m.back(0.6), "chest", 1.8), (3.4, 29, -3.4, "head", 1.0)]][look], 5 + look)
    return m


def blighted_foreman(look, detail=1):
    """There is a seam down here that sings, and he means to have it out."""
    m = Body(detail, **dict(GIANT, shoulders=1.3, chest=1.34, waist=1.3, arms=1.55, belly=1.2))
    skin = _sick(15, 0.42)
    bare(m, skin)
    trousers(m, patches(S.cloth(S.UMBRA, 1, 6, 0.32, joints=(6,)), S.SOOT, 4, 0.88))
    hide = S.leather(S.DARKHIDE, 6, 0.36)
    m.strip(0, 3.4, 22, 5.0, S.over(hide, (S.blots(0.2, 1.6, 4), S.leather(S.SOOT, 3, 0.3)), (S.every(S.band(5, 22), 6, 1, "up"), S.IRON[4])), 0.5)
    iron = S.metal(S.IRON, 5, 0.38, rust=0.6, dents=1.4)
    belt(m, S.HIDE, S.IRON, 12.2, 1.8, 0.9, 0)
    pauldrons(m, iron, 1.4, 3, right=False, left=True, rim=iron)
    m.mirrored(lambda: m.arm(16.8, 13.4, S.over(S.leather(S.HIDE, 4, 0.36), (S.every(S.band(13, 17), 2, 1, "up"), S.IRON[3])), 0.42, caps=(True, True)))
    chain(m, S.metal(S.IRON, 3, 0.5), 1.1, 17.5, 3.4)
    boots(m, S.DARKHIDE, 6, seed=5, metal=iron)
    hands(m, SICK, 3)
    dead_face(m, SICK, 371, light=(240, 255, 170), cracks=BOIL, hollow=(16, 20, 6))
    beard(m, S.BLACK_HAIR, 372, 4.0, 1.1)
    # Half of him is no longer his own.
    growth(m, [(-7.5, 25, 0.5, "arm_r", 2.6), (-8.4, 20.5, 0.5, "arm_r", 1.9), (-3.8, 23.6, 2.6, "chest", 1.8), (-3, 22, m.back(0.8), "chest", 2.8), (2.4, 20, m.back(0.8), "chest", 2.0), (-3.4, 31.5, -1.4, "head", 1.9)], 9)
    hat(m, [(4.75, 4.75, 30, 32.5), (4.0, 4.0, 32.5, 33.5)], iron)
    return m


# ---- trolls

def _troll(m, seed, light=0.44):
    hide = S.over(S.flesh(TROLL, seed, light), (S.blots(0.2, 1.8, seed), S.flesh(TROLL, seed, light - 0.13)), (S.blots(0.12, 0.7, seed + 3), S.even(S.MOSS, 0.42)))
    return bare(m, hide), hide


def _troll_head(m, seed, tusks=2.0, big=0.0):
    """Mostly jaw. Small eyes far under the brow, and tusks."""
    face(m, TROLL, (232, 176, 50), S.BLACK_HAIR, seed, grim=1, old=1, nose=1, mouth=1)
    hide = S.over(S.flesh(TROLL, seed, 0.42), (S.blots(0.24, 1.0, seed), S.flesh(TROLL, seed, 0.3)))
    m.box((-4.2 - big, 23.2, 1.5), (4.2 + big, 26.4, 5.4 + big), hide, "head")
    m.box((-4.1, 28.9, 3.4), (4.1, 30.3, 5.0), hide, "head")
    m.box((-1.4, 26, 3.8), (1.4, 28.4, 6.2), hide, "head")
    ivory = S.over(S.even(S.BONE, 0.56), (S.band(24, 25), S.even(S.BONE, 0.34)))
    m.mirrored(lambda: m.box((-4.0 - big, 24.4, 4.9 + big), (-3.0 - big, 24.9 + tusks, 5.9 + big), ivory, "head", small=True))
    m.mirrored(lambda: m.box((-6.6, 26.5, -0.8), (-4, 28.6, 0.4), hide, "head", (0, 0, -18), (-4, 27.5, 0)))
    return m


def trollkin(look, detail=1):
    """Not grown yet."""
    m, hide = _troll(Body(detail, **[dict(BROAD, arms=1.3), dict(GIANT, arms=1.42, waist=1.3, belly=0.9)][look]), 380 + look)
    pelt = S.fur([S.WOLF, S.BEAR][look], 4, 0.4)
    m.skirt(12.4, 7.4, S.torn(pelt, 8.6, 2, 3), 0.44, 0.8)
    m.skirt(12.3, 9.2, S.leather(S.HIDE, 3, 0.3), 0.3, 0.6)
    belt(m, S.HIDE, S.BONE, 12.3, 1.2, 0.7, 0, tail=False)
    shoulders(m, S.torn(pelt, 20.5, 2.5, 4), 0.5, 19.5)
    if look:
        chain(m, S.even(S.BONE, 0.6), 0.9, 18.5, 3.0)
    else:
        strap(m, S.leather(S.DARKHIDE, 4, 0.4), True, 0.7, 0.9)
    m.mirrored(lambda: m.arm(16.6, 14.2, S.over(S.cloth(S.LINEN, 0.6, 4, 0.3), (S.every(S.band(13, 17), 2, 1, "up"), S.DARKHIDE[2])), 0.3, caps=(True, True)))
    hands(m, TROLL, 3)
    _troll_head(m, 381 + look, 1.6 + look * 0.6)
    m.box((-0.75, 31.5, -4), (0.75, 34.5, 2.5), S.torn(S.hair(S.BLACK_HAIR, 4, 0.4), 32, 0.5, 3), "head")
    return m


def troll_mother(look, detail=1):
    """Everything in the lair is hers, and so was everything it ate."""
    m, hide = _troll(Body(detail, **dict(GIANT, shoulders=1.4, chest=1.44, waist=1.5, hips=1.3, arms=1.75, legs=1.3, depth=1.4, belly=1.8)), 390, 0.42)
    pelt = S.fur(S.BEAR, 4, 0.38)
    m.skirt(12.6, 5.4, S.torn(pelt, 7.0, 2.6, 3), 0.6, 1.0)
    m.skirt(12.5, 7.4, S.leather(S.HIDE, 3, 0.3), 0.42, 0.8)
    belt(m, S.HIDE, S.BONE, 12.2, 1.8, 0.95, 0, tail=False)
    m.trunk(22.4, 18.6, S.torn(S.leather(S.HIDE, 5, 0.32), 19.4, 1, 3), 0.4)
    shoulders(m, S.torn(S.fur(S.WOLF, 3, 0.42), 19, 3, 3), 1.0, 18)
    # Moss and stones have settled on her back.
    rng = np.random.default_rng(4)
    for _ in range(9):
        x, y = rng.uniform(-4, 4), rng.uniform(15, 24)
        r = rng.uniform(0.7, 1.5)
        m.box((x - r, y - r, m.back(1.4) - r), (x + r, y + r, m.back(0.4)), S.over(S.even(S.SLATE, 0.44), (S.blots(0.4, 0.9, 3), S.even(S.MOSS, 0.5))), "chest", tuple(rng.uniform(-20, 20, 3)), (x, y, m.back(1.0)))
    chain(m, S.even(S.BONE, 0.62), 1.4, 16.5, 4.0)
    for x, y in ((-2.2, 18.2), (0, 16.2), (2.2, 18.2)):
        m.box((x - 0.8, y - 1.6, m.front(1.4)), (x + 0.8, y, m.front(2.4)), S.over(S.even(S.BONE, 0.58), (S.ahead(x - 0.6, x + 0.6, y - 1.0, y - 0.4), S.BONE[0])), "chest", small=True)
    hands(m, TROLL, 3)
    _troll_head(m, 391, 3.4, 0.6)
    mane = S.hair(S.UMBRA, 4, 0.36)
    m.crown(33, {FRONT: 31, FRONT_L: 30, FRONT_R: 30, LEFT: 22, RIGHT: 22, BACK_L: 19, BACK_R: 19, BACK: 19}, mane, 0.7, teeth=3, seed=5)
    return m


# ---- about the wells

def _night(seed, light=0.5):
    return S.over(S.flesh(NIGHTSKIN, seed, light), (S.blots(0.09, 0.5, seed), shining((230, 224, 255))), (veins(seed + 2, 0.12), shining(STAR)))


def ley_shade(look, detail=1):
    """Whoever drinks from the well long enough forgets to go home, and then who went."""
    m = Body(detail, **[LEAN, dict()][look])
    skin = _night(400 + look)
    bare(m, skin)
    veil = S.over(S.cloth([S.PLUM, S.NIGHT][look], 1.4, 400 + look, 0.4, joints=(17,)), (S.blots(0.05, 0.5, 6), shining((214, 206, 255))))
    robe(m, S.torn(veil, 3.5, 3, 4), None, wide=[1.6, 0.8][look], low=1.2, flare=0.8)
    ragged(m, veil, 3.0, 1.4, 3 + look, 2.2)
    shoulders(m, S.torn(veil, 20, 2.5, 5), 0.5, 18.5)
    m.strip(0, 0.9, 22, 5.0, S.over(S.cloth(S.SKY, 0.6, 3, 0.46), (S.every(S.band(3, 22), 5, 2, "up"), shining(STAR))), 0.62)
    hands(m, NIGHTSKIN, 3, skin)
    dead_face(m, NIGHTSKIN, 401 + look, light=(244, 240, 255), cracks=STAR, hollow=(8, 6, 26))
    if look == 0:
        hood(m, S.torn(veil, 23, 1.5, 4), lining=lambda p, s: veil(p, s) * 0.2)
    else:
        m.crown(32, {FRONT_L: 30, FRONT_R: 30, LEFT: 21, RIGHT: 21, BACK_L: 18, BACK_R: 18, BACK: 18}, S.over(S.hair(S.SKY, 5, 0.5), (S.blots(0.06, 0.4, 5), shining(STAR))), 0.45, teeth=3, seed=3)
    return m


def listener(look, detail=1):
    """Put an ear to the ground four hundred years ago, and has not dared to move it since."""
    m = Body(detail, **dict(LEAN, shoulders=1.14, arms=1.05))
    skin = _night(410, 0.54)
    m.mirrored(lambda: m.arm(17, 12.9, skin, 0.0))
    silver = S.metal(S.STEEL, 5, 0.6)
    deep = S.over(S.cloth(S.NIGHT, 1.3, 411, 0.36, joints=(17,)), (S.blots(0.05, 0.5, 6), shining((226, 220, 255))))
    robe(m, deep, S.over(silver, (S.every(S.band(0, 40), 3), shining(STAR))), wide=2.2, low=0.9, flare=0.9, band=1.8)
    m.strip(0, 1.2, 24, 4.0, S.over(S.cloth(S.SKY, 0.8, 3, 0.5), (S.every(S.band(3, 24), 6, 3, "up"), shining(STAR))), 0.7)
    shoulders(m, S.over(S.cloth(S.PLUM, 1.0, 4, 0.4), (S.band(18.6, 19.6), silver)), 0.8, 18.6)
    collar(m, silver, 0.9, 22.8)
    cape(m, S.over(S.torn(deep, 1.6, 1.6, 4), (S.band(1.6, 2.6), shining((120, 110, 220)))), 6.0, 0.6, S.cloth(S.PLUM, 0.8, 4, 0.24))
    hands(m, NIGHTSKIN, 3, skin)
    dead_face(m, NIGHTSKIN, 412, light=(255, 255, 255), cracks=STAR, hollow=(8, 6, 30))
    # Blindfolded; it is listening.
    m.crown(29.5, {k: 27.4 for k in range(8)}, S.cloth(S.SKY, 0.5, 3, 0.5), 0.3, cap=False)
    m.crown(32, {FRONT_L: 31, FRONT_R: 31, LEFT: 20, RIGHT: 20, BACK_L: 16, BACK_R: 16, BACK: 16}, S.over(S.hair(S.WHITE_HAIR, 5, 0.5), (S.blots(0.06, 0.4, 5), shining(STAR))), 0.5, teeth=2, seed=3)
    # A broken ring hangs about its head, a star in every gap.
    ring = S.over(silver, (S.every(S.band(0, 40), 4), shining(STAR)))
    for x0, z0, x1, z1 in ((-4, 7, 4, 7.8), (-4, -7.8, 4, -7), (-7.8, -4, -7, 4), (7, -4, 7.8, 4)):
        m.box((x0, 32.2, z0), (x1, 33.0, z1), ring, "head", small=True)
    for x, z in ((-6, 6), (6, 6), (-6, -6), (6, -6)):
        m.box((x - 0.6, 32, z - 0.6), (x + 0.6, 33.2, z + 0.6), shining((235, 228, 255)), "head", (0, 45, 0), (x, 32.6, z), small=True)
    return m


# ---- the brothers in the crypts

def bone_monk(look, detail=1):
    """Kept his vow of silence, his fast and his watch, in that order, and then all of them at once."""
    m = Body(detail, **LEAN)
    bone = S.over(S.even(S.BONE, 0.5), (S.blots(0.3, 0.8, 5 + look), S.even(S.BONE, 0.34)))
    m.mirrored(lambda: m.leg(6, 1.2, bone, -0.4))
    m.mirrored(lambda: m.arm(17, 12.9, bone, -0.4))
    habit = S.over(patches(S.cloth([S.UMBRA, S.GREY][look], 1.4, 420 + look, 0.34, joints=(17,)), S.SOOT, 5, 0.93), (S.blots(0.14, 1.4, 6), S.cloth(S.SOOT, 1, 3, 0.26)))
    robe(m, habit, None, wide=1.5, low=2.4)
    ragged(m, habit, 2.8, 1.2, 4 + look, 2.0)
    if look == 1:
        m.trunk(22.6, 14.4, S.torn(S.mail(S.IRON, 5, 0.3), 15.6, 1.2, 4), 0.62)
        pauldrons(m, S.metal(S.IRON, 5, 0.36, rust=0.5), 0.9, 3, right=True, left=False)
    rope = S.over(S.cloth(S.LINEN, 0.3, 4, 0.44), (S.every(S.band(0, 40), 2), S.LINEN[1]))
    m.trunk(13.2, 12.4, rope, 0.66, caps=(True, True))
    m.box((1.25, 5.5, m.front(0.85)), (2, 13, m.front(1.25)), rope, [("hips", 0.6), ("leg_l", 0.4)], small=True)
    hands(m, S.BONE, 3)
    dead_face(m, S.BONE, 421 + look, light=CANDLE, cracks=(70, 56, 40), hollow=(16, 11, 8))
    hood(m, habit, lining=lambda p, s: habit(p, s) * 0.22)
    chain(m, S.even(S.OAK, 0.5), 0.86, 18, 2.6)
    m.box((-0.4, 15, m.front(0.8)), (0.4, 18.2, m.front(1.3)), S.wood(S.OAK, 3), "chest", small=True).box((-1.2, 16.6, m.front(0.8)), (1.2, 17.4, m.front(1.3)), S.wood(S.OAK, 3), "chest", small=True)
    return m


def abbot(look, detail=1):
    """The Hollow Abbot. The candles are the brothers he outlived."""
    m = Body(detail, **dict(BROAD, shoulders=1.16, arms=1.1))
    bone = S.over(S.even(S.BONE, 0.52), (S.blots(0.3, 0.8, 5), S.even(S.BONE, 0.34)))
    m.mirrored(lambda: m.arm(17, 12.9, bone, -0.3))
    gold = S.metal(S.BRASS, 5, 0.46, rust=0.25)
    white = S.over(S.cloth(S.LINEN, 1.3, 430, 0.42, joints=(17,)), (S.blots(0.22, 2.0, 5), S.cloth(S.UMBRA, 0.9, 4, 0.36)))
    robe(m, white, gold, wide=2.0, low=0.9, flare=0.8, band=1.6)
    ragged(m, white, 1.4, 2.0, 5, 1.4)
    cope = S.over(S.cloth(S.WINE, 1.0, 431, 0.36), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor((p[..., 0] + p[..., 2]) / s.fine).astype(int)) % 9 == 0, S.even(S.BRASS, 0.42)))
    m.trunk(23.6, 12.4, cope, 0.66)
    m.skirt(12.6, 3.8, S.over(cope, (S.band(3.7, 5.0), gold)), 0.7, 0.85, keep=lambda k, s: s != FRONT)
    ribs(m, -2.0, 2.0, 14.5, 20.5, (255, 196, 96))
    shoulders(m, S.over(cope, (S.band(19.4, 20.4), gold)), 0.9, 19.4)
    cape(m, S.over(S.torn(cope, 1.4, 1.6, 4), (S.band(1.4, 2.8), gold)), 6.2, 0.8, S.cloth(S.SOOT, 0.8, 4, 0.2))
    collar(m, gold, 0.9, 22.9)
    hands(m, S.BONE, 3)
    dead_face(m, S.BONE, 432, light=(255, 240, 190), cracks=(255, 190, 90), hollow=(22, 12, 6))
    wax = S.over(S.even(S.BONE, 0.62), (S.blots(0.3, 0.8, 3), S.even(S.BONE, 0.46)))

    def candle(x, z, low, high, bone_, r=0.6):
        m.box((x - r, low, z - r), (x + r, high, z + r), S.over(wax, (S.band(high - 0.9, 60), shining(CANDLE))), bone_, small=r < 0.6)
    # A crown of tallow has run down over his skull.
    hat(m, [(4.5, 4.5, 30.6, 32.6), (3.6, 3.6, 32.6, 33.4)], S.torn(wax, 31.4, 1.4, 4))
    for i, (x, z) in enumerate(((-3.2, 3.2), (-1.0, 3.6), (1.4, 3.4), (3.3, 2.6), (3.4, -0.6), (-3.4, 0.2), (0.2, 0), (-2.4, -3), (2.2, -3.2))):
        candle(x, z, 32.4, 35 + (i * 7 % 5) * 0.5, "head")
    for x in (-6.4, -5.0, 5.0, 6.4):
        candle(x, 0.6 if abs(x) > 6 else -0.8, 24.8, 27 + abs(x) % 1.2, "chest", 0.55)
    return m


ROLES = {"ash_sentinel": (ash_sentinel, 2), "ash_acolyte": (ash_acolyte, 1), "exarch": (exarch, 1), "barrow_thrall": (barrow_thrall, 2), "barrow_bowman": (barrow_bowman, 1),
         "barrow_king": (barrow_king, 1), "blighted_miner": (blighted_miner, 2), "blighted_foreman": (blighted_foreman, 1), "trollkin": (trollkin, 2), "troll_mother": (troll_mother, 1),
         "ley_shade": (ley_shade, 2), "listener": (listener, 1), "bone_monk": (bone_monk, 2), "abbot": (abbot, 1)}
