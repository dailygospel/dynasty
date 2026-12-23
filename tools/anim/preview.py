#!/usr/bin/env python3
"""Draws contact sheets of the animations, to judge them without starting the game.

    python3 tools/anim/preview.py OUT.png [--fp] [--side] CLIP...
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).parent))
import build  # noqa: E402
import clips  # noqa: E402
import first_person  # noqa: E402
import rig  # noqa: E402
import takes  # noqa: E402

SKIN, TUNIC, SLEEVE, HOSE, BOOT, STEEL, WOOD, GOLD = (205, 160, 125), (120, 60, 50), (140, 74, 60), (74, 68, 62), (60, 44, 34), (188, 196, 206), (122, 88, 54), (190, 150, 70)
# bone: boxes in rest coordinates (x0, y0, z0, x1, y1, z1, colour)
BODY = {
    "torso": [(-4, 12, -2, 4, 17.2, 2, HOSE)], "chest": [(-4, 17, -2, 4, 24, 2, TUNIC)],
    "head": [(-4, 24, -4, 4, 32, 4, SKIN), (-1, 26.5, 4, 1, 28.5, 5, (190, 140, 110)), (-4.2, 29, -4.2, 4.2, 32.3, 4.2, (80, 54, 34))],
    "arm_r": [(-8, 17, -2, -4, 24, 2, SLEEVE)], "forearm_r": [(-7.9, 14, -1.9, -4.1, 17.3, 1.9, SLEEVE)], "hand_r": [(-7.8, 12, -1.8, -4.2, 14.4, 1.8, SKIN)],
    "arm_l": [(4, 17, -2, 8, 24, 2, SLEEVE)], "forearm_l": [(4.1, 14, -1.9, 7.9, 17.3, 1.9, SLEEVE)], "hand_l": [(4.2, 12, -1.8, 7.8, 14.4, 1.8, SKIN)],
    "leg_r": [(-4, 6, -2, 0, 12, 2, HOSE)], "shin_r": [(-3.9, 1.5, -1.9, -0.1, 6.2, 1.9, BOOT)], "foot_r": [(-4, 0, -2, 0, 2, 3, BOOT)],
    "leg_l": [(0, 6, -2, 4, 12, 2, HOSE)], "shin_l": [(0.1, 1.5, -1.9, 3.9, 6.2, 1.9, BOOT)], "foot_l": [(0, 0, -2, 4, 2, 3, BOOT)],
}


def held(kind):
    # in fist space: +Z out of the fist, knuckles -Y
    if kind == "sword":
        return {"hand_r": [(-0.5, -0.6, -2.5, 0.5, 0.6, 2.4, WOOD), (-0.6, -2.4, 2.4, 0.6, 2.4, 3.2, GOLD), (-0.25, -1.1, 3.2, 0.25, 1.1, 19, STEEL)]}
    if kind == "great":
        return {"hand_r": [(-0.5, -0.6, -5.5, 0.5, 0.6, 2.4, WOOD), (-0.6, -3.4, 2.4, 0.6, 3.4, 3.3, GOLD), (-0.3, -1.4, 3.3, 0.3, 1.4, 27, STEEL)]}
    if kind == "spear":
        return {"hand_r": [(-0.45, -0.45, -12, 0.45, 0.45, 23, WOOD), (-0.3, -1.1, 23, 0.3, 1.1, 28, STEEL)]}
    if kind == "lance":
        return {"hand_r": [(-0.55, -0.55, -12, 0.55, 0.55, 43, WOOD), (-1.2, -1.2, 2.2, 1.2, 1.2, 3.4, STEEL), (-0.3, -0.8, 43, 0.3, 0.8, 47, STEEL)]}
    if kind == "bow":
        return {"hand_l": [(-0.5, -0.8, -3, 0.5, 0.8, 3, WOOD), (-0.4, 0, 3, 0.4, 1, 9, WOOD), (-0.4, 0, -9, 0.4, 1, -3, WOOD), (-0.4, 1, 9, 0.4, 3, 12, WOOD), (-0.4, 1, -12, 0.4, 3, -9, WOOD)]}
    return {}


SHIELD = {"hand_l": [(-6, -3.2, -6.5, 6, -2.2, 6.5, WOOD), (-1.6, -4.2, -1.6, 1.6, -3.2, 1.6, STEEL)]}


def quads(pose, kind, shield, only=None):
    out = []
    def add(m, o, b):
        x0, y0, z0, x1, y1, z1, col = b
        p = np.array([[x, y, z] for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)], float)
        w = (m @ (p - o).T).T
        for idx, n in (((0, 1, 3, 2), (-1, 0, 0)), ((4, 6, 7, 5), (1, 0, 0)), ((0, 4, 5, 1), (0, -1, 0)), ((2, 3, 7, 6), (0, 1, 0)),
                       ((0, 2, 6, 4), (0, 0, -1)), ((1, 5, 7, 3), (0, 0, 1))):
            out.append((w[list(idx)], m @ np.array(n, float), col))
    for bone, boxes in BODY.items():
        if only and bone not in only:
            continue
        start = len(out)
        for b in boxes:
            add(pose.turn[bone], rig.PIVOT[bone], b)
        for i in range(start, len(out)):
            out[i] = (out[i][0] + pose.at[bone], out[i][1], out[i][2])
    for bone, boxes in {**held(kind)}.items():
        start = len(out)
        for b in boxes:
            add(pose.turn[bone], np.zeros(3), b)
        for i in range(start, len(out)):
            out[i] = (out[i][0] + pose.at[bone], out[i][1], out[i][2])
    if shield:
        start = len(out)
        for b in SHIELD["hand_l"]:
            add(pose.turn["hand_l"], np.zeros(3), b)
        for i in range(start, len(out)):
            out[i] = (out[i][0] + pose.at["hand_l"], out[i][1], out[i][2])
    return out


# What a rider sits on, to see whether the legs go around it.
BARREL = [(-5.3, 2.5, -13, 5.3, 12.9, 13, (120, 86, 60))]
LIGHT = rig.unit(np.array([0.4, 1.0, 0.7]))


def draw(faces, eye, target, fov, size, bg):
    im = Image.new("RGB", size, bg)
    d = ImageDraw.Draw(im)
    f = rig.unit(target - eye)
    r = rig.unit(np.cross(f, np.array([0, 1.0, 0])))
    u = np.cross(r, f)
    k = size[1] / 2 / math.tan(math.radians(fov / 2))
    todo = []
    for pts, n, col in faces:
        if np.dot(n, pts.mean(0) - eye) >= 0:
            continue
        rel = pts - eye
        z = rel @ f
        if z.min() < 0.6:
            z = np.maximum(z, 0.6)
        xy = [(size[0] / 2 + k * a / c, size[1] / 2 - k * b / c) for a, b, c in zip(rel @ r, rel @ u, z)]
        s = 0.62 + 0.38 * max(0, float(np.dot(n, LIGHT)))
        todo.append((-float(np.linalg.norm(rel.mean(0))), xy, tuple(int(c * s) for c in col)))
    for _, xy, c in sorted(todo, key=lambda e: e[0]):
        d.polygon(xy, fill=c, outline=tuple(int(v * 0.75) for v in c))
    return im


EYE = np.array([0, 27.4, 0.0])  # through the fighter's own eyes
FP_SHIFT = np.array(first_person.SHIFT, float) if hasattr(first_person, "SHIFT") else np.zeros(3)


def sheet(names, fp, side, frames=12):
    w, h = (300, 200) if fp else (190, 210)
    im = Image.new("RGB", (w * frames, h * len(names)), (30, 30, 34))
    for row, name in enumerate(names):
        t = build.Plain(first_person.CLIPS[name] if fp else takes.TAKES.get(name) or clips.CLIPS[name])
        kind = "spear" if "spear" in name else "lance" if "lance" in name or "couched" in name else "great" if "two_handed" in name else "bow" if "bow" in name else "sword" if name.startswith(("ride_o", "stance_o", "attack", "block", "cast", "dodge")) else ""
        for i in range(frames):
            sec = t.length * i / (frames - 1)
            p = t.pose(sec)
            faces = quads(p, kind, kind in ("sword", "spear") and "carry" not in name, ("arm_r", "forearm_r", "hand_r", "arm_l", "forearm_l", "hand_l") if fp else None)
            if name.startswith("ride"):
                x0, y0, z0, x1, y1, z1, col = BARREL[0]
                faces += [(np.array(q, float), np.array(n, float), col) for q, n in (
                    ([(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], (0, 1, 0)), ([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (-1, 0, 0)),
                    ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1)))]
            m = t.marks or {}
            hot = "active_start" in m and m["active_start"] - 1e-6 <= sec <= m["active_end"] + 1e-6
            bg = (96, 60, 56) if hot else (58, 66, 74)
            if fp:
                faces = [(q + FP_SHIFT, n, c) for q, n, c in faces]
                cell = draw(faces, EYE, EYE + np.array([0, 0, 10.0]), 70, (w, h), bg)
            else:
                eye = np.array([-34, 26, 44.0]) if not side else np.array([-56, 20, 4.0])
                cell = draw(faces, eye, np.array([0, 15, 3.0]), 42, (w, h), bg)
            ImageDraw.Draw(cell).text((4, 3), f"{name} {sec:.2f}", fill=(255, 255, 255))
            im.paste(cell, (i * w, row * h))
    return im


if __name__ == "__main__":
    args = sys.argv[2:]
    names = [a for a in args if not a.startswith("--")]
    sheet(names, "--fp" in args, "--side" in args).save(sys.argv[1])
