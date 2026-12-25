"""Those whom only one story has: the last Chancellor and the last emperor. Recipes as in townsfolk.py."""
import numpy as np

import stuff as S
from figure import BACK, BACK_L, BACK_R, FRONT, FRONT_L, FRONT_R, LEFT, RIGHT
from people import BROAD, LEAN, Body, belt, boots, bracers, cape, cuirass, face, greaves, hands, hat, long_hair, pauldrons, ragged, shoulders, tassets
from townsfolk import WOMAN, chain, collar, dead_face, robe, shining, stole, veins

LEY = (120, 236, 255)
NIGHTSKIN = S.ramp("10121f", "252a45", "47507a", "7682ab", "b4bfdc")


def vesper(look, detail=1):
    """Ismere Vesper, last Chancellor of the Imperium: a hundred and thirty-three, upright, and in very good boots."""
    m = Body(detail, **dict(WOMAN, shoulders=0.94))
    gold = S.metal(S.BRASS, 5, 0.56)
    slate = S.cloth(S.SLATE, 1.1, 500, 0.42, joints=(17,))
    # A long coat of office, open in front over a grey dress.
    robe(m, S.cloth(S.GREY, 1.0, 501, 0.6, joints=(17,)), S.over(S.cloth(S.SLATE, 0.5, 3, 0.4), (S.every(S.band(0, 3), 2), gold)), wide=0.9, low=1.4, band=1.0)
    m.trunk(23.5, 11.8, S.over(slate, (S.ahead(-0.9, 0.9, 5, 24), S.cloth(S.GREY, 1.0, 501, 0.6)), (S.ahead(-1.5, 1.5, 5, 24), gold)), 0.62)
    m.skirt(12.4, 2.8, S.over(slate, (S.band(2.7, 3.7), gold)), 0.7, 0.95, keep=lambda k, s: s != FRONT, inside=S.cloth(S.WINE, 0.8, 4, 0.36))
    m.mirrored(lambda: m.arm(22.9, 13.4, S.over(slate, (S.band(13.3, 14.6), S.cloth(S.WINE, 0.6, 3, 0.46)), (S.band(14.6, 15.1), gold)), 0.56, caps=(False, True)))
    shoulders(m, S.over(S.cloth(S.WINE, 0.9, 502, 0.42), (S.band(20.2, 21.0), gold)), 0.86, 20.2)
    collar(m, S.over(slate, (S.band(23.9, 25), gold)), 1.0, 22.3)
    chain(m, gold, 1.05, 17.4, 3.2)
    # The seal of the Chancellery; the shard behind it is what keeps her.
    m.box((-1.25, 15.2, m.front(1.0)), (1.25, 17.7, m.front(1.5)), S.over(gold, (S.ahead(-0.6, 0.6, 15.8, 17.1), shining(LEY))), "chest")
    belt(m, S.DARKHIDE, S.BRASS, 12.4, 0.9, 0.86, 0, tail=False)
    pages = S.over(S.even(S.BONE, 0.72), (S.every(S.band(0, 40), 2, 1, "up"), S.BONE[3]))
    m.box((4.9, 7.0, -1.8), (6.3, 11.4, 1.8), S.over(S.leather(S.WINE, 4, 0.4), (lambda p, s: abs(s.n[1]) > 0.7, pages)), [("hips", 0.6), ("leg_l", 0.4)])
    boots(m, S.HIDE, 5.8, S.leather(S.DARKHIDE, 3, 0.5), 5, straps=2, metal=None)
    hands(m, S.PALE, 5, S.leather(S.DARKHIDE, 4, 0.44))
    face(m, S.PALE, (120, 226, 240), S.WHITE_HAIR, 503, old=2, woman=True, brows="arched", nose=2, mouth=0)
    long_hair(m, S.WHITE_HAIR, 504, tied=True, fringe=False, curtains=False)
    # Pinned up behind, with a pen in it.
    m.box((-2, 28.6, -6.8), (2, 32.4, -4.2), S.hair(S.WHITE_HAIR, 505, 0.5), "head")
    m.box((-4.6, 30.4, -5.9), (4.2, 30.9, -5.4), S.over(gold, (lambda p, s: p[..., 0] > 2.6, S.BONE[4])), "head", (0, 0, 24), (0, 30.6, -5.6), small=True)
    return m


def caldren(look, detail=1):
    """The last emperor. He has sat where all wells meet for a hundred and four years, and there is very little of him left that is not water."""
    m = Body(detail, **dict(BROAD, shoulders=1.18, chest=1.1, arms=1.12))
    skin = S.over(S.flesh(NIGHTSKIN, 510, 0.42), (veins(511, 0.17), shining(LEY)))
    bare_gold = S.metal(S.BRASS, 5, 0.5, rust=0.12, dents=1.2)
    white = S.over(S.cloth(S.LINEN, 1.3, 512, 0.52, joints=(17,)), (S.blots(0.2, 1.6, 7), S.cloth(S.SHROUD, 0.9, 4, 0.5)))
    m.mirrored(lambda: m.arm(22.9, 12.9, skin, 0.0))
    m.mirrored(lambda: m.leg(12.2, 1.5, skin, 0.0))
    heart = lambda p, s: (s.n[2] > 0.3) & (np.abs(p[..., 0]) * 0.8 + np.abs(p[..., 1] - 18.6) < 2.0)  # noqa: E731
    ring = lambda p, s: (s.n[2] > 0.3) & (np.abs(np.abs(p[..., 0]) * 0.8 + np.abs(p[..., 1] - 18.6) - 2.8) < 0.55)  # noqa: E731
    cuirass(m, S.over(S.metal(S.STEEL, 9, 0.5, dents=1.2), (veins(513, 0.1), shining(LEY)), (ring, bare_gold), (heart, shining((225, 252, 255)))), bare_gold, 13.0, ridge=0)
    purple = S.over(S.cloth(S.PLUM, 1.2, 514, 0.36), (S.band(2.2, 3.6), bare_gold))
    m.skirt(12.6, 2.2, white, 0.6, 0.8)
    ragged(m, white, 2.6, 1.0, 6, 2.0)
    m.skirt(12.8, 4.6, S.over(purple, (S.band(4.5, 5.8), bare_gold)), 0.95, 0.9, keep=lambda k, s: s != FRONT, inside=S.cloth(S.WINE, 0.8, 4, 0.3))
    tassets(m, S.metal(S.STEEL, 9, 0.44), rim=bare_gold)
    belt(m, S.DARKHIDE, S.BRASS, 12.2, 1.6, 1.0, 0)
    pauldrons(m, S.over(S.metal(S.STEEL, 9, 0.5), (veins(515, 0.1), shining(LEY))), 1.35, 4, rim=bare_gold)
    bracers(m, S.over(bare_gold, (S.band(14.8, 15.4), shining(LEY))), 16.8, 13.4, 0.55)
    greaves(m, S.metal(S.STEEL, 9, 0.46), rim=bare_gold)
    boots(m, S.DARKHIDE, 4, seed=2, metal=S.metal(S.STEEL, 9, 0.46))
    hands(m, NIGHTSKIN, 3, S.over(S.flesh(NIGHTSKIN, 516, 0.42), (veins(517, 0.26), shining(LEY))))
    cape(m, S.over(S.torn(purple, 1.8, 1.8, 6), (S.band(1.8, 3.0), bare_gold), (veins(518, 0.05), shining((90, 170, 220)))), 6.6, 0.6, S.cloth(S.WINE, 0.8, 4, 0.2))
    shoulders(m, S.over(S.fur(S.WHITE_HAIR, 5, 0.6), (S.blots(0.07, 0.6, 9), S.SOOT[1])), 1.0, 20.8)
    collar(m, bare_gold, 1.1, 23.2)
    dead_face(m, NIGHTSKIN, 519, light=(240, 255, 255), cracks=LEY, hollow=(8, 14, 30))
    long_hair(m, S.WHITE_HAIR, 520, 17.0, fringe=False)
    # Where the crown sat it has left a ring of light, and twelve splinters go round it.
    m.crown(31.6, {k: 30.4 for k in range(8)}, shining((190, 246, 255)), 0.62, cap=False)
    for i in range(12):
        a = i * np.pi / 6
        x, z, up = 6.6 * np.sin(a), 6.6 * np.cos(a), 0.7 if i % 3 == 0 else 0.0
        m.box((x - 0.5, 32.6, z - 0.5), (x + 0.5, 35.0 + up, z + 0.5), S.over(shining(LEY), (S.band(34.2 + up, 40), shining((235, 252, 255)))), "head", (0, float(np.degrees(a)), 0), (x, 33.6, z), small=True)
    return m


ROLES = {"vesper": (vesper, 1), "caldren": (caldren, 1)}
