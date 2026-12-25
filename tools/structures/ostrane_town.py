"""More of the Ostrane: other houses, other landmarks, other walls, and what fills squares and back yards.

No two towns should look alike, so the planner picks from here, and most designs are also written in mirror image.
"""
from kit import AIR, Build
from ostrane import (BUILDINGS, EXTRA, OAK, POST, SLATE, TILE, ashlar, boards, building, church, curtain, flagpole, flags,
                     guild_hall, hollow, inn, ladder, link, merlons, plaster, speckle, square, tower,
                     townhouse)


# --- Houses ----------------------------------------------------------------------------------------------------------

def chimney(b, x, z, y0, y1):
    b.box(x, y0, z, x, y1, z, "mud_bricks")
    b.set(x, y1 + 1, z, "campfire", lit="true", facing="south")


@building("town/house_d", "housing", 7, 11)
def house_d(b):
    """Narrow and tall, with a shop."""
    townhouse(b, 6, 10, 2, SLATE, (3,), "blue", 3, True)
    chimney(b, 0, 3, 13, 17)


@building("town/house_e", "housing", 9, 11, door=6)
def house_e(b):
    """Broadside to the street, two dormers."""
    townhouse(b, 8, 10, 1, SLATE, (4,), "blue", 6, False, broad=True, dormers=(2, 6))
    chimney(b, 0, 3, 9, 19)


@building("town/house_f", "housing", 11, 11, door=5)
def house_f(b):
    """A merchant's broad front with three dormers over two floors."""
    townhouse(b, 10, 10, 2, TILE, (3, 7), "green", 5, True, broad=True, dormers=(2, 5, 8))
    chimney(b, 10, 3, 13, 23)


@building("town/house_g", "housing", 9, 12)
def house_g(b):
    """The street runs on under its upper floors."""
    townhouse(b, 8, 11, 2, TILE, (2, 6), "red", 4, False, arcade=True)
    chimney(b, 8, 7, 13, 18)


@building("town/house_h", "housing", 7, 10)
def house_h(b):
    """A small one, eaves to the street."""
    townhouse(b, 6, 9, 1, OAK, (3,), "yellow", 3, True, broad=True, dormers=(3,))
    chimney(b, 6, 3, 9, 18)


def stonehouse(b, x1, z1, storeys, roof, colour, door_x):
    """A rich family's house in stone: stepped gables, string courses and mullioned windows."""
    front = z1 - 1
    top = 4 * (storeys + 1)
    b.box(0, 0, 0, x1, 0, front, flags)
    b.ring(0, 0, 0, x1, top, front, ashlar)
    hollow(b, 1, 1, 1, x1 - 1, top - 1, front - 1)
    for s in range(1, storeys + 1):
        b.box(1, 4 * s, 1, x1 - 1, 4 * s, front - 1, boards)
        b.box(0, 4 * s, front, x1, 4 * s, front, "polished_andesite")
    b.box(1, top, 1, x1 - 1, top, front - 1, boards)
    mid = x1 // 2
    b.gable(0, 1, x1, front - 1, top + 1, "z", *roof, steep=True, fill=ashlar, inset=0)
    for z in (0, front):
        for i in range(mid + 1):
            b.box(i, top + 1, z, x1 - i, top + 2 + 2 * i, z, ashlar)
        for x in range(x1 + 1):
            b.set(x, top + 3 + 2 * min(x, x1 - x), z, "stone_brick_slab", type="bottom")
        b.box(mid, top + 3, z, mid, top + 4, z, "glass_pane")
    for s in range(1, storeys + 1):
        for x in ((2, 4, 6) if x1 == 8 else range(2, x1 - 1, 2)):
            b.box(x, 4 * s + 2, front, x, 4 * s + 3, front, "glass_pane")
            b.set(x, 4 * s + 2, 0, "glass_pane")
    for x in range(1, x1):
        if abs(x - door_x) > 1:
            b.box(x, 2, front, x, 3, front, "glass_pane" if x % 2 else "chiseled_stone_bricks")
    b.door(door_x, 1, front, "south", "dark_oak_door")
    b.set(door_x, 3, front, "chiseled_stone_bricks")
    for s in (-1, 1):
        b.box(door_x + s, 1, z1, door_x + s, 3, z1, "stone_brick_wall")
        b.set(door_x + s, 0, z1, "polished_andesite")
    b.set(door_x, 0, z1, "polished_andesite")
    b.box(door_x - 1, 4, z1, door_x + 1, 4, z1, "stone_brick_slab", type="bottom")
    # Inside it is a townhouse like the others, only better lit.
    b.hearth(1, 1, 3, "east", "stone_bricks")
    ladder(b, x1 - 1, 1, 1, top - 4, "west")
    b.table(3, 1, 6)
    b.chair(2, 1, 6, "west")
    b.chair(4, 1, 6, "east")
    b.set(x1 - 1, 1, 4, "barrel", facing="up")
    b.set(x1 - 1, 1, 5, "crafting_table")
    b.set(mid, 3, 4, "lantern", hanging="true")
    for s in range(1, storeys + 1):
        y = 4 * s + 1
        b.bed(1, y, 5, "north", colour)
        b.set(1, y, 7, "chest", facing="east")
        b.set(x1 - 1, y, 6, "bookshelf" if s > 1 else "lectern", **({} if s > 1 else {"facing": "west"}))
        b.box(3, 4 * s, 4, x1 - 3, 4 * s, 6, boards)
        b.set(mid, y + 2, 4, "lantern", hanging="true")


@building("town/house_i", "housing", 9, 11, door=6)
def house_i(b):
    stonehouse(b, 8, 10, 2, SLATE, "red", 6)


@building("town/house_j", "housing", 9, 11, door=2)
def house_j(b):
    stonehouse(b, 8, 10, 1, TILE, "blue", 2)


# --- Landmarks -------------------------------------------------------------------------------------------------------

@building("town/inn_b", "inn", 15, 12)
def inn_b(b):
    """A gabled bay rises over the door, with a clock's place for the sign."""
    inn(b)
    # Across the main roof, whose eaves lie on layer 8 and climb two for each block inwards.
    for i in range(4):
        y = 9 + 2 * i
        for z in range(6 + i, 12):
            for x, up in ((4 + i, "east"), (10 - i, "west")):
                if i < 3:
                    b.stair(x, y + 1, z, "brick_stairs", up)
                    b.set(x, y, z, "bricks")
                else:
                    b.box(7, y, z, 7, y, z, "bricks")
                    b.set(7, y + 1, z, "brick_slab", type="bottom")
    for i in range(1, 4):
        for x in range(4 + i, 11 - i):
            b.box(x, 8, 10, x, 7 + 2 * i + 1, 10, plaster)
    b.box(4, 8, 10, 10, 8, 10, "dark_oak_log", axis="x")
    b.beam(7, 9, 10, 7, 14, 10, POST)
    for x in (6, 8):
        b.box(x, 10, 10, x, 11, 10, "glass_pane")


@building("town/guild_hall_b", "guild", 17, 13)
def guild_hall_b(b):
    """The same hall in stone, with stepped gables and its belfry over the street."""
    guild_hall(b)
    top = 23
    for (x, y, z), (block, props) in list(b.cells.items()):
        outer = x in (0, 16) or z in (0, 12)
        if y >= 6 and outer and block == "dynasty:plaster" or 6 <= y <= 10 and outer and block == POST:
            b.set(x, y, z, ashlar)
        elif y > 11 and x in (0, 16) and block == POST:
            b.set(x, y, z, ashlar)
        elif y == 5 and outer or y == 10 and z in (0, 12):
            b.set(x, y, z, "polished_andesite")
        elif y > top and 6 <= x <= 10 and 4 <= z <= 8 or y > top - 3 and 7 <= x <= 9 and 5 <= z <= 7:
            del b.cells[x, y, z]
    # The ridge closes where the timber turret stood.
    for x in range(7, 10):
        b.set(x, top, 6, "deepslate_tile_slab", type="bottom")
        b.set(x, top - 1, 6, "deepslate_tiles")
        for z, up in ((5, "south"), (7, "north")):
            b.stair(x, top - 2, z, "deepslate_tile_stairs", up)
            b.set(x, top - 3, z, "deepslate_tiles")
    # Belfry: a shaft on the front wall, carried down through the roof to the council chamber's ceiling.
    b.ring(6, 11, 8, 10, 26, 12, ashlar)
    hollow(b, 7, 12, 9, 9, 26, 11)
    b.box(6, 11, 8, 10, 11, 12, ashlar)
    b.box(7, 21, 9, 9, 21, 11, boards)
    for y in (14, 18):
        b.box(8, y, 12, 8, y + 1, 12, "iron_bars")
    for x, z in ((8, 12), (8, 8), (6, 10), (10, 10)):
        b.box(x, 23, z, x, 25, z, AIR)
        b.set(x, 23, z, "stone_brick_wall")
    b.box(7, 26, 9, 9, 26, 11, boards)
    b.set(8, 25, 10, "bell", attachment="ceiling", facing="north")
    b.hip(6, 8, 10, 12, 27, *SLATE, steep=True, cap="polished_blackstone_wall")
    b.box(7, 9, 12, 9, 9, 12, "blue_wool")


def nave(b, x0, x1, z0, z1, wall, glass):
    """Walls, roof, windows and furniture of a church that runs north to its altar."""
    mid = (x0 + x1) // 2
    b.box(x0, 0, z0, x1, 0, z1, flags)
    b.ring(x0, 0, z0, x1, wall, z1, ashlar)
    hollow(b, x0 + 1, 1, z0 + 1, x1 - 1, wall, z1 - 1)
    b.gable(x0 - 1, z0 - 1, x1 + 1, z1, wall, "z", *SLATE, steep=True, fill=ashlar)
    for i, z in enumerate(range(z0 + 3, z1 - 1, 4)):
        for x in (x0, x1):
            b.box(x, 3, z, x, 5, z, glass[i % len(glass)] + "_stained_glass_pane")
            b.set(x, 6, z, "chiseled_stone_bricks")
        b.beam(x0 + 1, wall + 1, z + 1, x1 - 1, wall + 1, z + 1, "dark_oak_log")
        b.hang(mid, wall, z + 1, 2)
    for z in range(z0 + 1, z1, 4):
        for x, up in ((x0 - 1, "east"), (x1 + 1, "west")):
            b.box(x, 0, z, x, wall - 3, z, ashlar)
            b.stair(x, wall - 2, z, "stone_brick_stairs", up)
    b.box(x0 + 2, 1, z0 + 1, x1 - 2, 1, z0 + 2, "polished_andesite")
    b.box(mid - 1, 2, z0 + 1, mid + 1, 2, z0 + 1, "quartz_block")
    for x in (mid - 2, mid + 2):
        b.set(x, 2, z0 + 1, "yellow_candle", candles="4", lit="true")
    b.stair(mid, 1, z0 + 3, "polished_andesite_stairs", "north")
    b.set(mid - 2, 1, z0 + 3, "lectern", facing="south")
    for z in range(z0 + 5, z1 - 2, 2):
        for x in (mid - 3, mid - 2, mid + 2, mid + 3):
            b.chair(x, 1, z, "south", "dark_oak")


@building("town/church_b", "church", 15, 21)
def church_b(b):
    """Two blunt towers and a wheel window between them."""
    glass = ("red", "yellow", "blue", "orange")
    nave(b, 2, 12, 1, 16, 8, glass)
    mid = 7
    for x, y in ((6, 3), (7, 3), (8, 3), (6, 4), (7, 4), (8, 4), (6, 5), (7, 5), (8, 5), (7, 6)):
        b.set(x, y, 1, glass[(x + y) % 4] + "_stained_glass_pane")
    # The porch between the towers continues the nave.
    b.box(5, 0, 16, 9, 0, 18, flags)
    b.box(5, 1, 16, 9, 12, 18, ashlar)
    hollow(b, 5, 1, 16, 9, 6, 17)
    b.box(5, 13, 18, 9, 13, 18, ashlar)
    merlons(b, [(x, 18) for x in range(5, 10)], 14)
    b.box(5, 13, 16, 9, 13, 17, flags)
    for x0 in (0, 10):
        b.ring(x0, 0, 15, x0 + 4, 17, 19, ashlar)
        hollow(b, x0 + 1, 1, 16, x0 + 3, 16, 18)
        b.box(x0 + 1, 0, 16, x0 + 3, 0, 18, flags)
        b.box(x0 + 1, 12, 16, x0 + 3, 12, 18, boards)
        b.box(x0 + 1, 17, 16, x0 + 3, 17, 18, boards)
        for y in (4, 8):
            b.box(x0 + 2, y, 19, x0 + 2, y + 1, 19, "iron_bars")
        for x, z in ((x0 + 2, 19), (x0 + 2, 15), (x0, 17), (x0 + 4, 17)):
            b.box(x, 14, z, x, 16, z, AIR)
            b.set(x, 14, z, "stone_brick_wall")
        b.hip(x0, 15, x0 + 4, 19, 18, *SLATE, steep=True, cap="polished_blackstone_wall")
        # A stair foot no longer used holds the font and the poor box.
        inner = x0 + 4 if x0 == 0 else x0
        b.box(inner, 1, 17, inner, 2, 17, AIR)
        b.set(x0 + 2, 1, 16, "water_cauldron" if x0 else "barrel", **({"level": "3"} if x0 else {"facing": "up"}))
    b.set(2, 16, 17, "bell", attachment="ceiling", facing="north")
    b.set(12, 16, 17, "bell", attachment="ceiling", facing="north")
    b.door(mid, 1, 18, "south", "dark_oak_door")
    b.set(mid, 3, 18, "chiseled_stone_bricks")
    for x, y in ((7, 7), (6, 8), (7, 8), (8, 8), (5, 9), (6, 9), (8, 9), (9, 9), (6, 10), (7, 10), (8, 10), (7, 11)):
        b.set(x, y, 18, glass[(x + 2 * y) % 4] + "_stained_glass_pane")
    b.set(mid, 9, 18, "chiseled_stone_bricks")
    b.stair(6, 4, 19, "stone_brick_stairs", "east", "top")
    b.stair(8, 4, 19, "stone_brick_stairs", "west", "top")
    b.set(7, 4, 19, "stone_brick_slab", type="top")
    b.box(mid, 0, 5, mid, 0, 17, "blue_wool")


@building("town/church_c", "church", 15, 19)
def church_c(b):
    """A broad low church under one great lantern tower."""
    glass = ("light_blue", "yellow", "green", "blue")
    nave(b, 3, 11, 1, 16, 7, glass)
    mid = 7
    b.box(7, 3, 1, 7, 6, 1, "yellow_stained_glass_pane")
    b.box(6, 3, 1, 6, 5, 1, "light_blue_stained_glass_pane")
    b.box(8, 3, 1, 8, 5, 1, "light_blue_stained_glass_pane")
    # Transepts.
    for x0, x1 in ((0, 3), (11, 14)):
        b.box(x0, 0, 5, x1, 0, 11, flags)
        b.box(x0, 1, 5, x1, 6, 11, ashlar)
        hollow(b, x0 + (x0 == 0), 1, 6, x1 - (x1 == 14), 5, 10)
        out = 0 if x0 == 0 else 14
        for z in (7, 9):
            b.box(out, 2, z, out, 4, z, "yellow_stained_glass_pane")
        for i, z in enumerate((5, 6, 7)):
            b.box(x0, 7 + i, z, x1, 7 + i, 16 - z, "deepslate_tiles")
            for x in range(x0, x1 + 1):
                b.stair(x, 7 + i, z, "deepslate_tile_stairs", "south")
                b.stair(x, 7 + i, 16 - z, "deepslate_tile_stairs", "north")
        b.box(x0, 10, 8, x1, 10, 8, "deepslate_tile_slab", type="bottom")
        x = 1 if x0 == 0 else 13
        b.set(x, 1, 8, "water_cauldron" if x0 else "bookshelf", **({"level": "3"} if x0 else {}))
    # The lantern stands on the crossing and lets the light down.
    b.ring(3, 7, 4, 11, 16, 12, ashlar)
    hollow(b, 4, 7, 5, 10, 15, 11)
    b.box(4, 16, 5, 10, 16, 11, boards)
    for c in (5, 7, 9):
        for x, z in ((c, 4), (c, 12), (3, c - 7 + 8), (11, c - 7 + 8)):
            b.box(x, 13, z, x, 14, z, glass[c % 4] + "_stained_glass_pane")
    b.hip(3, 4, 11, 12, 17, *SLATE, steep=True, cap="polished_blackstone_wall")
    for z in (5, 9):
        # The nave's lamps lost their beams to the crossing.
        b.box(mid, 5, z, mid, 6, z, AIR)
    for z in (6, 10):
        b.beam(4, 9, z, 10, 9, z, "dark_oak_log")
        b.hang(mid, 8, z, 1)
    # Porch.
    b.box(6, 1, 16, 8, 4, 16, "stone_bricks")
    b.door(mid, 1, 16, "south", "dark_oak_door")
    b.box(5, 0, 17, 9, 0, 18, flags)
    for x in (5, 9):
        b.box(x, 1, 18, x, 3, 18, "stone_brick_wall")
    b.gable(4, 17, 10, 18, 4, "z", *SLATE, fill=ashlar, inset=0)
    b.box(mid, 0, 5, mid, 0, 15, "green_wool")


# --- Walls -----------------------------------------------------------------------------------------------------------

@building("town/wall_4", "wall", 4, 5)
def wall_4(b):
    """A module one short, so that a wall of any length can be made up."""
    narrow = Build(5, 5)
    curtain(narrow)
    b.cells = {c: v for c, v in narrow.cells.items() if c[0] < 4}


@building("castle/wall_4", "wall", 4, 5)
def castle_wall_4(b):
    wall_4(b)


@building("castle/corner_tower_b", "tower", 9, 9)
def castle_corner_tower_b(b):
    corner_tower_b(b)


@building("town/mural_tower_b", "tower", 10, 9)
def mural_tower_b(b):
    tower(b, 11, TILE, w=10, openings=((1, 4), (8, 4)))
    link(b, 10, 9, ("west", "east"))


@building("town/corner_tower_b", "tower", 9, 9)
def corner_tower_b(b):
    """Higher, open to the sky, with a banner."""
    tower(b, 16, None, openings=((1, 4), (4, 1)))
    link(b)
    flagpole(b, 4, 17, 4)


@building("town/corner_tower_c", "tower", 9, 9)
def corner_tower_c(b):
    """No higher than the walk needs."""
    tower(b, 11, None, openings=((1, 4), (4, 1)))
    link(b)


# --- The middle of the square ----------------------------------------------------------------------------------------

def basin(b, r, c):
    for z in range(b.d):
        for x in range(b.w):
            q = max(abs(x - c), abs(z - c))
            if abs(x - c) + abs(z - c) > r + r // 2 + 1:
                continue
            b.set(x, 0, z, "polished_andesite" if q else "stone_bricks")
            edge = q == r or abs(x - c) + abs(z - c) == r + r // 2 + 1
            b.set(x, 1, z, "stone_bricks" if edge else "water")


@building("town/fountain", "green", 7, 7)
def fountain(b):
    basin(b, 3, 3)
    b.box(3, 0, 3, 3, 2, 3, "chiseled_stone_bricks")
    b.set(3, 3, 3, "stone_brick_wall")
    b.set(3, 4, 3, "stone_bricks")
    for x, z, up in ((2, 3, "east"), (4, 3, "west"), (3, 2, "south"), (3, 4, "north")):
        b.stair(x, 4, z, "stone_brick_stairs", up, "top")
    b.set(3, 5, 3, "lantern", hanging="false")


@building("town/market_cross", "green", 7, 7)
def market_cross(b):
    """Three steps and a shaft, where bargains are sworn."""
    b.box(0, 0, 0, 6, 0, 6, flags)
    for x, z in square(1, 1, 5, 5):
        side = "south" if z == 1 else "north" if z == 5 else "east" if x == 1 else "west"
        b.stair(x, 1, z, "stone_brick_stairs", side)
    b.box(2, 1, 2, 4, 1, 4, "stone_bricks")
    b.box(3, 2, 3, 3, 2, 3, "chiseled_stone_bricks")
    b.box(3, 3, 3, 3, 6, 3, "stone_brick_wall")
    b.set(3, 7, 3, "chiseled_stone_bricks")
    b.box(2, 7, 3, 2, 7, 3, "stone_brick_wall")
    b.box(4, 7, 3, 4, 7, 3, "stone_brick_wall")
    b.set(3, 8, 3, "stone_brick_wall")


@building("town/statue", "green", 5, 5)
def statue(b):
    """Somebody who mattered once, leaning on a sword."""
    b.box(0, 0, 0, 4, 0, 4, flags)
    b.box(1, 1, 1, 3, 1, 3, "stone_bricks")
    for x, z in square(1, 1, 3, 3):
        b.stair(x, 2, z, "stone_brick_stairs", "south" if z == 1 else "north" if z == 3 else "east" if x == 1 else "west")
    b.box(2, 2, 2, 2, 2, 2, "chiseled_stone_bricks")
    b.set(2, 3, 2, "polished_andesite")
    b.set(2, 4, 2, "polished_andesite")
    b.stair(1, 4, 2, "polished_andesite_stairs", "east", "top")
    b.stair(3, 4, 2, "polished_andesite_stairs", "west", "top")
    b.set(2, 5, 2, "chiseled_stone_bricks")
    b.set(2, 3, 3, "stone_brick_wall")
    for x, z in ((0, 0), (4, 0), (0, 4), (4, 4)):
        b.set(x, 1, z, "stone_brick_wall")
        b.set(x, 2, z, "lantern", hanging="false")


def crown(b, cx, cy, cz, r, leaves, wood):
    """A round head of leaves; each touches the wood or another leaf that does."""
    for y in range(-r, r + 1):
        for z in range(-r, r + 1):
            for x in range(-r, r + 1):
                if x * x + 1.4 * y * y + z * z <= r * r + 0.6 and 0 <= cx + x < b.w and 0 <= cz + z < b.d:
                    b.soft(cx + x, cy + y, cz + z, leaves)


@building("town/old_tree", "green", 9, 9)
def old_tree(b):
    """The oak under which the town was founded, and a bench around it."""
    for x, z in square(1, 1, 7, 7):
        b.set(x, 0, z, "polished_andesite")
    b.box(2, 0, 2, 6, 0, 6, "grass_block")
    b.ring(2, 1, 2, 6, 1, 6, "stone_bricks")
    b.box(3, 1, 3, 5, 1, 5, "grass_block")
    for x, z in square(2, 2, 6, 6):
        if (x + z) % 2:
            b.set(x, 1, z, "stone_brick_stairs", facing="south" if z == 2 else "north" if z == 6 else "east" if x == 2 else "west", half="bottom")
    b.box(4, 1, 4, 4, 9, 4, "oak_log", axis="y")
    for x0, x1, z0, z1, y, axis in ((2, 3, 4, 4, 6, "x"), (5, 6, 4, 4, 7, "x"), (4, 4, 2, 3, 7, "z"), (4, 4, 5, 6, 6, "z")):
        b.box(x0, y, z0, x1, y, z1, "oak_log", axis=axis)
    crown(b, 4, 8, 4, 4, "oak_leaves", "oak_log")
    b.set(3, 2, 5, "poppy")
    b.set(5, 2, 3, "dandelion")
    b.set(3, 2, 3, "oxeye_daisy")


@building("town/pavilion", "green", 7, 7)
def pavilion(b):
    """An open butter market on posts."""
    b.box(0, 0, 0, 6, 0, 6, flags)
    for x in (0, 6):
        for z in (0, 6):
            b.beam(x, 1, z, x, 3, z, "dark_oak_log")
    b.box(0, 4, 0, 6, 4, 0, "dark_oak_log", axis="x")
    b.box(0, 4, 6, 6, 4, 6, "dark_oak_log", axis="x")
    b.box(0, 4, 1, 0, 4, 5, "dark_oak_log", axis="z")
    b.box(6, 4, 1, 6, 4, 5, "dark_oak_log", axis="z")
    b.hip(0, 0, 6, 6, 5, *SLATE, steep=True, cap="polished_blackstone_wall")
    for x in (2, 4):
        b.set(x, 1, 3, "barrel", facing="up")
    b.set(3, 1, 2, "hay_block", axis="x")
    b.beam(1, 4, 3, 5, 4, 3, "dark_oak_log")
    b.set(3, 3, 3, "lantern", hanging="true")


# --- Yards and street corners ----------------------------------------------------------------------------------------

@building("town/yard_beds", "yard", 5, 5)
def yard_beds(b):
    """Herbs and cabbages between low hurdles."""
    b.box(0, 0, 0, 4, 0, 4, "coarse_dirt")
    for z in (0, 1, 3, 4):
        for x in range(5):
            b.set(x, 0, z, "rooted_dirt" if z in (1, 3) else "grass_block")
    for x, z, plant in ((0, 0, "bush"), (2, 0, "allium"), (4, 0, "bush"), (1, 4, "cornflower"), (3, 4, "bush"), (4, 4, "poppy")):
        b.set(x, 1, z, plant)
    b.set(0, 1, 1, "composter", level="5")
    b.set(4, 1, 3, "barrel", facing="up")


@building("town/yard_tree", "yard", 5, 5)
def yard_tree(b):
    """An apple tree over a patch of grass."""
    b.box(0, 0, 0, 4, 0, 4, "grass_block")
    b.box(2, 1, 2, 2, 4, 2, "oak_log", axis="y")
    crown(b, 2, 4, 2, 2, "oak_leaves", "oak_log")
    b.set(1, 1, 3, "dandelion")
    b.set(4, 1, 0, "short_grass")


@building("town/yard_wood", "yard", 4, 3)
def yard_wood(b):
    """Firewood for the winter."""
    b.box(0, 0, 0, 3, 0, 2, lambda x, y, z: "coarse_dirt" if speckle(x, y, z) < 60 else "packed_mud")
    b.box(0, 1, 0, 3, 1, 0, "spruce_log", axis="z")
    b.box(0, 2, 0, 2, 2, 0, "oak_log", axis="z")
    b.set(0, 1, 2, "stripped_oak_log", axis="y")


@building("town/yard_goods", "yard", 3, 3)
def yard_goods(b):
    """Whatever did not fit indoors."""
    b.box(0, 0, 0, 2, 0, 2, lambda x, y, z: "gravel" if speckle(x, y, z) < 50 else "cobblestone")
    b.set(0, 1, 0, "barrel", facing="up")
    b.set(1, 1, 0, "barrel", facing="south")
    b.set(0, 2, 0, "barrel", facing="east")
    b.set(0, 1, 1, "hay_block", axis="x")
    b.set(2, 1, 0, "water_cauldron", level="3")


@building("town/yard_wash", "yard", 6, 3)
def yard_wash(b):
    """Washing on a line."""
    b.box(0, 0, 0, 5, 0, 2, lambda x, y, z: "grass_block" if speckle(x, y, z) < 70 else "coarse_dirt")
    for x in (0, 5):
        b.box(x, 1, 1, x, 3, 1, "spruce_fence")
    for x in range(1, 5):
        b.set(x, 3, 1, "spruce_fence")
    b.set(2, 2, 1, "white_wool")
    b.set(4, 2, 1, "blue_wool")
    b.set(1, 1, 2, "composter", level="0")


@building("town/yard_graves", "yard", 7, 6)
def yard_graves(b):
    """The churchyard."""
    b.box(0, 0, 0, 6, 0, 5, lambda x, y, z: "grass_block" if speckle(x, y, z) < 80 else "podzol")
    for i, x in enumerate((0, 2, 4, 6)):
        for z in (0, 3):
            if (i + z) % 5 != 4:
                b.set(x, 1, z, ("cobblestone_wall", "stone_brick_wall", "mossy_cobblestone_wall", "stone_brick_stairs")[(i + z) % 4],
                      **({"facing": "north", "half": "bottom"} if (i + z) % 4 == 3 else {}))
                b.set(x, 0, z + 1, "coarse_dirt")
                if (x + z) % 3 == 0:
                    b.set(x, 1, z + 1, "poppy")


@building("town/lamp", "street", 1, 1)
def lamp(b):
    b.set(0, 0, 0, "polished_andesite")
    b.box(0, 1, 0, 0, 3, 0, "dark_oak_fence")
    b.set(0, 4, 0, "lantern", hanging="false")


@building("town/tub", "street", 1, 1)
def tub(b):
    """A flowering bush in a stone tub."""
    b.set(0, 0, 0, "stone_bricks")
    b.set(0, 1, 0, "chiseled_stone_bricks")
    b.set(0, 2, 0, "flowering_azalea_leaves")


def octagon(r):
    """Cells of a disc with eight sides round the origin."""
    span = range(-r, r + 1)
    return {(x, z) for x in span for z in span if abs(x) + abs(z) <= r + (r + 1) // 2 - (r < 3)}


def rim(r):
    disc = octagon(r)
    return {(x, z) for x, z in disc if any((x + i, z + j) not in disc for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


def inwards(x, z):
    """The side a stair on a rim climbs to."""
    return ("west" if x > 0 else "east") if abs(x) >= abs(z) else ("north" if z > 0 else "south")


@building("town/mage_tower", "mage_tower", 15, 15, door=7)
def mage_tower(b):
    """An eight-sided tower that carries a crystal under an open lantern, where everybody can see it burn."""
    m = 7
    crown = 18

    def ring(r, y0, y1, block):
        for x, z in rim(r):
            b.box(m + x, y0, m + z, m + x, y1, m + z, block)

    def disc(r, y, block):
        for x, z in octagon(r):
            b.set(m + x, y, m + z, block)

    # Footing, walls and floors.
    disc(6, 0, flags)
    for y in range(1, crown):
        disc(4, y, AIR)
    ring(5, 0, crown - 1, ashlar)
    for x, z in rim(6) - rim(5):
        b.set(m + x, 1, m + z, ashlar)
        b.stair(m + x, 2, m + z, "stone_brick_stairs", inwards(x, z))
    for y in (6, 12):
        disc(4, y, boards)
        ring(5, y, y, "chiseled_stone_bricks")
    # Tall windows, one above the other, in the four broad sides.
    for y in (2, 8, 14):
        for x, z in ((5, 0), (-5, 0), (0, -5), (0, 5)):
            if y > 2 or z != 5:
                b.box(m + x, y, m + z, m + x, y + 2, m + z, "light_blue_stained_glass_pane")
                b.set(m + x, y + 3, m + z, "chiseled_stone_bricks")
    # The door, with a sconce on either side of it.
    for x in (-1, 0, 1):
        for z in (12, 13):
            b.box(m + x, 1, z, m + x, 3, z, AIR if z == 13 or x == 0 else ashlar)
        b.set(m + x, 0, 13, "polished_andesite")
    b.set(m, 0, 14, "polished_andesite")
    b.door(m, 1, 12, "south", "dark_oak_door")
    b.set(m, 3, 12, "chiseled_stone_bricks")
    for x in (-2, 2):
        b.set(m + x, 1, 13, "stone_brick_wall")
        b.set(m + x, 2, 13, "dynasty:ley_sconce", lit="true")
    # The gallery under the lantern.
    for x, z in rim(6):
        b.stair(m + x, crown - 1, m + z, "stone_brick_stairs", inwards(x, z), "top")
    disc(6, crown, flags)
    for i, (x, z) in enumerate(sorted(rim(6))):
        b.set(m + x, crown + 1, m + z, "stone_brick_wall")
    posts = [(x, z) for x, z in rim(5) if min(abs(x), abs(z)) == 2 and max(abs(x), abs(z)) == 5 or abs(x) == abs(z)]
    for x, z in posts:
        b.box(m + x, crown + 1, m + z, m + x, crown + 7, m + z, "stone_brick_wall")
        b.set(m + x, crown + 1, m + z, "polished_andesite")
        b.set(m + x, crown + 7, m + z, "chiseled_stone_bricks")
    # What it is all for: a crystal as tall as three people.
    b.box(m - 1, crown + 1, m - 1, m + 1, crown + 1, m + 1, "polished_andesite_slab", type="bottom")
    b.set(m, crown + 1, m, "chiseled_stone_bricks")
    b.box(m, crown + 2, m, m, crown + 6, m, "dynasty:ley_crystal")
    for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        b.box(m + x, crown + 3, m + z, m + x, crown + 5 - (x + z < 0), m + z, "dynasty:ley_crystal")
    for x, z in ((3, 0), (-3, 0), (0, 3)):
        b.set(m + x, crown + 1, m + z, "dynasty:ley_sconce", lit="true")
    # A spire of slate, one storey and a half higher than any house.
    stairs, block, _ = SLATE
    y = crown + 8
    ring(5, y, y, "dark_oak_planks")
    for x, z in rim(6):
        b.stair(m + x, y, m + z, stairs, inwards(x, z))
    y += 1
    for r, tall in ((5, 1), (4, 2), (3, 3), (2, 3), (1, 3)):
        ring(r, y, y + tall - 1, block)
        for x, z in rim(r):
            b.stair(m + x, y + tall - 1, m + z, stairs, inwards(x, z))
        for x, z in rim(r - 1) if r > 1 else ((0, 0),):
            b.set(m + x, y + tall - 1, m + z, block)
        y += tall
    b.box(m, y, m, m, y + 1, m, "polished_blackstone_wall")
    b.box(m, y + 2, m, m, y + 3, m, "lightning_rod", facing="up")
    # One ladder runs all the way up behind the north wall's inner face.
    ladder(b, m - 3, 1, m - 3, crown, "south")
    b.box(m - 3, 1, m - 4, m - 3, crown, m - 4, ashlar)
    # A study.
    b.set(m, 1, m, "enchanting_table")
    b.box(m - 1, 0, m - 1, m + 1, 0, m + 1, "polished_andesite")
    for z in (-1, 1):
        b.box(m + 4, 1, m + z, m + 4, 3, m + z, "bookshelf")
        b.box(m - 4, 1, m + z, m - 4, 3, m + z, "bookshelf")
    b.set(m + 2, 1, m - 3, "lectern", facing="south")
    b.set(m, 5, m, "lantern", hanging="true")
    # Books up to the ceiling.
    for s in (-1, 1):
        for t in (-1, 1):
            b.box(m + 4 * s, 7, m + t, m + 4 * s, 10, m + t, "bookshelf")
            if (s, t) != (-1, -1):
                b.box(m + 3 * s, 7, m + 3 * t, m + 3 * s, 9, m + 3 * t, "bookshelf")
    b.table(m, 7, m)
    b.chair(m + 1, 7, m, "east")
    b.chair(m - 1, 7, m, "west")
    b.set(m, 11, m, "lantern", hanging="true")
    # Where the magister sleeps, if they do.
    b.bed(m + 3, 13, m, "north", "blue")
    b.set(m + 3, 13, m + 2, "chest", facing="west")
    b.set(m + 1, 13, m - 4, "brewing_stand")
    b.set(m - 1, 13, m + 4, "cauldron")
    b.set(m - 4, 13, m, "barrel", facing="up")
    b.set(m, 17, m, "lantern", hanging="true")


# --- Mirror images ---------------------------------------------------------------------------------------------------

FLIP = {"east": "west", "west": "east", "left": "right", "right": "left"}


def mirrored(name):
    function, make, width, depth, door = BUILDINGS[name]

    def flipped():
        a = make()
        b = Build(width, depth)
        for (x, y, z), (block, props) in a.cells.items():
            b.cells[width - 1 - x, y, z] = (block, {k: FLIP.get(v, v) if k in ("facing", "hinge") else v for k, v in props.items()})
        b.chairs = {(width - 1 - x, y, z) for x, y, z in a.chairs}
        return b
    BUILDINGS[name + "_m"] = (function, flipped, width, depth, width - 1 - door)
    if name in EXTRA:
        EXTRA[name + "_m"] = [(kind, width - 1 - x, y, z, FLIP.get(facing, facing)) for kind, x, y, z, facing in EXTRA[name]]


EXTRA["town/church_b"] = [("altar", 7, 1, 5, "south"), ("relic", 7, 3, 2, "south")]
EXTRA["town/church_c"] = [("altar", 7, 1, 5, "south"), ("relic", 7, 3, 2, "south")]
EXTRA["town/inn_b"] = EXTRA["town/inn"]
EXTRA["town/guild_hall_b"] = EXTRA["town/guild_hall"]
for house in "bcdefghij":
    if house != "c":
        mirrored(f"town/house_{house}")
for other in ("town/smithy", "town/inn", "town/inn_b", "town/guild_hall", "town/guild_hall_b", "village/cottage_a", "village/cottage_b",
              "village/longhouse", "village/smithy", "village/barn"):
    mirrored(other)
