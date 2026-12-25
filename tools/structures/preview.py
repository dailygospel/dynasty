"""Draws quick isometric previews of the templates, for checking a design without starting the game.

    python3 tools/structures/preview.py <unpacked minecraft assets> <out.png> [name ...]
"""
import sys
from functools import lru_cache
from pathlib import Path

from PIL import Image, ImageDraw

import ostrane
import ostrane_castles  # noqa: F401
import ostrane_town  # noqa: F401
import ostrane_walls  # noqa: F401

TEXTURES = Path(sys.argv[1]) / "assets/minecraft/textures/block"
S = 6
ALIAS = {"grass_block": "grass_block_top", "hay_block": "hay_block_side", "campfire": "campfire_fire", "water": None, "chest": "oak_planks",
         "bell": "gold_block", "barrel": "barrel_side", "dirt_path": "dirt_path_top", "farmland": "farmland", "lantern": "glowstone"}


@lru_cache(None)
def colour(block):
    if block == "dynasty:ley_crystal":
        return 90, 210, 230
    if block == "water":
        return 60, 100, 190
    if block.startswith("dynasty:"):
        return (222, 213, 194) if block.endswith("plaster") else (165, 140, 88)
    n = ALIAS.get(block, block)
    for suffix in ("_stairs", "_slab", "_fence_gate", "_fence", "_wall", "_trapdoor", "_carpet", "_pane", "_wood", "_button", "_pressure_plate", "_bed"):
        if n.endswith(suffix) and not (TEXTURES / f"{n}.png").exists():
            n = n[:-len(suffix)] + ("_log" if suffix == "_wood" else "_wool" if suffix in ("_carpet", "_bed") else "")
    for c in (n, n + "s", n + "_planks", n + "_side", n + "_top", n + "_front", n + "_bottom"):
        f = TEXTURES / f"{c}.png"
        if f.exists():
            im = Image.open(f).convert("RGBA").resize((1, 1), Image.BOX)
            return im.getpixel((0, 0))[:3]
    return 220, 0, 220


def draw(b, back=False):
    h = b.height()
    im = Image.new("RGB", ((b.w + b.d) * S + 20, (b.w + b.d) * S // 2 + h * S + 20), (150, 180, 215))
    d = ImageDraw.Draw(im)
    for (x, y, z), (block, props) in sorted(b.cells.items(), key=lambda c: ((-c[0][0] - c[0][2]) if back else c[0][0] + c[0][2], c[0][1])):
        if block == "air":
            continue
        if back:
            x, z = b.w - 1 - x, b.d - 1 - z
        px = (x - z + b.d) * S + 10
        py = (x + z) * S // 2 + (h - y) * S + 5
        r, g, bl = colour(block)
        t = S // 2 if block.endswith(("_slab", "_carpet", "_trapdoor")) and props.get("type") != "double" else 0
        def shade(k):
            return int(r * k), int(g * k), int(bl * k)
        if block.endswith(("_fence", "_wall", "_pane", "_bars", "chain")):
            d.rectangle((px - 2, py - S // 2 + 1, px + 2, py + S), fill=shade(.9))
            continue
        d.polygon([(px, py - S // 2 + t), (px + S, py + t), (px, py + S // 2 + t), (px - S, py + t)], fill=shade(1.08 if max(r, g, bl) < 235 else 1))
        d.polygon([(px - S, py + t), (px, py + S // 2 + t), (px, py + S // 2 + S), (px - S, py + S)], fill=shade(.82))
        d.polygon([(px + S, py + t), (px, py + S // 2 + t), (px, py + S // 2 + S), (px + S, py + S)], fill=shade(.62))
    return im


def main():
    names = sys.argv[3:] or list(ostrane.BUILDINGS)
    tiles = []
    for n in names:
        b = ostrane.BUILDINGS[n][1]()
        tiles += [draw(b), draw(b, True)]
    rows, row, width = [], [], 0
    for t in tiles:
        if width + t.width > 1500 and row:
            rows.append(row)
            row, width = [], 0
        row.append(t)
        width += t.width
    rows.append(row)
    out = Image.new("RGB", (max(sum(t.width for t in r) for r in rows), sum(max(t.height for t in r) for r in rows)), (150, 180, 215))
    y = 0
    for r in rows:
        x, tall = 0, max(t.height for t in r)
        for t in r:
            out.paste(t, (x, y + tall - t.height))
            x += t.width
        y += tall
    out.save(sys.argv[2])


main()
