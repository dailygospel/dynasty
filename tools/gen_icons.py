#!/usr/bin/env python3
"""Draws DYNASTY's emblems: engraved gold for deeds and skills, enamel for spells, painted goods for the market.

Every emblem is a silhouette cut large, lit from the top left like a struck coin, and brought down to Minecraft's sixteen pixels.

    python3 tools/gen_icons.py [contact-sheet.png]
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

sys.path.insert(0, str(Path(__file__).parent / "art"))
import heraldry as H  # noqa: E402
import stuff as ST  # noqa: E402

ROOT = Path(__file__).resolve().parents[1] / "dynasty-mod/src/main/resources/assets/dynasty/textures"
S = 256
SIZES = (16, 12)    # an emblem is shown at one of these, never in between: see Skin.emblem
SHADES = 7

GOLD = ((70, 44, 16), (178, 128, 52), (250, 224, 150))
STEEL = ((38, 40, 46), (128, 132, 140), (232, 236, 240))
WAX = ((60, 8, 10), (164, 34, 30), (236, 110, 84))
FIRE = ((96, 18, 4), (240, 110, 24), (255, 232, 140))
ICE = ((20, 52, 104), (96, 176, 232), (236, 252, 255))
LIGHT = ((120, 78, 16), (248, 204, 92), (255, 252, 226))
LEY = ((14, 44, 92), (56, 140, 214), (196, 240, 255))
WOOD = ((44, 26, 14), (126, 82, 46), (196, 146, 92))
LEAF = ((20, 44, 18), (74, 124, 52), (170, 206, 110))
BREAD = ((92, 56, 14), (214, 160, 62), (252, 226, 150))
CHEESE = ((130, 84, 12), (238, 188, 66), (255, 238, 158))
WHITE = ((110, 108, 112), (214, 212, 208), (255, 255, 252))
WINE = ((44, 6, 22), (126, 24, 58), (214, 96, 124))
CLOTH = ((22, 34, 74), (66, 92, 164), (158, 184, 232))
HIDE = ((60, 32, 14), (150, 92, 48), (216, 160, 104))
SPICE = ((92, 28, 6), (206, 84, 26), (252, 176, 78))
ASH = ((30, 28, 28), (104, 98, 94), (184, 178, 170))


class Plate:
    """A silhouette under the graver."""

    def __init__(self):
        self.im = Image.new("L", (S, S))
        self.d = ImageDraw.Draw(self.im)

    def poly(self, *points, fill=255):
        self.d.polygon([(x * S / 32, y * S / 32) for x, y in points], fill=fill)
        return self

    def oval(self, x, y, rx, ry=None, fill=255):
        ry = rx if ry is None else ry
        k = S / 32
        self.d.ellipse([(x - rx) * k, (y - ry) * k, (x + rx) * k, (y + ry) * k], fill=fill)
        return self

    def box(self, x0, y0, x1, y1, r=0, fill=255):
        k = S / 32
        self.d.rounded_rectangle([x0 * k, y0 * k, x1 * k, y1 * k], r * k, fill=fill)
        return self

    def line(self, width, *points, fill=255):
        k = S / 32
        p = [(x * k, y * k) for x, y in points]
        self.d.line(p, fill=fill, width=round(width * k), joint="curve")
        for x, y in p:
            r = width * k / 2
            self.d.ellipse([x - r, y - r, x + r, y + r], fill=fill)
        return self

    def arc(self, x, y, r, a, b, width, fill=255):
        n = 24
        return self.line(width, *[(x + r * math.cos(math.radians(a + (b - a) * i / n)), y + r * math.sin(math.radians(a + (b - a) * i / n)))
                                  for i in range(n + 1)], fill=fill)

    def turn(self, degrees):
        self.im = self.im.rotate(-degrees, Image.BICUBIC)
        self.d = ImageDraw.Draw(self.im)
        return self


def strike(plate, metal, depth=5):
    """Gives a silhouette a rounded relief in three tones and a dark rim."""
    m = plate.im
    dark, mid, bright = (np.array(c, float) for c in metal)
    soft = np.asarray(m.filter(ImageFilter.GaussianBlur(depth)), float) / 255
    gy, gx = np.gradient(soft)
    light = np.clip(0.5 - (gx + gy * 1.25) * depth * 2.2, 0, 1)
    yy = np.linspace(0.1, -0.12, S)[:, None]
    k = np.clip(light + yy, 0, 1)[..., None]
    rgb = np.where(k < 0.5, dark + (mid - dark) * k * 2, mid + (bright - mid) * (k - 0.5) * 2)
    body = np.dstack([rgb, np.asarray(m, float)]).astype(np.uint8)
    rim = m.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.GaussianBlur(1.5))
    out = Image.new("RGBA", (S, S), tuple(int(c * 0.42) for c in dark) + (0,))
    out.putalpha(rim)
    return Image.alpha_composite(out, Image.fromarray(body, "RGBA"))


def stack(*layers):
    out = Image.new("RGBA", (S, S))
    for plate, metal in layers:
        out = Image.alpha_composite(out, strike(plate, metal))
    return out


def P():
    return Plate()


def star(x, y, r, inner, n=4, turn=0):
    return [(x + (r if i % 2 == 0 else inner) * math.sin(math.radians(turn + i * 180 / n)),
             y - (r if i % 2 == 0 else inner) * math.cos(math.radians(turn + i * 180 / n))) for i in range(2 * n)]


def sword(turn, wide=1.0, long=1.0):
    b = P().poly((16 - 1.7 * wide, 21), (16 - 1.5 * wide, 6 - 3 * long), (16, 3 - 3 * long), (16 + 1.5 * wide, 6 - 3 * long), (16 + 1.7 * wide, 21))
    h = P().box(10 - wide, 20.6, 22 + wide, 22.8, 1).box(14.9, 22, 17.1, 27.5, 0.6).oval(16, 28.4, 1.9)
    return (b.turn(turn), STEEL), (h.turn(turn), GOLD)


def flame(x=16, y=29, k=1.0):
    pts = [(0, -26), (3.2, -19), (7.6, -15), (9.4, -8), (7, -2), (2.6, 0), (-3, 0), (-7.4, -2.4), (-9, -8), (-6.6, -13), (-4.4, -11), (-3.6, -17.5)]
    return [(x + a * k, y + b * k) for a, b in pts]


def smooth(plate, r=5):
    plate.im = plate.im.filter(ImageFilter.GaussianBlur(r)).point(lambda v: max(0, min(255, (v - 104) * 5)))
    plate.d = ImageDraw.Draw(plate.im)
    return plate


def crown(y=0):
    return P().poly((5, 24 + y), (4, 10 + y), (10.4, 16 + y), (16, 6 + y), (21.6, 16 + y), (28, 10 + y), (27, 24 + y)).oval(4, 9 + y, 1.8).oval(16, 5.4 + y, 2) \
        .oval(28, 9 + y, 1.8).box(5, 25 + y, 27, 27.6 + y, 0.8)


def tower(p, x, y, w, h):
    p.box(x, y, x + w, y + h)
    n = 3
    for i in range(n):
        p.box(x - 0.6 + i * (w + 1.2) / n, y - 2.6, x - 0.6 + (i + 0.62) * (w + 1.2) / n, y + 1)
    return p


def person(p, x, y, k):
    p.oval(x, y - 7 * k, 3.3 * k)
    return p.poly((x - 6 * k, y + 5 * k), (x - 5 * k, y - 1.6 * k), (x - 2 * k, y - 3.2 * k), (x + 2 * k, y - 3.2 * k), (x + 5 * k, y - 1.6 * k), (x + 6 * k, y + 5 * k))


def shield():
    return smooth(P().poly((5, 5), (16, 3), (27, 5), (26.4, 16), (22, 23.6), (16, 29), (10, 23.6), (5.6, 16)), 4)


def leaf(x, y, r, a):
    p = []
    for i in range(13):
        t = i / 12
        p.append((t * r, math.sin(math.pi * t) * r * 0.26))
    p += [(q[0], -q[1]) for q in reversed(p)]
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    return [(x + u * c - v * s, y + u * s + v * c) for u, v in p]


def wreath():
    p = P()
    for side in (-1, 1):
        for i in range(8):
            a = math.radians(90 - side * (12 + i * 20))
            x, y = 16 + 11 * math.cos(a), 16 + 11 * math.sin(a)
            for lean in (-38, 38):
                p.poly(*leaf(x, y, 5.4, math.degrees(a) - side * 90 + lean))
    return p


RUSTY = ((40, 26, 16), (110, 78, 48), (168, 130, 88))


def heart():
    return smooth(P().oval(10.4, 11.6, 6.6).oval(21.6, 11.6, 6.6).poly((4.4, 14), (27.6, 14), (16, 29)), 4)


def crown_small():
    p = crown()
    small = p.im.resize((S // 2, S // 2), Image.BICUBIC)
    out = P()
    out.im.paste(small, (S // 4, S // 4 - 10))
    return out


def men(places, r=2.6):
    """A formation seen from above, the enemy at the top."""
    p = P()
    for x, y in places:
        p.oval(x, y, r)
    return p


def shaft(p, x0, y0, x1, y1, width=1.5, head=4.4):
    """An arrow from one place to another."""
    a = math.atan2(y1 - y0, x1 - x0)
    c, s = math.cos(a), math.sin(a)
    tip = [(x1 + c * head, y1 + s * head), (x1 - s * head * 0.62, y1 + c * head * 0.62), (x1 + s * head * 0.62, y1 - c * head * 0.62)]
    return p.line(width, (x0, y0), (x1, y1)).poly(*tip)


def horse_head():
    return smooth(P().poly((9, 30), (14.4, 20), (14.2, 16.6), (11.4, 17.2), (7.2, 23.4), (3.4, 23.6), (2, 20), (6, 13), (9.4, 7.4), (10.4, 1.6), (13.6, 5.6), (19, 6.4), (25, 12), (27.6, 20), (27.6, 30)), 2)


def war_horn():
    """An ox horn with gilded rims, blown to the upper right."""
    def at(t):
        a, b, c = (3, 6), (4, 33), (26, 10)
        return [(1 - t) ** 2 * a[i] + 2 * t * (1 - t) * b[i] + t * t * c[i] for i in (0, 1)]

    def cut(p, a, b, more=0.0, n=30):
        left, right = [], []
        for i in range(n + 1):
            t = a + (b - a) * i / n
            (x0, y0), (x1, y1) = at(t - 0.01), at(t + 0.01)
            d = math.hypot(x1 - x0, y1 - y0)
            w = 1.1 + 4.4 * t ** 1.8 + more
            x, y = at(t)
            left.append((x - (y1 - y0) / d * w, y + (x1 - x0) / d * w))
            right.append((x + (y1 - y0) / d * w, y - (x1 - x0) / d * w))
        return p.poly(*left, *reversed(right))

    bone = ((66, 40, 22), (188, 146, 92), (246, 224, 172))
    rims = cut(cut(cut(P(), 0, 0.07, 0.5), 0.44, 0.52, 0.5), 0.9, 1, 1.1)
    mouth = P().poly(*[(26 + 5 * math.cos(a) * 0.73 - 2.2 * math.sin(a) * 0.68, 9.6 + 5 * math.cos(a) * 0.68 + 2.2 * math.sin(a) * 0.73) for a in (i * math.pi / 12 for i in range(24))])
    return stack((P().line(1.4, at(0.06), (12, 10), (19, 9), at(0.8)), WAX), (cut(P(), 0, 1), bone), (rims, GOLD), (mouth, ((22, 12, 8), (52, 32, 20), (92, 60, 36))))


def crest(name):
    """A people's arms, on the shield under which its hosts march."""
    livery = H.LIVERIES[name]
    n = 26
    y, x = np.mgrid[0:n * 4, 0:n * 4] / 4 + 0.125
    u, v = x - 13, y - 12
    light = 0.62 - (u + v) * 0.012
    rgb = np.where(H.parted(livery, u, v)[..., None], ST.tone(livery.second, light), ST.tone(livery.field, light))
    if livery.parted != "border":
        ring = np.hypot(u, v)
        rgb = np.where((ring < 9.6)[..., None], ST.tone(livery.field, light), rgb)
    rgb = np.where(H.sign(livery, u, v, 13)[..., None], ST.tone(livery.sign, light + 0.2), rgb)
    face = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)).resize((n * 8, n * 8), Image.NEAREST)
    plate = P().poly((4, 3), (28, 3), (28, 15), (26, 21), (22, 26), (16, 30), (10, 26), (6, 21), (4, 15))
    inner = P().poly((5.6, 4.6), (26.4, 4.6), (26.4, 14.8), (24.6, 20.2), (21, 24.6), (16, 28), (11, 24.6), (7.4, 20.2), (5.6, 14.8))
    out = strike(plate, GOLD)
    art = Image.new("RGBA", (S, S))
    art.paste(face, (24, 28))
    art.putalpha(ImageChops.multiply(art.getchannel("A"), inner.im))
    return Image.alpha_composite(out, art)


# ---- food

CRUST = ((86, 46, 12), (196, 126, 48), (250, 208, 128))
GASH = ((120, 74, 26), (236, 190, 112), (255, 236, 184))
MEAT = ((58, 20, 10), (142, 64, 34), (222, 138, 84))
FAT = ((146, 104, 74), (238, 206, 166), (255, 244, 220))
BROTH = ((70, 30, 8), (168, 88, 28), (232, 158, 72))
CARROT = ((140, 56, 6), (240, 132, 32), (255, 206, 110))


def leaves(p, x, y, k=1.0):
    return p.poly(*leaf(x, y, 5 * k, -40)).poly(*leaf(x, y, 5 * k, -100)).poly(*leaf(x, y, 5 * k, -160))


def morsel():
    return stack((smooth(P().oval(11.6, 18.6, 8.6, 9.6).oval(20.4, 18.6, 8.6, 9.6)), WAX), (P().line(1.8, (16, 11), (17.4, 4)), WOOD),
                 (P().poly(*leaf(17, 8, 9, -20)), LEAF), (P().oval(9.6, 14.6, 2, 2.8), LIGHT))


def bread():
    gashes = P()
    for x in (10, 16, 22):
        gashes.poly((x - 2.6, 20 - (x - 16) * 0.42), (x - 0.4, 11.2 - (x - 16) * 0.42), (x + 1.8, 10.6 - (x - 16) * 0.42), (x + 0.4, 19.8 - (x - 16) * 0.42))
    return stack((smooth(P().oval(16, 16.4, 14.4, 8.6).turn(-24), 6), CRUST), (smooth(gashes, 2), GASH))


def roast():
    return stack((P().line(3.2, (22, 11), (28, 4.6)).oval(27, 3.8, 2.3).oval(29, 6, 2.3), WHITE), (smooth(P().oval(13.6, 18.4, 11.8, 10).oval(20, 13, 6.4), 6), MEAT),
                 (smooth(P().oval(10.6, 20.4, 7, 6.4), 3), FAT), (smooth(P().oval(10.4, 20.6, 5.2, 4.6), 3), ((92, 30, 20), (190, 92, 70), (240, 164, 132))), (P().oval(10.4, 20.6, 1.6), WHITE))


def stew():
    bowl = P().poly((2.6, 15), (29.4, 15), (27, 22), (22, 27), (20.6, 29.4), (11.4, 29.4), (10, 27), (5, 22))
    return stack((P().line(2, (22, 13), (28.6, 2.8)), WOOD), (smooth(bowl, 3), WOOD), (P().oval(16, 14.6, 13.6, 5), ((36, 20, 10), (100, 62, 34), (160, 114, 70))), (P().oval(16, 14.8, 11.6, 3.7), BROTH),
                 (P().oval(10.6, 14.2, 2.5, 1.7).oval(18, 16.2, 2.3, 1.5), CARROT), (P().oval(14.6, 13, 2.2, 1.4).oval(22, 14.2, 2.3, 1.6), MEAT), (leaves(P(), 17.6, 14.6, 0.6), LEAF))


def pie():
    dish = P().poly((3, 17), (29, 17), (25.4, 27.6), (6.6, 27.6))
    crimp = P()
    for i in range(9):
        crimp.oval(4 + 3 * i, 17.2, 2.3, 2.1)
    cuts = P().line(1, (9.4, 13), (10.8, 10.4)).line(1, (16, 12.6), (16, 9.2)).line(1, (22.6, 13), (21.2, 10.4))
    return stack((smooth(dish, 2), ((60, 30, 18), (150, 82, 52), (216, 146, 104))), (smooth(P().oval(16, 16, 12.4, 9.4).box(0, 17.6, 32, 32, fill=0), 3), CRUST), (crimp, GASH), (cuts, ((40, 14, 6), (84, 36, 16), (130, 66, 30))))


def feast():
    plate = P().oval(16, 23, 15, 5.6)
    bird = smooth(P().oval(15, 15.6, 9.4, 7.6).oval(21, 17.4, 6, 5), 5)
    return stack((plate, STEEL), (P().oval(16, 22.4, 12.4, 4), ((58, 60, 66), (164, 168, 174), (240, 242, 244))), (leaves(leaves(P(), 6.6, 24, 1.1), 25.6, 24, 1.1), LEAF), (bird, CRUST),
                 (P().line(2, (24, 15), (28.4, 9.8)).oval(28, 8.6, 1.7).oval(29.6, 10.2, 1.7), WHITE), (smooth(P().oval(20.6, 18, 5.4, 3.8).turn(0), 3), GASH),
                 (P().oval(7, 23, 2.8), WAX), (P().oval(26, 23.6, 2.5), WINE), (P().oval(23.4, 25, 2.1).oval(28, 25.4, 1.9), WINE))


MEALS = {"morsel": morsel, "bread": bread, "roast": roast, "stew": stew, "pie": pie, "feast": feast}

def hung(plate):
    """The same, half as big and further down: what hangs on a wall."""
    small = plate.im.resize((S * 5 // 8, S * 5 // 8), Image.BICUBIC)
    out = P()
    out.im.paste(small, (S * 3 // 16, S * 11 // 32))
    return out


def house(roof, wall, x0=6, x1=26, eaves=17, ridge=6, door=True):
    """A front with a gable, and a door in it."""
    layers = [(P().box(x0, eaves - 2, x1, 28), wall), (P().poly((x0 - 3.4, eaves + 1), (16, ridge), (x1 + 3.4, eaves + 1)), roof)]
    return layers + ([(P().box(13.4, 20, 18.6, 28, 1), DOOR)] if door else [])


DOOR = ((22, 12, 8), (52, 32, 20), (92, 60, 36))

BUILDINGS = {
    "housing": lambda: stack((P().box(21, 5, 25, 13), STEEL), *house(WAX, BREAD), (P().box(8, 19.4, 11.6, 23, 0.4).box(20.4, 19.4, 24, 23, 0.4), LIGHT)),
    "well": lambda: stack((P().box(6, 9, 8.6, 22).box(23.4, 9, 26, 22), WOOD), (P().poly((2.6, 11), (16, 2.6), (29.4, 11)), WAX), (P().line(1, (16, 11), (16, 16)), WHITE), (P().box(13.4, 14, 18.6, 19, 0.8), WOOD),
                          (P().box(4, 20, 28, 29, 1.6), STEEL)),
    "farm": lambda: stack((P().poly((1.6, 29.6), (7, 20), (25, 20), (30.4, 29.6)), WOOD), (P().line(1.3, (6, 29), (10.4, 20.6)).line(1.3, (13, 29), (14.4, 20.6)).line(1.3, (20, 29), (18, 20.6)).line(1.3, (26.4, 29), (22, 20.6)), LEAF),
                          (P().poly(*leaf(16, 20, 13, -90)).poly(*leaf(16, 18, 11, -128)).poly(*leaf(16, 18, 11, -52)), BREAD)),
    "mill": lambda: stack((P().poly((10.6, 12), (21.4, 12), (24, 29), (8, 29)), BREAD), (P().poly((9.4, 13), (16, 5.6), (22.6, 13)), WAX), (P().box(14.7, -3, 17.3, 27, 0.4).turn(45), WHITE), (P().box(14.7, 5, 17.3, 32, 0.4).turn(-45), WHITE),
                          (P().oval(16, 13, 2.2), WOOD)),
    "smithy": lambda: stack((P().poly((2, 14), (28, 14), (30.4, 17.6), (21, 20.6), (20, 24), (24, 29), (8, 29), (12, 24), (11, 20), (3.4, 18)), STEEL), (smooth(P().poly(*flame(17, 13.4, 0.46))), FIRE)),
    "market": lambda: stack((P().box(5, 12, 7.4, 29).box(24.6, 12, 27, 29), WOOD), (P().box(4, 20, 28, 25, 0.8), WOOD), (P().poly((5, 4), (27, 4), (30.4, 14), (1.6, 14)), WAX),
                            (P().poly((9.4, 4), (13.4, 4), (12, 14), (6.6, 14)).poly((18.6, 4), (22.6, 4), (25.4, 14), (20, 14)), WHITE), (P().oval(10, 18.6, 2.2).oval(15, 18.8, 2), SPICE), (P().oval(21, 18.4, 2.4), LEAF)),
    "chapel": lambda: stack((P().box(5, 17, 27, 29), BREAD), (P().poly((2.4, 19), (9, 13), (23, 13), (29.6, 19)), CLOTH), (P().box(11.6, 10, 20.4, 29), WHITE), (P().poly((10, 11.4), (16, 1), (22, 11.4)), CLOTH), (P().box(13.6, 20, 18.4, 29, 2.2), DOOR),
                            (P().oval(16, 14.6, 1.9), GOLD)),
    "inn": lambda: stack((P().box(4, 2, 6.8, 30, 0.6).box(4, 4, 27, 6.4, 0.6), WOOD), (P().box(10.6, 9, 28.4, 26, 1.4), BREAD), (P().line(1, (13, 6), (13, 10)).line(1, (26, 6), (26, 10)), STEEL),
                         (P().arc(22.6, 18.4, 2.6, -90, 90, 1.5).box(14.4, 14, 22, 23.4, 0.8), WOOD), (P().oval(16, 13.6, 1.9).oval(20, 13.6, 1.9), WHITE)),
    "tower": lambda: stack((tower(P(), 10, 9, 12, 20), STEEL), (P().box(14.6, 14, 17.4, 19.6, 1).box(13.6, 23, 18.4, 29, 1.6), DOOR), (P().box(15.4, 0.6, 16.6, 8), WOOD), (P().poly((16.4, 0.6), (24, 2.6), (16.4, 5)), WAX)),
    "barracks": lambda: stack(*house(STEEL, WOOD, door=False), *[(hung(p), m) for p, m in sword(45, 1.0, 0.7)], *[(hung(p), m) for p, m in sword(-45, 1.0, 0.7)]),
    "stable": lambda: stack((P().arc(16, 15, 10, 130, 410, 5), STEEL), (P().oval(7.4, 11, 0.9).oval(9.6, 6.6, 0.9).oval(24.6, 11, 0.9).oval(22.4, 6.6, 0.9).oval(7.4, 17.4, 0.9).oval(24.6, 17.4, 0.9), DOOR)),
    "mage_tower": lambda: stack((P().poly((10, 14), (22, 14), (23.4, 30), (8.6, 30)), STEEL), (P().poly((6, 11), (16, -1), (26, 11)), CLOTH), (P().box(9, 11, 23, 15, 0.6), STEEL), (P().poly((16, 9.6), (19.4, 14.6), (16, 21), (12.6, 14.6)), LEY),
                                (P().box(14, 24, 18, 30, 1.4), DOOR)),
    "guild": lambda: stack((P().line(1.8, (16, 5), (16, 27)).box(9, 26, 23, 29, 1), GOLD), (P().line(1.8, (4, 9), (28, 9)), GOLD), (P().line(0.8, (6, 9), (2.6, 19)).line(0.8, (6, 9), (9.4, 19)).line(0.8, (26, 9), (22.6, 19)).line(0.8, (26, 9), (29.4, 19)), WHITE),
                           (P().poly((1.4, 18.6), (10.6, 18.6), (8.4, 22.6), (3.6, 22.6)).poly((21.4, 18.6), (30.6, 18.6), (28.4, 22.6), (23.6, 22.6)), GOLD), (P().oval(16, 5, 2.4), WAX)),
}

# ---- magic, and what practice teaches

STORM = ((40, 22, 110), (150, 130, 250), (248, 244, 255))
AQUA = ((8, 60, 84), (72, 196, 216), (230, 254, 255))
MINT = ((8, 64, 62), (92, 214, 184), (230, 255, 246))
MOSS = ((26, 54, 24), (132, 196, 88), (232, 255, 204))
WINDY = ((22, 84, 66), (150, 226, 188), (244, 255, 248))
EARTHY = ((62, 38, 18), (166, 122, 74), (232, 200, 148))
BLOOD = ((52, 4, 8), (170, 20, 26), (246, 112, 96))
DARK = ((14, 10, 12), (38, 30, 34), (74, 62, 66))


def drop(p, x, y, k=1.0):
    """A drop whose tip is at the top."""
    return p.poly((x, y - 9 * k), (x + 3.2 * k, y - 2.6 * k), (x - 3.2 * k, y - 2.6 * k)).oval(x, y, 4 * k)


def zigzag(p, x, y, k=1.0):
    return p.poly(*[(x + a * k, y + b * k) for a, b in ((3, -14), (-7, 2), (-1, 2), (-4, 14), (8, -3.4), (1.6, -3.4), (7, -14))])


def halo(r=12.6, width=2.4, a=0, b=360, x=16, y=16):
    return P().arc(x, y, r, a, b, width)


def wolf_head(p):
    return p.poly((4, 3), (12, 9), (20, 9), (28, 3), (28, 15), (24, 22), (19, 25), (16, 30), (13, 25), (8, 22), (4, 15))


def wisps(*places):
    p = P()
    for x, y, r in places:
        p.arc(x, y, r, 150, 420, 2.2)
    return p


def glass(metal=GOLD):
    """An hourglass."""
    return (P().poly((8, 5), (24, 5), (17.4, 16), (24, 27), (8, 27), (14.6, 16)), WHITE), (P().poly((11, 9), (21, 9), (16, 16.6)).poly((16, 19), (22, 26), (10, 26)), SPICE), (P().box(6, 2.6, 26, 6, 1).box(6, 26, 26, 29.4, 1), metal)


def skull(x=16, y=14, k=1.0, metal=WHITE):
    q = P().oval(x, y - 1 * k, 9.4 * k, 9 * k).box(x - 4.6 * k, y + 5 * k, x + 4.6 * k, y + 13 * k, 1.4 * k)
    e = P().oval(x - 3.8 * k, y - 0.4 * k, 2.7 * k).oval(x + 3.8 * k, y - 0.4 * k, 2.7 * k).poly((x, y + 2.4 * k), (x + 1.6 * k, y + 5.6 * k), (x - 1.6 * k, y + 5.6 * k))
    return (q, metal), (e, DARK)


def boot(metal=HIDE):
    return smooth(P().poly((9, 3), (20, 3), (19.4, 16), (28, 21), (29, 27), (9, 27)), 3), metal


def rays(n, r0, r1, wide, x=16, y=16, turn=0.0):
    p = P()
    for i in range(n):
        a = math.radians(turn + i * 360 / n)
        c, s = math.cos(a), math.sin(a)
        p.poly((x + c * r0 - s * wide, y + s * r0 + c * wide), (x + c * r1, y + s * r1), (x + c * r0 + s * wide, y + s * r0 - c * wide))
    return p


def plus(x, y, k=1.0):
    return P().box(x - 1.7 * k, y - 5 * k, x + 1.7 * k, y + 5 * k, 0.5).box(x - 5 * k, y - 1.7 * k, x + 5 * k, y + 1.7 * k, 0.5)


def arrow(p, x0, y0, x1, y1, width=1.8, head=6):
    return shaft(p, x0, y0, x1, y1, width, head)


MAGIC = {
    "warding": lambda: stack((shield(), AQUA), (P().poly(*star(16, 15, 9.4, 2.8, 4)), WHITE)),
    "alteration": lambda: stack((P().poly((16, 2), (29, 25), (3, 25)), EARTHY), (P().poly((16, 9), (22.4, 21), (9.6, 21)), WINDY), (P().box(3, 27, 29, 30, 0.8), GOLD)),
    "conjuration": lambda: stack((halo(12.4, 2.8), MINT), (P().poly((16, 8.4), (22.6, 20), (9.4, 20)), WHITE), (P().poly((16, 23.6), (22.6, 12), (9.4, 12)), MINT), (P().oval(16, 16, 2.4), DARK)),
    "chain_lightning": lambda: stack((zigzag(P(), 11.6, 15, 1.02), STORM), (zigzag(P(), 23.4, 21, 0.66), STORM)),
    "starfall": lambda: stack((P().poly((29.6, 1.6), (17.6, 21.4), (10, 14.4)), FIRE), (P().poly(*star(12, 20, 11.4, 4.6, 5, -20)), LIGHT)),
    "cleanse": lambda: stack((drop(P(), 13, 21, 1.9), AQUA), (P().poly(*star(24, 8, 7.4, 2, 4)), LIGHT), (P().oval(10.4, 21.6, 1.8, 3), WHITE)),
    "radiant_burst": lambda: stack((rays(12, 8, 15.4, 2.2), LIGHT), (P().oval(16, 16, 7.4), GOLD), (P().oval(16, 16, 4), LIGHT)),
    "ward": lambda: stack((P().oval(16, 16, 14), AQUA), (P().oval(16, 16, 10.8), ((6, 36, 56), (22, 92, 118), (70, 160, 182))), (person(P(), 16, 20, 1.15), WHITE)),
    "runic_trap": lambda: stack((halo(13, 2.4), AQUA), (P().line(2.4, (16, 6), (16, 26)).line(2.4, (16, 8), (23, 13.4), (16, 17.6)).line(2.4, (16, 17.6), (9, 23.4)), WHITE)),
    "mirror": lambda: stack((P().box(14.2, 23, 17.8, 31, 1), GOLD), (P().oval(16, 13, 11, 12.4), GOLD), (P().oval(16, 13, 8.4, 9.8), CLOTH), (P().line(2, (11.6, 14), (17, 7)).line(1.6, (14.6, 18), (21, 10)), WHITE)),
    "stoneflesh": lambda: stack((smooth(P().box(7, 4, 25, 20, 4).box(9, 18, 23, 29, 2), 3), STEEL), (P().line(1.5, (12.6, 4), (12.6, 12)).line(1.5, (18.2, 4), (18.2, 12)).line(1.5, (7, 13.6), (22, 13.6)).line(1.5, (18, 20), (21, 25)), DARK),
                                 (P().poly((21, 11), (27.6, 14), (26, 20), (20, 18)), STEEL)),
    "leap": lambda: stack(boot(), (P().poly((9.4, 8), (0.6, 4), (3, 11), (1.4, 12), (4.4, 16), (9.4, 17)), WHITE), (P().line(2, (9, 30.4), (28, 30.4)), WINDY)),
    "earthshape": lambda: stack((P().poly((2, 29), (5, 13), (10, 9), (13, 29)), EARTHY), (P().poly((19, 29), (22, 10), (27, 14), (30, 29)), EARTHY), (P().poly((9.4, 29), (12, 5), (18, 2), (22, 29)), STEEL)),
    "bound_blade": lambda: stack((P().poly((29.6, 2.4), (28.4, 8.6), (13.4, 22.4), (9.6, 18.6), (23.4, 3.6)), MINT), (P().line(2.6, (6.4, 15.6), (16.4, 25.6)), LEY), (P().line(2.6, (10, 22), (4.4, 27.6)), WHITE)),
    "wolf_spirit": lambda: stack((wolf_head(P()), MINT), (P().poly((10.4, 22), (16, 13), (21.6, 22), (18, 25), (16, 28.6), (14, 25)), WHITE), (P().oval(10.4, 15.4, 2, 1.6).oval(21.6, 15.4, 2, 1.6), LEY), (P().oval(16, 27, 2, 1.6), DARK)),
    "thrall": lambda: stack((halo(13.4, 2.2, -200, 20), MOSS), *skull(16, 16, 1.0, MOSS)),
    "smithing": lambda: stack((P().poly((2, 14), (9, 13), (27, 13), (27, 18), (20, 20.4), (20, 24), (25, 29), (9, 29), (13, 24), (13, 20)), STEEL), (P().box(13.6, 1, 16.4, 12, 0.8).turn(42), WOOD), (P().box(17, 1.6, 27, 7.4, 1).turn(42), GOLD)),
    "enchanting": lambda: stack((P().poly((29.6, 2.4), (28, 8.6), (14.4, 21), (11, 17.6), (23.4, 4)), STEEL), (P().line(2.6, (7.4, 14.6), (17.4, 24.6)), GOLD), (P().line(2.6, (11, 21), (5, 27)), HIDE), (P().poly(*star(9, 8, 7, 2, 4)), LEY), (P().poly(*star(25, 24, 5.4, 1.6, 4)), LEY)),
    "bleeding": lambda: stack((drop(P(), 12, 21, 1.7), BLOOD), (drop(P(), 24, 14, 1.0), BLOOD)),
    "bare": lambda: stack((shield(), ASH), (P().line(2, (18, 2), (13, 11), (19, 16), (13, 24), (16, 30)), BLOOD)),
}

BOONS = {
    # ---- blades
    "riposte": lambda: stack(*sword(45), (P().arc(12, 12, 8.6, 130, 330, 2.6).poly((16.6, 1), (23, 8.6), (13.6, 9)), WAX)),
    "flow": lambda: stack((P().arc(16, 20, 13, 190, 345, 3), STEEL), (P().arc(16, 25, 11, 195, 340, 2.6), LEY), (P().arc(16, 29, 8, 200, 335, 2.2), WHITE)),
    "sunder": lambda: stack((shield(), WOOD), (P().poly((19, 0), (10, 13), (17, 16), (11, 32), (24, 14), (16.6, 11.4), (24, 0)), STEEL)),
    "headlong": lambda: stack((P().box(14.4, 14, 17.6, 31, 1), WOOD), (P().poly((3, 4), (29, 4), (29, 14), (24, 17), (8, 17), (3, 14)), STEEL), (P().box(13, 4, 19, 17), GOLD)),
    "bulwark": lambda: stack((shield(), STEEL), (P().poly((9, 8), (16, 6.6), (23, 8), (22.4, 16), (16, 23.6), (9.6, 16)), CLOTH)),
    "rebound": lambda: stack((shield(), WOOD), (arrow(P(), 7, 17, 24, 10, 2.6, 7), LIGHT)),
    "bleed": lambda: stack((drop(P(), 16, 20.4, 2), BLOOD), (P().oval(13, 21, 1.6, 2.8), ((150, 40, 40), (250, 150, 130), (255, 220, 210)))),
    "duel": lambda: stack(*sword(45), *[(p, WAX if m is STEEL else ASH) for p, m in sword(-45)]),
    "crowd": lambda: stack((men([(6, 7), (16, 4.6), (26, 7)], 3.4), WAX), (P().arc(16, 27, 15, 200, 340, 3.4), STEEL), (men([(16, 26)], 3.6), GOLD)),
    "opener": lambda: stack((heart(), WAX), (P().poly((29, 1), (31, 3), (17, 19), (12, 20), (13, 15)), STEEL)),
    "execute": lambda: stack(*skull(12.6, 17, 0.98), (P().poly((31, 1), (31, 6), (20, 14), (17, 11), (26, 1)), STEEL)),
    "onslaught": lambda: stack((P().poly((2, 5), (14, 16), (2, 27), (7, 16)), WAX), (P().poly((11, 5), (23, 16), (11, 27), (16, 16)), FIRE), (P().poly((20, 5), (31, 16), (20, 27), (25, 16)), LIGHT)),
    "vigour": lambda: stack((P().arc(18, 11, 5, -200, 60, 2.6).line(2.6, (3, 14), (21, 14)).line(2.6, (6, 19), (26, 19)).line(2.6, (3, 24), (18, 24)), WINDY)),
    "harvest": lambda: stack((P().line(2.4, (9, 30), (21, 4)), WOOD), (P().poly((22, 2), (10, 1), (1, 9), (0, 18), (6, 10), (13, 8), (20, 9)), STEEL), (P().oval(22, 22, 3.6).oval(26.6, 22, 3.6).poly((18.6, 23), (30, 23), (24.4, 30.6)), WAX)),
    "impact": lambda: stack((P().poly(*star(16, 16, 15.4, 7, 9)), FIRE), (P().poly(*star(16, 16, 9, 4.4, 9, 20)), LIGHT)),
    "expose": lambda: stack((shield(), ASH), (P().oval(16, 14.6, 7), WAX), (P().oval(16, 14.6, 4.4), WHITE), (P().oval(16, 14.6, 2), WAX)),
    "quake": lambda: stack((P().box(1.6, 18, 30.4, 29, 1), EARTHY), (P().line(2, (16, 18), (13, 22), (18, 25), (15, 29.4)).line(1.6, (7, 18), (9, 23)).line(1.6, (25, 18), (22.6, 23)), DARK), (P().poly((16, 16), (9, 6), (13.4, 6), (13.4, 1), (18.6, 1), (18.6, 6), (23, 6)), STEEL)),
    # ---- shields and bodies
    "hardy": lambda: stack((smooth(P().poly((5, 5), (11, 3), (16, 6), (21, 3), (27, 5), (26, 20), (20, 28), (12, 28), (6, 20)), 3), STEEL), (P().line(1.3, (16, 7), (16, 27)).line(1.3, (8, 15), (14, 17)).line(1.3, (24, 15), (18, 17)), DARK)),
    "thorns": lambda: stack((rays(8, 8, 15.6, 3, turn=22.5), STEEL), (P().oval(16, 16, 9), WOOD), (P().oval(16, 16, 3.4), STEEL)),
    "shelter": lambda: stack((person(person(P(), 9, 24, 0.95), 23, 24, 0.95), GOLD), (P().poly((1, 14), (6, 6), (16, 2), (26, 6), (31, 14), (24, 10.6), (16, 9.4), (8, 10.6)), STEEL)),
    "last_stand": lambda: stack((P().box(5, 2, 7.6, 30, 0.8), WOOD), (P().poly((7.6, 3), (29, 5), (22, 10), (27, 12), (22, 15), (28, 18), (7.6, 18)), WAX), (P().box(1.6, 27, 24, 30.4, 1.4), EARTHY)),
    "clamour": lambda: stack((P().poly((10, 22), (11, 11), (16, 7), (21, 11), (22, 22), (25, 25), (7, 25)).oval(16, 27, 2.6), GOLD), (halo(12, 2, 150, 210, 14, 15), WHITE), (halo(12, 2, -30, 30, 18, 15), WHITE)),
    "guardian": lambda: stack((shield(), CLOTH), (plus(16, 14.6, 1.6), WHITE)),
    "defiance": lambda: stack((heart(), WAX), (P().poly(*[(x * 0.62 + 6.2, y * 0.62 + 5) for x, y in flame()]), LIGHT)),
    # ---- bows
    "steady": lambda: stack((halo(12.4, 2.4), STEEL), (P().box(15, 0.6, 17, 10).box(15, 22, 17, 31.4).box(0.6, 15, 10, 17).box(22, 15, 31.4, 17), STEEL), (P().oval(16, 16, 2.8), WAX)),
    "swift_draw": lambda: stack((P().arc(9, 16, 14, -62, 62, 2.8), WOOD), (P().line(1, (15.6, 3.6), (15.6, 28.4)), WHITE), (P().line(2.4, (1, 10), (11, 10)).line(2.4, (4, 16), (28, 16)).line(2.4, (1, 22), (11, 22)), WINDY)),
    "longshot": lambda: stack((arrow(P(), 2, 30, 23, 9, 2.4, 9), STEEL), (P().poly((1, 24), (8, 31), (4, 31.6), (0.4, 28)), WAX), (halo(6, 1.8, x=25, y=7), WAX)),
    "point_blank": lambda: stack((P().oval(16, 16, 14), WHITE), (P().oval(16, 16, 10), WAX), (P().oval(16, 16, 5.6), WHITE), (arrow(P(), 30, 2, 20, 12, 3, 7), STEEL)),
    "pin": lambda: stack(boot(), (P().line(2.4, (25, 1), (17, 24)).poly((15, 31), (13.6, 22), (20.6, 24)), STEEL)),
    "frugal": lambda: stack((P().poly((7, 12), (25, 12), (23, 30), (9, 30)), HIDE), (P().line(1.6, (11, 12), (9, 3)).line(1.6, (16, 12), (16, 2)).line(1.6, (21, 12), (23, 3)), WOOD), (P().poly((6, 1), (12, 1), (11.4, 7), (8, 7)).poly((13, 0), (19, 0), (18, 6), (14, 6)).poly((20, 1), (26, 1), (24, 7), (20.6, 7)), WAX)),
    "twin": lambda: stack((arrow(arrow(P(), 2, 22, 18, 6, 2.2, 8), 11, 30, 26, 15, 2.2, 8), STEEL)),
    # ---- all magic
    "mastery": lambda: stack((rays(8, 6, 15.4, 3.2), GOLD), (P().poly((16, 6), (24, 16), (16, 26), (8, 16)), LEY), (P().poly((16, 10), (20, 16), (16, 22)), WHITE)),
    "thrift": lambda: stack((drop(P(), 13, 21, 1.8), LEY), (P().poly((25, 20), (31, 12), (27, 12), (27, 3), (23, 3), (23, 12), (19, 12)), LEAF)),
    "reach": lambda: stack((P().oval(5.6, 16, 4.6), GOLD), (arrow(P(), 11, 16, 23, 16, 3, 8), WHITE), (P().line(2.2, (12, 7), (21, 3)).line(2.2, (12, 25), (21, 29)), LEY)),
    "lasting": lambda: stack(*glass()),
    "more": lambda: stack((P().poly(*star(11, 20, 10.4, 4, 4)), MINT), (plus(24, 8.6, 1.3), LIGHT)),
    "kindling": lambda: stack((P().line(3, (4, 29), (28, 23)).line(3, (4, 23), (28, 29)), WOOD), (smooth(P().poly(*flame(16, 24, 0.86))), FIRE), (smooth(P().poly(*flame(16, 23.6, 0.42))), LIGHT)),
    "shatter": lambda: stack((P().poly((14, 1), (18, 12), (12, 14), (6, 8)).poly((21, 4), (30, 12), (22, 15)).poly((3, 14), (12, 17), (9, 27)).poly((15, 17), (22, 18), (19, 31)).poly((25, 18), (31, 20), (25, 27)), ICE)),
    "conduct": lambda: stack((P().line(2.4, (5, 7), (13, 14), (11, 19), (26, 25)), STORM), (P().oval(5, 6.4, 4).oval(27, 25.6, 4), WHITE), (P().oval(12, 16.6, 4), STORM), (P().line(2, (12, 16), (26, 6)).oval(27, 5.4, 3.4), STORM)),
    "siphon": lambda: stack(*skull(11, 12, 0.86), (drop(P(), 24, 24, 1.5), LEY)),
    "leech": lambda: stack((P().arc(16, 16, 12, 150, 400, 2.8).arc(16, 16, 6.6, 100, 330, 2.6), LEY), (P().oval(16, 16, 2.6), LIGHT)),
    "chilling": lambda: stack((P().box(14.8, 2, 17.2, 30, 0.6), ICE), (P().box(14.8, 2, 17.2, 30, 0.6).turn(60), ICE), (P().box(14.8, 2, 17.2, 30, 0.6).turn(-60), ICE), (P().poly(*star(16, 16, 8, 4, 6)), WHITE)),
    "crescendo": lambda: stack((P().box(3, 22, 7.4, 29, 0.6).box(9.4, 18, 13.8, 29, 0.6).box(15.8, 13, 20.2, 29, 0.6), LEY), (P().box(22.2, 3, 28.6, 29, 0.6), FIRE)),
    "second_wind": lambda: stack((P().arc(18, 11, 6, -200, 60, 2.8).line(2.8, (4, 16), (21, 16)).line(2.8, (8, 22), (27, 22)), WINDY), (plus(8, 7, 1.0), LIGHT)),
    "communion": lambda: stack((person(person(P(), 8, 23, 0.95), 24, 23, 0.95), GOLD), (P().poly(*star(16, 9, 9, 2.8, 4)), LIGHT)),
    "afterglow": lambda: stack((heart(), WAX), (halo(14, 2, 190, 350, 16, 17), LIGHT), (P().oval(10.4, 11, 2.4, 1.8), LIGHT)),
    "overflow": lambda: stack((P().poly((6, 10), (26, 10), (23, 22), (18, 25), (18, 28), (22, 30), (10, 30), (14, 28), (14, 25), (9, 22)), GOLD), (smooth(P().oval(16, 9, 10, 4).box(4, 9, 8, 19, 2).box(24, 9, 28, 23, 2), 2), AQUA)),
    "grace": lambda: stack((P().poly(*leaf(16, 27, 22, -125)).poly(*leaf(16, 27, 22, -55)), WHITE), (heart_small(), WAX)),
    "desperation": lambda: stack((halo(13.4, 2, 200, 340, 16, 17), LIGHT), (heart(), ASH), (plus(16, 14.6, 1.5), LIGHT)),
    # ---- wards
    "backlash": lambda: stack((rays(10, 7, 15.6, 2.4), AQUA), (P().poly((9, 10), (15, 7), (14, 14), (9, 17)).poly((17, 7), (23, 10), (22, 16), (18, 13)).poly((10, 19), (15, 16), (15, 24)).poly((17, 16), (22, 18), (17, 24)), WHITE)),
    "circle": lambda: stack((halo(13, 2.4), AQUA), (men([(16, 8.6), (9.4, 19.6), (22.6, 19.6)], 3.6), GOLD)),
    "absorb": lambda: stack((halo(13, 2.4), AQUA), (arrow(arrow(P(), 2, 2, 8, 8, 2.4, 5), 30, 2, 24, 8, 2.4, 5), WAX), (drop(P(), 16, 20, 1.1), LEY)),
    "sanctuary": lambda: stack((P().poly((2, 14), (16, 3), (30, 14)), GOLD), (P().box(4, 14, 8, 27).box(24, 14, 28, 27).box(2, 27, 30, 30), WHITE), (P().poly(*star(16, 20, 6.6, 2.2, 4)), AQUA)),
    # ---- alteration
    "feather": lambda: stack((P().poly(*leaf(6, 27, 28, -48)), WINDY), (P().line(1.2, (3, 30), (22, 9)), WHITE)),
    "shock": lambda: stack((P().box(2, 25, 30, 29.6, 1), EARTHY), (arrow(P(), 16, 1, 16, 14, 3.4, 8), WINDY), (P().line(2.4, (9, 22), (3, 16)).line(2.4, (23, 22), (29, 16)), LIGHT)),
    "stone_fists": lambda: stack((smooth(P().box(6, 8, 25, 23, 4).box(9, 21, 21, 31, 1.4), 3), STEEL), (P().line(1.4, (11.4, 8), (11.4, 15)).line(1.4, (16.2, 8), (16.2, 15)).line(1.4, (21, 8), (21, 15)).line(1.4, (8, 17), (20, 17)), DARK), (rays(3, 12, 17, 1.6, 16, 14, 240), FIRE)),
    "fleet": lambda: stack(boot(), (P().line(2, (1, 8), (7, 8)).line(2, (0.6, 14), (7, 14)).line(2, (2, 20), (7, 20)), WINDY)),
    "spring": lambda: stack((arrow(P(), 10, 30, 10, 14, 3, 8), WINDY), (arrow(P(), 22, 26, 22, 9, 3, 8), LIGHT)),
    # ---- conjuration
    "soul": lambda: stack((P().poly((27, 1), (31, 5), (14, 22), (10, 18)), MINT), (P().line(2.4, (7, 16), (16, 25)).line(2.4, (10, 22), (4, 28)), GOLD), (drop(P(), 25, 24, 1.2), LEY)),
    "drain": lambda: stack((P().poly((27, 1), (31, 5), (14, 22), (10, 18)), MINT), (P().line(2.4, (7, 16), (16, 25)).line(2.4, (10, 22), (4, 28)), GOLD), (drop(P(), 25, 24, 1.2), BLOOD)),
    # ---- anvil and table
    "sparing": lambda: stack((P().poly((3, 21), (8, 14), (24, 14), (29, 21), (26, 28), (6, 28)), STEEL), (P().box(12, 3.4, 22, 6.6, 0.8), LEAF)),
    "bargain": lambda: stack((P().oval(12, 20, 9), GOLD), (P().line(3, (19, 6), (29, 6)), LEAF), (P().oval(12, 20, 4.6), WOOD)),
    "hours": lambda: stack((P().oval(16, 16, 13.4), GOLD), (P().oval(16, 16, 10.4), WHITE), (P().line(2.2, (16, 16), (16, 8.6)).line(2.2, (16, 16), (21.4, 19)), DARK)),
    "yield": lambda: stack((P().oval(11, 12, 8.4), GOLD), (P().oval(21, 20, 8.8), GOLD), (P().box(19.6, 15.6, 22.4, 24.4).box(16.6, 18.6, 25.4, 21.4), LIGHT)),
    "trust": lambda: stack((P().box(5, 4, 27, 25, 1), BREAD), (P().line(1.5, (9, 10), (23, 10)).line(1.5, (9, 14.4), (18, 14.4)), WOOD), (P().oval(21, 23, 6), WAX), (P().poly(*star(21, 23, 4, 1.7, 5)), LIGHT)),
    "temper": lambda: stack(*sword(45), (rays(8, 2.6, 7.4, 1.8, 24, 8), FIRE)),
    "light": lambda: stack((smooth(P().poly((6, 5), (12, 3.4), (16, 7), (20, 3.4), (26, 5), (28, 13), (24, 14), (23.6, 24), (8.4, 24), (8, 14), (4, 13))), STEEL), (P().poly(*leaf(8, 31, 20, -30)), WHITE)),
    "potency": lambda: stack((P().poly((16, 1), (24, 11), (16, 31), (8, 11)), LEY), (P().poly((16, 1), (19, 11), (16, 31), (13, 11)), WHITE), (arrow(P(), 27, 20, 27, 5, 2.4, 6), LIGHT)),
    "twofold": lambda: stack((P().poly((10, 3), (16, 11), (10, 28), (4, 11)), LEY), (P().poly((22, 6), (28, 14), (22, 31), (16, 14)), MINT)),
    "fount": lambda: stack((P().arc(10, 13, 6.4, 180, 360, 2.6).arc(22, 13, 6.4, 180, 360, 2.6).box(14.6, 9, 17.4, 23), LEY), (P().poly((3, 22), (29, 22), (24, 30), (8, 30)), STEEL)),
    "clarity": lambda: stack((smooth(P().poly((2, 16), (9, 9), (16, 7), (23, 9), (30, 16), (23, 23), (16, 25), (9, 23)), 3), WHITE), (P().poly(*star(16, 16, 8, 2.6, 4)), LEY)),
    "parting": lambda: stack((rays(9, 6, 15.4, 2.6), MINT), (wisps((16, 16, 5)), WHITE)),
}



def gem(metal, *more):
    """An enchantment: a cut stone in a gold setting, with its sign on it."""
    return stack((P().poly((10, 1), (22, 1), (31, 10), (31, 22), (22, 31), (10, 31), (1, 22), (1, 10)), GOLD),
                 (P().poly((11, 3.6), (21, 3.6), (28.4, 11), (28.4, 21), (21, 28.4), (11, 28.4), (3.6, 21), (3.6, 11)), metal), *more)


NIGHT = ((10, 12, 30), (30, 34, 70), (70, 80, 130))
ENCHANTMENTS = {
    "emberbrand": lambda: gem(NIGHT, (smooth(P().poly(*flame(16, 25.6, 0.8))), FIRE), (smooth(P().poly(*flame(16, 25.4, 0.4))), LIGHT)),
    "rimebrand": lambda: gem(NIGHT, (P().poly(*star(16, 16, 11, 2.2, 6)), ICE), (P().oval(16, 16, 2.4), WHITE)),
    "stormbrand": lambda: gem(NIGHT, (zigzag(P(), 16, 16, 0.86), STORM)),
    "thirst": lambda: gem(NIGHT, (drop(P(), 16, 18.6, 1.35), BLOOD), (P().oval(13.6, 19.6, 1.3, 2.2), ((150, 40, 40), (250, 150, 130), (255, 220, 210)))),
    "clear_edge": lambda: gem(NIGHT, (P().poly((24.6, 6), (24, 10), (14, 20), (11.6, 17.6), (21, 7)), MINT), (P().line(2, (9, 15.4), (16, 22.4)).line(2, (12, 19.4), (8, 23.6)), WHITE)),
    "briar": lambda: gem(NIGHT, (P().arc(16, 16, 7.6, 0, 360, 2.2), MOSS), (rays(8, 7.4, 12, 2.2), MOSS)),
    "aegis": lambda: gem(NIGHT, (P().poly((8, 8), (16, 6), (24, 8), (23.4, 16.6), (16, 25.4), (8.6, 16.6)), AQUA), (P().poly(*star(16, 14.6, 5.4, 1.6, 4)), WHITE)),
    "ironbound": lambda: gem(NIGHT, (P().box(7, 10, 25, 22, 1), STEEL), (P().oval(9.6, 12.6, 1).oval(22.4, 12.6, 1).oval(9.6, 19.4, 1).oval(22.4, 19.4, 1).box(14.6, 10, 17.4, 22), GOLD)),
    "featherweave": lambda: gem(NIGHT, (P().poly(*leaf(9, 24, 20, -48)), WINDY), (P().line(1, (7.4, 25.6), (20, 12)), WHITE)),
    "evergreen": lambda: gem(NIGHT, (P().poly((16, 5), (23, 15), (9, 15)).poly((16, 10), (25, 22), (7, 22)), LEAF), (P().box(14.6, 22, 17.4, 26), WOOD)),
    "hearthlight": lambda: gem(NIGHT, (P().poly((7, 16), (16, 7), (25, 16)).box(9.4, 16, 22.6, 25), WOOD), (smooth(P().poly(*flame(16, 24.6, 0.42))), FIRE)),
    "wellspring": lambda: gem(NIGHT, (drop(P(), 16, 14, 0.9), LEY), (P().arc(16, 20, 8, 20, 160, 2).arc(16, 20, 4.4, 20, 160, 1.8), AQUA)),
    "clear_mind": lambda: gem(NIGHT, (smooth(P().poly((5, 16), (11, 10.4), (16, 9), (21, 10.4), (27, 16), (21, 21.6), (16, 23), (11, 21.6)), 3), WHITE), (P().oval(16, 16, 4), LEY), (P().oval(16, 16, 1.7), DARK)),
}
TOILS = {
    "nails": lambda: stack((P().poly((5, 4), (13, 4), (13, 7), (10.4, 7), (9, 28), (7.6, 7), (5, 7)).poly((18, 8), (27, 8), (27, 11), (24, 11), (22.5, 30), (21, 11), (18, 11)), STEEL)),
    "weapons": lambda: stack(*sword(45), *sword(-45)),
    "armour": lambda: stack((smooth(P().poly((6, 5), (12, 3.4), (16, 7), (20, 3.4), (26, 5), (29, 14), (24, 15), (23.6, 28), (8.4, 28), (8, 15), (3, 14))), STEEL), (P().line(1.4, (16, 9), (16, 27)), GOLD)),
    "tools": lambda: stack((P().box(14.6, 9, 17.4, 30, 1).turn(38), WOOD), (P().poly((8, 5), (24, 5), (24, 11.6), (13, 11.6), (8, 8)).turn(38), STEEL)),
    "lamps": lambda: stack((P().arc(16, 7, 4, 180, 360, 1.8), GOLD), (P().poly((8, 11), (12, 6.6), (20, 6.6), (24, 11)).box(8, 26, 24, 29.4, 0.8), GOLD), (P().box(9.4, 11, 22.6, 26), LEY), (P().poly(*star(16, 18.4, 6, 1.8, 4)), WHITE)),
    "charms": lambda: stack((P().arc(16, 8, 9, -190, 10, 1.6), HIDE), (P().oval(16, 20, 9.4), GOLD), (P().oval(16, 20, 6.4), DARK), (P().poly(*star(16, 20, 5.8, 1.8, 6)), AQUA)),
    "wardstones": lambda: stack((P().poly((8, 30), (6, 9), (12, 2), (21, 3), (26, 10), (24, 30)), ASH), (P().line(2, (16, 8), (16, 24)).line(2, (16, 10), (21, 14.4), (16, 17.6)).line(2, (16, 17.6), (11, 22)), AQUA)),
    "enchanted_goods": lambda: stack((P().poly((8, 4), (24, 4), (22, 15), (18, 18), (18, 25), (23, 29), (9, 29), (14, 25), (14, 18), (10, 15)), GOLD), (P().poly(*star(16, 10, 5.4, 1.8, 4)), LEY), (P().poly(*star(27, 20, 4.4, 1.4, 4)), WHITE)),
}


def heart_small():
    p = heart()
    out = P()
    out.im.paste(p.im.resize((S // 2, S // 2), Image.BICUBIC), (S // 4, S // 16))
    return out


EMBLEMS = {
    # ---- the last meal
    **{f"meal_{name}": draw for name, draw in MEALS.items()},
    # ---- war
    **{f"crest_{n}": (lambda n=n: crest(n)) for n in H.LIVERIES},
    "battle": lambda: stack(*sword(45), *sword(-45)),
    "battle_foe": lambda: stack(*[(p, WAX if m is STEEL else ASH) for t in (45, -45) for p, m in sword(t)]),
    "host": lambda: stack((P().poly((18, 11), (31, 28), (7, 28)), HIDE), (P().poly((18, 18), (22.4, 28), (14.6, 28)), ((22, 12, 8), (44, 26, 16), (70, 44, 28))),
                          (P().box(5, 2, 7, 29, 0.8), WOOD), (P().poly((7, 3), (21, 4.6), (17, 8.6), (21, 13), (7, 13.6)), WAX)),
    "foot": lambda: stack((P().line(1.8, (25, 30), (25, 8)).poly((25, 0.6), (27.8, 8), (25, 10), (22.2, 8)), STEEL), (P().poly((3, 8), (21, 8), (21, 18), (17.6, 24.4), (12, 29), (6.4, 24.4), (3, 18)), WOOD),
                          (P().oval(12, 16, 3.4), STEEL)),
    "horse": lambda: stack((horse_head(), GOLD), (P().oval(11, 11.4, 1.1).oval(4.6, 20.4, 0.7).line(1.3, (15.4, 6.8), (21, 10.6), (23.6, 16.4), (24, 24)), ((20, 12, 8), (40, 26, 16), (60, 40, 26)))),
    "follow": lambda: stack((shaft(P(), 16, 14, 16, 7.4, 2.4, 6), WAX), (person(P(), 16, 25, 1.0), GOLD), (men([(6.4, 27), (25.6, 27)], 2.8), STEEL)),
    "hold": lambda: stack((P().box(14.6, 3, 17, 27, 0.8), WOOD), (P().poly((17, 4), (29, 6), (25, 10), (29, 14.6), (17, 15)), WAX), (P().box(4, 26, 28, 29.4, 1.4), STEEL)),
    "charge": lambda: stack((P().poly((16, 2), (28, 13), (28, 18.4), (16, 8.4), (4, 18.4), (4, 13)), FIRE), (P().poly((16, 14), (28, 25), (28, 30.4), (16, 20.4), (4, 30.4), (4, 25)), WAX)),
    "retreat": lambda: stack((P().arc(17, 13, 8, -180, 0, 3.4).line(3.4, (25, 13), (25, 27)).box(7.3, 12, 10.7, 19), WHITE), (P().poly((9, 28.4), (2, 17.6), (16, 17.6)), WHITE)),
    "horn": lambda: war_horn(),
    "line": lambda: stack((men([(4.6 + 5.7 * i, 12) for i in range(5)]), GOLD), (men([(4.6 + 5.7 * i, 20) for i in range(5)]), STEEL)),
    "wall": lambda: stack((P().poly(*[(x, y) for x, y in ((2, 8), (30, 8), (30, 20), (2, 20))]), WOOD), (men([(6 + 6.6 * i, 14) for i in range(4)], 1.7), STEEL), (P().box(8.6, 8, 9.6, 20).box(15.3, 8, 16.3, 20).box(22, 8, 23, 20), ((30, 18, 10), (60, 38, 22), (90, 60, 36))),
                          (men([(6 + 6.6 * i, 25) for i in range(4)], 2.6), GOLD)),
    "loose": lambda: stack((men([(5, 8), (16, 6), (27, 9), (10, 16), (22, 16), (5, 25), (16, 26), (27, 24)], 2.4), GOLD)),
    "wedge": lambda: stack((men([(16, 5)], 3), WAX), (men([(12, 12), (20, 12), (8, 19), (16, 19), (24, 19), (4, 26), (12, 26), (20, 26), (28, 26)], 2.6), GOLD)),
    "fire": lambda: stack((shaft(shaft(shaft(P(), 3, 29, 11, 15), 11, 30, 19, 14), 19, 30, 27, 14), STEEL), (P().poly((3, 5), (5, 2), (30, 2), (28, 5)), WAX)),
    "cease": lambda: stack((shaft(P(), 7, 27, 22, 9, 2, 6), STEEL), (P().line(3.4, (6, 7), (26, 27)), WAX)),
    "delegate": lambda: stack((P().line(4.6, (7, 26), (25, 8)), WAX), (P().line(5.4, (6, 27), (8.4, 24.6)).line(5.4, (23.6, 9.4), (26, 7)), GOLD), (men([(12, 21), (16, 17), (20, 13)], 0.9), LIGHT)),
    # ---- deeds and news
    "quest": lambda: stack((P().poly((16, 2), (24, 16), (16, 30), (8, 16)), GOLD), (P().poly((16, 8), (20.6, 16), (16, 24), (11.4, 16)), WAX)),
    "side": lambda: stack((P().poly((16, 3), (23, 16), (16, 29), (9, 16)), STEEL), (P().poly((16, 9), (19.8, 16), (16, 23), (12.2, 16)), LEY)),
    "done": lambda: stack((P().oval(16, 16, 12.4), WAX), (P().line(3.4, (9.6, 16.4), (14.2, 21), (22.6, 11)), LIGHT)),
    "skill": lambda: stack((P().poly((16, 3), (27, 15), (20.4, 15), (20.4, 28), (11.6, 28), (11.6, 15), (5, 15)), GOLD)),
    "triumph": lambda: stack((wreath(), GOLD), (P().poly((16, 7), (21, 16), (16, 25), (11, 16)), WAX)),
    "level": lambda: stack((P().poly(*star(16, 16, 14, 5.4, 5)), GOLD)),
    "perk": lambda: stack((P().poly(*star(16, 16, 14.4, 4, 4)), LEY), (P().poly(*star(16, 16, 8, 3.4, 4, 45)), LIGHT)),
    "coin": lambda: stack((P().oval(12, 20, 8.6), GOLD), (P().oval(20, 12.4, 8.8), GOLD),
                          (P().poly((15.6, 15.6), (15, 9.4), (17.8, 12), (20, 8.4), (22.2, 12), (25, 9.4), (24.4, 15.6)), ((92, 58, 20), (130, 88, 32), (226, 186, 100)))),
    "spell": lambda: stack((smooth(P().poly(*flame())), LEY), (smooth(P().poly(*flame(16, 28.6, 0.5))), LIGHT)),
    "company": lambda: stack((person(person(P(), 9, 21, 0.95), 23, 21, 0.95), STEEL), (person(P(), 16, 23, 1.2), GOLD)),
    "place": lambda: stack((tower(tower(P(), 11.6, 9, 8.8, 19), 4, 17, 6, 11), GOLD), (tower(P(), 22, 17, 6, 11), GOLD), (P().box(13.8, 20, 18.2, 28, 2.2), ((30, 18, 8), (60, 38, 18), (90, 60, 30)))),
    "work": lambda: stack((P().box(6, 5, 26, 27, 1), BREAD), (P().line(1.4, (10, 11), (22, 11)).line(1.4, (10, 15), (22, 15)).line(1.4, (10, 19), (17, 19)), WOOD), (P().oval(21.6, 23.4, 4), WAX)),
    "lost": lambda: stack((P().oval(16, 13, 9.4, 9).box(11.4, 19, 20.6, 27, 1.4), WHITE), (P().oval(12.2, 13.6, 2.7).oval(19.8, 13.6, 2.7).poly((16, 16.4), (17.6, 19.6), (14.4, 19.6)).box(13.4, 22.6, 14.4, 27).box(17.4, 22.6, 18.4, 27), ((18, 12, 12), (34, 24, 22), (50, 36, 32)))),
    "hint": lambda: stack((P().oval(16, 16, 12.4), LEY), (P().oval(16, 9.4, 2).box(14.3, 13, 17.7, 23.4, 1.4), WHITE)),
    "order": lambda: stack((P().box(8, 3, 10.4, 30, 1), WOOD), (smooth(P().poly((10, 5), (27, 6), (22.4, 11.6), (27, 18), (10, 18)), 3), WAX)),
    # ---- standing
    "crown": lambda: stack((crown(-1), GOLD), (P().oval(16, 20, 2.2).oval(9.4, 20.4, 1.5).oval(22.6, 20.4, 1.5), CLOTH)),
    "realm": lambda: stack((shield(), WAX), (crown_small(), GOLD)),
    "influence": lambda: stack((P().poly((12.6, 18), (19.4, 18), (21, 26), (11, 26)), WAX), (smooth(P().oval(16, 26, 11, 4), 3), WAX), (P().box(13.4, 9, 18.6, 19, 1.2).oval(16, 6.6, 4.4), GOLD)),
    "honour": lambda: stack((P().poly((10, 18), (6, 30), (11.4, 27.6), (14, 31), (16, 20)).poly((22, 18), (26, 30), (20.6, 27.6), (18, 31), (16, 20)), CLOTH), (P().poly(*star(16, 12.6, 12, 9.4, 10)), GOLD), (P().oval(16, 12.6, 6), LIGHT)),
    "honour_lost": lambda: stack((P().poly((10, 18), (6, 30), (11.4, 27.6), (14, 31), (16, 20)).poly((22, 18), (26, 30), (20.6, 27.6), (18, 31), (16, 20)), ASH), (P().poly(*star(16, 12.6, 12, 9.4, 10)), RUSTY),
                                 (P().line(1.7, (17, 1), (13.4, 8), (18.4, 12), (14, 18), (16.4, 25)), ((8, 6, 6), (22, 16, 14), (40, 30, 26)))),
    "favour": lambda: stack((person(P(), 12.6, 23, 1.6), GOLD), (P().poly((25, 3), (31, 10.6), (27.4, 10.6), (27.4, 19), (22.6, 19), (22.6, 10.6), (19, 10.6)), LEAF)),
    "slight": lambda: stack((person(P(), 12.6, 23, 1.6), ASH), (P().poly((25, 19), (31, 11.4), (27.4, 11.4), (27.4, 3), (22.6, 3), (22.6, 11.4), (19, 11.4)), WAX)),
    "approve": lambda: stack((heart(), WAX), (P().box(14.6, 10, 17.4, 21, 0.8).box(10.6, 14, 21.4, 16.8, 0.8), LIGHT)),
    "disapprove": lambda: stack((heart(), ASH), (P().box(10.6, 14, 21.4, 16.8, 0.8), WAX)),
    "won": lambda: stack((smooth(P().oval(16, 13.6, 13, 9.4).poly((8, 18), (17, 21), (6, 29))), BREAD), (P().line(2.8, (10.6, 14), (14.6, 18), (21.6, 9.6)), LEAF)),
    "unmoved": lambda: stack((smooth(P().oval(16, 13.6, 13, 9.4).poly((8, 18), (17, 21), (6, 29))), ASH), (P().line(2.6, (11.6, 9.4), (20.4, 18)).line(2.6, (20.4, 9.4), (11.6, 18)), WAX)),
    "tax": lambda: stack((P().box(4, 13, 28, 27, 1.4), WOOD), (smooth(P().oval(16, 13, 12, 7).box(4, 13, 28, 15), 2), WOOD), (P().box(8, 7, 10, 27).box(22, 7, 24, 27).box(14, 13, 18, 19, 0.8), GOLD)),
    # ---- places
    "village": lambda: stack((P().box(8, 15, 24, 27), BREAD), (P().poly((4.6, 17), (16, 5), (27.4, 17)), WOOD), (P().box(13.6, 19, 18.4, 27, 0.5), WOOD)),
    "town": lambda: stack((P().box(4, 16, 14, 27).box(18, 14, 28, 27), BREAD), (P().poly((2.6, 17.6), (9, 9), (15.4, 17.6)).poly((16.6, 15.6), (23, 7), (29.4, 15.6)), WAX), (tower(P(), 12.4, 12, 7.2, 15), GOLD)),
    "castle": lambda: stack((tower(tower(P(), 5, 11, 6.6, 17), 20.4, 11, 6.6, 17), STEEL), (tower(P(), 10.8, 15, 10.4, 13), STEEL), (P().box(13.6, 21, 18.4, 28, 2.4), ((20, 18, 20), (40, 38, 42), (66, 62, 66)))),
    "stash": lambda: stack((P().box(4, 14, 28, 27, 1.4), WOOD), (P().box(4, 6, 28, 13, 2.4), WOOD), (P().box(7, 6, 9.6, 27).box(22.4, 6, 25, 27).box(4, 12.6, 28, 14.6), STEEL), (P().box(13.6, 11, 18.4, 18, 0.8), GOLD)),
    "road": lambda: stack((P().box(14.4, 3, 17.6, 30, 0.8), WOOD), (P().poly((6, 5), (23, 5), (28, 9), (23, 13), (6, 13)), BREAD), (P().poly((26, 15), (10, 15), (5, 19), (10, 23), (26, 23)), BREAD)),
    "bounty": lambda: stack((P().box(5, 3, 27, 29, 1), BREAD), (person(P(), 16, 18.6, 1.15), WOOD), (P().line(1.6, (9.6, 26.4), (22.4, 26.4)), WAX)),
    "wolf": lambda: stack((P().poly((4, 3), (12, 9), (20, 9), (28, 3), (28, 15), (24, 22), (19, 25), (16, 30), (13, 25), (8, 22), (4, 15)), ASH),
                          (P().poly((10.4, 22), (16, 13), (21.6, 22), (18, 25), (16, 28.6), (14, 25)), WHITE), (P().oval(10.4, 15.4, 1.8, 1.4).oval(21.6, 15.4, 1.8, 1.4), LIGHT), (P().oval(16, 27, 2, 1.6), ((10, 8, 8), (26, 22, 22), (50, 44, 44)))),
    "letter": lambda: stack((P().box(2.6, 7, 29.4, 26, 1), WHITE), (P().line(1.3, (3.6, 8.4), (16, 18), (28.4, 8.4)), WOOD), (P().oval(16, 18, 4.4), WAX)),
    "lantern": lambda: stack((P().arc(16, 8, 4.4, 180, 360, 1.8), STEEL), (P().poly((9, 11.4), (12, 6.6), (20, 6.6), (23, 11.4)).box(8, 26, 24, 29.4, 0.8), STEEL), (P().box(9.6, 11.4, 22.4, 26), FIRE), (P().oval(16, 19.6, 3, 4.6), LIGHT), (P().box(9, 11.4, 10.8, 26).box(21.2, 11.4, 23, 26), STEEL)),
    # ---- a crown of one's own
    "throne": lambda: stack((P().box(8, 3, 24, 22, 1.4).box(5, 17, 9, 29, 0.8).box(23, 17, 27, 29, 0.8), GOLD), (P().box(10.6, 7, 21.4, 19, 1).box(7, 19, 25, 24, 1), WAX), (P().poly(*star(16, 2.6, 3.4, 1.4, 4)), WHITE)),
    "law": lambda: stack((P().box(6, 6, 24, 27, 1), BREAD), (P().oval(6, 8, 3, 3.4).oval(24, 27, 3, 3), BREAD), (P().line(1.4, (10, 12), (20, 12)).line(1.4, (10, 16), (20, 16)), WOOD), (P().oval(22, 21, 4.6), WAX)),
    "wedding": lambda: stack((P().arc(11.4, 19, 7, 0, 360, 3), GOLD), (P().arc(20.6, 19, 7, 0, 360, 3), STEEL), (P().poly(*star(16, 6.4, 5, 1.7, 4)), LIGHT)),
    "accept": lambda: stack((P().line(4.4, (5, 17), (12.4, 25), (27, 7)), LEAF)),
    "refuse": lambda: stack((P().line(4.4, (8, 8), (24, 24)).line(4.4, (24, 8), (8, 24)), WAX)),
    "law_serfdom": lambda: stack((P().arc(16, 8, 5, 0, 360, 3), STEEL), (P().line(1.6, (6, 30), (6, 15)).line(1.6, (26, 30), (26, 15)).line(1.6, (16, 30), (16, 14)), BREAD), (P().poly(*leaf(6, 18, 9, -90)).poly(*leaf(16, 17, 9, -90)).poly(*leaf(26, 18, 9, -90)), BREAD)),
    "law_free_towns": lambda: stack((P().box(3, 13, 12, 29, 0.8).box(20, 13, 29, 29, 0.8).box(11, 8, 21, 29, 0.8), STEEL), (P().poly((2, 13), (7.5, 6), (13, 13)).poly((19, 13), (24.5, 6), (30, 13)).poly((10, 8), (16, 1), (22, 8)), WAX), (P().box(13.4, 19, 18.6, 29, 2), GOLD)),
    "law_great_levy": lambda: stack((men([(6, 25), (13, 25), (20, 25), (27, 25)], 2.8), GOLD), (P().line(1.6, (6, 20), (6, 3)).line(1.6, (13, 20), (13, 3)).line(1.6, (20, 20), (20, 3)).line(1.6, (27, 20), (27, 3)), STEEL)),
    "law_sworn_shields": lambda: stack((shield(), GOLD), *sword(0, 0.8, 0.8)),
    "law_iron_hand": lambda: stack((P().box(8, 17, 24, 30, 1.6), STEEL), (P().box(7, 7, 11, 18, 1.6).box(12, 5, 16, 18, 1.6).box(17, 5, 21, 18, 1.6).box(22, 8, 26, 18, 1.6), STEEL), (P().box(8, 23, 24, 25.4), WAX)),
    "law_old_rights": lambda: stack((P().box(14.8, 4, 17.2, 27).box(9, 26, 23, 29, 1).box(4, 6.4, 28, 8.6, 0.6), GOLD), (P().poly((1.6, 19), (10.4, 19), (8.4, 23), (3.6, 23)).poly((21.6, 19), (30.4, 19), (28.4, 23), (23.6, 23)), GOLD), (P().line(1, (6, 8), (2.6, 19)).line(1, (6, 8), (9.4, 19)).line(1, (26, 8), (22.6, 19)).line(1, (26, 8), (29.4, 19)), STEEL)),
    "law_crown_tolls": lambda: stack((P().box(3, 6, 8, 30, 0.8), STEEL), (P().box(6, 11, 31, 15, 0.8), WAX), (P().box(12, 11, 16, 15).box(21, 11, 25, 15), WHITE), (P().oval(20, 24, 5), GOLD)),
    "law_open_roads": lambda: stack((P().poly((13, 4), (19, 4), (29, 29), (3, 29)), BREAD), (P().box(15.2, 6, 16.8, 10).box(15, 13, 17, 18).box(14.6, 22, 17.4, 28), WOOD), (P().poly(*star(25, 8, 5, 1.7, 4)), GOLD)),
    "law_licensed_craft": lambda: stack((P().box(5, 4, 23, 27, 1), BREAD), (P().line(1.3, (9, 9), (19, 9)).line(1.3, (9, 13), (19, 13)), WOOD), (P().poly(*star(21, 21, 9, 3, 4)), LEY)),
    "law_witch_hunts": lambda: stack((P().line(3, (4, 29), (28, 23)).line(3, (4, 23), (28, 29)), WOOD), (smooth(P().poly(*flame(16, 25, 0.9))), FIRE), (P().box(15, 6, 17, 24, 0.6), WOOD)),
    # ---- magic of a whole realm
    "aether": lambda: stack((P().poly((16, 1), (24, 11), (16, 31), (8, 11)), LEY), (P().poly((16, 4), (19.6, 11), (16, 17), (12.4, 11)), WHITE)),
    "rite": lambda: stack((P().arc(16, 16, 13, 0, 360, 2.4), LEY), (P().poly(*star(16, 16, 11, 3.4, 4)), LEY), (P().oval(16, 16, 2.6), WHITE)),
    "rite_ward": lambda: stack((shield(), ICE), (P().poly(*star(16, 14.6, 8, 2.4, 4)), WHITE)),
    "rite_bounty": lambda: stack((P().poly(*star(16, 9, 8.6, 3.6, 8)), GOLD), (P().line(1.6, (9, 30), (9, 19)).line(1.6, (16, 30), (16, 18)).line(1.6, (23, 30), (23, 19)), BREAD),
                                 (P().poly(*leaf(9, 27, 11, -110)).poly(*leaf(16, 27, 12, -90)).poly(*leaf(23, 27, 11, -70)), BREAD)),
    "rite_blight": lambda: stack((P().line(1.6, (9, 30), (12, 16)).line(1.6, (20, 30), (17, 14)), WOOD), (P().poly(*leaf(12, 17, 11, 160)).poly(*leaf(17, 15, 11, 24)).poly(*leaf(18, 23, 9, 40)), ASH),
                                 (P().oval(16, 8, 5.4, 4.6).box(13, 10, 19, 14.6, 0.8), WHITE), (P().oval(13.8, 8, 1.5).oval(18.2, 8, 1.5), DOOR)),
    "contract": lambda: stack((P().box(7, 5, 25, 27, 1), BREAD), (P().oval(16, 19, 5), WAX), (P().line(1.4, (10.4, 10), (21.6, 10)), WOOD)),
    "delve": lambda: stack((P().poly((2, 27), (6, 14), (11, 8), (16, 6), (21, 8), (26, 14), (30, 27)), ((38, 44, 26), (70, 82, 44), (112, 124, 68))), (P().box(8.6, 12.6, 23.4, 27).box(7.4, 11, 24.6, 14.4), STEEL),
                           (P().poly((11.6, 27), (11.6, 18.6), (13.4, 16), (18.6, 16), (20.4, 18.6), (20.4, 27)), ((8, 6, 10), (16, 12, 18), (28, 22, 30))), (P().box(13, 24.4, 19, 27).box(14.6, 21.4, 19, 24.6), STEEL)),
    "rift": lambda: stack((P().poly((16, 1), (20, 9), (31, 16), (20, 23), (16, 31), (12, 23), (1, 16), (12, 9)), ((14, 16, 40), (40, 46, 96), (90, 104, 170))), (P().poly((18, 3), (15.4, 11), (20.6, 14.6), (15.6, 20), (17.4, 29), (12, 20.4), (15.2, 15.4), (11.4, 11)), LEY)),
    "camp": lambda: stack((P().poly((16, 6), (28, 27), (4, 27)), HIDE), (P().poly((16, 14), (20.4, 27), (11.6, 27)), ((22, 12, 8), (44, 26, 16), (70, 44, 28)))),
    "vault": lambda: stack((P().oval(16, 16, 12.6), ASH), (P().poly((9.4, 22), (11, 11.4), (13.6, 8.6), (18.4, 8.6), (21, 11.4), (22.6, 22)).oval(16, 23.4, 2), LEY)),
    "rider": lambda: stack((P().box(10, 4, 12, 29, 0.8), WOOD), (P().poly((12, 5), (26, 7), (21, 11.6), (26, 17), (12, 18)), CLOTH)),
    "you": lambda: stack((P().poly((16, 3), (26, 27), (16, 21), (6, 27)), WHITE)),
    # ---- skills
    "one_handed": lambda: stack(*sword(45)),
    "two_handed": lambda: stack(*sword(0, 1.5, 0.9)),
    "shield": lambda: stack((shield(), STEEL), (P().box(14.4, 5, 17.6, 26, 0.6).box(8, 12, 24, 15, 0.6), GOLD)),
    "archery": lambda: stack((P().arc(7, 16, 15, -62, 62, 2.6), WOOD), (P().line(0.8, (14, 3), (14, 29)), WHITE), (P().line(1.5, (5, 16), (27, 16)).poly((30.6, 16), (25.4, 12.6), (25.4, 19.4)), STEEL)),
    "evocation": lambda: stack((smooth(P().poly(*flame())), FIRE), (smooth(P().poly(*flame(16, 28.6, 0.5))), LIGHT)),
    "restoration": lambda: stack((P().poly(*star(16, 13, 12.6, 3.4, 4)), LIGHT), (smooth(P().poly((4, 21), (9, 20), (16, 24), (23, 20), (28, 21), (22, 29), (10, 29))), GOLD)),
    # ---- attributes
    "might": lambda: stack((P().box(14.4, 12, 17.6, 30, 1), WOOD), (P().box(6, 4, 26, 14, 1.6), STEEL)),
    "finesse": lambda: stack((P().poly(*leaf(6, 27, 27, -48)), WHITE), (P().line(1.2, (4, 29), (22, 9)), GOLD)),
    "endurance": lambda: stack((P().box(13.6, 16, 18.4, 30, 0.8), WOOD), (smooth(P().oval(16, 10, 8.4).oval(9.4, 14, 6).oval(22.6, 14, 6)), LEAF)),
    "intellect": lambda: stack((P().poly((3, 7), (15.4, 9.6), (15.4, 27), (3, 24)).poly((29, 7), (16.6, 9.6), (16.6, 27), (29, 24)), BREAD), (P().line(1, (6, 12), (12.6, 13.4)).line(1, (6, 16), (12.6, 17.4)).line(1, (26, 12), (19.4, 13.4)).line(1, (26, 16), (19.4, 17.4)), WOOD)),
    "will": lambda: stack((smooth(P().poly((2, 16), (9, 9), (16, 7), (23, 9), (30, 16), (23, 23), (16, 25), (9, 23)), 3), WHITE), (P().oval(16, 16, 6), LEY), (P().oval(16, 16, 2.6), ASH)),
    "presence": lambda: stack((crown(), GOLD), (P().oval(16, 21, 1.8).oval(9.6, 21, 1.3).oval(22.4, 21, 1.3), WAX)),
    # ---- spells
    "firebolt": lambda: stack((smooth(P().poly((30, 2), (26, 13), (27.4, 19), (22, 28), (12, 30), (4, 24), (3.4, 15), (9, 8.6), (13, 9.6), (20, 5))), FIRE), (P().oval(12.4, 20, 5.6), LIGHT)),
    "frost_lance": lambda: stack((P().poly((29.6, 2.4), (25, 12.4), (8, 28), (4, 28), (4, 24), (19.6, 7)), ICE), (P().poly((13, 8), (14.6, 13), (9.4, 15.6)).poly((24, 19), (19, 17.4), (16.4, 22.6)), ICE)),
    "mend": lambda: stack((P().poly(*star(16, 16, 14.6, 4.4, 4)), LIGHT), (P().box(14, 9, 18, 23, 1).box(9, 14, 23, 18, 1), GOLD)),
    **MAGIC,
    **{f"boon/{name}": draw for name, draw in BOONS.items()},
    **{f"enchantment/{name}": draw for name, draw in ENCHANTMENTS.items()},
    **{f"toil/{name}": draw for name, draw in TOILS.items()},
    # ---- goods
    "grain": lambda: stack((P().line(1.4, (16, 30), (16, 8)), BREAD), (np_ears(), BREAD)),
    "cheese": lambda: stack((P().poly((3, 21), (24, 8), (29, 14), (29, 25), (3, 27)), CHEESE), (P().oval(12, 22.6, 2.2, 1.8).oval(21, 19.6, 2.6, 2.2).oval(25, 13, 1.4), ((120, 74, 10), (170, 116, 26), (214, 160, 52)))),
    "ale": lambda: stack((P().arc(23, 17.6, 5.4, -90, 90, 2.6), WOOD), (P().box(7, 9, 23, 28, 1.6), WOOD), (P().box(6.4, 13, 23.6, 15).box(6.4, 23, 23.6, 25), STEEL), (smooth(P().oval(10, 8, 3.6).oval(15, 6.6, 4).oval(20.4, 8, 3.6)), WHITE)),
    "salt": lambda: stack((P().poly((4, 27), (10, 17), (16, 12), (23, 18), (28, 27)), WHITE), (P().poly(*star(23, 8, 5, 1.6, 4)), WHITE)),
    "wine": lambda: stack((P().poly((13.6, 3), (18.4, 3), (18.4, 10), (22.6, 14.6), (22.6, 29), (9.4, 29), (9.4, 14.6), (13.6, 10)), WINE), (P().box(9.4, 18, 22.6, 25), BREAD), (P().box(13, 2, 19, 5, 0.8), WAX)),
    "cloth": lambda: stack((P().box(4, 8, 28, 16, 3.6), CLOTH), (P().box(4, 17, 28, 26, 3.6), WINE), (P().oval(6.6, 12, 2, 3).oval(6.6, 21.4, 2, 3.4), BREAD)),
    "leather": lambda: stack((smooth(P().poly((9, 3), (12.4, 7), (19.6, 7), (23, 3), (28, 8), (24.4, 13), (24.4, 21), (28.6, 26), (23.4, 29.6), (19, 25.6), (13, 25.6), (8.6, 29.6), (3.4, 26), (7.6, 21), (7.6, 13), (4, 8)), 3), HIDE)),
    "tools": lambda: stack((P().box(14.6, 9, 17.4, 30, 1).turn(38), WOOD), (P().poly((8, 5), (24, 5), (24, 11.6), (13, 11.6), (8, 8)).turn(38), STEEL)),
    "herbs": lambda: stack((P().line(1.6, (16, 30), (16, 8)), LEAF), (P().poly(*leaf(16, 25, 12, -150)).poly(*leaf(16, 25, 12, -30)).poly(*leaf(16, 18, 11, -146)).poly(*leaf(16, 18, 11, -34)).poly(*leaf(16, 12, 10, -90)), LEAF)),
    "spices": lambda: stack((smooth(P().oval(16, 16, 9.6, 6)), SPICE), (P().poly((3.6, 17), (28.4, 17), (24, 26), (19, 28), (13, 28), (8, 26)), WOOD)),
    # ---- what stands in a holding
    **BUILDINGS,
    "holding": lambda: stack((P().box(4, 3, 28, 29, 1), BREAD), (P().line(1.6, (8, 24), (8, 14), (16, 7), (24, 14), (24, 24), (8, 24)).line(1.4, (14, 24), (14, 18), (18, 18), (18, 24)), CLOTH)),
    "timber": lambda: stack((P().box(3, 18, 26, 25, 1).box(6, 10, 29, 17, 1), WOOD), (P().oval(26, 21.5, 3.4).oval(28, 13.5, 3.4), BREAD), (P().oval(26, 21.5, 1.4).oval(28, 13.5, 1.4), WOOD)),
    "stone": lambda: stack((P().box(2.4, 18, 15, 27, 1).box(17, 18, 29.6, 27, 1).box(9.6, 7, 22.4, 16, 1), STEEL)),
    "weapons": lambda: stack((P().line(1.8, (8, 30), (8, 8)).line(1.8, (24, 30), (24, 8)), WOOD), (P().poly((8, 0.8), (11, 8), (8, 11), (5, 8)).poly((24, 0.8), (27, 8), (24, 11), (21, 8)), STEEL), *sword(0, 1.2, 0.8)),
    # ---- what a building or an order changes
    "boon_prosperity": lambda: stack((P().box(3, 20, 9, 29, 0.8).box(12.6, 14, 18.6, 29, 0.8).box(22.2, 7, 28.2, 29, 0.8), GOLD)),
    "boon_aether": lambda: stack((P().poly((16, 1), (24, 11), (16, 31), (8, 11)), LEY), (P().poly((16, 4), (19.6, 11), (16, 17), (12.4, 11)), WHITE)),
    "boon_loyalty": lambda: stack((heart(), WAX)),
    "boon_security": lambda: stack((shield(), STEEL)),
    "boon_harvest": lambda: stack((P().line(1.4, (16, 30), (16, 8)), BREAD), (np_ears(), BREAD)),
    "boon_craft": lambda: stack((P().box(14.6, 9, 17.4, 30, 1).turn(38), WOOD), (P().poly((8, 5), (24, 5), (24, 11.6), (13, 11.6), (8, 8)).turn(38), STEEL)),
    "boon_dues": lambda: stack((P().oval(16, 16, 12.4), GOLD), (P().poly((10, 20), (9, 11.4), (13, 15), (16, 9.6), (19, 15), (23, 11.4), (22, 20)), ((92, 58, 20), (130, 88, 32), (226, 186, 100)))),
    "boon_garrison": lambda: stack((person(P(), 16, 23, 1.5), STEEL), (P().box(9.6, 8.4, 22.4, 10.6, 0.6).poly((10.6, 9), (12, 4), (16, 1.6), (20, 4), (21.4, 9)), GOLD)),
    "boon_room": lambda: stack((P().box(3, 9, 5.6, 28, 0.8).box(26.4, 15, 29, 28, 0.8).box(4, 20, 28, 24.4, 0.6), WOOD), (P().box(5.6, 14, 13, 20, 2), WHITE), (P().box(12, 15, 27, 20.6, 1.6), WAX)),
    # ---- odds and ends
    "forged": lambda: stack((P().poly((3, 17), (28, 17), (30, 20), (21, 23), (20, 26), (24, 30), (8, 30), (12, 26), (11, 22.6), (4, 21)), STEEL), (P().line(2.4, (10, 13), (22, 5)), WOOD), (P().poly((19, 1), (24.4, 0.6), (28, 7), (26, 12), (22.6, 12.6)), STEEL), (P().poly(*star(8, 11.6, 5, 1.6, 4)), LIGHT)),
    "purse": lambda: stack((smooth(P().poly((11, 10), (21, 10), (27, 20), (25, 28), (16, 30), (7, 28), (5, 20))), HIDE), (smooth(P().poly((9, 3), (16, 6), (23, 3), (20.6, 9.6), (11.4, 9.6)), 3), HIDE), (P().box(10.4, 9, 21.6, 11.4, 1), GOLD)),
    "mana": lambda: stack((P().poly((16, 1.6), (23, 11), (21, 25), (16, 30.4), (11, 25), (9, 11)), LEY)),
    "heart": lambda: stack((smooth(P().oval(10.4, 11.6, 6.6).oval(21.6, 11.6, 6.6).poly((4.4, 14), (27.6, 14), (16, 29)), 4), WAX)),
    "breath": lambda: stack((P().arc(18, 11, 5, -200, 60, 2.8).line(2.8, (3, 16.4), (20, 16.4)).arc(13, 23.6, 3.6, -60, 130, 2.6).line(2.6, (6, 20.8), (14.4, 20.4)), LEAF)),
    "wanted": lambda: stack((P().arc(9.6, 18.6, 6, 0, 360, 3.4), STEEL), (P().arc(22.4, 18.6, 6, 0, 360, 3.4), STEEL), (P().line(2.6, (12, 9), (16, 5.6), (20, 9)), STEEL), (P().box(7, 10.4, 12.2, 15.4, 1).box(19.8, 10.4, 25, 15.4, 1), WAX)),
    "talk": lambda: stack((smooth(P().oval(16, 13.6, 13, 9.4).poly((8, 18), (17, 21), (6, 29))), BREAD), (P().oval(10.4, 13.6, 1.6).oval(16, 13.6, 1.6).oval(21.6, 13.6, 1.6), WOOD)),
    "look": lambda: stack((P().line(4, (20, 20), (28, 28)), WOOD), (P().oval(13, 13, 10), GOLD), (P().oval(13, 13, 7), LEY)),
    "pack": lambda: stack((P().arc(16, 9, 5, 180, 360, 2.2), HIDE), (smooth(P().box(6, 9, 26, 28, 4), 3), HIDE), (P().box(9, 18, 23, 26, 2), HIDE), (P().box(14.6, 16, 17.4, 21, 0.8), GOLD)),
}


def np_ears():
    p = P()
    for i in range(5):
        y = 24 - i * 3.8
        p.poly(*leaf(16, y, 7.6, -50)).poly(*leaf(16, y, 7.6, -130))
    return p.poly(*leaf(16, 9, 8, -90))


def reduce(im, size):
    """The emblem in `size` pixels a side: hard at the rim, and in few flat shades, as Minecraft's own pictures are."""
    f = 16
    a = np.asarray(im.resize((size * f, size * f), Image.BOX if S % size == 0 else Image.LANCZOS), float) / 255
    # Premultiplied, so that dark rims do not turn grey at the edge.
    a = np.dstack([a[..., :3] * a[..., 3:], a[..., 3]]).reshape(size, f, size, f, 4).mean(axis=(1, 3))
    solid = a[..., 3] > 0.5
    rgb = np.where(solid[..., None], a[..., :3] / np.maximum(a[..., 3:], 1e-6), 0)
    bright = rgb.max(-1)
    rgb *= (np.maximum(np.round(bright * SHADES), 0.6) / SHADES / np.maximum(bright, 1e-6))[..., None]
    return Image.fromarray((np.dstack([np.clip(rgb, 0, 1) * solid[..., None], solid]) * 255).round().astype(np.uint8), "RGBA")


def main():
    done = []
    for size in SIZES:
        folder = ROOT / ("gui/sprites/emblem" + ("" if size == SIZES[0] else f"/{size}"))
        folder.mkdir(parents=True, exist_ok=True)
        for name, draw in EMBLEMS.items():
            im = reduce(draw(), size)
            (folder / name).parent.mkdir(exist_ok=True)
            im.save(folder / f"{name}.png")
            done.append(im)
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (18 * 72, (len(done) + 17) // 18 * 72), (46, 34, 26, 255))
        for i, im in enumerate(done):
            sheet.alpha_composite(im.resize((im.width * 4, im.height * 4), Image.NEAREST), (i % 18 * 72 + 4, i // 18 * 72 + 4))
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
