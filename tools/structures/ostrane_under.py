"""What lies under a settlement: the gaol of a village or town, and the undercroft of a castle with the ways that lead to it.

Everything down here is drawn from its floor up. ``DEEP`` layers lie below the grass, and people stand on layer one, eleven
steps down. The planner (dev.dynasty.terrain.Undercroft) digs the passages between the pieces: first a shell of masonry
wherever one goes, then the bore through all the shells, so that corners need no pieces of their own.
"""
from kit import AIR, BACK, SIDES
from ostrane import EXTRA, SINKS, SLATE, building, speckle, square

DEEP = 12
TOP = DEEP - 1  # Layer that replaces the grass.


# --- Materials -------------------------------------------------------------------------------------------------------

def masonry(x, y, z):
    h = speckle(x, y, z)
    if y <= 1:
        return "cobblestone" if h < 40 else "mossy_stone_bricks" if h < 70 else "stone_bricks"
    return "stone_bricks" if h < 74 else "cracked_stone_bricks" if h < 86 else "mossy_stone_bricks" if h < 94 else "andesite"


def paving(x, y, z):
    h = speckle(x, y, z)
    return "polished_andesite" if h < 34 else "andesite" if h < 58 else "stone_bricks" if h < 82 else "cobblestone"


def rough(x, y, z):
    h = speckle(x, y, z)
    return "cobblestone" if h < 48 else "mossy_cobblestone" if h < 78 else "gravel" if y == 0 else "andesite"


def crag(x, y, z):
    h = speckle(x, y, z)
    return "mossy_cobblestone" if h < 45 else "cobblestone" if h < 70 else "andesite"


# --- Parts -----------------------------------------------------------------------------------------------------------

def room(b, x0, z0, x1, z1, high):
    """A vaulted room: the ceiling springs from the walls on a course of upturned steps."""
    b.box(x0, 0, z0, x1, 0, z1, paving)
    b.box(x0, 1, z0, x1, high, z1, AIR)
    for x in range(x0, x1 + 1):
        b.stair(x, high, z0, "stone_brick_stairs", "north", "top")
        b.stair(x, high, z1, "stone_brick_stairs", "south", "top")
    for z in range(z0 + 1, z1):
        b.stair(x0, high, z, "stone_brick_stairs", "west", "top")
        b.stair(x1, high, z, "stone_brick_stairs", "east", "top")


def pillar(b, x, z, high):
    b.set(x, 1, z, "chiseled_stone_bricks")
    b.box(x, 2, z, x, high - 1, z, "stone_brick_wall")
    b.set(x, high, z, "chiseled_stone_bricks")
    for side, (dx, dz) in SIDES.items():
        b.stair(x + dx, high, z + dz, "stone_brick_stairs", BACK[side], "top")


def passage(b, x, z, side, door="spruce_door"):
    """A door in a wall one block thick, under a lintel."""
    b.set(x, 3, z, "chiseled_stone_bricks")
    b.set(x, 0, z, "polished_andesite")
    if door:
        b.door(x, 1, z, side, door)
    else:
        b.box(x, 1, z, x, 2, z, AIR)


def tun(b, x, z, side):
    """A cask as tall as a man, lying on its side with the tap towards the room."""
    dx, dz = SIDES[side]
    ax, az = abs(dz), abs(dx)
    axis = "x" if dx else "z"
    for a in (0, 1):
        for y in (1, 2):
            b.set(x + a * ax, y, z + a * az, "stripped_spruce_log", axis=axis)
            b.set(x + a * ax + dx, y, z + a * az + dz, "spruce_trapdoor", facing=side, open="true", half="bottom")


def stairwell(b, ox, oz):
    """A newel stair in a turret five blocks square, from the undercroft to a door in the open, both on the south side."""
    b.box(ox, 0, oz, ox + 4, TOP + 3, oz + 4, masonry)
    b.box(ox + 1, 1, oz + 1, ox + 3, TOP + 3, oz + 3, AIR)
    b.box(ox + 2, 0, oz + 2, ox + 2, TOP + 3, oz + 2, "stone_bricks")
    ring = [(1, 2), (1, 1), (2, 1), (3, 1), (3, 2), (3, 3), (2, 3), (1, 3)]
    up = {0: "north", 2: "east", 4: "south", 6: "west"}
    for i in range(2 * TOP):
        x, z = ring[i % 8]
        n = i // 2 + 1
        if i % 2 == 0:
            b.stair(ox + x, n, oz + z, "stone_brick_stairs", up[i % 8])
        else:
            b.set(ox + x, n, oz + z, masonry)
    # The landing behind the door, and the way out below. Whoever climbs past underneath needs the corner beside it for their head.
    for x in (2, 3):
        b.set(ox + x, TOP, oz + 3, "polished_andesite")
    b.set(ox + 1, TOP + 1, oz + 3, "spruce_fence", north="false", south="true", west="true", east="false")
    b.box(ox + 3, 1, oz + 3, ox + 3, 2, oz + 3, AIR)
    b.door(ox + 2, TOP + 1, oz + 4, "south", "spruce_door")
    b.set(ox + 2, TOP + 3, oz + 4, "chiseled_stone_bricks")
    # Slits above the ground, a light over the landing, and one in a niche below where it is in nobody's way.
    for x, z in ((0, 2), (4, 2), (2, 0)):
        b.set(ox + x, TOP + 2, oz + z, "iron_bars")
    b.set(ox + 3, TOP + 3, oz + 3, "lantern", hanging="true")
    b.set(ox, 3, oz + 3, "lantern", hanging="false")
    b.hip(ox, oz, ox + 4, oz + 4, TOP + 4, *SLATE, steep=True, cap="polished_blackstone_wall")


def cell(b, x0, z0, x1, z1, bars, door, high):
    """Straw, a bucket and a chain behind bars that run along ``z = bars``. The door is at ``x = door``."""
    room(b, x0, z0, x1, z1, high)
    for x in range(x0, x1 + 1):
        b.box(x, 1, bars, x, high, bars, "iron_bars")
        b.set(x, 0, bars, "polished_andesite")
    b.set(door, 3, bars, "chiseled_stone_bricks")


def door_of_iron(b, x, z, side):
    b.door(x, 1, z, side, "iron_door")


# --- Gaol ------------------------------------------------------------------------------------------------------------

@building("gaol", "gaol", 11, 15)
def gaol(b):
    b.entry = (5, 1, 6)
    b.box(0, 0, 4, 10, 6, 14, masonry)
    stairwell(b, 3, 0)
    # Where the gaoler sits.
    room(b, 1, 5, 9, 8, 4)
    b.box(5, 1, 4, 5, 2, 4, AIR)
    b.set(5, 3, 4, "chiseled_stone_bricks")
    b.box(5, 4, 5, 5, 4, 8, "chiseled_stone_bricks")
    b.table(2, 1, 5)
    b.chair(3, 1, 5, "east")
    b.set(1, 1, 5, "barrel", facing="up")
    b.set(1, 2, 5, "candle", candles="2", lit="true")
    b.set(9, 1, 5, "dynasty:strongbox", facing="south")
    b.set(8, 4, 6, "lantern", hanging="true")
    b.set(2, 4, 7, "lantern", hanging="true")
    b.set(9, 3, 8, "iron_chain", axis="y")
    b.set(9, 4, 8, "iron_chain", axis="y")
    # Two cells.
    for x0, x1, door in ((1, 4, 3), (6, 9, 7)):
        cell(b, x0, 10, x1, 13, 9, door, 4)
        door_of_iron(b, door, 9, "north")
    b.box(5, 1, 9, 5, 4, 13, masonry)
    for x, bucket in ((1, 4), (9, 6)):
        b.set(x, 1, 13, "dynasty:thatch_slab", type="bottom")
        b.set(x, 1, 12, "dynasty:thatch_slab", type="bottom")
        b.set(bucket, 1, 13, "cauldron")
        b.set(x, 3, 13, "iron_chain", axis="y")
    b.set(4, 3, 13, "cobweb")
    b.set(6, 3, 11, "cobweb")


EXTRA["gaol"] = [("cell", 3, 1, 11, "north"), ("cell_door", 3, 1, 9, "north"), ("box", 9, 1, 5, "south"), ("prisoner", 8, 1, 12, "north"),
                 ("top", 5, TOP + 1, 3, "south"), ("foot", 5, 1, 5, "south")]
SINKS["gaol"] = DEEP


# --- Undercroft ------------------------------------------------------------------------------------------------------

@building("castle/undercroft", "undercroft", 29, 29)
def undercroft(b):
    b.entry = (14, 1, 14)
    b.box(0, 0, 0, 28, 6, 28, masonry)
    # Two galleries that cross under the bailey.
    room(b, 13, 1, 15, 27, 4)
    room(b, 1, 13, 27, 15, 4)
    b.box(13, 4, 13, 15, 4, 15, AIR)
    b.box(13, 5, 13, 15, 5, 15, "chiseled_stone_bricks")
    for x, z in ((13, 12), (15, 12), (13, 16), (15, 16), (12, 13), (12, 15), (16, 13), (16, 15)):
        b.set(x, 4, z, "chiseled_stone_bricks") if b.at(x, 4, z) != AIR else None
    b.set(14, 4, 14, "lantern", hanging="true")
    for a in (4, 24):
        b.set(14, 4, a, "lantern", hanging="true")
        b.set(a, 4, 14, "lantern", hanging="true")
    # Ribs between the doors, which stand in the walls like pillars and meet overhead.
    for a in (3, 11, 17, 22):
        for x, z in ((12, a), (16, a), (a, 12), (a, 16)):
            b.set(x, 1, z, "chiseled_stone_bricks")
            b.box(x, 2, z, x, 3, z, "polished_andesite")
        b.set(14, 4, a, "stone_brick_slab", type="top")
        b.set(a, 4, 14, "stone_brick_slab", type="top")
    # Blind arches at the four ends; a passage breaks through where there is one.
    for x, z in ((14, 0), (14, 28), (0, 14), (28, 14)):
        b.box(x, 1, z, x, 2, z, "cobblestone")
        b.set(x, 3, z, "chiseled_stone_bricks")

    stores(b)
    prison(b)
    kitchen(b)
    dormitory(b)
    guardroom(b)
    strongroom(b)


def stores(b):
    room(b, 1, 1, 11, 11, 5)
    passage(b, 12, 6, "east")
    for x in (4, 8):
        for z in (4, 8):
            pillar(b, x, z, 5)
    b.set(6, 5, 6, "iron_chain", axis="y")
    b.set(6, 4, 6, "lantern", hanging="true")
    for z in (2, 5, 9):
        tun(b, 1, z, "east")
    for x, z in ((4, 1), (5, 1), (9, 1), (10, 1), (6, 11), (7, 11), (11, 10)):
        b.set(x, 1, z, "barrel", facing="up")
    b.set(5, 2, 1, "barrel", facing="south")
    b.set(9, 2, 1, "barrel", facing="south")
    b.set(4, 2, 1, "candle", candles="3", lit="true")
    b.set(11, 1, 2, "chest", facing="west")
    b.set(11, 1, 11, "chest", facing="north")
    # Hay for the stable, sacks of flour, a crane hook and what hangs from it.
    b.box(3, 1, 11, 4, 1, 11, "hay_block", axis="x")
    b.set(3, 2, 11, "hay_block", axis="x")
    for x, z in ((7, 1), (6, 1), (11, 4)):
        b.set(x, 1, z, "white_wool")
    b.set(7, 2, 1, "white_carpet")
    b.set(10, 5, 10, "iron_chain", axis="y")
    b.set(1, 4, 11, "cobweb")


def prison(b):
    b.box(17, 1, 1, 27, 5, 11, masonry)
    room(b, 17, 7, 27, 11, 5)
    passage(b, 16, 9, "west")
    for x0, door in ((17, 18), (21, 22), (25, 26)):
        cell(b, x0, 1, x0 + 2, 5, 6, door, 4)
        door_of_iron(b, door, 6, "south")
        b.set(x0 + 2, 1, 1, "dynasty:thatch_slab", type="bottom")
        b.set(x0 + 2, 1, 2, "dynasty:thatch_slab", type="bottom")
        b.set(x0, 1, 1, "cauldron")
        b.set(x0 + 2, 3, 1, "iron_chain", axis="y")
    b.set(17, 3, 2, "cobweb")
    b.set(27, 3, 5, "cobweb")
    b.table(20, 1, 11)
    b.chair(21, 1, 11, "east")
    b.chair(19, 1, 11, "west")
    b.set(27, 1, 10, "dynasty:strongbox", facing="west")
    b.set(27, 1, 11, "barrel", facing="up")
    b.set(27, 2, 11, "candle", candles="2", lit="true")
    for x in (19, 25):
        b.set(x, 5, 9, "lantern", hanging="true")
    for z in (8, 9):
        b.set(27, 4, z, "iron_chain", axis="y")


def kitchen(b):
    room(b, 1, 17, 11, 21, 5)
    passage(b, 12, 19, "east")
    b.hearth(1, 1, 19, "east", "bricks")
    b.set(1, 4, 19, "bricks")
    b.set(1, 1, 17, "smoker", facing="east", lit="false")
    b.set(1, 1, 21, "water_cauldron", level="3")
    for x, half in ((5, "west"), (7, "east")):
        b.stair(x, 1, 19, "spruce_stairs", half, "top")
    b.set(6, 1, 19, "stripped_spruce_log", axis="y")
    b.set(6, 2, 19, "candle", candles="3", lit="true")
    b.set(5, 1, 17, "crafting_table")
    b.set(4, 1, 17, "barrel", facing="up")
    b.set(8, 1, 17, "barrel", facing="up")
    b.set(10, 1, 21, "composter")
    b.set(4, 1, 21, "crafting_table")
    b.set(7, 1, 21, "barrel", facing="up")
    b.set(7, 2, 21, "potted_fern")
    for x in (4, 6, 8):
        b.set(x, 5, 19, "iron_chain", axis="y")
    b.set(9, 5, 19, "lantern", hanging="true")
    b.set(3, 5, 19, "lantern", hanging="true")


def dormitory(b):
    room(b, 1, 23, 11, 27, 5)
    passage(b, 12, 25, "east")
    for x, colour in ((1, "blue"), (3, "blue"), (5, "red"), (7, "blue"), (9, "red")):
        b.bed(x, 1, 26, "south", colour)
    for x in (2, 6, 8):
        b.set(x, 1, 27, "spruce_slab", type="top")
    b.set(4, 1, 27, "barrel", facing="up")
    b.set(6, 2, 27, "candle", candles="1", lit="true")
    b.table(3, 1, 23)
    b.chair(2, 1, 23, "west")
    b.chair(4, 1, 23, "east")
    b.chair(8, 1, 23, "north")
    b.set(10, 1, 23, "loom", facing="south")
    b.set(6, 5, 25, "lantern", hanging="true")


def guardroom(b):
    room(b, 17, 17, 27, 21, 5)
    passage(b, 16, 19, "west")
    b.bed(24, 1, 17, "east", "red")
    b.bed(24, 1, 21, "east", "red")
    b.table(20, 1, 17)
    b.chair(19, 1, 17, "west")
    b.chair(21, 1, 17, "east")
    b.set(27, 1, 19, "barrel", facing="up")
    b.set(27, 2, 19, "candle", candles="2", lit="true")
    b.set(18, 1, 21, "grindstone", face="floor", facing="north")
    b.set(22, 5, 19, "lantern", hanging="true")
    for z in (18, 20):
        b.set(27, 3, z, "red_wool")


def strongroom(b):
    room(b, 17, 23, 27, 27, 5)
    # Bars on both sides of the only door, so that whoever sits next door sees in.
    passage(b, 21, 22, "north")
    for x in (19, 20, 22, 23):
        b.box(x, 2, 22, x, 3, 22, "iron_bars")
    for x, side in ((18, "north"), (22, "north"), (26, "north")):
        b.set(x, 1, 27, "chest", facing=side)
    b.set(27, 1, 24, "chest", facing="west")
    b.set(17, 1, 24, "chest", facing="east")
    for x in (20, 24):
        b.set(x, 1, 27, "polished_andesite")
        b.set(x, 2, 27, "yellow_candle", candles="4", lit="true")
    b.box(20, 0, 24, 24, 0, 25, "red_wool")
    b.set(22, 5, 25, "lantern", hanging="true")
    for x in (19, 25):
        b.box(x, 2, 27, x, 3, 27, "blue_wool")


EXTRA["castle/undercroft"] = [("cell", 22, 1, 4, "south"), ("cell_door", 22, 1, 6, "south"), ("box", 27, 1, 10, "west"),
                              ("prisoner", 18, 1, 3, "south"), ("prisoner", 26, 1, 3, "south"),
                              ("warder", 23, 1, 9, "north"), ("sentry", 21, 1, 20, "north"), ("round", 14, 1, 10, "north"), ("round", 14, 1, 20, "south"),
                              ("round", 9, 1, 14, "west"), ("round", 20, 1, 14, "east"), ("cellarer", 6, 1, 3, "north"), ("cellarer", 9, 1, 9, "south")]
SINKS["castle/undercroft"] = DEEP
EXTRA["castle/cellar_stair"] = [("top", 2, TOP + 1, 3, "south"), ("foot", 2, 1, 3, "south")]


# --- The ways down ---------------------------------------------------------------------------------------------------

@building("castle/cellar_stair", "stair", 5, 5)
def cellar_stair(b):
    stairwell(b, 0, 0)


@building("castle/passage_shell", "passage", 5, 5)
def passage_shell(b):
    b.box(0, 0, 0, 4, 4, 4, masonry)
    b.box(1, 0, 1, 3, 0, 3, paving)


@building("castle/passage_bore", "passage", 3, 3)
def passage_bore(b):
    b.box(0, 1, 0, 2, 3, 2, AIR)


@building("castle/passage_door", "passage", 1, 1)
def passage_door(b):
    b.box(0, 1, 0, 0, 2, 0, AIR)


@building("castle/passage_light", "passage", 1, 1)
def passage_light(b):
    b.set(0, 3, 0, "lantern", hanging="true")


@building("castle/drain_shell", "passage", 3, 3)
def drain_shell(b):
    b.box(0, 0, 0, 2, 3, 2, rough)


@building("castle/drain_bore", "passage", 1, 1)
def drain_bore(b):
    b.box(0, 1, 0, 0, 2, 0, AIR)


@building("castle/drain_light", "passage", 1, 1)
def drain_light(b):
    """Something grows down there that gives a little light, out of the way of heads and feet."""
    b.set(0, 2, 0, "glow_lichen", up="true", down="false", north="false", east="false", south="false", west="false")


@building("castle/drain_foot", "passage", 5, 5)
def drain_foot(b):
    """Where the ladder ends."""
    b.box(0, 0, 0, 4, 4, 4, rough)
    b.box(2, 1, 2, 2, 4, 2, "ladder", facing="south")
    b.box(2, 1, 3, 2, 2, 4, AIR)


@building("castle/drain_rung", "passage", 3, 3)
def drain_rung(b):
    b.box(0, 0, 0, 2, 0, 2, crag)
    b.set(1, 0, 1, "ladder", facing="south")


@building("castle/drain_mouth", "passage", 5, 5)
def drain_mouth(b):
    """A heap of boulders outside the walls, with a hatch in its shadow."""
    b.box(0, 0, 0, 4, 0, 4, crag)
    for x, z in square(0, 0, 4, 4):
        if x in (0, 4) and z in (0, 4):
            b.set(x, 0, z, None)
        elif (x, z) != (2, 4):
            b.box(x, 1, z, x, 1 + (speckle(x, 1, z) < 55), z, crag)
    b.box(1, 1, 1, 3, 2, 3, crag)
    b.box(1, 3, 1, 3, 3, 2, crag)
    b.set(3, 3, 1, None)
    b.box(2, 1, 2, 2, 2, 3, AIR)
    b.set(2, 0, 2, "spruce_trapdoor", facing="south", half="top", open="false")
    b.set(2, 1, 4, "vine", north="false", south="false", east="true", west="false", up="false") if b.at(3, 1, 4) else None
    b.set(2, 3, 3, "mossy_cobblestone_slab", type="bottom")


for n in ("cellar_stair", "passage_shell", "passage_bore", "passage_door", "passage_light", "drain_shell", "drain_bore", "drain_light", "drain_foot"):
    SINKS["castle/" + n] = DEEP
