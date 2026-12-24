"""Castles that look down on the towns: curtain walls twice as high, great gatehouses, and keeps one sees from the next valley.

Everything on the wall shares ``HIGH``, the layer of the wall-walk's paving. A keep stands on a podium of its own; its front door is at the
head of a flight of steps, the throne hall behind it takes up two storeys, and a stair in a corner tower leads to the rest.
"""
import math

from kit import AIR, Build
from ostrane import EXTRA, SLATE, arrow_slit, ashlar, boards, building, corbels, flags, frame, hollow, ladder, merlons, speckle, square
from ostrane_walls import cone, disc, drum, shell, spiral

HIGH = 12
BAND = "polished_andesite"


# --- Parts -----------------------------------------------------------------------------------------------------------

def batter(b, x0, z0, x1, z1, high=3):
    """The splayed foot of a wall, one block out from it."""
    for x, z in square(x0, z0, x1, z1):
        b.set(x, 0, z, "cobblestone")
        b.box(x, 1, z, x, high - 1, z, ashlar)
        b.stair(x, high, z, "stone_brick_stairs", "south" if z == z0 else "north" if z == z1 else "east" if x == x0 else "west")


def parapet(b, x0, z0, x1, z1, y):
    """A jutting ring of battlements whose floor is at ``y``."""
    corbels(b, x0, z0, x1, z1, y - 1)
    b.ring(x0, y, z0, x1, y, z1, BAND)
    merlons(b, square(x0, z0, x1, z1), y + 1)


def hanging(b, x, y0, z, y1, wide=1, colour="blue", charge="yellow", side="south"):
    """A long cloth against a wall that looks south or, for the ends of a building, east or west."""
    for s in range(-wide, wide + 1):
        for y in range(y0, y1 + 1):
            if wide and y == y0 and abs(s) == wide:
                continue  # A swallow tail.
            at = (x + s, y, z) if side == "south" else (x, y, z + s)
            b.set(*at, (charge if s == 0 and y0 + 1 < y < y1 else colour) + "_wool")


def lancet(b, x, y, z, high, across, glass="light_blue_stained_glass_pane"):
    """A tall window through a wall two thick. ``across`` is the step from the outer to the inner course."""
    b.box(x, y, z, x, y + high - 1, z, glass)
    b.set(x, y + high, z, "chiseled_stone_bricks")
    b.box(x + across[0], y, z + across[1], x + across[0], y + high - 1, z + across[1], AIR)


# --- Curtain wall ----------------------------------------------------------------------------------------------------

def curtain(b):
    w = b.w - 1
    b.box(0, 0, 0, w, 0, 6, "cobblestone")
    b.box(0, 0, 1, w, HIGH, 5, ashlar)
    b.box(0, 1, 2, w, HIGH - 1, 4, "cobblestone")
    b.box(0, HIGH, 1, w, HIGH, 5, flags)
    for x in range(b.w):
        b.box(x, 1, 6, x, 2, 6, ashlar)
        b.stair(x, 3, 6, "stone_brick_stairs", "north")
        b.stair(x, HIGH - 1, 6, "stone_brick_stairs", "north", "top")
        b.set(x, HIGH, 6, BAND)
        b.set(x, HIGH + 1, 6, ashlar)
        b.set(x, HIGH + 1, 1, "stone_brick_wall")
    for x in (0, 1, 3) if b.w == 4 else (0, 1, 3, 4):
        b.set(x, HIGH + 2, 6, ashlar)
    # A buttress to either side, and a loop between two of them.
    b.box(2, 1, 6, 2, HIGH - 1, 6, ashlar)
    b.box(2, 1, 0, 2, HIGH - 4, 0, ashlar)
    b.stair(2, HIGH - 3, 0, "stone_brick_stairs", "south")
    b.box(0, 7, 5, 0, 8, 5, "iron_bars")


@building("bastion/wall", "wall", 5, 7)
def bastion_wall(b):
    curtain(b)


@building("bastion/wall_4", "wall", 4, 7)
def bastion_wall_4(b):
    curtain(b)


# --- Towers on the wall ----------------------------------------------------------------------------------------------

def stores(b, w, d):
    """Lanterns under every ceiling and a few barrels; the ground floor may one day be a cell."""
    b.set(w - 3, 1, d - 3, "barrel", facing="up")
    b.set(w - 3, 1, d - 4, "barrel", facing="up")
    b.set(w - 3, 2, d - 3, "barrel", facing="west")


def doorways(b, openings, w, d):
    """Where the wall-walk goes through. Clears the way over the footing outside as well."""
    for x, z in openings:
        out = (-1, 0) if x == 1 else (1, 0) if x == w - 2 else (0, -1) if z == 1 else (0, 1)
        b.box(x, HIGH + 1, z, x, HIGH + 2, z, AIR)
        b.set(x, HIGH, z, flags)
        b.set(x, HIGH + 3, z, "chiseled_stone_bricks")
        for s in range(-2, 3):
            b.set(x + out[0] + s * abs(out[1]), HIGH, z + out[1] + s * abs(out[0]), flags)


def great_tower(b, w, d, top, openings):
    """A square tower of four storeys, the second at the height of the wall-walk."""
    x1, z1 = w - 2, d - 2
    mx, mz = w // 2, d // 2
    b.ring(1, 0, 1, x1, top, z1, ashlar)
    hollow(b, 2, 1, 2, x1 - 1, top, z1 - 1)
    b.box(2, 0, 2, x1 - 1, 0, z1 - 1, flags)
    floors = (7, HIGH, 17) if top > 19 else (7, HIGH)
    for y in floors:
        b.box(2, y, 2, x1 - 1, y, z1 - 1, boards)
        b.set(mx, y - 1, mz, "lantern", hanging="true")
    b.box(2, top, 2, x1 - 1, top, z1 - 1, flags)
    b.set(mx, top - 1, mz, "lantern", hanging="true")
    b.ring(1, HIGH, 1, x1, HIGH, z1, BAND)
    batter(b, 0, 0, w - 1, d - 1)
    # Corner strips make the shaft look slimmer than it is.
    for x in (0, w - 1):
        for z in (0, d - 1):
            b.box(x, 1, z, x, top - 1, z, ashlar)
    parapet(b, 0, 0, w - 1, d - 1, top)
    for y in (4, 9, 15, 19):
        for x, z in ((mx, z1), (mx, 1), (1, mz), (x1, mz)):
            if y < top - 2:
                arrow_slit(b, x, y, z)
    doorways(b, openings, w, d)
    stores(b, w, d)
    ladder(b, 2, 1, 2, top, "south")


def spire(b, x0, z0, x1, z1, y, roof=SLATE):
    """A timbered watch-room under a steep roof. The ladder comes up in its north-west corner."""
    frame(b, x0, y + 1, z0, x1, y + 4, z1, range(x0 + 4, x1 - 2, 4), range(z0 + 4, z1 - 2, 4))
    hollow(b, x0 + 1, y + 1, z0 + 1, x1 - 1, y + 4, z1 - 1)
    for x in range(x0 + 2, x1 - 1, 4):
        for z in (z0, z1):
            b.box(x, y + 2, z, x, y + 3, z, "glass_pane")
    for z in range(z0 + 2, z1 - 1, 4):
        for x in (x0, x1):
            b.box(x, y + 2, z, x, y + 3, z, "glass_pane")
    return b.hip(x0, z0, x1, z1, y + 5, *roof, steep=True, cap="polished_blackstone_wall")


CORNER = ((1, 6), (6, 1))


@building("bastion/corner_tower", "tower", 13, 13)
def bastion_tower(b):
    """Stone below, a timbered watch-room above."""
    great_tower(b, 13, 13, 20, CORNER)
    for x, z in square(0, 0, 12, 12):
        for y in (21, 22):
            b.set(x, y, z, None)
    b.box(1, 20, 1, 11, 20, 11, flags)
    b.set(2, 20, 2, "ladder", facing="south")
    spire(b, 0, 0, 12, 12, 20)
    hanging(b, 6, 14, 12, 18)


@building("bastion/corner_tower_b", "tower", 13, 13)
def bastion_drum(b):
    """A round turret set back on a square tower, with a terrace between the two."""
    great_tower(b, 13, 13, 17, CORNER)
    top = 27
    cells = disc(6, 6, 3.6)
    wall = shell(cells)
    for x, z in cells:
        for y in range(18, top + 1):
            b.set(x, y, z, ashlar if (x, z) in wall else AIR)
        for y in (22, top):
            b.set(x, y, z, BAND if (x, z) in wall else boards)
    for x, z in ((6, 3), (3, 6), (9, 6), (6, 9)):
        arrow_slit(b, x, 24, z)
    b.box(3, 18, 6, 3, 19, 6, AIR)
    ladder(b, 6, 18, 4, 22, "south")
    b.set(6, 21, 6, "lantern", hanging="true")
    b.set(6, 26, 6, "lantern", hanging="true")
    cone(b, 6, 6, 4.4, top + 1, "deepslate_tiles", 0.4)
    hanging(b, 6, 11, 12, 15)


@building("bastion/corner_tower_c", "tower", 13, 13)
def bastion_battlements(b):
    """Open to the sky, with the banner of its lord."""
    great_tower(b, 13, 13, 22, CORNER)
    for x0, z0 in ((8, 8),):
        b.ring(x0, 22, z0, x0 + 4, 27, z0 + 4, ashlar)
        hollow(b, x0 + 1, 23, z0 + 1, x0 + 3, 27, z0 + 3)
        b.box(x0, 23, z0 + 2, x0, 24, z0 + 2, AIR)
        for x, z in ((x0 + 4, z0 + 2), (x0 + 2, z0 + 4)):
            arrow_slit(b, x, 24, z)
        b.hip(x0, z0, x0 + 4, z0 + 4, 28, *SLATE, steep=True, cap="polished_blackstone_wall")
    standard(b, 5, 23, 5, 7)
    hanging(b, 6, 14, 12, 19)


def standard(b, x, y, z, high):
    """A flag large enough to be read from the road."""
    b.box(x, y, z, x, y + high, z, "dark_oak_fence")
    for dx in range(1, 6):
        for dy in range(4):
            if x + dx < b.w and not (dx == 5 and dy in (1, 2)):
                b.set(x + dx, y + high - dy, z, ("yellow" if dy in (1, 2) and dx in (2, 3) else "blue") + "_wool")


@building("bastion/mural_tower", "tower", 11, 13)
def bastion_mural(b):
    great_tower(b, 11, 13, 18, ((1, 6), (9, 6)))
    standard(b, 5, 19, 6, 6)
    hanging(b, 5, 13, 12, 16)


@building("bastion/mural_tower_b", "tower", 11, 13)
def bastion_mural_b(b):
    great_tower(b, 11, 13, 17, ((1, 6), (9, 6)))
    for x, z in square(0, 0, 10, 12):
        for y in (18, 19):
            b.set(x, y, z, None)
    b.box(1, 17, 1, 9, 17, 11, flags)
    b.set(2, 17, 2, "ladder", facing="south")
    spire(b, 0, 0, 10, 12, 17)


# --- Gatehouses ------------------------------------------------------------------------------------------------------

def great_gate(b, round_towers, roof):
    """Two great towers with the road between them, a hall over the arch, and a stair up to the walls beside it."""
    c, top = 11, 19
    b.box(1, 0, 1, 21, HIGH, 11, ashlar)
    b.box(2, 1, 2, 20, HIGH - 1, 10, "cobblestone")
    b.box(0, 0, 5, 22, HIGH, 10, ashlar)
    b.box(8, 0, 11, 14, top, 13, ashlar)
    # The hall over the arch.
    b.ring(1, HIGH, 1, 21, top, 11, ashlar)
    hollow(b, 2, HIGH + 1, 2, 20, top, 10)
    b.box(2, HIGH, 2, 20, HIGH, 10, flags)
    for x in (0, 22):
        b.box(x, HIGH, 5, x, HIGH, 11, flags)
    # Towers.
    for cx in (4, 18):
        if round_towers:
            wall = drum(b, cx, 12, 4.4, (HIGH, 17, 23), 28)[1]
            for x, z in disc(cx, 12, 4.4):
                b.box(x, 0, z, x, HIGH - 1, z, ashlar)
            for i, (x, z) in enumerate(sorted(wall)):
                b.set(x, HIGH, z, BAND)
                b.set(x, 23, z, BAND)
                b.set(x, 28, z, BAND)
                if i % 3 == 0 and z > 11:
                    arrow_slit(b, x, 25, z)
            cone(b, cx, 12, 4.4, 29, "deepslate_tiles", 0.36)
            for y in (6, 14, 19):
                arrow_slit(b, cx, y, 16)
        else:
            x0, x1 = cx - 4, cx + 4
            b.box(x0, 0, 8, x1, HIGH, 16, ashlar)
            b.ring(x0, HIGH + 1, 8, x1, 26, 16, ashlar)
            hollow(b, x0 + 1, HIGH + 1, 9, x1 - 1, 26, 15)
            b.box(x0 + 1, 17, 9, x1 - 1, 17, 15, boards)
            b.box(x0 + 1, 26, 9, x1 - 1, 26, 15, flags)
            b.ring(x0, HIGH, 8, x1, HIGH, 16, BAND)
            b.ring(x0, 26, 8, x1, 26, 16, BAND)
            merlons(b, square(x0, 8, x1, 16), 27)
            b.ring(x0 + 1, 27, 9, x1 - 1, 28, 15, ashlar)
            b.hip(x0 + 1, 9, x1 - 1, 15, 29, *SLATE, steep=True, cap="polished_blackstone_wall")
            for x in (cx - 2, cx + 2):
                for y in (6, 14, 22):
                    arrow_slit(b, x, y, 16)
        # Into the tower from the hall.
        b.box(cx, HIGH + 1, 8, cx, HIGH + 2, 11, AIR)
        b.box(cx, HIGH, 8, cx, HIGH, 11, flags)
        b.box(cx - 1, HIGH + 1, 12, cx + 1, HIGH + 4, 13, AIR)
        b.set(cx, 16, 12, "lantern", hanging="true")
        b.set(cx + 1, HIGH + 1, 13, "barrel", facing="up")
    b.box(2, HIGH + 1, 2, 20, top - 1, 7, AIR)
    # Passage.
    b.box(9, 1, 0, 13, 7, 16, AIR)
    for z in range(17):
        for x in range(9, 14):
            b.cells.pop((x, 0, z), None)
            if z > 13:
                b.cells.pop((x, 1, z), None)
    for z in range(1, 14):
        b.box(8, 1, z, 8, 7, z, ashlar)
        b.box(14, 1, z, 14, 7, z, ashlar)
        b.stair(9, 7, z, "stone_brick_stairs", "west", "top")
        b.stair(13, 7, z, "stone_brick_stairs", "east", "top")
        if z % 4 == 1:
            for x in (9, 13):
                b.set(x, 7, z, BAND)
            b.box(10, 7, z, 12, 7, z, "stone_brick_slab", type="top")
    for x in range(9, 14):
        b.box(x, 6, 12, x, 7, 12, "iron_bars")
    for z in (3, 7):
        b.set(11, 7, z, "lantern", hanging="true")
    # Between the towers a gallery juts out over whoever knocks.
    for x in range(9, 14):
        b.stair(x, 15, 14, "stone_brick_stairs", "north", "top")
        b.box(x, 16, 14, x, 17, 14, ashlar)
        if x % 2:
            b.set(x, 18, 14, ashlar)
    b.box(9, 16, 13, 13, 16, 13, flags)
    b.box(9, 17, 13, 13, 19, 13, AIR)
    b.ring(8, 17, 11, 14, top, 12, ashlar)
    b.box(11, 13, 12, 11, 14, 12, "iron_bars")
    b.box(9, 17, 12, 13, 19, 12, ashlar)
    hanging(b, 11, 9, 14, 14)
    # Hall furnishings.
    b.box(2, HIGH + 1, 8, 7, top, 8, ashlar)
    b.box(15, HIGH + 1, 8, 20, top, 8, ashlar)
    b.box(8, HIGH + 1, 8, 14, HIGH + 4, 10, AIR)
    for cx in (4, 18):
        b.box(cx, HIGH + 1, 8, cx, HIGH + 2, 8, AIR)
    b.set(11, HIGH + 1, 10, "grindstone", face="floor", facing="east")
    b.set(10, HIGH + 1, 10, "iron_chain", axis="y")
    b.set(12, HIGH + 1, 10, "iron_chain", axis="y")
    b.set(20, HIGH + 1, 2, "barrel", facing="up")
    b.set(19, HIGH + 1, 2, "barrel", facing="up")
    b.set(17, HIGH + 1, 2, "fletching_table")
    for x in (10, 11, 12):
        b.table(x, HIGH + 1, 4, "dark_oak")
    b.chair(11, HIGH + 1, 5, "south", "dark_oak")
    b.chair(11, HIGH + 1, 3, "north", "dark_oak")
    for x in (9, 11, 13, 16, 19):
        b.box(x, HIGH + 2, 1, x, HIGH + 4, 1, "glass_pane")
        b.set(x, HIGH + 5, 1, "chiseled_stone_bricks")
    # Doors to the walls.
    for x in (1, 21):
        b.box(x, HIGH + 1, 6, x, HIGH + 2, 6, AIR)
        b.set(x, HIGH + 3, 6, "chiseled_stone_bricks")
    # Roof of the hall.
    for x in (6, 11, 16):
        b.beam(x, top, 2, x, top, 7, "dark_oak_log")
        b.set(x, top - 1, 4, "lantern", hanging="true")
    if roof:
        b.gable(0, 0, 22, 10, top, "x", *roof, steep=True, fill=ashlar)
    else:
        b.box(2, top + 1, 2, 20, top + 1, 10, flags)
        parapet(b, 0, 0, 22, 12, top + 1)
        for cx in (4, 18):
            for x, z in disc(cx, 12, 4.4):
                b.set(x, top + 1, z, ashlar if math.hypot(x - cx, z - 12) > 3.4 else flags)
        standard(b, 11, top + 2, 6, 9)
    # Stair turret in the courtyard corner, entered from the foot of the wall.
    b.ring(1, 0, 1, 5, top, 5, ashlar)
    b.box(2, 0, 2, 4, 0, 4, flags)
    b.box(2, 1, 2, 4, HIGH + 5, 4, AIR)
    spiral(b, 1, 1, (0, 6, HIGH))
    b.box(2, HIGH + 1, 2, 4, HIGH + 4, 4, AIR)
    b.box(2, HIGH + 1, 5, 2, HIGH + 2, 5, AIR)
    b.box(1, 1, 4, 1, 2, 4, AIR)
    b.box(0, 0, 1, 0, 0, 4, flags)
    b.set(1, 0, 4, flags)
    b.set(1, 3, 4, "chiseled_stone_bricks")
    for x in (0, 22):
        b.set(x, HIGH + 1, 5, "stone_brick_wall")
        b.set(x, HIGH, 11, BAND)


@building("bastion/gatehouse", "gate", 23, 17)
def bastion_gatehouse(b):
    great_gate(b, True, SLATE)


@building("bastion/gatehouse_c", "gate", 23, 17)
def bastion_gatehouse_c(b):
    """A war machine: no roof between the towers but a fighting platform."""
    great_gate(b, True, None)


@building("bastion/gatehouse_b", "gate", 23, 17)
def bastion_gatehouse_b(b):
    great_gate(b, False, SLATE)


# --- Keeps -----------------------------------------------------------------------------------------------------------

BASE = 4  # The podium's top, which is the floor of the throne hall.
STATE = 17  # The floor above it.
LOFT = 24  # The floor under the roof.


def steps(b, x0, x1, z):
    """A flight as wide as the porch, up to the podium. ``z`` is its lowest tread."""
    for i in range(BASE):
        b.box(x0, 0, z - i, x1, i, z - i, ashlar)
        for x in range(x0, x1 + 1):
            b.stair(x, i + 1, z - i, "stone_brick_stairs", "north")


def portal(b, c, z, colour="blue"):
    """A deep doorway below a stained window, looking south from ``z``."""
    b.box(c - 3, BASE + 1, z, c + 3, BASE + 7, z, BAND)
    b.box(c - 2, BASE + 1, z, c + 2, BASE + 5, z, AIR)
    b.box(c - 1, BASE + 6, z, c + 1, BASE + 6, z, AIR)
    b.stair(c - 2, BASE + 5, z, "stone_brick_stairs", "west", "top")
    b.stair(c + 2, BASE + 5, z, "stone_brick_stairs", "east", "top")
    b.box(c - 2, BASE + 1, z - 1, c + 2, BASE + 6, z - 1, ashlar)
    b.box(c - 1, BASE + 1, z - 2, c + 1, BASE + 3, z - 2, AIR)
    for x, hinge in ((c - 1, "left"), (c, "left"), (c + 1, "right")):
        b.door(x, BASE + 1, z - 1, "south", "dark_oak_door", hinge)
    b.box(c - 1, BASE + 4, z - 1, c + 1, BASE + 5, z - 1, "yellow_stained_glass_pane")
    b.box(c - 1, BASE + 4, z - 2, c + 1, BASE + 5, z - 2, AIR)
    for x in (c - 3, c + 3):
        b.set(x, BASE + 8, z, "lantern", hanging="false")


def throne_hall(b, x0, z0, x1, z1, c, rows=(5,)):
    """Two storeys of pillars, stained glass and hangings, with a throne at the north end. The bounds are those of the open floor."""
    y = BASE + 1
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b.set(x, BASE, z, BAND if (x + z) % 2 else "stone_bricks")
    b.box(c - 1, BASE, z0 + 4, c + 1, BASE, z1, "blue_wool")
    b.box(c, BASE, z0 + 4, c, BASE, z1, "yellow_wool")
    # Two rows of pillars carry the floor above.
    for x in [c + s * r for r in rows for s in (-1, 1)]:
        for z in range(z1 - 2, z0 + 3, -4):
            b.box(x, y, z, x, STATE - 1, z, "stone_bricks")
            b.set(x, y, z, BAND)
            b.set(x, STATE - 2, z, "chiseled_stone_bricks")
            for up, (dx, dz) in {"west": (1, 0), "east": (-1, 0), "north": (0, 1), "south": (0, -1)}.items():
                b.stair(x + dx, STATE - 1, z + dz, "stone_brick_stairs", up, "top")
                b.stair(x + dx, y, z + dz, "stone_brick_stairs", up)
            for dx in (-1, 1):
                b.set(x + dx, y + 4, z, "wall_torch", facing="east" if dx > 0 else "west")
    for z in range(z1 - 4, z0 + 4, -4):
        b.beam(x0, STATE - 1, z, x1, STATE - 1, z, "dark_oak_log")
        b.hang(c, STATE - 2, z, 4)
        for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            b.set(c + dx, STATE - 6, z + dz, "dark_oak_fence")
            b.set(c + dx, STATE - 5, z + dz, "white_candle", candles="3", lit="true")
        b.set(c, STATE - 6, z, "dark_oak_planks")
        b.set(c, STATE - 7, z, "lantern", hanging="true")
    # The dais: two steps, a throne under a canopy, and the arms of the house behind it.
    b.box(c - 4, y, z0, c + 4, y, z0 + 2, BAND)
    for x in range(c - 4, c + 5):
        b.stair(x, y, z0 + 3, "polished_andesite_stairs", "north")
    b.set(c, y + 1, z0 + 1, "polished_blackstone_stairs", facing="north", half="bottom")
    b.box(c - 1, y + 1, z0, c + 1, y + 3, z0, "chiseled_stone_bricks")
    b.box(c - 2, y + 4, z0, c + 2, STATE - 3, z0, "blue_wool")
    b.box(c, y + 5, z0, c, STATE - 4, z0, "yellow_wool")
    b.box(c - 1, y + 7, z0, c + 1, y + 7, z0, "yellow_wool")
    for x in (c - 3, c + 3):
        b.box(x, y + 1, z0 + 1, x, y + 2, z0 + 1, "stone_brick_wall")
        b.set(x, y + 3, z0 + 1, "lantern", hanging="false")
    # Benches for whoever waits to be heard, and a fire on either side.
    for z in (z1 - 4, z1 - 6):
        for x in (c - 3, c + 3):
            b.chair(x, y, z, "south", "dark_oak")
    m = (z0 + z1) // 2
    b.hearth(x0, y, m, "east", "stone_bricks")
    b.hearth(x1, y, m, "west", "stone_bricks")
    for x, side in ((x0, "east"), (x1, "west")):
        b.set(x, y, m + 3, "barrel", facing="up")
        b.set(x, y, m - 3, "barrel", facing="up")
        b.set(x, y + 1, m + 3, "decorated_pot", facing=side)


def chambers(b, x0, z0, x1, z1, c, w0, w1):
    """The lord's own floor: a bedchamber to the west, a library to the east and a council table between them.

    ``w0`` and ``w1`` are the first and last row clear of the corner towers.
    """
    y = STATE + 1
    b.box(x0, STATE, z0, x1, STATE, z1, boards)
    west, east = c - 5, c + 5
    for x in (west, east):
        b.box(x, y, z0, x, LOFT - 1, z1, "dynasty:plaster")
        for z in {z0, z1, (z0 + z1) // 2 + 2, (z0 + z1) // 2 - 2}:
            b.beam(x, y, z, x, LOFT - 1, z, "stripped_dark_oak_log")
        m = (z0 + z1) // 2
        b.box(x, y + 2, m, x, y + 2, m, "stripped_dark_oak_log", axis="z")
        b.door(x, y, m, "east" if x == west else "west", "dark_oak_door")
    m = (z0 + z1) // 2
    b.box(c - 2, STATE, m - 3, c + 2, STATE, m + 3, "blue_wool")
    b.box(c - 1, STATE, m - 2, c + 1, STATE, m + 2, boards)
    for z in range(m - 2, m + 3):
        b.table(c, y, z, "dark_oak")
        if (z - m) % 2 == 0:
            b.chair(c - 1, y, z, "west", "dark_oak")
            b.chair(c + 1, y, z, "east", "dark_oak")
    # A four-poster, a chest and a fire.
    for x in (x0 + 1, x0 + 2):
        b.bed(x, y, w0 + 1, "north", "blue")
    for x in (x0, x0 + 3):
        b.box(x, y, w0 + 1, x, y + 2, w0 + 1, "dark_oak_fence")
    b.box(x0, y + 3, w0, x0 + 3, y + 3, w0 + 1, "blue_wool")
    b.set(x0, y, w0 + 3, "chest", facing="east")
    b.hearth(x0, y, m, "east", "stone_bricks")
    b.set(x0, y, w1 - 2, "loom", facing="east")
    b.bed(x0 + 1, y, w1 - 1, "south", "red")
    # Books from floor to ceiling.
    b.box(x1, y, w0, x1, y + 2, m - 2, "bookshelf")
    b.box(x1, y, m + 2, x1, y + 2, w1, "bookshelf")
    b.set(x1 - 1, y, m, "lectern", facing="west")
    b.set(x1 - 1, y, w1, "cartography_table")
    for x in ((x0 + west) // 2, c, (x1 + east) // 2):
        for z in (m - 3, m + 3):
            b.beam(x, LOFT - 1, z0, x, LOFT - 1, z1, "dark_oak_log")
            b.set(x, LOFT - 2, z, "lantern", hanging="true")


def body(b, x0, z0, x1, z1, top, bays):
    """The main block: two-foot walls on a splayed podium, a tall window in every bay but
    those of the front, where the hangings are."""
    b.box(x0, 0, z0, x1, BASE, z1, ashlar)
    b.box(x0 + 1, 1, z0 + 1, x1 - 1, BASE - 1, z1 - 1, "cobblestone")
    b.ring(x0, BASE, z0, x1, top, z1, ashlar)
    b.ring(x0 + 1, BASE, z0 + 1, x1 - 1, top, z1 - 1, ashlar)
    hollow(b, x0 + 2, BASE + 1, z0 + 2, x1 - 2, top, z1 - 2)
    for y in (BASE, STATE):
        b.ring(x0, y, z0, x1, y, z1, BAND)
    xs, zs = bays
    for x in xs:
        lancet(b, x, BASE + 5, z0, 5, (0, 1))
        lancet(b, x, STATE + 2, z0, 3, (0, 1), "glass_pane")
    for z in zs:
        for x, step in ((x0, (1, 0)), (x1, (-1, 0))):
            lancet(b, x, BASE + 5, z, 5, step)
            lancet(b, x, STATE + 2, z, 3, step, "glass_pane")


def buttress(b, x, z, up, high):
    b.box(x, 0, z, x, high, z, ashlar)
    b.set(x, BASE, z, BAND)
    b.stair(x, high + 1, z, "stone_brick_stairs", up)


def corner(b, cx, cz, top, floors, stair, round_shaft, high=0.4):
    """A tower nine blocks wide at a corner of a keep. ``stair`` puts a winding stair into it, from floor to floor."""
    x0, z0, x1, z1 = cx - 4, cz - 4, cx + 4, cz + 4
    cells = disc(cx, cz, 4.4) if round_shaft else {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
    wall = shell(cells)
    for x, z in cells:
        b.box(x, 0, z, x, top, z, ashlar)
    for x, z in wall:
        for y in (BASE, STATE, top - 6):
            b.set(x, y, z, BAND)
        if round_shaft:
            b.set(x, top, z, BAND)
    # A look-out at the top, whether or not anybody climbs up to it.
    for x, z in cells:
        if (x, z) not in wall:
            b.box(x, top - 5, z, x, top, z, AIR)
            b.set(x, top - 6, z, boards)
    if stair:
        shaft(b, cx - 2, cz - 2, floors)
    for y, at in ((8, 0), (13, 0), (20, 0), (top - 4, 1), (top - 10, 0)):
        for x, z, dx, dz in ((x0, cz, 1, 0), (x1, cz, -1, 0), (cx, z0, 0, 1), (cx, z1, 0, -1)):
            arrow_slit(b, x, y, z)
    b.set(cx, top - 1 if round_shaft else top + 1, cz, "lantern", hanging="true")
    if round_shaft:
        cone(b, cx, cz, 4.4, top + 1, "deepslate_tiles", high)
        b.beam(x0 + 1, top, cz, x1 - 1, top, cz, "dark_oak_log")
    else:
        parapet_on(b, x0, z0, x1, z1, top)
        b.box(x0 + 1, top, z0 + 1, x1 - 1, top + 1, z1 - 1, AIR)
        b.hip(x0 + 1, z0 + 1, x1 - 1, z1 - 1, top + 2, *SLATE, steep=True, cap="polished_blackstone_wall")
        b.ring(x0 + 1, top + 1, z0 + 1, x1 - 1, top + 1, z1 - 1, ashlar)


def parapet_on(b, x0, z0, x1, z1, y):
    """Battlements on top of a wall, from tower to tower."""
    for i, (x, z) in enumerate(square(x0, z0, x1, z1)):
        if b.at(x, y + 1, z) is None:
            b.set(x, y, z, BAND)
            b.set(x, y + 1, z, ashlar)
            if i % 2 == 0:
                b.set(x, y + 2, z, "stone_brick_wall")


def shaft(b, x0, z0, floors):
    """A winding stair that starts at the podium instead of the ground."""
    base = floors[0]
    s = Build(b.w, b.d)
    for x in range(x0, x0 + 5):
        for z in range(z0, z0 + 5):
            s.box(x, 0, z, x, floors[-1] - base + 4, z, ashlar)
    spiral(s, x0, z0, tuple(f - base for f in floors))
    s.box(x0 + 1, floors[-1] - base + 1, z0 + 1, x0 + 3, floors[-1] - base + 4, z0 + 3, AIR)
    for (x, y, z), cell in s.cells.items():
        if x0 < x < x0 + 4 and z0 < z < z0 + 4 and y > 0:
            b.cells[x, y + base, z] = cell


def exits(b, x, z, to, floors):
    """Doorways from the winding stair, westwards from its landings to column ``to``."""
    for y in floors:
        b.box(to, y + 1, z, x, y + 2, z, AIR)
        b.box(to, y, z, x, y, z, "stone_bricks")
        if b.at(to, y + 3, z) not in (None, AIR):
            b.set(to, y + 3, z, "chiseled_stone_bricks")


def crown(b, x0, z0, x1, z1, y, top, roof=SLATE):
    """A tower that rises out of the roof of a keep. Its foot is a room of the loft; a ladder leads up to the look-out."""
    b.ring(x0, y, z0, x1, top, z1, ashlar)
    hollow(b, x0 + 1, y + 1, z0 + 1, x1 - 1, top, z1 - 1)
    b.box(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, boards)
    b.ring(x0, top - 7, z0, x1, top - 7, z1, BAND)
    b.box(x0 + 1, top - 7, z0 + 1, x1 - 1, top - 7, z1 - 1, boards)
    c, m = (x0 + x1) // 2, (z0 + z1) // 2
    ladder(b, x0 + 1, y + 1, z0 + 1, top - 7, "south")
    for x in (c - 2, c + 2):
        for z in (z0, z1):
            b.box(x, top - 5, z, x, top - 3, z, "glass_pane")
            b.set(x, top - 2, z, "chiseled_stone_bricks")
    for z in (m - 2, m + 2):
        for x in (x0, x1):
            b.box(x, top - 5, z, x, top - 3, z, "glass_pane")
            b.set(x, top - 2, z, "chiseled_stone_bricks")
    b.box(c, y + 1, z1, c, y + 2, z1, AIR)
    corbels(b, x0 - 1, z0 - 1, x1 + 1, z1 + 1, top)
    b.ring(x0 - 1, top + 1, z0 - 1, x1 + 1, top + 1, z1 + 1, BAND)
    b.box(x0, top + 1, z0, x1, top + 1, z1, boards)
    b.set(c, top, m, "lantern", hanging="true")
    b.set(c, top - 8, m, "lantern", hanging="true")
    return b.hip(x0 - 1, z0 - 1, x1 + 1, z1 + 1, top + 2, *roof, steep=True, cap="polished_blackstone_wall")


def armoury(b, x0, x1, z, y):
    b.set(x0, y, z, "chest", facing="south")
    b.set(x0 + 1, y, z, "barrel", facing="up")
    b.set(x1, y, z, "smithing_table")
    b.set(x1 - 1, y, z, "fletching_table")


FLOORS = (BASE, 11, STATE, LOFT, 31)


@building("castle/keep_royal", "keep", 33, 30)
def keep_royal(b):
    """Four square towers round a steep roof, and a fifth that rises out of it."""
    c = 16
    b.box(9, 0, 24, 23, BASE, 24, ashlar)
    body(b, 4, 2, 28, 23, LOFT, ((8, 12, 20, 24), (11, 15)))
    for x in (10, 14, 18, 22):
        buttress(b, x, 1, "south", 21)
    for z in (10, 13, 17):
        buttress(b, 3, z, "east", 21)
        buttress(b, 29, z, "west", 21)
    for cx, cz in ((4, 4), (28, 4), (4, 24), (28, 24)):
        corner(b, cx, cz, 37, FLOORS, (cx, cz) == (28, 4), False)
    throne_hall(b, 6, 4, 26, 21, c)
    chambers(b, 6, 4, 26, 21, c, 9, 19)
    b.box(6, LOFT, 4, 26, LOFT, 21, boards)
    parapet_on(b, 4, 2, 28, 23, LOFT)
    front(b, c, 9, 23)
    # The roof goes round the towers.
    roof(b, lambda r: r.hip(5, 3, 27, 22, LOFT + 1, *SLATE, steep=True))
    crown(b, 12, 8, 20, 16, LOFT, 48)
    exits(b, 26, 5, 24, (BASE, STATE, LOFT))
    armoury(b, 15, 19, 9, LOFT + 1)


def roof(b, design):
    """Adds a roof only where nothing stands yet."""
    r = Build(b.w, b.d)
    design(r)
    for (x, y, z), cell in r.cells.items():
        if b.at(x, y, z) is None or b.at(x, y, z) == AIR and not indoors(b, x, y, z):
            b.cells[x, y, z] = cell


def indoors(b, x, y, z):
    """Whether a cell of air belongs to a tower: there is masonry above it."""
    return any(b.at(x, yy, z) not in (None, AIR) for yy in range(y + 1, y + 24))


def front(b, c, x0, x1):
    """Porch, steps and hangings between the two towers of the front."""
    portal(b, c, 23)
    b.box(x0, BASE, 24, x1, BASE, 24, flags)
    steps(b, x0, x1, 28)
    b.box(x0, 0, 29, x1, 0, 29, flags)
    for x in (x0, x1):
        b.box(x, BASE + 1, 24, x, BASE + 1, 24, "stone_brick_wall")
        b.set(x, BASE + 2, 24, "lantern", hanging="false")
    for x in (c - 5, c + 5):
        hanging(b, x, 10, 24, 21)
    b.box(c - 1, 13, 23, c + 1, 16, 23, "yellow_stained_glass_pane")
    b.box(c - 1, 13, 22, c + 1, 16, 22, AIR)
    b.box(c - 1, BASE + 9, 23, c + 1, BASE + 9, 23, BAND)


@building("castle/keep_crown", "keep", 33, 30)
def keep_crown(b):
    """Round towers, battlements, and a second keep on the shoulders of the first."""
    c = 16
    b.box(9, 0, 24, 23, BASE, 24, ashlar)
    body(b, 4, 2, 28, 23, LOFT, ((12, 20), (11, 15)))
    for x in (10, 14, 18, 22):
        buttress(b, x, 1, "south", 20)
    for z in (10, 13, 17):
        buttress(b, 3, z, "east", 20)
        buttress(b, 29, z, "west", 20)
    for cx, cz in ((4, 4), (28, 4), (4, 24), (28, 24)):
        corner(b, cx, cz, 37, FLOORS, (cx, cz) == (28, 4), True)
    throne_hall(b, 6, 4, 26, 21, c)
    chambers(b, 6, 4, 26, 21, c, 9, 19)
    b.box(6, LOFT, 4, 26, LOFT, 21, flags)
    parapet_on(b, 4, 2, 28, 23, LOFT)
    front(b, c, 9, 23)
    # The upper keep.
    top = 42
    b.ring(9, LOFT, 7, 23, top, 19, ashlar)
    b.ring(10, LOFT, 8, 22, top, 18, ashlar)
    hollow(b, 11, LOFT + 1, 9, 21, top, 17)
    b.box(11, 33, 9, 21, 33, 17, boards)
    b.box(11, top, 9, 21, top, 17, boards)
    b.ring(9, 33, 7, 23, 33, 19, BAND)
    for x in (13, 19):
        for y in (27, 36):
            lancet(b, x, y, 7, 4, (0, 1), "glass_pane")
            lancet(b, x, y, 19, 4, (0, -1), "glass_pane")
    for x, step in ((9, (1, 0)), (23, (-1, 0))):
        for y in (27, 36):
            lancet(b, x, y, 13, 4, step, "glass_pane")
    b.box(16, LOFT + 1, 7, 16, LOFT + 2, 8, AIR)
    b.box(16, LOFT, 7, 16, LOFT, 8, flags)
    ladder(b, 11, LOFT + 1, 9, 33, "south")
    armoury(b, 12, 21, 17, LOFT + 1)
    for x in range(14, 19):
        b.table(x, LOFT + 1, 13, "dark_oak")
    for x in (14, 18):
        b.chair(x, LOFT + 1, 14, "south", "dark_oak")
        b.chair(x, LOFT + 1, 12, "north", "dark_oak")
    for y in (33, top):
        b.beam(11, y - 1, 13, 21, y - 1, 13, "dark_oak_log")
        for x in (13, 19):
            b.set(x, y - 2, 13, "lantern", hanging="true")
    hanging(b, 16, 28, 20, 39)
    corbels(b, 8, 6, 24, 20, top)
    frame(b, 8, top + 1, 6, 24, top + 3, 20, (12, 16, 20), (10, 13, 16))
    hollow(b, 9, top + 1, 7, 23, top + 3, 19)
    for x in (10, 14, 18, 22):
        for z in (6, 20):
            b.set(x, top + 2, z, "glass_pane")
    b.hip(8, 6, 24, 20, top + 4, *SLATE, steep=True, cap="polished_blackstone_wall")
    exits(b, 26, 5, 24, (BASE, STATE, LOFT))


@building("castle/keep_palace", "keep", 43, 30)
def keep_palace(b):
    """A palace with the front of a cathedral."""
    c = 21
    b.box(9, 0, 24, 33, BASE, 24, ashlar)
    body(b, 4, 2, 38, 23, LOFT, ((8, 12, 16, 26, 30, 34), (11, 15)))
    for x in (10, 14, 18, 24, 28, 32):
        buttress(b, x, 1, "south", 21)
    for z in (10, 13, 17):
        buttress(b, 3, z, "east", 21)
        buttress(b, 39, z, "west", 21)
    for cx in (4, 38):
        corner(b, cx, 4, 37, FLOORS, cx == 38, True)
        corner(b, cx, 24, 46, FLOORS, False, False)
    throne_hall(b, 6, 4, 36, 21, c, (5, 10))
    chambers(b, 6, 4, 36, 21, c, 9, 19)
    b.box(6, LOFT, 4, 36, LOFT, 21, boards)
    parapet_on(b, 4, 2, 38, 23, LOFT)
    front(b, c, 9, 33)
    for x in (c - 9, c + 9):
        hanging(b, x, 10, 24, 21)
    # A gable over the door with a rose window, and the long roof behind it.
    roof(b, lambda r: r.gable(4, 3, 38, 22, LOFT + 1, "x", *SLATE, steep=True, fill=ashlar, inset=1))
    half = 8
    for i in range(half + 1):
        b.box(c - half + i, LOFT + 1, 22, c + half - i, LOFT + 1 + 2 * i, 23, ashlar)
    for x, z in disc(0, 0, 3.4):
        glass = "blue" if (x, z) == (0, 0) else "yellow" if abs(x) + abs(z) < 3 else "red" if (x + z) % 2 else "light_blue"
        b.set(c + x, LOFT + 5 + z, 23, glass + "_stained_glass_pane")
        b.set(c + x, LOFT + 5 + z, 22, AIR)
    # Its roof runs back into the main one.
    roof(b, lambda r: r.gable(c - half - 1, 14, c + half + 1, 24, LOFT + 1, "z", *SLATE, steep=True))
    crown(b, c - 4, 6, c + 4, 14, LOFT, 46)
    exits(b, 36, 5, 34, (BASE, STATE, LOFT))
    b.box(c - 2, LOFT + 1, 7, c - 1, LOFT + 1, 7, "barrel", facing="up")


@building("castle/keep_drum", "keep", 33, 36)
def keep_drum(b):
    """One huge round tower with a smaller one on top, and turrets at its shoulders."""
    c, m = 16, 15
    top = 31
    outer, inner = disc(c, m, 13.4), disc(c, m, 11.4)
    rim = shell(disc(c, m, 14.4))
    for x, z in outer:
        b.box(x, 0, z, x, top, z, ashlar)
        if (x, z) in inner:
            b.box(x, BASE + 1, z, x, top, z, AIR)
            b.set(x, STATE, z, boards)
            b.set(x, LOFT, z, boards)
            b.set(x, top, z, flags)
        else:
            for y in (BASE, STATE, LOFT):
                b.set(x, y, z, BAND)
    for x, z in rim:
        b.box(x, 0, z, x, 1, z, ashlar)
        b.set(x, 2, z, "stone_brick_slab", type="bottom")
        b.set(x, top - 1, z, "stone_brick_slab", type="top")
        b.set(x, top, z, BAND)
        b.set(x, top + 1, z, ashlar)
        if (x + z) % 2 == 0:
            b.set(x, top + 2, z, "stone_brick_wall")
    room = Build(b.w, b.d)
    throne_hall(room, c - 10, 5, c + 10, 24, c)
    chambers(room, c - 9, 5, c + 9, 24, c, 10, 19)
    for (x, y, z), cell in room.cells.items():
        if (x, z) in inner:
            b.cells[x, y, z] = cell
    b.chairs |= room.chairs
    for y, high, glass in ((BASE + 5, 5, "light_blue_stained_glass_pane"), (STATE + 2, 3, "glass_pane"), (LOFT + 2, 3, "glass_pane")):
        for s in (-5, 5) if y == BASE + 5 else (-4, 4):
            for side in (-1, 1):
                pierce(b, inner, outer, [(c + side * k, m + s) for k in range(13, 5, -1)], y, high, glass)
            pierce(b, inner, outer, [(c + s, m - k) for k in range(13, 5, -1)], y, high, glass)
    # Turrets.
    for cx, cz in ((6, 5), (26, 5), (6, 25), (26, 25)):
        cells = disc(cx, cz, 3.6)
        wall = shell(cells)
        for x, z in cells:
            if (x, z) not in inner:
                b.box(x, 0, z, x, 39, z, ashlar)
            else:
                b.box(x, top + 1, z, x, 39, z, ashlar)
            if (x, z) not in wall:
                b.box(x, 34, z, x, 39, z, AIR)
                b.set(x, 33, z, boards)
        for x, z in wall:
            b.set(x, 39, z, BAND)
            b.set(x, 33, z, BAND)
            if (x, z) in ((cx - 3, cz), (cx + 3, cz), (cx, cz - 3), (cx, cz + 3)):
                arrow_slit(b, x, 36, z)
                if (x, z) not in outer:
                    arrow_slit(b, x, 20, z)
                    arrow_slit(b, x, 9, z)
        cone(b, cx, cz, 4.4, 40, "deepslate_tiles", 0.4)
        b.beam(cx - 2, 39, cz, cx + 2, 39, cz, "dark_oak_log")
        b.set(cx, 38, cz, "lantern", hanging="true")
    shaft(b, 24, 3, (BASE, 11, STATE, LOFT, top))
    exits(b, 24, 6, 21, (BASE, STATE, LOFT, top))
    b.box(25, top + 1, 4, 27, top + 2, 6, AIR)
    # The upper drum.
    peak = 48
    cells = disc(c, m, 7.4)
    wall = shell(cells)
    for x, z in cells:
        for y in range(top + 1, peak + 1):
            b.set(x, y, z, ashlar if (x, z) in wall else AIR)
        for y in (40, peak):
            b.set(x, y, z, BAND if (x, z) in wall else boards)
    for i, (x, z) in enumerate(sorted(wall, key=lambda q: math.atan2(q[1] - m, q[0] - c))):
        if i % 5 == 0:
            b.box(x, 43, z, x, 45, z, "glass_pane")
    b.box(c, top + 1, m + 7, c, top + 2, m + 7, AIR)
    ladder(b, c, top + 1, m - 6, 40, "south")
    for y in (40, peak):
        b.set(c, y - 1, m, "lantern", hanging="true")
    for x, z in shell(disc(c, m, 8.4)):
        b.set(x, peak, z, "stone_brick_slab", type="top")
    cone(b, c, m, 8.4, peak + 1, "deepslate_tiles", 0.5)
    # The way in: a porch as high as the hall.
    b.box(10, 0, 24, 22, 18, 29, ashlar)
    b.ring(10, 18, 24, 22, 18, 29, BAND)
    for x, z in inner:
        if z >= 24:
            b.box(x, BASE + 1, z, x, 16, z, AIR)
            b.box(x, STATE, z, x, STATE, z, boards)
            b.box(x, STATE + 1, z, x, LOFT - 1, z, AIR)
    portal(b, c, 29)
    b.box(c - 1, BASE + 1, 23, c + 1, BASE + 3, 27, AIR)
    b.box(c - 2, BASE, 23, c + 2, BASE, 29, flags)
    merlons(b, [(x, 29) for x in range(10, 23)], 19)
    for x in (10, 22):
        b.box(x, 19, 27, x, 19, 28, ashlar)
    b.box(c - 1, 13, 29, c + 1, 16, 29, "yellow_stained_glass_pane")
    b.box(10, 0, 30, 22, BASE - 1, 30, ashlar)
    b.box(10, BASE, 30, 22, BASE, 30, flags)
    steps(b, 10, 22, 34)
    b.box(9, 0, 35, 23, 0, 35, flags)
    for x in (c - 5, c + 5):
        hanging(b, x, 8, 30, 16)
    for x in (10, 22):
        b.set(x, BASE + 1, 30, "stone_brick_wall")
        b.set(x, BASE + 2, 30, "lantern", hanging="false")


def pierce(b, inner, outer, line, y, high, glass):
    """A window in a round wall: glass in the outermost course, nothing behind it."""
    first = True
    for x, z in line:
        if (x, z) in inner:
            return
        if (x, z) in outer:
            b.box(x, y, z, x, y + high - 1, z, glass if first else AIR)
            if first:
                b.set(x, y + high, z, "chiseled_stone_bricks")
            first = False


for name, x, z in (("royal", 16, 5), ("crown", 16, 5), ("palace", 21, 5), ("drum", 16, 6)):
    EXTRA["castle/keep_" + name] = [("throne", x, BASE + 2, z, "south")]


# --- Within the walls ------------------------------------------------------------------------------------------------

@building("castle/great_hall_b", "hall", 31, 17)
def great_hall_b(b):
    """Where the garrison eats: as long as a church and nearly as high."""
    b.box(1, 0, 2, 29, 0, 14, flags)
    b.ring(1, 0, 2, 29, 10, 14, ashlar)
    hollow(b, 2, 1, 3, 28, 10, 13)
    b.ring(1, 1, 2, 29, 1, 14, BAND)
    b.gable(0, 1, 30, 15, 10, "x", *SLATE, steep=True, fill=ashlar)
    for x in (4, 8, 12, 18, 22, 26):
        for z in (2, 14):
            b.box(x, 3, z, x, 7, z, "light_blue_stained_glass_pane" if x % 8 == 4 else "yellow_stained_glass_pane")
            b.set(x, 8, z, "chiseled_stone_bricks")
    for x in (2, 6, 10, 20, 24, 28):
        for z, up in ((1, "south"), (15, "north")):
            b.box(x, 0, z, x, 6, z, ashlar)
            b.stair(x, 7, z, "stone_brick_stairs", up)
    for x, up in ((1, "east"), (29, "west")):
        b.box(x, 4, 7, x, 9, 9, "light_blue_stained_glass_pane")
        b.box(x, 4, 8, x, 11, 8, "yellow_stained_glass_pane")
        b.box(x, 13, 8, x, 16, 8, "blue_stained_glass_pane")
    # A porch with a gable of its own.
    b.box(12, 0, 15, 18, 0, 16, flags)
    b.box(13, 1, 14, 17, 5, 14, ashlar)
    for x in (13, 17):
        b.box(x, 1, 15, x, 4, 16, ashlar)
    b.box(14, 1, 15, 16, 4, 16, AIR)
    b.box(13, 5, 15, 17, 5, 16, ashlar)
    b.set(15, 5, 16, "chiseled_stone_bricks")
    b.stair(14, 4, 16, "stone_brick_stairs", "west", "top")
    b.stair(16, 4, 16, "stone_brick_stairs", "east", "top")
    for x, y, up in ((12, 5, "east"), (18, 5, "west"), (13, 6, "east"), (17, 6, "west"), (14, 7, "east"), (16, 7, "west")):
        for z in (15, 16):
            b.stair(x, y, z, "deepslate_tile_stairs", up)
    for z in (15, 16):
        b.box(14, 6, z, 16, 6, z, ashlar)
        b.set(15, 7, z, ashlar)
        b.set(15, 8, z, "deepslate_tile_slab", type="bottom")
    b.door(15, 1, 14, "south", "dark_oak_door")
    b.set(15, 4, 15, "lantern", hanging="true")
    # The open roof: tie beams, king posts and iron wheels of light.
    for x in (5, 10, 15, 20, 25):
        b.beam(x, 11, 3, x, 11, 13, "dark_oak_log")
        b.box(x, 12, 8, x, 22, 8, "dark_oak_fence")
        for z, up in ((3, "north"), (13, "south")):
            b.stair(x, 10, z, "dark_oak_stairs", up, "top")
        b.hang(x, 10, 8, 3)
        for z in (5, 11):
            b.hang(x, 10, z, 2)
    # High table on a dais at the west end.
    b.box(2, 1, 3, 5, 1, 13, BAND)
    for z in (7, 8, 9):
        b.stair(6, 1, z, "polished_andesite_stairs", "west")
    for z in range(5, 12):
        b.table(4, 2, z, "dark_oak")
        b.chair(3, 2, z, "west", "dark_oak")
    b.box(2, 3, 6, 2, 8, 10, "blue_wool")
    b.box(2, 4, 8, 2, 7, 8, "yellow_wool")
    # Two long tables, broken in the middle so that one can cross.
    for z in (5, 11):
        for x in [*range(9, 14), *range(17, 25)]:
            b.table(x, 1, z, "spruce")
            if x % 2:
                b.chair(x, 1, z - 1, "north")
                b.chair(x, 1, z + 1, "south")
    b.box(8, 0, 8, 25, 0, 8, "blue_wool")
    # A fireplace one could roast an ox in.
    b.box(28, 1, 6, 28, 10, 10, "stone_bricks")
    for z in (7, 8, 9):
        b.box(28, 1, z, 28, 2, z, AIR)
        b.set(28, 1, z, "campfire", lit="true", facing="west")
    b.box(27, 4, 6, 27, 4, 10, "stone_brick_stairs", facing="east", half="top")
    b.set(27, 1, 3, "barrel", facing="up")
    b.set(26, 1, 3, "barrel", facing="up")
    b.set(27, 2, 3, "barrel", facing="south")
    b.set(27, 1, 13, "smoker", facing="west")
    b.set(26, 1, 13, "water_cauldron", level="3")


@building("castle/standard", "street", 3, 3)
def standard_pole(b):
    """The colours of the house on a pole, to line an avenue with."""
    b.box(0, 0, 0, 2, 0, 2, "polished_andesite")
    b.box(0, 1, 0, 2, 1, 2, "stone_brick_slab", type="bottom")
    b.set(1, 1, 1, "chiseled_stone_bricks")
    b.box(1, 2, 1, 1, 9, 1, "dark_oak_fence")
    b.box(0, 9, 1, 2, 9, 1, "dark_oak_fence")
    for y in range(4, 9):
        for x in (0, 2):
            b.set(x, y, 1, "blue_wool")
        b.set(1, y, 1, ("yellow" if 4 < y < 8 else "blue") + "_wool")
    for x in (0, 2):
        b.set(x, 4, 1, None)
    b.set(1, 10, 1, "lantern", hanging="false")


@building("castle/training_yard", "yard", 11, 9)
def training_yard(b):
    """Sand, straw men and butts."""
    b.box(0, 0, 0, 10, 0, 8, lambda x, y, z: "coarse_dirt" if speckle(x, y, z) < 45 else "gravel" if speckle(x, y, z) < 60 else "packed_mud")
    for x in (0, 4, 6, 10):
        b.set(x, 1, 0, "spruce_fence")
    for z in range(1, 9):
        if z not in (4, 5):
            b.set(0, 1, z, "spruce_fence")
            b.set(10, 1, z, "spruce_fence")
    for x in (2, 8):
        b.set(x, 1, 0, "hay_block", axis="x")
        b.set(x, 2, 0, "target")
    for x in (1, 3, 5, 7, 9):
        b.set(x, 1, 0, "spruce_fence")
    for x in (3, 7):
        b.set(x, 1, 4, "spruce_fence")
        b.set(x, 2, 4, "hay_block", axis="y")
        b.set(x, 3, 4, "carved_pumpkin", facing="south")
    b.set(1, 1, 7, "barrel", facing="up")
    b.set(9, 1, 7, "grindstone", face="floor", facing="west")


@building("castle/garden", "yard", 9, 9)
def garden(b):
    """Clipped hedges round a basin."""
    b.box(0, 0, 0, 8, 0, 8, "grass_block")
    for i in range(9):
        b.set(4, 0, i, flags)
        b.set(i, 0, 4, flags)
    for x, z in square(0, 0, 8, 8):
        if 4 not in (x, z):
            b.set(x, 1, z, "oak_leaves")
    for i, (x, z) in enumerate(((1, 1), (2, 1), (1, 2), (6, 1), (7, 1), (7, 2), (1, 6), (1, 7), (2, 7), (7, 6), (7, 7), (6, 7))):
        b.set(x, 1, z, ("allium", "poppy", "cornflower", "oxeye_daisy")[i % 4])
    b.box(3, 0, 3, 5, 0, 5, "stone_bricks")
    b.ring(3, 1, 3, 5, 1, 5, "stone_brick_slab", type="bottom")
    b.set(4, 1, 4, "chiseled_stone_bricks")
    b.set(4, 2, 4, "stone_brick_wall")
    b.set(4, 3, 4, "lantern", hanging="false")
