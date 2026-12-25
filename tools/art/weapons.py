#!/usr/bin/env python3
"""Builds DYNASTY's weapons and shields, drawn in pixels.py, as item models.

    python3 tools/art/weapons.py [preview.png]

Measures are blocks as seen in the hand of a player: the grip is the origin, a blade points up (+Y) and cuts towards the
knuckles, which here is ahead (+Z; the game's item space has it at -Z). A bow stands upright with the archer behind it.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import pixels  # noqa: E402
from model import SIDES, Box, Sheet, draw, dump, num, texels  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
DENSITY = 16          # texels per block, Minecraft's own
SCALE = 8             # units of the item model per block; the display doubles it, because models end at 24 units from the grip
ZOOM = 1              # of the preview


CLEAR_OF_THE_ARM = 0.075


def held_out(parts):
    """Lays the back of a shield against the fist, so that neither knuckles nor sleeve come through its face; its straps reach back into the hand."""
    for p in parts:
        strap = p.lo[2] < 0.05
        for v in (p.lo, p.hi, p.pivot):
            v[2] += CLEAR_OF_THE_ARM
        if strap:
            p.lo[2] = 0
    return parts


MADE, ICONS = pixels.everything()
# What is made of light.
GLOWING = {"bound_blade"}
WEAPONS = {name: (held_out(parts), "shield") if "shield" in name else (parts, "blade") for name, parts in MADE.items()}
# Item space looks from the figure's side: X and Z both turn round.
TURN = {"north": "north", "south": "south", "east": "west", "west": "east", "up": "up", "down": "down"}


def euler(m):
    """Angles of Minecraft's display transform (turns about z, then y, then x) for a matrix."""
    y = math.asin(max(-1, min(1, m[0, 2])))
    return [num(math.degrees(v)) for v in (math.atan2(-m[1, 2], m[2, 2]), y, math.atan2(-m[0, 1], m[0, 0]))]


def display(parts, kind):
    pts = np.array([q.matrix() @ (np.array([x, y, z]) - q.pivot) + q.pivot for q in parts for x in (q.lo[0], q.hi[0]) for y in (q.lo[1], q.hi[1]) for z in (q.lo[2], q.hi[2])])
    pts = pts * [-1, 1, -1]
    if kind == "shield":
        a, t = math.radians(180 + 24), math.radians(12)
        m = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
        m = np.array([[1, 0, 0], [0, math.cos(t), -math.sin(t)], [0, math.sin(t), math.cos(t)]]) @ m
    else:
        # The flat towards the viewer, the point up to the right.
        c = math.radians(-45)
        m = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]) @ np.array([[0, 0, 1], [0, 1, 0], [-1, 0, 0]])
    seen = pts @ m.T
    lo, hi = seen.min(0), seen.max(0)
    k = 15.6 / max(hi[0] - lo[0], hi[1] - lo[1]) / SCALE
    mid = (lo + hi) / 2 * k * SCALE
    gui = {"rotation": euler(m), "translation": [num(-mid[0]), num(-mid[1]), 0], "scale": [num(k)] * 3}
    held = {"scale": [16 / SCALE] * 3}
    flat = {"rotation": gui["rotation"], "translation": [num(-mid[0] * 0.75), num(-mid[1] * 0.75), 0], "scale": [num(k * 0.75)] * 3}
    return {"thirdperson_righthand": held, "thirdperson_lefthand": held, "firstperson_righthand": held, "firstperson_lefthand": held,
            "gui": gui, "ground": {"rotation": [90, 0, 0], "scale": [1.4] * 3}, "fixed": flat, "head": {"scale": [0, 0, 0]}}


def build(name, parts, kind):
    sheet, painted = None, []
    for q in parts:
        faces = {}
        for side in SIDES:
            if side not in q.skip:
                faces[side] = texels(q, side, DENSITY)
        painted.append(faces)
    for w, h in ((32, 32), (64, 32), (64, 64), (128, 64), (128, 128), (256, 128), (256, 256)):
        sheet = Sheet(w, h)
        # Equal sides share their place on the sheet.
        keys, index = {}, []
        for faces in painted:
            row = {}
            for side, im in faces.items():
                key = (im.shape, im.tobytes())
                if key not in keys:
                    keys[key] = (sheet.add(im.shape[1], im.shape[0]), im)
                row[side] = keys[key][0]
            index.append(row)
        try:
            spots, _ = sheet.pack()
            break
        except ValueError:
            continue
    pic = np.zeros((sheet.height, sheet.width, 4), np.uint8)
    for i, im in keys.values():
        u, v = spots[i]
        pic[v:v + im.shape[0], u:u + im.shape[1], :3] = im
        pic[v:v + im.shape[0], u:u + im.shape[1], 3] = 255
    elements, seen = [], []
    for q, row, faces in zip(parts, index, painted):
        lo, hi = [8 - q.hi[0] * SCALE, 8 + q.lo[1] * SCALE, 8 - q.hi[2] * SCALE], [8 - q.lo[0] * SCALE, 8 + q.hi[1] * SCALE, 8 - q.lo[2] * SCALE]
        e = {"from": [num(v) for v in lo], "to": [num(v) for v in hi]}
        if q.turn:
            e["rotation"] = {"origin": [num(8 - q.pivot[0] * SCALE), num(8 + q.pivot[1] * SCALE), num(8 - q.pivot[2] * SCALE)], "axis": "x", "angle": num(-q.turn[0])}
        e["faces"] = {}
        uv = {}
        for side, i in row.items():
            u, v = spots[i]
            h, w = faces[side].shape[:2]
            uv[side] = (u, v, w, h)
            box = [u * 16 / sheet.width, v * 16 / sheet.height, (u + w) * 16 / sheet.width, (v + h) * 16 / sheet.height]
            e["faces"][TURN[side]] = {"uv": [num(c) for c in box], "texture": "#0"}
        if name in GLOWING:
            e["light_emission"] = 15
            e["shade"] = False
        elements.append(e)
        seen.append((q, np.eye(3), np.zeros(3), uv))
    path = OUT / f"textures/item/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(pic).save(path)
    dump(OUT / f"models/item/{name}.json", {"textures": {"0": f"dynasty:item/{name}", "particle": f"dynasty:item/{name}"}, "display": display(parts, kind), "elements": elements})
    return seen, pic


def look(name, make=""):
    """What an item is drawn with; a bow bends as it is drawn."""
    model = {"type": "minecraft:model", "model": f"dynasty:item/{name}{make}"}
    if name == "hunting_bow":
        model = {"type": "minecraft:range_dispatch", "property": "dynasty:draw", "fallback": model, "entries": [
            {"threshold": num((i - 0.5) / pixels.BENDS), "model": {"type": "minecraft:model", "model": f"dynasty:item/{name}_{i}{make}"}} for i in range(1, pixels.BENDS + 1)]}
    if f"{name}{make}" in ICONS:
        flat = {"type": "minecraft:model", "model": f"dynasty:item/{name}{make}_icon"}
        model = {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": flat}], "fallback": model}
    return model


def graded(plain, better):
    """Superb and Masterwork pieces show it."""
    return {"type": "minecraft:range_dispatch", "property": "dynasty:grade", "fallback": plain, "entries": [{"threshold": 2, "model": better}]}


def main():
    shots = []
    for name, (parts, kind) in WEAPONS.items():
        seen, pic = build(name, parts, kind)
        if name in ICONS:
            Image.fromarray(ICONS[name]).save(OUT / f"textures/item/{name}_icon.png")
            dump(OUT / f"models/item/{name}_icon.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dynasty:item/{name}_icon"}})
        if f"{name}_rich" in WEAPONS and not name[-1].isdigit():
            dump(OUT / f"items/{name}.json", {"model": graded(look(name), look(name, "_rich"))})
        elif name in ("hunting_arrow", "bound_blade"):
            dump(OUT / f"items/{name}.json", {"model": look(name)})
        if len(sys.argv) > 1:
            kw = dict(size=(230 * ZOOM, 420 * ZOOM), zoom=200 * ZOOM, back=(92, 98, 104))
            if kind == "shield":
                shots += [draw(seen, pic, yaw=25, centre=(0, 0, 0), **kw), draw(seen, pic, yaw=200, centre=(0, 0, 0), **kw)]
            else:
                shots.append(draw(seen, pic, yaw=68, pitch=8, centre=(0, 0.55 if "bow" not in name and "arrow" not in name else 0, -0.1), **kw))
    if shots:
        im = Image.new("RGB", (sum(s.width for s in shots), 420 * ZOOM))
        x = 0
        for s in shots:
            im.paste(s, (x, 0))
            x += s.width
        im.save(sys.argv[1])
    # Twisted fibres, for the string that Bowstring.java draws.
    cord = np.array([[pixels.STRING["s"] if (x + y) % 4 else (0xb4, 0xa4, 0x84) for x in range(4)] for y in range(16)], np.uint8)
    Image.fromarray(cord).save(OUT / "textures/entity/bowstring.png")
    print(f"{len(WEAPONS)} item models")


if __name__ == "__main__":
    main()
