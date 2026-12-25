"""Meshes for DYNASTY's people: blocks, skinned to the skeleton, unwrapped, painted and written for the game.

Body space, as everywhere: pixels, X to the figure's left, Y up, Z ahead. Everybody is built the way Minecraft builds a player,
from upright blocks; nothing is round and nothing runs to a point. What bends (limbs, coats, capes) is one skin over a row of
rectangles, whose corners may hang on two bones, so that elbows and knees fold without a gap. Each face gets its own patch of
the texture with a whole number of texels to either side, and a patch asks its paint for the colour at a place on the body, so
that patterns run on from face to face.
"""
import base64
import json
import math
import struct
from pathlib import Path

import numpy as np
from PIL import Image

BONES = ["root", "hips", "torso", "chest", "neck", "head", "arm_r", "forearm_r", "hand_r", "arm_l", "forearm_l", "hand_l", "leg_r", "shin_r", "foot_r",
         "leg_l", "shin_l", "foot_l",
         # Cloth and hair that swing after the body; the game moves them.
         "cape_1", "cape_2", "cape_3", "tail_1", "tail_2"]
INDEX = {b: i for i, b in enumerate(BONES)}
FRONT, FRONT_L, LEFT, BACK_L, BACK, BACK_R, RIGHT, FRONT_R = range(8)


def unit(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def turn(x=0, y=0, z=0):
    """Degrees; first about X, then Y, then Z."""
    a, b, c = (math.radians(v) for v in (x, y, z))
    rx = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    ry = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    rz = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
    return rz @ ry @ rx


def mix(a, b, t):
    return a + (b - a) * t


def whole(v, step=0.5):
    """The nearest place on the grid that everything is built on."""
    return np.floor(np.asarray(v, float) / step + 0.5) * step


class Ring:
    """A cross-section: centre, half width, half depth, and the bones it hangs on. `split` is how far from the middle its front and
    back are divided, so that the parts can be left out or follow different legs. `cut` is no longer used: corners are square."""

    def __init__(self, at, a, b, cut=0.0, bones="chest", frame=None, split=0.0):
        self.at, self.a, self.b, self.split = np.array(at, float), a, b, split
        self.bones = [(bones, 1.0)] if isinstance(bones, str) else bones
        self.frame = frame

    def hung(self, p):
        """Corners of one ring may hang on different bones."""
        return self.bones(p) if callable(self.bones) else self.bones

    def corners(self, split):
        a, b = self.a, self.b
        h = self.split or a / 2
        flat = [(-h, b), (h, b), (a, b), (a, -b), (h, -b), (-h, -b), (-a, -b), (-a, b)] if split else [(-a, b), (a, b), (a, -b), (-a, -b)]
        if self.frame is None:
            return [self.at + [x, 0, z] for x, z in flat]
        return [self.at + self.frame @ np.array([x, 0, z], float) for x, z in flat]


class Face:
    __slots__ = ("v", "paint", "part", "like", "uv", "n", "edges", "group", "lift", "glows")

    def __init__(self, v, paint, part, group):
        self.v, self.paint, self.part, self.group, self.like, self.uv, self.lift, self.glows = v, paint, part, group, None, None, 0.0, False


class Figure:
    """What a look is made of. With detail 0 the same recipe gives the simpler mesh that is drawn far away."""

    def __init__(self, detail=1):
        self.detail = detail
        self.at, self.bones, self.faces = [], [], []
        self.part = "body"
        self.group = "body"
        self.glow = False

    # ---- shapes

    def vertex(self, p, bones):
        self.at.append(np.array(p, float))
        self.bones.append([(bones, 1.0)] if isinstance(bones, str) else list(bones))
        return len(self.at) - 1

    def face(self, v, paint):
        """Corners in the order upper left, upper right, lower right, lower left, as seen from outside."""
        f = Face(list(v), paint, self.part, self.group)
        self.faces.append(f)
        return f

    def wrap(self, rings, paint, caps=(True, True), keep=None, small=False):
        """A skin from the first ring down to the last. `keep(row, side)` leaves faces out; `small` leaves it all out far away."""
        if small and not self.detail:
            return self
        split = keep is not None or any(r.split > 0 and callable(r.bones) for r in rings)
        rows = [[self.vertex(p, r.hung(p)) for p in r.corners(split)] for r in rings]
        n = len(rows[0])
        for k, (up, low) in enumerate(zip(rows, rows[1:])):
            for i in range(n):
                if keep is None or keep(k, i if split else 2 * i):
                    j = (i + 1) % n
                    self.face([up[i], up[j], low[j], low[i]], paint)
        for row, wanted, flip in ((rows[0], caps[0], False), (rows[-1], caps[1], True)):
            if wanted:
                q = [row[i] for i in ((6, 3, 2, 7) if split else (3, 2, 1, 0))]
                self.face(q[::-1] if flip else q, paint)
        return self

    def loft(self, rings, paint, caps=(True, True), keep=None, small=False):
        """A shape given by cross-sections, built from blocks: one for every step from ring to ring."""
        steps = []
        for up, low in zip(rings, rings[1:]):
            a, b = (float(whole((p + q) / 2 + 0.05)) for p, q in ((up.a, low.a), (up.b, low.b)))
            top, end = up.at.copy(), low.at.copy()
            if up.frame is None:
                top[0::2] = end[0::2] = whole((top + end)[0::2] / 2, 0.25)
                top[1], end[1] = whole(top[1]), whole(end[1])
                if top[1] - end[1] < 0.25:
                    continue
            if steps and up.frame is None and steps[-1][1].a == a and steps[-1][1].b == b and np.allclose(steps[-1][1].at, top):
                steps[-1][1] = Ring(end, a, b, 0, low.bones)
            else:
                steps.append([Ring(at, max(0.25, a), max(0.25, b), 0, r.bones, up.frame) for at, r in ((top, up), (end, low))])
        for step in steps:
            self.wrap(step, paint, keep=keep, small=small)
        return self

    def box(self, lo, hi, paint, bone, tilt=None, pivot=None, cut=0.0, small=False, taper=None):
        """A block, perhaps leaning."""
        lo, hi = np.minimum(lo, hi).astype(float), np.maximum(lo, hi).astype(float)
        m = None if tilt is None else turn(*tilt)
        mid, half = (lo + hi) / 2, (hi - lo) / 2
        pivot = mid if pivot is None else np.array(pivot, float)
        rings = []
        for y in (hi[1], lo[1]):
            at = np.array([mid[0], y, mid[2]])
            rings.append(Ring(at if m is None else pivot + m @ (at - pivot), half[0], half[2], 0, bone, m))
        return self.wrap(rings, paint, small=small)

    def lock(self, points, widths, paint, bone, depth=0.6, small=False, side=(1, 0, 0), cut=0.0):
        """A chain of blocks along the points, as wide as told and flat across `side`. One bone (or share of bones) for all of it, or a
        list with one for every point."""
        if small and not self.detail:
            return self
        pts = [np.array(p, float) for p in points]
        each = isinstance(bone, list) and not isinstance(bone[0], tuple)
        for i, (p, q) in enumerate(zip(pts, pts[1:])):
            along = unit(p - q)
            x = unit(np.array(side, float) - along * np.dot(side, along))
            m = np.column_stack([x, along, np.cross(x, along)])
            w = max(0.25, float(whole(widths[i] + widths[i + 1], 0.25)) / 2)
            d = max(0.12, float(whole((widths[i] + widths[i + 1]) * depth, 0.25)) / 2)
            self.wrap([Ring(p, w, d, 0, bone[i] if each else bone, m), Ring(q, w, d, 0, bone[i + 1] if each else bone, m)], paint)
        return self

    def sheet(self, grid, bones, paint, back=None):
        """A cloth of one thickness: rows of points from the top down, each from the wearer's right to the left, seen from behind."""
        rows = [[self.vertex(p, b) for p, b in zip(row, bs)] for row, bs in zip(grid, bones)]
        for up, low in zip(rows, rows[1:]):
            for i in range(len(up) - 1):
                self.face([up[i + 1], up[i], low[i], low[i + 1]], paint)
                f = self.face([up[i], up[i + 1], low[i + 1], low[i]], back or paint)
                f.lift = 0.06
        return self

    def mirrored(self, build):
        """Builds something on the right and the same, mirrored, on the left; both share their paint."""
        faces, verts = len(self.faces), len(self.at)
        build()
        swap = lambda b: b[:-1] + ("l" if b.endswith("_r") else "r") if b.endswith(("_r", "_l")) else b  # noqa: E731
        copies = {}
        part = self.part
        for i in range(verts, len(self.at)):
            copies[i] = self.vertex(self.at[i] * [-1, 1, 1], [(swap(b), w) for b, w in self.bones[i]])
        for f in self.faces[faces:]:
            self.part = swap(f.part)
            g = self.face([copies[f.v[k]] for k in (1, 0, 3, 2)], f.paint)
            g.like, g.group, g.lift = f, f.group, f.lift
        self.part = part
        return self

    # ---- finishing

    def clashes(self, p):
        """Pairs of faces that lie over one another in the same plane and would flicker in the game."""
        planes = {}
        for f in self.faces:
            q = p[f.v]
            n = unit(np.cross(q[2] - q[0], q[1] - q[3]))
            if not f.part.startswith(("blink", "speak", "ghost")):
                planes.setdefault(tuple((np.round(n, 2) + 0.0).tolist()), []).append((float(q.mean(axis=0) @ n), q, f, n))
        for n, many in planes.items():
            axes = [i for i in range(3) if i != int(np.argmax(np.abs(n)))]
            many.sort(key=lambda m: m[0])
            for i, (d, a, f, _) in enumerate(many):
                for e, b, g, way in many[i + 1:]:
                    if e - d > 0.025:
                        break
                    size = [min(a[:, k].max(), b[:, k].max()) - max(a[:, k].min(), b[:, k].min()) for k in axes]
                    if min(size) > 0.1 and f.paint is not g.paint:
                        yield f, g, way

    def settle(self):
        """Moves faces that would flicker apart by a hair, the one put on later outwards."""
        order = {id(f): i for i, f in enumerate(self.faces)}
        for _ in range(12):
            p = np.array(self.at)
            pushed = {}
            for f, g, way in self.clashes(p):
                later = f if order[id(f)] > order[id(g)] else g
                pushed[id(later)] = (later, way)
            if not pushed:
                break
            for f, way in pushed.values():
                for i in f.v:
                    self.at[i] = p[i] + way * 0.04
        return self.prepare()

    def prepare(self):
        p = np.array(self.at)
        for f in self.faces:
            a, b, c, d = (p[i] for i in f.v)
            f.n = unit(np.cross(c - a, b - d))
            f.edges = [0.0] * 4
        beside = {}
        for f in self.faces:
            for k in range(4):
                i, j = f.v[k], f.v[(k + 1) % 4]
                beside.setdefault((min(i, j), max(i, j)), []).append((f, k))
        for shared in beside.values():
            if len(shared) == 2:
                (f, k), (g, l) = shared
                middle = p[g.v].mean(axis=0) - p[f.v].mean(axis=0)
                sharp = 1 - float(f.n @ g.n)
                if middle @ f.n < 0 and sharp > 0.12:
                    f.edges[k] = g.edges[l] = min(1.0, 0.45 + sharp)
            elif len(shared) == 1:
                shared[0][0].edges[shared[0][1]] = 0.6
        return p


class Shade:
    """How much of the light every place on a figure gets: the body is filled into a grid, which is then blurred."""
    CELL = 0.5
    REACH = (1.0, 2.0, 3.6)

    def __init__(self, p, faces):
        lo, hi = p.min(axis=0) - 6, p.max(axis=0) + 6
        self.lo = lo
        self.shape = tuple(int(v) + 1 for v in np.ceil((hi - lo) / self.CELL))
        solid = np.zeros(self.shape, bool)
        for f in faces:
            a, b, c, d = (p[i] for i in f.v)
            m = int(max(np.linalg.norm(b - a), np.linalg.norm(c - d), np.linalg.norm(d - a), np.linalg.norm(c - b)) / (self.CELL * 0.7)) + 2
            s = np.linspace(0, 1, m)
            u, v = np.meshgrid(s, s)
            q = a + (b - a) * u[..., None] * (1 - v[..., None]) + (d - a) * v[..., None] + (c - d) * (u * v)[..., None]
            i = np.floor((q - lo) / self.CELL).astype(int)
            solid[i[..., 0], i[..., 1], i[..., 2]] = True
        # Whatever the air cannot reach is inside.
        air = np.zeros(self.shape, bool)
        air[0] = air[-1] = air[:, :, 0] = air[:, :, -1] = air[:, 0] = air[:, -1] = True
        while True:
            more = air.copy()
            for axis in range(3):
                for by in (1, -1):
                    more |= np.roll(air, by, axis)
            more &= ~solid
            if (more == air).all():
                break
            air = more
        self.blurs = [self.blur((~air).astype(np.float32), r) for r in self.REACH]

    def blur(self, v, r):
        k = max(1, round(r / self.CELL * 0.8))
        for axis in range(3):
            for _ in range(2):
                c = np.cumsum(np.concatenate([np.zeros_like(np.take(v, [0], axis)), v], axis), axis)
                n = v.shape[axis]
                hi, lo = np.minimum(np.arange(n) + k + 1, n), np.maximum(np.arange(n) - k, 0)
                shape = [1, 1, 1]
                shape[axis] = n
                v = (np.take(c, hi, axis) - np.take(c, lo, axis)) / (2 * k + 1)
        return v

    def at(self, q, n):
        out = np.zeros(q.shape[:-1])
        for r, grid, w in zip(self.REACH, self.blurs, (0.35, 0.35, 0.3)):
            i = np.clip(((q + n * r * 1.15 - self.lo) / self.CELL).astype(int), 0, np.array(self.shape) - 1)
            v = grid[i[..., 0], i[..., 1], i[..., 2]]
            out += w * np.clip((v - 0.13) / 0.6, 0, 1)
        return out


class Spot:
    """What a paint may want to know about the places it is asked for."""
    __slots__ = ("n", "dark", "edge", "face", "fine")

    def __init__(self, n, dark, edge, face, fine):
        self.n, self.dark, self.edge, self.face, self.fine = n, dark, edge, face, fine


def texels(lo, hi, per_pixel):
    """How many texels lie between two edges, and the places they stand for. A layer that stands off the body has as many as the body
    beneath it, only wider ones, as in Minecraft; the places keep to the grid that patterns are drawn on."""
    k, long = 1.0 / per_pixel, hi - lo
    on = [abs(v / k - round(v / k)) < 0.02 for v in (lo, hi)]
    n = max(1, int(round(long / k + 1e-3)))
    if on[0] or on[1] or n < 5:
        start = lo if on[0] else hi - n * k if on[1] else (lo + hi - n * k) / 2
    else:
        n = 2 * int(round(long / k / 2))
        start = (lo + hi - n * k) / 2
    return n, start + (np.arange(n) + 0.5) * k


def finish(fig, per_pixel, twin=None, marked=None, width=None):
    """Unwraps and paints a figure. Returns corners, texture (RGBA) and which of it glows.

    Whatever is in the part "ghost" only throws its shadow. With a `twin`, the same figure made while `marked(True)` was in force,
    a picture of the dyes comes fourth: light, share and slot of every texel that gets its colour later."""
    p = fig.settle()
    arms = [f for f in fig.faces if f.group == "arm"]
    trunk = [f for f in fig.faces if f.group != "arm" and not f.part.startswith("open")]
    shade = {"body": Shade(p, trunk), "arm": Shade(p, arms or trunk)}
    patches = []
    for f in fig.faces:
        if f.like is not None or f.part == "ghost":
            continue
        q = p[f.v]
        flat = abs(f.n[1]) > 0.93
        down = np.array([0, 0, -1.0 if f.n[1] < 0 else 1.0]) if flat else np.array([0, -1.0, 0])
        down = unit(down - f.n * (down @ f.n))
        right = np.cross(down, f.n)
        s, t = q @ right, q @ down
        (w, across), (h, along) = (texels(float(v.min()), float(v.max()), per_pixel) for v in (s, t))
        patches.append((f, q, right, down, s, t, w, h, across, along))
    width = width or (256 if per_pixel > 1 else 128)
    spots, rows = pack([(x[6], x[7]) for x in patches], width)
    height = max(32, -(-rows // 32) * 32) if twin is None else max(8, -(-rows // 8) * 8)
    pic = np.zeros((height, width, 4), np.uint8)
    dyes, again = np.zeros((height, width, 4), np.uint8), []
    paints = {id(f): g.paint for f, g in zip(fig.faces, twin.faces)} if twin else {}
    shine = np.zeros((height, width), bool)
    for (f, q, right, down, s, t, w, h, across, along), (x, y) in zip(patches, spots):
        k = 1.0 / per_pixel
        wide, high = max(1e-6, s.max() - s.min()), max(1e-6, t.max() - t.min())
        ss, tt = np.meshgrid(across, along)
        at = f.n * (q.mean(axis=0) @ f.n) + ss[..., None] * right + tt[..., None] * down
        edge = np.zeros(at.shape[:-1])
        for i in range(4):
            if f.edges[i] > 0:
                a, b = q[i], q[(i + 1) % 4]
                along = unit(b - a)
                away = np.linalg.norm((at - a) - ((at - a) @ along)[..., None] * along, axis=-1)
                edge = np.maximum(edge, np.where(away < 0.55, f.edges[i], 0))
        dark = shade[f.group if f.group in shade else "body"].at(at, f.n)
        if f.group == "arm":
            dark = np.maximum(dark, 0.3 * shade["body"].at(at, f.n))
        c = f.paint(at, Spot(f.n, dark, edge, f, k))
        if twin:
            again.append((paints[id(f)], at, Spot(f.n, dark, edge, f, k), c, slice(y, y + h), slice(x, x + w)))
        # What a paint leaves out is a hole.
        there = ~np.isnan(c[..., 0])
        pic[y:y + h, x:x + w, :3] = np.clip(np.nan_to_num(c[..., :3]), 0, 255)
        pic[y:y + h, x:x + w, 3] = there * 255
        if c.shape[-1] == 4:
            shine[y:y + h, x:x + w] = there & (c[..., 3] > 0)
            f.glows = bool((c[..., 3] > 0).any())
        inside = 1 / 32
        f.uv = [(x + inside + u * (w - 2 * inside), y + inside + v * (h - 2 * inside)) for u, v in zip((s - s.min()) / wide, (t - t.min()) / high)]
    for f in fig.faces:
        if f.like is not None:
            f.uv = [f.like.uv[k] for k in (1, 0, 3, 2)] if f.like.uv else None
            f.glows = f.like.glows
    if twin is None:
        return p, pic, shine
    marked(True)
    for paint, at, spot, c, ys, xs in again:
        d = np.nan_to_num((paint(at, spot) - c)[..., :3]) / 1000
        there = d[..., 1] > 0.02
        share = np.where(there, d[..., 1], 1)
        slot = d[..., 2] / share
        if there.any() and np.abs(slot - np.round(slot))[there].max() > 0.02:
            raise ValueError(f"two dyes mixed on a {spot.face.part} at {at[there][0]}")
        dyes[ys, xs] = np.dstack([np.clip(np.round(d[..., 0] / share * 255), 0, 255), np.clip(np.round(share * 127), 0, 255), np.round(slot), np.full(there.shape, 255)]) * there[..., None]
    marked(False)
    return p, pic, shine, dyes


def pack(sizes, width):
    spots, shelves, y = [None] * len(sizes), [], 0
    for i in sorted(range(len(sizes)), key=lambda i: (-sizes[i][1], -sizes[i][0])):
        w, h = sizes[i]
        for s in shelves:
            if s[1] >= h and s[2] + w <= width:
                spots[i] = (s[2], s[0])
                s[2] += w
                break
        else:
            shelves.append([y, h, w])
            spots[i] = (0, y)
            y += h
    return spots, y


# ---- for the game

def write(path, meshes):
    """All meshes of a look in one file, finest first. Numbers are packed; see PersonMesh.java for the layout."""
    out = []
    for fig, p, size in meshes:
        faces = [f for f in fig.faces if f.part != "ghost"]
        parts = sorted({f.part for f in faces})
        used = sorted({i for f in faces for i in f.v})
        place = {i: k for k, i in enumerate(used)}
        data = bytearray()
        for at, bones in ((p[i], fig.bones[i]) for i in used):
            bones = sorted(bones, key=lambda b: -b[1])[:3]
            total = sum(w for _, w in bones)
            bones += [(bones[0][0], 0)] * (3 - len(bones))
            data += struct.pack("<3h5B", *(round(float(v) * 256) for v in at), *(INDEX[b] for b, _ in bones), *(round(w / total * 255) for _, w in bones[1:]))
        quads = bytearray()
        for f in sorted(faces, key=lambda f: parts.index(f.part)):
            quads += struct.pack("<B4H", parts.index(f.part) + 128 * f.glows, *(place[i] for i in f.v))
            for u, v in f.uv:
                quads += struct.pack("<2H", round(min(max(u, 0), size[0]) * 64), round(min(max(v, 0), size[1]) * 64))
        out.append({"texture": list(size), "parts": parts, "corners": base64.b64encode(bytes(data)).decode(), "faces": base64.b64encode(bytes(quads)).decode()})
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"bones": BONES, "meshes": out}, separators=(",", ":")) + "\n")


# ---- to look at without the game

def skin(fig, p, bones):
    """Moves the corners. `bones` gives (turn, place, pivot at rest) by name; bones it leaves out stay with the chest or head."""
    out = np.empty_like(p)
    for i, at in enumerate(p):
        total = np.zeros(3)
        weight = 0
        for b, w in fig.bones[i]:
            m, o, rest = bones[b] if b in bones else bones["head" if b.startswith("tail") else "chest"]
            total += w * (o + m @ (at - rest))
            weight += w
        out[i] = total / weight
    return out


def draw(scene, size=(400, 500), yaw=30, pitch=10, zoom=11, centre=(0, 16, 0), back=(70, 78, 86), light=(-0.35, 0.85, 0.75), hidden=("open", "blink", "speak", "ghost"), line=None):
    """Renders [(corners, faces, picture)] without perspective."""
    w, h = size
    out = np.empty((h, w, 3), np.uint8)
    out[:] = back
    depth = np.full((h, w), -1e9)
    a, b = math.radians(yaw), math.radians(pitch)
    ahead = np.array([math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b)])
    right = np.array([math.cos(a), 0, -math.sin(a)])
    up = np.cross(ahead, right)
    lamp = unit(np.array(light, float))
    lamp = lamp[0] * right + lamp[1] * up + lamp[2] * ahead
    centre = np.array(centre, float)
    view = np.stack([right * zoom, -up * zoom, ahead])
    for p, faces, pic in scene:
        q = (p - centre) @ view.T + [w / 2, h / 2, 0]
        for f in faces:
            if f.part.startswith(hidden):
                continue
            c = q[f.v]
            n = np.cross(p[f.v[2]] - p[f.v[0]], p[f.v[1]] - p[f.v[3]])
            if n @ ahead <= 0:
                continue
            k = 0.66 + 0.4 * max(0.0, float(unit(n) @ lamp))
            uv = np.array(f.uv)
            for t in ((0, 1, 2), (0, 2, 3)):
                (x0, y0, z0), (x1, y1, z1), (x2, y2, z2) = c[list(t)]
                det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
                if abs(det) < 1e-6:
                    continue
                l, r = max(0, int(min(x0, x1, x2))), min(w, int(max(x0, x1, x2)) + 2)
                o, u = max(0, int(min(y0, y1, y2))), min(h, int(max(y0, y1, y2)) + 2)
                if l >= r or o >= u:
                    continue
                px, py = np.meshgrid(np.arange(l, r) + 0.5 - x0, np.arange(o, u) + 0.5 - y0)
                s = (px * (y2 - y0) - py * (x2 - x0)) / det
                v = (py * (x1 - x0) - px * (y1 - y0)) / det
                z = z0 + s * (z1 - z0) + v * (z2 - z0) + f.lift * 0
                ok = (s >= -1e-6) & (v >= -1e-6) & (s + v <= 1 + 1e-6) & (z > depth[o:u, l:r])
                if not ok.any():
                    continue
                tex = uv[t[0]] + s[ok][:, None] * (uv[t[1]] - uv[t[0]]) + v[ok][:, None] * (uv[t[2]] - uv[t[0]])
                col = pic[np.clip(tex[:, 1].astype(int), 0, pic.shape[0] - 1), np.clip(tex[:, 0].astype(int), 0, pic.shape[1] - 1)]
                ok[ok] = there = col[:, 3] > 0
                out[o:u, l:r][ok] = np.minimum(255, col[there, :3] * k).astype(np.uint8)
                depth[o:u, l:r][ok] = z[ok]
    return Image.fromarray(out)
