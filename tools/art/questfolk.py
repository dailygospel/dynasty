"""Those whom the stories of the six peoples and of the Lantern College are about. Recipes as in townsfolk.py: one look each, so that
everybody knows them again; only the mages of the college come in several."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT
from people import (BLUE, BROAD, DARK, GREEN, HAZEL, LEAN, MATRON, PALE_BLUE, STOUT, WOMAN, Body, apron, beard, belt, boots, bracers, cap, cape, cuirass, face, greaves, hands, hat,
                    helmet, hood, knife, long_hair, patches, pauldrons, quiver, ragged, shirt, short_hair, shoulders, strap, tassets, trousers, tunic)
from soldiers import bands, beads, braids, cheek_plates, crest, dyed, mail, mantle, neck_guard, plaid, sash, straps_below, strips, turban
from townsfolk import chain, collar, dead_face, robe, shining, stole, surcoat, veins

GOLD = S.metal(S.BRASS, 3, 0.5)
SILVER = S.metal(S.STEEL, 3, 0.62)
FLAME = (255, 196, 96)
EMBER = (255, 120, 40)
FIGHTER = dict(WOMAN, shoulders=0.98, arms=0.92, legs=0.96, chest=0.94, bust=0.45)


def split(k, s):
    return s != FRONT or k < 1


def lamp(m, x, y, z, bones, big=1.0, light=FLAME):
    """A small lantern of brass: a cage, a flame that shines, a ring to carry it by."""
    a, h = 1.1 * big, 2.4 * big
    brass = S.metal(S.BRASS, 7, 0.5)
    glass = S.over(brass, (lambda p, s: (abs(s.n[1]) < 0.5) & (p[..., 1] > y + 0.45) & (p[..., 1] < y + h - 0.3) & (np.abs(np.where(abs(s.n[2]) > 0.5, p[..., 0] - x, p[..., 2] - z)) < a - 0.35), shining(light)))
    m.box((x - a, y, z - a), (x + a, y + h, z + a), glass, bones)
    m.box((x - a * 0.6, y + h, z - a * 0.6), (x + a * 0.6, y + h + 0.6 * big, z + a * 0.6), brass, bones)
    return m.box((x - 0.2, y + h + 0.6 * big, z - 0.6 * big), (x + 0.2, y + h + 1.5 * big, z + 0.6 * big), brass, bones, small=True)


# ---- the six peoples

def maelis(look, detail=1):
    """Ser Maelis Corbray: harness that has been in a river, and a coat with the arms picked off it, stitch by stitch."""
    m = Body(detail, **dict(FIGHTER, shoulders=1.02))
    steel, rim = S.metal(S.STEEL, 9, 0.44, rust=0.1, dents=1.3), S.metal(S.BRASS, 3, 0.44, rust=0.2)
    trousers(m, S.cloth(S.SOOT, 1, 6, 0.42, joints=(6,)))
    mail(m, S.STEEL, 5, 7.0)
    faded = S.over(S.cloth(S.ROSE, 1.1, 601, 0.4), (S.blots(0.16, 1.4, 5), S.cloth(S.ROSE, 0.8, 4, 0.52)))
    # Where the badge was the cloth has kept its colour.
    ghost = S.stamp(("..xxx..", ".xxxxx.", "xxxxxxx", "xxxxxxx", ".xxxxx.", "..xxx..", "...x..."), -1.75, 20.4, letter="x")
    coat = S.over(faded, (ghost, S.cloth(S.MADDER, 0.6, 3, 0.48)), (S.band(4.3, 5.2), S.cloth(S.LINEN, 0.5, 3, 0.44)))
    m.trunk(23.3, 11.8, coat, 0.52)
    m.skirt(12.2, 4.4, coat, 0.54, 0.7, keep=split, inside=S.cloth(S.WINE, 0.8, 4, 0.3))
    belt(m, S.HIDE, S.BRASS, 12.2, 1.3, 0.8, 1, 2)
    # The ring of a gatekeeper without her keys.
    f = m.front(1.1)
    m.box((2.2, 8.5, f), (4.4, 10.8, f + 0.35), S.cut(S.metal(S.IRON, 3, 0.55), S.ahead(2.8, 3.8, 9.1, 10.2)), [("hips", 0.6), ("leg_l", 0.4)])
    tassets(m, steel, rim=rim)
    pauldrons(m, steel, 1.14, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 17.8, steel, 0.44, caps=(True, True)))
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.9, 16.6), rim)), 16.6, 13.5, 0.5)
    m.mirrored(lambda: m.leg(10.6, 7.0, steel, 0.4, caps=(True, True)))
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=steel)
    collar(m, S.metal(S.STEEL, 3, 0.56), 0.95, 22.8)
    cape(m, patches(S.cloth(S.GREY, 1.1, 602, 0.46), S.MADDER, 7, 0.95), 4.6, 2.6, S.cloth(S.SOOT, 0.8, 4, 0.36))
    hands(m, S.PALE, 5, S.metal(S.STEEL, 6, 0.42))
    face(m, S.PALE, (112, 128, 104), S.CHESTNUT, 603, woman=True, old=1, nose=2, brows="flat")
    grey = S.over(S.hair(S.CHESTNUT, 604), (S.ahead(1.0, 2.0, 24, 40), S.hair(S.GREY_HAIR, 5, 0.6)))
    long_hair(m, S.CHESTNUT, 604, tied=True, fringe=False)
    m.box((1.5, 32.4, -3.5), (2.5, 33.75, 4.7), grey, "head", small=True)
    return m


def sigrun(look, detail=1):
    """Sigrun Hallvard: mail, wolf and braids, and no ring on the arm where all the others wear one."""
    m = Body(detail, **dict(FIGHTER, shoulders=1.06, arms=1.02, chest=1.0, legs=1.02))
    trousers(m, S.cloth(S.UMBRA, 1, 6, 0.42, joints=(6,)))
    mail(m, S.IRON, 5, 6.0, 16.6, 0.42)
    m.mirrored(lambda: m.arm(16.6, 13.2, S.cloth(S.LINEN, 1, 5, 0.52, joints=(17,)), 0.14, caps=(True, True)))
    knot = S.over(S.cloth(S.OCHRE, 0.4, 3, 0.5), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) + np.floor((p[..., 0] + p[..., 2]) / s.fine).astype(int)) % 4 < 2, S.WOAD[1]))
    blue = S.cloth(S.WOAD, 1.1, 611, 0.44)
    m.trunk(22.6, 12.4, S.over(blue, (S.band(21.6, 22.7), knot), (S.band(12.3, 13.4), knot)), 0.46, caps=(True, True))
    m.skirt(12.4, 6.8, S.over(blue, (S.band(6.7, 8.0), knot)), 0.48, 0.75, keep=split, inside=S.cloth(S.SOOT, 0.8, 4, 0.3))
    belt(m, S.HIDE, S.IRON, 12.0, 1.4, 0.74, 1)
    knife(m, -4.6, 3)
    strap(m, S.leather(S.DARKHIDE, 3, 0.48), True, 0.62, 0.75)
    # A bare band of skin where the oath-ring was.
    m.mirrored(lambda: m.arm(20.4, 19.2, S.leather(S.DARKHIDE, 5, 0.4), 0.42, caps=(True, True)))
    bracers(m, S.over(S.leather(S.HIDE, 6, 0.46), (S.every(S.every(S.band(13.4, 16.4), 3), 3, 1, "up"), S.IRON[6])), 16.2, 13.4, 0.42)
    boots(m, S.HIDE, 5.6, S.fur(S.WOLF, 3, 0.5), 5, straps=3)
    pelt = S.fur(S.WOLF, 6, 0.56)
    cape(m, S.over(S.fur(S.WOLF, 7, 0.5), (S.band(0, 5), S.fur(S.WOLF, 8, 0.38))), 5.0, 4.0, S.leather(S.HIDE, 4, 0.4))
    mantle(m, pelt, 0.55, 21.0, 4)
    hands(m, S.ROSY, 5, S.leather(S.DARKHIDE, 4, 0.44))
    stripe = lambda p, s: (s.n[2] > 0.5) & (np.abs(p[..., 1] - 28.25) < 0.3) & (np.abs(p[..., 0]) < 4)  # noqa: E731
    face(m, S.ROSY, (92, 150, 176), S.BLOND_HAIR, 612, woman=True, freckles=True, nose=3, brows="thick", scar=-2.0, warpaint=[(stripe, np.array([44, 62, 84.0]))])
    long_hair(m, S.BLOND_HAIR, 613, braid=True, fringe=False, curtains=False)
    braids(m, S.BLOND_HAIR, 614, 18.0, ring=S.metal(S.IRON, 3, 0.6))
    # Shaved above the ears, as those do who wear helmets for a living.
    m.mirrored(lambda: m.box((-4.7, 29, -3), (-4.3, 31.5, 2.5), S.flesh(S.ROSY, 4, 0.46), "head", small=True))
    return m


def idris(look, detail=1):
    """Idris Qasem: burnt sleeves, a loupe on the brow, and more bottles than pockets."""
    m = Body(detail, **dict(LEAN, belly=0.3))
    skin = S.OLIVE
    pants = S.cloth(S.SAND, 1.3, 8, 0.44, joints=(6,))
    m.trunk(13.2, 12.0, pants, 0.3, caps=(False, True))
    m.mirrored(lambda: m.leg(12.2, 4.0, pants, 0.42, caps=(False, True)))
    shirt(m, S.cloth(S.LINEN, 1.1, 3, 0.58, joints=(17,)), puff=0.5)
    scorched = S.over(dyed(S.TEAL, 621, 0.46), (S.blots(0.1, 1.0, 8), S.SOOT[1]), (S.blots(0.05, 0.6, 3), S.OCHRE[3]))
    hem = S.over(S.cloth(S.BRASS, 0.4, 3, 0.5), (lambda p, s: (np.floor(p[..., 0] / s.fine).astype(int) + np.floor(p[..., 1] / s.fine).astype(int)) % 3 == 0, S.TEAL[1]))
    front = lambda k, s: s != FRONT  # noqa: E731
    m.trunk(23.6, 11.8, S.over(scorched, (S.band(22.5, 23.7), hem)), 0.44, keep=front)
    m.skirt(12.2, 3.4, S.over(scorched, (S.band(3.3, 4.6), hem)), 0.5, 1.0, keep=front, inside=S.cloth(S.OCHRE, 0.8, 4, 0.4))
    m.mirrored(lambda: m.strip(-2.4, 0.5, 23.5, 3.4, hem, 0.52))
    m.mirrored(lambda: m.arm(22.9, 16.8, S.over(scorched, (S.band(16.7, 17.8), hem)), 0.42, caps=(True, True)))
    apron(m, S.over(S.leather(S.HIDE, 6, 0.44), (S.blots(0.12, 1.2, 9), S.leather(S.DARKHIDE, 5, 0.3)), (S.blots(0.05, 0.7, 11), S.VERDIGRIS[3])), low=6.0)
    sash(m, S.cloth(S.BRICK, 1, 5, 0.5), tails=False)
    # Bottles across the chest, each with something else in it.
    strap(m, S.leather(S.DARKHIDE, 3, 0.44), True, 0.8, 0.8)
    for i, colour in enumerate(((96, 226, 120), (236, 120, 40), (110, 190, 255), (232, 214, 90))):
        x, y = 2.6 - 1.75 * i, 20.9 - 2.0 * i
        z = m.front(1.2)
        glass = S.over(S.plain(tuple(int(c * 0.86) for c in colour)), (S.ahead(x - 0.35, x - 0.1, y - 1.6, y), np.array([246, 250, 246.0])))
        m.box((x - 0.55, y - 1.8, z - 0.1), (x + 0.55, y, z + 1.0), glass, "chest", small=True)
        m.box((x - 0.3, y, z + 0.1), (x + 0.3, y + 0.7, z + 0.75), S.even(S.OAK, 0.6), "chest", small=True)
    # The scale that he was given instead of a beating.
    f = m.front(1.2)
    m.box((-4.2, 11.0, f), (-1.6, 11.5, f + 0.4), GOLD, "hips", small=True)
    for x in (-4.0, -1.8):
        m.box((x - 0.1, 9.0, f + 0.1), (x + 0.1, 11.0, f + 0.3), GOLD, "hips", small=True).box((x - 0.7, 8.6, f - 0.3), (x + 0.7, 9.0, f + 0.7), GOLD, "hips", small=True)
    boots(m, S.TANNED, 4.6, S.leather(S.HIDE, 3, 0.46), 2)
    hands(m, skin, 5, S.over(S.leather(S.TANNED, 4, 0.44), (S.blots(0.2, 0.7, 4), S.SOOT[2])))
    face(m, skin, DARK, S.BLACK_HAIR, 622, old=1, nose=2, brows="thick", smile=True)
    beard(m, S.BLACK_HAIR, 623, 1.6, 1.0)
    turban(m, S.over(S.cloth(S.OCHRE, 1.1, 624, 0.54), (S.blots(0.06, 0.8, 4), S.SOOT[2])), high=0.6)
    # The loupe, pushed up.
    m.box((0.4, 30.4, 5.5), (2.9, 32.7, 6.4), S.over(GOLD, (S.ahead(1.0, 2.3, 30.9, 32.2), np.array([150, 214, 232.0]))), "head")
    return m


def wren(look, detail=1):
    """Wren Ashmantle: bark, feathers and somebody else's coat, which was the biggest coat in the village."""
    m = Body(detail, **dict(LEAN, shoulders=0.86, chest=0.86, arms=0.8, legs=0.84, jaw=0.92))
    trousers(m, patches(S.cloth(S.UMBRA, 1.1, 631, 0.44, joints=(6,)), S.MOSS, 4, 0.84))
    shirt(m, S.cloth(S.SAGE, 1.1, 3, 0.46, joints=(17,)), puff=0.3)
    bark = S.over(S.leather(S.UMBRA, 5, 0.5), (S.blots(0.2, 1.1, 6), S.leather(S.DARKHIDE, 6, 0.36)), (S.blots(0.1, 0.8, 9), S.cloth(S.MOSS, 0.7, 4, 0.56)))
    leaves = S.over(S.cloth(S.FOREST, 1.1, 632, 0.5), (S.blots(0.24, 0.9, 7), S.cloth(S.MOSS, 0.8, 5, 0.62)), (S.blots(0.12, 0.7, 5), S.cloth(S.RUSSET, 0.8, 5, 0.5)))
    m.trunk(22.8, 12.4, bark, 0.42, caps=(True, True))
    m.skirt(12.6, 7.0, leaves, 0.44, 0.8, inside=S.cloth(S.UMBRA, 0.8, 4, 0.3))
    ragged(m, leaves, 7.2, 0.5, 5, 2.0)
    belt(m, S.HIDE, S.BONE, 12.2, 1.0, 0.7, 2, 3)
    knife(m, -4.0, 4)
    bracers(m, S.over(S.leather(S.HIDE, 3, 0.46), (S.every(S.band(13, 17), 2, 1, "up"), S.SAGE[4])), 16.4, 13.4, 0.36)
    boots(m, S.HIDE, 5.4, S.fur(S.FOX, 3, 0.5), 2, straps=2)
    quiver(m, 1)
    shoulders(m, S.torn(leaves, 19.6, 2.4, 4), 0.42, 18.2)
    shoulders(m, S.torn(S.fur(S.FOX, 5, 0.52), 21.6, 2.0, 6), 0.72, 20.2)
    hood(m, leaves, up=False, mantle=False)
    # What she has been given: a jay's feathers and three teeth on a cord.
    f = m.front(1.1)
    beads(m, [(-2.0, 23.2, f), (-1.0, 20.8, f), (0, 19.8, f), (1.0, 20.8, f), (2.0, 23.2, f)], S.leather(S.DARKHIDE, 3, 0.5), size=0.2)
    for x, y in ((-1.0, 20.6), (0, 19.6), (1.0, 20.6)):
        m.box((x - 0.3, y - 1.5, f), (x + 0.3, y, f + 0.5), S.even(S.BONE, 0.74), "chest", small=True)
    hands(m, S.SKIN, 5, S.over(S.leather(S.HIDE, 4, 0.5), (S.band(9, 10.4), S.flesh(S.SKIN, 5))))
    mud = lambda p, s: (s.n[2] > 0.5) & (np.abs(p[..., 0]) > 1.5) & (np.abs(p[..., 1] - 27.2) < 0.55) & (np.floor(p[..., 0] / s.fine).astype(int) % 3 != 0)  # noqa: E731
    face(m, S.SKIN, (122, 146, 60), S.AUBURN, 633, woman=True, freckles=True, mouth=2, warpaint=[(mud, np.array([70, 84, 48.0]))])
    long_hair(m, S.AUBURN, 634, 21.5, part=-1)
    jay = S.over(S.even(S.SKY, 0.5), (S.every(S.band(0, 50), 2, 1, "up"), S.NIGHT[1]), (S.blots(0.2, 0.7, 4), S.LINEN[5]))
    for k, (z, high) in enumerate(((-1.0, 36.5), (0.6, 35.4))):
        m.lock([(4.7, 29.5, z), (5.3, high - 2, z - 1.6), (5.2, high, z - 3.4)], [0.7] * 3, jay, "head", 0.17, side=(0, 0.6, 0.8), small=k > 0)
    m.box((4.3, 28.6, -1.6), (4.95, 29.8, 1.2), S.leather(S.HIDE, 3, 0.5), "head", small=True)
    return m


def cassian(look, detail=1):
    """Cassian Thule: the last of forty, and every buckle of him is straight."""
    m = Body(detail, **dict(BROAD, legs=1.0))
    plum = dyed(S.PLUM, 641, 0.44)
    steel, bright = S.metal(S.STEEL, 5, 0.56), S.metal(S.STEEL, 3, 0.72)
    bronze = S.metal(S.BRASS, 5, 0.46)
    m.trunk(24, 11.5, plum, 0.0)
    m.mirrored(lambda: m.arm(24, 13.4, plum, 0.16, caps=(True, True)))
    trousers(m, S.cloth(S.WINE, 0.9, 5, 0.38, joints=(6,)))
    m.skirt(12.4, 5.6, S.over(plum, (S.band(5.5, 6.5), S.cloth(S.BRASS, 0.4, 3, 0.52))), 0.36, 0.8)
    straps_below(m, strips(S.HIDE, S.BRASS[6], 5), 7.4, 0.5)
    bands(m, steel, 22.0, 13.0, 6, 0.4, S.BRASS[5])
    pauldrons(m, steel, 1.06, 3, rim=bright)
    belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.3, 0.78, 1)
    knife(m, -4.7, 3)
    bracers(m, S.over(bronze, (S.band(13.4, 14.0), S.BRASS[6]), (S.band(15.8, 16.4), S.BRASS[6])), 16.4, 13.4, 0.42)
    greaves(m, bronze, rim=S.metal(S.BRASS, 3, 0.7))
    boots(m, S.HIDE, 4.2, S.leather(S.DARKHIDE, 3, 0.46), 3, straps=3)
    # Nine discs on a harness: his grandfather's, his father's, and three of his own.
    f = m.front(1.05)
    for i in range(9):
        x, y = (i % 3 - 1) * 2.1, 20.6 - 2.1 * (i // 3)
        m.box((x - 0.7, y - 0.7, f - 0.2), (x + 0.7, y + 0.7, f + 0.3), S.over([GOLD, SILVER][i % 2], (S.ahead(x - 0.25, x + 0.25, y - 0.25, y + 0.25), S.BRASS[1])), "chest", small=True)
    cape(m, S.over(S.cloth(S.PLUM, 1, 642, 0.48), (S.band(2.0, 3.2), S.cloth(S.BRASS, 0.4, 3, 0.5))), 5.0, 2.2, S.cloth(S.LINEN, 0.8, 4, 0.42))
    m.trunk(24, 22.8, S.cloth(S.LINEN, 0.8, 3, 0.56), 0.95, caps=(True, True))
    hands(m, S.TAN, 5)
    face(m, S.TAN, HAZEL, S.GREY_HAIR, 643, old=1, nose=2, brows="flat")
    short_hair(m, S.GREY_HAIR, 644, hat=True)
    helmet(m, steel, nasal=False, rim=bronze)
    cheek_plates(m, steel, bronze)
    neck_guard(m, steel)
    return crest(m, S.hair(S.PLUM, 5, 0.56, 40), bronze, across=True)


def dace(look, detail=1):
    """Dace Harrow: a coat with holes that she burned into it herself, and bandages to the elbow."""
    m = Body(detail, **dict(WOMAN, shoulders=0.9, arms=0.84))
    trousers(m, S.cloth(S.SOOT, 1.1, 6, 0.44, joints=(6,)))
    shirt(m, S.cloth(S.GREY, 1.1, 3, 0.5, joints=(17,)))
    singed = S.over(S.leather(S.BRICK, 651, 0.4), (S.blots(0.16, 1.2, 5), S.leather(S.SOOT, 4, 0.3)), (S.blots(0.045, 0.7, 13), shining(EMBER)))
    edge = S.over(S.leather(S.SOOT, 4, 0.24), (S.blots(0.2, 0.6, 7), shining((230, 84, 24))))
    front = lambda k, s: s != FRONT  # noqa: E731
    m.trunk(22.8, 12.2, S.over(S.leather(S.DARKHIDE, 5, 0.42), (S.every(S.ahead(-1, 1, 13, 22), 3, axis="up"), S.BONE[4])), 0.34, caps=(True, True))
    m.trunk(23.6, 11.8, singed, 0.5, keep=front)
    m.skirt(12.2, 3.8, singed, 0.54, 1.0, keep=front, inside=S.cloth(S.SOOT, 0.8, 4, 0.36))
    ragged(m, S.over(edge, (S.band(3.4, 9), singed)), 3.9, 0.6, 3, 1.6)
    m.mirrored(lambda: m.arm(22.9, 18.2, S.over(singed, (S.band(18.1, 18.9), edge)), 0.44, caps=(True, True)))
    linen = S.over(S.cloth(S.LINEN, 0.7, 7, 0.56), (S.every(S.band(0, 40), 3, 1, "up"), S.LINEN[2]), (S.blots(0.12, 0.8, 5), S.SOOT[3]))
    m.mirrored(lambda: m.arm(17.8, 12.9, linen, 0.16, caps=(True, True)))
    belt(m, S.HIDE, S.IRON, 12.0, 1.2, 0.72, 2, 3)
    belt(m, S.DARKHIDE, S.IRON, 10.8, 0.8, 0.86, 0, 5, tail=False)
    boots(m, S.DARKHIDE, 6.0, S.leather(S.HIDE, 9, 0.44), 2, straps=2)
    # Half of an old iron is still on one wrist.
    _, a, b, x = m.arm_outline[0]
    m.box((x - a - 0.6, 13.2, -b - 0.6), (x + a + 0.6, 14.4, b + 0.6), S.metal(S.IRON, 4, 0.5, rust=0.3), "forearm_l")
    for i in range(2):
        m.box((x + a + 0.2, 12.0 - 1.4 * i, -0.4 + 0.3 * (i % 2)), (x + a + 0.7, 13.4 - 1.4 * i, 0.4 + 0.3 * (i % 2)), S.metal(S.IRON, 5, 0.6), "forearm_l", small=True)
    m.trunk(24.2, 22.4, S.over(S.cloth(S.OCHRE, 1.1, 8, 0.5), (S.blots(0.14, 0.8, 4), S.SOOT[2])), 1.0, caps=(True, True))
    m.box((1.4, 17.5, m.front(0.7)), (3.2, 23, m.front(1.3)), S.torn(S.cloth(S.OCHRE, 1.1, 8, 0.5), 18.5, 1.2, 4), "chest")
    fingers = S.over(linen, (S.band(9, 10.4), S.over(S.flesh(S.SKIN, 5), (S.blots(0.3, 0.6, 4), shining(EMBER)))))
    hands(m, S.SKIN, 5, fingers)
    soot = lambda p, s: (s.n[2] > 0.5) & (p[..., 0] > 0.8) & (p[..., 0] < 3.2) & (np.abs(p[..., 1] - 26.4) < 0.7) & (np.floor((p[..., 0] + p[..., 1]) / s.fine).astype(int) % 3 != 0)  # noqa: E731
    face(m, S.SKIN, (214, 134, 44), S.BLACK_HAIR, 652, woman=True, brows="thick", mouth=3, warpaint=[(soot, np.array([62, 46, 42.0]))])
    # Black, and going red at the tips as if it were still burning down.
    burning = S.over(S.hair(S.BLACK_HAIR, 653), (S.band(20, 24.6), S.hair(S.RED_HAIR, 5, 0.62)))
    m.crown(33, {FRONT: 30, FRONT_L: 28, FRONT_R: 30, LEFT: 24, RIGHT: 25, BACK_L: 23.5, BACK_R: 23.5, BACK: 23.5}, burning, 0.55, teeth=2, seed=5)
    m.box((-3.5, 32, -2.5), (3, 33.75, 5), S.hair(S.BLACK_HAIR, 653), "head").box((-4, 31, 4.2), (0, 32.4, 5.1), S.hair(S.BLACK_HAIR, 654), "head", small=True)
    return m


# ---- the Lantern College

def gown(m, colour, seed, trim, short=False):
    """What battle-mages wear: a scholar's gown, cut off at the knee by somebody who has had to run in it."""
    base = dyed(colour, seed, 0.46)
    edge = S.over(S.cloth(S.BRASS, 0.4, 3, 0.52), (lambda p, s: np.floor((p[..., 0] + p[..., 2]) / s.fine).astype(int) % 4 == 0, trim))
    m.trunk(23.6, 11.8, S.over(base, (S.ahead(-0.5, 0.5, 5, 23), edge)), 0.42)
    m.skirt(12.3, 5.4 if short else 3.0, S.over(base, (S.band(5.3 if short else 2.9, 6.6 if short else 4.4), edge)), 0.46, 0.9, keep=split, inside=S.cloth(S.OCHRE, 0.8, 4, 0.44))
    m.mirrored(lambda: m.arm(24, 16.5, base, 0.3, caps=(True, False)))
    m.mirrored(lambda: m.arm(17.5, 13.4, S.over(base, (S.band(13.3, 14.4), edge), (lambda p, s: s.n[1] < -0.5, lambda p, s: base(p, s) * 0.3)), 0.62, caps=(True, True), hang=0.3))
    return m


def ysolt(look, detail=1):
    """Ysolt Venn: spectacles, green ink, one plate of steel where it matters, and her own lamp."""
    m = Body(detail, **dict(WOMAN, shoulders=0.92))
    trousers(m, S.cloth(S.SOOT, 0.9, 6, 0.44, joints=(6,)))
    gown(m, S.NIGHT, 661, S.NIGHT[1], short=True)
    steel, rim = S.metal(S.STEEL, 3, 0.5, dents=1.1), GOLD
    m.trunk(22.4, 15.6, S.over(steel, (S.band(21.6, 22.5), rim), (S.band(15.5, 16.2), rim), (S.stamp(("..x..", ".xxx.", "xx.xx", "xx.xx", ".xxx.", "..x.."), -1.25, 20.4, letter="x"), shining(FLAME))), 0.66, caps=(True, True))
    pauldrons(m, steel, 1.0, 3, right=False, rim=rim)
    strap(m, S.leather(S.HIDE, 4, 0.46), True, 0.84, 0.7)
    belt(m, S.HIDE, S.BRASS, 12.2, 1.2, 0.74, 1, 2)
    pages = S.over(S.even(S.BONE, 0.72), (S.every(S.band(0, 40), 2, 1, "up"), S.BONE[3]))
    m.box((-6.2, 6.8, -1.8), (-4.8, 11.4, 1.8), S.over(S.leather(S.FOREST, 4, 0.5), (lambda p, s: abs(s.n[1]) > 0.7, pages)), [("hips", 0.6), ("leg_r", 0.4)])
    lamp(m, 5.4, 6.2, 0.6, [("hips", 0.6), ("leg_l", 0.4)], 1.05)
    boots(m, S.DARKHIDE, 5.8, S.leather(S.HIDE, 3, 0.48), 5, straps=2)
    bracers(m, S.over(S.leather(S.TANNED, 3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.BRASS[5])), 15.4, 13.4, 0.5, )
    # A quill behind the ear would be a figure of speech; hers has set fire to two people.
    ink = S.over(S.flesh(S.GOLDEN, 5), (S.band(9, 10.6), lambda p, s: S.flesh(S.GOLDEN, 5)(p, s) * [0.42, 0.72, 0.5]))
    hands(m, S.GOLDEN, 5, ink)
    face(m, S.GOLDEN, (66, 44, 36), S.BLACK_HAIR, 662, woman=True, nose=1, brows="arched", mouth=1)
    long_hair(m, S.BLACK_HAIR, 663, tied=True, part=-1, curtains=True)
    # Held up by whatever was in her hand.
    m.box((-2.2, 30.0, -6.6), (2.2, 33.8, -4.2), S.hair(S.BLACK_HAIR, 664, 0.5), "head")
    m.box((-4.8, 32.4, -5.8), (4.6, 32.9, -5.3), S.over(S.even(S.OAK, 0.6), (lambda p, s: p[..., 0] > 3.2, S.VERDIGRIS[4])), "head", (0, 0, 18), (0, 32.6, -5.5), small=True)

    def lens():
        m.box((-3.4, 26.4, 4), (-0.6, 28.6, 4.35), S.cut(GOLD, S.ahead(-2.9, -1.1, 26.9, 28.1)), "head")
        m.box((-4.6, 27.6, 0), (-4.45, 28.1, 4.35), GOLD, "head", small=True)
    m.mirrored(lens)
    m.box((-0.6, 27.6, 4), (0.6, 28.0, 4.35), GOLD, "head", small=True)
    collar(m, S.cloth(S.LINEN, 0.8, 3, 0.62), 0.7, 22.9)
    return m


def provost(look, detail=1):
    """Anselm Cray: seventy-one, twenty of them cold. The gown is older than the roof."""
    m = Body(detail, **dict(STOUT, shoulders=0.96, belly=1.0))
    gown_ = patches(dyed(S.NIGHT, 671, 0.4), S.SLATE, 5, 0.95)
    edge = S.over(S.cloth(S.BRASS, 0.4, 3, 0.46), (S.every(S.band(0, 40), 2), S.NIGHT[1]))
    robe(m, gown_, edge, wide=1.4, band=1.4)
    stole(m, S.over(S.cloth(S.OCHRE, 0.8, 672, 0.52), (S.every(S.band(0, 22), 5, 1, "up"), S.NIGHT[2])), 6.0, 1.1)
    # A shawl, knitted by a student who failed.
    wool = plaid(S.BRICK, S.SAGE, S.LINEN, 673, 0.5, 2.5)
    shoulders(m, S.torn(wool, 20.2, 1.0, 4), 0.62, 19.4)
    m.box((-1.0, 20.4, m.front(1.3)), (1.0, 22.4, m.front(1.9)), S.over(GOLD, (S.ahead(-0.45, 0.45, 20.9, 21.9), S.plain(FLAME))), "chest", small=True)
    belt(m, S.HIDE, S.BRASS, 12.4, 0.9, 0.6, 1, tail=False)
    f = m.front(1.2)
    for i, x in enumerate((2.0, 2.8, 3.6, 4.2)):
        m.box((x, 7 - 0.5 * (i % 2), f), (x + 0.4, 10.75, f + 0.4), S.metal([S.IRON, S.BRASS, S.IRON, S.BRASS][i], i), [("hips", 0.6), ("leg_l", 0.4)], small=True)
    # The sandwich.
    m.box((-4.6, 8.4, f - 0.4), (-2.4, 10.2, f + 1.0), S.over(S.even(S.OCHRE, 0.62), (S.band(9.0, 9.5), S.MOSS[4])), [("hips", 0.6), ("leg_r", 0.4)], small=True)
    boots(m, S.HIDE, 2, seed=1)
    hands(m, S.PALE, 5, S.over(S.cloth(S.GREY, 0.8, 4, 0.5), (S.band(9, 10.4), S.flesh(S.PALE, 5))))
    face(m, S.PALE, BLUE, S.WHITE_HAIR, 674, old=2, smile=True, nose=1, brows="thick")
    beard(m, S.WHITE_HAIR, 675, 3.0, 1.1)
    long_hair(m, S.WHITE_HAIR, 676, 22.5, fringe=False)
    cap(m, S.cloth(S.NIGHT, 0.8, 677, 0.42), S.over(S.cloth(S.OCHRE, 0.4, 3, 0.5), (S.every(S.band(30.6, 31.1), 4), S.BRASS[6])), slouch=-0.6, high=1.0)
    return m


MAGES = ((S.SKIN, S.BROWN_HAIR, GREEN), (S.DEEP, S.BLACK_HAIR, DARK), (S.PALE, S.RED_HAIR, PALE_BLUE), (S.OLIVE, S.CHESTNUT, HAZEL))


def lantern_adept(look, detail=1):
    """One of those who have learned to throw fire and are still surprised by it. Men are even, women odd."""
    woman = look % 2 == 1
    skin, hue, eyes = MAGES[look]
    m = Body(detail, **(dict(WOMAN) if woman else dict(LEAN)))
    trousers(m, S.cloth(S.SOOT, 0.9, 6, 0.46, joints=(6,)))
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.56, joints=(17,)))
    gown(m, S.WOAD, 681 + look, S.WOAD[1], short=True)
    m.trunk(22.6, 12.8, S.quilt(S.SLATE, 5 + look, 0.48), 0.52, caps=(True, True))
    m.trunk(20.6, 18.2, S.over(S.quilt(S.SLATE, 5 + look, 0.48), (S.stamp(("..x..", ".xxx.", "xx.xx", ".xxx.", "..x.."), -1.25, 20.4, letter="x"), S.even(S.BRASS, 0.7))), 0.56)
    belt(m, S.HIDE, S.BRASS, 12.2, 1.1, 0.72, 1, look)
    lamp(m, 5.0, 6.6, 0.6, [("hips", 0.6), ("leg_l", 0.4)], 0.9)
    bracers(m, S.leather(S.HIDE, 3, 0.46), 15.2, 13.4, 0.5)
    boots(m, S.DARKHIDE, 5.0, S.leather(S.HIDE, 3, 0.46), look, straps=1)
    hood(m, dyed(S.WOAD, 691 + look, 0.5), up=False)
    hands(m, skin, look)
    face(m, skin, eyes, hue, 692 + look, woman=woman, freckles=look == 2, mouth=look % 4, nose=(0, 1, 0, 2)[look])
    if woman:
        long_hair(m, hue, 696 + look, braid=look == 1, tied=look == 3)
    else:
        short_hair(m, hue, 696 + look)
    return m


def lantern_magus(look, detail=1):
    """Has been out there, and come back, and gone out again."""
    woman = look % 2 == 1
    skin, hue, eyes = MAGES[(look + 1) % 4 if look % 2 == 0 else (look + 3) % 4]
    m = Body(detail, **(dict(WOMAN, shoulders=0.94) if woman else dict(LEAN, shoulders=1.02, arms=1.0)))
    steel, rim = S.metal(S.STEEL, 4, 0.5, dents=1.1), GOLD
    trousers(m, S.cloth(S.SOOT, 0.9, 6, 0.4, joints=(6,)))
    gown(m, S.NIGHT, 701 + look, S.NIGHT[1])
    m.trunk(22.4, 13.4, S.over(steel, (S.band(21.7, 22.5), rim), (S.band(13.3, 14.0), rim), (S.stamp(("...x...", "..xxx..", ".xx.xx.", ".x...x.", ".xx.xx.", "..xxx..", "...x..."), -1.75, 20.6, letter="x"), S.even(S.BRASS, 0.74)), (S.ahead(-0.45, 0.45, 18.4, 19.3), shining(FLAME))), 0.6, caps=(True, True))
    pauldrons(m, steel, 1.04, 3, rim=rim)
    belt(m, S.HIDE, S.BRASS, 12.0, 1.3, 0.78, 1, look)
    lamp(m, 5.3, 6.0, 0.6, [("hips", 0.6), ("leg_l", 0.4)], 1.05)
    bracers(m, S.over(steel, (S.band(13.4, 14.0), rim), (S.band(15.0, 15.6), rim)), 15.6, 13.4, 0.66)
    greaves(m, steel, rim=rim)
    boots(m, S.DARKHIDE, 5.0, S.leather(S.HIDE, 3, 0.46), look, straps=1)
    night = S.over(dyed(S.NIGHT, 711 + look, 0.5), (S.band(1.8, 3.0), S.cloth(S.BRASS, 0.4, 3, 0.5)))
    cape(m, night, 4.8, 2.0, S.cloth(S.OCHRE, 0.8, 4, 0.46))
    hood(m, dyed(S.NIGHT, 712 + look, 0.48))
    hands(m, skin, look, S.leather(S.DARKHIDE, 4, 0.46))
    face(m, skin, eyes, hue, 713 + look, woman=woman, old=look // 2, scar=[None, -2.0][look // 2])
    if not woman:
        beard(m, hue, 714 + look, 0.8, 1.0)
    return m


# ---- one more companion, who should not be here at all

def decimus(look, detail=1):
    """Decimus Varro: polished every winter for a hundred and four of them. There is not much inside, and all of it is polite."""
    m = Body(detail, **dict(BROAD, legs=1.0, waist=0.94))
    ash = S.over(S.flesh(S.UMBRA, 6, 0.4), (veins(721, 0.11), shining((255, 150, 60))))
    gold = S.metal(S.BRASS, 5, 0.5, dents=1.1)
    bright = S.metal(S.BRASS, 3, 0.72)
    purple = S.over(S.cloth(S.PLUM, 1.1, 722, 0.38), (S.blots(0.12, 1.4, 4), S.cloth(S.SOOT, 0.8, 4, 0.36)))
    m.trunk(23.7, 10, ash, 0.0, caps=(False, True))
    m.mirrored(lambda: m.arm(22.9, 12.9, ash, 0.0))
    m.mirrored(lambda: m.leg(12.2, 1.5, ash, 0.0))
    m.mirrored(lambda: m.arm(24, 17.2, purple, 0.24, caps=(True, True)))
    m.skirt(12.4, 5.2, S.over(purple, (S.band(5.1, 6.2), bright)), 0.36, 0.85)
    ragged(m, purple, 5.3, 0.4, 4, 1.4)
    straps_below(m, strips(S.WINE, S.BRASS[5], 5), 7.4, 0.52)
    eagle = S.stamp(("x..x..x", ".x.x.x.", "..xxx..", "xxx.xxx", "..xxx..", ".x.x.x.", "x..x..x"), -1.75, 21.6, letter="x")
    cuirass(m, S.over(gold, (S.ahead(-0.25, 0.25, 13.6, 18.4), S.BRASS[2]), (S.ahead(-2.0, 2.0, 16.4, 16.9), S.BRASS[2]), (eagle, S.PLUM[2])), bright, 13.0, 0.0)
    belt(m, S.WINE, S.BRASS, 12.4, 1.0, 0.86, 0, tail=False)
    pauldrons(m, gold, 1.14, 3, rim=bright)
    bracers(m, S.over(gold, (S.band(13.5, 14.1), S.BRASS[6]), (S.band(15.9, 16.6), S.BRASS[6])), 16.6, 13.4, 0.44)
    greaves(m, gold, rim=bright)
    boots(m, S.DARKHIDE, 2.0, seed=3)
    cape(m, S.over(S.torn(S.cloth(S.PLUM, 1.1, 723, 0.4), 2.6, 1.8, 6), (S.band(2.6, 3.8), S.cloth(S.BRASS, 0.4, 3, 0.4))), 5.2, 1.4, S.cloth(S.SOOT, 0.8, 4, 0.34))
    hands(m, S.UMBRA, 3, S.over(S.flesh(S.UMBRA, 724, 0.42), (veins(725, 0.2), shining((255, 150, 60)))))
    dead_face(m, S.UMBRA, 726, light=(255, 214, 140), cracks=(236, 120, 40), hollow=(20, 10, 6))
    helmet(m, gold, nasal=False, rim=bright)
    cheek_plates(m, gold, bright)
    neck_guard(m, gold)
    # A dent in the brow, where he leaned against the door.
    m.box((-1.4, 31.0, 4.5), (1.0, 32.4, 4.75), S.metal(S.BRASS, 9, 0.22), "head", small=True)
    return crest(m, S.over(S.hair(S.PLUM, 5, 0.5, 40), (S.blots(0.2, 0.9, 5), S.SOOT[2])), S.metal(S.BRASS, 4, 0.42), across=True, tall=2.5)


# ---- those they have to do with

def yusra(look, detail=1):
    """Yusra Benali: silk, silver and eleven years of not looking at a wall."""
    m = Body(detail, **MATRON)
    silk = dyed(S.WINE, 731, 0.46)
    figured = S.over(silk, (lambda p, s: ((np.floor(p[..., 1] / s.fine).astype(int) + 2 * np.floor((p[..., 0] + p[..., 2]) / s.fine).astype(int)) % 9 == 0) & (np.floor(p[..., 1] / s.fine).astype(int) % 3 == 0), S.BRASS[5]))
    trim = S.over(S.cloth(S.BRASS, 0.4, 3, 0.56), (S.every(S.band(0, 40), 3), S.WINE[1]))
    robe(m, S.cloth(S.SAND, 1.1, 732, 0.56, joints=(17,)), trim, wide=0.8, low=1.0)
    front = lambda k, s: s != FRONT  # noqa: E731
    m.trunk(23.6, 11.8, figured, 0.6, keep=front)
    m.skirt(12.2, 1.6, S.over(figured, (S.band(1.5, 3.0), trim)), 0.64, 0.9, keep=front, inside=S.cloth(S.OCHRE, 0.8, 4, 0.44))
    m.mirrored(lambda: m.strip(-2.5, 0.55, 23.5, 1.6, trim, 0.66))
    m.mirrored(lambda: m.arm(22.9, 15.4, S.over(figured, (S.band(15.3, 16.8), trim)), 0.62, caps=(True, True), hang=0.3))
    sash(m, S.cloth(S.TEAL, 1, 5, 0.5), grow=0.66)
    chain(m, SILVER, 1.1, 18.2, 2.9)
    f = m.front(1.1)
    m.box((-0.9, 16.6, f - 0.1), (0.9, 18.4, f + 0.4), S.over(SILVER, (S.ahead(-0.4, 0.4, 17.1, 17.9), S.STEEL[2])), "chest", small=True)
    boots(m, S.TANNED, 2, seed=1)
    hands(m, S.UMBER, 4, S.over(S.flesh(S.UMBER, 4), (S.band(9.6, 10.2), SILVER)))
    face(m, S.UMBER, DARK, S.GREY_HAIR, 733, woman=True, old=2, nose=2, brows="thin", lids=True)
    scarf = S.over(S.cloth(S.SAND, 1.2, 734, 0.6), (S.every(S.band(24, 34), 6, 1, "up"), S.WINE[3]))
    m.crown(33.1, {FRONT: 31.6, FRONT_L: 30.8, FRONT_R: 30.8, LEFT: 25, RIGHT: 25, BACK_L: 23.5, BACK_R: 23.5, BACK: 23.5}, scarf, 0.75)
    m.trunk(24.4, 22.4, scarf, 1.0, caps=(True, True))
    m.crown(31.8, {k: 30.9 for k in range(8)}, S.over(SILVER, (S.every(S.band(30, 32), 3), S.STEEL[2])), 0.95, cap=False)
    return m


def foreman(look, detail=1):
    """Hale Brandt: a big voice, a big axe and no sleep since the tree bled."""
    m = Body(detail, **dict(BROAD, belly=0.9, waist=1.16, arms=1.24))
    trousers(m, patches(S.cloth(S.UMBRA, 1.1, 741, 0.4, joints=(6,)), S.HIDE, 5, 0.86))
    check = plaid(S.BRICK, S.SOOT, S.OCHRE, 742, 0.46, 3.0)
    shirt(m, check, low=11.0)
    m.mirrored(lambda: m.arm(17.6, 16.2, check, 0.4, caps=(True, True)))
    m.mirrored(lambda: m.arm(16.4, 12.9, S.flesh(S.TAN, 5), 0.02))
    tunic(m, check, 8.0, 0.3, 0.5)
    vest = S.over(S.fur(S.BEAR, 5, 0.42), (S.ahead(-1.0, 1.0, 11, 23), check))
    m.trunk(23.2, 11.6, vest, 0.5, caps=(True, True))
    m.mirrored(lambda: m.strip(-2.0, 0.55, 23.6, 11.0, S.leather(S.DARKHIDE, 3, 0.5), 0.72))
    belt(m, S.HIDE, S.IRON, 11.4, 1.5, 0.76, 1, 3)
    # A coil of rope and a wedge.
    rope = S.over(S.cloth(S.STRAW, 0.4, 4, 0.5), (S.every(S.band(0, 40), 2), S.STRAW[2]))
    m.box((4.6, 6.4, -1.8), (5.9, 10.8, 1.8), S.cut(rope, S.ahead(-9, -9, 0, 0)), [("hips", 0.6), ("leg_l", 0.4)])
    boots(m, S.DARKHIDE, 5.6, S.leather(S.HIDE, 3, 0.42), 2, straps=3)
    hands(m, S.TAN, 5, S.over(S.leather(S.TANNED, 4, 0.42), (S.blots(0.2, 0.7, 3), S.MADDER[1])))
    face(m, S.TAN, BLUE, S.RED_HAIR, 743, grim=1, nose=3, lids=True, brows="thick")
    beard(m, S.RED_HAIR, 744, 2.6, 1.2)
    short_hair(m, S.RED_HAIR, 745, hat=True)
    wool = S.over(S.cloth(S.FOREST, 1, 746, 0.44), (S.every(S.band(30, 36), 2, 1, "up"), S.FOREST[1]))
    return cap(m, wool, S.cloth(S.FOREST, 0.6, 5, 0.32), slouch=0.4, high=1.6)


def sallow(look, detail=1):
    """Sallow: the coat of a man who was somebody, the smile of a man who has all evening."""
    m = Body(detail, **dict(LEAN, shoulders=1.0))
    trousers(m, S.cloth(S.SOOT, 1, 6, 0.42, joints=(6,)))
    shirt(m, S.cloth(S.LINEN, 1, 3, 0.62, joints=(17,)), puff=0.4)
    velvet = S.over(S.cloth(S.SAGE, 1.1, 751, 0.36), (S.blots(0.08, 1.0, 5), S.cloth(S.SAGE, 0.8, 4, 0.24)))
    gold = S.cloth(S.BRASS, 0.4, 3, 0.48)
    m.trunk(22.8, 12.0, S.over(S.cloth(S.OCHRE, 0.9, 752, 0.42), (S.every(S.ahead(-0.5, 0.5, 13, 22), 3, axis="up"), S.BRASS[6]), (S.ahead(-0.25, 0.25, 12, 23), S.OCHRE[1])), 0.32, caps=(True, True))
    front = lambda k, s: s != FRONT  # noqa: E731
    m.trunk(23.6, 11.8, S.over(velvet, (S.band(22.8, 23.7), gold)), 0.48, keep=front)
    m.skirt(12.2, 3.6, S.over(velvet, (S.band(3.5, 4.4), gold)), 0.52, 1.0, keep=front, inside=S.cloth(S.OCHRE, 0.8, 4, 0.34))
    m.mirrored(lambda: m.strip(-2.5, 0.45, 23.5, 3.6, gold, 0.54))
    m.mirrored(lambda: m.arm(22.9, 13.8, S.over(velvet, (S.band(13.7, 15.4), S.over(S.cloth(S.OCHRE, 0.6, 3, 0.44), (S.every(S.band(14.4, 14.9), 3), S.BRASS[6])))), 0.4, caps=(True, True)))
    belt(m, S.DARKHIDE, S.BRASS, 12.0, 1.2, 0.7, 1, 2)
    knife(m, 4.6, 5)
    # A tinderbox on a chain where a better man would wear a seal.
    chain(m, GOLD, 0.95, 17.6, 2.4)
    f = m.front(0.95)
    m.box((-0.8, 15.6, f - 0.1), (0.8, 17.6, f + 0.7), S.over(S.metal(S.IRON, 4, 0.44), (S.ahead(-0.35, 0.35, 16.2, 17.0), S.plain(EMBER))), "chest", small=True)
    boots(m, S.DARKHIDE, 6.4, S.leather(S.TANNED, 4, 0.44), 2, straps=1)
    m.trunk(24.2, 22.6, S.over(S.cloth(S.LINEN, 1, 4, 0.66), (S.every(S.band(22, 25), 2, 1, "up"), S.LINEN[3])), 0.9, caps=(True, True))
    cape(m, S.over(S.cloth(S.SOOT, 1.1, 753, 0.4), (S.blots(0.05, 0.8, 4), S.RUSSET[2])), 4.6, 3.4, S.cloth(S.BRICK, 0.8, 4, 0.42))
    hands(m, S.PALE, 5, S.leather(S.SOOT, 4, 0.42))
    face(m, S.PALE, (150, 168, 120), S.BLOND_HAIR, 754, smile=True, nose=2, brows="arched", old=1, lids=True)
    beard(m, S.BLOND_HAIR, 755, 0.8, 0.7)
    long_hair(m, S.BLOND_HAIR, 756, 22.5, fringe=False, part=-1)
    return m


ROLES = {"maelis": (maelis, 1), "sigrun": (sigrun, 1), "idris": (idris, 1), "wren": (wren, 1), "cassian": (cassian, 1), "dace": (dace, 1), "ysolt": (ysolt, 1), "decimus": (decimus, 1),
         "provost": (provost, 1), "lantern_adept": (lantern_adept, 4), "lantern_magus": (lantern_magus, 4), "yusra": (yusra, 1), "foreman": (foreman, 1), "sallow": (sallow, 1)}
