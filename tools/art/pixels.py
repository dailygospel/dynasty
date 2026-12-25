"""Weapons drawn the way Minecraft draws them: a sprite on the diagonal, one texel to a sixteenth of a block, one pixel thick in the hand.

A sprite is lettered row by row, its upper right corner is the point. The same picture lies in the inventory and in the fist, where
it is turned until it stands upright; long weapons get a larger sprite, never smaller pixels. weapons.py makes the models.
"""
import math

import numpy as np

import paint as P
from model import Box

PIXEL = 1 / 16

# Letters: outline, shade, middle, light, edge of steel; the same for the fittings; dark and light of the grip; a stone.
STEEL = dict(zip("oabcd", P.hexes("4b5662", "6f7b87", "a3afb9", "ccd6dc", "f4f9fb")))
WORN = dict(zip("oabcd", P.hexes("282a2e", "55595f", "7b8086", "a2a7ab", "cfd2d4")))
FITTINGS = dict(zip("fghi", P.hexes("3f2a12", "7d5522", "bb8936", "ebc667")))
GILT = dict(zip("fghi", P.hexes("5a3410", "a06c1c", "e0ab3c", "ffe9a0")))
INLAID = {"b": P.hexes("d9a441")[0]}  # a line of gold beside the ridge
GRIP = dict(zip("lm", P.hexes("3a2618", "6b4629")))
RED_GRIP = dict(zip("lm", P.hexes("4a1614", "8d2c26")))
STONE = dict(zip("xy", P.hexes("7c1d1f", "d0453c")))

ARMING_SWORD = """
.............odd
............odcb
...........odcbo
..........odcbo.
.........odcbo..
........odcbo...
..f....odcbo....
.fi...odcbo.....
.fgh.odcbo......
..fghdcbo.......
...fgibo........
...lmgh.........
..lmlfgh........
fiml..fghf......
fyg....ff.......
xff.............
"""


def grid(rows):
    """Letters by [height][distance to the right], counted from the lower left."""
    return [r for r in rows.split("\n") if r][::-1]


def picture(rows, *colours):
    """The sprite itself, for the inventory."""
    ramp = {k: v for c in colours for k, v in c.items()}
    g = grid(rows)
    out = np.zeros((len(g), len(g[0]), 4), np.uint8)
    for j, row in enumerate(g):
        for i, c in enumerate(row):
            if c != ".":
                out[len(g) - 1 - j, i] = (*ramp[c], 255)
    return out


def held(rows, grip, *colours):
    """The sprite as boxes, one for every run of pixels, standing upright with the grip (x, y in pixels) in the fist."""
    pic = picture(rows, *colours)[::-1, :, :3].astype(float)
    g = grid(rows)

    def paint(p, side, box):
        i = np.clip(np.floor(p[..., 2] / PIXEL + grip[0] + 1e-3).astype(int), 0, pic.shape[1] - 1)
        j = np.clip(np.floor(p[..., 1] / PIXEL + grip[1] + 1e-3).astype(int), 0, pic.shape[0] - 1)
        return pic[j, i]
    parts = []
    for j, row in enumerate(g):
        i = 0
        while i < len(row):
            n = i
            while n < len(row) and row[n] != ".":
                n += 1
            if n > i:
                parts.append(Box((-PIXEL / 2, (j - grip[1]) * PIXEL, (i - grip[0]) * PIXEL), (PIXEL / 2, (j + 1 - grip[1]) * PIXEL, (n - grip[0]) * PIXEL), paint, turn=(-45, 0, 0), pivot=(0, 0, 0)))
            i = max(n, i + 1)
    return parts


def arming_sword(rich=False):
    c = (STEEL | INLAID, GILT, RED_GRIP, STONE) if rich else (STEEL, FITTINGS, GRIP, STONE)
    return held(ARMING_SWORD, (2.5, 2.5), *c), picture(ARMING_SWORD, *c)


class Canvas:
    """A square sprite that is drawn along its diagonal. A place on it is told by `along`, half pixel steps from the grip towards the
    point, and `across`, steps from the middle line towards the knuckles; STEP is the length of either in blocks."""
    STEP = PIXEL / math.sqrt(2)

    def __init__(self, size, grip):
        self.size, self.grip = size, grip
        self.at = {}

    def places(self):
        for j in range(self.size):
            for i in range(self.size):
                yield (i, j), i + j + 1 - 2 * self.grip, i - j

    def bar(self, low, high, letters, middle=None):
        """A strip along the weapon, one letter for every step across it."""
        first = -(len(letters) // 2) if middle is None else -middle
        for p, along, across in self.places():
            if low <= along <= high and 0 <= across - first < len(letters) and letters[across - first] != " ":
                self.at[p] = letters[across - first]
        return self

    def cross(self, left, right, along0, letters):
        """A strip across it, one letter for every step along it."""
        for p, along, across in self.places():
            if left <= across <= right and 0 <= along - along0 < len(letters) and letters[along - along0] != " ":
                self.at[p] = letters[along - along0]
        return self

    def shape(self, inside, letter, rim=None, sharp=None):
        """Whatever lies within an outline, drawn round with `rim` except where it is sharp."""
        found = {p: (along, across) for p, along, across in self.places() if inside(along, across)}
        for (i, j), spot in found.items():
            edge = any(q not in found for q in ((i + 1, j), (i - 1, j), (i, j + 1), (i, j - 1)))
            self.at[i, j] = rim if edge and rim and not (sharp and sharp(*spot)) else letter(*spot) if callable(letter) else letter
        return self

    def rows(self):
        g = [["."] * self.size for _ in range(self.size)]
        for (i, j), c in self.at.items():
            g[j][i] = c
        return "\n".join("".join(r) for r in g[::-1])


# Every weapon that is longer than a sword is drawn twice, by the same recipe: at its true length for the hand, and short enough
# for the sixteen pixels of the inventory. `up` and `down` are steps from the grip to either end.

def true(up, down):
    grip = math.ceil(down / 2) + 1
    return Canvas(grip + math.ceil(up / 2) + 4, grip)


def greatsword(c, up, down):
    c.bar(9, up - 6, "obdco").bar(up - 6, up - 2, " odo ").bar(up - 1, up, "  d  ")
    c.bar(5, 8, "lml").cross(-3, 3, 9, "oc")
    c.cross(-6, 6, 3, "fhg").cross(-7, -6, 3, "gih").cross(6, 7, 3, "gih").bar(3, 5, "xyx")
    return c.bar(-down + 3, 2, "lml").cross(-1, 1, -4, "gh").bar(-down, -down + 3, "fihgf")


def bearded_axe(c, up, down):
    c.bar(-down, up - 1, "lnm").bar(-3, 2, "fgf").bar(-down, -down + 1, "oao")
    top, deep, long = up - 1, 8, 12
    head = lambda y, x: 1 <= x <= deep and y <= top - 3 + 0.4 * x and y >= top - 6 - (0 if x < deep / 2 else (x - deep / 2 + 1) * (long - 6) / (deep / 2))  # noqa: E731
    c.shape(head, lambda y, x: "d" if x >= deep - 1 else "c" if x >= deep - 3 else "b" if x > 2 else "a", "o", lambda y, x: x >= deep - 1)
    return c.shape(lambda y, x: -3 <= x <= 1 and top - 6 <= y <= top - 2, "a", "o")


def bell_maul(c, up, down):
    c.bar(-down, up - 8, "lnm").bar(-3, 3, "fgf").bar(-down, -down + 2, "fgf")
    wide = 6
    bell = lambda y, x: abs(x) <= (wide if y > up - 4 else wide * 0.72 if y > up - 9 else wide * 0.5) and up - 14 <= y <= up  # noqa: E731
    c.shape(bell, lambda y, x: "e" if y in (up - 4, up - 5) else "vh"[x < 0] if (y * 7 + x * 13) % 11 < 3 else "hg"[x > 1], "f")
    return c


def crosier(c, up, down):
    r = 6
    c.bar(-down, up - 2 * r, "fhg").bar(-3, 2, "lml").bar(-down, -down + 1, "fgf")
    middle = up - r
    c.shape(lambda y, x: r - 2.3 <= math.hypot(y - middle, x) <= r and not (x < 0 and y > middle + 1), lambda y, x: "i" if y > middle else "h", None)
    c.cross(-2, 2, up - 2 * r - 1, "gig")
    return c.shape(lambda y, x: abs(y - middle) + abs(x) <= 2, lambda y, x: "w" if (y, x) == (middle, 0) or y > middle else "e")


def spear(c, up, down):
    c.bar(-down, up - 8, "lnm").bar(-3, 3, "fgf").bar(-down, -down + 3, " a ")
    c.cross(-3, 3, up - 11, "o").cross(-1, 1, up - 12, "aba")
    c.shape(lambda y, x: up - 9 <= y <= up and abs(x) <= min(2.6, (up - y) * 0.6 + 0.5, (y - up + 10) * 1.1), lambda y, x: "d" if x < 0 else "c" if x == 0 else "b", "o")
    return c


def lance(c, up, down, plate=4):
    c.bar(-down, -4, "lnnm").bar(3, up - 7, "lnm").bar(-3, 3, "xyx").bar(-down, -down + 1, "oabo")
    for y in range(14, up - 12, 14):
        c.bar(y, y + 1, "ghg")
    c.cross(-plate, plate, 4, "oc").cross(-plate + 1, plate - 1, 6, "bo").bar(-5, -4, "fhhf")
    c.bar(up - 9, up - 6, "aca").bar(up - 6, up - 2, "odo").bar(up - 1, up, " d ")
    return c


FALCHION = """
................
............oo..
..........oocdo.
.........oabcdo.
........oabbcdo.
.......oabbcdo..
......oabbcdo...
.ff..oaabcdo....
.fh..oabcdo.....
..fh.abcdo......
...fhhcdo.......
...lgg.o........
..lmlfg.........
fgml..fgf.......
fhg....ff.......
fff.............
"""
IMPERIAL = """
.............odd
............odeo
...........odeco
..........odeco.
.........odeco..
........odeco...
.......odeco....
.fg...odeco.....
.fhg.odeco......
..fhgdeco.......
...fhgco........
...lehgf........
..lmlfhhf.......
.gml..fhgf......
fhg....ff.......
.ff.............
"""
# A blade of light that somebody has only just thought of: no scabbard ever held it.
BOUND = """
.............eww
............ewde
...........ewde.
..........ewdco.
.........ewdco..
...e....ewdco...
..ewe..ewdco....
...ewcewdco.....
....cwwdco......
.....ewcce......
....ecbewce.....
...lb..coewe....
..lm.....oe.....
.ew.............
ewe.............
.e..............
"""
ARROW = """
.............ooo
............oado
...........oacdo
............noo.
...........nl...
..........nl....
.........nl.....
........nl......
.......nl.......
......nl........
..w..nl.........
.wrwnl..........
.rwnl...........
.wnwrw..........
..wrw...........
................
"""
# Three whose heads are too big a part of them to come out of the recipe at this size.
AXE = """
.....ooo........
....odcco.oo....
...odccbaolno...
..odccbaaalno...
..odcbbaanlo....
..odcbaaalnoo...
..odccboonaao...
...oddo.nl.oo...
....oo.nl.......
......nl........
.....fg.........
....fg..........
...fg...........
..nl............
.nl.............
.a..............
"""
MAUL = """
........fff.....
.......fihhf....
......fihvhgf...
.....fihhhggef..
....fihhhgeeggf.
....fhvhgeeghggf
....fhhgeegvhggf
.....fgeegghggf.
......feghhggf..
.....nl.fgggf...
....nl...fff....
...nl...........
..nl............
.nl.............
fg..............
ff..............
"""
CROSIER = """
.......fhhhi....
......fhg..hi...
.....fhg....h...
.....fh..ew.....
.....fh.eewe....
.....fhg.ee..h..
......fhg...hg..
.......fhhhhg...
.....fhiff......
....fhf.........
...lm...........
..lm............
.fh.............
fh..............
ff..............
................
"""
ASH = dict(zip("lnm", P.hexes("4a3522", "9c7648", "76552f")))
YEW = dict(zip("lnm", P.hexes("46240f", "a8652c", "7a431b")))
DARK_YEW = dict(zip("lnm", P.hexes("2e150d", "8c4d2d", "5a2b19")))
STRAP = dict(zip("fg", P.hexes("2a1b12", "553822")))
BLUE_STRAP = dict(zip("fg", P.hexes("16243c", "2f5580")))
VERDIGRIS = dict(zip("oabcd", P.hexes("1e2e2b", "2f4a43", "47695e", "658a7b", "8aac9b")))
OLD_FITTINGS = dict(zip("fghi", P.hexes("1e2e2b", "2f4a43", "47695e", "8aac9b")))
BRONZE = dict(zip("fghi", P.hexes("2c2413", "4a3d1f", "7d6a38", "b5a56e")))
CROOK = dict(zip("fghi", P.hexes("3f3a1c", "655c2c", "9a8d48", "d8cf8c")))
LEY = dict(zip("ew", P.hexes("5fe6d6", "d6fffa")))
FEATHERS = dict(zip("wr", P.hexes("e8e0cc", "9c3a30")))
STRING = {"s": P.hexes("d8ccb0")[0]}
SPIRIT = dict(zip("oabcdew", P.hexes("176a74", "2a8c8e", "3fb0a6", "74eaca", "b4ffe6", "4fd0c0", "f2fffa"))) | dict(zip("lm", P.hexes("1c5e78", "3f9ab4")))
BRIGHT = dict(zip("oabcd", P.hexes("4d5866", "74828f", "9cabb7", "c3d0d9", "f4fafc")))


def in_hand_and_bag(recipe, up, down, small, *colours):
    """The boxes for the hand and the picture for the inventory. `small`: a drawing of its own, or grip, both lengths and what else differs."""
    c = recipe(true(up, down), up, down)
    if not isinstance(small, str):
        grip, up_, down_, other = small
        small = recipe(Canvas(16, grip), up_, down_, **other).rows()
    return held(c.rows(), (c.grip, c.grip), *colours), picture(small, *colours)


# One limb of a bow from the grip to its tip: length of every piece, how far it leans back at rest, and how much more at full draw.
# Bowstring.java ties the string to the tips and has to know the same numbers.
LIMB = ((0.09, 0, 0), (0.11, 8, 10), (0.11, 14, 18), (0.11, 19, 25), (0.1, 22, 31), (0.08, 14, 34), (0.06, -12, 34))
BENDS = 12


def bow(pull, *colours):
    """The bare wood, bent by a pull from 0 to 1. String and arrow follow the archer's fingers and are drawn by the game."""
    ramp = {k: v for c in colours for k, v in c.items()}
    parts = []

    def piece(low, high, back, front, thick, y, z, angle, up, paint):
        a, b = (low, high) if up > 0 else (-high, -low)
        parts.append(Box((-thick / 2, y * up + a, z - back), (thick / 2, y * up + b, z + front), paint, turn=(-angle * up, 0, 0), pivot=(0, y * up, z)))

    def wood(p, side, box):
        # Light sapwood on the back of the bow, dark heartwood on its belly, and a grain along the limb.
        i = np.floor(p[..., 1] * 32).astype(int)
        out = np.where((i % 5 == 2)[..., None], ramp["m"], ramp["n"]).astype(float)
        return np.where((p[..., 2] < box.pivot[2] - 0.004)[..., None], np.array(ramp["l"], float), out)

    def plain(letter):
        return lambda p, side, box: np.broadcast_to(np.array(ramp[letter], float), (*p.shape[:-1], 3)).copy()
    for up in (1, -1):
        y, z = 0.0, 0.0
        for k, (length, rest, more) in enumerate(LIMB):
            angle = rest + more * pull
            a = math.radians(angle)
            half = 0.034 - 0.0028 * k
            # A little longer than it is, so that no gap opens on the outer side of a bend.
            piece(0 if k == 0 else -0.012, length + 0.012, half, half, 0.074 - 0.005 * k, y, z, angle, up, plain("h") if k == len(LIMB) - 1 else wood)
            y, z = y + math.cos(a) * length, z - math.sin(a) * length
    grip = [((-0.085, 0.085), 0.046, 0.094, "g"), ((0.06, 0.085), 0.05, 0.102, "f"), ((-0.085, -0.06), 0.05, 0.102, "f")]
    for (low, high), half, thick, letter in grip:
        parts.append(Box((-thick / 2, low, -half), (thick / 2, high, half), plain(letter)))
    # A shelf for the arrow, on the side of the drawing hand.
    parts.append(Box((-0.075, 0.09, -0.02), (-0.03, 0.108, 0.03), plain("f")))
    return parts


BOW = """
.......hh.......
......nnnhh.....
....nnmm..sh....
...nmm....sh....
..nmm.....s.....
..nm.....s......
.nmm....s.......
.nm.....s.......
gg.....s........
gfg...s.........
.gf..s..........
..gfs...........
....s...........
....s...........
................
................
"""


ROUND = """
....oooo....
..oorrwwoo..
.orrrrwwwwo.
.owrrrwwwro.
owwwrrwwrrro
owwwwggrrrro
orrrrggwwwwo
orrrwwrrwwwo
.orwwwrrrwo.
.owwwwrrrro.
..oowwrroo..
....oooo....
"""


def round_shield(rich=False):
    """Planks in red and bare oak, a rim of hide, an iron boss: twelve pixels across and one thick, like a banner on a barrel lid."""
    oak, red = (P.hexes("5a3c22", "805a35", "a1764a"), P.hexes("5e1a19", "8c2823", "b03f34"))
    if rich:
        oak = P.hexes("8a6420", "c39335", "ecc868")
    rim = (P.hexes("33231a", "4b3324", "624530"), P.hexes("6e4a16", "b8862c", "f0ce6e"))[rich]
    iron = (P.hexes("3a3d43", "6c7178", "a3a8ad", "d5d8da"), P.hexes("5a3410", "a06c1c", "e0ab3c", "ffe9a0"))[rich]
    g = grid(ROUND)
    n = len(g)

    def face(p, side, box):
        i = np.clip(np.floor(p[..., 0] / PIXEL + n / 2 + 1e-3).astype(int), 0, n - 1)
        j = np.clip(np.floor(p[..., 1] / PIXEL + n / 2 + 1e-3).astype(int), 0, n - 1)
        out = np.zeros(p.shape)
        plank = i // 3
        shade = 1 + (P._hash(plank, plank * 0, plank * 0, 3) > 0.5) * 1 - (i % 3 == 0) * 1
        for at in np.ndindex(i.shape):
            c = g[j[at]][i[at]]
            if side == "south" and c != "o":
                c = "w"
            tone = shade[at]
            out[at] = rim[2 if j[at] > n / 2 + 2 else 1 if j[at] > 2 else 0] if c == "o" else (red if c == "r" else oak)[tone]
        return out

    def boss(p, side, box):
        lit = (p[..., 1] > 0) * 1 + (p[..., 0] < 0) * 1 if side == "north" else np.full(p.shape[:-1], {"up": 3, "down": 0}.get(side, 1))
        return iron[np.clip(lit + (side == "north"), 0, 3)]
    z = 0.07
    parts = []
    for j, row in enumerate(g):
        w = (n - row.count(".")) / 2 * PIXEL
        parts.append(Box((-w, (j - n / 2) * PIXEL, z), (w, (j + 1 - n / 2) * PIXEL, z + PIXEL), face))
    hide = P.flat(rim[1])
    return parts + [Box((-2 * PIXEL, -2 * PIXEL, z + PIXEL), (2 * PIXEL, 2 * PIXEL, z + 2 * PIXEL), boss), Box((-PIXEL, -PIXEL, z + 2 * PIXEL), (PIXEL, PIXEL, z + 3 * PIXEL), boss),
                    Box((-PIXEL / 2, -1.5 * PIXEL, 0), (PIXEL / 2, 1.5 * PIXEL, z), hide)]


HEATER = """
oooooooooooo
obbbbbbbbgbo
obgbbbbbgggo
obbbbbbbbgbo
oggbbbbbbbbo
oggggbbbbbbo
obbggggbbbbo
obbbbggggbbo
.obbbbbgggo.
.obgbbbbbgo.
..ogbbbbbo..
...obbbbo...
....oooo....
"""


def heater_shield(rich=False):
    """Ostrane's bend, a river of gold across blue with a star on either side, rimmed with steel."""
    blue = P.hexes("1f3f66", "2b5688", "3a6ca3")
    gold = P.hexes("a87421", "d9a441", "f2cf72") if not rich else P.hexes("c08a24", "f0ce6e", "fff0b0")
    rim = P.hexes("4b5662", "8a96a1", "ccd6dc") if not rich else P.hexes("7d5522", "bb8936", "ebc667")
    oak, hide = P.hexes("5a3c22", "805a35", "a1764a"), P.hexes("4b3324", "624530")
    g = grid(HEATER)
    high, wide = len(g), len(g[0])
    low = -7 * PIXEL

    def face(p, side, box):
        i = np.clip(np.floor(p[..., 0] / PIXEL + wide / 2 + 1e-3).astype(int), 0, wide - 1)
        j = np.clip(np.floor((p[..., 1] - low) / PIXEL + 1e-3).astype(int), 0, high - 1)
        out = np.zeros(p.shape)
        for at in np.ndindex(i.shape):
            # The front is seen from ahead, where the right is the left.
            c = g[j[at]][wide - 1 - i[at]]
            tone = 2 if j[at] > 8 and i[at] % 4 != 0 else 0 if j[at] < 3 or i[at] % 4 == 0 else 1
            if c == "o" or side not in ("north", "south"):
                out[at] = rim[2 if j[at] == high - 1 else 1 if j[at] > 4 else 0]
            elif side == "south":
                out[at] = oak[0 if i[at] % 4 == 0 else 1 + (i[at] // 4) % 2]
            else:
                out[at] = (gold if c == "g" else blue)[tone]
        return out
    z = 0.07
    parts = []
    for j, row in enumerate(g):
        w = (wide - row.count(".")) / 2 * PIXEL
        parts.append(Box((-w, low + j * PIXEL, z), (w, low + (j + 1) * PIXEL, z + PIXEL), face))
    return parts + [Box((-3 * PIXEL, 1.5 * PIXEL, 0.03), (3 * PIXEL, 2.5 * PIXEL, z), P.flat(hide[1])), Box((-PIXEL / 2, -1.5 * PIXEL, 0), (PIXEL / 2, 1.5 * PIXEL, z), P.flat(hide[0]))]


def everything():
    """Boxes of every weapon and shield, with the pictures of those that have one of their own."""
    made, icons = {}, {}
    for rich in (False, True):
        end = "_rich" if rich else ""
        steel, brass = (BRIGHT | INLAID, GILT) if rich else (STEEL, FITTINGS)
        iron = BRIGHT if rich else WORN
        strap = BLUE_STRAP if rich else STRAP
        made["arming_sword" + end], icons["arming_sword" + end] = arming_sword(rich)
        for name, rows, grip, c in (
                ("falchion", FALCHION, (2.25, 2.25), (iron, GILT if rich else dict(zip("fghi", P.hexes("282a2e", "55595f", "7b8086", "a2a7ab"))), RED_GRIP if rich else GRIP)),
                ("imperial_sword", IMPERIAL, (3.0, 3.0), (VERDIGRIS, GILT if rich else OLD_FITTINGS, GRIP, LEY))):
            made[name + end], icons[name + end] = held(rows, grip, *c), picture(rows, *c)
        for name, recipe, up, down, small, c in (
                ("greatsword", greatsword, 40, 11, (4, 23, 8, {}), (steel, brass, RED_GRIP, STONE)),
                ("bearded_axe", bearded_axe, 35, 12, AXE, (steel, strap, ASH)),
                ("bell_maul", bell_maul, 39, 14, MAUL, (GILT if rich else BRONZE, LEY, dict(l=YEW["l"], n=YEW["m"], m=YEW["l"]), {"v": VERDIGRIS["b"]})),
                ("crosier", crosier, 36, 14, CROSIER, (GILT if rich else CROOK, LEY, GRIP)),
                ("spear", spear, 42, 22, (5, 21, 10, {}), (steel, strap, ASH)),
                ("lance", lance, 69, 20, (4, 23, 8, dict(plate=3)), (steel, brass, ASH, STONE))):
            made[name + end], icons[name + end] = in_hand_and_bag(recipe, up, down, small, *c)
        wood = (DARK_YEW if rich else YEW, {"h": (GILT if rich else dict(h=P.hexes("d8c9a2")[0]))["h"]}, strap if rich else dict(zip("fg", P.hexes("5e1a19", "8c2823"))), STRING, FEATHERS, {"c": STEEL["c"]})
        for i in range(BENDS + 1):
            made["hunting_bow" + (f"_{i}" if i else "") + end] = bow(i / BENDS, *wood)
        icons["hunting_bow" + end] = picture(BOW, *wood)
        made["round_shield" + end], made["heater_shield" + end] = round_shield(rich), heater_shield(rich)
    made["bound_blade"], icons["bound_blade"] = held(BOUND, (3.0, 3.0), SPIRIT), picture(BOUND, SPIRIT)
    c = (STEEL, ASH, FEATHERS)
    made["hunting_arrow"], icons["hunting_arrow"] = held(ARROW, (7.0, 7.0), *c), picture(ARROW, *c)
    return made, icons
