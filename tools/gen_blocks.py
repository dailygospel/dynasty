#!/usr/bin/env python3
"""Draws DYNASTY's own building blocks and writes their models, block states, drops and tags.

    python3 tools/gen_blocks.py
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path("dynasty-mod/src/main/resources")
A = ROOT / "assets/dynasty"
D = ROOT / "data"


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c)


def save(name, im):
    path = A / "textures/block" / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def thatch():
    """Combed straw: long stalks of uneven length, each casting a short shadow on the one it lies over."""
    rng = random.Random(7)
    straw = [(171, 146, 92), (180, 155, 100), (161, 137, 86), (152, 130, 84), (174, 152, 104), (145, 124, 80)]
    im = Image.new("RGB", (16, 16))
    for x in range(16):
        y = rng.randrange(16)
        end = y + 16
        while y < end:
            length = min(rng.randint(5, 9), end - y)
            if end - y - length < 3:
                length = end - y
            c = rng.choice(straw)
            for k in range(length):
                tone = 0.80 if k == 0 else 0.92 if k == 1 else 1.07 if k == length - 1 else 1.0
                im.putpixel((x, (y + k) % 16), shade(c, tone * rng.uniform(0.97, 1.03)))
            y += length
    save("thatch", im)
    # The cut ends of the bundles.
    ends = Image.new("RGB", (16, 16))
    for y in range(16):
        for x in range(16):
            c = rng.choice(straw)
            ends.putpixel((x, y), shade(c, 0.62 if (x * 5 + y * 3) % 7 == 0 else rng.choice((0.84, 0.92, 1.0))))
    save("thatch_ends", ends)


def plaster():
    """Limewash over daub: warm, nearly flat, with soft trowel marks."""
    rng = random.Random(11)
    base = (222, 213, 194)
    grid = [[rng.uniform(-1, 1) for _ in range(5)] for _ in range(5)]
    im = Image.new("RGB", (16, 16))
    for y in range(16):
        for x in range(16):
            gx, gy = x / 4, y / 4
            i, j = int(gx), int(gy)
            fx, fy = gx - i, gy - j
            at = lambda a, b: grid[b % 4][a % 4]
            n = (at(i, j) * (1 - fx) + at(i + 1, j) * fx) * (1 - fy) + (at(i, j + 1) * (1 - fx) + at(i + 1, j + 1) * fx) * fy
            im.putpixel((x, y), shade(base, 1 + 0.035 * n + rng.choice((0, 0, 0.012, -0.018))))
    for x, y, n in ((3, 4, 4), (10, 9, 3), (6, 13, 5)):
        for i in range(n):
            px = (x + i) % 16
            im.putpixel((px, y), shade(im.getpixel((px, y)), 0.95))
    save("plaster", im)


def model(name, parent, **textures):
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/" + parent, "textures": {k: f"dynasty:block/{v}" for k, v in textures.items()}})


def item(name, block_model=None):
    write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dynasty:block/{block_model or name}"}})


def drops(name, slab=False):
    entry = {"type": "minecraft:item", "name": f"dynasty:{name}"}
    pool = {"rolls": 1, "entries": [entry]}
    if slab:
        entry["modifier"] = [{"type": "minecraft:set_count", "count": 2, "condition": {
            "type": "minecraft:match_block", "blocks": f"dynasty:{name}", "state": {"type": "double"}}}, {"type": "minecraft:explosion_decay"}]
    else:
        pool["condition"] = {"type": "minecraft:survives_explosion"}
    write(D / f"dynasty/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [pool]})


def cube(name, **textures):
    model(name, "cube_bottom_top" if textures else "cube_all", **(textures or {"all": name}))
    write(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"dynasty:block/{name}"}}})
    item(name)
    drops(name)


def stairs(name, **textures):
    for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
        model(name + suffix, parent, **textures)
    variants = {}
    turn = {"east": 0, "south": 90, "west": 180, "north": 270}
    for facing, y in turn.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                kind, _, hand = shape.partition("_")
                r = y
                if hand == "left" and half == "bottom":
                    r -= 90
                if hand == "right" and half == "top":
                    r += 90
                v = {"model": f"dynasty:block/{name}" + ("" if kind == "straight" else "_" + kind)}
                if half == "top":
                    v["x"] = 180
                if r % 360:
                    v["y"] = r % 360
                if half == "top" or r % 360:
                    v["uvlock"] = True
                variants[f"facing={facing},half={half},shape={shape}"] = v
    write(A / f"blockstates/{name}.json", {"variants": variants})
    item(name)
    drops(name)


def slab(name, full, **textures):
    model(name, "slab", **textures)
    model(name + "_top", "slab_top", **textures)
    write(A / f"blockstates/{name}.json", {"variants": {
        "type=bottom": {"model": f"dynasty:block/{name}"}, "type=top": {"model": f"dynasty:block/{name}_top"}, "type=double": {"model": f"dynasty:block/{full}"}}})
    item(name)
    drops(name, True)


def main():
    thatch()
    plaster()
    straw = {"bottom": "thatch_ends", "side": "thatch", "top": "thatch"}
    cube("thatch", **straw)
    stairs("thatch_stairs", **straw)
    slab("thatch_slab", "thatch", **straw)
    cube("plaster")
    tags = {"minecraft/tags/block/mineable/hoe": ["thatch", "thatch_stairs", "thatch_slab"], "minecraft/tags/block/mineable/pickaxe": ["plaster"],
            "minecraft/tags/block/stairs": ["thatch_stairs"], "minecraft/tags/block/slabs": ["thatch_slab"]}
    for path, blocks in tags.items():
        write(D / f"{path}.json", {"values": ["dynasty:" + b for b in blocks]})


main()
