"""The mounted soldiers of the six peoples: for each one kind that scouts, chases and shoots, and one that breaks a line with the
lance. Coats are parted for the saddle and boots reach to the knee; the lances carry the finest things their people own, for
whoever can feed a warhorse can pay a smith. Joined to the others by `soldiers.enlist`."""
import numpy as np

import heraldry as H
import soldiers as A
import stuff as S
from people import BROAD, LEAN, MAN, belt, boots, bracers, coif, cuirass, greaves, hands, hat, helmet, kettle_hat, knife, pauldrons, quiver, shirt, strap, tassets, trousers
from soldiers import CLOTH, LEATHER, PRIDE, cape, dyed, fish, gloves, hide, hose, lamellar, mail, mantle, plume, slit

RED = H.RED


def knee_boots(m, seed=2, light=S.TANNED):
    """For the saddle: high, soft, and strapped below the knee."""
    return boots(m, LEATHER, 6.5, S.leather(light, seed + 7, 0.46), seed, straps=2)


def sign_on(name, colour, top=21.0, size=6.5):
    """The sign of a people on somebody's breast."""
    livery = H.LIVERIES[name]
    return lambda p, s: (s.n[2] > 0.5) & H.sign(livery, p[..., 0], top - size / 2 - p[..., 1], size), colour


def back_sign(name, colour, top=18.0, size=6.5):
    livery = H.LIVERIES[name]
    return lambda p, s: (s.n[2] < -0.5) & H.sign(livery, -p[..., 0], top - size / 2 - p[..., 1], size), colour


# ---- Ostrane

def ostrane_outrider(m):
    """Quartered red and white over mail."""
    hose(m)
    mail(m, S.STEEL, 5, 7.4, 13.6)
    red, white = S.cloth(RED, 1, 811, 0.5), S.cloth(H.CHALK, 1, 812, 0.56)
    coat = S.over(red, (lambda p, s: (p[..., 0] < 0) != (p[..., 1] < 17.4), white), (S.band(7.9, 8.7), S.even(S.BRASS, 0.5)))
    m.trunk(23.2, 11.8, coat, 0.54)
    m.skirt(12.2, 8.0, coat, 0.56, 0.75, keep=slit)
    belt(m, LEATHER, S.BRASS, 12.2, 1.2, 0.74, 1)
    strap(m, hide(3, 0.48), True, 0.7, 0.6)
    pauldrons(m, A.STEEL, 0.94, 2)
    bracers(m, hide(6, 0.48), 16.4, 13.5, 0.44)
    knee_boots(m)
    cape(m, S.over(red, (S.band(6.0, 7.0), S.even(S.BRASS, 0.5))), 4.6, 6.0, S.cloth(CLOTH, 0.8, 4, 0.44))
    return gloves(m)


def plumed_kettle(m):
    """A kettle hat with a cock's feathers."""
    coif(m, S.mail(S.STEEL, 5, 0.38))
    kettle_hat(m, A.STEEL, S.metal(S.BRASS, 3, 0.52))
    return plume(m, S.hair(RED, 5, 0.54, 40), 2.5, 5.5, 0.8, (0, 33.75, -1))


def ostrane_lancer(m):
    """White harness under the tower, gold at every rim."""
    rim = S.metal(S.BRASS, 3, 0.56)
    white = S.metal(S.STEEL, 21, 0.56, polish=1.2)
    hose(m)
    mail(m, S.STEEL, 5, 6.6)
    red = S.cloth(RED, 1, 821, 0.48)
    m.skirt(12.3, 5.4, S.over(red, (S.band(5.3, 6.6), S.even(S.BRASS, 0.52))), 0.5, 0.8, keep=slit)
    cuirass(m, S.over(white, sign_on("ostrane", RED[3], 21.0), (S.band(13.0, 13.6), rim)), rim, 13.2, 0.0)
    belt(m, LEATHER, S.BRASS, 12.3, 1.2, 0.84, 0)
    tassets(m, white, rim=rim)
    pauldrons(m, white, 1.28, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 17.8, white, 0.46, caps=(True, True)))
    bracers(m, S.over(white, (S.band(13.5, 14.1), rim), (S.band(16.0, 16.7), rim)), 16.7, 13.5, 0.54)
    m.mirrored(lambda: m.leg(10.6, 7.0, white, 0.42, caps=(True, True)))
    greaves(m, white, rim=rim)
    boots(m, S.DARKHIDE, 4, seed=5, metal=white)
    cape(m, S.over(S.cloth(H.CHALK, 1, 5, 0.58), (S.band(2.0, 3.6), red), back_sign("ostrane", RED[3])), 5.0, 2.4, S.cloth(RED, 0.8, 4, 0.44))
    hands(m, A.SKIN, 0, S.metal(S.STEEL, 6, 0.5))
    return m


def tower_helm(m):
    """A great helm that carries a tower, as the kingdom does."""
    A.great_helm(m)
    gold = S.metal(S.BRASS, 4, 0.6)
    m.box((-2, 33.5, -2), (2, 34.5, 2), gold, "head")
    m.box((-1.5, 34.5, -1.5), (1.5, 37.5, 1.5), S.over(S.even(RED, 0.5), (lambda p, s: (abs(s.n[1]) < 0.5) & (np.abs(p[..., 0] if abs(s.n[2]) > 0.5 else p[..., 2]) < 0.5) & (p[..., 1] > 35) & (p[..., 1] < 36.5), RED[0])), "head")
    for x in (-1.75, 0.75):
        for z in (-1.75, 0.75):
            m.box((x, 37.5, z), (x + 1, 38.5, z + 1), gold, "head", small=True)
    return m


def feathered_helm(m):
    A.visored_helm(m)
    return m.box((-0.4, 34, -2.5), (0.4, 39, -1.5), S.even(H.CHALK, 0.7), "head").box((-0.4, 37, -4), (0.4, 40, -2.5), S.even(RED, 0.56), "head", small=True)


# ---- Vaelmark

def vaelmark_outrider(m):
    """Mail, a short blue coat and a cloak that has seen rain."""
    hose(m)
    mail(m, S.IRON, 5, 6.8, 14.0, 0.4)
    m.trunk(22.8, 12.2, S.over(A.NORTH, (S.band(12.1, 13.2), A.BORDER), (S.ahead(-0.5, 0.5, 12, 22.8), S.DARKHIDE[2])), 0.48, caps=(True, True))
    m.skirt(12.4, 8.6, S.over(A.NORTH, (S.band(8.5, 9.6), A.BORDER)), 0.5, 0.75, keep=slit)
    belt(m, LEATHER, S.BRASS, 12.0, 1.3, 0.76, 1)
    knife(m, -4.8, 3)
    strap(m, hide(3, 0.48), False, 0.66, 0.7)
    bracers(m, hide(6), 16.4, 13.5, 0.44)
    boots(m, LEATHER, 6.0, A.PELT, 5, straps=2)
    cape(m, S.over(S.cloth(CLOTH, 1, 6, 0.44), (S.band(4.6, 5.8), A.BORDER)), 4.9, 4.6, S.cloth(S.SOOT, 0.8, 4, 0.4))
    m.trunk(24, 22.25, A.PELT, 0.95, caps=(True, True))
    return gloves(m)


def vaelmark_thane(m):
    """Scales of blue steel, a bearskin, and rings on both arms, one for each king they have served."""
    gold, blue = S.metal(S.BRASS, 4, 0.58), fish(S.SLATE, 5, 0.52)
    hose(m)
    mail(m, S.IRON, 5, 5.4, 15.0, 0.38)
    m.trunk(22.9, 11.8, blue, 0.56, caps=(True, True))
    m.skirt(12.4, 6.6, blue, 0.62, 0.85, keep=slit)
    belt(m, LEATHER, S.BRASS, 12.0, 1.5, 0.88, 1)
    m.box((-1.25, 11.75, m.front(0.85)), (1.25, 13.75, m.front(1.45)), S.over(gold, sign_on("vaelmark", S.BRASS[1], 13.75, 2.0)), "hips", small=True)
    pauldrons(m, A.IRON, 1.16, 3, rim=gold)
    m.mirrored(lambda: m.arm(18.6, 17.4, gold, 0.42, caps=(True, True)))
    bracers(m, S.over(A.IRON, (S.every(S.band(13.5, 16.6), 3, 1, "up"), gold)), 16.6, 13.5, 0.5)
    greaves(m, A.IRON, rim=gold)
    boots(m, LEATHER, 4.6, A.PELT, 5)
    cape(m, S.over(S.cloth(A.SEA, 1, 5, 0.5), (S.band(2.6, 4.2), A.BORDER), back_sign("vaelmark", H.CHALK[5])), 5.2, 2.6, S.fur(PRIDE, 4, 0.4))
    mantle(m, S.fur(PRIDE, 8, 0.48), 0.75, 21.4)
    return hands(m, A.SKIN, 0, S.metal(S.IRON, 6, 0.44))


def winged_helm(m):
    """The wings of a sea eagle."""
    gold = S.metal(S.BRASS, 4, 0.58)
    A.mail_curtain(m)
    helmet(m, A.IRON, nasal=True, rim=gold, cheeks=True)
    A.spectacles(m, gold)
    white = S.over(S.even(H.CHALK, 0.66), (lambda p, s: (abs(s.n[0]) > 0.5) & (np.floor((p[..., 2] - 0.4 * p[..., 1]) / s.fine + 1e-3).astype(int) % 3 == 0), H.CHALK[2]), (S.band(36.5, 40), S.SLATE[2]))
    for i, (y, a, b, high) in enumerate(((31, -1.5, 1.5, 4.0), (33, -3.5, -0.5, 4.5), (35, -5.5, -2.5, 4.0))):
        m.mirrored(lambda i=i, y=y, a=a, b=b, high=high: m.box((-5.5 - 0.15 * i, y, a), (-4.8 - 0.15 * i, y + high, b), white, "head"))
    return m.mirrored(lambda: m.box((-5.75, 30.5, -1.25), (-4.65, 32, 1.25), gold, "head", small=True))


# ---- Sarith

def sarith_horse_archer(m):
    """A quilted coat in yellow and red, and more arrows than anybody can count."""
    sun = dyed(H.SUN, 5, 0.52)
    A.desert_boots(m)
    shirt(m, A.DESERT, puff=0.5)
    coat = S.over(S.quilt(H.SUN, 831, 0.5, 1.5), (S.ahead(-0.5, 0.5, 5, 23), S.MADDER[3]), (S.band(6.3, 7.4), A.HEM))
    m.trunk(23.2, 11.8, coat, 0.46)
    m.skirt(12.2, 6.4, coat, 0.5, 0.9, keep=slit)
    m.mirrored(lambda: m.arm(23, 18.2, S.over(coat, (S.band(18.1, 19.0), A.HEM)), 0.42, caps=(True, True)))
    A.sash(m, S.cloth(CLOTH, 1, 5, 0.5))
    bracers(m, S.over(hide(3, 0.5), (S.band(13.5, 14.1), S.BRASS[5]), (S.band(16.0, 16.7), S.BRASS[5])), 16.7, 13.5, 0.44)
    boots(m, LEATHER, 6.0, S.cloth(S.MADDER, 0.4, 3, 0.46), 4)
    m.trunk(24, 22.6, sun, 0.8, caps=(True, True))
    gloves(m)
    quiver(m)
    # A second quiver at the hip.
    hang = [("hips", 0.7), ("leg_r", 0.3)]
    m.box((-6.0, 6.5, -2.4), (-4.4, 12.0, -0.2), S.over(S.leather(LEATHER, 5, 0.5), (S.band(10.6, 11.4), S.BRASS[4])), hang)
    return m.box((-5.8, 12.0, -2.2), (-4.6, 13.8, -0.4), S.over(S.even(S.LINEN, 0.66), (lambda p, s: np.floor(p[..., 0] / s.fine + p[..., 2] / s.fine).astype(int) % 2 == 0, S.MADDER[3])), hang, small=True)


def steppe_hat(m):
    """Felt drawn to a point over a broad brim of fur."""
    hat(m, [(4.7, 4.7, 29.5, 31.75), (4.0, 4.0, 31.75, 33.5), (2.75, 2.75, 33.5, 35), (1.5, 1.5, 35, 36.25), (0.6, 0.6, 36.25, 37.25)], S.over(S.cloth(PRIDE, 1.2, 9, 0.5), (S.band(33.3, 33.8), S.BRASS[5])))
    hat(m, [(5.35, 5.35, 29.25, 31.25)], S.fur(S.FOX, 4, 0.5))
    m.mirrored(lambda: m.box((-5.1, 25, -2.5), (-4.5, 29.5, 1.5), S.fur(S.FOX, 5, 0.46), "head"))
    return m.box((-4.4, 25, -5.0), (4.4, 29.5, -4.5), S.cloth(PRIDE, 1.2, 9, 0.44), "head")


def sarith_faris(m):
    """Gilded plates over red silk; the cloak is white, and stays white."""
    plates, gold, steel = lamellar(S.BRASS, S.MADDER, 5, 0.5), S.metal(S.BRASS, 4, 0.6), S.metal(S.STEEL, 4, 0.5)
    silk = S.over(S.cloth(S.MADDER, 1.1, 5, 0.5), (lambda p, s: ((np.floor(p[..., 1] / s.fine).astype(int) + np.floor(A.flat_around(p, s) / s.fine).astype(int)) % 7 == 0) & (np.floor(p[..., 1] / s.fine).astype(int) % 3 == 0), S.BRASS[5]))
    A.desert_boots(m)
    shirt(m, silk, puff=0.45)
    mail(m, S.STEEL, 5, 6.6, 15.4, 0.42)
    m.skirt(12.3, 5.2, S.over(silk, (S.band(5.1, 6.2), A.HEM)), 0.4, 0.85, keep=slit)
    m.trunk(22.9, 12.0, plates, 0.54, caps=(True, True))
    m.skirt(12.4, 7.6, plates, 0.66, 0.8, keep=slit)
    m.box((-3.5, 14.75, m.front(0.45)), (3.5, 21.75, m.front(1.0)), S.over(steel, sign_on("sarith", S.BRASS[5], 21.5)), "chest")
    A.sash(m, S.cloth(CLOTH, 1, 5, 0.5), grow=0.72)
    pauldrons(m, plates, 1.1, 3, rim=gold)
    bracers(m, S.over(gold, (S.band(14.6, 15.4), S.MADDER[3])), 16.7, 13.5, 0.48)
    greaves(m, steel, rim=gold)
    boots(m, LEATHER, 4.5, S.cloth(S.MADDER, 0.4, 3, 0.46), 4)
    cape(m, S.over(S.cloth(H.CHALK, 1, 4, 0.62), (S.band(2.4, 3.8), A.HEM)), 5.1, 2.6, S.cloth(S.MADDER, 0.8, 4, 0.44))
    return hands(m, A.SKIN, 0, steel)


def egret_helm(m):
    """A spire of steel, and two white feathers that nobody has yet cut off."""
    A.spired_helm(m)
    white = S.over(S.even(H.CHALK, 0.74), (S.band(38.5, 41), H.SUN[4]))
    return m.mirrored(lambda: m.box((-3.0, 32.5, 3.6), (-2.25, 37.5, 4.2), white, "head").box((-3.25, 37.5, 3.0), (-2.5, 40, 3.6), white, "head", small=True))


# ---- Druhmar

def druhmar_ridgerider(m):
    """Plaid over leather, and a wolf's skin against the wind on the ridge."""
    hose(m)
    shirt(m, A.CHECK, puff=0.3)
    m.mirrored(lambda: m.arm(17.6, 12.9, A.inked(), 0.1))
    A.laced(m, 7, 0.42, 0.5)
    m.skirt(12.5, 7.4, A.CHECK, 0.44, 0.85, keep=slit)
    pauldrons(m, A.BRONZED, 0.94, 2, rim=A.BRIGHT_BRONZE)
    belt(m, LEATHER, A.BRONZE, 12.0, 1.3, 0.74, 2)
    knife(m, -4.8, 3)
    bracers(m, S.over(hide(4, 0.5), (S.every(S.band(13.4, 16.4), 3, 1, "up"), A.BRIGHT_BRONZE)), 16.4, 13.4, 0.42)
    boots(m, LEATHER, 6.0, A.PELT, 5, straps=3)
    cape(m, S.fur(PRIDE, 4, 0.46), 4.9, 5.4, A.CHECK)
    mantle(m, S.fur(PRIDE, 6, 0.5), 0.5, 21.8, arms=False)
    A.torc(m, A.BRONZED, 0.95)
    return hands(m, A.SKIN, 0)


def mare_helm(m):
    """Bronze, with the mane of the first horse they rode."""
    helmet(m, A.BRONZED, nasal=False, rim=A.BRIGHT_BRONZE, cheeks=True)
    mane = S.hair(PRIDE, 5, 0.5, 40)
    m.box((-0.75, 33.5, -4), (0.75, 36.25, 3), mane, "head").box((-0.75, 32, 3), (0.75, 35, 4.9), mane, "head", small=True)
    m.box((-0.75, 28, -6.2), (0.75, 35.25, -4.4), mane, "head")
    return m.box((-0.75, 23.5, -6.0), (0.75, 28, -5.0), S.cut(mane, m.bitten({side: 23.5 for side in range(8)}, 1.5, 3)), "tail_1")


def druhmar_stagward(m):
    """Green bronze, ivy, and the crown of the oldest stag in the wood."""
    scale = fish(A.BRONZE, 5, 0.54)
    hose(m)
    shirt(m, A.CHECK, puff=0.3)
    m.skirt(12.6, 5.6, S.over(A.CHECK, (S.band(5.5, 6.4), S.even(S.OCHRE, 0.5))), 0.44, 0.9, keep=slit)
    m.trunk(23.0, 12.0, scale, 0.52, caps=(True, True))
    plate = S.over(A.BRONZED, sign_on("druhmar", A.BRIGHT_BRONZE, 21.5))
    cuirass(m, plate, A.BRIGHT_BRONZE, 14.5, 0.0)
    m.skirt(12.4, 7.8, scale, 0.66, 0.8, keep=slit)
    belt(m, LEATHER, A.BRONZE, 12.0, 1.4, 0.84, 1)
    pauldrons(m, A.BRONZED, 1.18, 3, rim=A.BRIGHT_BRONZE)
    bracers(m, S.over(A.BRONZED, (S.band(13.4, 14.0), A.BRIGHT_BRONZE), (S.band(16.2, 16.8), A.BRIGHT_BRONZE)), 16.8, 13.4, 0.5)
    m.mirrored(lambda: m.leg(10.6, 7.0, A.BRONZED, 0.4, caps=(True, True)))
    greaves(m, A.BRONZED, rim=A.BRIGHT_BRONZE)
    boots(m, LEATHER, 4.6, A.PELT, 5)
    cape(m, S.over(S.cloth(H.GROVE, 1, 6, 0.5), (S.band(2.4, 3.8), S.cloth(S.OCHRE, 0.4, 3, 0.5)), back_sign("druhmar", S.OCHRE[5])), 5.2, 2.6, S.fur(PRIDE, 4, 0.36))
    A.leaf_mantle(m, 9)
    return gloves(m)


def great_stag_helm(m):
    helmet(m, A.BRONZED, nasal=True, rim=A.BRIGHT_BRONZE, cheeks=True)
    hat(m, [(5.1, 5.1, 30.75, 31.75)], A.foliage(6, 30.75))
    return A.antlers(m, 1.35, 2, (4.0, 32.0, -0.5))


# ---- Celestine

def celestine_equite(m):
    """A horseman of the old roll: mail, a purple cloak and a horse the state paid for."""
    purple = dyed(H.PURPLE, 5, 0.5)
    hose(m)
    mail(m, S.STEEL, 5, 7.6, 18.0, 0.46)
    m.skirt(12.4, 6.4, S.over(purple, (S.band(6.3, 7.4), A.BRAID)), 0.34, 0.8, keep=slit)
    A.straps_below(m, A.strips(LEATHER, S.BRASS[6], 5), 8.0, 0.52)
    m.trunk(22.6, 12.4, S.over(S.scales(S.STEEL, 5, 0.5, edge=S.BRASS), (S.band(12.3, 13.0), S.BRASS[4])), 0.48, caps=(True, True))
    belt(m, LEATHER, S.BRASS, 12.0, 1.1, 0.72, 0)
    bracers(m, hide(3, 0.48), 16.2, 13.4, 0.36)
    knee_boots(m, 3)
    cape(m, S.over(S.cloth(H.PURPLE, 1, 4, 0.5), (S.band(4.0, 5.2), A.THREAD)), 4.8, 4.0, S.cloth(CLOTH, 0.8, 4, 0.5))
    m.box((-3.75, 21.75, 2.4), (-2.25, 23.25, 3.5), S.metal(S.BRASS, 4, 0.62), "chest", small=True)
    m.trunk(24, 23.0, S.cloth(CLOTH, 0.8, 3, 0.52), 0.85, caps=(True, True))
    return gloves(m)


def celestine_cataphract(m):
    """Bronze scales on the rider as on the horse. Under the mask it is hot, and nobody has ever complained aloud."""
    scale, gold = S.scales(S.BRASS, 5, 0.48, edge=S.BRASS), S.metal(S.BRASS, 5, 0.56)
    violet = S.metal(H.PURPLE, 3, 0.5)
    trousers(m, scale)
    shirt(m, scale, puff=0.1)
    m.trunk(23.0, 12.0, scale, 0.5, caps=(True, True))
    m.skirt(12.4, 5.6, S.over(scale, (S.band(5.5, 6.8), S.cloth(H.PURPLE, 0.6, 4, 0.5))), 0.6, 0.85, keep=slit)
    cuirass(m, S.over(gold, sign_on("celestine", H.PURPLE[3], 22.0)), S.metal(S.BRASS, 3, 0.74), 14.8, 0.0)
    belt(m, S.WINE, S.BRASS, 12.4, 1.2, 0.86, 0, tail=False)
    pauldrons(m, gold, 1.18, 3, rim=violet)
    bracers(m, S.over(gold, (S.every(S.band(13.5, 16.6), 3), S.BRASS[2])), 16.7, 13.4, 0.5)
    greaves(m, gold, rim=violet)
    boots(m, S.DARKHIDE, 4, seed=5, metal=gold)
    cape(m, S.over(S.cloth(H.PURPLE, 1, 4, 0.52), (S.band(2.0, 3.6), A.THREAD), back_sign("celestine", S.BRASS[5])), 5.2, 2.2, S.cloth(CLOTH, 0.8, 4, 0.5))
    m.trunk(24, 22.8, S.mail(S.BRASS, 5, 0.44), 0.95, caps=(True, True))
    return hands(m, A.SKIN, 0, gold)


def masked_galea(m):
    """A face of bronze, as calm as a statue's."""
    gold = S.metal(S.BRASS, 4, 0.58)
    dark = np.array([12, 8, 14.0])
    coif(m, S.mail(S.BRASS, 5, 0.42))
    A.shell(m, S.over(gold, (S.stamp(("xxx", "xxx"), 1.0, 28.5, mirror=True, letter="x"), dark), (S.stamp(("xxxxx",), 0.5, 29.25, mirror=True, letter="x"), S.BRASS[2]), (S.stamp((".xxxx.",), -1.5, 25.75, letter="x"), dark),
                      (S.ahead(-0.5, 0.5, 26.5, 29), S.BRASS[6])))
    helmet(m, gold, nasal=False, rim=S.metal(H.PURPLE, 4, 0.5))
    A.neck_guard(m, gold)
    return A.crest(m, S.hair(PRIDE, 5, 0.52, 40), S.metal(S.BRASS, 4, 0.46), tall=3.25)


# ---- Grael

def grael_pricker(m):
    """Rust-red leather with iron sewn into it, and a scarf against the ash."""
    studs = S.over(S.leather(H.RUSTRED, 841, 0.44), (lambda p, s: (np.floor(p[..., 1] / s.fine).astype(int) % 3 == 0) & (np.floor(A.flat_around(p, s) / s.fine).astype(int) % 3 == 0), S.IRON[5]))
    hose(m)
    rings = mail(m, H.JET, 5, 7.0, 13.6, 0.52)
    m.trunk(23.0, 11.8, studs, 0.5)
    m.skirt(12.2, 7.4, S.over(studs, (S.band(7.3, 8.2), H.JET[2])), 0.54, 0.8, keep=slit, inside=A.DUSK)
    belt(m, LEATHER, S.IRON, 12.2, 1.2, 0.74, 1)
    strap(m, hide(3, 0.42), True, 0.66, 0.6)
    knife(m, -4.9, 3)
    pauldrons(m, A.BLACK, 0.96, 2, rim=A.EDGE)
    bracers(m, S.over(A.BLACK, (S.band(13.5, 14.1), A.EDGE)), 16.4, 13.5, 0.46)
    knee_boots(m, 5, S.HIDE)
    m.trunk(24, 22.5, rings, 0.95, caps=(True, True))
    A.tied_scarf(m, S.cloth(CLOTH, 1.2, 5, 0.5))
    return gloves(m, 0.44)


def grael_lancer(m):
    """Black harness with the beacon on it, and embers along the edge of the cloak."""
    hose(m)
    rings = mail(m, H.JET, 5, 6.0, 13.6, 0.52)
    rust = S.cloth(H.RUSTRED, 1, 5, 0.5)
    m.skirt(12.4, 5.0, S.over(rust, (S.band(4.9, 6.2), H.JET[2])), 0.5, 0.85, keep=slit, inside=A.DUSK)
    cuirass(m, S.over(A.BLACK, sign_on("grael", H.RUSTRED[5], 21.5)), A.EDGE, 13.2, 0.0)
    tassets(m, A.BLACK, rim=A.EDGE)
    belt(m, LEATHER, S.IRON, 12.2, 1.3, 0.86, 0)
    pauldrons(m, A.BLACK, 1.3, 3, rim=A.EDGE)
    m.mirrored(lambda: m.arm(20.4, 17.8, A.BLACK, 0.46, caps=(True, True)))
    bracers(m, S.over(A.BLACK, (S.band(13.5, 14.1), A.EDGE), (S.band(16.0, 16.7), A.EDGE)), 16.7, 13.5, 0.54)
    m.mirrored(lambda: m.leg(10.6, 7.0, A.BLACK, 0.42, caps=(True, True)))
    greaves(m, A.BLACK, rim=A.EDGE)
    boots(m, S.DARKHIDE, 4, seed=5, metal=A.BLACK)
    ember = S.over(rust, (lambda p, s: p[..., 1] < 6.0 + 2.2 * np.sin(p[..., 0] * 1.7) + 1.4 * np.sin(p[..., 0] * 3.9 + 1), S.cloth(H.JET, 0.6, 3, 0.4)), back_sign("grael", H.JET[1], 19.0))
    cape(m, ember, 5.2, 2.0, S.cloth(S.SOOT, 0.8, 4, 0.34))
    m.trunk(24, 22.5, rings, 1.05, caps=(True, True))
    return hands(m, A.SKIN, 0, A.BLACK)


def burning_sallet(m):
    """Its crest is dyed like a beacon, dark at the root and bright at the tip."""
    A.sallet(m, A.BLACK, A.EDGE, visor=A.BLACK)
    fire = lambda p, s: S.tone(H.RUSTRED, S.lit(p, s, np.clip((p[..., 1] - 33) / 6, 0.1, 1)))  # noqa: E731
    return m.box((-0.75, 34.25, -4), (0.75, 37.5, 2.5), fire, "head").box((-0.75, 35.5, -6), (0.75, 39.5, -3), fire, "head").box((-0.75, 34.5, 2.5), (0.75, 36, 3.75), fire, "head", small=True)


ALL, HAIR = A.ALL, A.HAIR
HATS = {
    "plumed_kettle": (plumed_kettle, HAIR, {}), "tower_helm": (tower_helm, ALL, dict(c="madder linen ochre jet woad")), "feathered_helm": (feathered_helm, HAIR, dict(c="madder linen ochre jet woad")),
    "winged_helm": (winged_helm, HAIR, {}), "steppe_hat": (steppe_hat, ("crown",), dict(c="madder woad forest teal wine")), "egret_helm": (egret_helm, HAIR, dict(c="chalk sun madder woad teal")),
    "mare_helm": (mare_helm, ("crown",), dict(c="wolf bear fox jet")), "great_stag_helm": (great_stag_helm, ("crown",), {}), "masked_galea": (masked_galea, ALL, dict(c="purple wine chalk jet")),
    "burning_sallet": (burning_sallet, ALL, {}),
}
RIDERS = {
    "ostrane_outrider": (ostrane_outrider, LEAN, {"plumed_kettle": 3, "archers_sallet": 1, "iron_cap": 1}, {"": 2, "armband": 1}, A.WATER, dict(a="soot wool hide", b="linen woad jet ochre", d=A.HIDES)),
    "ostrane_lancer": (ostrane_lancer, BROAD, {"tower_helm": 1, "feathered_helm": 1}, {"": 1}, {"": 1}, dict(a="soot wool wine", d=A.HIDES)),
    "vaelmark_outrider": (vaelmark_outrider, MAN, {"northern_helm": 3, "northern_cap": 2, "": 1}, A.CHARM, {"": 2, "horn": 1, "flask": 1}, dict(a=A.DULL, b="slate wool soot teal umbra", c=A.FURS, d=A.HIDES)),
    "vaelmark_thane": (vaelmark_thane, BROAD, {"winged_helm": 2, "raven_helm": 1}, A.CHARM, {"": 2, "horn": 1}, dict(a=A.DULL, c="bear wolf black", d=A.HIDES)),
    "sarith_horse_archer": (sarith_horse_archer, LEAN, {"steppe_hat": 2, "veiled_turban": 1, "wound_turban": 1}, A.CHARM, A.WATER, dict(a=A.DESERT_HOSE, b=A.SASHES, d=A.HIDES)),
    "sarith_faris": (sarith_faris, MAN, {"egret_helm": 2, "mirror_helm": 1}, {"": 1}, {"": 1}, dict(a="linen dune madder", b="madder wine woad", d=A.HIDES)),
    "druhmar_ridgerider": (druhmar_ridgerider, LEAN, {"mare_helm": 2, "heron_helm": 1, "clan_band": 1, "": 1}, {"": 1}, A.WOODS, dict(a="wool hide forest umbra", b="grove ochre hide moss", c=A.FURS, d=A.HIDES)),
    "druhmar_stagward": (druhmar_stagward, BROAD, {"great_stag_helm": 1}, A.CHARM, {"": 2, "horn": 1}, dict(a="wool hide forest umbra", b="grove ochre hide moss", c=A.FURS, d=A.HIDES)),
    "celestine_equite": (celestine_equite, MAN, {"plumed_galea": 2, "bronze_galea": 1, "marching_helm": 1}, {"": 1}, A.WATER, dict(a="wine linen night wool", b="wine linen ochre teal", d=A.HIDES)),
    "celestine_cataphract": (celestine_cataphract, BROAD, {"masked_galea": 1}, {"": 1}, {"": 1}, dict(b="chalk wine night", d=A.HIDES)),
    "grael_pricker": (grael_pricker, LEAN, {"black_sallet": 2, "winter_cap": 1, "black_kettle": 1}, {"": 1}, A.ROAD, dict(a="soot wool hide slate", b="soot linen jet ochre", c=A.FURS, d=A.HIDES)),
    "grael_lancer": (grael_lancer, BROAD, {"burning_sallet": 2, "closed_sallet": 1}, {"": 1}, {"": 1}, dict(a="soot jet", d=A.HIDES)),
}
