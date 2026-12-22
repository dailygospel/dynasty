"""Soldiers of the six peoples, each known from afar by colour and helmet, and three companions with a story."""
import numpy as np

import paint as P
from people import Person, beard, belt, body, boots, bracers, face, hair, head, hood, skirt
from townsfolk import (AUBURN, BLACK_HAIR, BLUE_EYES, BROWN_EYES, CREAM, GOLD, GREEN_EYES, GREY_EYES, NIGHT, WINE, cloak, coif, greaves, kettle_hat, long_hair,
                       mail_shirt, pauldrons, robe)

SEA = P.hexes("1b2a3a", "2a4058", "3d5a78", "54779a", "7a9cbb")
SUN = P.hexes("5a3a0e", "845818", "b27c26", "d9a23b", "efc66c")
GROVE = P.hexes("14281a", "1f3d27", "2f5a38", "427a4b", "659c69")
PURPLE = P.hexes("25163a", "392356", "523577", "6f4a97", "9371b8")
RUSTRED = P.hexes("42180a", "672611", "94391b", "c0552b", "dc7d4c")
JET = P.hexes("121214", "1e1f23", "2d2f35", "42454d", "646973")
BRONZE = P.hexes("33240f", "56401c", "82632e", "ad8a48", "d8b873")
WHITE = P.hexes("8f8b80", "aeaa9d", "cbc7ba", "e2dfd3", "f3f1e9")
UMBER = P.hexes("3a2218", "553325", "724834", "8f5f46", "a8785b")
WOAD_INK = np.array([52, 88, 128.0])

# colour, second colour, metal, fair and dark skin, hair by look
PEOPLES = {
    "ostrane": (P.MADDER, CREAM, P.STEEL, (P.SKIN, P.PALE), (P.BROWN_HAIR, P.BLOND_HAIR), (BLUE_EYES, GREEN_EYES)),
    "vaelmark": (SEA, P.WOLF, P.IRON, (P.PALE, P.PALE), (P.BLOND_HAIR, P.RED_HAIR), (BLUE_EYES, GREY_EYES)),
    "sarith": (SUN, WHITE, P.BRASS, (UMBER, P.TAN), (BLACK_HAIR, BLACK_HAIR), (BROWN_EYES, GREEN_EYES)),
    "druhmar": (GROVE, P.OCHRE, BRONZE, (P.SKIN, P.PALE), (P.RED_HAIR, AUBURN), (GREEN_EYES, BLUE_EYES)),
    "celestine": (PURPLE, WHITE, GOLD, (P.TAN, P.SKIN), (P.BROWN_HAIR, BLACK_HAIR), (BROWN_EYES, GREY_EYES)),
    "grael": (RUSTRED, JET, JET, (P.PALE, P.SKIN), (BLACK_HAIR, P.GREY_HAIR), (GREY_EYES, BLUE_EYES)),
}


# ---- pieces

def quilted(colours, seed, light=0.5):
    return P.over(P.cloth(colours, 0.22, 0.1, seed=seed, light=light), (lambda p, s, x: (s not in ("up", "down")) & (np.floor(p[..., 0] + p[..., 2] + 40) % 3 == 0), colours[1]))


def plaid(a, b, seed):
    return P.over(P.cloth(a, 0.28, 0.1, seed=seed, light=0.55), (lambda p, s, x: np.floor(p[..., 1]) % 4 == 0, b[2]),
                  (lambda p, s, x: np.floor(p[..., 0] + p[..., 2] + 40) % 4 == 0, b[1]))


def lamellar(colours, seed, light=0.55):
    """Small plates laced in rows."""
    plate = P.metal(colours, seed, light)
    return P.over(plate, (lambda p, s, x: (np.floor(p[..., 1]) + np.floor(p[..., 0] + p[..., 2] + 40)) % 2 == 0, colours[1]))


def coat(m, paint, length=6, grow=0.36):
    """Worn over the mail, open at the side."""
    m.add("chest", (-4, 17, -2), (8, 7, 4), paint, grow).add("waist", (-4, 16, -2), (8, 2, 4), paint, grow - 0.06).add("torso", (-4, 12, -2), (8, 5, 4), paint, grow)
    skirt(m, paint, length, grow + 0.04)


def plate_harness(m, plate, light=False):
    m.add("chest", (-4, 17, -2), (8, 7, 4), plate, 0.5).add("waist", (-4, 16, -2), (8, 2, 4), plate, 0.44)
    pauldrons(m, plate, not light)
    greaves(m, plate)
    m.both("forearm", (-8, 14, -2), (4, 3, 4), plate, 0.42)
    if not light:
        m.both("foot", (-4, 0, -2), (4, 2, 5), plate, 0.28)


def quiver(m, colours, fletch, seed):
    m.add("chest", (1, 14, -5), (3, 9, 2), P.leather(colours, seed, 0.55, stitch=True), 0.05, turn=(0, 0, -20), pivot=(2, 18, -4))
    m.add("chest", (1, 23, -5), (3, 3, 2), P.over(P.fur(fletch, seed + 1, 0.6), (lambda p, s, x: np.floor(p[..., 0] + 40) % 2 == 0, P.OAK[2])), -0.1, turn=(0, 0, -20), pivot=(2, 18, -4))
    m.add("chest", (-1, 15, 2), (1, 11, 1), P.leather(colours, seed + 2, 0.5), 0.36, turn=(0, 0, 36), pivot=(0, 20.5, 2.5))


def mane(m, look, hue, seed):
    """Under a helmet only so much is seen: a braid down a woman's back, a beard on a man."""
    if look == 1:
        m.add("chest", (-1, 15, -4), (2, 8, 2), P.hair(hue, seed), 0.02).add("chest", (-1, 14, -4), (2, 1, 2), P.leather(P.HIDE, seed), 0.08)


def dome(m, metal, high=1, grow=0.5):
    m.add("head", (-4, 30, -4), (8, 3, 8), metal, grow).add("head", (-3, 33, -3), (6, high, 6), metal, grow - 0.1)


def cheeks(m, metal, back=True):
    m.add("head", (-4, 24, 0), (1, 6, 3), metal, 0.36).add("head", (3, 24, 0), (1, 6, 3), metal, 0.36)
    if back:
        m.add("head", (-4, 25, -4), (8, 5, 2), metal, 0.44).add("head", (-5, 24, -6), (10, 1, 3), metal, 0.05)


# ---- six peoples

def helmet(m, people, tier, bow, seed):
    main, other, metal = PEOPLES[people][:3]
    iron = P.metal(metal, seed, 0.56)
    if people == "ostrane":
        if tier == 3 and not bow:
            # A great helm with a cross of brass and a wheat-gold plume.
            cross = P.over(P.metal(P.STEEL, seed, 0.6), (lambda p, s, x: (s == "north") & (np.floor(p[..., 1]) == 28), P.SOOT[0]),
                           (lambda p, s, x: (s == "north") & ((np.floor(p[..., 1]) == 29) | (np.abs(p[..., 0]) < 1)) & (np.floor(p[..., 1]) != 28), P.BRASS[3]),
                           (lambda p, s, x: (s == "north") & (p[..., 1] < 27) & (P.grain(p, 4) > 0.6) & (np.abs(p[..., 0]) > 1), P.SOOT[1]))
            m.add("head", (-4, 24, -4), (8, 9, 8), cross, 0.62).add("head", (-3, 33, -3), (6, 1, 6), P.metal(P.STEEL, seed, 0.6), 0.45)
            m.add("head", (-1, 34, -5), (2, 3, 7), P.fur(SUN, seed + 1, 0.65), 0.1, turn=(-14, 0, 0), pivot=(0, 34, 0))
        elif tier == 3:
            kettle_hat(m, P.STEEL, seed)
            m.add("head", (4, 31, -4), (1, 4, 4), P.fur(CREAM, seed + 1, 0.7), 0.0, turn=(-30, 0, -8), pivot=(4, 31, -2))
        else:
            hood(m, P.cloth(main, 0.35, seed=seed, light=0.55), up=True)
    elif people == "vaelmark":
        if tier == 1:
            m.add("head", (-4, 30, -4), (8, 3, 8), P.leather(P.DARKHIDE, seed, 0.55, stitch=True), 0.46).add("head", (-4, 30, -4), (8, 1, 8), P.fur(P.WOLF, seed + 1, 0.6), 0.6)
        elif bow:
            wolf = P.fur(P.WOLF, seed, 0.5)
            hood(m, wolf, up=True)
            if tier == 3:
                # The wolf still looks out from under its brow.
                m.add("head", (-3, 32, 3), (6, 2, 3), wolf, 0.3).add("head", (-2, 31, 6), (4, 2, 2), wolf, 0.0)
                for x in (-4, 2):
                    m.add("head", (x, 34, 0), (2, 2, 1), wolf, 0.1)
        else:
            dome(m, iron)
            ring = P.over(iron, (lambda p, s, x: (s == "north") & np.isin(np.floor(p[..., 0]), (-3, -2, 1, 2)) & (np.floor(p[..., 1]) == 28), P.SOOT[0]))
            m.add("head", (-4, 27, 4), (8, 3, 1), ring, 0.12).add("head", (-1, 25, 4), (2, 3, 1), iron, 0.16)
            coif(m, metal, seed + 1)
            if tier == 3:
                m.add("head", (-1, 33, -4), (2, 2, 8), P.metal(GOLD, seed + 2, 0.6), 0.1).add("head", (-1, 34, 3), (2, 2, 3), P.metal(GOLD, seed + 2, 0.66), 0.0)
                m.add("head", (-4, 30, -4), (8, 1, 8), P.metal(GOLD, seed + 3, 0.6), 0.62)
    elif people == "sarith":
        wrap = P.over(P.cloth(other if tier < 3 or not bow else main, 0.4, 0.05, False, seed, 0.62), (lambda p, s, x: np.floor(p[..., 1] * 1 + 0.4 * p[..., 0] + 40) % 3 == 0, (other if tier < 3 or not bow else main)[1]))
        if tier == 1 or bow:
            m.add("head", (-4, 30, -4), (8, 3, 8), wrap, 0.75).add("head", (-3, 33, -3), (6, 1, 6), wrap, 0.6).add("head", (-4, 23, -5), (8, 7, 2), wrap, 0.25)
            if bow:
                # A veil against the dust.
                m.add("head", (-4, 24, 3), (8, 3, 2), wrap, 0.12).add("head", (-1, 31, 4), (2, 2, 1), P.metal(P.BRASS, seed, 0.75), 0.4)
        else:
            m.add("head", (-4, 30, -4), (8, 2, 8), wrap, 0.7)
            m.add("head", (-3, 32, -3), (6, 2, 6), iron, 0.5).add("head", (-2, 34, -2), (4, 2, 4), iron, 0.3).add("head", (-1, 36, -1), (2, 3, 2), iron, -0.3)
            coif(m, P.STEEL, seed + 1)
            if tier == 3:
                # A mask of gilded brass that smiles a little.
                mask = P.over(P.metal(GOLD, seed + 2, 0.66), (lambda p, s, x: (s == "north") & np.isin(np.floor(p[..., 0]), (-3, -2, 1, 2)) & (np.floor(p[..., 1]) == 28), P.SOOT[0]),
                              (lambda p, s, x: (s == "north") & (np.isin(np.floor(p[..., 0]), (-1, 0)) & (np.floor(p[..., 1]) == 25) | np.isin(np.floor(p[..., 0]), (-2, 1)) & (np.floor(p[..., 1]) == 26)), GOLD[0]))
                m.add("head", (-4, 24, 3), (8, 6, 2), mask, 0.12).add("head", (-1, 36, -3), (2, 4, 2), P.fur(WHITE, seed + 3, 0.75), 0.1, turn=(-16, 0, 0), pivot=(0, 36, -2))
    elif people == "druhmar":
        band = P.metal(BRONZE, seed, 0.62)
        if bow:
            hood(m, P.over(P.cloth(main, 0.4, 0.15, seed=seed, light=0.5), (lambda p, s, x: P.noise(p, (1.5, 1.5, 1.5), seed) > 0.72, main[1])), up=True)
            if tier == 3:
                for x in (-3, 0, 2):
                    m.add("head", (x, 32, -4), (2, 2, 3), P.fur(GROVE, seed + x, 0.6), 0.2, turn=(20, 0, 8 * x))
        elif tier < 3:
            m.add("head", (-4, 30, -4), (8, 1, 8), band, 0.55 if tier == 2 else 0.42)
            if tier == 2:
                m.add("head", (-5, 30, -2), (1, 4, 3), P.fur(CREAM, seed, 0.7), 0.0, turn=(-20, 0, 14), pivot=(-5, 30, 0)).add("head", (4, 30, -2), (1, 4, 3), P.fur(CREAM, seed, 0.7), 0.0, turn=(-20, 0, -14), pivot=(5, 30, 0))
        else:
            dome(m, band)
            cheeks(m, band)
            horn = P.over(P.flat(P.BONE[3]), (lambda p, s, x: P.grain(p, seed) > 0.6, P.BONE[1]))
            for k in (-1, 1):
                m.add("head", (4 if k > 0 else -6, 32, -1), (2, 1, 2), horn, 0.1).add("head", (6 if k > 0 else -7, 32, -1), (1, 7, 1), horn, 0.12, turn=(0, 0, -16 * k), pivot=(6.5 * k, 32, 0))
                m.add("head", (7 if k > 0 else -9, 36, -1), (2, 1, 1), horn, 0.05).add("head", (6 if k > 0 else -7, 35, 0), (1, 1, 3), horn, 0.0)
    elif people == "celestine":
        helm = P.metal(P.STEEL if tier == 1 else GOLD if tier == 3 else BRONZE, seed, 0.6)
        if bow and tier == 2:
            m.add("head", (-4, 30, -4), (8, 2, 8), P.leather(P.HIDE, seed, 0.6), 0.44).add("head", (-4, 30, -4), (8, 1, 8), P.metal(BRONZE, seed, 0.6), 0.5)
            return
        dome(m, helm)
        cheeks(m, helm)
        m.add("head", (-4, 30, 4), (8, 1, 1), P.metal(GOLD, seed + 1, 0.6), 0.5)
        crest = P.fur(main, seed + 2, 0.62)
        if tier == 2:
            m.add("head", (-1, 34, -5), (2, 3, 9), crest, 0.0)
        elif tier == 3 and bow:
            m.add("head", (-1, 34, -5), (2, 2, 8), P.fur(WHITE, seed + 2, 0.7), 0.0)
        elif tier == 3:
            m.add("head", (-5, 34, -1), (10, 3, 2), crest, 0.1).add("head", (-6, 32, -1), (1, 3, 2), crest, 0.1).add("head", (5, 32, -1), (1, 3, 2), crest, 0.1)
    else:
        black = P.metal(JET, seed, 0.55)
        if tier == 1:
            m.add("head", (-4, 30, -4), (8, 3, 8), P.fur(P.FUR, seed, 0.5), 0.6).add("head", (-3, 33, -3), (6, 1, 6), P.leather(P.DARKHIDE, seed, 0.5), 0.4)
        elif bow:
            felt = P.cloth(P.SOOT if tier == 2 else JET, 0.2, 0.05, False, seed, 0.62)
            m.add("head", (-4, 31, -4), (8, 2, 8), felt, 0.5).add("head", (-7, 31, -6), (14, 1, 12), felt, 0.0).add("head", (-4, 31, -4), (8, 1, 8), P.leather(P.HIDE, seed, 0.6), 0.6)
            m.add("head", (3, 32, -5), (1, 5, 5), P.fur(main, seed + 1, 0.6), 0.0, turn=(-30, 0, -8), pivot=(4, 32, -2))
        else:
            # A sallet with a long tail; the best wear it closed.
            dome(m, black)
            m.add("head", (-4, 25, -4), (8, 5, 2), black, 0.44).add("head", (-4, 26, -6), (8, 1, 3), black, 0.3)
            m.add("head", (-4, 26, -2), (1, 4, 6), black, 0.42).add("head", (3, 26, -2), (1, 4, 6), black, 0.42)
            if tier == 3:
                visor = P.over(black, (lambda p, s, x: (s == "north") & (np.floor(p[..., 1]) == 28) & (np.abs(p[..., 0]) < 3), np.array([14, 10, 10.0])),
                               (lambda p, s, x: (s == "north") & (p[..., 1] < 27) & (np.floor(p[..., 0] + 40) % 2 == 0), JET[0]))
                m.add("head", (-4, 24, 3), (8, 6, 2), visor, 0.3).add("head", (-1, 25, 5), (2, 3, 1), black, 0.2)
                m.add("head", (-1, 34, -6), (2, 3, 8), P.fur(main, seed + 1, 0.65), 0.1, turn=(-18, 0, 0), pivot=(0, 34, 0))


def soldier(people, tier, bow, look):
    main, other, metal, skins, hues, eyes = PEOPLES[people]
    skin, hue, eye = skins[look], hues[look], eyes[look]
    seed = 400 + 40 * list(PEOPLES).index(people) + 10 * tier + 5 * bow + look
    m = Person()
    dye = P.cloth(main, 0.3, 0.1, seed=seed, light=0.58)
    second = P.cloth(other, 0.3, 0.1, seed=seed + 1, light=0.58)
    hose = P.cloth(P.SOOT if people in ("grael", "vaelmark") else P.WOOL, 0.3, seed=seed + 2, light=0.45)
    skin_arms = P.flesh(skin, seed, 0.6)
    leather = P.leather(P.HIDE, seed + 3, 0.55, stitch=True)
    noble = P.metal({"celestine": GOLD, "druhmar": BRONZE, "sarith": P.BRASS, "grael": JET}.get(people, P.STEEL), seed + 4, 0.58)
    trimmed = P.over(dye, (lambda p, s, x: p[..., 1] < 7.01, GOLD[2] if tier == 3 else other[3]))

    if tier == 1 or bow and tier == 2:
        # Whatever they brought from home, and the colours they were handed.
        coat_paint = {"vaelmark": P.over(second, (lambda p, s, x: np.floor(p[..., 1]) % 6 == 0, main[2])), "sarith": quilted(other, seed, 0.62), "druhmar": plaid(main, other, seed),
                      "celestine": quilted(WHITE if tier == 1 else main, seed, 0.56), "grael": quilted(P.SOOT, seed, 0.62), "ostrane": dye}[people]
        sleeves = skin_arms if people == "druhmar" and tier == 1 else coat_paint
        body(m, coat_paint, coat_paint, sleeves, P.leather(P.HIDE, seed, 0.5) if bow else sleeves, skin, hose, hose, 0.24, 0.2)
        skirt(m, coat_paint, 6 if people in ("sarith", "celestine") else 5, 0.4)
        if people == "druhmar":
            m.add("chest", (-1, 14, 2), (3, 12, 1), dye, 0.2, turn=(0, 0, 36), pivot=(0, 20.5, 2.5)).add("chest", (-5, 21, -3), (10, 3, 6), P.fur(P.FUR, seed, 0.5), 0.1)
        elif people == "vaelmark":
            m.add("chest", (-5, 21, -3), (10, 3, 6), P.fur(P.WOLF, seed, 0.55), 0.18)
        elif not bow:
            # A sash in the crown's colour.
            m.add("chest", (-1, 15, 2), (2, 11, 1), dye, 0.1, turn=(0, 0, 38), pivot=(0, 20.5, 2.5)).add("chest", (-1, 15, -3), (2, 11, 1), dye, 0.1, turn=(0, 0, -38), pivot=(0, 20.5, -2.5))
        if people == "grael":
            m.add("arm_l", (4, 20, -3), (5, 3, 6), P.metal(P.RUST, seed, 0.5, rust=0.2), 0.15).add("chest", (-3, 18, 2), (6, 5, 1), P.metal(P.IRON, seed, 0.5, rust=0.15), 0.2)
        if people == "celestine":
            m.add("chest", (-4, 17, -2), (8, 6, 4), leather, 0.36)
    elif tier == 2:
        if people == "celestine":
            # Bands of steel over a purple tunic.
            band = P.over(P.metal(P.STEEL, seed, 0.6), (lambda p, s, x: (s not in ("up", "down")) & (np.floor(p[..., 1]) % 2 == 0), P.STEEL[1]))
            body(m, dye, dye, dye, skin_arms, skin, skin_arms if look else hose, hose, 0.2, 0.2)
            m.add("chest", (-4, 17, -2), (8, 7, 4), band, 0.44).add("torso", (-4, 13, -2), (8, 4, 4), band, 0.4).add("waist", (-4, 16, -2), (8, 2, 4), band, 0.36)
            m.both("arm", (-9, 20, -3), (5, 3, 6), band, 0.12)
            skirt(m, P.over(leather, (lambda p, s, x: np.floor(p[..., 0] + p[..., 2] + 40) % 2 == 0, main[2])), 6, 0.45)
            greaves(m, P.metal(BRONZE, seed, 0.6))
        elif people == "druhmar":
            body(m, dye, plaid(main, other, seed), skin_arms, skin_arms, skin, plaid(P.OCHRE, main, seed), hose, 0.18, 0.06)
            m.add("chest", (-4, 17, -2), (8, 7, 4), P.over(leather, (lambda p, s, x: (np.floor(p[..., 1]) % 3 == 0) & (np.floor(p[..., 0] + 40) % 3 == 0), BRONZE[4])), 0.38)
            skirt(m, plaid(main, other, seed + 1), 6, 0.42)
            m.add("arm_l", (4, 20, -3), (5, 3, 6), P.fur(P.FUR, seed, 0.5), 0.2).add("chest", (-5, 17, -4), (7, 7, 1), P.fur(P.FUR, seed + 1, 0.5), 0.15)
        else:
            mail_shirt(m, {"grael": JET, "sarith": P.STEEL, "vaelmark": P.IRON}.get(people, P.STEEL), seed, skin)
            coat(m, {"sarith": lamellar(P.BRASS, seed), "vaelmark": P.over(dye, (lambda p, s, x: (np.floor(p[..., 1]) == 7), GOLD[2])), "grael": P.over(dye, (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 1), JET[2]))}[people], 6, 0.38)
            pauldrons(m, noble if people != "vaelmark" else P.fur(P.WOLF, seed, 0.5), people == "vaelmark")
            if people == "grael":
                m.add("chest", (-4, 17, 1), (8, 6, 2), noble, 0.42)
                greaves(m, noble)
    elif bow:
        light = P.metal(metal, seed, 0.6)
        mail_shirt(m, metal if people != "sarith" else P.STEEL, seed, skin)
        coat(m, {"druhmar": P.over(dye, (lambda p, s, x: P.noise(p, (1.5, 1.5, 1.5), seed) > 0.7, main[1])), "sarith": P.over(dye, (lambda p, s, x: P.grain(p, seed) > 0.93, GOLD[4]))}.get(people, trimmed), 7, 0.38)
        cloak(m, P.cloth(main if people not in ("vaelmark", "grael") else other, 0.4, 0.1, seed=seed + 5, light=0.5), None, people != "celestine")
        m.add("arm_l", (4, 20, -3), (5, 3, 6), light, 0.15)
    else:
        # The few whom a crown trusts with its life.
        mail_shirt(m, metal if people != "ostrane" else P.STEEL, seed, skin)
        coat(m, {"sarith": lamellar(GOLD, seed, 0.6), "vaelmark": lamellar(P.IRON, seed, 0.62), "druhmar": plaid(main, other, seed)}.get(people, trimmed), 7, 0.42)
        plate_harness(m, noble)
        if people == "ostrane":
            # Madder and cream over the plate, and the wheat ear on the heart.
            parted = P.over(P.cloth(P.MADDER, 0.25, 0.1, seed=seed, light=0.62), (lambda p, s, x: (p[..., 0] > 0) == (s != "south"), P.cloth(CREAM, 0.25, 0.1, seed=seed, light=0.62)),
                            (lambda p, s, x: (s == "north") & (np.abs(p[..., 0]) < 2.6 - np.abs(np.floor(p[..., 1]) - 20) * 0.5) & ((np.floor(p[..., 0]) + np.floor(p[..., 1])) % 2 == 0), GOLD[3]))
            m.add("chest", (-3, 17, -2), (6, 6, 4), parted, 0.62).add("torso", (-3, 13, -2), (6, 5, 4), parted, 0.56)
        elif people != "celestine":
            # The crown's colour down the breast.
            badge = P.over(P.cloth(main if people != "sarith" else WHITE, 0.3, 0.06, seed=seed, light=0.62), (lambda p, s, x: np.abs(p[..., 0]) > 1.01, GOLD[2]))
            m.add("chest", (-2, 17, 2), (4, 6, 1), badge, 0.25).add("torso", (-2, 13, 2), (4, 5, 1), badge, 0.2)
        if people == "celestine":
            # A cuirass shaped like a stronger man.
            muscle = P.over(noble, (lambda p, s, x: (s == "north") & ((np.abs(p[..., 0]) < 0.6) | (np.floor(p[..., 1]) == 20)), GOLD[1]))
            m.add("chest", (-4, 17, -2), (8, 7, 4), muscle, 0.6).add("torso", (-4, 13, -2), (8, 4, 4), muscle, 0.55)
        collar = {"vaelmark": P.fur(P.WOLF, seed, 0.6), "druhmar": P.fur(P.FUR, seed, 0.55), "grael": P.fur(BLACK_HAIR, seed, 0.6)}.get(people)
        cloak(m, P.cloth(main if people != "sarith" else WHITE, 0.4, 0.06, seed=seed + 6, light=0.6), collar)
    if bow:
        quiver(m, P.HIDE if tier == 2 else P.DARKHIDE, other if people != "grael" else main, seed)
        bracers(m, P.HIDE, seed, 0.35)
    belt(m, P.DARKHIDE, GOLD if tier == 3 else P.BRASS if tier == 2 else P.IRON, 12, 0.6, True, seed)
    boots(m, P.DARKHIDE if people != "sarith" else P.HIDE, 2 if tier > 1 and not bow else 3, P.fur(P.WOLF, seed, 0.5) if people == "vaelmark" else None, seed)
    whiskers = hue if look == 0 and people in ("vaelmark", "druhmar", "sarith", "grael") else None
    look_paint = face(skin, eye, hue, seed, beard=whiskers, tired=False, woman=look == 1, scar=tier == 3 and look == 0)
    if people == "druhmar":
        # Woad, in stripes down one cheek.
        look_paint = P.over(look_paint, (lambda p, s, x: (s == "north") & np.isin(np.floor(p[..., 0]), (-4, -2)) & (p[..., 1] < 28) & (p[..., 1] > 24), WOAD_INK),
                            (lambda p, s, x: (s == "north") & (np.floor(p[..., 0]) == -3) & (np.floor(p[..., 1]) == 30), WOAD_INK))
    closed = tier == 3 and not bow and people in ("ostrane", "sarith", "grael")
    head(m, look_paint, skin, seed, ears=False, nose=1 if look or closed else 2)
    bare = people == "druhmar" and tier < 3 and not bow
    if bare and look:
        long_hair(m, hue, seed, braid=True)
    elif bare or tier == 1 or people == "celestine" and bow or people == "grael" and bow:
        hair(m, hue, seed, back=8 if bare else 6)
    if look:
        mane(m, look, hue, seed + 7)
    elif whiskers is not None and not (people in ("sarith", "grael") and tier == 3):
        beard(m, hue, seed + 8, 3 if people in ("vaelmark", "druhmar") else 1)
    helmet(m, people, tier, bow, seed + 9)
    return m


# ---- companions

def brannoc(look):
    """A very large man with shavings in his beard."""
    m = Person()
    skin, hue = P.SKIN, P.RED_HAIR
    wool = plaid(GROVE, P.OCHRE, 700)
    arms = P.over(P.flesh(skin, 701, 0.6), (lambda p, s, x: (np.floor(p[..., 1]) % 3 == 0) & (p[..., 1] > 18), WOAD_INK))
    body(m, wool, wool, arms, arms, skin, P.cloth(P.WOOL, 0.3, seed=702, light=0.45), P.cloth(P.LINEN, 0.3, 0.2, seed=703, light=0.4), 0.38, 0.32)
    m.add("torso", (-4, 12, 1), (8, 5, 2), wool, 0.45)
    apron = P.over(P.leather(P.HIDE, 704, 0.55, stitch=True), (lambda p, s, x: P.grain(p, 705) > 0.94, P.ASH[4]))
    m.add("chest", (-3, 16, 2), (6, 7, 1), apron, 0.22).add("torso", (-4, 11, 3), (8, 6, 1), apron, 0.2)
    skirt(m, wool, 6, 0.5)
    m.both("leg", (-4, 6, 2), (4, 6, 1), apron, 0.35)
    bear = P.fur(P.FUR, 706, 0.52)
    m.add("chest", (-6, 20, -4), (12, 4, 7), bear, 0.15).add("chest", (-5, 14, -4), (10, 7, 1), bear, 0.35)
    m.both("arm", (-9, 21, -3), (5, 3, 6), bear, 0.2)
    m.both("arm", (-8, 18, -2), (4, 1, 4), P.metal(BRONZE, 707, 0.65), 0.45)
    belt(m, P.DARKHIDE, BRONZE, 12, 0.72, True, 708)
    # A knife, a roll of chisels, and an otter.
    m.add("hips", (4, 8, -1), (1, 4, 2), P.wood(P.OAK), 0.15).add("hips", (-5, 8, 1), (1, 2, 1), P.wood(P.ASH, 1, 709, 0.7), 0.1).add("hips", (-3, 9, 3), (2, 3, 1), P.wood(P.YEW, 1, 710, 0.7), 0.0)
    bracers(m, P.HIDE, 711, 0.42)
    boots(m, P.DARKHIDE, 4, bear, 712)
    head(m, face(skin, GREEN_EYES, hue, 713, beard=hue, tired=False), skin, 713)
    hair(m, hue, 714, back=8, sides=6)
    beard(m, hue, 715, 4, 3)
    braid = P.hair(hue, 716)
    for x in (-5, 4):
        m.add("head", (x, 20, 1), (1, 6, 2), braid, 0.12).add("head", (x, 20, 1), (1, 1, 2), P.metal(BRONZE, 717, 0.7), 0.2)
    return m


def esmeray(look):
    """Gold thread, travel dust, and a map case where another would carry a second quiver."""
    m = Person()
    skin, hue = UMBER, BLACK_HAIR
    silk = P.over(P.cloth(SUN, 0.4, 0.06, seed=720, light=0.62), (lambda p, s, x: (np.floor(p[..., 0] + p[..., 2] + 40) % 4 == 1) & (np.floor(p[..., 1]) % 4 == 2), CREAM[4]))
    blue = P.cloth(NIGHT, 0.35, 0.05, seed=721, light=0.7)
    linen = P.cloth(CREAM, 0.3, seed=722, light=0.62)
    body(m, silk, silk, linen, P.leather(P.HIDE, 723, 0.58, stitch=True), skin, linen, linen, 0.12, 0.14)
    m.add("chest", (-4, 17, -2), (3, 7, 4), blue, 0.3).add("chest", (1, 17, -2), (3, 7, 4), blue, 0.3).add("torso", (-4, 12, -2), (8, 5, 4), blue, 0.26)
    m.both("leg", (-4, 4, -2), (4, 8, 4), P.over(blue, (lambda p, s, x: (p[..., 1] < 5) | (s == "north") & (np.floor(p[..., 0]) == -1), GOLD[3])), 0.42)
    m.add("hips", (-4, 11, -2), (8, 2, 4), blue, 0.46)
    belt(m, P.HIDE, GOLD, 12, 0.5, True, 724)
    m.add("torso", (-4, 13, -2), (8, 1, 4), P.cloth(P.MADDER, 0.2, 0.05, False, 725, 0.65), 0.56)
    quiver(m, P.HIDE, CREAM, 726)
    case = P.over(P.leather(P.DARKHIDE, 727, 0.62), (lambda p, s, x: np.isin(np.floor(p[..., 1]), (13, 21)), GOLD[3]))
    m.add("chest", (-5, 12, -5), (2, 11, 2), case, 0.2, turn=(0, 0, 24), pivot=(-3, 18, -4))
    m.add("chest", (2, 19, 2), (2, 2, 1), P.over(P.metal(GOLD, 728, 0.75), (lambda p, s, x: (s == "north") & (np.floor(p[..., 0]) == 2) & (np.floor(p[..., 1]) == 20), P.MADDER[4])), 0.25)
    boots(m, P.HIDE, 4, P.leather(P.DARKHIDE, 729, 0.5), 730)
    head(m, face(skin, np.array([150, 104, 40.0]), hue, 731, tired=False, woman=True), skin, 731, nose=1)
    long_hair(m, hue, 732, braid=True)
    scarf = P.over(P.cloth(SUN, 0.35, 0.05, seed=733, light=0.65), (lambda p, s, x: np.floor(p[..., 1]) % 3 == 0, SUN[2]))
    m.add("head", (-4, 31, -4), (8, 2, 7), scarf, 0.5).add("head", (-4, 25, -5), (8, 7, 1), scarf, 0.4).add("chest", (-5, 21, -3), (10, 3, 6), scarf, 0.22).add("chest", (-3, 14, -4), (3, 8, 1), scarf, 0.3)
    m.add("head", (-1, 31, 4), (2, 1, 1), P.metal(GOLD, 734, 0.8), 0.2)
    for x in (-5, 4):
        m.add("head", (x, 25, 0), (1, 2, 1), P.metal(GOLD, 735, 0.8), 0.0)
    return m


def evander(look):
    """Vestments with the gold picked out of them, and a bandage always within reach."""
    m = Person()
    skin, hue = P.TAN, P.BROWN_HAIR
    # Where the order's trim was, the cloth is a little less faded.
    habit = P.over(P.cloth(WHITE, 0.38, 0.12, seed=740, light=0.52), (lambda p, s, x: (s == "north") & (np.floor(p[..., 0] + 40) % 8 == 7), WHITE[1]))
    under = P.cloth(PURPLE, 0.35, 0.1, seed=741, light=0.55)
    body(m, habit, habit, habit, P.cloth(P.LINEN, 0.3, seed=742, light=0.62), skin, under, under, 0.24, 0.24)
    robe(m, habit, 0.5, 3, 0.1)
    m.both("leg", (-3, 4, 2), (3, 8, 1), under, 0.5)
    m.add("chest", (-5, 21, -3), (10, 3, 6), under, 0.2).add("chest", (-4, 23, -4), (8, 2, 3), under, 0.3)
    m.add("chest", (-1, 13, 2), (2, 11, 1), under, 0.3)
    plate = P.metal(P.STEEL, 743, 0.55)
    m.add("arm_l", (4, 20, -3), (5, 3, 6), plate, 0.18).add("arm_l", (4, 18, -2), (4, 2, 4), plate, 0.42)
    for i in range(2):
        m.both("forearm", (-8, 14 + 2 * i, -2), (4, 1, 4), P.cloth(P.LINEN, 0.2, 0.2, False, 744 + i, 0.72), 0.32)
    belt(m, P.HIDE, P.BRASS, 12, 0.56, True, 746)
    satchel = P.over(P.leather(P.HIDE, 747, 0.6, stitch=True), (lambda p, s, x: (s in ("east", "west")) & (np.abs(p[..., 2]) < 1.1) & (p[..., 1] > 8) & (p[..., 1] < 11), P.MADDER[3]))
    m.add("hips", (4, 7, -2), (2, 5, 4), satchel, 0.2).add("chest", (-1, 13, -3), (1, 13, 1), P.leather(P.HIDE, 748, 0.5), 0.35, turn=(0, 0, -36), pivot=(0, 20.5, -2.5))
    for i, c in enumerate((P.MOSS, P.MADDER, P.WOAD)):
        m.add("hips", (-3 + 2 * i, 9, 3), (1, 2, 1), P.flat(c[4]), 0.05)
    boots(m, P.HIDE, 3, seed=749)
    head(m, face(skin, GREY_EYES, hue, 750, beard=hue), skin, 750)
    hair(m, hue, 751, back=5, sides=4)
    beard(m, hue, 752, 1)
    m.add("head", (-4, 28, -4), (8, 2, 2), P.hair(P.GREY_HAIR, 753, 0.6), 0.4)
    return m


# role: (maker, looks)
ROLES = {"brannoc": (brannoc, 1), "esmeray": (esmeray, 1), "evander": (evander, 1)}
for _people, _names in {
    "ostrane": (None, None, "ostrane_knight", "ostrane_bowman", "ostrane_longbowman"),
    "vaelmark": ("vaelmark_bondi", "vaelmark_huscarl", "vaelmark_oathsworn", "vaelmark_hunter", "vaelmark_wolfbow"),
    "sarith": ("sarith_guardsman", "sarith_ghulam", "sarith_immortal", "sarith_archer", "sarith_sunbow"),
    "druhmar": ("druhmar_clansman", "druhmar_warrior", "druhmar_grovewarden", "druhmar_forester", "druhmar_greenbow"),
    "celestine": ("celestine_auxiliary", "celestine_legionary", "celestine_praetorian", "celestine_sagittary", "celestine_starbow"),
    "grael": ("grael_marcher", "grael_reaver", "grael_blackguard", "grael_jaeger", "grael_marksman"),
}.items():
    for _i, _name in enumerate(_names):
        if _name:
            ROLES[_name] = (lambda look, a=_people, t=(1, 2, 3, 2, 3)[_i], b=_i > 2: soldier(a, t, b, look), 2)
