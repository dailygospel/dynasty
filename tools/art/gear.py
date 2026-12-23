"""Armour that players wear: four kinds of body armour with a helmet each, in an ordinary make and in one that smiths brag about.

Nobody's arms are on it, for it has to suit a stranger as well as a lord. Cloth takes the colour a player has chosen for their
clothes (slot a), hose and leather that of their past (b and d). The better make is worn from Superb on, see
`Attire.java`. `enlist` hands it all to the wardrobe, as in soldiers.py."""
import stuff as S
from figure import FRONT
from people import (BROAD, MAN, belt, boots, bracers, coif, cuirass, greaves, hands, hat, helmet, hood, kettle_hat, pauldrons, shirt, shoulders, tassets, trousers, tunic)
from soldiers import buried_head, cape, flat_around, mail, plume, sallet, slit
from townsfolk import plates_at_the_elbow

CLOTH, HOSE, LEATHER, SKIN = (S.DYE[slot] for slot in ("a", "b", "d", "skin"))
STEEL, BRIGHT = S.metal(S.STEEL, 5, 0.46), S.metal(S.STEEL, 3, 0.7)
POLISHED, GILT = S.metal(S.STEEL, 5, 0.56, polish=1.4), S.metal(S.BRASS, 3, 0.56)
LINEN = S.cloth(S.LINEN, 1, 37, 0.56, joints=(17,))


def hide(seed=3, light=0.46):
    return S.leather(LEATHER, seed, light)


def hose(m):
    return trousers(m, S.cloth(HOSE, 1, 6, 0.42, joints=(6,)))


def studs(base, metal, every=4):
    """Rivets in rows, as they hold plates under cloth or hide."""
    return S.over(base, (lambda p, s: ((p[..., 1] / s.fine).astype(int) % every == 0) & ((flat_around(p, s) / s.fine + 40).astype(int) % every == 0), metal))


def closed(base, seam, stud, every=3):
    """Shut down the front."""
    return S.over(base, (S.ahead(-0.5, 0.5, 5, 23), seam), (S.every(S.ahead(-0.5, 0.5, 12, 23), every, axis="up"), stud))


# ---- padded

def padded(m):
    """Layers of old linen, stitched through and through."""
    hose(m)
    quilt = S.quilt(CLOTH, 3, 0.46)
    m.trunk(23.6, 11.8, closed(quilt, S.DARKHIDE[1], S.TANNED[5]), 0.42)
    m.skirt(12.2, 6.6, quilt, 0.46, 0.7, keep=slit)
    m.mirrored(lambda: m.arm(22.9, 13.8, quilt, 0.38, caps=(True, True)))
    m.trunk(24.4, 23.0, S.quilt(S.LINEN, 3, 0.46), 0.6, caps=(True, True))
    belt(m, LEATHER, S.IRON, 12.3, 1.0, 0.64, 1, 0)
    boots(m, S.DARKHIDE, 4.4, hide(3, 0.5), 5, straps=1)
    return hands(m, SKIN, 0)


def fine_padded(m):
    """The same idea, cut by a tailor: two colours, hide on the shoulders and points of brass."""
    hose(m)
    quilt, light = S.quilt(CLOTH, 3, 0.5), S.quilt(S.LINEN, 5, 0.52)
    hem = S.over(quilt, (S.band(6.0, 6.9), S.even(S.BRASS, 0.56)))
    m.trunk(23.6, 11.8, closed(quilt, S.DARKHIDE[1], S.BRASS[6]), 0.42)
    m.skirt(12.2, 6.0, hem, 0.46, 0.75, keep=slit)
    m.mirrored(lambda: m.arm(22.9, 13.8, light, 0.34, caps=(True, True)))
    m.mirrored(lambda: m.arm(23.0, 18.8, quilt, 0.56, caps=(True, True)))
    shoulders(m, S.over(hide(8, 0.44), (S.band(20.5, 21), S.BRASS[5])), 0.62, 20.5)
    belt(m, LEATHER, S.BRASS, 12.3, 1.2, 0.68, 2, 0)
    bracers(m, S.over(hide(4, 0.46), (S.every(S.band(13, 17.5), 3, 1, "up"), S.BRASS[4])), 16.6, 13.5, 0.46)
    greaves(m, hide(6), rim=S.BRASS[4])
    boots(m, LEATHER, 5.2, S.leather(S.DARKHIDE, 9, 0.5), 2, straps=2)
    return hands(m, SKIN, 0, hide(4, 0.5))


# ---- leather

def leather(m):
    """A coat of boiled hide with rivets, over a warm shirt."""
    hose(m)
    shirt(m, S.cloth(CLOTH, 1, 44, 0.48, joints=(17,)), puff=0.3)
    tunic(m, S.cloth(CLOTH, 1, 68, 0.44), 6.6, 0.28, 0.6)
    jack = closed(studs(hide(9, 0.44), S.IRON[6]), S.DARKHIDE[0], S.IRON[6])
    m.trunk(23.4, 12, jack, 0.48, caps=(True, True))
    m.skirt(12.3, 8.6, jack, 0.52, 0.55, keep=slit)
    belt(m, S.DARKHIDE, S.IRON, 12.2, 1.1, 0.72, 1, 1)
    pauldrons(m, hide(5, 0.42), 0.94, 2, rim=S.TANNED[4])
    bracers(m, S.over(hide(4, 0.46), (S.every(S.band(13, 17), 3, 1, "up"), S.DARKHIDE[1])), 16.6, 13.5, 0.44)
    greaves(m, hide(6), rim=S.TANNED[4])
    boots(m, S.DARKHIDE, 5.2, hide(3, 0.5), 5, straps=2)
    return hands(m, SKIN, 1, hide(4, 0.5))


def fine_leather(m):
    """Plates of steel riveted into cloth, with mail where the hide ends."""
    hose(m)
    shirt(m, S.cloth(CLOTH, 1, 44, 0.44, joints=(17,)), puff=0.2)
    mail(m, S.STEEL, 5, 6.2, 16.0)
    coat = closed(studs(S.cloth(CLOTH, 0.6, 5, 0.5), S.BRASS[6], 3), S.DARKHIDE[1], S.BRASS[5])
    m.trunk(23.3, 11.8, coat, 0.48, caps=(True, True))
    m.skirt(12.3, 7.6, S.over(coat, (S.band(7.5, 8.2), hide(3, 0.4))), 0.52, 0.6, keep=slit)
    belt(m, LEATHER, S.BRASS, 12.2, 1.2, 0.76, 2)
    pauldrons(m, hide(5, 0.46), 1.0, 3, rim=S.BRASS[5])
    bracers(m, S.over(hide(4, 0.48), (S.every(S.band(13, 18), 3, 1, "up"), S.BRASS[4])), 17.0, 13.5, 0.48)
    greaves(m, hide(6, 0.5), rim=S.BRASS[4])
    boots(m, LEATHER, 5.4, S.leather(S.HIDE, 9, 0.5), 2, straps=2)
    cape(m, S.over(S.cloth(CLOTH, 1, 5, 0.42), (S.band(6.4, 7.2), S.even(S.BRASS, 0.5))), 4.2, 6.5)
    hood(m, S.cloth(CLOTH, 1.1, 19, 0.42), up=False)
    return hands(m, SKIN, 1, hide(4, 0.5))


# ---- mail

def surcoat(m, low, trim, grow=0.46):
    main, dark = S.cloth(CLOTH, 1, 4, 0.5), S.cloth(CLOTH, 0.8, 4, 0.36)
    coat = S.over(main, (S.band(low - 0.1, low + 0.8), trim if trim is not None else dark), (S.band(22.8, 23.4), dark))
    m.trunk(23.3, 11.8, coat, grow)
    return m.skirt(12.2, low, coat, grow + 0.04, 0.75, keep=lambda k, s: s != FRONT or k < 1)


def rings(m):
    """A shirt of rings to the knee and a coat to keep the sun off it."""
    hose(m)
    mail(m, S.STEEL, 5, 5.8)
    surcoat(m, 7.6, None)
    belt(m, S.DARKHIDE, S.STEEL, 12.4, 1.1, 0.7, 1, 0)
    bracers(m, S.over(hide(3, 0.44), (S.every(S.band(13, 17), 3, 1, "up"), S.STEEL[4])), 16.4, 13.6, 0.44)
    greaves(m, hide(6), rim=S.TANNED[4])
    boots(m, S.DARKHIDE, 5.0, hide(3, 0.5), 5, straps=1)
    return hands(m, SKIN, 0, hide(4, 0.5))


def fine_rings(m):
    """Fine rings, plates where blows land most often, and a coat with a golden hem."""
    hose(m)
    mail(m, S.STEEL, 5, 5.0, light=0.42)
    surcoat(m, 6.0, S.even(S.BRASS, 0.58), 0.5)
    belt(m, LEATHER, S.BRASS, 12.4, 1.2, 0.76, 1, 0)
    pauldrons(m, POLISHED, 1.02, 2, rim=GILT)
    plates_at_the_elbow(m, POLISHED)
    bracers(m, S.over(POLISHED, (S.band(13.5, 14.1), GILT), (S.band(15.7, 16.4), GILT)), 16.4, 13.5, 0.48)
    greaves(m, POLISHED, rim=GILT)
    boots(m, S.DARKHIDE, 4, seed=5, metal=POLISHED)
    m.trunk(24, 22.5, S.mail(S.BRASS, 5, 0.42), 0.7, caps=(True, True))
    return hands(m, SKIN, 0, S.metal(S.STEEL, 6, 0.44))


# ---- plate

def harness(m, steel, rim, big):
    cuirass(m, steel, rim, 13.4, 0.7)
    tassets(m, steel, rim=rim)
    pauldrons(m, steel, big, 3, rim=rim)
    m.mirrored(lambda: m.arm(20.4, 17.8, steel, 0.44, caps=(True, True)))
    bracers(m, S.over(steel, (S.band(13.5, 14.1), rim), (S.band(15.9, 16.6), rim)), 16.6, 13.5, 0.52)
    m.mirrored(lambda: m.leg(10.6, 7.0, steel, 0.4, caps=(True, True)))
    greaves(m, steel, rim=rim)
    return boots(m, S.DARKHIDE, 4, seed=5, metal=steel)


def plate(m):
    """Steel from neck to toe, without a line too many."""
    hose(m)
    mail(m, S.STEEL, 5, 6.2)
    m.skirt(12.3, 6.8, S.cloth(CLOTH, 1, 4, 0.46), 0.42, 0.7, keep=slit)
    harness(m, STEEL, BRIGHT, 1.1)
    belt(m, LEATHER, S.STEEL, 12.4, 1.2, 0.86, 1)
    return hands(m, SKIN, 0, S.metal(S.STEEL, 6, 0.42))


def fine_plate(m):
    """Fluted, gilt and polished until it hurts to look at, with a cloak to the heels."""
    hose(m)
    mail(m, S.STEEL, 5, 5.6, light=0.42)
    m.skirt(12.3, 5.0, S.over(S.cloth(CLOTH, 1, 4, 0.5), (S.band(4.9, 5.8), GILT)), 0.46, 0.8, keep=slit)
    fluted = S.over(POLISHED, (lambda p, s: (abs(s.n[2]) > 0.5) & ((abs(p[..., 0]) / s.fine).astype(int) % 4 == 2) & (p[..., 1] > 15) & (p[..., 1] < 21.5) & (abs(p[..., 0]) < 3.5), lambda p, s: POLISHED(p, s) * 0.7))
    harness(m, POLISHED, GILT, 1.24)
    cuirass(m, fluted, GILT, 13.4, 0.76)
    belt(m, LEATHER, S.BRASS, 12.4, 1.3, 0.92, 0)
    cape(m, S.over(S.cloth(CLOTH, 1, 5, 0.48), (S.band(1.9, 3.2), GILT)), 4.9, 1.9, S.cloth(S.LINEN, 0.8, 4, 0.5))
    m.trunk(24, 22.6, S.mail(S.BRASS, 5, 0.42), 0.95, caps=(True, True))
    return hands(m, SKIN, 0, S.metal(S.STEEL, 6, 0.5))


# ---- on the head

def arming_cap(m):
    quilt = S.quilt(CLOTH, 4, 0.5)
    m.crown(33, {s: 30.2 for s in range(3)} | {s: 25.4 for s in range(3, 6)} | {6: 25.4, 7: 30.2}, quilt, 0.5)
    return m


def fine_arming_cap(m):
    arming_cap(m)
    hat(m, [(4.95, 4.95, 30.0, 31.25)], S.over(S.cloth(CLOTH, 0.8, 6, 0.5), (S.every(S.band(30.25, 30.75), 4), S.BRASS[6])))
    return hat(m, [(0.5, 4.7, 31.25, 33.3), (4.7, 0.5, 31.25, 33.3)], hide(5, 0.44))


def leather_cap(m):
    hat(m, [(4.6, 4.6, 30, 32.75), (3.5, 3.5, 32.75, 33.5)], hide(5, 0.44))
    hat(m, [(4.8, 4.8, 29.75, 30.75)], S.over(hide(6, 0.56), (S.every(S.band(30, 30.5), 4), S.IRON[6])))
    return m.mirrored(lambda: m.box((-4.85, 24.5, -1.5), (-4.5, 30, 1.5), hide(7, 0.42), "head", small=True))


def fine_leather_cap(m):
    leather_cap(m)
    hat(m, [(4.95, 4.95, 29.75, 30.75)], S.over(GILT, (S.every(S.band(30, 30.5), 4), S.BRASS[2])))
    hat(m, [(0.5, 4.85, 30.5, 33), (4.85, 0.5, 30.5, 33), (0.5, 3.7, 33, 33.75), (3.7, 0.5, 33, 33.75)], POLISHED)
    m.crown(30, {s: 24.4 for s in range(3, 6)}, hide(8, 0.42), 0.6, cap=False)
    return m


def nasal_helm(m):
    coif(m, S.mail(S.STEEL, 4, 0.36), mantle=False)
    return helmet(m, STEEL, rim=BRIGHT, tip=False)


def fine_nasal_helm(m):
    coif(m, S.mail(S.STEEL, 4, 0.42), mantle=False)
    helmet(m, POLISHED, rim=GILT, cheeks=True, tip=True)
    return m


def visored(m, steel, rim):
    coif(m, S.mail(S.STEEL, 5, 0.38))
    helmet(m, steel, nasal=False, rim=rim, cheeks=True)
    bill = S.over(steel, (lambda p, s: (abs(s.n[2]) < 0.5) & (abs(s.n[0]) < 0.5) & ((p[..., 0] / s.fine + 40).astype(int) % 3 == 0) & (abs(p[..., 0]) < 3) & (p[..., 2] > 5), S.SOOT[1]))
    m.box((-4, 31, 4.6), (4, 33.25, 6.25), bill, "head").box((-2.5, 31.25, 6.25), (2.5, 32.75, 7.25), bill, "head")
    return m.mirrored(lambda: m.box((-5.1, 30, -0.75), (-4.6, 31.5, 0.75), rim, "head", small=True))


def visored_helm(m):
    return visored(m, STEEL, BRIGHT)


def fine_visored_helm(m):
    visored(m, POLISHED, GILT)
    return plume(m, S.hair(CLOTH, 5, 0.56, 40), 3.25, 7, 1, (0, 33.75, -1))


ARMOUR = {"padded": (padded, MAN), "fine_padded": (fine_padded, MAN), "leather": (leather, MAN), "fine_leather": (fine_leather, MAN),
          "mail": (rings, MAN), "fine_mail": (fine_rings, MAN), "plate": (plate, BROAD), "fine_plate": (fine_plate, BROAD)}
HELMETS = {"padded": (arming_cap, ("crown",)), "fine_padded": (fine_arming_cap, ("crown",)), "leather": (leather_cap, ("crown",)), "fine_leather": (fine_leather_cap, ("crown",)),
           "mail": (nasal_helm, ("hair",)), "fine_mail": (fine_nasal_helm, ("hair",)), "plate": (visored_helm, ("crown", "hair")), "fine_plate": (fine_visored_helm, ("crown", "hair"))}


def enlist(w):
    """Hands all of it to the wardrobe `w`."""
    for name, (recipe, kind) in ARMOUR.items():
        w.outfit(f"gear_{name}", kind, "h" if kind is BROAD else "l", a="cloak", b="plain", d="leather")(recipe)
    for name, (recipe, covers) in HELMETS.items():
        w.headwear(f"gear_{name}", covers, BROAD, a="cloak", d="leather")(recipe)
