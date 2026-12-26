"""Finds out what people can do inside a building: where they can sleep, sit, work, warm themselves and stand about.

An anchor is ``[kind, x, y, z, facing, reach]``: a cell to be in, where to look, and whether one can walk there from the
door. What cannot be walked to (lofts behind ladders) is still used: people climb out of sight.
"""
from kit import AIR, BACK, SIDES

OPEN = {None, AIR, "red_wool_carpet"}
THROUGH = ("_door", "_fence_gate", "_carpet")
FOOTING = ("_slab", "_stairs")
AT = {"anvil": "anvil", "lectern": "lectern", "loom": "bench", "crafting_table": "bench", "smithing_table": "bench", "composter": "bench",
      "cartography_table": "bench", "fletching_table": "bench", "campfire": "hearth", "smoker": "hearth", "hay_block": "fodder"}


def passable(b, x, y, z):
    block = b.at(x, y, z)
    return block in OPEN or block.endswith(THROUGH) and "trapdoor" not in block


def footing(b, x, y, z):
    block = b.at(x, y, z)
    if block is None:
        return y == 0
    return block not in OPEN and not block.endswith(("_door", "_carpet", "_pressure_plate", "torch", "lantern", "_pot", "_fence", "_wall", "_gate", "campfire")) \
        and block not in ("water", "ladder", "cauldron", "water_cauldron")


def stands(b, x, y, z):
    return passable(b, x, y, z) and passable(b, x, y + 1, z) and footing(b, x, y - 1, z)


def eases(b, x, y, z, nx, ny, nz):
    """Whether half steps lead one block up, so that nobody has to jump: on to furniture nobody should."""
    block, props = b.cells.get((nx, ny - 1, nz), (None, None))
    if not block or not block.endswith("_stairs"):
        return False
    dx, dz = SIDES[props["facing"]]
    # A stair is climbed from its low side, or from one beside it that is just as high.
    return (nx - x, nz - z) != (-dx, -dz) and (b.at(x, y - 1, z) or "").endswith("_stairs") or (nx - x, nz - z) == (dx, dz)


def inside(b, x, y, z):
    return any(b.at(x, yy, z) not in OPEN for yy in range(y + 2, b.height()))


def flood(b, door):
    """Cells one can walk to from around the plot, without a jump."""
    # Under the ground there is no plot to walk around; one begins in the middle.
    todo = [getattr(b, "entry", (door, 1, b.d - 1))]
    todo += [(x, 1, z) for x in range(b.w) for z in range(b.d) if (x in (0, b.w - 1) or z in (0, b.d - 1)) and stands(b, x, 1, z)]
    seen = {c for c in todo if passable(b, *c)}
    todo = list(seen)
    while todo:
        x, y, z = todo.pop()
        for dx, dz in SIDES.values():
            nx, nz = x + dx, z + dz
            if not (0 <= nx < b.w and 0 <= nz < b.d):
                continue
            for dy in (0, 1, -1):
                c = (nx, y + dy, nz)
                if y + dy >= 1 and c not in seen and stands(b, *c) and (dy <= 0 or eases(b, x, y, z, *c) and passable(b, x, y + 2, z)):
                    seen.add(c)
                    todo.append(c)
                    break
    return seen


def anchors(b, door, extra=()):
    walk = flood(b, door)
    out = []

    def near(c):
        return any((c[0] + dx, c[1] + dy, c[2] + dz) in walk for dx, dz in SIDES.values() for dy in (0, -1, 1))

    for (x, y, z), (block, props) in sorted(b.cells.items()):
        if block.endswith("_bed") and props["part"] == "foot":
            out.append(["bed", x, y, z, props["facing"], near((x, y, z))])
        elif (x, y, z) in b.chairs:
            out.append(["seat", x, y, z, BACK[props["facing"]], near((x, y, z))])
        elif block in AT:
            for side, (dx, dz) in SIDES.items():
                c = (x + dx, y, z + dz)
                if c in walk:
                    out.append([AT[block], *c, BACK[side], True])
                    break
        elif block == "ladder" and (x, y - 1, z) not in b.cells or block == "ladder" and b.at(x, y - 1, z) != "ladder":
            foot = next(((x + dx, y, z + dz) for dx, dz in SIDES.values() if (x + dx, y, z + dz) in walk), None)
            if foot:
                out.append(["ladder", *foot, "north", True])
    # Places to stand about, as far from each other as the room allows.
    taken = {tuple(a[1:4]) for a in out}
    room = sorted(c for c in walk if inside(b, *c) and c not in taken and not (b.at(*c) or "").endswith("_door"))
    picked = []
    while room and len(picked) < 4:
        best = max(room, key=lambda c: (min((abs(c[0] - p[0]) + abs(c[2] - p[2]) for p in picked), default=9), -abs(c[0] - door)))
        if picked and min(abs(best[0] - p[0]) + abs(best[2] - p[2]) for p in picked) < 3:
            break
        picked.append(best)
        room.remove(best)
    out += [["floor", *c, "south", True] for c in picked]
    for kind, x, y, z, facing in extra:
        out.append([kind, x, y, z, facing, (x, y, z) in walk or near((x, y, z))])
    return out
