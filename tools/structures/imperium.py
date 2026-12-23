"""The Vault of the Drowned Bell, built by the Imperium a thousand years before the campaign begins.

A grassy mound hides a sealed door. Behind it a stair goes down to ten chambers on two levels:

    upper   stair, drowned antechamber, hall of the dead (treasury to the west), rune corridor, scriptorium with a cell
    lower   cistern with a bridge, warden's hall, ley shrine to the east, bell chamber under the antechamber

    python3 tools/structures/imperium.py
"""
import json
import math
import sys
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from kit import AIR, BACK, SIDES, Build  # noqa: E402

RESOURCES = Path("dynasty-terrain/src/main/resources/data/dynasty/blueprints")
TEMPLATES = Path("dynasty-mod/src/main/resources/data/dynasty/structure")
W, D = 61, 101
G = 44          # First layer above the ground.
U = 22          # Layer one stands on in the upper halls.
L = 4           # And in the warden's hall.
MIDDLE = 30, 88
CUTS_X, CUTS_Z = (0, 31, W), (0, 34, 68, D)

STAIRS, SLAB = "dynasty:imperial_stairs", "dynasty:imperial_slab"
COLUMN, RELIEF, BRONZE = "dynasty:imperial_column", "dynasty:imperial_relief", "dynasty:bell_bronze"


def speckle(x, y, z, n=100):
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0x7FFFFFFF
    return (h ^ h >> 7 ^ h >> 13) % n


def stone(x, y, z):
    h = speckle(x, y, z)
    return "dynasty:imperial_bricks" if h < 76 else "dynasty:cracked_imperial_bricks" if h < 88 else "dynasty:mossy_imperial_bricks"


def damp(x, y, z):
    h = speckle(x, y, z)
    return "dynasty:mossy_imperial_bricks" if h < 55 else "dynasty:imperial_bricks" if h < 85 else "dynasty:cracked_imperial_bricks"


def tiles(x, y, z):
    h = speckle(x, y, z)
    return "dynasty:imperial_tiles" if h < 88 else "dynasty:cracked_imperial_bricks"


class Vault(Build):
    def __init__(self):
        super().__init__(W, D, 77)
        self.marks = []

    def mark(self, kind, x, y, z, facing="south"):
        self.marks.append((kind, x, y, z, facing))

    def room(self, x0, z0, x1, z1, stand, top, wall=stone, floor=tiles):
        """Carves ``x0..x1, z0..z1`` from ``stand`` up to ``top`` and lines it. Never bricks up what is already open."""
        for y in range(stand - 2, top + 2):
            for z in range(z0 - 1, z1 + 2):
                for x in range(x0 - 1, x1 + 2):
                    inside = x0 <= x <= x1 and z0 <= z <= z1 and stand <= y <= top
                    if inside:
                        self.set(x, y, z, AIR)
                    elif self.at(x, y, z) is None:
                        self.set(x, y, z, floor if y == stand - 1 else wall)

    def arch(self, x0, z0, x1, z1, stand, height):
        """An opening with corbelled upper corners."""
        self.box(x0, stand, z0, x1, stand + height - 1, z1, AIR)
        self.box(x0, stand - 1, z0, x1, stand - 1, z1, tiles)
        y = stand + height - 1
        if x1 - x0 >= z1 - z0:
            for z in range(z0, z1 + 1):
                self.stair(x0, y, z, STAIRS, "west", "top")
                self.stair(x1, y, z, STAIRS, "east", "top")
        else:
            for x in range(x0, x1 + 1):
                self.stair(x, y, z0, STAIRS, "north", "top")
                self.stair(x, y, z1, STAIRS, "south", "top")

    def pillar(self, x, z, y0, y1, broken=0):
        """A column with a flared foot and head, or a stump."""
        top = y0 + broken - 1 if broken else y1
        self.box(x, y0, z, x, top, z, COLUMN, axis="y")
        for side, (dx, dz) in SIDES.items():
            self.soft(x + dx, y0, z + dz, STAIRS, facing=BACK[side], half="bottom")
            if not broken:
                self.soft(x + dx, y1, z + dz, STAIRS, facing=BACK[side], half="top")
        if broken:
            self.set(x, top + 1, z, SLAB, type="bottom")

    def sconce(self, room, x, y, z):
        self.set(x, y, z, "dynasty:ley_sconce", lit="false")
        self.mark("sconce/" + room, x, y, z)

    def tomb(self, x, z, y, axis="z"):
        """A lidded sarcophagus three blocks long."""
        for i in (-1, 0, 1):
            cx, cz = (x, z + i) if axis == "z" else (x + i, z)
            self.set(cx, y, cz, RELIEF if i == 0 else "dynasty:imperial_bricks")
            self.set(cx, y + 1, cz, SLAB, type="bottom")

    def rubble(self, x, y, z, n):
        for _ in range(n):
            cx, cz = x + self.rng.randint(-2, 2), z + self.rng.randint(-2, 2)
            if self.at(cx, y, cz) == AIR and self.at(cx, y - 1, cz) not in (AIR, "water", None):
                self.set(cx, y, cz, self.rng.choice([SLAB, "dynasty:cracked_imperial_bricks", SLAB, "mossy_cobblestone_slab"]))


def mound(b):
    cx, cz = MIDDLE
    for z in range(cz - 13, cz + 12):
        for x in range(cx - 13, cx + 14):
            r = math.hypot(x - cx, (z - cz + 1) * 1.04)
            h = 8.6 * (1 - (r / 13.2) ** 2.2) + 0.5 * math.sin(x * 1.3) * math.cos(z * 0.9)
            if r > 13 or h < 0.5:
                continue
            top = G + int(h) - 1
            for y in range(G - 1, top + 1):
                b.set(x, y, z, "grass_block" if y == top else "dirt" if y > top - 3 else "coarse_dirt")
            if b.rng.random() < 0.35:
                b.set(x, top + 1, z, b.rng.choice(["short_grass", "short_grass", "fern", "poppy", "cornflower"]))
    # The portal cuts into the south side: jambs, a lintel with the imperial relief, broken columns before it.
    b.box(cx - 5, G, cz + 7, cx + 5, G + 6, cz + 9, stone)
    b.box(cx - 4, G + 7, cz + 7, cx + 4, G + 7, cz + 9, stone)
    b.box(cx - 5, G - 1, cz + 7, cx + 5, G - 1, cz + 12, tiles)
    for x in range(cx - 5, cx + 6):
        if abs(x - cx) == 5:
            b.set(x, G + 7, cz + 9, SLAB, type="bottom")
        for y in range(G, G + 10):
            for z in range(cz + 10, cz + 13):
                b.set(x, y, z, AIR)
    for x in range(cx - 4, cx + 5):
        b.stair(x, G + 8, cz + 9, STAIRS, "north")
        b.box(x, G + 8, cz + 7, x, G + 8, cz + 8, "grass_block")
    b.box(cx - 1, G + 5, cz + 9, cx + 1, G + 5, cz + 9, RELIEF)
    for x in (cx - 3, cx + 3):
        b.box(x, G, cz + 10, x, G + 5, cz + 10, COLUMN, axis="y")
        b.set(x, G + 6, cz + 10, "dynasty:imperial_bricks")
        b.set(x, G, cz + 9, stone)
    b.box(cx - 3, G + 7, cz + 10, cx + 3, G + 7, cz + 10, SLAB, type="bottom")
    b.box(cx - 2, G + 6, cz + 10, cx + 2, G + 6, cz + 10, SLAB, type="top")
    for x, h in ((cx - 6, 3), (cx + 6, 2)):
        b.box(x, G, cz + 12, x, G + h - 1, cz + 12, COLUMN, axis="y")
        b.set(x, G + h, cz + 12, SLAB, type="bottom")
        b.set(x, G - 1, cz + 12, stone)
    b.set(cx + 7, G, cz + 11, COLUMN, axis="x")
    b.set(cx + 8, G, cz + 11, COLUMN, axis="x")
    b.set(cx - 5, G, cz + 10, "moss_carpet")
    b.set(cx + 5, G, cz + 11, "moss_carpet")


def entrance(b):
    cx, _ = MIDDLE
    b.room(27, 91, 33, 94, G, G + 4)
    # The mound was heaped first, so its earth has to give way to masonry here.
    for z in range(91, 95):
        for x in range(26, 35):
            for y in range(G - 1, G + 6):
                shell = x in (26, 34) or y in (G - 1, G + 5)
                if shell and "imperial" not in str(b.at(x, y, z)):
                    b.set(x, y, z, tiles if y == G - 1 else stone)
    b.arch(29, 95, 31, 97, G, 4)
    for x in (29, 31):
        b.set(x, G + 3, 95, AIR)
    # The seal: twelve blocks that together show one great wheel.
    for y in range(4):
        for x in range(3):
            b.set(29 + x, G + y, 95, "dynasty:vault_seal", part=(3 - y) * 3 + x, facing="south")
            b.mark("seal", 29 + x, G + y, 95)
    b.mark("step", cx, G, 99)
    b.sconce("stair", 28, G, 94)
    b.sconce("stair", 32, G, 94)
    # Twenty-two steps down, the vault stepping with them.
    for i in range(22):
        z, y = 90 - i, G - 1 - i
        for x in range(27, 34):
            for yy in range(y - 1, y + 7):
                if x in (27, 33) or yy < y or yy == y + 6:
                    if b.at(x, yy, z) not in (AIR,):
                        b.set(x, yy, z, stone)
                else:
                    b.set(x, yy, z, AIR)
            if 28 <= x <= 32:
                b.stair(x, y, z, STAIRS, "south")
        b.stair(28, y + 5, z, STAIRS, "west", "top")
        b.stair(32, y + 5, z, STAIRS, "east", "top")
        if i % 7 == 3:
            for x, side in ((27, "west"), (33, "east")):
                b.set(x, y + 2, z, "dynasty:rune_tile", lit="false")
                b.mark("rune/stair", x, y + 2, z)
    b.box(28, U, 68, 32, U + 4, 68, AIR)
    b.box(28, U - 1, 68, 32, U - 1, 68, tiles)


def antechamber(b):
    b.room(21, 54, 39, 67, U, U + 8, damp)
    # Knee-deep water on both sides of a broken causeway.
    for z in range(54, 68):
        for x in range(21, 40):
            if x < 28 or x > 32 or (x, z) in ((28, 61), (32, 58), (32, 57), (28, 60), (29, 61)):
                b.set(x, U - 1, z, "water")
                b.set(x, U - 2, z, damp)
                b.set(x, U - 3, z, stone)
    for x in (24, 36):
        for z, broken in ((57, 0), (61, 3 if x == 36 else 0), (65, 0 if x == 36 else 2)):
            b.set(x, U - 1, z, "dynasty:imperial_bricks")
            b.pillar(x, z, U, U + 8, broken)
    for x, z in ((21, 55), (39, 66), (22, 66), (38, 55), (26, 59), (34, 63)):
        b.set(x, U - 1, z, "dynasty:mossy_imperial_bricks")
        b.set(x, U, z, "moss_carpet")
    b.arch(29, 52, 31, 53, U, 5)
    for x in (27, 33):
        b.sconce("ante", x, U, 54)
        b.sconce("ante", x, U, 67)
        b.set(x, U - 1, 54, "dynasty:imperial_bricks")
        b.set(x, U - 1, 67, "dynasty:imperial_bricks")
    for x in (22, 25, 35, 38):
        b.box(x, U + 6 + x % 3, 60, x, U + 8, 60, "iron_chain", axis="y")
    b.mark("foe/ante/drowned_sentinel", 25, U - 1, 59, "east")
    b.mark("foe/ante/drowned_sentinel", 35, U - 1, 56, "west")


def hall(b):
    b.room(18, 32, 42, 51, U, U + 10)
    for z in (35, 40, 45, 50):
        for x in (22, 27, 33, 38):
            b.pillar(x, z, U, U + 10, 4 if (x, z) == (33, 45) else 0)
        # Ribs across the nave.
        for x in range(18, 43):
            if x not in (22, 27, 33, 38) and b.at(x, U + 10, z) == AIR:
                b.set(x, U + 10, z, SLAB, type="top")
    b.box(29, U - 1, 32, 31, U - 1, 51, "dynasty:imperial_tiles")
    for z in range(33, 51, 3):
        b.set(30, U - 1, z, "dynasty:rune_tile", lit="false")
        b.mark("rune/hall", 30, U - 1, z)
    for x in (20, 24, 36, 40):
        for z in (37, 43, 48):
            if (x, z) not in ((20, 43), (36, 43), (40, 37), (24, 43)):
                b.tomb(x, z, U)
    # One tomb lies open; its owner got up.
    b.set(36, U, 42, RELIEF)
    b.set(36, U, 43, SLAB, type="bottom")
    b.set(36, U, 44, "dynasty:imperial_bricks")
    b.set(37, U, 43, SLAB, type="bottom")
    # A dais with the drowned emperor's empty bier at the north end.
    b.box(27, U, 32, 33, U, 33, "dynasty:imperial_tiles")
    for x in range(27, 34):
        b.stair(x, U, 34, STAIRS, "north")
    b.box(29, U + 1, 32, 31, U + 1, 32, RELIEF)
    b.box(29, U + 2, 32, 31, U + 2, 32, SLAB, type="bottom")
    b.set(30, U + 5, 31, RELIEF)
    for x, z in ((18, 32), (42, 32), (18, 51), (42, 51), (26, 32), (34, 32)):
        b.sconce("hall", x, U, z)
    b.rubble(34, U, 46, 10)
    b.rubble(21, U, 41, 5)
    for x, y, z in ((19, U, 38), (39, U, 47), (23, U, 33), (41, U, 44)):
        if b.at(x, y, z) == AIR:
            b.set(x, y, z, "moss_carpet")
    for kind, x, z, f in (("drowned_sentinel", 24, 41, "south"), ("drowned_sentinel", 36, 38, "south"), ("drowned_sentinel", 31, 37, "south"),
                          ("drowned_acolyte", 30, 35, "south")):
        b.mark("foe/hall/" + kind, x, U, z, f)
    # Treasury.
    b.room(8, 38, 15, 44, U, U + 4)
    b.arch(16, 40, 17, 42, U, 4)
    b.set(9, U, 39, "dynasty:imperial_bricks")
    b.set(9, U, 43, "dynasty:imperial_bricks")
    b.set(8, U, 41, "dynasty:strongbox", facing="east", open="false")
    b.mark("cache/treasury", 8, U, 41, "east")
    b.sconce("treasury", 8, U, 38)
    b.sconce("treasury", 8, U, 44)
    for x, z in ((11, 38), (12, 38), (13, 44), (14, 44)):
        b.set(x, U, z, "decorated_pot", facing="south")
    b.set(10, U, 44, "barrel", facing="up")
    b.arch(43, 39, 45, 41, U, 4)


def corridor(b):
    b.room(46, 18, 50, 44, U, U + 5)
    for z in range(18, 45):
        b.stair(46, U + 5, z, STAIRS, "west", "top")
        b.stair(50, U + 5, z, STAIRS, "east", "top")
    for z in (20, 24, 28, 32, 36):
        for x in (45, 51):
            for y in (U, U + 1, U + 2):
                b.set(x, y, z, COLUMN, axis="y")
            b.set(x, U + 3, z, RELIEF)
    for n, z in enumerate((34, 30, 26, 22)):
        for x in range(46, 51):
            for dz in (0, 1):
                b.set(x, U - 1, z - dz, "dynasty:rune_tile", lit="false")
                b.mark(f"trap/{n}", x, U - 1, z - dz)
    b.sconce("corridor", 46, U, 44)
    b.sconce("corridor", 50, U, 44)
    b.sconce("corridor", 46, U, 18)
    b.sconce("corridor", 50, U, 18)
    b.tomb(48, 43, U, "x")


def scriptorium(b):
    b.room(36, 3, 56, 16, U, U + 7)
    b.arch(47, 17, 49, 17, U, 4)
    for x in range(37, 56):
        if x % 5 != 1:
            for y in range(U, U + 4):
                b.set(x, y, 3, "bookshelf" if speckle(x, y, 3) < 70 else "chiseled_bookshelf")
        else:
            b.box(x, U, 3, x, U + 7, 3, COLUMN, axis="y")
    for z in range(4, 16):
        if z % 4 != 0:
            for y in range(U, U + 3):
                b.set(56, y, z, "bookshelf" if speckle(56, y, z) < 75 else AIR)
        else:
            b.box(56, U, z, 56, U + 7, z, COLUMN, axis="y")
    for x in (41, 51):
        b.pillar(x, 10, U, U + 7)
        for i in (1, 2, 3):
            # A board on two chests of drawers.
            b.set(x + (i if x == 41 else -i), U, 12, *(("dark_oak_slab",) if i == 2 else ("dark_oak_planks",)), **({"type": "top"} if i == 2 else {}))
            b.set(x + (i if x == 41 else -i), U + 1, 12, ("candle", AIR, "potted_fern")[i - 1])
        b.chair(x + (2 if x == 41 else -2), U, 13, "south", "dark_oak")
    b.box(45, U, 6, 47, U, 7, "dynasty:imperial_tiles")
    for x in (45, 46, 47):
        b.stair(x, U, 8, STAIRS, "north")
    b.set(46, U + 1, 6, "lectern", facing="south", has_book="false", powered="false")
    b.mark("tome", 46, U + 1, 6, "south")
    b.mark("tomeside", 46, U + 1, 7, "north")
    for x, z in ((36, 3), (36, 16), (56, 16), (44, 5), (48, 5)):
        b.sconce("script", x, U, z)
    b.rubble(39, U, 14, 5)
    b.rubble(53, U, 7, 5)
    b.set(54, U, 14, "decorated_pot", facing="south")
    b.set(55, U, 14, "decorated_pot", facing="south")
    b.mark("foe/script/drowned_acolyte", 43, U, 8, "south")
    b.mark("foe/script/drowned_sentinel", 50, U, 7, "south")
    b.mark("foe/script/drowned_sentinel", 39, U, 11, "east")
    # The cell where Odo has been waiting for nine days.
    b.room(28, 4, 33, 9, U, U + 3, damp)
    b.box(34, U, 6, 35, U + 1, 6, AIR)
    b.box(35, U, 5, 35, U + 1, 5, "iron_bars")
    b.box(35, U, 7, 35, U + 1, 7, "iron_bars")
    b.box(34, U, 5, 34, U + 1, 5, AIR)
    b.box(34, U, 7, 34, U + 1, 7, AIR)
    b.box(34, U - 1, 5, 35, U - 1, 7, tiles)
    b.door(35, U, 6, "east", "iron_door")
    b.mark("cell", 35, U, 6, "east")
    b.mark("odo", 30, U, 6, "east")
    b.set(28, U, 4, "hay_block", axis="z")
    b.set(28, U, 5, "hay_block", axis="z")
    b.set(33, U, 9, "candle", candles="3", lit="true")
    b.set(29, U, 9, "cauldron")
    b.set(31, U, 4, "decorated_pot", facing="south")


def cistern(b):
    b.room(3, 3, 23, 28, 12, 26, damp, damp)
    b.box(2, 4, 2, 24, 11, 29, damp)
    b.box(3, 6, 3, 23, 10, 28, "water")
    b.box(3, 11, 3, 23, 11, 28, AIR)
    # Stair down from the scriptorium.
    for i in range(10):
        x, y = 34 - i, U - 1 - i
        for z in range(11, 16):
            for yy in range(y - 1, y + 7):
                if z in (11, 15) or yy < y or yy == y + 6:
                    if b.at(x, yy, z) != AIR:
                        b.set(x, yy, z, stone)
                else:
                    b.set(x, yy, z, AIR)
            if 12 <= z <= 14:
                b.stair(x, y, z, STAIRS, "east")
    b.box(35, U, 12, 35, U + 3, 14, AIR)
    b.box(35, U - 1, 12, 35, U - 1, 14, tiles)
    b.arch(24, 12, 24, 14, 12, 5)
    # Bridges to a middle pier and on to the south, on arches.
    b.box(8, 5, 10, 14, 10, 16, damp)
    b.box(8, 11, 10, 14, 11, 16, tiles)
    for x in range(15, 24):
        b.box(x, 11, 12, x, 11, 14, tiles)
        if x in (18, 19):
            continue
        b.box(x, 10, 12, x, 10, 14, stone)
    for z in range(17, 29):
        b.box(10, 11, z, 12, 11, z, tiles)
        if z not in (21, 22, 23):
            b.box(10, 10, z, 12, 10, z, stone)
    for z in (12, 14):
        for x in (15, 17, 20, 23):
            b.set(x, 12, z, SLAB, type="bottom")
    b.set(18, 11, 12, AIR)
    b.set(19, 11, 12, AIR)
    b.box(9, 12, 11, 9, 26, 11, COLUMN, axis="y")
    for x, z in ((5, 6), (17, 6), (5, 22), (17, 22), (20, 18), (5, 14)):
        broken = 9 if (x, z) == (17, 22) else 0
        b.set(x, 5, z, stone)
        b.pillar(x, z, 6, 26, broken)
    # A way out of the water beside the southern bridge.
    for i in range(6):
        b.box(13, 5, 21 + i, 14, 5 + i, 21 + i, damp)
        b.stair(13, 6 + i, 21 + i, STAIRS, "south")
        b.stair(14, 6 + i, 21 + i, STAIRS, "south")
    b.box(13, 5, 27, 14, 11, 28, damp)
    for x, z in ((8, 10), (14, 10), (8, 16), (14, 16)):
        b.sconce("cistern", x, 12, z)
    for x in (7, 12, 20):
        b.box(x, 22 - x % 4, 8, x, 26, 8, "iron_chain", axis="y")
    b.mark("foe/cistern/drowned_sentinel", 11, 12, 20, "north")
    b.mark("foe/cistern/drowned_sentinel", 16, 12, 13, "east")
    b.mark("foe/cistern/drowned_acolyte", 11, 12, 12, "east")
    for x in range(3, 24, 2):
        for z in range(3, 29, 3):
            if b.at(x, 6, z) == "water" and speckle(x, 6, z) < 45:
                b.set(x, 6, z, "seagrass")


def warden(b):
    # From the cistern round the corner and down.
    b.room(10, 30, 12, 37, 12, 16)
    b.arch(10, 29, 12, 29, 12, 5)
    for i in range(8):
        x, y = 13 + i, 11 - i
        for z in range(34, 39):
            for yy in range(y - 1, y + 7):
                if z in (34, 38) or yy < y or yy == y + 6:
                    if b.at(x, yy, z) != AIR:
                        b.set(x, yy, z, stone)
                else:
                    b.set(x, yy, z, AIR)
            if 35 <= z <= 37:
                b.stair(x, y, z, STAIRS, "west")
    b.room(22, 32, 42, 51, L, L + 13)
    b.box(21, L, 35, 21, L + 4, 37, AIR)
    b.box(21, L - 1, 35, 21, L - 1, 37, tiles)
    for z in range(35, 38):
        for y in range(L, L + 5):
            b.mark("gate/enter", 21, y, z, "east")
    for x, z in ((25, 35), (25, 42), (25, 48), (39, 35), (39, 42), (39, 48)):
        b.pillar(x, z, L, L + 13)
    # Cells of the garrison along the north wall, barred for good.
    for x in range(27, 38, 4):
        b.box(x, L, 31, x + 1, L + 3, 31, "iron_bars")
        b.box(x, L, 30, x + 1, L + 3, 30, AIR)
        b.box(x - 1, L - 1, 29, x + 2, L + 4, 29, stone)
        b.box(x - 1, L, 30, x - 1, L + 4, 30, stone)
        b.box(x + 2, L, 30, x + 2, L + 4, 30, stone)
        b.box(x, L + 4, 30, x + 1, L + 4, 30, stone)
        b.box(x, L - 1, 30, x + 1, L - 1, 30, stone)
        b.set(x, L, 30, "skeleton_skull", rotation="0")
    for r, n in ((7, 40), (4, 24)):
        for k in range(n):
            x, z = round(32 + r * math.cos(2 * math.pi * k / n)), round(42 + r * math.sin(2 * math.pi * k / n))
            if b.at(x, L - 1, z) != "dynasty:rune_tile" and b.at(x, L, z) == AIR:
                b.set(x, L - 1, z, "dynasty:rune_tile", lit="false")
                b.mark("rune/warden", x, L - 1, z)
    for x, z in ((22, 32), (42, 32), (22, 51), (42, 51), (22, 42)):
        b.sconce("warden", x, L, z)
    b.rubble(27, L, 48, 8)
    b.rubble(37, L, 36, 6)
    b.mark("foe/warden/warden", 32, L, 42, "west")
    # Shrine to the east.
    b.room(46, 36, 56, 46, L, L + 7, damp)
    b.arch(43, 40, 45, 42, L, 4)
    for z in range(40, 43):
        for y in range(L, L + 4):
            b.mark("gate/shrine", 44, y, z, "east")
    for x, z in ((46, 36), (56, 36), (46, 46), (56, 46)):
        b.pillar(x, z, L, L + 7)
    for z in range(36, 47):
        for x in range(46, 57):
            r = math.hypot(x - 51, z - 41)
            if r < 1.8:
                b.set(x, L - 1, z, "water")
                b.set(x, L - 2, z, "dynasty:ley_crystal")
            elif r < 3.2:
                b.set(x, L - 1, z, "dynasty:rune_tile", lit="true")
            elif r > 4.4 and speckle(x, 9, z) < 40 and b.at(x, L, z) == AIR:
                b.set(x, L, z, "moss_carpet")
    for x, z, h in ((55, 41, 2), (55, 42, 1), (51, 45, 2), (52, 45, 1), (50, 37, 1)):
        for y in range(h):
            b.set(x, L + y, z, "dynasty:ley_crystal")
    b.mark("shrine", 51, L, 41)


def bell(b):
    cx, cz, r = 30, 74, 13
    b.arch(29, 52, 31, 60, L, 5)
    for z in range(52, 61):
        for y in range(L - 2, L + 6):
            for x in (28, 32):
                if b.at(x, y, z) is None:
                    b.set(x, y, z, stone)
        for x in range(29, 32):
            b.set(x, L + 5, z, stone)
            b.set(x, L - 2, z, stone)
    for z in range(29, 32):
        for y in range(L, L + 5):
            b.mark("gate/bell", z, y, 53, "south")
    # An octagon under a stepped dome.
    def reach(x, z):
        dx, dz = abs(x - cx), abs(z - cz)
        return max(dx, dz, (dx + dz) * 0.72)
    for y in range(0, 20):
        lift = max(0, y - 10)
        radius = r - (lift ** 1.75) / 3.4
        for z in range(cz - r - 1, cz + r + 2):
            for x in range(cx - r - 1, cx + r + 2):
                q = reach(x, z)
                if q > r + 1:
                    continue
                if 2 <= y <= 18 and q <= radius:
                    b.set(x, y, z, AIR)
                elif b.at(x, y, z) is None or y < 2:
                    b.set(x, y, z, tiles if y == 1 else stone)
    b.box(29, 2, 60, 31, 7, 61, AIR)
    b.box(29, L - 1, 60, 31, L - 1, 60, tiles)
    for i, z in enumerate((61, 62)):
        for x in range(29, 32):
            b.box(x, 1, z, x, 3 - i, z, stone)
            b.stair(x, 3 - i, z, STAIRS, "north")
    # A moat, the great circle and four braziers whose light keeps the prelate whole.
    for z in range(cz - r, cz + r + 1):
        for x in range(cx - r, cx + r + 1):
            q, d = reach(x, z), math.hypot(x - cx, z - cz)
            if 11.4 < q <= 12.6 and abs(x - cx) > 2 and b.at(x, 2, z) == AIR:
                b.set(x, 1, z, "water")
            elif abs(d - 9.5) < 0.5 or abs(d - 4.5) < 0.5 or (abs(x - cx) == abs(z - cz) and 4 < d < 9.5):
                b.set(x, 1, z, "dynasty:rune_tile", lit="false")
                b.mark("rune/bell", x, 1, z)
    for k, (dx, dz) in enumerate(((-7, -7), (7, -7), (7, 7), (-7, 7))):
        b.set(cx + dx, 2, cz + dz, RELIEF)
        b.set(cx + dx, 3, cz + dz, "dynasty:ley_sconce", lit="false")
        b.mark("ward", cx + dx, 3, cz + dz)
    for dx, dz in ((-12, -4), (-12, 4), (12, -4), (12, 4), (-4, 12), (4, 12), (-5, -12), (5, -12)):
        b.box(cx + dx, 1, cz + dz, cx + dx, 10, cz + dz, COLUMN, axis="y")
        b.set(cx + dx, 11, cz + dz, RELIEF)
    # The bell, taller than two men, hung from the crown of the dome.
    profile = {9: 4.0, 10: 3.5, 11: 3.0, 12: 3.0, 13: 2.6, 14: 2.3, 15: 1.4}
    for y, rad in profile.items():
        for z in range(cz - 4, cz + 5):
            for x in range(cx - 4, cx + 5):
                d = math.hypot(x - cx, z - cz)
                if d <= rad + 0.3 and (d > rad - 0.9 or y >= 14):
                    b.set(x, y, z, BRONZE)
    b.box(cx, 16, cz, cx, 18, cz, "iron_chain", axis="y")
    b.mark("shard", cx, 9, cz)
    b.mark("foe/bell/prelate", cx, 2, cz, "north")
    # The gate home, in a niche at the far end.
    b.box(29, 2, 87, 31, 5, 88, AIR)
    for y in range(1, 7):
        for z in (87, 88, 89):
            for x in range(28, 33):
                if x in (28, 32) or z == 89 or y in (1, 6):
                    b.set(x, y, z, tiles if y == 1 else stone)
    b.box(29, 2, 89, 31, 4, 89, RELIEF)
    b.box(29, 1, 87, 31, 1, 88, "dynasty:rune_tile", lit="false")
    for x in range(29, 32):
        for z in (87, 88):
            b.mark("rune/gate", x, 1, z)
    b.mark("return", 30, 2, 88, "north")


def design():
    b = Vault()
    for part in (mound, entrance, antechamber, hall, corridor, scriptorium, cistern, warden, bell):
        part(b)
    # Whatever was built over the mound's turf has no flowers on it.
    for (x, y, z), (block, _) in list(b.cells.items()):
        if block in ("short_grass", "fern", "poppy", "cornflower") and b.at(x, y - 1, z) != "grass_block":
            b.set(x, y, z, AIR)
    return b


def main():
    b = design()
    b._connect()
    b._connect = lambda: None
    index = {}
    for i in range(len(CUTS_X) - 1):
        for k in range(len(CUTS_Z) - 1):
            x0, x1, z0, z1 = CUTS_X[i], CUTS_X[i + 1], CUTS_Z[k], CUTS_Z[k + 1]
            tile = Build(x1 - x0, z1 - z0)
            tile._connect = lambda: None
            tile.cells = {(x - x0, y, z - z0): c for (x, y, z), c in b.cells.items() if x0 <= x < x1 and z0 <= z < z1}
            name = f"vault/bell_{i}{k}"
            tile.save(TEMPLATES / f"imperium/{name}.nbt")
            here = [[m, x - x0, y, z - z0, f, True] for m, x, y, z, f in b.marks if x0 <= x < x1 and z0 <= z < z1]
            here.insert(0, ["tile", x0 - MIDDLE[0], 0, z0 - MIDDLE[1], "south", True])
            index[name] = {"function": "vault", "size": [tile.w, tile.height(), tile.d], "sink": G, "door": 0, "anchors": here}
    lines = [json.dumps(n) + ": " + json.dumps(v, separators=(",", ": ")) for n, v in index.items()]
    (RESOURCES / "imperium.json").write_text("{\n " + ",\n ".join(lines) + "\n}\n")
    print(len(b.cells), "blocks")


if __name__ == "__main__":
    main()
