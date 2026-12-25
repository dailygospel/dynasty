"""A small language for designing buildings block by block and saving them as Minecraft structure templates.

Coordinates are local: x runs east, y up, z south, and a building's front faces south. Layer 0 replaces the ground, so
it is the floor; doors stand on layer 1. Cells never written are left out of the template and keep whatever the world
has there; cells written as air are cleared. Block names are vanilla unless they carry a namespace.
"""
import gzip
import random
import struct
from pathlib import Path

DATA_VERSION = 5141
SIDES = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}
LEFT = {v: k for k, v in RIGHT.items()}
BACK = {"north": "south", "south": "north", "east": "west", "west": "east"}
AIR = "air"

PARTIAL = ("_stairs", "_slab", "_fence", "_fence_gate", "_wall", "_pane", "_bars", "_door", "_trapdoor", "_carpet", "_bed", "_button",
           "_pressure_plate", "_sign", "_leaves", "_banner", "torch", "lantern", "chain", "candle", "_pot", "_shelf")
LOOSE = {"air", "ladder", "water", "campfire", "bell", "anvil", "grindstone", "stonecutter", "lectern", "chest", "brewing_stand", "cauldron",
         "water_cauldron", "vine", "short_grass", "scaffolding", "hopper", "composter", "bush", "cobweb", "lightning_rod", "wheat", "snow",
         "decorated_pot", "skeleton_skull", "poppy", "dandelion", "sweet_berry_bush", "cornflower", "allium", "oxeye_daisy", "enchanting_table",
         "dynasty:ley_sconce", "dynasty:ley_crystal"}

# Full blocks that fences and walls refuse all the same.
UNJOINED = {"pumpkin", "melon", "carved_pumpkin", "jack_o_lantern", "barrier"}


def solid(block):
    return block is not None and block not in LOOSE and not block.endswith(PARTIAL) and not block.startswith("potted_")


class Build:
    """One building."""

    def __init__(self, width, depth, seed=0):
        self.w, self.d = width, depth
        self.cells = {}
        self.rng = random.Random(seed)
        self.chairs = set()

    # --- primitives ---

    def set(self, x, y, z, block, **props):
        if callable(block):
            block = block(x, y, z)
        if not (0 <= x < self.w and 0 <= z < self.d and y >= 0):
            raise ValueError(f"{block} at {x},{y},{z} is outside the plot")
        if block is None:
            self.cells.pop((x, y, z), None)
        else:
            self.cells[x, y, z] = (block, {k: str(v).lower() for k, v in props.items()})

    def soft(self, x, y, z, block, **props):
        """Sets a cell only if it is inside the plot and nothing but air is there yet."""
        if 0 <= x < self.w and 0 <= z < self.d and self.at(x, y, z) in (None, AIR):
            self.set(x, y, z, block, **props)

    def at(self, x, y, z):
        c = self.cells.get((x, y, z))
        return c[0] if c else None

    def box(self, x0, y0, z0, x1, y1, z1, block, **props):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                for x in range(min(x0, x1), max(x0, x1) + 1):
                    self.set(x, y, z, block, **props)

    def ring(self, x0, y0, z0, x1, y1, z1, block, **props):
        """The four walls of a box."""
        self.box(x0, y0, z0, x1, y1, z0, block, **props)
        self.box(x0, y0, z1, x1, y1, z1, block, **props)
        self.box(x0, y0, z0, x0, y1, z1, block, **props)
        self.box(x1, y0, z0, x1, y1, z1, block, **props)

    def beam(self, x0, y0, z0, x1, y1, z1, log):
        axis = "x" if x0 != x1 else "z" if z0 != z1 else "y"
        self.box(x0, y0, z0, x1, y1, z1, log, axis=axis)

    def stair(self, x, y, z, block, up, half="bottom"):
        """A stair whose high side is towards ``up``."""
        self.set(x, y, z, block, facing=up, half=half)

    def flight(self, x, y, z, up, steps, stairs, soffit=True):
        """A straight flight whose first tread is at ``x, y, z`` and which climbs towards ``up``, with room for heads above."""
        dx, dz = SIDES[up]
        for i in range(steps):
            cx, cy, cz = x + i * dx, y + i, z + i * dz
            for h in range(1, 4):
                self.set(cx, cy + h, cz, AIR)
        for i in range(steps):
            cx, cy, cz = x + i * dx, y + i, z + i * dz
            self.stair(cx, cy, cz, stairs, up)
            if soffit and i:
                self.stair(cx, cy - 1, cz, stairs, BACK[up], "top")

    # --- fittings ---

    def door(self, x, y, z, side, block="spruce_door", hinge="left"):
        """A door in the wall that looks towards ``side``."""
        for h, half in ((0, "lower"), (1, "upper")):
            self.set(x, y + h, z, block, facing=BACK[side], half=half, hinge=hinge, open="false")

    def double_door(self, x, y, z, side, block="spruce_door"):
        """Two leaves; ``x, z`` is the left one seen from outside looking in."""
        dx, dz = SIDES[RIGHT[BACK[side]]]
        self.door(x, y, z, side, block, "left")
        self.door(x + dx, y, z + dz, side, block, "right")

    def window(self, x, y, z, side, height=1, shutters="spruce_trapdoor", glass="glass_pane", box=None):
        dx, dz = SIDES[side]
        rx, rz = SIDES[RIGHT[side]]
        for h in range(height):
            self.set(x, y + h, z, glass)
            if shutters:
                for s in (-1, 1):
                    self.soft(x + dx + s * rx, y + h, z + dz + s * rz, shutters, facing=side, open="true", half="bottom")
        if box:
            self.soft(x + dx, y - 1, z + dz, "spruce_trapdoor", facing=side, open="false", half="top")
            self.soft(x + dx, y, z + dz, "potted_" + box)

    def bed(self, x, y, z, head, colour):
        dx, dz = SIDES[head]
        self.set(x, y, z, colour + "_bed", facing=head, part="foot")
        self.set(x + dx, y, z + dz, colour + "_bed", facing=head, part="head")

    def table(self, x, y, z, wood="spruce"):
        self.set(x, y, z, wood + "_fence")
        self.set(x, y + 1, z, wood + "_pressure_plate")

    def chair(self, x, y, z, back, wood="spruce"):
        self.stair(x, y, z, wood + "_stairs", back)
        self.chairs.add((x, y, z))

    def hang(self, x, top, z, length=1, light="lantern"):
        for i in range(length):
            self.set(x, top - i, z, "iron_chain", axis="y")
        self.set(x, top - length, z, light, hanging="true")

    def chimney(self, x, y0, z, y1, block):
        self.box(x, y0, z, x, y1, z, block)
        self.set(x, y1 + 1, z, "campfire", lit="true", facing="south", signal_fire="false")

    def hearth(self, x, y, z, side, stone):
        """A fireplace that opens towards ``side``."""
        rx, rz = SIDES[RIGHT[side]]
        for s in (-1, 1):
            self.set(x + s * rx, y, z + s * rz, stone)
            self.set(x + s * rx, y + 1, z + s * rz, stone)
        self.set(x, y, z, "campfire", lit="true", facing=side)
        self.set(x, y + 1, z, AIR)
        for s in (-1, 0, 1):
            self.set(x + s * rx, y + 2, z + s * rz, stone)

    # --- roofs ---

    def gable(self, x0, z0, x1, z1, wall_top, axis, stairs, block, slab, steep=False, fill=None, inset=1, eave=None):
        """A pitched roof over ``x0..x1, z0..z1``, eaves included. ``fill(x, y, z)`` closes the gable ends ``inset`` blocks in."""
        lo, hi = (z0, z1) if axis == "x" else (x0, x1)
        a0, a1 = (x0, x1) if axis == "x" else (z0, z1)
        up_lo, up_hi = ("south", "north") if axis == "x" else ("east", "west")
        span = hi - lo + 1
        rise = 2 if steep else 1

        def put(a, y, c, *args, **kw):
            (self.set(a, y, c, *args, **kw) if axis == "x" else self.set(c, y, a, *args, **kw))

        half = span // 2
        for i in range(half + span % 2):
            y = wall_top + rise * i
            ridge = i == half
            for a in range(a0, a1 + 1):
                for c, up in ((lo + i, up_lo),) if ridge else ((lo + i, up_lo), (hi - i, up_hi)):
                    if steep and i > 0:
                        put(a, y - 1, c, block)
                    if ridge:
                        put(a, y, c, slab, type="bottom")
                    else:
                        put(a, y, c, stairs, facing=up, half="bottom")
                        if a in (a0, a1) and i > 0 and not steep:
                            # A bargeboard under the verge gives the edge some depth.
                            put(a, y - 1, c, eave or stairs, facing=BACK[up], half="top")
            if fill and i > 0:
                for a in (a0 + inset, a1 - inset):
                    for c in {lo + i, hi - i}:
                        for yy in range(wall_top + 1, y - (1 if steep else 0)):
                            put(a, yy, c, fill)
        return wall_top + rise * half

    def hip(self, x0, z0, x1, z1, y, stairs, block, slab, steep=False, cap=None):
        """A roof that slopes on all four sides; a spire when steep and square."""
        rise = 2 if steep else 1
        i = 0
        while x0 + i <= x1 - i and z0 + i <= z1 - i:
            a0, a1, c0, c1 = x0 + i, x1 - i, z0 + i, z1 - i
            top = y + rise * i
            if a0 == a1 and c0 == c1:
                if steep and i:
                    self.box(a0, top - 2, c0, a0, top - 1, c0, block)
                self.set(a0, top, c0, cap or slab)
                return top
            if a0 == a1 or c0 == c1:
                if steep and i:
                    self.box(a0, top - 2, c0, a1, top - 1, c1, block)
                self.box(a0, top, c0, a1, top, c1, slab, type="bottom")
                return top
            if steep and i:
                # Two courses, so that the upper one rests on something and not just on the edge of the ring below.
                self.ring(a0, top - 2, c0, a1, top - 1, c1, block)
            for x in range(a0, a1 + 1):
                self.stair(x, top, c0, stairs, "south")
                self.stair(x, top, c1, stairs, "north")
            for z in range(c0 + 1, c1):
                self.stair(a0, top, z, stairs, "east")
                self.stair(a1, top, z, stairs, "west")
            i += 1
        return y + rise * (i - 1)

    # --- finishing ---

    def _firm(self, x, y, z, side):
        """Whether the block on ``side`` of a cell shows it a full face that fences, panes and walls join."""
        dx, dz = SIDES[side]
        n = self.at(x + dx, y, z + dz)
        if n is None or n in UNJOINED:
            return False
        if n.endswith("_stairs"):
            return self.cells[x + dx, y, z + dz][1]["facing"] == BACK[side]
        return solid(n) or n == "composter"

    def _gate_or(self, x, y, z, side, *kinds):
        """Whether a block is one of ``kinds``, or a gate that swings between posts on ``side`` and opposite."""
        n = self.at(x, y, z)
        if n.endswith("_fence_gate"):
            return self.cells[x, y, z][1]["facing"] not in (side, BACK[side])
        return n.endswith(kinds)

    def _covers(self, x, y, z):
        """Whether the underside of a cell is a full face."""
        c = self.cells.get((x, y, z))
        if c is None:
            return False
        block, props = c
        return solid(block) or block.endswith("_slab") and props.get("type") != "top" or block.endswith("_stairs") and props.get("half", "bottom") == "bottom"

    def _connect(self):
        """Works out what the game computes when a player places fences, walls, panes and stairs by hand."""
        done = {}
        for (x, y, z), (block, props) in self.cells.items():
            p = dict(props)
            if block.endswith("_fence"):
                for side, (dx, dz) in SIDES.items():
                    n = self.at(x + dx, y, z + dz)
                    p[side] = str(self._firm(x, y, z, side) or bool(n) and self._gate_or(x + dx, y, z + dz, side, "_fence")).lower()
            elif block.endswith(("_pane", "_bars")):
                for side, (dx, dz) in SIDES.items():
                    n = self.at(x + dx, y, z + dz)
                    p[side] = str(self._firm(x, y, z, side) or bool(n) and n.endswith(("_pane", "_bars", "_wall"))).lower()
            elif block.endswith("_wall") and block != "wall":
                above = self.at(x, y + 1, z)
                arms = {}
                for side, (dx, dz) in SIDES.items():
                    n = self.at(x + dx, y, z + dz)
                    joined = self._firm(x, y, z, side) or bool(n) and self._gate_or(x + dx, y, z + dz, side, "_wall", "_pane", "_bars")
                    arms[side] = "none" if not joined else "tall" if self._covers(x, y + 1, z) or above and above.endswith("_wall") and self._firm(x, y + 1, z, side) else "low"
                p.update(arms)
                on = [s for s in arms if arms[s] != "none"]
                straight = len(on) == 2 and on[0] == BACK[on[1]]
                p["up"] = str(not straight or above is not None and above != AIR and not solid(above)).lower()
            elif block.endswith("_stairs"):
                p["shape"] = self._shape(x, y, z, p)
            elif block.endswith("_leaves"):
                p["persistent"] = "true"
            done[x, y, z] = (block, p)
        self.cells = done

    def _stairs(self, x, y, z):
        c = self.cells.get((x, y, z))
        return c[1] if c and c[0].endswith("_stairs") else None

    def _shape(self, x, y, z, p):
        f, half = p["facing"], p.get("half", "bottom")

        def neighbour(side):
            dx, dz = SIDES[side]
            n = self._stairs(x + dx, y, z + dz)
            return n if n and n.get("half", "bottom") == half else None

        def free(side):
            n = neighbour(side)
            return n is None or n["facing"] != f

        for side, kind in ((f, "outer"), (BACK[f], "inner")):
            n = neighbour(side)
            if n and n["facing"] not in (f, BACK[f]) and free(BACK[n["facing"]] if kind == "outer" else n["facing"]):
                return f"{kind}_{'left' if n['facing'] == LEFT[f] else 'right'}"
        return "straight"

    def height(self):
        return max(y for _, y, _ in self.cells) + 1

    def save(self, path):
        self._connect()
        palette, blocks = {}, []
        # Bottom up, so nothing is placed before what holds it.
        for (x, y, z), (block, props) in sorted(self.cells.items(), key=lambda c: (c[0][1], c[0][2], c[0][0])):
            key = (block, tuple(sorted(props.items())))
            blocks.append((x, y, z, palette.setdefault(key, len(palette))))
        out = bytearray(b"\x0a\x00\x00")
        out += _int("DataVersion", DATA_VERSION) + _ints("size", (self.w, self.height(), self.d))
        out += b"\x09" + _name("palette") + b"\x0a" + struct.pack(">i", len(palette))
        for block, props in palette:
            out += _string("id", block if ":" in block else "minecraft:" + block)
            if props:
                out += b"\x0a" + _name("properties") + b"".join(_string(k, v) for k, v in props) + b"\x00"
            out += b"\x00"
        out += b"\x09" + _name("blocks") + b"\x0a" + struct.pack(">i", len(blocks))
        for x, y, z, s in blocks:
            out += _ints("pos", (x, y, z)) + _int("state", s) + b"\x00"
        out += b"\x09" + _name("entities") + b"\x00" + struct.pack(">i", 0) + b"\x00"
        path = Path(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        with open(path, "wb") as f, gzip.GzipFile(filename="", mode="wb", fileobj=f, mtime=0) as g:
            g.write(bytes(out))


def _name(n):
    b = n.encode()
    return struct.pack(">H", len(b)) + b


def _int(n, v):
    return b"\x03" + _name(n) + struct.pack(">i", v)


def _string(n, v):
    b = v.encode()
    return b"\x08" + _name(n) + struct.pack(">H", len(b)) + b


def _ints(n, values):
    return b"\x09" + _name(n) + b"\x03" + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)
