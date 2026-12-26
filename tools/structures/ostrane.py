"""The buildings of the Ostrane, the feudal heartland culture.

Fieldstone footings, dark oak frames and white plaster; thatch in the villages, slate in the towns, grey ashlar and
steep slate caps on the castles. Run from the repository root to write the templates and the footprints the settlement
planner lays out:

    python3 tools/structures/ostrane.py
"""
import json
import shutil
import sys
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from anchors import anchors  # noqa: E402
from kit import AIR, RIGHT, SIDES, Build  # noqa: E402

RESOURCES = Path("dynasty-terrain/src/main/resources/data/dynasty/blueprints")
TEMPLATES = Path("dynasty-mod/src/main/resources/data/dynasty/structure")
BUILDINGS = {}
SINKS = {}  # Layers that belong below the ground, where it is not just the floor.
WALK = 7  # Layer of the wall-walk's paving, shared by every wall, tower and gate.


def building(name, function, width, depth, door=None):
    def add(design):
        def make():
            b = Build(width, depth, zlib.crc32(name.encode()))
            design(b)
            return b
        BUILDINGS[name] = (function, make, width, depth, width // 2 if door is None else door)
        return design
    return add


# --- Materials -------------------------------------------------------------------------------------------------------

def speckle(x, y, z, n=100):
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0x7FFFFFFF
    return (h ^ h >> 7 ^ h >> 13) % n


def fieldstone(x, y, z):
    h = speckle(x, y, z)
    return "cobblestone" if h < 66 else "andesite" if h < 90 else "mossy_cobblestone"


def ashlar(x, y, z):
    h = speckle(x, y, z)
    if y <= 1:
        return "cobblestone" if h < 45 else "mossy_stone_bricks" if h < 70 else "andesite"
    return "stone_bricks" if h < 80 else "cracked_stone_bricks" if h < 87 else "mossy_stone_bricks" if h < 92 and y < 5 else "andesite"


def flags(x, y, z):
    h = speckle(x, y, z)
    return "stone_bricks" if h < 40 else "andesite" if h < 70 else "cobblestone" if h < 88 else "polished_andesite"


def boards(x, y, z):
    return "spruce_planks" if speckle(x // 3, y, z) < 78 else "dark_oak_planks"


def plaster(x, y, z):
    return "dynasty:plaster"


THATCH = ("dynasty:thatch_stairs", "dynasty:thatch", "dynasty:thatch_slab")
SHINGLE = ("spruce_stairs", "spruce_planks", "spruce_slab")
OAK = ("dark_oak_stairs", "dark_oak_planks", "dark_oak_slab")
SLATE = ("deepslate_tile_stairs", "deepslate_tiles", "deepslate_tile_slab")
TILE = ("brick_stairs", "bricks", "brick_slab")
POST = "stripped_dark_oak_log"


# --- Parts -----------------------------------------------------------------------------------------------------------

def frame(b, x0, y0, z0, x1, y1, z1, posts_x, posts_z, infill=plaster, post=POST, rail=True):
    """A storey of timber framing: posts, a head rail and plaster between."""
    b.ring(x0, y0, z0, x1, y1, z1, infill)
    for x in {x0, x1, *posts_x}:
        for z in (z0, z1):
            b.beam(x, y0, z, x, y1, z, post)
    for z in {z0, z1, *posts_z}:
        for x in (x0, x1):
            b.beam(x, y0, z, x, y1, z, post)
    if rail:
        for z in (z0, z1):
            b.box(x0, y1, z, x1, y1, z, post, axis="x")
        for x in (x0, x1):
            b.box(x, y1, z0, x, y1, z1, post, axis="z")


def hollow(b, x0, y0, z0, x1, y1, z1):
    b.box(x0, y0, z0, x1, y1, z1, AIR)


def floor(b, x0, z0, x1, z1, y=0, block=boards):
    b.box(x0, y, z0, x1, y, z1, block)


def merlons(b, cells, y, block=ashlar):
    """Battlements: a breast-high parapet with every other block raised."""
    for i, (x, z) in enumerate(cells):
        b.set(x, y, z, block)
        if i % 2 == 0:
            b.set(x, y + 1, z, "stone_brick_wall")


def square(x0, z0, x1, z1):
    """The cells round a rectangle, in walking order from the north-west corner."""
    return ([(x, z0) for x in range(x0, x1)] + [(x1, z) for z in range(z0, z1)]
            + [(x, z1) for x in range(x1, x0, -1)] + [(x0, z) for z in range(z1, z0, -1)])


def corbels(b, x0, z0, x1, z1, y):
    """Upside-down stairs that carry a jutting parapet ring."""
    for x in range(x0 + 1, x1):
        b.stair(x, y, z0, "stone_brick_stairs", "south", "top")
        b.stair(x, y, z1, "stone_brick_stairs", "north", "top")
    for z in range(z0, z1 + 1):
        b.stair(x0, y, z, "stone_brick_stairs", "east", "top")
        b.stair(x1, y, z, "stone_brick_stairs", "west", "top")


def ladder(b, x, y0, z, y1, side):
    b.box(x, y0, z, x, y1, z, "ladder", facing=side)


def flagpole(b, x, y, z, colour="blue"):
    """A pole with a swallow-tailed pennant."""
    b.box(x, y, z, x, y + 3, z, "dark_oak_fence")
    for dx, dy in ((1, 3), (2, 3), (1, 2)):
        if x + dx < b.w:
            b.set(x + dx, y + dy, z, colour + "_wool")


def kingpost(b, x, y, z, post=POST):
    """Runs a post up a gable for as long as there is gable wall to show it on."""
    while b.at(x, y, z) in ("dynasty:plaster", "spruce_planks", "dark_oak_planks"):
        b.set(x, y, z, post, axis="y")
        y += 1


def arrow_slit(b, x, y, z):
    b.set(x, y, z, "iron_bars")
    b.set(x, y + 1, z, "iron_bars")


def porch(b, x, z, side="south", roof="spruce_slab"):
    """A small canopy on brackets above a door."""
    dx, dz = SIDES[side]
    rx, rz = SIDES[RIGHT[side]]
    for s in (-1, 0, 1):
        b.soft(x + dx + s * rx, 3, z + dz + s * rz, roof, type="bottom")


# --- Village ---------------------------------------------------------------------------------------------------------

@building("village/well", "well", 5, 5)
def well(b):
    b.box(0, 0, 0, 4, 0, 4, fieldstone)
    b.ring(1, 1, 1, 3, 1, 3, fieldstone)
    b.set(2, 0, 2, "water")
    b.set(2, 1, 2, "water")
    for x in (1, 3):
        b.box(x, 2, 2, x, 3, 2, "dark_oak_fence")
    b.beam(1, 4, 2, 3, 4, 2, POST)
    b.set(2, 3, 2, "iron_chain", axis="y")
    for x in range(0, 5):
        b.stair(x, 4, 1, "spruce_stairs", "south")
        b.stair(x, 4, 3, "spruce_stairs", "north")
        b.set(x, 5, 2, "spruce_slab", type="bottom")
    for x in (0, 4):
        b.set(x, 4, 2, "spruce_planks")


@building("village/cottage_a", "housing", 9, 8)
def cottage_a(b):
    floor(b, 1, 1, 7, 6)
    b.ring(1, 0, 1, 7, 1, 6, fieldstone)
    frame(b, 1, 2, 1, 7, 4, 6, (4,), ())
    hollow(b, 2, 1, 2, 6, 4, 5)
    b.gable(0, 0, 8, 7, 4, "x", *THATCH, fill=plaster, eave="spruce_stairs")
    kingpost(b, 1, 5, 3)
    kingpost(b, 7, 5, 3)
    b.door(4, 1, 6, "south")
    b.set(4, 3, 6, POST, axis="x")
    b.window(2, 2, 6, "south", box="poppy")
    b.window(6, 2, 6, "south", box="dandelion")
    b.window(6, 2, 1, "north")
    b.window(7, 2, 3, "east")
    b.box(1, 1, 3, 1, 7, 4, fieldstone)
    b.chimney(1, 1, 3, 9, fieldstone)
    b.set(2, 1, 3, "smoker", facing="east", lit="true")
    b.set(2, 1, 4, "cauldron")
    b.bed(5, 1, 2, "east", "red")
    b.bed(4, 1, 2, "west", "red")
    b.table(5, 1, 4)
    b.chair(6, 1, 4, "east")
    b.set(2, 1, 2, "barrel", facing="up")
    b.set(2, 1, 5, "crafting_table")
    b.beam(2, 5, 3, 6, 5, 3, POST)
    b.set(4, 4, 3, "lantern", hanging="true")


@building("village/cottage_b", "housing", 11, 9, door=4)
def cottage_b(b):
    floor(b, 1, 1, 9, 7)
    # The house proper, and a lower byre leaning on its east side.
    b.ring(1, 0, 1, 7, 1, 7, fieldstone)
    frame(b, 1, 2, 1, 7, 4, 7, (3, 5), (4,))
    hollow(b, 2, 1, 2, 6, 4, 6)
    b.gable(0, 0, 8, 8, 4, "x", *THATCH, fill=plaster, eave="spruce_stairs")
    b.box(8, 1, 1, 8, 3, 7, AIR)
    for z in (2, 6):
        b.beam(9, 1, z, 9, 2, z, "spruce_log")
    for z in range(1, 8):
        b.set(8, 3, z, "spruce_stairs", facing="west", half="bottom")
        b.set(9, 3, z, "spruce_slab", type="bottom")
        b.set(10, 2, z, "spruce_slab", type="top")
    for z in range(1, 8):
        b.set(8, 0, z, "coarse_dirt")
        b.set(9, 0, z, "coarse_dirt")
    b.set(8, 1, 2, "hay_block", axis="z")
    b.set(8, 1, 3, "hay_block", axis="x")
    b.set(8, 2, 2, "hay_block", axis="x")
    for z in (3, 4, 5):
        b.set(9, 1, z, "spruce_fence")
    b.set(8, 1, 6, "composter", level="4")
    b.door(4, 1, 7, "south")
    b.set(4, 3, 7, POST, axis="x")
    b.window(2, 2, 7, "south", box="cornflower")
    b.window(6, 2, 7, "south", box="oxeye_daisy")
    b.window(4, 2, 1, "north")
    b.window(1, 2, 3, "west")
    b.window(1, 2, 5, "west")
    kingpost(b, 1, 5, 4)
    kingpost(b, 7, 5, 4)
    b.box(6, 1, 2, 6, 8, 2, fieldstone)
    b.hearth(5, 1, 2, "south", "cobblestone")
    b.chimney(6, 1, 2, 9, fieldstone)
    b.bed(2, 1, 3, "north", "blue")
    b.bed(3, 1, 3, "north", "blue")
    b.table(3, 1, 5)
    b.chair(2, 1, 5, "west")
    b.set(6, 1, 6, "barrel", facing="up")
    b.set(6, 2, 6, "decorated_pot", facing="north")
    b.set(2, 1, 6, "loom", facing="east")
    b.beam(2, 5, 4, 6, 5, 4, POST)
    b.set(4, 4, 4, "lantern", hanging="true")


@building("village/longhouse", "housing", 15, 9)
def longhouse(b):
    floor(b, 1, 1, 13, 7)
    b.ring(1, 0, 1, 13, 1, 7, fieldstone)
    frame(b, 1, 2, 1, 13, 5, 7, (3, 6, 8, 11), (4,))
    hollow(b, 2, 1, 2, 12, 5, 6)
    b.gable(0, 0, 14, 8, 5, "x", *THATCH, fill=boards, eave="spruce_stairs")
    for x in (1, 13):
        kingpost(b, x, 6, 4)
    b.door(7, 1, 7, "south")
    b.box(6, 3, 7, 8, 3, 7, POST, axis="x")
    for x in (2, 4, 10, 12):
        b.window(x, 2, 7, "south", shutters="spruce_trapdoor" if x in (4, 10) else None)
        b.window(x, 2, 1, "north", shutters=None)
    b.window(1, 2, 3, "west")
    b.window(13, 2, 5, "east")
    # Tie beams and a long central hearth under a smoke hole.
    for x in (3, 7, 11):
        b.beam(x, 6, 2, x, 6, 6, POST)
    for x in (6, 7, 8):
        b.set(x, 0, 4, "cobblestone")
    b.set(7, 1, 4, "campfire", lit="true", facing="south")
    b.hang(3, 5, 4, 1)
    b.hang(11, 5, 4, 1)
    for x in (9, 10):
        b.table(x, 1, 4)
        b.chair(x, 1, 5, "south")
        b.chair(x, 1, 3, "north")
    b.bed(2, 1, 3, "north", "brown")
    b.bed(3, 1, 3, "north", "green")
    b.bed(2, 1, 5, "south", "red")
    b.set(4, 1, 2, "barrel", facing="up")
    b.set(12, 1, 2, "barrel", facing="up")
    b.set(12, 2, 2, "barrel", facing="south")
    b.set(11, 1, 2, "crafting_table")
    b.set(12, 1, 6, "loom", facing="west")
    b.chimney(12, 6, 4, 10, fieldstone)


@building("village/barn", "farm", 13, 10)
def barn(b):
    b.box(1, 0, 1, 11, 0, 8, lambda x, y, z: "coarse_dirt" if speckle(x, y, z) < 60 else "packed_mud")
    b.ring(1, 0, 1, 11, 1, 8, fieldstone)
    b.ring(1, 2, 1, 11, 4, 8, "spruce_planks")
    for x in (1, 4, 8, 11):
        for z in (1, 8):
            b.beam(x, 1, z, x, 4, z, "spruce_log")
    hollow(b, 2, 1, 2, 10, 4, 7)
    b.gable(0, 0, 12, 9, 4, "x", *THATCH, fill="spruce_planks", eave="spruce_stairs")
    hollow(b, 5, 1, 8, 7, 3, 8)
    b.box(5, 4, 8, 7, 4, 8, "spruce_log", axis="x")
    for x, hinge in ((4, 1), (8, -1)):
        b.box(x, 1, 9, x, 3, 9, "spruce_trapdoor", facing="south", open="true", half="bottom")
    for x in (2, 10):
        b.set(x, 3, 8, "spruce_fence")
        b.set(x, 3, 1, "spruce_fence")
    for x, y, z in ((2, 1, 2), (3, 1, 2), (2, 1, 3), (2, 2, 2), (4, 1, 2), (3, 2, 2), (2, 1, 4), (9, 1, 2), (10, 1, 2), (10, 2, 2)):
        b.set(x, y, z, "hay_block", axis="x" if speckle(x, y, z) < 50 else "z")
    for z in (4, 5, 6):
        b.set(9, 1, z, "spruce_fence")
    b.set(9, 1, 7, "spruce_fence_gate", facing="west", open="false")
    b.set(9, 1, 3, "spruce_fence")
    b.set(10, 1, 5, "cauldron")
    b.beam(6, 5, 2, 6, 5, 7, "spruce_log")
    b.set(6, 4, 4, "lantern", hanging="true")
    b.set(2, 1, 7, "composter", level="6")
    b.set(3, 1, 7, "barrel", facing="up")
    # A hoist door in the gable.
    b.set(1, 6, 4, "dark_oak_trapdoor", facing="west", open="true", half="bottom")
    b.set(1, 6, 5, "dark_oak_trapdoor", facing="west", open="true", half="bottom")


@building("village/smithy", "smithy", 11, 10, door=3)
def village_smithy(b):
    b.box(1, 0, 1, 9, 0, 8, fieldstone)
    b.ring(1, 1, 1, 9, 3, 5, fieldstone)
    hollow(b, 2, 1, 2, 8, 3, 4)
    # The forge stands open to the street under the same roof.
    for x in (1, 5, 9):
        b.beam(x, 1, 8, x, 3, 8, "spruce_log")
    hollow(b, 1, 1, 6, 9, 3, 7)
    for x in (1, 5, 9):
        b.beam(x, 1, 8, x, 3, 8, "spruce_log")
    b.box(1, 4, 8, 9, 4, 8, "spruce_log", axis="x")
    b.box(1, 4, 1, 9, 4, 1, "spruce_log", axis="x")
    for x in (1, 9):
        b.box(x, 4, 2, x, 4, 7, "spruce_log", axis="z")
    b.box(2, 4, 2, 8, 4, 7, AIR)
    b.gable(0, 0, 10, 9, 4, "x", *SHINGLE, fill=boards)
    b.door(3, 1, 5, "south")
    b.window(2, 2, 1, "north")
    b.window(1, 2, 3, "west")
    b.box(7, 1, 3, 8, 9, 4, fieldstone)
    b.set(7, 1, 5, "blast_furnace", facing="south", lit="true")
    b.set(8, 1, 5, "furnace", facing="south", lit="true")
    b.box(7, 2, 5, 8, 2, 5, "iron_bars")
    b.set(7, 10, 4, "campfire", lit="true", facing="south")
    b.set(8, 10, 4, "cobblestone_slab", type="bottom")
    b.set(7, 10, 3, "cobblestone_slab", type="bottom")
    b.set(8, 10, 3, "cobblestone_slab", type="bottom")
    b.set(6, 1, 7, "anvil", facing="east")
    b.set(4, 1, 6, "grindstone", face="floor", facing="south")
    b.set(8, 1, 7, "water_cauldron", level="3")
    b.set(2, 1, 6, "smithing_table")
    b.set(2, 1, 7, "barrel", facing="up")
    b.beam(5, 4, 2, 5, 4, 7, "spruce_log")
    b.set(5, 3, 6, "lantern", hanging="true")
    b.bed(5, 1, 2, "east", "gray")
    b.set(2, 1, 2, "barrel", facing="up")
    b.set(4, 1, 2, "crafting_table")


@building("village/chapel", "chapel", 11, 17)
def chapel(b):
    # Nave with a steep roof, tower over the entrance.
    b.box(1, 0, 1, 9, 0, 12, flags)
    b.ring(1, 0, 1, 9, 5, 12, fieldstone)
    hollow(b, 2, 1, 2, 8, 5, 11)
    b.gable(0, 0, 10, 12, 5, "z", *SLATE, steep=True, fill=fieldstone)
    for z in (3, 6, 9):
        for x, side in ((1, "west"), (9, "east")):
            b.set(x, 2, z, "light_gray_stained_glass_pane")
            b.set(x, 3, z, "yellow_stained_glass_pane")
            b.set(x, 4, z, "light_blue_stained_glass_pane")
    for z in (1, 4, 8, 11):
        for x, up in ((0, "east"), (10, "west")):
            b.box(x, 0, z, x, 2, z, "cobblestone")
            b.stair(x, 3, z, "cobblestone_stairs", up)
    b.box(5, 2, 1, 5, 6, 1, "yellow_stained_glass_pane")
    b.box(4, 3, 1, 4, 5, 1, "red_stained_glass_pane")
    b.box(6, 3, 1, 6, 5, 1, "blue_stained_glass_pane")
    # Tower.
    b.box(3, 0, 12, 7, 0, 15, flags)
    b.ring(3, 0, 11, 7, 13, 15, fieldstone)
    hollow(b, 4, 1, 12, 6, 12, 14)
    hollow(b, 4, 1, 11, 6, 4, 11)
    b.box(4, 9, 12, 6, 9, 14, boards)
    b.door(5, 1, 15, "south", "dark_oak_door")
    b.set(5, 3, 15, "chiseled_stone_bricks")
    b.set(5, 6, 15, "yellow_stained_glass_pane")
    b.set(5, 7, 15, "yellow_stained_glass_pane")
    for x, z in ((5, 15), (5, 11), (3, 13), (7, 13)):
        b.box(x, 10, z, x, 12, z, AIR)
        b.set(x, 10, z, "cobblestone_wall")
    b.ring(3, 13, 11, 7, 13, 15, "stone_bricks")
    b.box(4, 13, 12, 6, 13, 14, "dark_oak_planks")
    b.set(5, 12, 13, "bell", attachment="ceiling", facing="north")
    b.hip(2, 10, 8, 16, 14, *SLATE, steep=True, cap="polished_blackstone_wall")
    b.hang(5, 8, 13, 1)
    # Pews face the altar at the north end.
    for z in (5, 7, 9):
        for x in (2, 3, 7, 8):
            b.chair(x, 1, z, "south", "dark_oak")
    b.box(4, 1, 2, 6, 1, 2, "stone_bricks")
    b.box(3, 0, 2, 7, 0, 3, "polished_andesite")
    b.set(4, 2, 2, "white_candle", candles="3", lit="true")
    b.set(6, 2, 2, "white_candle", candles="2", lit="true")
    b.set(3, 1, 3, "lectern", facing="south")
    b.box(5, 0, 4, 5, 0, 12, "red_wool")
    for z in (4, 8):
        b.beam(2, 6, z, 8, 6, z, POST)
        b.hang(5, 5, z, 1)


@building("village/windmill", "mill", 11, 11)
def windmill(b):
    def octagon(r, y, block):
        for z in range(-r, r + 1):
            for x in range(-r, r + 1):
                if abs(x) + abs(z) <= r + r // 2 and (max(abs(x), abs(z)) == r or abs(x) + abs(z) >= r + r // 2):
                    b.set(5 + x, y, 4 + z, block)
                elif abs(x) + abs(z) < r + r // 2 and max(abs(x), abs(z)) < r:
                    b.set(5 + x, y, 4 + z, AIR if y else boards)

    for y in range(0, 5):
        octagon(4, y, fieldstone)
    for y in range(5, 13):
        octagon(3, y, plaster if y not in (5, 9) else POST)
    for y in (5, 9):
        for z in range(-2, 3):
            for x in range(-2, 3):
                b.set(5 + x, y, 4 + z, boards)
    # Cap.
    b.hip(1, 0, 9, 8, 13, *OAK, steep=True, cap="dark_oak_fence")
    b.door(5, 1, 8, "south")
    for x, z in ((1, 4), (9, 4), (5, 0)):
        b.set(x, 2, z, "glass_pane")
    for y in (7, 11):
        b.set(2, y, 4, "glass_pane")
        b.set(8, y, 4, "glass_pane")
        b.set(5, y, 1, "glass_pane")
    # Stock and four sails in front of the cap.
    b.beam(5, 11, 7, 5, 11, 9, POST)
    b.set(5, 11, 10, "stripped_spruce_log", axis="z")
    for i in range(1, 6):
        for dx, dy in ((0, 1), (0, -1), (1, 0), (-1, 0)):
            b.set(5 + i * dx, 11 + i * dy, 10, "spruce_fence")
            if i > 1:
                sx, sy = -dy, dx
                if 0 <= 5 + i * dx + sx <= 10:
                    b.set(5 + i * dx + sx, 11 + i * dy + sy, 10, "white_wool")
    ladder(b, 7, 1, 4, 5, "west")
    b.set(8, 5, 4, plaster)
    b.box(8, 1, 4, 8, 4, 4, fieldstone)
    b.box(4, 1, 2, 6, 1, 2, "smooth_stone")
    b.set(5, 2, 2, "grindstone", face="floor", facing="south")
    b.box(3, 1, 5, 3, 1, 6, "hay_block", axis="y")
    b.set(3, 1, 4, "barrel", facing="up")
    b.set(5, 4, 4, "lantern", hanging="true")


def stall(b, a, c, goods):
    b.box(0, 0, 0, 4, 0, 3, lambda x, y, z: "coarse_dirt" if speckle(x, y, z) < 55 else "gravel")
    for x in (0, 4):
        for z in (0, 3):
            b.box(x, 1, z, x, 2, z, "spruce_fence")
    for x in range(5):
        cloth = a if x % 2 == 0 else c
        b.set(x, 3, 0, cloth + "_wool")
        b.stair(x, 3, 1, cloth + "_wool_stairs", "north")
        b.set(x, 3, 2, cloth + "_wool_slab", type="bottom")
        b.set(x, 3, 3, cloth + "_wool_slab", type="bottom")
    for x in (1, 2, 3):
        b.set(x, 1, 2, "spruce_slab", type="top")
    goods(b)


@building("village/stall_a", "market", 5, 4)
def stall_a(b):
    def goods(b):
        b.set(1, 1, 2, "barrel", facing="up")
        b.set(3, 1, 0, "barrel", facing="up")
        b.set(2, 2, 2, "decorated_pot", facing="south")
        b.set(3, 2, 2, "potted_dandelion")
        b.set(1, 1, 0, "pumpkin")
    stall(b, "red", "white", goods)


@building("village/stall_b", "market", 5, 4)
def stall_b(b):
    def goods(b):
        b.set(3, 1, 2, "hay_block", axis="x")
        b.set(1, 1, 0, "composter", level="7")
        b.set(1, 2, 2, "melon")
        b.set(3, 2, 2, "pumpkin")
        b.set(3, 1, 0, "barrel", facing="south")
    stall(b, "green", "yellow", goods)


# --- Castle and town walls -------------------------------------------------------------------------------------------

def curtain(b):
    """Five blocks of wall. South is outside. The base is splayed, the walk is three wide."""
    b.box(0, 0, 0, 4, WALK, 4, ashlar)
    b.box(0, 1, 1, 4, WALK - 1, 3, "cobblestone")
    b.box(0, WALK, 1, 4, WALK, 3, flags)
    for x in range(5):
        b.set(x, WALK + 1, 4, ashlar)
        if x % 2 == 0:
            b.set(x, WALK + 2, 4, ashlar)
        b.set(x, WALK + 1, 0, "stone_brick_wall")


@building("castle/wall", "wall", 5, 5)
def castle_wall(b):
    curtain(b)


@building("town/wall", "wall", 5, 5)
def town_wall(b):
    curtain(b)
    b.set(2, WALK + 2, 4, "lantern", hanging="false")


def tower(b, top, roof=None, w=9, d=9, openings=()):
    """A square tower with chamfered corners, a jutting parapet and doors on to the wall-walks."""
    x1, z1 = w - 2, d - 2
    b.ring(1, 0, 1, x1, top, z1, ashlar)
    b.box(2, 0, 2, x1 - 1, 0, z1 - 1, flags)
    hollow(b, 2, 1, 2, x1 - 1, top, z1 - 1)
    b.box(2, WALK, 2, x1 - 1, WALK, z1 - 1, boards)
    b.box(2, top, 2, x1 - 1, top, z1 - 1, flags)
    # Splayed footing.
    for x, z in square(0, 0, w - 1, d - 1):
        b.set(x, 0, z, "cobblestone")
        b.set(x, 1, z, ashlar)
        side = "south" if z == 0 else "north" if z == d - 1 else "east" if x == 0 else "west"
        b.stair(x, 2, z, "stone_brick_stairs", side)
    corbels(b, 0, 0, w - 1, d - 1, top)
    merlons(b, square(0, 0, w - 1, d - 1), top + 1)
    mx, mz = w // 2, d // 2
    for y in (4, WALK + 3):
        for x, z in ((mx, z1), (mx, 1), (1, mz), (x1, mz)):
            if y < top - 1:
                arrow_slit(b, x, y, z)
    for x, z in openings:
        b.box(x, WALK + 1, z, x, WALK + 2, z, AIR)
        b.set(x, WALK, z, flags)
        b.set(x, WALK + 3, z, "chiseled_stone_bricks")
    ladder(b, 2, 1, 2, top, "south")
    b.set(x1 - 1, 1, z1 - 1, "barrel", facing="up")
    b.set(x1 - 1, 1, z1 - 2, "barrel", facing="up")
    b.set(x1 - 1, 2, z1 - 1, "barrel", facing="west")
    b.set(mx, WALK - 1, mz, "lantern", hanging="true")
    b.set(mx, top - 1, mz, "lantern", hanging="true")
    if roof:
        for x, z in ((2, 2), (x1 - 1, 2), (2, z1 - 1), (x1 - 1, z1 - 1)):
            # The ladder comes up in the fourth corner.
            if (x, z) != (2, 2):
                b.box(x, top + 1, z, x, top + 3, z, "dark_oak_log", axis="y")
        b.hip(0, 0, w - 1, d - 1, top + 4, *roof, steep=True, cap="polished_blackstone_wall")
        # The posts carry a plate, and the plate the rafters.
        for z in (2, z1 - 1):
            b.box(2, top + 4, z, x1 - 1, top + 4, z, "dark_oak_log", axis="x")
        for x in (2, x1 - 1):
            b.box(x, top + 4, 3, x, top + 4, z1 - 2, "dark_oak_log", axis="z")


def link(b, w=9, d=9, sides=("west", "north")):
    """Clears the splayed footing's upper layers where a wall-walk meets a tower."""
    mx, mz = w // 2, d // 2
    for side in sides:
        for s in (-1, 0, 1):
            x, z = {"west": (0, mz + s), "east": (w - 1, mz + s), "north": (mx + s, 0), "south": (mx + s, d - 1)}[side]
            b.set(x, WALK, z, flags)


@building("castle/corner_tower", "tower", 9, 9)
def castle_corner_tower(b):
    tower(b, 13, SLATE, openings=((1, 4), (4, 1)))
    link(b)


@building("town/corner_tower", "tower", 9, 9)
def town_corner_tower(b):
    tower(b, 12, TILE, openings=((1, 4), (4, 1)))
    link(b)


@building("town/mural_tower", "tower", 10, 9)
def mural_tower(b):
    tower(b, 11, None, w=10, openings=((1, 4), (8, 4)))
    link(b, 10, 9, ("west", "east"))
    flagpole(b, 5, 12, 4)


def turrets(b, top, roof):
    """Pointed turrets either side of the gate and battlements between them."""
    for x0, x1 in ((0, 4), (10, 14)):
        b.ring(x0, top, 6, x1, top + 3, 10, ashlar)
        b.box(x0 + 1, top + 1, 7, x1 - 1, top + 3, 9, AIR)
        b.box(x0 + 1, top, 7, x1 - 1, top, 9, boards)
        for y in range(WALK + 1, top):
            for x in range(x0, x1 + 1):
                b.set(x, y, 10, ashlar)
        arrow_slit(b, x0 + 2, top + 1, 10)
        arrow_slit(b, x0 + 2, WALK + 2, 10)
        b.box(x0 + 2, top + 1, 6, x0 + 2, top + 2, 6, AIR)
        b.hip(x0, 6, x1, 10, top + 4, *roof, steep=True, cap="polished_blackstone_wall")
    b.box(5, top, 9, 9, top, 10, ashlar)
    corb = [(x, 10) for x in range(5, 10)]
    merlons(b, corb, top + 1)
    merlons(b, [(x, 1) for x in range(1, 14)], top + 1)
    for x in (1, 13):
        for z in range(2, 6):
            b.set(x, top + 1, z, ashlar)


def gatehouse(b, half, roof, top, colour, crown=None):
    """Twin towers around a vaulted passage with a raised portcullis. ``half`` is half the passage width.

    ``crown(b, top, roof)`` builds something else on the guard chambers than the two turrets.
    """
    c = 7
    left, right = c - half - 1, c + half + 1
    b.box(0, 0, 0, 14, WALK, 10, ashlar)
    b.box(1, 1, 1, 13, WALK - 1, 9, "cobblestone")
    # Passage.
    b.box(c - half, 1, 0, c + half, 5, 10, AIR)
    for z in range(11):
        for x in range(c - half, c + half + 1):
            b.cells.pop((x, 0, z), None)
        b.stair(c - half, 5, z, "stone_brick_stairs", "west", "top")
        b.stair(c + half, 5, z, "stone_brick_stairs", "east", "top")
        b.box(left, 1, z, left, 5, z, ashlar)
        b.box(right, 1, z, right, 5, z, ashlar)
    for x in range(c - half, c + half + 1):
        b.set(x, 5, 8, "iron_bars")
        b.set(x, 5, 9, AIR if abs(x - c) < half else "stone_bricks")
    b.set(c, 5, 5, "lantern", hanging="true")
    # Guard chambers over the arch, reached from the wall-walk on both sides.
    b.box(0, WALK, 0, 14, WALK, 10, flags)
    b.ring(1, WALK + 1, 1, 13, top, 9, ashlar)
    hollow(b, 2, WALK + 1, 2, 12, top - 1, 8)
    b.box(2, top, 2, 12, top, 8, boards)
    for x in (1, 13):
        b.box(x, WALK + 1, 5, x, WALK + 2, 5, AIR)
        b.set(x, WALK + 3, 5, "chiseled_stone_bricks")
    for x in range(15):
        b.set(x, WALK + 1, 10, ashlar)
        b.set(x, WALK + 1, 0, "stone_brick_wall")
    for z in (1, 2, 8, 9):
        for x in (0, 14):
            b.set(x, WALK + 1, z, ashlar)
    for x in (4, 7, 10):
        arrow_slit(b, x, WALK + 2, 9)
        b.set(x, WALK + 2, 1, "glass_pane")
        b.set(x, WALK + 3, 1, "glass_pane")
    b.box(c - 1, WALK - 1, 10, c + 1, WALK - 1, 10, colour + "_wool")
    b.set(c, WALK - 1, 10, "chiseled_stone_bricks")
    # Winch, benches and a brazier inside.
    b.set(c, WALK + 1, 7, "grindstone", face="floor", facing="east")
    b.set(c - 1, WALK + 1, 7, "iron_chain", axis="y")
    b.set(c + 1, WALK + 1, 7, "iron_chain", axis="y")
    b.set(2, WALK + 1, 2, "barrel", facing="up")
    b.set(12, WALK + 1, 2, "barrel", facing="up")
    b.set(4, WALK + 1, 2, "fletching_table")
    b.set(c, top - 1, 4, "lantern", hanging="true")
    if crown:
        crown(b, top, roof)
    else:
        turrets(b, top, roof)
    ladder(b, 12, WALK + 1, 7, top, "west")
    # Stair from the courtyard to the walk, inside the left tower base.
    sx = 1
    for i in range(WALK):
        z = 1 + i
        b.box(sx, i + 1, z, sx, min(WALK, i + 3), z, AIR)
        b.stair(sx, i + 1 if i + 1 < WALK else WALK, z, "stone_brick_stairs", "south")
        if i + 2 <= WALK:
            b.box(sx, i + 2, z, sx, WALK, z, AIR)
    b.box(sx, 1, 0, sx, 3, 0, AIR)
    b.box(sx, WALK, 3, sx, WALK, 6, AIR)
    b.stair(sx, WALK, 7, "stone_brick_stairs", "south")
    for z in range(1, 8):
        b.box(sx, WALK + 1, z, sx, WALK + 3, z, AIR)
    b.box(2, WALK + 1, 1, 2, top - 1, 9, ashlar)
    b.box(2, WALK + 1, 7, 2, WALK + 2, 7, AIR)
    b.box(0, WALK + 1, 1, 0, WALK + 1, 4, ashlar)


@building("castle/gatehouse", "gate", 15, 11)
def castle_gatehouse(b):
    gatehouse(b, 2, SLATE, 13, "blue")


@building("town/gatehouse", "gate", 15, 11)
def town_gatehouse(b):
    gatehouse(b, 3, TILE, 12, "red")


# --- Castle ----------------------------------------------------------------------------------------------------------

@building("castle/keep", "keep", 19, 19)
def keep(b):
    floors = (0, 7, 13, 19)
    top = floors[-1]
    b.ring(1, 0, 1, 17, top, 17, ashlar)
    b.ring(2, 0, 2, 16, top, 16, ashlar)
    hollow(b, 3, 1, 3, 15, top, 15)
    b.box(3, 0, 3, 15, 0, 15, flags)
    for y in floors[1:3]:
        b.box(3, y, 3, 15, y, 15, boards)
        for x in (6, 12):
            b.beam(x, y - 1, 3, x, y - 1, 15, "dark_oak_log")
    b.box(3, top, 3, 15, top, 15, flags)
    # Splayed plinth and pilasters.
    for x, z in square(0, 0, 18, 18):
        b.set(x, 0, z, "cobblestone")
        b.set(x, 1, z, ashlar)
        b.stair(x, 2, z, "stone_brick_stairs", "south" if z == 0 else "north" if z == 18 else "east" if x == 0 else "west")
    for c in (6, 12):
        for y in range(1, top):
            for x, z in ((c, 0), (c, 18), (0, c), (18, c)):
                b.set(x, y, z, ashlar)
    # Corner turrets rise above the battlements under slate caps.
    for x0 in (0, 14):
        for z0 in (0, 14):
            b.ring(x0, 1, z0, x0 + 4, top + 5, z0 + 4, ashlar)
            hollow(b, x0 + 1, 1, z0 + 1, x0 + 3, top + 5, z0 + 3)
            for y in floors:
                b.box(x0 + 1, y, z0 + 1, x0 + 3, y, z0 + 3, flags if y in (0, top) else boards)
            b.hip(x0, z0, x0 + 4, z0 + 4, top + 6, *SLATE, steep=True, cap="polished_blackstone_wall")
            for y in (4, 10, 16, top + 2):
                ox = x0 if x0 == 0 else x0 + 4
                oz = z0 if z0 == 0 else z0 + 4
                b.box(ox, y, z0 + 2, ox, y + 1, z0 + 2, "iron_bars")
                b.box(x0 + 2, y, oz, x0 + 2, y + 1, oz, "iron_bars")
            # Doors from the turrets to every floor and the roof.
            ix = x0 + 4 if x0 == 0 else x0
            iz = z0 + 4 if z0 == 0 else z0
            # The hall's walls are two thick, so only the column nearest the middle opens into the room.
            inner = x0 + 3 if x0 == 0 else x0 + 1
            for y in floors:
                b.box(ix, y + 1, z0 + 2, ix, y + 2, z0 + 2, AIR) if y == top else b.box(inner, y + 1, iz, inner, y + 2, iz, AIR)
    # Battlements between the turrets.
    for c in range(5, 14):
        for x, z in ((c, 1), (c, 17), (1, c), (17, c)):
            b.set(x, top + 1, z, ashlar)
            if c % 2 == 1:
                b.set(x, top + 2, z, ashlar)
    for c in range(5, 14):
        for x, z, up in ((c, 0, "south"), (c, 18, "north"), (0, c, "east"), (18, c, "west")):
            if c not in (6, 12):
                b.stair(x, top, z, "stone_brick_stairs", up, "top")
            else:
                b.set(x, top, z, ashlar)
    # Spiral stairs in the north-east turret, ladders in the south-west one.
    ladder(b, 1, 1, 15, top, "east")
    b.box(0, 1, 15, 0, top, 15, ashlar)
    b.box(15, 1, 1, 17, top, 3, AIR)
    b.box(16, 1, 2, 16, top, 2, "stone_bricks")
    # Each storey winds once round the newel, from the landing at the door to the landing above. Treads look the way one
    # comes, so the corners need no jump.
    ring = [(15, 2, "north"), (15, 1, "north"), (16, 1, "east"), (17, 1, "east"), (17, 2, "south"), (17, 3, "south"), (16, 3, "west")]
    for lower, upper in zip(floors, floors[1:]):
        for i, (x, z, up) in enumerate(ring):
            if i < upper - lower:
                b.stair(x, lower + 1 + i, z, "stone_brick_stairs", up)
                if i:
                    b.set(x, lower + i, z, "stone_bricks")
            else:
                b.set(x, upper, z, "stone_bricks")
        b.set(15, upper, 3, "stone_bricks")
        b.set(16, lower + 5, 1, "wall_torch", facing="north")
        b.set(16, lower + 3, 3, "wall_torch", facing="south")
    b.set(15, top, 2, "stone_bricks")
    # Great double window on each face of the upper floors.
    for y, h in ((9, 3), (15, 3)):
        for c in (8, 10):
            for x, z in ((c, 1), (c, 17), (1, c), (17, c)):
                b.box(x, y, z, x, y + h - 1, z, "glass_pane")
                ix, iz = (2 if x == 1 else 16 if x == 17 else x), (2 if z == 1 else 16 if z == 17 else z)
                b.box(ix, y, iz, ix, y + h - 1, iz, AIR)
        for x, z in ((9, 1), (9, 17), (1, 9), (17, 9)):
            b.set(x, y + h, z, "chiseled_stone_bricks")
    # Entrance.
    b.box(8, 1, 16, 10, 3, 18, AIR)
    b.box(8, 0, 16, 10, 0, 18, flags)
    b.box(7, 1, 18, 7, 4, 18, "stone_bricks")
    b.box(11, 1, 18, 11, 4, 18, "stone_bricks")
    b.box(7, 4, 18, 11, 4, 18, "stone_bricks")
    b.set(9, 4, 18, "chiseled_stone_bricks")
    b.stair(8, 3, 18, "stone_brick_stairs", "west", "top")
    b.stair(10, 3, 18, "stone_brick_stairs", "east", "top")
    b.box(8, 1, 17, 8, 3, 17, "stone_bricks")
    b.box(10, 1, 17, 10, 3, 17, "stone_bricks")
    b.door(9, 1, 17, "south", "dark_oak_door")
    b.set(9, 3, 17, "stone_bricks")
    for x in (7, 11):
        b.set(x, 5, 18, "lantern", hanging="false")
    b.box(8, 5, 18, 10, 6, 18, "blue_wool")
    b.set(9, 5, 18, "yellow_wool")
    # Ground floor: stores and kitchen.
    for x, z in ((4, 5), (4, 6), (4, 7), (5, 5), (14, 5), (14, 6), (13, 5)):
        b.set(x, 1, z, "barrel", facing="up")
    b.set(4, 2, 6, "barrel", facing="east")
    b.hearth(9, 1, 3, "south", "stone_bricks")
    b.set(12, 1, 3, "smoker", facing="south")
    b.set(6, 1, 3, "water_cauldron", level="3")
    for x in (8, 9, 10):
        b.table(x, 1, 8, "dark_oak")
    # Hall of the first floor: a high seat between blue hangings.
    y = 8
    b.box(6, y - 1, 5, 12, y - 1, 13, "blue_wool")
    b.box(7, y - 1, 6, 11, y - 1, 12, boards)
    # Cross beams hide the underside of the rug from the room below.
    for z in (5, 13):
        b.beam(7, y - 2, z, 11, y - 2, z, "dark_oak_log")
    b.stair(9, y, 4, "polished_blackstone_stairs", "north")
    b.box(8, y, 3, 10, y + 3, 3, "blue_wool")
    b.box(9, y, 3, 9, y + 3, 3, "yellow_wool")
    for x in range(6, 13):
        b.table(x, y, 9, "dark_oak")
        if x % 2 == 0:
            b.chair(x, y, 10, "south", "dark_oak")
            b.chair(x, y, 8, "north", "dark_oak")
    b.hearth(3, y, 9, "east", "stone_bricks")
    # The lord's chamber above.
    y = 14
    b.bed(8, y, 5, "north", "blue")
    b.bed(9, y, 5, "north", "blue")
    b.box(5, y, 3, 6, y + 2, 3, "bookshelf")
    b.set(12, y, 4, "cartography_table")
    b.set(13, y, 4, "lectern", facing="south")
    b.set(4, y, 12, "chest", facing="east")
    b.table(13, y, 12, "dark_oak")
    b.hearth(3, y, 9, "east", "stone_bricks")
    for y in floors[1:]:
        for x, z in ((6, 6), (12, 6), (6, 12), (12, 12)):
            b.set(x, y - (2 if y != top else 1), z, "lantern", hanging="true")
    flagpole(b, 9, top + 1, 9)


@building("castle/great_hall", "hall", 21, 11)
def great_hall(b):
    b.box(1, 0, 1, 19, 0, 9, flags)
    b.ring(1, 0, 1, 19, 6, 9, ashlar)
    hollow(b, 2, 1, 2, 18, 6, 8)
    b.gable(0, 0, 20, 10, 6, "x", *SLATE, steep=True, fill=ashlar)
    for x in (4, 7, 13, 16):
        for z in (1, 9):
            b.box(x, 2, z, x, 4, z, "light_blue_stained_glass_pane" if x in (4, 16) else "yellow_stained_glass_pane")
            b.set(x, 5, z, "chiseled_stone_bricks")
    for x in (2, 5, 15, 18):
        for z, up in ((0, "south"), (10, "north")):
            b.box(x, 0, z, x, 3, z, ashlar)
            b.stair(x, 4, z, "stone_brick_stairs", up)
    b.box(9, 1, 9, 11, 3, 9, ashlar)
    b.door(10, 1, 9, "south", "dark_oak_door")
    b.set(10, 3, 9, "chiseled_stone_bricks")
    b.box(9, 1, 10, 9, 3, 10, "stone_brick_wall")
    b.box(11, 1, 10, 11, 3, 10, "stone_brick_wall")
    b.box(9, 4, 10, 11, 4, 10, "deepslate_tile_slab", type="bottom")
    for x in (1, 19):
        b.box(x, 3, 5, x, 6, 5, "light_blue_stained_glass_pane")
        b.set(x, 8, 5, "yellow_stained_glass_pane")
    # Open timber roof, long tables, a dais at the west end.
    for x in (4, 7, 10, 13, 16):
        b.beam(x, 7, 2, x, 7, 8, "dark_oak_log")
        b.box(x, 8, 5, x, 14, 5, "dark_oak_fence")
        b.hang(x, 6, 5, 1)
    b.box(2, 1, 2, 4, 1, 8, "polished_andesite")
    b.stair(5, 1, 5, "polished_andesite_stairs", "west")
    for z in (3, 4, 5, 6, 7):
        b.table(4, 2, z, "dark_oak")
        b.chair(3, 2, z, "west", "dark_oak")
    b.set(3, 2, 5, "polished_blackstone_stairs", facing="west", half="bottom")
    b.box(2, 3, 4, 2, 5, 6, "blue_wool")
    b.box(2, 3, 5, 2, 5, 5, "yellow_wool")
    for x in range(8, 17):
        for z in (4, 6):
            if x not in (10,):
                b.table(x, 1, z, "spruce")
        if x % 2 == 0:
            b.chair(x, 1, 3, "north")
            b.chair(x, 1, 7, "south")
    b.set(18, 1, 5, "campfire", lit="true", facing="west")
    b.box(18, 1, 4, 18, 3, 4, "stone_bricks")
    b.box(18, 1, 6, 18, 3, 6, "stone_bricks")
    b.set(18, 3, 5, "stone_bricks")


@building("castle/barracks", "barracks", 17, 9)
def barracks(b):
    floor(b, 1, 1, 15, 7)
    b.ring(1, 0, 1, 15, 3, 7, ashlar)
    hollow(b, 2, 1, 2, 14, 3, 6)
    b.box(2, 4, 2, 14, 4, 6, boards)
    frame(b, 1, 4, 1, 15, 7, 7, (4, 8, 12), (4,))
    b.box(1, 4, 1, 15, 4, 1, POST, axis="x")
    b.box(1, 4, 7, 15, 4, 7, POST, axis="x")
    hollow(b, 2, 5, 2, 14, 7, 6)
    b.gable(0, 0, 16, 8, 7, "x", *OAK, fill=boards)
    b.door(8, 1, 7, "south", "dark_oak_door")
    porch(b, 8, 7, roof="dark_oak_slab")
    for x in (3, 6, 10, 13):
        b.set(x, 2, 7, "iron_bars")
        b.set(x, 2, 1, "iron_bars")
        b.window(x, 5, 7, "south", shutters="dark_oak_trapdoor")
        b.window(x, 5, 1, "north", shutters="dark_oak_trapdoor")
    for i, x in enumerate(range(3, 15, 2)):
        b.bed(x, 5, 3, "north", "blue")
        if x not in (3,):
            b.bed(x, 5, 5, "south", "blue")
    ladder(b, 2, 1, 6, 4, "north")
    for x in (4, 5, 6):
        b.table(x, 1, 4)
        b.chair(x, 1, 5, "south")
        b.chair(x, 1, 3, "north")
    b.hearth(12, 1, 2, "south", "stone_bricks")
    b.set(14, 1, 2, "smithing_table")
    b.set(14, 1, 3, "grindstone", face="floor", facing="west")
    b.box(14, 1, 5, 14, 2, 6, "barrel", facing="west")
    b.set(10, 1, 2, "fletching_table")
    for x in (5, 11):
        b.set(x, 3, 4, "lantern", hanging="true")
        b.beam(x, 8, 2, x, 8, 6, POST)
        b.set(x, 7, 4, "lantern", hanging="true")
    b.chimney(12, 5, 2, 11, ashlar)


@building("castle/stable", "stable", 13, 8)
def stable(b):
    b.box(1, 0, 1, 11, 0, 7, lambda x, y, z: "coarse_dirt" if speckle(x, y, z) < 60 else "packed_mud")
    b.box(1, 1, 1, 11, 3, 1, boards)
    for x in (1, 11):
        b.box(x, 1, 1, x, 3, 6, boards)
    hollow(b, 2, 1, 2, 10, 3, 6)
    for x in (1, 4, 6, 8, 11):
        b.beam(x, 1, 6, x, 3, 6, "spruce_log")
        b.beam(x, 1, 1, x, 3, 1, "spruce_log")
    b.box(1, 4, 6, 11, 4, 6, "spruce_log", axis="x")
    b.box(1, 4, 1, 11, 4, 1, "spruce_log", axis="x")
    b.gable(0, 0, 12, 7, 4, "x", *SHINGLE, fill=boards)
    for x in (4, 6, 8):
        b.box(x, 1, 2, x, 1, 5, "spruce_fence")
    for x0 in (2, 9):
        b.set(x0, 1, 6, "spruce_fence_gate", facing="south", open="false")
        b.set(x0 + 1, 1, 6, "spruce_fence")
    b.set(5, 1, 6, "spruce_fence_gate", facing="south", open="false")
    b.set(7, 1, 6, "spruce_fence_gate", facing="south", open="false")
    for x in (2, 5, 7, 10):
        b.set(x, 1, 2, "hay_block", axis="x")
    b.set(3, 1, 2, "water_cauldron", level="3")
    b.set(9, 1, 2, "water_cauldron", level="2")
    for x in (3, 9):
        b.set(x, 3, 5, "lantern", hanging="true")
        b.set(x, 4, 5, "spruce_log", axis="x")


@building("castle/forge", "smithy", 9, 7)
def castle_forge(b):
    b.box(1, 0, 1, 7, 0, 6, flags)
    b.box(1, 1, 1, 7, 3, 1, ashlar)
    b.box(1, 1, 1, 1, 3, 4, ashlar)
    hollow(b, 2, 1, 2, 7, 3, 5)
    for x in (1, 7):
        b.beam(x, 1, 5, x, 3, 5, "dark_oak_log")
    b.box(1, 4, 5, 7, 4, 5, "dark_oak_log", axis="x")
    b.box(1, 4, 1, 7, 4, 1, "dark_oak_log", axis="x")
    b.gable(0, 0, 8, 6, 4, "x", *SLATE, fill=boards)
    b.box(4, 1, 1, 5, 8, 2, ashlar)
    b.set(4, 1, 2, "blast_furnace", facing="south", lit="true")
    b.set(5, 1, 2, "campfire", facing="south", lit="true")
    b.set(5, 2, 2, AIR)
    b.set(4, 9, 1, "campfire", lit="true", facing="south")
    b.set(5, 9, 1, "stone_brick_slab", type="bottom")
    b.set(4, 9, 2, "stone_brick_slab", type="bottom")
    b.set(5, 9, 2, "stone_brick_slab", type="bottom")
    b.set(3, 1, 4, "anvil", facing="east")
    b.set(6, 1, 4, "water_cauldron", level="3")
    b.set(2, 1, 2, "smithing_table")
    b.set(2, 1, 3, "barrel", facing="up")
    b.set(7, 1, 2, "grindstone", face="floor", facing="west")
    b.beam(4, 4, 2, 4, 4, 4, "dark_oak_log")
    b.set(4, 3, 4, "lantern", hanging="true")


# --- Town ------------------------------------------------------------------------------------------------------------

def dormer(b, x, y, z, roof):
    """A small gabled window in a steep roof that falls towards the street. ``y`` is the course the roof has at ``z``."""
    stairs, block, slab = roof
    for yy in (y - 1, y, y + 1):
        b.box(x - 1, yy, z, x + 1, yy, z, plaster)
    b.set(x, y, z, "glass_pane")
    for zz in (z, z - 1):
        b.stair(x - 1, y + 2, zz, stairs, "east")
        b.set(x, y + 2, zz, block)
        b.stair(x + 1, y + 2, zz, stairs, "west")
        b.set(x, y + 3, zz, slab, type="bottom")
    b.box(x - 1, y + 1, z - 1, x + 1, y + 1, z - 1, block)


def townhouse(b, x1, z1, storeys, roof, bays, colour, door_x, shop, broad=False, dormers=(), arcade=False):
    """A jettied house. Upper floors reach one block further out than the shop below.

    Its gable looks at the street, or at the neighbours when it is ``broad``. With an ``arcade`` the shop stands back and
    the street runs on under the house, between posts.
    """
    front = z1 - (3 if arcade else 1)
    b.box(0, 0, 0, x1, 0, front, flags if shop else boards)
    b.ring(0, 0, 0, x1, 3, front, fieldstone if shop else ashlar)
    hollow(b, 1, 1, 1, x1 - 1, 3, front - 1)
    if arcade:
        b.box(0, 0, front + 1, x1, 0, z1, flags)
        for x in (0, x1, *(x for x in bays if abs(x - door_x) > 1)):
            b.box(x, 1, z1, x, 3, z1, ashlar)
    y = 4
    for s in range(storeys):
        b.box(0, y, 0, x1, y, z1, boards)
        for z in (0, z1):
            b.box(0, y, z, x1, y, z, "dark_oak_log", axis="x")
        for x in (0, x1):
            b.box(x, y, 0, x, y, z1, "dark_oak_log", axis="z")
        frame(b, 0, y + 1, 0, x1, y + 3, z1, bays, (z1 // 2,), rail=False)
        hollow(b, 1, y + 1, 1, x1 - 1, y + 3, z1 - 1)
        y += 4
    b.box(0, y, 0, x1, y, z1, boards)
    for z in (0, z1):
        b.box(0, y, z, x1, y, z, "dark_oak_log", axis="x")
    for x in (0, x1):
        b.box(x, y, 0, x, y, z1, "dark_oak_log", axis="z")
    # The gable wall closes flush with the street, so it is drawn over the roof's edge, all but the tiles seen from the side.
    b.gable(0, 0, x1, z1, y + 1, "x" if broad else "z", *roof, steep=True, fill=plaster, inset=0)
    c1 = z1 if broad else x1
    half = (c1 + 1) // 2
    for a in (0, x1 if broad else z1):
        for i in range(1, half + 1):
            for c in range(i, c1 - i + 1):
                x, z = (a, c) if broad else (c, a)
                b.set(x, y + 2 * i - 1, z, plaster)
                if i < c < c1 - i:
                    b.set(x, y + 2 * i, z, plaster)
        x, z = (a, c1 // 2) if broad else (c1 // 2, a)
        b.beam(x, y + 1, z, x, y + 2 * half - 1, z, POST)
    for s in range(storeys):
        yy = 6 + 4 * s
        for x in range(1, x1):
            if x not in bays and (x - 1) % 3 == 1 or x1 == 6 and x in (2, 4):
                b.set(x, yy, z1, "glass_pane")
                b.set(x, yy + 1, z1, "glass_pane")
                b.set(x, yy, 0, "glass_pane")
        for x in (0, x1):
            b.set(x, yy, z1 // 2 - 2, "glass_pane")
    if broad:
        for x in dormers:
            dormer(b, x, y + 3, z1 - 1, roof)
    else:
        for x in {x1 // 2 - 1, x1 // 2 + 1}:
            b.set(x, y + 2, z1, "glass_pane")
    # Brackets under the jetty, the door, and a shop window with an awning.
    if not arcade:
        for x in (0, x1, *bays):
            b.stair(x, 3, z1, "dark_oak_stairs", "north", "top")
    b.door(door_x, 1, front, "south", "dark_oak_door")
    b.set(door_x, 3, front, "dark_oak_log", axis="x")
    if shop:
        xs = [x for x in range(1, x1) if abs(x - door_x) > 1 and x not in bays]
        for x in xs:
            b.set(x, 2, front, "glass_pane")
            b.set(x, 1, front, "barrel", facing="south")
            b.set(x, 3, front + 1, colour + "_wool_slab", type="top")
    else:
        for x in range(1, x1):
            if abs(x - door_x) > 1:
                b.set(x, 2, front, "glass_pane")
    # Inside: hearth and stair below, beds above.
    b.box(0, 1, 2, 0, y + 1, 3, ashlar)
    b.set(1, 1, 2, "smoker", facing="east", lit="true")
    ladder(b, x1 - 1, 1, 1, 4 * storeys, "west")
    b.box(x1, 1, 1, x1, 4 * storeys, 1, ashlar)
    b.table(2, 1, 5)
    b.chair(1, 1, 5, "west")
    b.set(x1 - 1, 1, 4, "barrel", facing="up")
    b.set(x1 - 1, 1, 5, "crafting_table")
    b.set(x1 // 2, 3, 4, "lantern", hanging="true")
    for s in range(storeys):
        yy = 5 + 4 * s
        b.bed(1, yy, 5, "north", colour)
        b.set(1, yy, 7, "chest", facing="east")
        b.set(x1 - 1, yy, 6, "bookshelf" if s else "loom", **({} if s else {"facing": "west"}))
        b.set(x1 // 2, yy + 2, 4, "lantern", hanging="true")
    b.set(x1 // 2, 3, front + 1 if arcade and not shop else z1, "lantern", hanging="true")


@building("town/house_a", "housing", 7, 11)
def house_a(b):
    townhouse(b, 6, 10, 1, SLATE, (3,), "red", 3, False)
    b.box(0, 9, 3, 0, 13, 3, "bricks")
    b.set(0, 14, 3, "campfire", lit="true", facing="south")


@building("town/house_b", "housing", 9, 11, door=2)
def house_b(b):
    townhouse(b, 8, 10, 2, TILE, (4,), "green", 2, True)
    b.box(0, 13, 3, 0, 18, 3, "bricks")
    b.set(0, 19, 3, "campfire", lit="true", facing="south")


@building("town/house_c", "housing", 9, 12)
def house_c(b):
    townhouse(b, 8, 11, 1, OAK, (2, 6), "yellow", 4, True)
    b.box(8, 9, 7, 8, 14, 7, "bricks")
    b.set(8, 15, 7, "campfire", lit="true", facing="south")


@building("town/smithy", "smithy", 11, 12, door=3)
def town_smithy(b):
    b.box(1, 0, 1, 9, 0, 10, flags)
    b.ring(1, 1, 1, 9, 4, 6, ashlar)
    hollow(b, 2, 1, 2, 8, 4, 5)
    hollow(b, 1, 1, 7, 9, 4, 10)
    for x in (1, 5, 9):
        b.beam(x, 1, 10, x, 4, 10, "dark_oak_log")
    b.box(1, 5, 1, 9, 5, 10, boards)
    for z in (1, 10):
        b.box(1, 5, z, 9, 5, z, "dark_oak_log", axis="x")
    frame(b, 1, 6, 1, 9, 8, 10, (3, 7), (5,), rail=False)
    hollow(b, 2, 6, 2, 8, 8, 9)
    b.gable(0, 0, 10, 11, 8, "x", *SLATE, fill=plaster)
    for x in (2, 5, 8):
        b.window(x, 7, 10, "south", shutters="dark_oak_trapdoor")
        b.window(x, 7, 1, "north", shutters="dark_oak_trapdoor")
    b.door(3, 1, 6, "south", "dark_oak_door")
    b.box(7, 1, 4, 8, 15, 5, ashlar)
    b.box(6, 1, 6, 8, 1, 6, "blast_furnace", facing="south", lit="true")
    b.box(6, 2, 6, 8, 2, 6, "iron_bars")
    b.set(7, 16, 4, "campfire", lit="true", facing="south")
    for x, z in ((8, 4), (7, 5), (8, 5)):
        b.set(x, 16, z, "stone_brick_slab", type="bottom")
    b.set(6, 1, 8, "anvil", facing="east")
    b.set(4, 1, 8, "anvil", facing="north")
    b.set(8, 1, 8, "water_cauldron", level="3")
    b.set(2, 1, 7, "smithing_table")
    b.set(2, 1, 9, "grindstone", face="floor", facing="south")
    b.set(8, 1, 9, "barrel", facing="up")
    for x in (3, 7):
        b.set(x, 4, 8, "lantern", hanging="true")
    ladder(b, 2, 1, 2, 5, "east")
    b.bed(4, 6, 3, "north", "gray")
    b.set(3, 6, 8, "chest", facing="north")
    b.set(5, 8, 5, "lantern", hanging="true")
    b.beam(5, 9, 2, 5, 9, 9, POST)


@building("town/inn", "inn", 15, 12)
def inn(b):
    b.box(1, 0, 1, 13, 0, 10, boards)
    b.ring(1, 0, 1, 13, 4, 10, fieldstone)
    hollow(b, 2, 1, 2, 12, 4, 9)
    b.box(1, 5, 1, 13, 5, 10, boards)
    for z in (1, 10):
        b.box(1, 5, z, 13, 5, z, "dark_oak_log", axis="x")
    for x in (1, 13):
        b.box(x, 5, 1, x, 5, 10, "dark_oak_log", axis="z")
    frame(b, 1, 6, 1, 13, 8, 10, (4, 7, 10), (5,), rail=False)
    hollow(b, 2, 6, 2, 12, 8, 9)
    b.gable(0, 0, 14, 11, 8, "x", *TILE, steep=True, fill=plaster)
    b.door(7, 1, 10, "south", "dark_oak_door")
    porch(b, 7, 10, roof="brick_slab")
    for x in (3, 5, 9, 11):
        b.window(x, 2, 10, "south", 2, "dark_oak_trapdoor")
        b.window(x, 7, 10, "south", 1, "dark_oak_trapdoor", box=("poppy", "cornflower", "dandelion", "allium")[x % 4])
        b.window(x, 2, 1, "north", 1, "dark_oak_trapdoor")
        b.window(x, 7, 1, "north", 1, "dark_oak_trapdoor")
    for z in (3, 7):
        b.window(1, 7, z, "west", 1, "dark_oak_trapdoor")
        b.window(13, 7, z, "east", 1, "dark_oak_trapdoor")
    # Sign bracket.
    b.set(12, 4, 11, "dark_oak_fence")
    b.set(12, 3, 11, "lantern", hanging="true")
    # Taproom.
    b.box(9, 1, 4, 9, 1, 6, "dark_oak_planks")
    b.box(9, 1, 3, 11, 1, 3, "dark_oak_planks")
    b.set(12, 1, 3, "dark_oak_planks")
    b.box(12, 1, 2, 12, 2, 2, "barrel", facing="west")
    b.box(11, 1, 2, 10, 1, 2, "barrel", facing="up")
    b.box(12, 1, 5, 12, 2, 6, "barrel", facing="west")
    b.box(9, 1, 6, 12, 1, 6, "dark_oak_planks")
    b.set(11, 1, 6, "dark_oak_fence_gate", facing="south", open="true")
    b.set(10, 2, 3, "decorated_pot", facing="north")
    b.hearth(4, 1, 2, "south", "bricks")
    b.box(4, 3, 1, 4, 18, 1, "bricks")
    b.set(4, 19, 1, "campfire", lit="true", facing="south")
    for x, z in ((3, 5), (6, 5), (3, 8), (10, 8)):
        b.table(x, 1, z, "dark_oak")
        b.chair(x - 1, 1, z, "west")
        b.chair(x + 1, 1, z, "east")
    for x in (4, 10):
        b.set(x, 4, 6, "lantern", hanging="true")
        b.set(x, 8, 5, "lantern", hanging="true")
        b.box(x, 9, 2, x, 9, 9, POST, axis="z")
    # Guest rooms along the north side, a gallery along the south.
    b.box(2, 6, 6, 12, 8, 6, boards)
    for x in (4, 8):
        b.box(x, 6, 2, x, 8, 5, boards)
    for x in (3, 6, 10):
        b.door(x, 6, 6, "south")
        b.bed(x - 1 if x == 3 else x, 6, 3, "north", ("red", "green", "blue")[x % 3])
        b.set(x + (0 if x == 3 else 1), 6, 2, "chest", facing="south")
    b.set(4, 8, 5, boards)
    # A stair along the street front, from the taproom to the gallery.
    b.flight(11, 1, 9, "west", 5, "dark_oak_stairs")
    for x in range(8, 12):
        b.set(x, 6, 8, "dark_oak_fence")
    b.set(11, 6, 9, "dark_oak_fence")


@building("town/guild_hall", "guild", 17, 13)
def guild_hall(b):
    # An open arcade below, where the corn market is held, and the council chamber above.
    b.box(1, 0, 1, 15, 0, 11, flags)
    hollow(b, 1, 1, 1, 15, 4, 11)
    for x in (1, 4, 7, 9, 12, 15):
        for z in (1, 11):
            b.box(x, 1, z, x, 4, z, "stone_bricks")
            b.set(x, 1, z, "chiseled_stone_bricks")
    for z in (4, 8):
        for x in (1, 15):
            b.box(x, 1, z, x, 4, z, "stone_bricks")
    for z in (1, 11):
        for x0, x1 in ((1, 4), (4, 7), (7, 9), (9, 12), (12, 15)):
            if x1 - x0 == 3:
                b.stair(x0 + 1, 4, z, "stone_brick_stairs", "west", "top")
                b.stair(x1 - 1, 4, z, "stone_brick_stairs", "east", "top")
    for x in (1, 15):
        for z0 in (1, 4, 8):
            z1 = {1: 4, 4: 8, 8: 11}[z0]
            b.stair(x, 4, z0 + 1, "stone_brick_stairs", "north", "top")
            b.stair(x, 4, z1 - 1, "stone_brick_stairs", "south", "top")
    for x in (5, 11):
        b.box(x, 1, 6, x, 4, 6, "stone_bricks")
    b.box(0, 5, 0, 16, 5, 12, boards)
    for z in (0, 12):
        b.box(0, 5, z, 16, 5, z, "dark_oak_log", axis="x")
    for x in (0, 16):
        b.box(x, 5, 0, x, 5, 12, "dark_oak_log", axis="z")
    for x in range(1, 16):
        for z, up in ((0, "south"), (12, "north")):
            if x in (1, 4, 7, 9, 12, 15):
                b.stair(x, 4, z, "dark_oak_stairs", up, "top")
    frame(b, 0, 6, 0, 16, 10, 12, (3, 6, 10, 13), (4, 8), rail=False)
    hollow(b, 1, 6, 1, 15, 10, 11)
    b.box(0, 10, 0, 16, 10, 0, "dark_oak_log", axis="x")
    b.box(0, 10, 12, 16, 10, 12, "dark_oak_log", axis="x")
    for x in (1, 2, 4, 5, 7, 8, 9, 11, 12, 14, 15):
        for z in (0, 12):
            b.box(x, 7, z, x, 8, z, "glass_pane")
    for x in (0, 16):
        for z in (2, 6, 10):
            b.box(x, 7, z, x, 8, z, "glass_pane")
    b.gable(0, 0, 16, 12, 11, "x", *SLATE, steep=True, fill=plaster, inset=0)
    for x in (0, 16):
        for i in range(1, 7):
            for z in range(i, 13 - i):
                b.set(x, 10 + 2 * i - 1, z, plaster)
                if i < z < 12 - i:
                    b.set(x, 10 + 2 * i, z, plaster)
        b.beam(x, 11, 6, x, 21, 6, POST)
        for z in (4, 8):
            b.box(x, 13, z, x, 14, z, "glass_pane")
    # Bell turret astride the ridge.
    top = 11 + 2 * 6
    b.box(7, top - 2, 5, 9, top, 7, "dark_oak_planks")
    for x in (7, 9):
        for z in (5, 7):
            b.beam(x, top + 1, z, x, top + 3, z, "dark_oak_log")
    b.box(7, top + 4, 5, 9, top + 4, 7, "dark_oak_planks")
    b.set(8, top + 3, 6, "bell", attachment="ceiling", facing="north")
    b.hip(6, 4, 10, 8, top + 5, *SLATE, steep=True, cap="polished_blackstone_wall")
    # Market below.
    for x, z in ((3, 3), (3, 4), (13, 3), (13, 9), (3, 9)):
        b.set(x, 1, z, "barrel", facing="up")
    b.set(13, 1, 4, "hay_block", axis="x")
    b.set(4, 1, 9, "composter", level="7")
    for x in (3, 8, 13):
        b.set(x, 4, 6, "lantern", hanging="true")
    # Council chamber.
    b.box(4, 5, 4, 12, 5, 8, "red_wool")
    # Panelling, so that the market below does not look at the underside of the rug.
    for x in range(4, 13):
        for z in range(4, 9):
            if b.at(x, 4, z) in (None, AIR):
                b.set(x, 4, z, "dark_oak_slab", type="top")
    # The stair comes up behind a railing at the west end, clear of the table.
    b.flight(2, 1, 9, "north", 5, "dark_oak_stairs")
    b.box(3, 6, 5, 3, 6, 9, "dark_oak_fence")
    b.set(2, 6, 9, "dark_oak_fence")
    b.box(1, 6, 5, 1, 6, 9, "barrel", facing="up")
    for x in range(5, 12):
        b.table(x, 6, 6, "dark_oak")
        if x != 11:
            b.chair(x, 6, 5, "north", "dark_oak")
        b.chair(x, 6, 7, "south", "dark_oak")
    b.chair(4, 6, 6, "west", "dark_oak")
    b.hearth(8, 6, 1, "south", "bricks")
    b.box(2, 6, 1, 4, 8, 1, "bookshelf")
    b.set(13, 6, 1, "cartography_table")
    b.set(14, 6, 1, "lectern", facing="south")
    for x in (4, 8, 12):
        b.beam(x, 11, 1, x, 11, 11, "dark_oak_log")
        b.hang(x, 10, 6, 1)
    b.box(7, 9, 12, 9, 9, 12, "red_wool")


@building("town/church", "church", 13, 22)
def church(b):
    # Aisled nave, buttresses, a rose window and a west tower with a spire.
    b.box(1, 0, 1, 11, 0, 16, flags)
    b.ring(1, 0, 1, 11, 8, 16, ashlar)
    hollow(b, 2, 1, 2, 10, 8, 15)
    b.gable(0, 0, 12, 16, 8, "z", *SLATE, steep=True, fill=ashlar)
    glass = ("blue", "red", "yellow", "light_blue")
    for i, z in enumerate((3, 6, 9, 12)):
        for x in (1, 11):
            b.box(x, 3, z, x, 6, z, glass[i] + "_stained_glass_pane")
            b.set(x, 7, z, "chiseled_stone_bricks")
    for z in (1, 4, 7, 10, 13):
        for x, up in ((0, "east"), (12, "west")):
            b.box(x, 0, z, x, 5, z, ashlar)
            b.stair(x, 6, z, "stone_brick_stairs", up)
    for x, y in ((5, 3), (6, 3), (7, 3), (5, 4), (6, 4), (7, 4), (5, 5), (6, 5), (7, 5), (5, 6), (6, 6), (7, 6), (6, 7)):
        b.set(x, y, 1, glass[(x + y) % 4] + "_stained_glass_pane")
    # Tower.
    top = 19
    b.box(3, 0, 15, 9, 0, 20, flags)
    b.ring(3, 0, 14, 9, top, 20, ashlar)
    hollow(b, 4, 1, 15, 8, top - 1, 19)
    hollow(b, 4, 1, 14, 8, 6, 14)
    b.box(4, 13, 15, 8, 13, 19, boards)
    b.box(4, top, 15, 8, top, 19, flags)
    for x in (3, 9):
        b.box(x, 0, 21, x, 9, 21, ashlar)
        b.stair(x, 10, 21, "stone_brick_stairs", "north")
    for z in (15, 20):
        for x, up in ((2, "east"), (10, "west")):
            if z == 20:
                b.box(x, 0, z, x, 9, z, ashlar)
                b.stair(x, 10, z, "stone_brick_stairs", up)
    b.box(5, 1, 20, 7, 4, 20, "stone_bricks")
    b.door(6, 1, 20, "south", "dark_oak_door")
    b.box(5, 1, 21, 5, 3, 21, "polished_andesite")
    b.box(7, 1, 21, 7, 3, 21, "polished_andesite")
    b.stair(5, 4, 21, "polished_andesite_stairs", "east")
    b.stair(7, 4, 21, "polished_andesite_stairs", "west")
    b.set(6, 4, 21, "polished_andesite_slab", type="top")
    for x, y in ((6, 7), (5, 8), (6, 8), (7, 8), (4, 8), (8, 8), (6, 9), (5, 9), (7, 9), (5, 7), (7, 7), (6, 10), (6, 6)):
        b.set(x, y, 20, glass[(x * 2 + y) % 4] + "_stained_glass_pane")
    for x, z in ((5, 20), (7, 20), (5, 14), (7, 14), (3, 16), (3, 18), (9, 16), (9, 18)):
        b.box(x, 15, z, x, 17, z, AIR)
        b.set(x, 15, z, "stone_brick_wall")
    b.set(6, 18, 17, "bell", attachment="ceiling", facing="north")
    b.ring(3, top + 1, 14, 9, top + 1, 20, "stone_bricks")
    for x in (3, 9):
        for z in (14, 20):
            b.box(x, top + 2, z, x, top + 4, z, "stone_brick_wall")
    y = top + 2
    for i in range(1, 3):
        # A broach spire: each ring climbs four courses before it steps in.
        for x, z in square(3 + i, 14 + i, 9 - i, 20 - i):
            b.box(x, y - (i == 1), z, x, y + 3, z, "deepslate_tiles")
            b.stair(x, y + 4, z, "deepslate_tile_stairs", "south" if z == 14 + i else "north" if z == 20 - i else "east" if x == 3 + i else "west")
        y += 4
    b.box(6, y, 17, 6, y + 4, 17, "deepslate_tiles")
    b.box(6, y + 5, 17, 6, y + 7, 17, "deepslate_tile_wall")
    b.set(6, y + 8, 17, "lightning_rod", facing="up")
    # Pillars, pews, altar.
    for z in (4, 7, 10, 13):
        for x in (3, 9):
            b.box(x, 1, z, x, 7, z, "polished_andesite")
            b.set(x, 8, z, "chiseled_stone_bricks")
        b.beam(2, 9, z, 10, 9, z, "dark_oak_log")
        b.hang(6, 8, z, 2)
    for z in (6, 8, 9, 11, 12):
        for x in (4, 5, 7, 8):
            b.chair(x, 1, z, "south", "dark_oak")
    b.box(3, 1, 2, 9, 1, 3, "polished_andesite")
    b.box(5, 2, 2, 7, 2, 2, "quartz_block")
    for x in (4, 8):
        b.set(x, 2, 2, "yellow_candle", candles="4", lit="true")
    b.stair(6, 1, 4, "polished_andesite_stairs", "north")
    b.set(4, 1, 4, "lectern", facing="south")
    b.box(6, 0, 5, 6, 0, 19, "red_wool")


# Places that mean something only a person can know.
EXTRA = {
    "village/chapel": [("altar", 5, 1, 3, "south"), ("relic", 5, 2, 2, "south")],
    "village/stall_a": [("counter", 2, 1, 1, "south")],
    "village/stall_b": [("counter", 2, 1, 1, "south")],
    "town/church": [("altar", 6, 1, 5, "south"), ("relic", 6, 3, 2, "south")],
    "town/inn": [("counter", 10, 1, 4, "west")],
    "town/guild_hall": [("sage", 13, 6, 2, "south"), ("clerk", 8, 1, 6, "south")],
    "castle/great_hall": [("throne", 3, 2, 5, "east")],
    "castle/barracks": [("captain", 8, 1, 4, "south")],
}


def main():
    shutil.rmtree(TEMPLATES / "ostrane", ignore_errors=True)
    index = {}
    for name, (function, make, width, depth, door) in BUILDINGS.items():
        b = make()
        b.save(TEMPLATES / "ostrane" / f"{name}.nbt")
        index[name] = {"function": function, "size": [width, b.height(), depth], "sink": SINKS.get(name, 1), "door": door,
                       "anchors": [] if function in ("yard", "green", "street", "passage") else anchors(b, door, EXTRA.get(name, ()))}
    RESOURCES.mkdir(parents=True, exist_ok=True)
    lines = [json.dumps(n) + ": " + json.dumps(v, separators=(",", ": ")) for n, v in index.items()]
    (RESOURCES / "ostrane.json").write_text("{\n " + ",\n ".join(lines) + "\n}\n")


if __name__ == "__main__":
    import ostrane  # The module the designs register with, not this script's own copy of it.
    import ostrane_town  # noqa: F401
    import ostrane_walls  # noqa: F401
    import ostrane_castles  # noqa: F401
    import ostrane_under  # noqa: F401
    ostrane.main()
