"""The people of the Ostrane and those who lie under it: everybody `people.py` dresses beyond outlaws and farmhands."""
import numpy as np

import paint as P
from people import Person, beard, belt, body, boots, bracers, face, hair, head, hood, skirt

BLUE_EYES, BROWN_EYES, GREEN_EYES, GREY_EYES = (np.array(c, float) for c in ((74, 104, 130), (74, 50, 34), (70, 100, 66), (104, 112, 116)))
WINE = P.hexes("250f16", "3a1722", "532231", "6e3043", "894558")
NIGHT = P.hexes("14161f", "1f2330", "2c3244", "3c445a", "505a72")
CREAM = P.hexes("8d8168", "aca083", "c9bd9e", "ded4b8", "efe8d2")
BLACK_HAIR = P.hexes("0d0b0c", "17141a", "242029", "332e3a", "453f4c")
AUBURN = P.hexes("29110b", "42190f", "5e2716", "7c3820", "9a4e30")
GOLD = P.hexes("5a3f10", "8a641c", "b98d30", "ddb552", "f3d98c")
DROWNED = P.hexes("26373a", "3a5150", "547068", "728c80", "93a899")
SHROUD = P.hexes("1b2426", "2a3738", "3c4c4a", "52635e", "6b7d75")
VERDIGRIS = P.hexes("1e2e2b", "2f4a43", "47695e", "658a7b", "8aac9b")
LEY = np.array([132, 255, 240.0])


# ---- cuts of cloth

def front(p, side):
    return side == "north"


def robe(m, paint, wide=0.55, low=1, sleeves=0.35, trim=None):
    """Falls from the belt to the feet, split between the legs so that it walks."""
    hem = P.over(paint, (lambda p, s, x: p[..., 1] < low + 1, trim)) if trim is not None else paint
    m.both("leg", (-4, 6, -2), (4, 6, 4), paint, wide)
    m.both("shin", (-4, low, -2), (4, 6 - low, 4), hem, wide + 0.2)
    m.add("hips", (-4, 10, -2), (8, 3, 4), paint, wide - 0.05)
    m.both("forearm", (-8, 14, -2), (4, 3, 4), P.over(paint, (lambda p, s, x: p[..., 1] < 15, trim)) if trim is not None else paint, sleeves)


def cloak(m, paint, collar=None, long=True):
    m.add("chest", (-5, 21, -4), (10, 4, 2), paint, 0.25)
    m.add("chest", (-5, 15, -4), (10, 7, 1), paint, 0.2)
    m.add("torso", (-5, 11, -4), (10, 6, 1), paint, 0.26)
    if long:
        m.both("leg", (-5, 5, -4), (5, 7, 1), paint, 0.2)
    if collar is not None:
        m.add("chest", (-5, 22, -3), (10, 3, 6), collar, 0.3)


def tabard(m, left, right, charge=None, seed=0, length=5):
    """Parted in two colours, with a wheat ear on the breast."""
    a, b = P.cloth(left, 0.25, 0.1, seed=seed, light=0.6), P.cloth(right, 0.25, 0.1, seed=seed + 1, light=0.6)
    paint = P.over(a, (lambda p, s, x: (p[..., 0] > 0) == (s != "south"), b))
    if charge is not None:
        def ear(p, s, x):
            u, v = np.floor(p[..., 0] + 0.001), np.floor(p[..., 1])
            stem = (np.isin(u, (-1, 0))) & (v >= 17) & (v <= 19)
            grains = (np.abs(p[..., 0]) < 2.6 - np.abs(v - 21) * 0.5) & (v >= 20) & (v <= 22) & ((u + v) % 2 == 0)
            return (s in ("north", "south")) & (stem | grains)
        paint = P.over(paint, (ear, charge))
    m.add("chest", (-4, 17, -2), (8, 7, 4), paint, 0.42)
    m.add("waist", (-4, 16, -2), (8, 2, 4), paint, 0.36)
    m.add("torso", (-4, 12, -2), (8, 5, 4), paint, 0.42)
    m.add("hips", (-4, 11, -2), (8, 2, 4), paint, 0.44)
    m.both("leg", (-4, 12 - length, -2), (4, length, 4), P.over(P.cloth(left, 0.25, 0.1, seed=seed, light=0.6)), 0.36)


def mail_shirt(m, colours, seed=0, skin=P.SKIN, legs=None, hose=None):
    ring = P.mail(colours, seed)
    hose = hose or P.cloth(P.WOOL, 0.3, seed=seed, light=0.42)
    body(m, ring, ring, ring, P.leather(P.HIDE, seed, 0.5), skin, legs or hose, legs or hose, 0.2, 0.22, hand=P.leather(P.DARKHIDE, seed, 0.6))
    m.both("leg", (-4, 8, -2), (4, 4, 4), ring, 0.26)


def kettle_hat(m, colours, seed=0):
    iron = P.metal(colours, seed, 0.58)
    m.add("head", (-4, 30, -4), (8, 3, 8), iron, 0.42).add("head", (-3, 33, -3), (6, 1, 6), iron, 0.3)
    m.add("head", (-6, 29, -6), (12, 1, 12), iron, 0.08).add("head", (-7, 29, -4), (14, 1, 8), iron, 0.02)


def coif(m, colours, seed=0):
    ring = P.mail(colours, seed)
    m.add("head", (-4, 31, -4), (8, 1, 8), ring, 0.32).add("head", (-4, 24, -4), (8, 7, 4), ring, 0.32)
    m.add("head", (-4, 24, 0), (1, 7, 3), ring, 0.3).add("head", (3, 24, 0), (1, 7, 3), ring, 0.3).add("head", (-3, 23, 2), (6, 1, 2), ring, 0.4)
    m.add("chest", (-5, 21, -3), (10, 3, 6), ring, 0.16)


def pauldrons(m, paint, big=False):
    m.both("arm", (-9, 20, -3), (5, 3, 6), paint, 0.05 if not big else 0.4)
    m.both("arm", (-8, 18, -2), (4, 2, 4), paint, 0.42)


def greaves(m, paint):
    m.both("shin", (-4, 1, -2), (4, 5, 4), paint, 0.34)
    m.both("knee", (-4, 5, 1), (4, 2, 2), paint, 0.1)


def cap(m, paint, brim=False, high=2):
    m.add("head", (-4, 31, -4), (8, high, 8), paint, 0.5)
    if brim:
        m.add("head", (-5, 31, -5), (10, 1, 10), paint, 0.2)


def long_hair(m, colours, seed, braid=False):
    hair(m, colours, seed, back=8, sides=7)
    h = P.hair(colours, seed + 1)
    if braid:
        m.add("chest", (-1, 16, -4), (2, 8, 2), h, 0.0).add("chest", (-1, 15, -4), (2, 1, 2), P.cloth(P.MADDER, 0.2, 0.1, False, 3), 0.1)
    else:
        m.add("head", (-4, 21, -5), (8, 5, 2), h, 0.2)


# ---- village

def commoner(look):
    """Looks three to five; the first three are in people.py."""
    m = Person()
    if look == 4:
        skin, hue = P.PALE, P.RED_HAIR
        tunic = P.cloth(P.MOSS, 0.34, 0.1, seed=50, light=0.55)
        hose = P.cloth(P.LINEN, 0.3, seed=51, light=0.36)
        body(m, tunic, tunic, P.cloth(P.LINEN, 0.35, seed=52, light=0.55), P.cloth(P.LINEN, 0.35, seed=52, light=0.55), skin, hose, hose, 0.12, 0.08)
        skirt(m, tunic, 5, 0.32)
        belt(m, P.HIDE, P.BRASS, seed=5)
        boots(m, P.HIDE, 3, seed=6)
        head(m, face(skin, GREEN_EYES, hue, 41, tired=False), skin, 41)
        hair(m, hue, 42, back=6)
        hood(m, P.cloth(P.OCHRE, 0.35, seed=53, light=0.5), up=False)
        return m
    skin, hue = (P.TAN, BLACK_HAIR) if look == 3 else (P.SKIN, P.GREY_HAIR)
    wool = P.MADDER if look == 3 else P.WOOL
    gown = P.cloth(wool, 0.36, 0.1, seed=60 + look, light=0.55)
    sleeve = P.cloth(P.LINEN if look == 3 else P.MOSS, 0.3, seed=61, light=0.55)
    body(m, gown, gown, sleeve, sleeve, skin, gown, gown, 0.04, 0.1)
    robe(m, gown, 0.5, 2, 0.1)
    boots(m, P.HIDE, 2, seed=7)
    if look == 3:
        # Laced bodice, bare head with a scarf tied over it.
        bodice = P.over(P.cloth(P.SOOT, 0.25, seed=62, light=0.5), (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1) & (np.floor(p[..., 1]) % 2 == 0), P.LINEN[4]))
        m.add("torso", (-4, 13, -2), (8, 5, 4), bodice, 0.24)
        head(m, face(skin, BROWN_EYES, hue, 43, tired=False, woman=True), skin, 43, nose=1)
        long_hair(m, hue, 44, braid=True)
        scarf = P.over(P.cloth(P.OCHRE, 0.3, 0.1, seed=63, light=0.6), (lambda p, s, x: P.grain(p, 5) > 0.86, P.LINEN[4]))
        m.add("head", (-4, 31, -4), (8, 1, 7), scarf, 0.52).add("head", (-4, 28, -4), (8, 4, 2), scarf, 0.5)
    else:
        shawl = P.cloth(P.WOAD, 0.4, 0.2, seed=64, light=0.5)
        m.add("chest", (-5, 19, -3), (10, 5, 6), shawl, 0.2).add("torso", (-3, 13, 2), (3, 7, 1), shawl, 0.1)
        belt(m, P.HIDE, P.IRON, 12, 0.34, True)
        head(m, face(skin, BLUE_EYES, hue, 45, old=True), skin, 45)
        hair(m, hue, 46, back=5)
        wimple = P.cloth(P.LINEN, 0.25, 0.1, False, 65, 0.7)
        m.add("head", (-4, 31, -4), (8, 1, 8), wimple, 0.45).add("head", (-4, 24, -4), (8, 7, 5), wimple, 0.42).add("head", (-3, 22, -3), (6, 2, 6), wimple, 0.3)
    return m


def merchant(look):
    m = Person()
    skin = [P.TAN, P.SKIN][look]
    velvet = P.cloth([WINE, P.MOSS][look], 0.4, 0.06, seed=70 + look, light=0.6)
    trim = P.over(velvet, (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1.01), GOLD[3]))
    linen = P.cloth(P.LINEN, 0.3, seed=71, light=0.68)
    hose = P.cloth(NIGHT, 0.3, seed=72, light=0.5)
    body(m, trim, trim, velvet, linen, skin, hose, hose, 0.35, 0.3)
    if look == 0:
        skirt(m, trim, 6, 0.55)
        m.add("torso", (-4, 12, 1), (8, 5, 2), velvet, 0.25)  # good living
    else:
        robe(m, velvet, 0.55, 1, 0.3, GOLD[2])
    belt(m, P.DARKHIDE, GOLD, 12, 0.66, True)
    m.add("hips", (4, 9, -1), (2, 3, 3), P.leather(P.HIDE, 8, 0.6, stitch=True), 0.25)
    m.add("chest", (-5, 21, -3), (10, 3, 6), P.fur(P.FUR, 73, 0.55), 0.3)
    boots(m, P.DARKHIDE, 3, seed=9)
    if look == 0:
        hue = P.BROWN_HAIR
        head(m, face(skin, BROWN_EYES, hue, 74, beard=hue, tired=False), skin, 74)
        hair(m, hue, 75, back=6)
        beard(m, hue, 76, 1)
    else:
        hue = AUBURN
        head(m, face(skin, GREEN_EYES, hue, 77, tired=False, woman=True), skin, 77, nose=1)
        long_hair(m, hue, 78)
    beret = P.cloth([WINE, P.MADDER][look], 0.3, 0.05, False, 79, 0.65)
    m.add("head", (-5, 32, -5), (10, 2, 10), beret, 0.1).add("head", (-4, 31, -4), (8, 1, 8), P.flat(GOLD[2]), 0.45)
    m.add("head", (3, 33, -1), (1, 3, 3), P.cloth(CREAM, 0.4, 0.2, False, 80, 0.8), -0.1, turn=(-20, 0, -18))
    return m


def smith(look):
    m = Person()
    skin = P.TAN
    arms = P.over(P.flesh(skin, 81, 0.58), (lambda p, s, x: P.grain(p, 82) > 0.88, P.SOOT[2]))
    shirt = P.cloth(P.SOOT, 0.35, 0.2, seed=83, light=0.62)
    hose = P.cloth(P.WOOL, 0.3, seed=84, light=0.4)
    body(m, shirt, shirt, arms, arms, skin, hose, hose, 0.15, 0.22)
    m.both("arm", (-8, 21, -2), (4, 3, 4), shirt, 0.35)
    apron = P.over(P.leather(P.HIDE, 85, 0.5, stitch=True), (lambda p, s, x: P.noise(p, (2, 2, 2), 86) > 0.74, P.DARKHIDE[1]))
    m.add("chest", (-3, 16, 2), (6, 7, 1), apron, 0.1).add("torso", (-4, 11, 2), (8, 6, 1), apron, 0.15).both("leg", (-4, 4, 2), (4, 8, 1), apron, 0.18)
    belt(m, P.DARKHIDE, P.IRON, 12, 0.45, False)
    m.add("hips", (4, 7, -1), (1, 5, 2), P.metal(P.IRON, 87), 0.1).add("hips", (-6, 8, 0), (1, 4, 1), P.wood(P.OAK), 0.1)
    m.both("hand", (-8, 12, -2), (4, 3, 4), P.leather(P.DARKHIDE, 88, 0.5), 0.12)
    boots(m, P.DARKHIDE, 4, seed=10)
    head(m, face(skin, BROWN_EYES, BLACK_HAIR, 89, beard=BLACK_HAIR), skin, 89)
    beard(m, BLACK_HAIR, 90, 3)
    m.add("head", (-4, 29, -4), (8, 1, 8), P.leather(P.HIDE, 91), 0.3).add("head", (-4, 30, -4), (8, 2, 8), P.hair(BLACK_HAIR, 92, 0.4), 0.12)
    return m


def priest(look):
    m = Person()
    skin = P.PALE
    habit = P.cloth(CREAM, 0.34, 0.08, seed=100, light=0.6)
    body(m, habit, habit, habit, habit, skin, habit, habit, 0.15, 0.15)
    robe(m, habit, 0.55, 1, 0.42, GOLD[2])
    stole = P.over(P.cloth(P.WOAD, 0.25, 0.05, seed=101, light=0.62), (lambda p, s, x: np.floor(p[..., 1]) % 5 == 0, GOLD[3]))
    for x in (-3, 1):
        m.add("chest", (x, 17, 2), (2, 7, 1), stole, 0.12).add("torso", (x, 11, 2), (2, 6, 1), stole, 0.16)
        m.add("leg_r" if x < 0 else "leg_l", (x, 6, 2), (2, 6, 1), stole, 0.28)
    m.add("chest", (-5, 21, -3), (10, 3, 6), P.cloth(P.WOAD, 0.3, 0.06, seed=102, light=0.6), 0.15)
    m.add("chest", (-1, 18, 3), (2, 2, 1), P.metal(GOLD, 103, 0.7), -0.05)
    belt(m, P.HIDE, GOLD, 12, 0.5, False)
    head(m, face(skin, GREY_EYES, P.GREY_HAIR, 104, old=True, tired=False), skin, 104)
    h = P.hair(P.GREY_HAIR, 105, 0.6)
    m.add("head", (-4, 27, -4), (8, 3, 2), h, 0.35).add("head", (-4, 27, -3), (1, 3, 4), h, 0.32).add("head", (3, 27, -3), (1, 3, 4), h, 0.32)  # a tonsure
    beard(m, P.GREY_HAIR, 106, 2)
    return m


def reeve(look):
    """Maud: sixty winters, one good coat, a ring of keys and a tally stick."""
    m = Person()
    skin = P.SKIN
    coat = P.cloth(P.WOAD, 0.32, 0.08, seed=110, light=0.6)
    gown = P.cloth(P.WOOL, 0.34, 0.08, seed=111, light=0.58)
    body(m, coat, coat, coat, P.cloth(P.LINEN, 0.3, seed=112, light=0.6), skin, gown, gown, 0.2, 0.18)
    robe(m, gown, 0.5, 2, 0.05)
    m.both("leg", (-4, 6, -2), (4, 6, 4), P.over(coat, (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 2), P.WOOL[3])), 0.7)
    belt(m, P.HIDE, P.BRASS, 12, 0.5, True)
    ring = P.metal(P.BRASS, 113, 0.7)
    for i, x in enumerate((-4, -3, -2)):
        m.add("hips", (x, 7 + i % 2, 2), (1, 4 - i % 2, 1), ring, -0.18)
    m.add("chest", (-5, 21, -3), (10, 3, 6), P.cloth(P.LINEN, 0.3, seed=114, light=0.68), 0.2)
    boots(m, P.DARKHIDE, 3, seed=11)
    head(m, face(skin, GREEN_EYES, P.GREY_HAIR, 115, old=True, woman=True), skin, 115, nose=1)
    hair(m, P.GREY_HAIR, 116, back=8, sides=6)
    m.add("head", (-2, 28, -7), (4, 4, 3), P.hair(P.GREY_HAIR, 117), 0.1)
    kerchief = P.cloth(P.MADDER, 0.3, 0.08, False, 118, 0.62)
    m.add("head", (-4, 32, -4), (8, 1, 7), kerchief, 0.42).add("head", (-4, 29, -4), (8, 3, 3), kerchief, 0.44)
    return m


def innkeeper(look):
    m = Person()
    skin = [P.PALE, P.TAN][look]
    shirt = P.cloth([P.OCHRE, P.MADDER][look], 0.35, 0.1, seed=120 + look, light=0.6)
    linen = P.cloth(P.LINEN, 0.3, seed=121, light=0.72)
    hose = P.cloth(P.SOOT, 0.3, seed=122, light=0.55)
    body(m, shirt, shirt, linen, P.flesh(skin, 9, 0.6), skin, hose, hose, 0.3, 0.25)
    apron = P.over(linen, (lambda p, s, x: P.noise(p, (2, 2, 2), 123) > 0.78, P.LINEN[2]))
    m.add("chest", (-3, 16, 2), (6, 6, 1), apron, 0.2).add("torso", (-4, 11, 2), (8, 6, 1), apron, 0.4)
    if look == 0:
        m.add("torso", (-4, 12, 1), (8, 5, 2), shirt, 0.45)
        skirt(m, shirt, 4, 0.45)
        m.both("leg", (-4, 5, 2), (4, 7, 1), apron, 0.35)
        hue = P.RED_HAIR
        head(m, face(skin, BLUE_EYES, hue, 124, beard=hue, tired=False), skin, 124)
        hair(m, hue, 125, back=5, fringe=False)
        beard(m, hue, 126, 2)
    else:
        robe(m, shirt, 0.5, 2, 0.05)
        m.both("leg", (-4, 5, 2), (4, 7, 1), apron, 0.6)
        hue = BLACK_HAIR
        head(m, face(skin, BROWN_EYES, hue, 127, tired=False, woman=True), skin, 127, nose=1)
        hair(m, hue, 128, back=7)
        m.add("head", (-2, 31, -7), (4, 4, 3), P.hair(hue, 129), 0.2).add("head", (-4, 30, -4), (8, 1, 8), P.cloth(P.LINEN, 0.2, 0.1, False, 3, 0.7), 0.42)
    belt(m, P.HIDE, P.BRASS, 12, 0.66, False)
    m.add("hips", (4, 7, 0), (1, 5, 3), linen, 0.2)
    boots(m, P.HIDE, 3, seed=12)
    return m


# ---- arms

def guard(look):
    m = Person()
    skin = [P.SKIN, P.TAN][look]
    mail_shirt(m, P.IRON, 130, skin)
    tabard(m, P.MADDER, P.MADDER if look else CREAM, GOLD[3], 131)
    belt(m, P.DARKHIDE, P.IRON, 12, 0.58, True)
    boots(m, P.DARKHIDE, 5, seed=13)
    bracers(m, P.HIDE, 14, 0.42)
    hue = [P.BROWN_HAIR, BLACK_HAIR][look]
    head(m, face(skin, [BLUE_EYES, BROWN_EYES][look], hue, 132 + look, beard=hue if look else None), skin, 132, ears=False)
    coif(m, P.IRON, 133)
    kettle_hat(m, P.STEEL, 134)
    return m


def levy(look):
    m = Person()
    skin = [P.PALE, P.TAN][look]
    quilt = P.over(P.cloth([P.OCHRE, P.LINEN][look], 0.22, 0.1, seed=140 + look, light=0.5),
                   (lambda p, s, x: (s not in ("up", "down")) & (np.floor(p[..., 0] + p[..., 2] + 40) % 3 == 0), [P.OCHRE, P.LINEN][look][1]))
    hose = P.cloth(P.WOOL, 0.3, seed=141, light=0.42)
    body(m, quilt, quilt, quilt, quilt, skin, hose, hose, 0.3, 0.25)
    skirt(m, quilt, 5, 0.42)
    belt(m, P.HIDE, P.IRON, 12, 0.6, True)
    m.add("chest", (-1, 15, 2), (2, 11, 1), P.cloth(P.MADDER, 0.2, 0.1, False, 4, 0.6), 0.05, turn=(0, 0, 38), pivot=(0, 20.5, 2.5))
    boots(m, P.HIDE, 3, seed=15)
    hue = [P.BLOND_HAIR, P.BROWN_HAIR][look]
    head(m, face(skin, [GREEN_EYES, BROWN_EYES][look], hue, 142 + look, tired=look == 1), skin, 142)
    hair(m, hue, 143, back=5)
    m.add("head", (-4, 30, -4), (8, 3, 8), P.leather(P.DARKHIDE, 144, 0.55, stitch=True), 0.46)
    m.add("head", (-1, 30, -4), (2, 4, 8), P.metal(P.IRON, 145), 0.2).add("head", (-4, 30, -4), (8, 1, 8), P.metal(P.IRON, 145), 0.55)
    return m


def footman(look):
    m = Person()
    skin = [P.SKIN, P.PALE][look]
    mail_shirt(m, P.STEEL, 150, skin)
    tabard(m, P.MADDER, CREAM, GOLD[3], 151, 6)
    plate = P.metal(P.STEEL, 152, 0.55)
    pauldrons(m, plate)
    greaves(m, plate)
    belt(m, P.DARKHIDE, P.BRASS, 12, 0.58, True)
    boots(m, P.DARKHIDE, 2, seed=16)
    m.both("forearm", (-8, 14, -2), (4, 3, 4), plate, 0.42)
    hue = [P.BROWN_HAIR, P.RED_HAIR][look]
    head(m, face(skin, [BLUE_EYES, GREY_EYES][look], hue, 153 + look, beard=hue if look else None), skin, 153, ears=False)
    coif(m, P.STEEL, 154)
    # A nasal helm.
    m.add("head", (-4, 30, -4), (8, 3, 8), plate, 0.5).add("head", (-3, 33, -3), (6, 1, 6), plate, 0.4).add("head", (-1, 34, -2), (2, 1, 4), plate, 0.1)
    m.add("head", (-1, 26, 4), (2, 5, 1), plate, 0.1).add("head", (-4, 30, -4), (8, 1, 8), P.metal(P.BRASS, 155), 0.6)
    return m


def captain(look):
    m = Person()
    skin = P.TAN
    mail_shirt(m, P.STEEL, 160, skin)
    plate = P.metal(P.STEEL, 161, 0.6)
    tabard(m, P.MADDER, P.MADDER, None, 162, 5)
    m.add("chest", (-4, 17, -2), (8, 7, 4), P.over(plate, (lambda p, s, x: (s == "north") & (np.abs(np.floor(p[..., 0] + 0.5)) < 1), P.STEEL[4])), 0.55)
    pauldrons(m, plate, True)
    greaves(m, plate)
    m.both("forearm", (-8, 14, -2), (4, 3, 4), plate, 0.45)
    cloak(m, P.cloth(P.MADDER, 0.4, 0.08, seed=163, light=0.6), P.fur(P.WOLF, 164, 0.55))
    belt(m, P.DARKHIDE, GOLD, 12, 0.6, True)
    boots(m, P.DARKHIDE, 2, seed=17)
    head(m, face(skin, GREY_EYES, P.GREY_HAIR, 165, beard=P.GREY_HAIR, scar=True, old=True), skin, 165)
    hair(m, P.GREY_HAIR, 166, back=5, top=0.2)
    beard(m, P.GREY_HAIR, 167, 1)
    return m


def lord(look):
    m = Person()
    skin = [P.PALE, P.SKIN][look]
    coat = P.over(P.cloth([WINE, NIGHT][look], 0.35, 0.05, seed=170 + look, light=0.62),
                  (lambda p, s, x: (np.floor(p[..., 0] + p[..., 2] + 40) % 4 == 1) & (np.floor(p[..., 1]) % 4 == 1), GOLD[3]))
    hose = P.cloth(P.SOOT, 0.3, seed=171, light=0.5)
    body(m, coat, coat, coat, coat, skin, hose, hose, 0.3, 0.3)
    skirt(m, P.over(coat, (lambda p, s, x: p[..., 1] < 7, GOLD[2])), 6, 0.5)
    belt(m, P.DARKHIDE, GOLD, 12, 0.6, False)
    cloak(m, P.cloth([P.MADDER, P.WOAD][look], 0.4, 0.05, seed=172, light=0.62), P.over(P.fur(CREAM, 173, 0.75), (lambda p, s, x: P.grain(p, 174) > 0.9, P.SOOT[1])))
    chain = P.metal(GOLD, 175, 0.75)
    m.add("chest", (-3, 21, 3), (6, 1, 1), chain, 0.05).add("chest", (-1, 19, 3), (2, 2, 1), chain, 0.05)
    boots(m, P.DARKHIDE, 5, P.metal(GOLD, 176, 0.6), 18)
    hue = [P.GREY_HAIR, BLACK_HAIR][look]
    head(m, face(skin, [GREY_EYES, BROWN_EYES][look], hue, 177 + look, beard=hue, old=look == 0), skin, 177)
    hair(m, hue, 178, back=8, sides=6)
    beard(m, hue, 179, 3 if look == 0 else 1)
    m.add("head", (-4, 31, -4), (8, 1, 8), P.over(chain, (lambda p, s, x: (np.floor(p[..., 0] + p[..., 2] + 40) % 4 == 2) & (s not in ("up", "down")), P.MADDER[4])), 0.5)
    return m


# ---- those with a name

def magister(look):
    """Corvane: ink on the fingers, stars on the hem, spectacles on the nose."""
    m = Person()
    skin = P.PALE
    stars = P.over(P.cloth(NIGHT, 0.36, 0.05, seed=180, light=0.6), (lambda p, s, x: (P.grain(p, 181) > 0.955) & (p[..., 1] < 9), GOLD[4]))
    body(m, stars, stars, stars, stars, skin, stars, stars, 0.2, 0.2)
    robe(m, stars, 0.6, 1, 0.6, GOLD[3])
    m.add("chest", (-1, 12, 2), (2, 12, 1), P.cloth(WINE, 0.3, 0.05, seed=182, light=0.6), 0.2)
    m.add("chest", (-5, 21, -3), (10, 3, 6), P.cloth(WINE, 0.35, 0.05, seed=183, light=0.6), 0.25)
    belt(m, P.DARKHIDE, GOLD, 12, 0.5, False)
    m.add("hips", (4, 7, -2), (2, 5, 4), P.over(P.leather(P.HIDE, 184, 0.55, stitch=True), (lambda p, s, x: (s in ("north", "south")) & (np.floor(p[..., 1]) > 7), CREAM[3])), 0.1)
    m.both("hand", (-8, 12, -2), (4, 1, 4), P.flat(NIGHT[1]), -0.05)
    head(m, face(skin, BLUE_EYES, P.GREY_HAIR, 185, old=True), skin, 185)
    hair(m, P.GREY_HAIR, 186, back=8, sides=6, fringe=False)
    m.add("head", (-1, 21, 4), (2, 4, 1), P.hair(P.GREY_HAIR, 187, 0.65), 0.15).add("head", (-2, 25, 4), (4, 1, 1), P.hair(P.GREY_HAIR, 187, 0.65), 0.1)
    rim = P.metal(GOLD, 188, 0.7)
    for x in (-3, 1):
        m.add("head", (x, 27, 4), (2, 2, 1), P.over(rim, (lambda p, s, q: s == "north", np.array([206, 228, 230.0]))), 0.12)
    m.add("head", (-1, 28, 4), (2, 1, 1), rim, 0.05)
    cap(m, P.cloth(NIGHT, 0.3, 0.05, False, 189, 0.6), high=2)
    return m


def odo(look):
    m = Person()
    skin = P.PALE
    habit = P.over(P.cloth(P.WOOL, 0.4, 0.2, seed=190, light=0.45), (lambda p, s, x: P.noise(p, (2, 3, 2), 191) > 0.72, P.DARKHIDE[1]))
    body(m, habit, habit, habit, P.flesh(skin, 5, 0.55), skin, habit, P.flesh(skin, 6, 0.5), 0.12, 0.14)
    skirt(m, habit, 6, 0.4)
    m.add("torso", (-4, 12, -2), (8, 1, 4), P.wood(P.STRAW, 0, 192, 0.6), 0.4)
    m.both("foot", (-4, 0, -2), (4, 2, 5), P.leather(P.HIDE, 193, 0.4), 0.05)
    head(m, face(skin, BLUE_EYES, P.GREY_HAIR, 194, beard=P.GREY_HAIR, old=True), skin, 194)
    beard(m, P.GREY_HAIR, 195, 2)
    h = P.hair(P.GREY_HAIR, 196, 0.55)
    m.add("head", (-4, 28, -4), (8, 3, 2), h, 0.4).add("head", (-5, 28, -3), (1, 3, 3), h, 0.2).add("head", (4, 28, -3), (1, 3, 3), h, 0.2)
    m.add("chest", (-4, 23, -4), (8, 2, 3), habit, 0.3)
    return m


def isolde(look):
    """The last of the Grey Banner: a soldier's coat that has been mended by a soldier."""
    m = Person()
    skin = P.SKIN
    ring = P.mail(P.STEEL, 200)
    hose = P.cloth(P.SOOT, 0.3, seed=201, light=0.55)
    body(m, ring, ring, ring, P.leather(P.DARKHIDE, 202, 0.5), skin, hose, hose, 0.12, 0.14, hand=P.leather(P.DARKHIDE, 203, 0.6))
    coat = P.over(P.cloth(P.WOLF, 0.3, 0.1, seed=204, light=0.52), (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1), P.WOLF[0]))
    m.add("chest", (-4, 17, -2), (8, 7, 4), coat, 0.34).add("waist", (-4, 16, -2), (8, 2, 4), coat, 0.28).add("torso", (-4, 12, -2), (8, 5, 4), coat, 0.34)
    skirt(m, coat, 7, 0.4)
    plate = P.metal(P.IRON, 205, 0.6)
    m.add("arm_l", (4, 20, -3), (5, 3, 6), plate, 0.2).add("arm_l", (4, 18, -2), (4, 2, 4), plate, 0.42)
    m.both("knee", (-4, 5, 1), (4, 2, 2), plate, 0.12)
    m.add("chest", (-1, 15, 2), (2, 11, 1), P.leather(P.HIDE, 206, 0.6, stitch=True), 0.0, turn=(0, 0, -38), pivot=(0, 20.5, 2.5))
    # A strip of grey banner for a scarf.
    scarf = P.cloth(CREAM, 0.4, 0.15, seed=207, light=0.42)
    m.add("chest", (-4, 22, -3), (8, 3, 6), scarf, 0.2).add("chest", (1, 14, -4), (3, 9, 1), scarf, 0.1, turn=(-6, 0, 4))
    belt(m, P.HIDE, P.IRON, 12, 0.52, True)
    bracers(m, P.HIDE, 208, 0.3)
    boots(m, P.DARKHIDE, 5, P.leather(P.HIDE, 209, 0.5), 19)
    head(m, face(skin, GREY_EYES, AUBURN, 210, scar=True, tired=False, woman=True), skin, 210, nose=1)
    long_hair(m, AUBURN, 211, braid=True)
    return m


def rook(look):
    """Black feathers, a smile and the other half of the seal."""
    m = Person()
    skin = P.PALE
    coat = P.leather(BLACK_HAIR, 220, 0.55, stitch=True)
    shirt = P.cloth(WINE, 0.35, 0.08, seed=221, light=0.62)
    hose = P.cloth(NIGHT, 0.3, seed=222, light=0.42)
    body(m, shirt, coat, coat, coat, skin, hose, hose, 0.12, 0.12, hand=P.leather(P.DARKHIDE, 223, 0.5))
    for x in (-4, 2):
        m.add("chest", (x, 16, -2), (2, 8, 4), coat, 0.34)
    m.add("torso", (-4, 12, -2), (8, 5, 4), coat, 0.3)
    skirt(m, coat, 7, 0.36)
    feather = P.over(P.fur(BLACK_HAIR, 224, 0.5), (lambda p, s, x: P.grain(p, 225) > 0.9, NIGHT[3]))
    m.add("chest", (-5, 22, -3), (10, 3, 6), feather, 0.4).add("chest", (-6, 16, -4), (12, 7, 1), feather, 0.25).add("torso", (-5, 11, -4), (10, 6, 1), feather, 0.2)
    m.both("arm", (-9, 21, -3), (5, 3, 6), feather, 0.15)
    belt(m, P.DARKHIDE, GOLD, 12, 0.5, True)
    boots(m, BLACK_HAIR, 5, seed=20)
    m.add("chest", (-1, 18, 2), (2, 2, 1), P.metal(P.BRASS, 226, 0.7), 0.1)  # half a seal on a cord
    hue = BLACK_HAIR
    head(m, face(skin, GREEN_EYES, hue, 227, tired=False), skin, 227)
    hair(m, hue, 228, back=8, sides=6)
    m.add("head", (-1, 23, 4), (2, 2, 1), P.hair(hue, 229), -0.05)
    felt = P.cloth(BLACK_HAIR, 0.2, 0.05, False, 230, 0.6)
    m.add("head", (-4, 31, -4), (8, 2, 8), felt, 0.5).add("head", (-7, 31, -7), (14, 1, 14), felt, 0.0)
    m.add("head", (4, 32, -6), (1, 5, 6), feather, 0.0, turn=(-34, 0, -10), pivot=(4, 32, -2))
    return m


def vane(look):
    m = Person()
    skin = P.TAN
    mail_shirt(m, P.RUST, 240, skin)
    grey = P.over(P.cloth(P.WOLF, 0.35, 0.15, seed=241, light=0.45), (lambda p, s, x: P.noise(p, (2, 2, 2), 242) > 0.8, P.MADDER[1]))
    m.add("chest", (-4, 17, -2), (8, 7, 4), grey, 0.4).add("waist", (-4, 16, -2), (8, 2, 4), grey, 0.34).add("torso", (-4, 12, -2), (8, 5, 4), grey, 0.4)
    skirt(m, grey, 6, 0.42)
    plate = P.metal(P.IRON, 243, 0.52, rust=0.25)
    pauldrons(m, plate, True)
    greaves(m, plate)
    cloak(m, P.cloth(P.SOOT, 0.4, 0.15, seed=244, light=0.5), P.fur(P.FUR, 245, 0.5))
    belt(m, P.DARKHIDE, P.IRON, 12, 0.6, True)
    boots(m, P.DARKHIDE, 2, seed=21)
    hue = P.GREY_HAIR
    head(m, face(skin, BROWN_EYES, hue, 246, beard=hue, scar=True, old=True), skin, 246)
    beard(m, hue, 247, 1)
    m.add("head", (-4, 30, -4), (8, 2, 8), P.hair(hue, 248, 0.45), 0.15)
    return m


# ---- under the hill

def drowned(m, seed, robe_colours=SHROUD):
    """Skin gone to river clay, rags of a uniform; returns the skin for the head."""
    skin = P.over(P.flesh(DROWNED, seed, 0.45), (lambda p, s, x: P.noise(p, (2, 2, 2), seed + 1) > 0.76, VERDIGRIS[1]))
    rag = P.over(P.cloth(robe_colours, 0.45, 0.3, seed=seed + 2, light=0.45), (lambda p, s, x: P.noise(p, (1.5, 2.5, 1.5), seed + 3) > 0.8, np.array([62, 84, 56.0])))
    return skin, rag


def dead_face(skin, seed):
    """No eyes, only what looks out of them."""
    def spots(xs, ys):
        return lambda p, s, x: (s == "north") & np.isin(np.floor(p[..., 0]), xs) & np.isin(np.floor(p[..., 1]), ys)
    return P.over(skin, (spots((-3, -2, 1, 2), (27, 28)), np.array([16, 26, 28.0])), (spots((-2, 1), (28,)), LEY), (spots((-3, 2), (28,)), LEY * 0.62),
                  (spots((-1, 0), (26,)), DROWNED[0]), (spots((-3, -2, -1, 0, 1, 2), (24,)), DROWNED[0]), (spots((-2, 0), (24,)), P.BONE[3]))


def weeds(m, seed, bones=("arm_r", "chest", "head")):
    weed = P.over(P.cloth(P.MOSS, 0.5, 0.3, seed=seed, light=0.45))
    if "chest" in bones:
        m.add("chest", (-5, 17, 2), (2, 7, 1), weed, 0.25, turn=(0, 0, 14)).add("chest", (2, 14, -4), (3, 9, 1), weed, 0.2)
    if "arm_r" in bones:
        m.add("arm_r", (-9, 15, -1), (1, 8, 3), weed, 0.15)
    if "head" in bones:
        m.add("head", (2, 25, 3), (2, 8, 1), weed, 0.35).add("head", (-5, 23, -3), (1, 9, 3), weed, 0.2)


def ley_veins(paint, seed):
    return P.over(paint, (lambda p, s, x: np.abs(P.noise(p, (2.2, 3.2, 2.2), seed) - 0.5) < 0.022, LEY * 0.9))


def drowned_sentinel(look):
    m = Person()
    skin, rag = drowned(m, 250 + look * 7)
    old = P.metal(VERDIGRIS, 252, 0.5, rust=0.12)
    body(m, rag, rag, ley_veins(skin, 253), skin, DROWNED, rag, skin, 0.05, 0.05, hand=skin)
    # The Imperium's scale cuirass and skirt of straps.
    scales = P.over(old, (lambda p, s, x: (np.floor(p[..., 1]) + np.floor(p[..., 0] + 40) // 2) % 2 == 0, VERDIGRIS[1]))
    m.add("chest", (-4, 17, -2), (8, 7, 4), scales, 0.45).add("torso", (-4, 13, -2), (8, 4, 4), scales, 0.4).add("waist", (-4, 16, -2), (8, 2, 4), scales, 0.36)
    strap = P.over(P.leather(P.DARKHIDE, 254, 0.5), (lambda p, s, x: np.floor(p[..., 0] + p[..., 2] + 40) % 2 == 0, P.DARKHIDE[0]))
    skirt(m, strap, 5, 0.45)
    m.add("arm_r", (-9, 20, -3), (5, 3, 6), old, 0.15).add("shin_l", (0, 1, -2), (4, 5, 4), old, 0.34)
    if look == 0:
        m.add("arm_l", (4, 20, -3), (5, 3, 6), old, 0.15)
    head(m, dead_face(skin, 255), DROWNED, 255, ears=False)
    if look == 0:
        # A legionary's helm, crest rotted to stubs.
        m.add("head", (-4, 30, -4), (8, 3, 8), old, 0.5).add("head", (-4, 24, -4), (8, 6, 2), old, 0.45).add("head", (-4, 25, 1), (1, 5, 3), old, 0.35).add("head", (3, 25, 1), (1, 5, 3), old, 0.35)
        m.add("head", (-1, 33, -4), (2, 2, 7), P.fur(WINE, 256, 0.4), 0.0)
    else:
        m.add("head", (-4, 30, -4), (8, 2, 7), P.hair(SHROUD, 257), 0.25).add("head", (-4, 22, -4), (8, 8, 2), P.hair(SHROUD, 258), 0.2)
        m.add("chest", (-3, 18, 2), (3, 4, 1), P.flat(DROWNED[0]), 0.36).add("chest", (-3, 19, 2), (3, 1, 1), P.flat(P.BONE[2]), 0.42)
    weeds(m, 259, ("arm_r", "chest") if look == 0 else ("chest", "head"))
    return m


def drowned_acolyte(look):
    m = Person()
    skin, rag = drowned(m, 270, NIGHT)
    body(m, rag, rag, rag, ley_veins(skin, 271), DROWNED, rag, rag, 0.12, 0.15, hand=ley_veins(skin, 272))
    robe(m, rag, 0.5, 1, 0.45, SHROUD[3])
    m.add("chest", (-1, 13, 2), (2, 10, 1), P.over(P.cloth(VERDIGRIS, 0.3, 0.2, seed=273, light=0.55), (lambda p, s, x: np.floor(p[..., 1]) % 4 == 1, LEY)), 0.25)
    head(m, dead_face(skin, 274), DROWNED, 274, ears=False)
    hood(m, rag)
    m.add("chest", (-2, 19, 3), (4, 4, 1), P.metal(VERDIGRIS, 275, 0.6), -0.05)
    weeds(m, 276, ("chest",))
    return m


def warden(look):
    """Keeper of the lower halls. He was large when he lived."""
    m = Person()
    skin, rag = drowned(m, 280)
    plate = P.metal(VERDIGRIS, 281, 0.46, rust=0.1)
    rune = P.over(plate, (lambda p, s, x: (s == "north") & (np.abs(np.hypot(p[..., 0], p[..., 1] - 20.5) - 2.4) < 0.55), LEY))
    body(m, rag, rag, ley_veins(skin, 282), plate, DROWNED, rag, plate, 0.2, 0.3, hand=plate)
    m.add("chest", (-4, 17, -2), (8, 7, 4), rune, 0.75).add("torso", (-4, 12, -2), (8, 5, 4), plate, 0.6).add("waist", (-4, 16, -2), (8, 2, 4), plate, 0.55)
    skirt(m, plate, 5, 0.6)
    m.both("arm", (-10, 20, -4), (6, 4, 8), plate, 0.2)
    for i in range(3):
        m.both("arm", (-9 + i, 24, -2 + i), (1, 3 - i, 1), P.flat(P.BONE[1]), 0.1)
    m.both("forearm", (-8, 13, -2), (4, 4, 4), plate, 0.5)
    greaves(m, plate)
    m.both("foot", (-4, 0, -2), (4, 2, 5), plate, 0.3)
    head(m, dead_face(skin, 283), DROWNED, 283, ears=False)
    # A closed helm with one glowing slit, and a bell's crown for a crest.
    slit = P.over(plate, (lambda p, s, x: (s == "north") & (np.floor(p[..., 1]) == 28) & (np.abs(p[..., 0]) < 3), LEY),
                  (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 0.6) & (p[..., 1] < 27.9), VERDIGRIS[0]))
    m.add("head", (-4, 24, -4), (8, 9, 8), slit, 0.6).add("head", (-3, 33, -3), (6, 1, 6), plate, 0.5)
    m.add("head", (-1, 34, -1), (2, 2, 2), plate, 0.2)
    cloak(m, rag, None)
    weeds(m, 284, ("chest", "arm_r"))
    belt(m, P.DARKHIDE, VERDIGRIS, 12, 0.85, False)
    return m


def prelate(look):
    """The Drowned Prelate, vestments heavy with a thousand years of water."""
    m = Person()
    skin, _ = drowned(m, 290)
    vest = P.over(P.cloth(P.hexes("3b454e", "55626b", "74838a", "95a4a7", "b7c4c3"), 0.4, 0.15, seed=291, light=0.5),
                  (lambda p, s, x: P.noise(p, (2, 4, 2), 292) > 0.75, VERDIGRIS[2]))
    gilt = P.metal(P.hexes("3f3a1c", "655c2c", "8d8242", "b3a860", "d8cf8c"), 293, 0.6)
    body(m, vest, vest, vest, ley_veins(skin, 294), DROWNED, vest, vest, 0.2, 0.25, hand=ley_veins(skin, 295))
    robe(m, vest, 0.7, 0, 0.7, gilt)
    m.both("forearm", (-8, 11, -2), (4, 3, 4), vest, 0.75)
    bell = P.over(gilt, (lambda p, s, x: (s == "north") & (np.floor(p[..., 1]) % 3 == 1), LEY))
    m.add("chest", (-2, 13, 2), (4, 11, 1), bell, 0.3)
    m.both("leg", (-2, 4, 2), (2, 8, 1), bell, 0.55)
    m.add("chest", (-6, 20, -4), (12, 4, 8), vest, 0.35).add("chest", (-6, 20, -4), (12, 1, 8), gilt, 0.45)
    cloak(m, vest, None)
    m.both("leg", (-5, 1, -5), (5, 5, 1), vest, 0.3)
    head(m, dead_face(skin, 296), DROWNED, 296, ears=False)
    # A tall mitre, open at the top where the light stands.
    m.add("head", (-4, 31, -4), (8, 2, 8), gilt, 0.45).add("head", (-4, 33, 1), (8, 5, 2), P.over(vest, (lambda p, s, x: np.abs(p[..., 0]) < 1, LEY)), 0.3)
    m.add("head", (-4, 33, -3), (8, 5, 2), vest, 0.3).add("head", (-2, 38, 1), (4, 2, 2), gilt, 0.2).add("head", (-2, 38, -3), (4, 2, 2), gilt, 0.2)
    m.add("head", (-2, 33, -1), (4, 4, 2), P.flat(LEY), 0.0)
    m.add("head", (-4, 22, -5), (8, 9, 1), P.hair(SHROUD, 297), 0.2)
    m.add("head", (-3, 21, 3), (6, 4, 1), P.hair(SHROUD, 298, 0.6), 0.1).add("head", (-2, 18, 3), (4, 3, 1), P.hair(SHROUD, 299, 0.6), 0.05)
    weeds(m, 300, ("chest",))
    return m


# role: (maker, looks)
ROLES = {"merchant": (merchant, 2), "smith": (smith, 1), "priest": (priest, 1), "reeve": (reeve, 1), "innkeeper": (innkeeper, 2), "guard": (guard, 2),
         "levy": (levy, 2), "footman": (footman, 2), "captain": (captain, 1), "lord": (lord, 2), "magister": (magister, 1), "odo": (odo, 1),
         "isolde": (isolde, 1), "rook": (rook, 1), "vane": (vane, 1), "drowned_sentinel": (drowned_sentinel, 2), "drowned_acolyte": (drowned_acolyte, 1),
         "warden": (warden, 1), "prelate": (prelate, 1)}
