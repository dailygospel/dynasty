"""Other gates, other keeps and timber defences, so that a town or castle can be told from the next at first sight."""
import math

from kit import AIR, Build
from ostrane import SHINGLE, SLATE, TILE, WALK, arrow_slit, ashlar, boards, building, corbels, flags, frame, gatehouse, hollow, ladder, square


# --- Gates -----------------------------------------------------------------------------------------------------------

def hoarding(b, top, roof):
    """One great tower: a timber gallery juts out all round under a tall roof."""
    corbels(b, 0, 0, 14, 10, top)
    frame(b, 0, top + 1, 0, 14, top + 4, 10, (5, 9), (5,), infill=boards)
    hollow(b, 1, top + 1, 1, 13, top + 4, 9)
    for x in (2, 7, 12):
        for z in (0, 10):
            b.box(x, top + 2, z, x, top + 3, z, "iron_bars")
    b.beam(1, top + 4, 5, 13, top + 4, 5, "dark_oak_log")
    b.set(7, top + 3, 5, "lantern", hanging="true")
    b.hip(0, 0, 14, 10, top + 5, *roof, steep=True, cap="polished_blackstone_wall")


def gate_house(b, top, roof):
    """A dwelling on top of the arch, as in towns that have long been at peace."""
    frame(b, 1, top + 1, 1, 13, top + 3, 9, (4, 7, 10), (5,))
    hollow(b, 2, top + 1, 2, 12, top + 3, 8)
    for x in (3, 5, 9, 11):
        b.window(x, top + 2, 9, "south", box="allium")
        b.window(x, top + 2, 1, "north")
    b.beam(2, top + 3, 5, 12, top + 3, 5, "dark_oak_log")
    b.set(7, top + 2, 5, "lantern", hanging="true")
    b.gable(0, 0, 14, 10, top + 3, "x", *roof, steep=True, fill="dynasty:plaster")


@building("town/gatehouse_b", "gate", 15, 11)
def gatehouse_b(b):
    gatehouse(b, 3, SLATE, 14, "blue", hoarding)


@building("town/gatehouse_c", "gate", 15, 11)
def gatehouse_c(b):
    gatehouse(b, 3, TILE, 11, "yellow", gate_house)


# --- Round towers ----------------------------------------------------------------------------------------------------

def disc(cx, cz, r):
    n = int(r) + 1
    return {(cx + x, cz + z) for x in range(-n, n + 1) for z in range(-n, n + 1) if math.hypot(x, z) <= r}


def shell(cells):
    return {(x, z) for x, z in cells if any((x + i, z + k) not in cells for i in (-1, 0, 1) for k in (-1, 0, 1))}


def drum(b, cx, cz, r, floors, top):
    """A round tower: walls up to ``top``, a floor at each height in ``floors``."""
    cells = disc(cx, cz, r)
    wall = shell(cells)
    for x, z in cells:
        for y in range(top + 1):
            b.set(x, y, z, ashlar if (x, z) in wall else AIR)
        for y in floors:
            if (x, z) not in wall:
                b.set(x, y, z, flags if y in (0, top) else boards)
    return cells, wall


def cone(b, cx, cz, r, y, block, slope=0.62):
    k = 0
    while r - slope * k > 0.4:
        inner = r - slope * k - 2.2
        for x, z in disc(cx, cz, r - slope * k):
            if math.hypot(x - cx, z - cz) > inner and 0 <= x < b.w and 0 <= z < b.d:
                b.set(x, y + k, z, block)
        k += 1
    b.box(cx, y + k, cz, cx, y + k + 1, cz, "polished_blackstone_wall")


@building("town/corner_tower_d", "tower", 9, 9)
def corner_tower_d(b):
    """A drum under a cone."""
    top = 16
    drum(b, 4, 4, 4.4, (0, WALK, 12), top)
    for x, z in ((0, 4), (4, 0)):
        b.box(x, WALK + 1, z, x, WALK + 2, z, AIR)
        b.set(x, WALK, z, flags)
        b.set(x, WALK + 3, z, "chiseled_stone_bricks")
    ladder(b, 2, 1, 2, 12, "south")
    for y in (4, 14):
        arrow_slit(b, 8, y, 4)
        arrow_slit(b, 4, y, 8)
    for x, z in ((0, 4), (4, 0)):
        arrow_slit(b, x, 14, z)
    b.set(4, WALK - 1, 4, "lantern", hanging="true")
    b.set(4, 11, 4, "lantern", hanging="true")
    b.set(5, 1, 6, "barrel", facing="up")
    cone(b, 4, 4, 4.4, top + 1, "deepslate_tiles")


# --- Keeps -----------------------------------------------------------------------------------------------------------

def spiral(b, x0, z0, floors):
    """A stair that winds round a newel in a turret of five by five, from the landing at each floor to the next."""
    b.box(x0 + 1, 1, z0 + 1, x0 + 3, floors[-1], z0 + 3, AIR)
    b.box(x0 + 2, 1, z0 + 2, x0 + 2, floors[-1], z0 + 2, "stone_bricks")
    ring = [(1, 2, "north"), (1, 1, "north"), (2, 1, "east"), (3, 1, "east"), (3, 2, "south"), (3, 3, "south"), (2, 3, "west")]
    for lower, upper in zip(floors, floors[1:]):
        for i, (x, z, up) in enumerate(ring):
            if i < upper - lower:
                b.stair(x0 + x, lower + 1 + i, z0 + z, "stone_brick_stairs", up)
                if i:
                    b.set(x0 + x, lower + i, z0 + z, "stone_bricks")
            else:
                b.set(x0 + x, upper, z0 + z, "stone_bricks")
        b.set(x0 + 1, upper, z0 + 3, "stone_bricks")
        b.set(x0 + 2, lower + 5, z0 + 1, "wall_torch", facing="north")
        b.set(x0 + 2, lower + 3, z0 + 3, "wall_torch", facing="south")


def turret(b, x0, z0, floors, top, roof):
    b.ring(x0, 0, z0, x0 + 4, top, z0 + 4, ashlar)
    b.box(x0 + 1, 0, z0 + 1, x0 + 3, 0, z0 + 3, flags)
    b.box(x0 + 1, floors[-1], z0 + 1, x0 + 3, top, z0 + 3, AIR)
    spiral(b, x0, z0, floors)
    for y in range(4, top - 1, 6):
        b.box(x0 + 2, y, z0, x0 + 2, y + 1, z0, "iron_bars")
        b.box(x0 + 4, y, z0 + 2, x0 + 4, y + 1, z0 + 2, "iron_bars")
    b.hip(x0, z0, x0 + 4, z0 + 4, top + 1, *roof, steep=True, cap="polished_blackstone_wall")


def rooms(b, x0, z0, x1, z1, floors, west):
    """Stores below, a hall above them and the lord's chamber over that. ``west`` is where the hearths stand."""
    c = (x0 + x1) // 2
    m = (z0 + z1) // 2
    for x, z in ((x0 + 1, z1 - 1), (x0 + 1, z1 - 2), (x0 + 2, z1 - 1), (x1 - 1, z1 - 1)):
        b.set(x, 1, z, "barrel", facing="up")
    b.set(x0 + 1, 2, z1 - 1, "barrel", facing="east")
    b.set(c, 1, z0 + 1, "smoker", facing="south")
    b.set(c + 1, 1, z0 + 1, "water_cauldron", level="3")
    y = floors[1] + 1
    b.stair(c, y, z0 + 1, "polished_blackstone_stairs", "north")
    for x in range(c - 2, c + 3):
        b.table(x, y, m, "dark_oak")
        if (x - c) % 2 == 0:
            b.chair(x, y, m + 1, "south", "dark_oak")
            b.chair(x, y, m - 1, "north", "dark_oak")
    b.hearth(west, y, m, "east", "stone_bricks")
    y = floors[2] + 1
    b.bed(c - 1, y, z0 + 2, "north", "blue")
    b.bed(c, y, z0 + 2, "north", "blue")
    b.set(c + 2, y, z0 + 1, "cartography_table")
    b.set(x0 + 1, y, z1 - 2, "chest", facing="east")
    b.table(x1 - 2, y, z1 - 2, "dark_oak")
    b.hearth(west, y, m, "east", "stone_bricks")
    for f in floors[1:3]:
        for x in (c - 3, c + 3):
            b.set(x, f - 1, m, "lantern", hanging="true")


def square_keep(b, w, d, floors, top, roof):
    """Two-foot walls, a stair turret at the north-east corner and a roof one sees for miles. The top storey is a loft."""
    x1, z1 = w - 2, d - 2
    b.ring(1, 0, 1, x1, top, z1, ashlar)
    b.ring(2, 0, 2, x1 - 1, top, z1 - 1, ashlar)
    hollow(b, 3, 1, 3, x1 - 2, top, z1 - 2)
    b.box(3, 0, 3, x1 - 2, 0, z1 - 2, flags)
    for y in floors[1:]:
        b.box(3, y, 3, x1 - 2, y, z1 - 2, boards)
    for x, z in square(0, 0, w - 1, d - 1):
        b.set(x, 0, z, "cobblestone")
        b.set(x, 1, z, ashlar)
        b.stair(x, 2, z, "stone_brick_stairs", "south" if z == 0 else "north" if z == d - 1 else "east" if x == 0 else "west")
    # Timber gallery and roof.
    corbels(b, 0, 0, w - 1, d - 1, top)
    b.box(3, top, 3, x1 - 2, top, z1 - 2, boards)
    frame(b, 0, top + 1, 0, w - 1, top + 3, d - 1, range(4, w - 3, 4), range(4, d - 3, 4))
    hollow(b, 1, top + 1, 1, w - 2, top + 3, d - 2)
    for x in range(2, w - 2, 4):
        b.set(x, top + 2, d - 1, "glass_pane")
        b.set(x, top + 2, 0, "glass_pane")
    b.hip(0, 0, w - 1, d - 1, top + 4, *roof, steep=True, cap="polished_blackstone_wall")
    turret(b, w - 5, 0, floors, top + 9, roof)
    for y in floors:
        b.box(w - 4, y + 1, 4, w - 4, y + 2, 4, AIR)
    c, m = w // 2, d // 2
    for f in floors[1:]:
        for x, z in ((c - 1, z1), (c + 1, z1), (c - 1, 1), (c + 1, 1), (x1, m + 1), (x1, m - 1)):
            b.box(x, f + 2, z, x, f + 3, z, "glass_pane")
            b.box(min(max(x, 2), x1 - 1), f + 2, min(max(z, 2), z1 - 1), min(max(x, 2), x1 - 1), f + 3, min(max(z, 2), z1 - 1), AIR)
    # Entrance.
    b.box(c - 1, 0, d - 1, c + 1, 0, d - 1, flags)
    b.box(c - 1, 1, d - 1, c + 1, 3, d - 1, AIR)
    b.box(c, 1, z1 - 1, c, 2, z1 - 1, AIR)
    b.door(c, 1, z1, "south", "dark_oak_door")
    b.set(c, 3, z1, "chiseled_stone_bricks")
    b.box(c - 1, 5, d - 1, c + 1, 6, d - 1, "blue_wool")
    b.set(c, 5, d - 1, "yellow_wool")
    rooms(b, 3, 3, x1 - 2, z1 - 2, floors, 3)


@building("castle/keep_tall", "keep", 15, 15)
def keep_tall(b):
    """A tower house: small, high and proud."""
    square_keep(b, 15, 15, (0, 6, 12, 18), 23, SLATE)


@building("castle/keep_broad", "keep", 25, 15)
def keep_broad(b):
    """More palace than tower."""
    square_keep(b, 25, 15, (0, 6, 12), 16, TILE)


@building("castle/keep_round", "keep", 17, 18, door=8)
def keep_round(b):
    """A great drum with a stair turret at its shoulder."""
    floors = (0, 6, 12, 18)
    top = 23
    cells, wall = drum(b, 8, 9, 7.4, floors, top)
    turret(b, 12, 0, floors, top + 4, SLATE)
    for y in floors:
        b.box(13, y + 1, 4, 13, y + 2, 5, AIR)
        b.set(13, y, 5, flags)
        b.set(13, y, 4, flags)
    for f in floors[1:]:
        for x, z in ((8, 16), (1, 9), (15, 9)):
            b.box(x, f + 2, z, x, f + 3, z, "glass_pane")
    for i, (x, z) in enumerate(sorted(wall, key=lambda c: math.atan2(c[1] - 9, c[0] - 8))):
        if i % 4 == 0 and b.at(x, top - 1, z) == "stone_bricks" and not (x >= 11 and z <= 5):
            arrow_slit(b, x, top - 2, z)
    for x in (7, 9):
        b.box(x, 0, 17, x, 4, 17, "stone_bricks")
    b.set(8, 0, 17, flags)
    b.set(8, 3, 17, "chiseled_stone_bricks")
    b.set(8, 4, 17, "stone_bricks")
    b.box(7, 5, 17, 9, 6, 17, "blue_wool")
    b.set(8, 5, 17, "yellow_wool")
    b.door(8, 1, 16, "south", "dark_oak_door")
    rooms(b, 4, 4, 12, 13, floors, 3)
    cone_over(b)


def cone_over(b):
    """The roof goes round the turret instead of through it."""
    roof = Build(17, 18)
    cone(roof, 8, 9, 7.9, 24, "deepslate_tiles", 0.55)
    for (x, y, z), cell in roof.cells.items():
        if not (x >= 12 and z <= 4):
            b.cells[x, y, z] = cell


# --- Timber ----------------------------------------------------------------------------------------------------------

def stakes(b, x0, z0, x1, z1, y0=0):
    """A row of trunks, every other one a little shorter."""
    for z in range(z0, z1 + 1):
        for x in range(x0, x1 + 1):
            b.box(x, y0, z, x, 4 + (x + z) % 2, z, "dark_oak_log", axis="y")


def fence_step(b, width):
    stakes(b, 0, 3, width - 1, 3)
    b.box(0, 3, 2, width - 1, 3, 2, "spruce_planks")
    b.box(0, 0, 2, 0, 2, 2, "dark_oak_log", axis="y")


@building("palisade/wall", "wall", 5, 5)
def palisade_wall(b):
    fence_step(b, 5)


@building("palisade/wall_4", "wall", 4, 5)
def palisade_wall_4(b):
    fence_step(b, 4)


def watch(b, x0, z0, x1, z1, y):
    """A roofed platform on four posts."""
    for x in (x0, x1):
        for z in (z0, z1):
            b.box(x, 0, z, x, y + 4, z, "dark_oak_log", axis="y")
    b.box(x0, y, z0, x1, y, z1, "spruce_planks")
    for x, z in square(x0, z0, x1, z1):
        if (x, z) not in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
            b.set(x, y + 1, z, "dark_oak_fence")
        b.set(x, y + 4, z, "dark_oak_log", axis="x" if z in (z0, z1) else "z")


@building("palisade/gatehouse", "gate", 15, 11)
def palisade_gatehouse(b):
    for x0, x1 in ((0, 3), (11, 14)):
        watch(b, x0, 3, x1, 7, 7)
        for x, z in square(x0, 3, x1, 7):
            if z != 3 and b.at(x, 1, z) is None:
                b.box(x, 0, z, x, 6, z, boards if z != 6 else "dark_oak_planks")
        ladder(b, x0 + 1, 1, 6, 7, "north")
        b.hip(x0, 3, x1, 7, 12, *SHINGLE, steep=True)
    # The bridge from tower to tower, high enough for a rider with a lance.
    b.box(4, 7, 4, 10, 7, 6, "spruce_planks")
    for x in range(4, 11):
        b.set(x, 8, 6, "dark_oak_fence")
        b.set(x, 8, 4, "dark_oak_fence")
    b.box(3, 8, 5, 3, 8, 5, AIR)
    b.box(11, 8, 5, 11, 8, 5, AIR)
    b.box(4, 6, 5, 10, 6, 5, "dark_oak_log", axis="x")
    b.box(6, 5, 6, 8, 6, 6, "red_wool")
    b.set(7, 6, 6, "yellow_wool")


@building("palisade/corner_tower", "tower", 9, 9)
def palisade_corner_tower(b):
    """Its ground floor is as roomy as that of a stone tower."""
    stakes(b, 0, 5, 0, 5)
    stakes(b, 5, 0, 5, 0)
    watch(b, 1, 1, 7, 7, 7)
    for x, z in square(1, 1, 7, 7):
        if b.at(x, 1, z) is None:
            b.box(x, 0, z, x, 6, z, boards)
    b.box(4, 1, 1, 4, 2, 1, AIR)
    ladder(b, 2, 1, 2, 7, "south")
    b.hip(1, 1, 7, 7, 12, *SHINGLE, steep=True)
    b.set(4, 6, 4, "lantern", hanging="true")
