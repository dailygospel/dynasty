"""Boxes with painted sides, packed onto one sheet, and a small renderer to look at them without the game.

Body space: X to the figure's left, Y up, Z ahead. Sides are named as Minecraft names them for a model that looks north:
north is the front.
"""
import json
import math

import numpy as np
from PIL import Image

SIDES = {"north": (0, 0, 1), "south": (0, 0, -1), "east": (-1, 0, 0), "west": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}


class Box:
    """A box from lo to hi. `turn` is (degrees about x, y, z) around `pivot`."""

    def __init__(self, lo, hi, paint, turn=None, pivot=None, grow=0.0, skip=()):
        self.lo, self.hi = np.array(lo, float), np.array(hi, float)
        self.paint, self.turn, self.grow, self.skip = paint, turn, grow, set(skip)
        self.pivot = np.array(pivot, float) if pivot is not None else (self.lo + self.hi) / 2

    def size(self, side):
        d = self.hi - self.lo
        return {"north": (d[0], d[1]), "south": (d[0], d[1]), "east": (d[2], d[1]), "west": (d[2], d[1]), "up": (d[0], d[2]), "down": (d[0], d[2])}[side]

    def corner(self, side):
        """Upper left corner as seen from outside, and the steps to the right and down. Unturned, not grown."""
        (x0, y0, z0), (x1, y1, z1) = self.lo, self.hi
        # The figure faces the viewer on the north side, so its right (x0) is on the viewer's left.
        return {
            "north": ((x0, y1, z1), (1, 0, 0), (0, -1, 0)), "south": ((x1, y1, z0), (-1, 0, 0), (0, -1, 0)),
            "east": ((x0, y1, z0), (0, 0, 1), (0, -1, 0)), "west": ((x1, y1, z1), (0, 0, -1), (0, -1, 0)),
            "up": ((x0, y1, z0), (1, 0, 0), (0, 0, 1)), "down": ((x0, y0, z0), (1, 0, 0), (0, 0, 1)),
        }[side]

    def matrix(self):
        if not self.turn:
            return np.eye(3)
        a, b, c = (math.radians(v) for v in self.turn)
        rx = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
        ry = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
        rz = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
        return rz @ ry @ rx


def texels(box, side, per_unit):
    """Paints one side: a picture as seen from outside."""
    w, h = box.size(side)
    nw, nh = max(1, round(w * per_unit)), max(1, round(h * per_unit))
    o, r, d = (np.array(v, float) for v in box.corner(side))
    s = (np.arange(nw) + 0.5) / nw * w
    t = (np.arange(nh) + 0.5) / nh * h
    p = o + s[None, :, None] * r + t[:, None, None] * d
    # A hair inside, so that points on the box's own edge count as part of it.
    p = p - np.array(SIDES[side], float) * 1e-3
    return np.clip(box.paint(p, side, box), 0, 255).astype(np.uint8)


class Sheet:
    """Packs pictures in rows, tallest first."""

    def __init__(self, width, height):
        self.width, self.height, self.items = width, height, []

    def add(self, w, h):
        self.items.append((w, h))
        return len(self.items) - 1

    def pack(self):
        spots, shelves, y = {}, [], 0
        for i in sorted(range(len(self.items)), key=lambda i: (-self.items[i][1], -self.items[i][0])):
            w, h = self.items[i]
            for s in shelves:
                if s[1] >= h and s[2] + w <= self.width:
                    spots[i] = (s[2], s[0])
                    s[2] += w
                    break
            else:
                shelves.append([y, h, w])
                spots[i] = (0, y)
                y += h
        if y > self.height:
            raise ValueError(f"sheet {self.width}x{self.height} is too small: {y} rows needed")
        return spots, y


def draw(parts, picture, size=(400, 500), yaw=30, pitch=10, zoom=11, centre=(0, 16, 0), back=(70, 78, 86), light=(-0.4, 0.8, 0.9)):
    """Renders [(box, 3x3 turn, offset, {side: (u, v, w, h)})] without perspective, nearest texel first."""
    w, h = size
    out = np.empty((h, w, 3), np.uint8)
    out[:] = back
    depth = np.full((h, w), -1e9)
    a, b = math.radians(yaw), math.radians(pitch)
    # View axes: the viewer stands ahead of the figure (+Z).
    ahead = np.array([math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b)])
    right = np.array([math.cos(a), 0, -math.sin(a)])
    up = np.cross(ahead, right)
    lamp = np.array(light, float)
    lamp /= np.linalg.norm(lamp)
    lamp = lamp[0] * right + lamp[1] * up + lamp[2] * ahead
    centre = np.array(centre, float)
    for box, m, at, uv in parts:
        full = m @ box.matrix()
        for side, (u, v, tw, th) in uv.items():
            n = full @ np.array(SIDES[side], float)
            if n @ ahead <= 1e-6:
                continue
            o, r, d = (np.array(x, float) for x in box.corner(side))
            sw, sh = box.size(side)
            g = box.grow
            o = o - r * g - d * g + np.array(SIDES[side], float) * g
            sw, sh = sw + 2 * g, sh + 2 * g

            def world(p):
                return m @ (box.matrix() @ (p - box.pivot) + box.pivot) + at
            c0 = world(o) - centre
            er, ed = full @ r * sw, full @ d * sh
            ox, oy = w / 2 + zoom * (c0 @ right), h / 2 - zoom * (c0 @ up)
            ax, ay, bx, by = zoom * (er @ right), -zoom * (er @ up), zoom * (ed @ right), -zoom * (ed @ up)
            det = ax * by - ay * bx
            if abs(det) < 1e-6:
                continue
            xs, ys = [ox, ox + ax, ox + bx, ox + ax + bx], [oy, oy + ay, oy + by, oy + ay + by]
            x0, x1, y0, y1 = max(0, int(min(xs))), min(w, int(max(xs)) + 2), max(0, int(min(ys))), min(h, int(max(ys)) + 2)
            if x0 >= x1 or y0 >= y1:
                continue
            px, py = np.meshgrid(np.arange(x0, x1) + 0.5 - ox, np.arange(y0, y1) + 0.5 - oy)
            s = (px * by - py * bx) / det
            t = (py * ax - px * ay) / det
            z = c0 @ ahead + s * (er @ ahead) + t * (ed @ ahead)
            ok = (s >= 0) & (s < 1) & (t >= 0) & (t < 1) & (z > depth[y0:y1, x0:x1])
            if not ok.any():
                continue
            col = picture[v + np.minimum((t[ok] * th).astype(int), th - 1), u + np.minimum((s[ok] * tw).astype(int), tw - 1), :3]
            k = 0.62 + 0.45 * max(0, float(n @ lamp))
            out[y0:y1, x0:x1][ok] = np.minimum(255, col * k).astype(np.uint8)
            depth[y0:y1, x0:x1][ok] = z[ok]
    return Image.fromarray(out)


def dump(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def num(v):
    v = round(float(v), 4)
    return int(v) if v == int(v) else v
