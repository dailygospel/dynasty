"""Meshes for DYNASTY's people: shapes drawn through rings, skinned to the skeleton, unwrapped, painted and written for the game.

Body space, as everywhere: pixels, X to the figure's left, Y up, Z ahead. A loft is a skin over a row of rings; a ring is a
rectangle with cut corners, so that limbs taper and shoulders are round. Every corner may hang on two bones, which bends
elbows, knees and skirts without a gap. Each face gets its own patch of the texture, flat and undistorted, and a patch asks
its paint for the colour at a place on the body, so that patterns run on from face to face.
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


class Ring:
    """A cross-section: centre, half width, half depth, how much of the corners is cut off, and the bones it hangs on."""

    def __init__(self, at, a, b, cut=0.3, bones="chest", frame=None):
        self.at, self.a, self.b, self.cut = np.array(at, float), a, b, cut
        self.bones = [(bones, 1.0)] if isinstance(bones, str) else bones
        self.frame = frame

    def hung(self, p):
        """Corners of one ring may hang on different bones."""
        return self.bones(p) if callable(self.bones) else self.bones

    def corners(self, round_):
        a, b = self.a, self.b
        c = min(a, b) * self.cut * 2 if round_ else 0
        flat = [(-(a - c), b), (a - c, b), (a, b - c), (a, -(b - c)), (a - c, -b), (-(a - c), -b), (-a, -(b - c)), (-a, b - c)] if round_ else \
               [(-a, b), (a, b), (a, -b), (-a, -b)]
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

    def loft(self, rings, paint, caps=(True, True), keep=None, small=False):
        """A skin from the first ring down to the last. `keep(row, side)` leaves faces out; `small` leaves it all out far away."""
        if small and not self.detail:
            return self
        round_ = self.detail and max(r.cut for r in rings) > 0.02
        rows = [[self.vertex(p, r.hung(p)) for p in r.corners(round_)] for r in rings]
        n = len(rows[0])
        for k, (up, low) in enumerate(zip(rows, rows[1:])):
            for i in range(n):
                if keep is None or keep(k, i if round_ else 2 * i):
                    j = (i + 1) % n
                    self.face([up[i], up[j], low[j], low[i]], paint)
        for row, wanted, flip in ((rows[0], caps[0], False), (rows[-1], caps[1], True)):
            if not wanted:
                continue
            strips = [(5, 4, 3, 6), (6, 3, 2, 7), (7, 2, 1, 0)] if round_ else [(3, 2, 1, 0)]
            for s in strips:
                q = [row[i] for i in s]
                self.face(q[::-1] if flip else q, paint)
        return self

    def box(self, lo, hi, paint, bone, tilt=None, pivot=None, cut=0.0, small=False, taper=(1, 1)):
        """A block, tapered towards the top, perhaps leaning."""
        lo, hi = np.array(lo, float), np.array(hi, float)
        m = np.eye(3) if tilt is None else turn(*tilt)
        mid = (lo + hi) / 2
        pivot = mid if pivot is None else np.array(pivot, float)
        half = (hi - lo) / 2
        rings = []
        for y, k in ((hi[1], taper), (lo[1], (1, 1))):
            at = pivot + m @ (np.array([mid[0], y, mid[2]]) - pivot)
            rings.append(Ring(at, half[0] * k[0], half[2] * k[1], cut, bone, m))
        return self.loft(rings, paint, small=small)

    def lock(self, points, widths, paint, bone, depth=0.6, small=False, side=(1, 0, 0), cut=0.0):
        """A tuft: runs along the points, as wide as told, flat across `side`, and ends in a point if the last width is small. One bone (or
        share of bones) for all of it, or a list with one for every point."""
        pts = [np.array(p, float) for p in points]
        each = isinstance(bone, list) and not isinstance(bone[0], tuple)
        rings = []
        for i, p in enumerate(pts):
            along = unit(pts[max(0, i - 1)] - pts[min(len(pts) - 1, i + 1)])
            x = unit(np.array(side, float) - along * np.dot(side, along))
            z = np.cross(x, along)
            b = bone[i] if each else bone
            rings.append(Ring(p, widths[i], max(0.04, widths[i] * depth), cut, b, np.column_stack([x, along, z])))
        return self.loft(rings, paint, small=small)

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


def finish(fig, per_pixel):
    """Unwraps and paints a figure. Returns corners, texture (RGBA) and which of it glows."""
    p = fig.prepare()
    arms = [f for f in fig.faces if f.group == "arm"]
    trunk = [f for f in fig.faces if f.group != "arm" and not f.part.startswith("open")]
    shade = {"body": Shade(p, trunk), "arm": Shade(p, arms or trunk)}
    patches = []
    for f in fig.faces:
        if f.like is not None:
            continue
        q = p[f.v]
        flat = abs(f.n[1]) > 0.93
        down = np.array([0, 0, -1.0 if f.n[1] < 0 else 1.0]) if flat else np.array([0, -1.0, 0])
        down = unit(down - f.n * (down @ f.n))
        right = np.cross(down, f.n)
        s, t = q @ right, q @ down
        # Rows of texels lie at the same heights all around the body.
        k = 1.0 / per_pixel
        s0 = math.floor(s.min() / k + 1e-4) * k
        if flat:
            t0 = math.floor(t.min() / k + 1e-4) * k
        else:
            top = q[:, 1].max()
            t0 = t.min() - (math.ceil(top / k - 1e-4) * k - top) / max(0.2, -down[1])
        w = max(1, math.ceil((s.max() - s0) / k - 1e-3)) + 1
        h = max(1, math.ceil((t.max() - t0) / k - 1e-3)) + 1
        patches.append((f, q, right, down, s0, t0, w, h, (s - s0) / k, (t - t0) / k))
    width = 256 if per_pixel > 1 else 128
    spots, rows = pack([(x[6], x[7]) for x in patches], width)
    height = max(32, -(-rows // 32) * 32)
    pic = np.zeros((height, width, 4), np.uint8)
    shine = np.zeros((height, width), bool)
    for (f, q, right, down, s0, t0, w, h, us, vs), (x, y) in zip(patches, spots):
        k = 1.0 / per_pixel
        ss, tt = np.meshgrid(s0 + (np.arange(w) + 0.5) * k, t0 + (np.arange(h) + 0.5) * k)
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
        pic[y:y + h, x:x + w, :3] = np.clip(c[..., :3], 0, 255)
        pic[y:y + h, x:x + w, 3] = 255
        if c.shape[-1] == 4:
            shine[y:y + h, x:x + w] = c[..., 3] > 0
            f.glows = bool((c[..., 3] > 0).any())
        f.uv = [(x + u, y + v) for u, v in zip(us, vs)]
    for f in fig.faces:
        if f.like is not None:
            f.uv = [f.like.uv[k] for k in (1, 0, 3, 2)]
            f.glows = f.like.glows
    return p, pic, shine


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
        parts = sorted({f.part for f in fig.faces})
        data = bytearray()
        for at, bones in zip(p, fig.bones):
            bones = sorted(bones, key=lambda b: -b[1])[:3]
            total = sum(w for _, w in bones)
            bones += [(bones[0][0], 0)] * (3 - len(bones))
            data += struct.pack("<3h5B", *(round(float(v) * 256) for v in at), *(INDEX[b] for b, _ in bones), *(round(w / total * 255) for _, w in bones[1:]))
        quads = bytearray()
        for f in sorted(fig.faces, key=lambda f: parts.index(f.part)):
            quads += struct.pack("<B4H", parts.index(f.part) + 128 * f.glows, *f.v)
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


def draw(scene, size=(400, 500), yaw=30, pitch=10, zoom=11, centre=(0, 16, 0), back=(70, 78, 86), light=(-0.35, 0.85, 0.75), hidden=("open", "blink", "speak"), line=None):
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
                col = pic[np.clip(tex[:, 1].astype(int), 0, pic.shape[0] - 1), np.clip(tex[:, 0].astype(int), 0, pic.shape[1] - 1), :3]
                out[o:u, l:r][ok] = np.minimum(255, col * k).astype(np.uint8)
                depth[o:u, l:r][ok] = z[ok]
    return Image.fromarray(out)
