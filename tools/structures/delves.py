"""The places under the land that nobody built a road to: vaults, barrows, mines, lairs, sunken wells and crypts.

Each kind of place has a style of its own and the same nine kinds of room. Rooms are joined at their ways: a way is a
stretch of wall, three blocks wide, that `delve/<kind>/arch` breaks open where the planner (dev.dynasty.terrain.Delves)
puts two rooms next to each other. A way nobody uses stays wall.

    python3 tools/structures/delves.py
"""
import json
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from kit import AIR, BACK, RIGHT, SIDES, Build, solid  # noqa: E402

RESOURCES = Path("dynasty-terrain/src/main/resources/data/dynasty/blueprints")
TEMPLATES = Path("dynasty-mod/src/main/resources/data/dynasty/structure")
STAND = 3       # Layer one stands on in every room.
DEPTH = 15      # Steps from the door down to the first room.
GROUND = STAND + DEPTH
SCONCE = "dynasty:ley_sconce"


def speckle(x, y, z, n=100):
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0x7FFFFFFF
    return (h ^ h >> 7 ^ h >> 13) % n


def mix(*shares):
    """A material of several blocks: ``mix((70, "a"), (30, "b"))``."""
    def block(x, y, z):
        h = speckle(x, y, z)
        for share, name in shares:
            h -= share
            if h < 0:
                return name
        return shares[-1][1]
    return block


def veins(plain, vein, seed, share=0.42, scale=5.0):
    """One material, and another that runs through it in patches."""
    return lambda x, y, z: (vein if noise(x, y, z, seed, scale) > share else plain)(x, y, z)


def noise(x, y, z, seed, scale=4.0):
    """Smooth, between -1 and 1."""
    x, y, z = x / scale + seed * 7.31, y / scale + seed * 3.17, z / scale + seed * 1.71
    return (math.sin(x * 1.7 + math.sin(z * 1.3 + y)) + math.sin(z * 1.9 + math.sin(x * 1.1 - y * 1.4)) + math.sin(y * 2.1 + x * 0.7 - z * 0.6)) / 3


class Style:
    """What a kind of place is made of."""
    name = ""
    wall = floor = roof = None
    pillar = None
    rubble = ()
    trim = "dynasty:imperial_stairs"
    puzzle = True           # Whether its lock is a riddle; otherwise whoever holds the room has to fall.
    traps = True

    def inside(self, dx, y, dz, hx, hz, h, seed):
        raise NotImplementedError

    def light(self, b, x, y, z, side):
        b.set(x, y, z, SCONCE, lit="false")
        b.mark("sconce", x, y, z)

    def dress(self, b, kind, room):
        pass


class Room(Build):
    def __init__(self, style, kind, w, h, d, seed):
        super().__init__(w, d, seed)
        self.style, self.kind, self.top, self.seed = style, kind, h, seed
        self.marks, self.path = [], set()

    def mark(self, kind, x, y, z, facing="south"):
        self.marks.append((kind, x, y, z, facing))

    def carve(self, hx, hz, h, ways, stand=STAND, cx=None, cz=None):
        """Hollows out the middle, a throat to every way, and lines all of it two blocks thick."""
        s = self.style
        cx, cz = self.w // 2 if cx is None else cx, self.d // 2 if cz is None else cz
        self.cx, self.cz, self.hx, self.hz, self.h = cx, cz, hx, hz, h
        hollow = set()
        for y in range(h):
            for z in range(2, self.d - 2):
                for x in range(2, self.w - 2):
                    if s.inside(x - cx, y, z - cz, hx, hz, h, self.seed):
                        hollow.add((x, stand + y, z))
        for side in ways:
            dx, dz = SIDES[side]
            x, z = cx, cz
            while 0 < x + dx < self.w - 1 and 0 < z + dz < self.d - 1:
                x, z = x + dx, z + dz
                for k in (-1, 0, 1):
                    for y in range(4 if k == 0 or not s.trim else 4):
                        hollow.add((x + k * abs(dz), stand + y, z + k * abs(dx)))
                    self.path.add((x + k * abs(dz), z + k * abs(dx)))
            for k in (-1, 0, 1):
                self.path.add((cx + k * abs(dz), cz + k * abs(dx)))
            self.mark("way/" + ("in" if side == "south" else "out"), x + dx, stand, z + dz, side)
        self.line(hollow)

    def line(self, hollow):
        s = self.style
        shell = set()
        for x, y, z in hollow:
            for ax in (-1, 0, 1):
                for ay in (-2, -1, 0, 1, 2):
                    for az in (-1, 0, 1):
                        shell.add((x + ax, y + ay, z + az))
        for x, y, z in shell - hollow:
            if 0 <= x < self.w and 0 <= z < self.d and y >= 0:
                under = (x, y + 1, z) in hollow
                over = (x, y - 1, z) in hollow
                self.set(x, y, z, s.floor if under else s.roof if over else s.wall)
        for c in hollow:
            self.set(*c, AIR)

    # --- what can be asked of a room ---

    def open(self, x, z, y=STAND):
        """Whether one can stand there and nothing is in the way of those who only pass through."""
        return self.at(x, y, z) == AIR and self.at(x, y + 1, z) == AIR and solid(self.at(x, y - 1, z)) and (x, z) not in self.path

    def ground(self, y=STAND):
        return [(x, z) for z in range(1, self.d - 1) for x in range(1, self.w - 1) if self.open(x, z, y)]

    def edge(self, y=STAND, corners=False):
        """Free places with their back to a wall, and the side the wall is on."""
        out = []
        for x, z in self.ground(y):
            backs = [side for side, (dx, dz) in SIDES.items() if solid(self.at(x + dx, y, z + dz)) and solid(self.at(x + dx, y + 1, z + dz))]
            if len(backs) == (2 if corners else 1):
                out.append((x, z, backs[0]))
        self.rng.shuffle(out)
        return out

    def ceiling(self, x, z, y=STAND):
        while self.at(x, y, z) == AIR:
            y += 1
        return y

    def lights(self, n, apart=6, y=STAND):
        done = []
        # A small round room has nothing but corners between its doors.
        for x, z, side in self.edge(y) + self.edge(y, True):
            if len(done) < n and all(math.hypot(x - a, z - c) >= apart for a, c in done):
                self.style.light(self, x, y, z, side)
                done.append((x, z))

    def scatter(self, n, *props, y=STAND):
        """Things that lie about on the floor."""
        spots = self.ground(y)
        self.rng.shuffle(spots)
        for (x, z), _ in zip(spots, range(n)):
            block = self.rng.choice(props)
            self.set(x, y, z, *([block] if isinstance(block, str) else [block[0]]), **({} if isinstance(block, str) else block[1]))

    def along(self, n, *props, y=STAND):
        """Things that stand against a wall and look away from it."""
        for (x, z, side), _ in zip(self.edge(y), range(n)):
            block = self.rng.choice(props)
            name, more = (block, {}) if isinstance(block, str) else block
            self.set(x, y, z, name, **{k: BACK[side] if v == "away" else side if v == "wall" else v for k, v in more.items()})

    def foes(self, n, kind="foe", y=STAND, far=4):
        """Where somebody will rise, away from the way in and from each other."""
        spots = [(x, z) for x, z in self.ground(y) if self.d - 1 - z > far and all(self.at(x + a, y, z + c) == AIR for a, c in SIDES.values())]
        self.rng.shuffle(spots)
        done = []
        for x, z in spots:
            if len(done) < n and all(math.hypot(x - a, z - c) >= 4 for a, c in done):
                self.mark(kind, x, y, z, "south")
                done.append((x, z))
        if len(done) < n:
            raise ValueError(f"{self.style.name}/{self.kind}: room for {len(done)} of {n} foes")

    def gate(self, side, inset=2, stand=STAND):
        """Cells of a throat that a grate can shut."""
        dx, dz = SIDES[side]
        x = self.cx if dx == 0 else inset if dx < 0 else self.w - 1 - inset
        z = self.cz if dz == 0 else inset if dz < 0 else self.d - 1 - inset
        for k in (-1, 0, 1):
            for y in range(4):
                self.mark("gate", x + k * abs(dz), stand + y, z + k * abs(dx), side)

    def column(self, x, z, y=STAND, broken=False):
        if self.at(x, y, z) != AIR:
            return
        top = self.ceiling(x, z, y)
        self.style.column(self, x, z, y, y + self.rng.randint(1, 3) if broken else top)

    def reach(self):
        """Every cell somebody on foot gets to from the way in."""
        start = next((x, y, z - 1) for k, x, y, z, _ in self.marks if k in ("way/in", "door"))
        been, todo = {start}, [start]
        free = lambda x, y, z: self.at(x, y, z) in (AIR, "water", None) or str(self.at(x, y, z)).endswith(("_carpet", "rail", "lichen", "cobweb"))  # noqa: E731
        while todo:
            x, y, z = todo.pop()
            for dx, dz in SIDES.values():
                for up in (1, 0, -1, -2, -3):
                    q = x + dx, y + up, z + dz
                    if not (0 <= q[0] < self.w and 0 <= q[2] < self.d and q[1] > 0) or not free(*q) or not free(q[0], q[1] + 1, q[2]) or up > 0 and not free(x, y + 2, z):
                        continue
                    if not free(q[0], q[1] - 1, q[2]):
                        if q not in been:
                            been.add(q)
                            todo.append(q)
                        break
        return been


# ---- the six styles

class Vault(Style):
    """The Imperium's other bells burned instead of drowning."""
    name = "vault"
    wall = staticmethod(mix((74, "dynasty:imperial_bricks"), (22, "dynasty:cracked_imperial_bricks"), (4, "blackstone")))
    floor = staticmethod(mix((84, "dynasty:imperial_tiles"), (11, "dynasty:cracked_imperial_bricks"), (5, "blackstone")))
    roof = staticmethod(mix((80, "dynasty:imperial_bricks"), (20, "dynasty:cracked_imperial_bricks")))
    rubble = ("dynasty:imperial_slab", "dynasty:cracked_imperial_bricks", "blackstone_slab")

    def inside(self, dx, y, dz, hx, hz, h, seed):
        return abs(dx) <= hx and abs(dz) <= hz and y < h - 2.4 * (abs(dx) / (hx + 0.5)) ** 4

    def column(self, b, x, z, y, top):
        b.box(x, y, z, x, top - 1, z, "dynasty:imperial_column", axis="y")
        for side, (dx, dz) in SIDES.items():
            b.soft(x + dx, y, z + dz, "dynasty:imperial_stairs", facing=BACK[side], half="bottom")

    def dress(self, b, kind, room):
        if kind in ("room", "hall", "lord"):
            ember(b, 1 if kind == "room" else 3)
        b.scatter(3, *self.rubble)
        b.along(2, ("decorated_pot", {"facing": "away"}), ("candle", {"candles": 3, "lit": "false"}))


def ember(b, n):
    """Cracks in the floor through which it still glows."""
    spots = b.ground()
    b.rng.shuffle(spots)
    for x, z in spots[:n]:
        for k in range(b.rng.randint(3, 6)):
            if b.open(x, z) and b.at(x, STAND - 1, z) is not None:
                b.set(x, STAND - 1, z, "magma_block" if k % 2 else "dynasty:cracked_imperial_bricks")
            dx, dz = b.rng.choice(list(SIDES.values()))
            x, z = x + dx, z + dz


class Barrow(Style):
    """Dry stone, each course a little further in than the one below, until they meet."""
    name = "barrow"
    wall = staticmethod(mix((38, "cobblestone"), (30, "mossy_cobblestone"), (18, "andesite"), (14, "stone_bricks")))
    floor = staticmethod(veins(mix((76, "packed_mud"), (24, "coarse_dirt")), mix((70, "cobblestone"), (30, "mossy_cobblestone")), 2, 0.3, 4.0))
    roof = staticmethod(mix((60, "polished_andesite"), (40, "andesite")))
    rubble = ("cobblestone_slab", "mossy_cobblestone_slab", "andesite_slab")
    trim = "cobblestone_stairs"
    puzzle = False
    traps = False

    def inside(self, dx, y, dz, hx, hz, h, seed):
        lean = max(0, y - 2) * 0.62
        return abs(dx) <= hx - lean and abs(dz) <= hz - lean and y < h

    def light(self, b, x, y, z, side):
        b.set(x, y, z, "chiseled_stone_bricks")
        b.set(x, y + 1, z, "candle", candles=4, lit="false")
        b.mark("sconce", x, y + 1, z)

    def column(self, b, x, z, y, top):
        b.box(x, y, z, x, top - 1, z, mix((55, "polished_andesite"), (45, "andesite")))

    def dress(self, b, kind, room):
        if kind in ("room", "hall", "store", "lord"):
            for x, z, side in b.edge()[:5 if kind == "hall" else 3]:
                bier(b, x, z, side)
        b.scatter(3, *self.rubble)
        b.scatter(2, ("skeleton_skull", {"rotation": b.rng.randint(0, 15)}), ("bone_block", {"axis": "x"}))
        b.along(2, ("decorated_pot", {"facing": "away"}))


def bier(b, x, z, side):
    """A slab along the wall with what is left of somebody."""
    dx, dz = SIDES[RIGHT[side]]
    cells = [(x + dx * k, z + dz * k) for k in (0, 1, 2)]
    if all(b.open(*c) for c in cells):
        for k, (a, c) in enumerate(cells):
            b.set(a, STAND, c, "polished_andesite" if k == 1 else "stone_bricks")
            b.set(a, STAND + 1, c, *("skeleton_skull",) if k == 0 else ("andesite_slab",), **({"rotation": 4} if k == 0 else {"type": "bottom"}))


class Mine(Style):
    """Pit props and rails, and what came up through the floor."""
    name = "mine"
    wall = staticmethod(veins(veins(mix((85, "stone"), (15, "cobblestone")), mix((80, "deepslate"), (20, "cobbled_deepslate")), 3, 0.1, 7.0), mix((90, "sculk"), (10, "tuff")), 5, 0.52, 3.5))
    floor = staticmethod(veins(mix((62, "tuff"), (26, "coarse_dirt"), (12, "cobbled_deepslate")), mix((94, "sculk"), (6, "tuff")), 9, 0.4, 3.5))
    roof = staticmethod(veins(mix((100, "stone")), mix((100, "deepslate")), 3, 0.1, 7.0))
    rubble = ("cobbled_deepslate_slab", "cobbled_deepslate", "tuff")
    trim = None
    puzzle = False
    traps = False

    def inside(self, dx, y, dz, hx, hz, h, seed):
        r = 0.9 * noise(dx, y, dz, seed)
        return abs(dx) <= hx - 0.5 + r and abs(dz) <= hz - 0.5 + r and y < h - 0.7 + r

    def light(self, b, x, y, z, side):
        b.set(x, y, z, "spruce_fence")
        b.set(x, y + 1, z, "lantern", hanging="false")

    def column(self, b, x, z, y, top):
        b.box(x, y, z, x, top - 1, z, "stripped_spruce_log", axis="y")

    def dress(self, b, kind, room):
        props(b)
        b.along(3, ("barrel", {"facing": "up"}), "coal_block", "raw_iron_block")
        b.scatter(4, *self.rubble)
        growth(b, 5 if kind in ("hall", "lord") else 2)


def props(b):
    """Frames of timber across the throats."""
    for z in range(2, b.d - 2, 4):
        a, c = b.cx - 2, b.cx + 2
        if all(solid(b.at(x, STAND, z)) for x in (a, c)) and all(b.at(x, STAND + 3, z) == AIR for x in range(a + 1, c)):
            for x in (a, c):
                b.box(x, STAND, z, x, STAND + 3, z, "stripped_spruce_log", axis="y")
            b.box(a, STAND + 4, z, c, STAND + 4, z, "stripped_spruce_log", axis="x")


def growth(b, n):
    """The blight: dark, damp, and with a light of its own."""
    spots = b.ground()
    b.rng.shuffle(spots)
    for cx, cz in spots[:n]:
        for x in range(cx - 2, cx + 3):
            for z in range(cz - 2, cz + 3):
                if math.hypot(x - cx, z - cz) < 1.6 + b.rng.random() and solid(b.at(x, STAND - 1, z)) and b.at(x, STAND, z) == AIR:
                    b.set(x, STAND - 1, z, "sculk")
        if b.open(cx, cz):
            b.set(cx, STAND, cz, b.rng.choice(["amethyst_cluster", "crying_obsidian"]), **{})


class Lair(Style):
    """Nobody made this. Somebody lives here."""
    name = "lair"
    wall = staticmethod(veins(mix((86, "stone"), (14, "cobblestone")), mix((60, "andesite"), (40, "mossy_cobblestone")), 6, 0.3, 5.0))
    floor = staticmethod(veins(mix((70, "coarse_dirt"), (30, "podzol")), mix((72, "stone"), (28, "mossy_cobblestone")), 4, 0.15, 4.0))
    roof = staticmethod(mix((70, "stone"), (30, "andesite")))
    rubble = ("cobblestone", "mossy_cobblestone_slab", "stone_slab")
    trim = None
    puzzle = False
    traps = False

    def inside(self, dx, y, dz, hx, hz, h, seed):
        r = 1 + 0.17 * noise(dx, y, dz, seed, 5.0)
        return (dx / (hx + 0.6)) ** 2 + (dz / (hz + 0.6)) ** 2 + (max(0, y - 1) / h) ** 2 < r

    def light(self, b, x, y, z, side):
        b.set(x, y - 1, z, "shroomlight")
        b.set(x, y, z, "brown_mushroom")

    def column(self, b, x, z, y, top):
        b.box(x, y, z, x, top - 1, z, mix((70, "stone"), (30, "andesite")))

    def dress(self, b, kind, room):
        b.scatter(5, *self.rubble)
        b.scatter(3 if kind != "lord" else 9, ("bone_block", {"axis": "x"}), ("bone_block", {"axis": "z"}), ("skeleton_skull", {"rotation": 3}))
        b.scatter(3, "moss_carpet", "cobweb")


class Well(Style):
    """Where the ley comes up, they dug down to it, and round."""
    name = "well"
    wall = staticmethod(mix((52, "dynasty:mossy_imperial_bricks"), (34, "dynasty:imperial_bricks"), (14, "dynasty:cracked_imperial_bricks")))
    floor = staticmethod(mix((66, "dynasty:imperial_tiles"), (34, "dynasty:mossy_imperial_bricks")))
    roof = staticmethod(mix((60, "dynasty:imperial_bricks"), (40, "dynasty:mossy_imperial_bricks")))
    rubble = ("dynasty:imperial_slab", "dynasty:mossy_imperial_bricks")

    def inside(self, dx, y, dz, hx, hz, h, seed):
        return (dx / (hx + 0.4)) ** 2 + (dz / (hz + 0.4)) ** 2 + (max(0, y - 2) / (h - 1.5)) ** 2.4 < 1

    def column(self, b, x, z, y, top):
        Vault.column(self, b, x, z, y, top)

    def dress(self, b, kind, room):
        if kind in ("room", "hall", "riddle"):
            pool(b, 1.9 if kind == "room" else 2.4, kind != "hall")
        spots = b.edge()
        for x, z, _ in spots[:4]:
            for y in range(b.rng.randint(1, 3)):
                if b.at(x, STAND + y, z) == AIR:
                    b.set(x, STAND + y, z, "dynasty:ley_crystal")
        b.scatter(4, "moss_carpet")


def pool(b, r, two):
    """Basins of bright water in the quarters of a room."""
    for sx in (-1, 1):
        for sz in ((sx,) if two else (-1, 1)):
            cx, cz = b.cx + sx * (b.hx * 0.52), b.cz + sz * (b.hz * 0.52)
            for z in range(b.d):
                for x in range(b.w):
                    if math.hypot(x - cx, z - cz) < r and b.open(x, z):
                        b.set(x, STAND - 1, z, "water")
                        b.set(x, STAND - 2, z, "dynasty:ley_crystal" if speckle(x, 3, z) < 75 else "dynasty:mossy_imperial_bricks")
                        b.set(x, STAND - 3, z, "dynasty:imperial_bricks")


class Crypt(Style):
    """Monks who buried their dead in the walls and then moved in with them."""
    name = "crypt"
    wall = staticmethod(mix((50, "stone_bricks"), (22, "cracked_stone_bricks"), (20, "mossy_stone_bricks"), (8, "bone_block")))
    floor = staticmethod(mix((60, "smooth_stone"), (24, "stone_bricks"), (16, "cracked_stone_bricks")))
    roof = staticmethod(mix((70, "stone_bricks"), (30, "mossy_stone_bricks")))
    rubble = ("stone_brick_slab", "cracked_stone_bricks", "cobblestone_slab")
    trim = "stone_brick_stairs"

    def inside(self, dx, y, dz, hx, hz, h, seed):
        return abs(dx) <= hx and abs(dz) <= hz and y < h - 1.8 * (min(abs(dx) / (hx + 0.5), 1)) ** 3

    def light(self, b, x, y, z, side):
        b.set(x, y, z, "polished_andesite")
        b.set(x, y + 1, z, "candle", candles=4, lit="false")
        b.mark("sconce", x, y + 1, z)

    def column(self, b, x, z, y, top):
        b.box(x, y, z, x, top - 1, z, "stone_bricks")
        b.set(x, y, z, "chiseled_stone_bricks")
        for side, (dx, dz) in SIDES.items():
            b.soft(x + dx, top - 1, z + dz, "stone_brick_stairs", facing=BACK[side], half="top")

    def dress(self, b, kind, room):
        niches(b)
        b.along(3, "bookshelf", ("skeleton_skull", {"rotation": 0}), ("decorated_pot", {"facing": "away"}))
        b.scatter(3, *self.rubble)
        if kind in ("hall", "lord"):
            for side in (-1, 1):
                for k in range(3):
                    x, z = b.cx + side * 3, b.cz + 2 + k * 2
                    if b.open(x, z) and b.open(x + side, z):
                        for i in (0, side):
                            b.set(x + i, STAND, z, "dark_oak_stairs", facing="south", half="bottom")


def niches(b):
    """Shelves for the dead, two high."""
    for x, z, side in b.edge()[::3]:
        dx, dz = SIDES[side]
        for y in (STAND, STAND + 1):
            c = x + dx, y + 1, z + dz
            if y == STAND and 1 < c[0] < b.w - 2 and 1 < c[2] < b.d - 2 and solid(b.at(c[0] + dx, c[1], c[2] + dz)):
                b.set(*c, "skeleton_skull", rotation={"south": 0, "west": 4, "north": 8, "east": 12}[side])


STYLES = [Vault(), Barrow(), Mine(), Lair(), Well(), Crypt()]


# ---- the nine rooms

def size(style, hx, hz):
    return hx * 2 + 7, hz * 2 + 7


def passage(s, seed):
    b = Room(s, "pass", 9, 10, 13, seed)
    b.carve(1, 3, 4, ("south", "north"))
    if s.trim is None:
        s.dress(b, "pass", None)
    # Not where the pit props stand.
    inset(b, b.cx + (2 if seed % 2 else -2), STAND, 8 if s.name == "mine" else 6)
    return b


def inset(b, x, y, z):
    """A light in the wall of a passage too narrow for one on its floor."""
    out = 1 if x > b.cx else -1
    if b.style.name in ("vault", "well"):
        b.set(x, y + 1, z, SCONCE, lit="false")
        b.mark("sconce", x, y + 1, z)
    elif b.style.name in ("barrow", "crypt"):
        b.set(x, y + 1, z, "candle", candles=4, lit="false")
        b.mark("sconce", x, y + 1, z)
    elif b.style.name == "lair":
        b.set(x, y + 1, z, "shroomlight")
    else:
        b.set(x, y + 1, z, "lantern", hanging="false")
    b.set(x, y, z, b.style.wall)
    b.set(x, y + 2, z, b.style.wall)
    b.set(x + out, y + 1, z, b.style.wall)


def bend(s, seed, side):
    b = Room(s, "bend", 11, 10, 11, seed)
    b.carve(2, 2, 5, ("south", side))
    b.lights(1)
    return b


def room(s, seed):
    w, d = size(s, 6, 6)
    b = Room(s, "room", w, 14, d, seed)
    b.carve(6, 6, 7, ("south", "north", "east", "west"))
    for x, z in ((-3, -3), (3, 3)) if seed % 2 else ((-3, 3), (3, -3), (-3, -3), (3, 3)):
        b.column(b.cx + x, b.cz + z, broken=b.rng.random() < 0.3)
    s.dress(b, "room", None)
    b.lights(4, 5)
    b.foes(2)
    return b


def stairs(s, seed):
    """Six down, going north."""
    b = Room(s, "stair", 9, 18, 15, seed)
    b.cx, b.cz = 4, 7
    hollow = set()
    for z in range(1, 14):
        up = min(6, max(0, z - 4))
        for x in (3, 4, 5):
            b.path.add((x, z))
            for y in range(STAND + up, STAND + up + 5 - (z in (1, 13))):
                hollow.add((x, y, z))
    b.line(hollow)
    for z in range(5, 11):
        for x in (3, 4, 5):
            b.set(x, STAND + z - 5, z, s.trim or "cobblestone_stairs", facing="south", half="bottom", shape="straight")
    inset(b, 2, STAND + 6, 12)
    inset(b, 6, STAND, 3)
    b.mark("way/in", 4, STAND + 6, 14, "south")
    b.mark("way/out", 4, STAND, 0, "north")
    return b


def hall(s, seed):
    w, d = size(s, 9, 11)
    b = Room(s, "hall", w, 18, d, seed)
    b.carve(9, 11, 10, ("south", "north", "east"))
    for z in (-7, -2, 3, 8):
        for x in (-5, 5):
            b.column(b.cx + x, b.cz + z, broken=b.rng.random() < 0.2)
    b.gate("north")
    s.dress(b, "hall", None)
    b.lights(5)
    b.mark("chief", b.cx, STAND, b.cz - 6, "south")
    b.foes(3, far=8)
    return b


def riddle(s, seed):
    """Four lamps that show in which order they want to be touched; or, where nobody thinks in riddles, a watch."""
    w, d = size(s, 7, 8)
    b = Room(s, "riddle", w, 14, d, seed)
    b.carve(7, 8, 7, ("south", "north"))
    b.gate("north")
    if s.puzzle:
        base = {"vault": "dynasty:imperial_relief", "well": "dynasty:imperial_relief"}.get(s.name, "chiseled_stone_bricks")
        for n, (x, z) in enumerate(((-4, 4), (4, 1), (-4, -3), (4, -5))):
            b.set(b.cx + x, STAND, b.cz + z, base)
            b.set(b.cx + x, STAND + 1, b.cz + z, SCONCE, lit="false")
            b.mark(f"lamp/{n}", b.cx + x, STAND + 1, b.cz + z)
        if s.traps:
            for n, dz in enumerate((3, -1)):
                for x in range(-7, 8):
                    if b.at(b.cx + x, STAND, b.cz + dz) == AIR and solid(b.at(b.cx + x, STAND - 1, b.cz + dz)):
                        b.set(b.cx + x, STAND - 1, b.cz + dz, "dynasty:rune_tile", lit="false")
                        b.mark(f"trap/{n}", b.cx + x, STAND - 1, b.cz + dz)
        b.lights(4)
    else:
        s.dress(b, "riddle", None)
        b.lights(3)
        b.foes(4)
    return b


def store(s, seed):
    b = Room(s, "store", 13, 12, 13, seed)
    b.carve(3, 3, 5, ("south",))
    b.path -= {(x, z) for x, z in b.path if z < b.cz}
    z = b.cz - 3
    while not b.open(b.cx, z):
        z += 1
    b.set(b.cx, STAND, z, "dynasty:strongbox", facing="south", open="false")
    b.mark("cache/store", b.cx, STAND, z, "south")
    b.path |= {(b.cx, z + 1), (b.cx, z + 2)}
    s.dress(b, "store", None)
    b.lights(1)
    return b


def lord(s, seed):
    """Where whoever this place belongs to waits. Behind them lies what they are waiting over, and a quick way home."""
    w, d = size(s, 13, 13)
    b = Room(s, "lord", w, 20, d + 8, seed)
    b.carve(13, 13, 13, ("south",), cz=8 + (d - 1) // 2)
    # The hoard: a niche in the north wall, barred until its keeper is gone.
    z0 = min(z for x, y, z in b.cells if b.at(x, y, z) == AIR and x == b.cx and y == STAND)
    hollow = {(x, y, z) for x in range(b.cx - 2, b.cx + 3) for y in range(STAND, STAND + 4) for z in range(2, 6)}
    throat = {(x, y, z) for x in range(b.cx - 1, b.cx + 2) for y in range(STAND, STAND + 4) for z in range(6, z0)}
    kept = {c: b.cells[c] for c in b.cells if b.cells[c][0] == AIR}
    b.line(hollow | throat)
    b.cells.update({c: v for c, v in kept.items()})
    for x in range(b.cx - 1, b.cx + 2):
        for y in range(STAND, STAND + 4):
            b.mark("hoard", x, y, 7, "north")
    b.set(b.cx - 1, STAND, 2, "dynasty:strongbox", facing="south", open="false")
    b.mark("cache/hoard", b.cx - 1, STAND, 2, "south")
    b.set(b.cx + 1, STAND - 1, 3, "dynasty:rune_tile", lit="false")
    b.mark("home", b.cx + 1, STAND, 3, "south")
    b.path |= {(x, z) for x in range(b.cx - 2, b.cx + 3) for z in range(0, 9)} | {(b.cx + x, b.cz + z) for x in range(-3, 4) for z in range(-3, 4)}
    for k in range(8):
        a = (k + 0.5) * math.pi / 4
        b.column(round(b.cx + 9.4 * math.cos(a)), round(b.cz + 9.4 * math.sin(a)), broken=b.rng.random() < 0.25)
    for r, n in ((7, 44),):
        for k in range(n):
            x, z = round(b.cx + r * math.cos(2 * math.pi * k / n)), round(b.cz + r * math.sin(2 * math.pi * k / n))
            if s.traps and solid(b.at(x, STAND - 1, z)) and b.at(x, STAND, z) == AIR and b.at(x, STAND - 1, z) != "dynasty:rune_tile":
                b.set(x, STAND - 1, z, "dynasty:rune_tile", lit="false")
                b.mark("ring", x, STAND - 1, z)
    HEARTS[s.name](b)
    s.dress(b, "lord", None)
    b.lights(8)
    if s.name in ("barrow", "crypt", "lair"):
        # What burns along the walls does not reach the middle of so wide a hall.
        for x, z in ((-4, 0), (4, 0), (0, -4), (0, 4)):
            top = b.ceiling(b.cx + x, b.cz + z)
            low = min(STAND + 5, top - 1)
            if low < STAND + 4:
                continue
            vines = s.name == "lair"
            for y in range(low + 1, top):
                b.set(b.cx + x, y, b.cz + z, "cave_vines_plant" if vines else "iron_chain", **({"berries": "true"} if vines else {"axis": "y"}))
            if vines:
                b.set(b.cx + x, low, b.cz + z, "cave_vines", age="25", berries="true")
            else:
                b.set(b.cx + x, low, b.cz + z, "lantern", hanging="true")
    b.gate("south", 3)
    b.mark("lord", b.cx, STAND, b.cz, "south")
    for k, (x, z) in enumerate(((-6, -3), (6, -3))):
        for r in range(4):
            if b.at(b.cx + x, STAND, b.cz + z + r) == AIR:
                b.mark("help", b.cx + x, STAND, b.cz + z + r)
                break
    return b


# What each lord's hall is built around. The middle stays free to fight in.

def dais(b, block, stairs, deep=5, wide=4):
    """A raised floor before the north wall."""
    z0 = next(z for z in range(b.d) if b.at(b.cx + 3, STAND, z) == AIR)
    for z in range(z0, z0 + deep):
        for side in (-1, 1):
            for x in range(3, 3 + wide):
                if b.at(b.cx + side * x, STAND, z) == AIR:
                    if z == z0 + deep - 1:
                        b.stair(b.cx + side * x, STAND, z, stairs, "north")
                    else:
                        b.set(b.cx + side * x, STAND, z, block)
    return z0


def bell(b):
    """Another bell, over the middle, and coals in front of it."""
    profile = {8: 3.6, 9: 3.1, 10: 2.7, 11: 1.8}
    for y, r in profile.items():
        for z in range(-4, 5):
            for x in range(-4, 5):
                q = math.hypot(x, z)
                if q <= r + 0.3 and (q > r - 0.9 or y == 11) and b.at(b.cx + x, STAND + y, b.cz + z) == AIR:
                    b.set(b.cx + x, STAND + y, b.cz + z, "dynasty:bell_bronze")
    y = STAND + 12
    while b.at(b.cx, y, b.cz) == AIR:
        b.set(b.cx, y, b.cz, "iron_chain", axis="y")
        y += 1
    for sx in (-1, 1):
        for sz in (-1, 1):
            for k in range(3):
                x, z = b.cx + sx * (11 - k), b.cz + sz * (9 + k)
                if b.at(x, STAND, z) == AIR:
                    b.set(x, STAND, z, "dynasty:imperial_relief")
                    b.set(x, STAND + 1, z, "magma_block")
    dais(b, "dynasty:imperial_tiles", "dynasty:imperial_stairs")


def ship(b):
    """They buried him in his ship, and he did not stay in it."""
    dais(b, "polished_andesite", "cobblestone_stairs", 4, 3)
    for side in (-1, 1):
        x0, n = b.cx + side * 10, 7
        for k in range(-n, n + 1):
            z, bow = b.cz + k, abs(k) / n
            half = 1.6 * (1 - bow ** 2.4)
            high = 1 + (1 if bow > 0.6 else 0) + (2 if abs(k) == n else 0)
            for x in range(-2, 3):
                if b.at(x0 + x, STAND, z) != AIR:
                    continue
                if abs(x) <= half - 0.6:
                    b.set(x0 + x, STAND, z, "spruce_slab", type="bottom")
                elif abs(x) <= half + 0.5:
                    b.box(x0 + x, STAND, z, x0 + x, STAND + high - 1, z, "dark_oak_planks")


def heart(b):
    """It has grown a heart, up where the shaft used to be."""
    for y in range(6, 14):
        r = 3.4 * math.sin((y - 5) / 9 * math.pi) ** 0.7
        for z in range(-4, 5):
            for x in range(-4, 5):
                if math.hypot(x, z) + 0.5 * noise(x, y, z, 3, 2.0) < r and b.at(b.cx + x, STAND + y, b.cz + z) in (AIR, None):
                    b.set(b.cx + x, STAND + y, b.cz + z, "crying_obsidian" if speckle(x, y, z) < 24 else "sculk")
    for k in range(6):
        a = k * math.pi / 3 + 0.4
        x, z = round(b.cx + 5.4 * math.cos(a)), round(b.cz + 5.4 * math.sin(a))
        top = b.ceiling(x, z)
        b.box(x, top - 1 - k % 3, z, x, top - 1, z, "sculk")


def nest(b):
    """Everything it ever ate."""
    for sx, sz in ((-1, -1), (1, -1), (1, 1)):
        for z in range(-3, 4):
            for x in range(-3, 4):
                h = 2.6 - math.hypot(x, z) + 0.6 * noise(x, 0, z, 4, 1.5)
                cx, cz = b.cx + sx * 7 + x, b.cz + sz * 7 + z
                for y in range(int(max(0, h))):
                    if b.at(cx, STAND + y, cz) == AIR:
                        b.set(cx, STAND + y, cz, "bone_block" if speckle(cx, y, cz) < 45 else "hay_block" if y == 0 else "moss_block")


def spring(b):
    """A crystal the size of a house, hanging point down over the place where the ley comes up."""
    for y in range(5, 15):
        r = 0.4 + (y - 5) * 0.42
        for z in range(-5, 6):
            for x in range(-5, 6):
                if abs(x) + abs(z) <= r * 1.2 and b.at(b.cx + x, STAND + y, b.cz + z) == AIR:
                    b.set(b.cx + x, STAND + y, b.cz + z, "dynasty:ley_crystal")
    dais(b, "dynasty:mossy_imperial_bricks", "dynasty:imperial_stairs", 4, 3)


def choir(b):
    """An altar, and stalls down both sides for those who still sing."""
    z0 = dais(b, "smooth_stone", "stone_brick_stairs", 5, 5)
    for side in (-1, 1):
        b.set(b.cx + side * 4, STAND + 1, z0 + 1, "chiseled_stone_bricks")
        b.set(b.cx + side * 4, STAND + 2, z0 + 1, "candle", candles=4, lit="false")
        b.mark("sconce", b.cx + side * 4, STAND + 2, z0 + 1)
        for k in range(-5, 6):
            x, z = b.cx + side * 11, b.cz + k
            if k % 5 and b.at(x, STAND, z) == AIR:
                b.stair(x, STAND, z, "dark_oak_stairs", "west" if side < 0 else "east")
                b.set(x + side, STAND, z, "dark_oak_planks")
                b.set(x + side, STAND + 1, z, "dark_oak_slab", type="bottom")


HEARTS = {"vault": bell, "barrow": ship, "mine": heart, "lair": nest, "well": spring, "crypt": choir}


def arch(s):
    """Breaks through the two walls between neighbouring ways."""
    b = Room(s, "arch", 3, 5, 2, 1)
    for z in (0, 1):
        for x in range(3):
            b.set(x, 0, z, s.floor)
            for y in range(1, 5):
                b.set(x, y, z, AIR)
        if s.trim:
            b.stair(0, 4, z, s.trim, "west", "top")
            b.stair(2, 4, z, s.trim, "east", "top")
    return b


# ---- what can be seen from above

W, D = 25, 37
MX, MZ = 12, 24        # The middle of the levelled ground, and of the mound.


def heap(b, r, high, top="grass_block", core="dirt", z0=MZ - 4, stretch=1.0):
    """A mound over the head of the stairs."""
    for z in range(D):
        for x in range(W):
            q = math.hypot(x - MX, (z - z0) * stretch) / r
            h = high * (1 - q ** 2.2) + 0.45 * noise(x, 0, z, 3)
            if q > 1 or h < 0.6:
                continue
            for y in range(GROUND, GROUND + int(h) + 1):
                b.set(x, y, z, (top if y == GROUND + int(h) else core))


def mouth(s, seed):
    b = Room(s, "mouth", W, 40, D, seed)
    b.cx, b.cz = MX, MZ
    door = 29
    {"vault": over_vault, "barrow": over_barrow, "mine": over_mine, "lair": over_lair, "well": over_well, "crypt": over_crypt}[s.name](b, door)
    # The way down: a short landing behind the door, then one step after the other.
    hollow = set()
    for z in range(1, door + 1):
        down = min(DEPTH, max(0, door - 5 - z))
        for x in range(MX - 1, MX + 2):
            for y in range(GROUND - down, GROUND - down + (4 if z > door - 3 or z < 4 else 5)):
                hollow.add((x, y, z))
    before = dict(b.cells)
    b.line(hollow)
    # In front of the door, and wherever the shell would stand in the open, the land stays as it is.
    for (x, y, z) in list(b.cells):
        if z > door - 1 and (x, y, z) not in hollow:
            if (x, y, z) in before:
                b.cells[x, y, z] = before[x, y, z]
            else:
                del b.cells[x, y, z]
    for z in range(door - 5 - DEPTH, door - 5):
        for x in range(MX - 1, MX + 2):
            b.set(x, GROUND - (door - 5 - z), z, s.trim or "cobblestone_stairs", facing="south", half="bottom", shape="straight")
    b.path |= {(x, z) for x in range(MX - 2, MX + 3) for z in range(D)}
    for z in (door - 4, 7):
        y = GROUND - min(DEPTH, max(0, door - 5 - z))
        for x in (MX - 2, MX + 2):
            if s.name in ("vault", "well"):
                b.set(x, y + 1, z, SCONCE, lit="false")
                b.set(x + (1 if x > MX else -1), y + 1, z, s.wall)
                b.mark("sconce", x, y + 1, z)
            else:
                b.set(x, y + 2, z, "lantern", hanging="false")
                b.set(x + (1 if x > MX else -1), y + 2, z, s.wall)
                b.set(x, y + 3, z, s.wall)
    for x in range(MX - 1, MX + 2):
        for y in range(GROUND, GROUND + 4):
            b.mark("door", x, y, door - 1, "south") if (x, y) == (MX, GROUND) else None
            b.mark("seal", x, y, door - 2, "south")
    b.mark("step", MX, GROUND, door + 4, "south")
    b.mark("way/out", MX, STAND, 0, "north")
    return b


def portal(b, door, wall, lintel, high=5, wide=3):
    for x, y, z in [c for c in b.cells if c[2] > door and abs(c[0] - MX) < 8]:
        del b.cells[x, y, z]
    b.box(MX - wide, GROUND, door - 2, MX + wide, GROUND + high, door, wall)
    b.box(MX - wide, GROUND + high, door, MX + wide, GROUND + high, door, lintel)
    b.box(MX - wide, GROUND - 1, door - 2, MX + wide, GROUND - 1, door + 3, wall)


def over_vault(b, door):
    heap(b, 11.5, 7.5)
    portal(b, door, b.style.wall, "dynasty:imperial_relief", 6, 4)
    for x in (MX - 3, MX + 3):
        b.box(x, GROUND, door + 1, x, GROUND + 4, door + 1, "dynasty:imperial_column", axis="y")
        b.set(x, GROUND + 5, door + 1, "dynasty:imperial_relief")
        b.set(x, GROUND - 1, door + 1, b.style.wall)
    for x, h in ((MX - 6, 3), (MX + 7, 1)):
        b.set(x, GROUND - 1, door + 3, b.style.wall)
        b.box(x, GROUND, door + 3, x, GROUND + h, door + 3, "dynasty:imperial_column", axis="y")


def over_barrow(b, door):
    heap(b, 11.8, 6.6, stretch=0.82, z0=MZ - 7)
    stone_ = mix((60, "andesite"), (40, "mossy_cobblestone"))
    portal(b, door, stone_, "polished_andesite", 4, 3)
    b.box(MX - 4, GROUND + 5, door - 1, MX + 4, GROUND + 5, door + 1, "polished_andesite")
    for x in (MX - 3, MX + 3):
        b.box(x, GROUND - 1, door + 1, x, GROUND + 4, door + 1, stone_)
    for k in range(5):
        for side in (-1, 1):
            x, z = MX + side * (5 + k), door + 1 + round(1.5 * math.sin(k * 0.9))
            b.set(x, GROUND - 1, z, "andesite")
            b.box(x, GROUND, z, x, GROUND + (2, 3, 1, 2, 0)[k], z, stone_)


def over_mine(b, door):
    rock = mix((62, "stone"), (22, "andesite"), (16, "coarse_dirt"))
    heap(b, 11.6, 8, rock, rock)
    portal(b, door, mix((60, "stone"), (40, "cobblestone")), "stripped_spruce_log", 5, 3)
    for z in (door + 1, door + 3):
        for x in (MX - 2, MX + 2):
            b.set(x, GROUND - 1, z, "cobblestone")
            b.box(x, GROUND, z, x, GROUND + 4, z, "stripped_spruce_log", axis="y")
        b.box(MX - 3, GROUND + 5, z, MX + 3, GROUND + 5, z, "stripped_spruce_log", axis="x")
    for x in range(MX - 3, MX + 4):
        b.set(x, GROUND + 5, door + 2, "spruce_slab", type="bottom")
    for x, z, block in ((MX - 5, door + 2, "barrel"), (MX - 5, door + 3, "coal_block"), (MX + 5, door + 2, "raw_iron_block"), (MX + 6, door + 2, "cobbled_deepslate")):
        b.set(x, GROUND, z, block, **({"facing": "up"} if block == "barrel" else {}))
    for x, z in ((MX + 5, door + 4), (MX + 6, door + 4), (MX - 6, door + 1)):
        b.set(x, GROUND - 1, z, "sculk")


def over_lair(b, door):
    rock = mix((58, "stone"), (26, "andesite"), (16, "mossy_cobblestone"))
    heap(b, 11.8, 9, rock, rock)
    for x, y, z in [c for c in b.cells if c[2] > door and abs(c[0] - MX) < 8]:
        del b.cells[x, y, z]
    for x in range(MX - 5, MX + 6):
        for y in range(GROUND, GROUND + 7):
            for z in (door - 2, door - 1, door):
                if math.hypot((x - MX) / 5.2, (y - GROUND) / 7.2) + 0.12 * noise(x, y, z, 5, 2.5) < 1:
                    b.set(x, y, z, rock)
    b.box(MX - 2, GROUND - 1, door - 2, MX + 2, GROUND - 1, door + 1, "coarse_dirt")
    for x, z in ((MX - 4, door + 2), (MX + 3, door + 3), (MX + 5, door + 1)):
        b.set(x, GROUND, z, "bone_block", axis="x")
    b.set(MX - 3, GROUND, door + 3, "skeleton_skull", rotation="2")


def over_well(b, door):
    portal(b, door, b.style.wall, "dynasty:imperial_relief", 5, 3)
    # A ring of columns around the head of the stairs, open to the sky before the ley broke it.
    b.box(MX - 3, GROUND, door - 8, MX + 3, GROUND + 5, door - 1, b.style.wall)
    b.box(MX - 2, GROUND + 6, door - 7, MX + 2, GROUND + 6, door - 1, "dynasty:imperial_slab", type="bottom")
    for k in range(12):
        a = k * math.pi / 6
        x, z = round(MX + 10 * math.sin(a)), round(MZ + 10 * math.cos(a))
        if abs(x - MX) < 3 and z > MZ:
            continue
        h = (5, 2, 4, 1, 5, 3)[k % 6]
        b.set(x, GROUND - 1, z, "dynasty:mossy_imperial_bricks")
        b.box(x, GROUND, z, x, GROUND + h - 1, z, "dynasty:imperial_column", axis="y")
        b.set(x, GROUND + h, z, "dynasty:imperial_relief" if h == 5 else "dynasty:imperial_slab", **({} if h == 5 else {"type": "bottom"}))
    for x, z, h in ((MX - 5, MZ - 3, 3), (MX - 6, MZ - 3, 1), (MX + 5, MZ - 5, 2), (MX + 6, MZ + 1, 1), (MX - 5, MZ + 4, 1)):
        b.set(x, GROUND - 1, z, "dynasty:mossy_imperial_bricks")
        b.box(x, GROUND, z, x, GROUND + h - 1, z, "dynasty:ley_crystal")


def over_crypt(b, door):
    # A chapel that lost its roof.
    s = b.style
    b.box(MX - 5, GROUND - 1, door - 12, MX + 5, GROUND - 1, door, s.floor)
    for z in range(door - 12, door + 1):
        for x in range(MX - 5, MX + 6):
            if x in (MX - 5, MX + 5) or z in (door - 12, door):
                h = 5 + round(2.2 * noise(x, 0, z, 8, 3.0))
                if z == door:
                    h = max(5, 9 - abs(x - MX))
                b.box(x, GROUND, z, x, GROUND + h, z, s.wall)
                if x in (MX - 5, MX + 5) and (z - door) % 4 == 2 and h > 3:
                    b.box(x, GROUND + 2, z, x, GROUND + 3, z, "iron_bars")
    for x in range(MX - 1, MX + 2):
        b.set(x, GROUND + 6, door, "iron_bars")
    # The stairs go down where the altar stood; what is around them keeps people from falling in.
    b.box(MX - 2, GROUND, door - 9, MX + 2, GROUND + 5, door - 1, s.wall)
    b.box(MX - 2, GROUND + 6, door - 9, MX + 2, GROUND + 6, door - 1, "stone_brick_slab", type="bottom")
    for x, z in ((MX - 8, door - 2), (MX - 8, door + 1), (MX + 8, door - 4), (MX + 8, door), (MX - 8, door - 6)):
        b.set(x, GROUND - 1, z, "coarse_dirt")
        b.set(x, GROUND, z, "chiseled_stone_bricks")
        b.set(x, GROUND + 1, z, "stone_brick_slab", type="bottom")


# ---- writing them down

def rooms(s, n):
    seed = 100 * n
    yield "mouth", mouth(s, seed + 1)
    yield "pass", passage(s, seed + 2)
    yield "bend_e", bend(s, seed + 3, "east")
    yield "bend_w", bend(s, seed + 4, "west")
    yield "room_a", room(s, seed + 5)
    yield "room_b", room(s, seed + 6)
    yield "room_c", room(s, seed + 7)
    yield "stair", stairs(s, seed + 8)
    yield "hall", hall(s, seed + 9)
    yield "riddle", riddle(s, seed + 10)
    yield "store", store(s, seed + 11)
    yield "lord", lord(s, seed + 12)
    yield "arch", arch(s)


WALKED = ("foe", "chief", "lord", "cache", "lamp", "home", "help", "way/out")


def check(name, b):
    """Whatever matters in a room can be walked to from its way in."""
    if b.kind == "arch":
        return
    been = b.reach()
    for kind, x, y, z, _ in b.marks:
        if kind.startswith(WALKED):
            if not any((x + dx, y + dy, z + dz) in been for dx in (-1, 0, 1) for dy in (-2, -1, 0, 1) for dz in (-1, 0, 1)):
                raise ValueError(f"nobody can walk to {kind} in {name}")


def build():
    out = {}
    for n, s in enumerate(STYLES, 1):
        for name, b in rooms(s, n):
            check(f"{s.name}/{name}", b)
            out[f"{s.name}/{name}"] = b
    return out


def main():
    index = {}
    for name, b in build().items():
        kind = name.split("/")[1]
        b.save(TEMPLATES / f"delve/{name}.nbt")
        index[name] = {"function": kind.split("_")[0], "size": [b.w, b.height(), b.d], "sink": GROUND if kind == "mouth" else 1 if kind == "arch" else STAND, "door": 0,
                       "anchors": [[k, x, y, z, f, True] for k, x, y, z, f in b.marks]}
    lines = [json.dumps(n) + ": " + json.dumps(v, separators=(",", ": ")) for n, v in index.items()]
    (RESOURCES / "delve.json").write_text("{\n " + ",\n ".join(lines) + "\n}\n")
    print(len(index), "rooms")


if __name__ == "__main__":
    main()
