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


# Limewash takes what colour the ground nearby has to give.
PLASTERS = {"plaster": (222, 213, 194), "ochre_plaster": (212, 172, 104), "rose_plaster": (204, 150, 128), "sage_plaster": (166, 176, 138),
            "blue_plaster": (150, 170, 186)}


def plaster(name, base):
    """Limewash over daub: warm, nearly flat, with soft trowel marks."""
    rng = random.Random(11)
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
    save(name, im)


IMPERIAL = ("imperial_bricks", "cracked_imperial_bricks", "mossy_imperial_bricks", "imperial_tiles", "imperial_relief", "imperial_stairs",
            "imperial_slab", "imperial_column", "bell_bronze", "ley_crystal", "rune_tile", "ley_sconce")
MARBLE = (142, 150, 162)
LEY = (96, 236, 226)


def grain(rng, step=4, size=16):
    """Smooth noise that tiles, for stone that has aged."""
    n = size // step
    grid = [[rng.uniform(-1, 1) for _ in range(n)] for _ in range(n)]

    def at(x, y):
        gx, gy = x / step, y / step
        i, j = int(gx), int(gy)
        fx, fy = gx - i, gy - j
        a = grid[j % n][i % n] * (1 - fx) + grid[j % n][(i + 1) % n] * fx
        b = grid[(j + 1) % n][i % n] * (1 - fx) + grid[(j + 1) % n][(i + 1) % n] * fx
        return a * (1 - fy) + b * fy
    return at


def ashlar(name, seed, joints, cracks=0, moss=0.0, base=MARBLE):
    """Dressed imperial stone: ``joints(x, y)`` gives 0 in a joint, 1 on the lit arris, 3 on the shaded one, 2 on the face."""
    rng = random.Random(seed)
    soft, veins = grain(rng), grain(rng, 8)
    im = Image.new("RGB", (16, 16))
    tone = {0: 0.52, 1: 1.17, 2: 1.0, 3: 0.80}
    for y in range(16):
        for x in range(16):
            j = joints(x, y)
            k = tone[j] * (1 + 0.07 * soft(x, y) + rng.uniform(-0.025, 0.025))
            c = shade(base, k)
            if j == 2 and abs(veins(x, y) - 0.1) < 0.05:
                c = shade(c, 1.10)
            im.putpixel((x, y), c)
    for _ in range(cracks):
        x, y = rng.randrange(16), rng.randrange(16)
        dx = rng.choice((-1, 1))
        for _ in range(rng.randint(6, 10)):
            im.putpixel((x % 16, y % 16), shade(base, 0.45))
            im.putpixel(((x + 1) % 16, y % 16), shade(im.getpixel(((x + 1) % 16, y % 16)), 1.08))
            if rng.random() < 0.6:
                x += dx
            y += 1
    if moss:
        patch = grain(random.Random(seed + 1))
        for y in range(16):
            for x in range(16):
                low = 0.25 if joints(x, y) == 0 else 0.0
                if patch(x, y) + low + rng.uniform(-0.25, 0.25) > 1 - moss * 1.6:
                    im.putpixel((x, y), shade(rng.choice(((74, 98, 70), (86, 112, 74), (62, 86, 70))), 0.85 if joints(x, y) == 0 else 1))
    save(name, im)
    return im


def running(x, y):
    """Two courses of long blocks, half a block out of step."""
    row = y // 8
    u, v = (x + (8 if row else 0)) % 16, y % 8
    return 0 if v == 7 or u == 15 else 1 if v == 0 or u == 0 else 3 if v == 6 or u == 14 else 2


def slabs(x, y):
    return 0 if x == 15 or y == 15 else 1 if x == 0 or y == 0 else 3 if x == 14 or y == 14 else 2


def imperial():
    """The Imperium built in cold blue marble, and wrote in ley light."""
    ashlar("imperial_bricks", 21, running)
    ashlar("cracked_imperial_bricks", 22, running, cracks=3)
    ashlar("mossy_imperial_bricks", 23, running, moss=0.55)
    ashlar("imperial_tiles", 24, slabs, base=(118, 126, 140))
    # Column: flutes that catch the light on one side.
    rng = random.Random(25)
    im = Image.new("RGB", (16, 16))
    soft = grain(rng)
    for y in range(16):
        for x in range(16):
            u = x % 4
            k = (0.70, 0.92, 1.16, 1.02)[u] * (1 + 0.05 * soft(x, y)) * (0.86 + 0.14 * min(1, min(x, 15 - x) / 4))
            im.putpixel((x, y), shade((156, 163, 172), k))
    save("imperial_column", im)
    end = Image.new("RGB", (16, 16))
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            end.putpixel((x, y), shade((156, 163, 172), (0.72 if 5 < d < 6.2 else 1.05 if d < 5 else 0.92) * rng.uniform(0.97, 1.03)))
    save("imperial_column_end", end)
    # Relief: a bell inside a wheel, the sign of the drowned chapter.
    im = Image.new("RGB", (16, 16))
    bell = ["................", "................", ".......##.......", "......####......", ".....######.....", ".....######.....", ".....######.....",
            "....########....", "....########....", "....########....", "...##########...", "...##########...", ".......##.......", "................",
            "................", "................"]
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            inside = bell[y][x] == "#"
            k = 0.62 if slabs(x, y) == 0 else 0.9
            if 6.2 < d < 7.4:
                k = 1.18 if x + y < 15 else 0.78
            if inside:
                k = 1.24 if bell[y][x - 1] == "." or bell[y - 1][x] == "." else 0.74 if bell[y][x + 1] == "." or bell[y + 1][x] == "." else 1.04
            im.putpixel((x, y), shade(MARBLE, k * rng.uniform(0.97, 1.03)))
    save("imperial_relief", im)
    # Bell bronze: old metal, green where the water ran.
    im = Image.new("RGB", (16, 16))
    soft, runs = grain(rng), [rng.uniform(0, 1) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            base = (122, 98, 58) if runs[x] * 0.8 + 0.3 * soft(x, y) < 0.62 else (78, 116, 98)
            k = (1.16 if y == 0 else 0.72 if y == 15 else 1) * (1 + 0.10 * soft(x + 3, y)) * rng.uniform(0.95, 1.05)
            im.putpixel((x, y), shade(base, k))
    save("bell_bronze", im)
    crystal()
    runes()
    seal()
    sconce()
    strongbox()


def glow(size, strokes, width=0.75, halo=2.6):
    """Ley light on a clear ground: a bright core with a soft fringe. ``strokes(x, y)`` is the distance to the nearest line."""
    im = Image.new("RGBA", size)
    for y in range(size[1]):
        for x in range(size[0]):
            d = strokes(x + 0.5, y + 0.5)
            if d < width:
                im.putpixel((x, y), (214, 255, 250, 255))
            elif d < halo:
                k = 1 - (d - width) / (halo - width)
                im.putpixel((x, y), (*shade(LEY, 0.55 + 0.45 * k), 255 if k > 0.55 else 0))
    return im


def crystal():
    rng = random.Random(31)
    im = Image.new("RGB", (16, 16))
    seeds = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(0.6, 1.15)) for _ in range(9)]
    for y in range(16):
        for x in range(16):
            near = sorted((min(abs(x - sx), 16 - abs(x - sx)) * 1.5 + min(abs(y - sy), 16 - abs(y - sy)), k) for sx, sy, k in seeds)
            edge = near[1][0] - near[0][0] < 0.9
            im.putpixel((x, y), (206, 255, 248) if edge else shade((70, 186, 190), near[0][1]))
    save("ley_crystal", im)


def runes():
    """A floor tile with a line of writing cut into it; dark until ley runs through it."""
    ring = lambda x, y: min(abs(((x - 8) ** 2 + (y - 8) ** 2) ** 0.5 - 5.0), max(abs(x - 8), abs(y - 8) - 2.6 if abs(y - 8) > 2.6 else 0),
                            max(abs(y - 8), abs(x - 8) - 2.6 if abs(x - 8) > 2.6 else 0))
    tile = Image.open(A / "textures/block/imperial_tiles.png").convert("RGB")
    dark = tile.copy()
    for y in range(16):
        for x in range(16):
            d = ring(x + 0.5, y + 0.5)
            if d < 0.75:
                dark.putpixel((x, y), shade(tile.getpixel((x, y)), 0.52))
            elif d < 1.5 and x + y > 15:
                dark.putpixel((x, y), shade(tile.getpixel((x, y)), 1.14))
    save("rune_tile", dark)
    save("rune_tile_glow", glow((16, 16), ring))


def seal():
    """A wheel three blocks wide and four tall on dark bronze doors, cut into twelve textures."""
    rng = random.Random(41)
    w, h = 48, 64
    cx, cy = 24, 30
    base = Image.new("RGB", (w, h))
    soft = grain(rng, 8, 64)
    for y in range(h):
        for x in range(w):
            k = 1 + 0.10 * soft(x, y) + rng.uniform(-0.04, 0.04)
            if x in (0, w - 1) or y in (0, h - 1):
                k *= 0.6
            if x in (23, 24):
                k *= 0.45
            if (x % 8 == 3 and y % 16 in (4, 5)):
                k *= 1.4
            if y % 16 in (3, 6):
                k *= 0.82
            base.putpixel((x, y), shade((74, 82, 84), k))

    def line(x, y):
        import math
        dx, dy = x - cx, y - cy
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        out = min(abs(r - 20), abs(r - 12.5))
        spoke = abs(((a / (math.pi / 6)) % 1) - 0.5) * r * math.pi / 6
        if 12.5 < r < 20:
            out = min(out, abs(r * math.pi / 12 - spoke))
        # The bell in the hub.
        if -8 < dy < 7:
            half = 2.2 + 5.2 * max(0, (dy + 8) / 15) ** 1.7
            out = min(out, abs(abs(dx) - half) if dy < 6 else abs(dy - 6) if abs(dx) < half + 0.5 else 9)
        if abs(dx) < 2 and 7 < dy < 9.5:
            out = min(out, 0.4)
        return out

    lit = glow((w, h), line, 0.7, 2.2)
    for y in range(h):
        for x in range(w):
            d = line(x + 0.5, y + 0.5)
            if d < 1.0:
                base.putpixel((x, y), shade(base.getpixel((x, y)), 0.45))
            elif d < 1.9:
                base.putpixel((x, y), shade(base.getpixel((x, y)), 1.25))
    for i in range(12):
        box = (i % 3 * 16, i // 3 * 16, i % 3 * 16 + 16, i // 3 * 16 + 16)
        save(f"vault_seal_{i}", base.crop(box))
        save(f"vault_seal_{i}_glow", lit.crop(box))


def sconce():
    """A stone bowl on a foot. The flame is an animated strip."""
    rng = random.Random(51)
    im = Image.new("RGB", (16, 16))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), shade((96, 104, 116), (1.2 if y == 0 else 0.7 if y == 15 else 1 - 0.02 * y) * rng.uniform(0.93, 1.07)))
    save("ley_sconce", im)
    import math
    frames = 12
    strip = Image.new("RGBA", (16, 16 * frames))
    for f in range(frames):
        t = 2 * math.pi * f / frames
        for y in range(16):
            for x in range(16):
                up = (15 - y) / 15
                sway = 1.6 * up * math.sin(t + 3.5 * up) + 0.8 * up * math.sin(2 * t + 7 * up)
                half = 4.6 * (1 - up) ** 0.75 * (0.75 + 0.25 * math.sin(2 * t + 9 * up)) + 0.3
                d = abs(x - 7.5 - sway) / half
                top = 0.86 + 0.12 * math.sin(t * 3)
                if up < top and d < 1:
                    c = (232, 255, 252) if d < 0.38 and up < 0.5 else (120, 240, 236) if d < 0.7 else (44, 150, 190)
                    strip.putpixel((x, f * 16 + y), (*c, 255))
    save("ley_flame", strip)
    write(A / "textures/block/ley_flame.png.mcmeta", {"animation": {"frametime": 2, "interpolate": True}})


def strongbox():
    rng = random.Random(61)
    for part in ("side", "front", "top"):
        im = Image.new("RGB", (16, 16))
        for y in range(16):
            for x in range(16):
                band = x in (2, 3, 12, 13) or part == "top" and y in (0, 15) or part != "top" and y in (1, 6, 15)
                c = (112, 92, 56) if band else (70, 76, 84)
                k = rng.uniform(0.93, 1.07) * (1.2 if band and (x in (2, 12) or y == 1) else 1) * (0.7 if part != "top" and y == 7 else 1)
                im.putpixel((x, y), shade(c, k))
        if part == "front":
            for y in range(5, 11):
                for x in range(6, 10):
                    im.putpixel((x, y), shade((168, 140, 76), 1.15 if y == 5 or x == 6 else 0.8 if y == 10 or x == 9 else 1))
            for y in (7, 8):
                im.putpixel((7, y), LEY)
                im.putpixel((8, y), LEY)
        save("strongbox_" + part, im)


def box(x0, y0, z0, x1, y1, z1, texture, glowing=False, faces="up down north south east west", **own):
    e = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {f: {"texture": own.get(f, texture)} for f in faces.split()}}
    if min(x0, y0, z0) < 0 or max(x1, y1, z1) > 16:
        # Without this the game reads past the edge of the picture.
        for f in e["faces"].values():
            f["uv"] = [0, 0, min(16, max(1, round(max(x1 - x0, z1 - z0)))), min(16, max(1, round(y1 - y0)))]
    if glowing:
        e["light_emission"] = 15
        e["shade"] = False
    return e


def shape(name, textures, *elements, parent="minecraft:block/block"):
    write(A / f"models/block/{name}.json", {"parent": parent, "render_type": "minecraft:cutout",
          "textures": {k: f"dynasty:block/{v}" for k, v in textures.items()}, "elements": list(elements)})


def conjured():
    """Bedrock torn out of the ground: slanted layers of stone and clay, in whose cracks the spell still glows."""
    layers = [(118, 104, 88), (96, 84, 72), (138, 120, 96), (108, 96, 84), (150, 128, 98), (90, 80, 70)]
    for n in range(2):
        rng = random.Random(61 + n)
        soft, coarse = grain(rng), grain(rng, 8)
        im, vein = Image.new("RGB", (16, 16)), Image.new("RGBA", (16, 16))
        bed = lambda x, y: int((y + 1.6 * coarse(x % 16, y % 16) + (x if n else 16 - x) * 0.25) // 2.7) % len(layers)
        for y in range(16):
            for x in range(16):
                k = 1 + 0.09 * soft(x, y) + rng.uniform(-0.04, 0.04)
                if bed(x, y) != bed(x, y - 1):
                    k *= 1.16
                elif bed(x, y) != bed(x, y + 1):
                    k *= 0.72
                im.putpixel((x, y), shade(layers[bed(x, y)], k))
        x = 5 + 4 * n
        for y in range(16):
            if 2 <= y <= 13:
                im.putpixel((x % 16, y), (70, 46, 24))
                vein.putpixel((x % 16, y), (255, 206, 120, 235) if y % 4 else (255, 240, 196, 255))
                if y in (5, 10):
                    for i in range(1, 4):
                        side = (x + i * (1 if y == 5 else -1)) % 16
                        im.putpixel((side, y + i // 2), (70, 46, 24))
                        vein.putpixel((side, y + i // 2), (232, 150, 62, 200 - 40 * i))
            x += rng.choice((-1, 0, 1))
        end = "_b" if n else ""
        save("conjured_stone" + end, im)
        save(f"conjured_stone{end}_glow", vein)
        shape("conjured_stone" + end, {"all": "conjured_stone" + end, "glow": f"conjured_stone{end}_glow", "particle": "conjured_stone" + end}, box(0, 0, 0, 16, 16, 16, "#all"),
              box(-0.01, -0.01, -0.01, 16.01, 16.01, 16.01, "#glow", True, "north south east west"))
    write(A / "blockstates/conjured_stone.json", {"variants": {"": [{"model": f"dynasty:block/conjured_stone{end}", **({"y": y} if y else {})} for end in ("", "_b") for y in (0, 90, 180, 270)]}})


def imperial_models():
    for n in ("imperial_bricks", "cracked_imperial_bricks", "mossy_imperial_bricks", "imperial_tiles", "imperial_relief", "bell_bronze"):
        cube(n)
    stairs("imperial_stairs", bottom="imperial_bricks", side="imperial_bricks", top="imperial_tiles")
    slab("imperial_slab", "imperial_bricks", bottom="imperial_bricks", side="imperial_bricks", top="imperial_tiles")
    model("imperial_column", "cube_column", end="imperial_column_end", side="imperial_column")
    write(A / "blockstates/imperial_column.json", {"variants": {
        "axis=y": {"model": "dynasty:block/imperial_column"}, "axis=x": {"model": "dynasty:block/imperial_column", "x": 90, "y": 90},
        "axis=z": {"model": "dynasty:block/imperial_column", "x": 90}}})
    item("imperial_column")
    drops("imperial_column")
    shape("ley_crystal", {"all": "ley_crystal", "particle": "ley_crystal"}, box(0, 0, 0, 16, 16, 16, "#all", True))
    write(A / "blockstates/ley_crystal.json", {"variants": {"": {"model": "dynasty:block/ley_crystal"}}})
    item("ley_crystal")
    drops("ley_crystal")
    model("rune_tile", "cube_all", all="rune_tile")
    shape("rune_tile_lit", {"all": "rune_tile", "glow": "rune_tile_glow", "particle": "rune_tile"}, box(0, 0, 0, 16, 16, 16, "#all"),
          box(-0.02, -0.02, -0.02, 16.02, 16.02, 16.02, "#glow", True))
    write(A / "blockstates/rune_tile.json", {"variants": {"lit=false": {"model": "dynasty:block/rune_tile"}, "lit=true": {"model": "dynasty:block/rune_tile_lit"}}})
    item("rune_tile", "rune_tile_lit")
    drops("rune_tile")
    variants = {}
    for i in range(12):
        shape(f"vault_seal_{i}", {"all": f"vault_seal_{i}", "glow": f"vault_seal_{i}_glow", "particle": f"vault_seal_{i}"}, box(0, 0, 4, 16, 16, 12, "#all"),
              box(0, 0, 3.98, 16, 16, 12.02, "#glow", True, "north south"))
        for facing, y in {"south": 0, "west": 90, "north": 180, "east": 270}.items():
            variants[f"facing={facing},part={i}"] = {"model": f"dynasty:block/vault_seal_{i}", **({"y": y} if y else {})}
    write(A / "blockstates/vault_seal.json", {"variants": variants})
    item("vault_seal", "vault_seal_4")
    bowl = [box(5, 0, 5, 11, 2, 11, "#all"), box(6.5, 2, 6.5, 9.5, 8, 9.5, "#all"), box(4, 8, 4, 12, 9, 12, "#all"), box(3, 9, 3, 13, 12, 4, "#all"),
            box(3, 9, 12, 13, 12, 13, "#all"), box(3, 9, 4, 4, 12, 12, "#all"), box(12, 9, 4, 13, 12, 12, "#all")]
    flames = []
    for angle in (45, -45):
        e = box(1, 9, 8, 15, 23, 8, "#flame", True, "north south")
        e["rotation"] = {"origin": [8, 8, 8], "axis": "y", "angle": angle}
        for f in e["faces"].values():
            f["uv"] = [0, 0, 16, 16]
        flames.append(e)
    shape("ley_sconce", {"all": "ley_sconce", "particle": "ley_sconce"}, *bowl)
    shape("ley_sconce_lit", {"all": "ley_sconce", "flame": "ley_flame", "particle": "ley_sconce"}, *bowl, *flames)
    write(A / "blockstates/ley_sconce.json", {"variants": {"lit=false": {"model": "dynasty:block/ley_sconce"}, "lit=true": {"model": "dynasty:block/ley_sconce_lit"}}})
    item("ley_sconce")
    drops("ley_sconce")
    tex = {"side": "strongbox_side", "front": "strongbox_front", "top": "strongbox_top", "particle": "strongbox_side"}
    shape("strongbox", tex, box(1, 0, 2, 15, 10, 14, "#side", north="#front", up="#top", down="#top"))
    lid = box(1, 9, 11, 15, 19, 14, "#side", north="#top", south="#top")
    shape("strongbox_open", tex, box(1, 0, 2, 15, 9, 14, "#side", north="#front", up="#top", down="#top"), lid)
    write(A / "blockstates/strongbox.json", {"variants": {f"facing={f},open={o}": {"model": "dynasty:block/strongbox" + ("_open" if o == "true" else ""), **({"y": y} if y else {})}
          for f, y in {"north": 0, "east": 90, "south": 180, "west": 270}.items() for o in ("false", "true")}})
    item("strongbox")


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
    for name, base in PLASTERS.items():
        plaster(name, base)
    straw = {"bottom": "thatch_ends", "side": "thatch", "top": "thatch"}
    cube("thatch", **straw)
    stairs("thatch_stairs", **straw)
    slab("thatch_slab", "thatch", **straw)
    for name in PLASTERS:
        cube(name)
    imperial()
    imperial_models()
    conjured()
    tags = {"minecraft/tags/block/mineable/hoe": ["thatch", "thatch_stairs", "thatch_slab"], "minecraft/tags/block/mineable/pickaxe": [*PLASTERS, *IMPERIAL, "conjured_stone"],
            "minecraft/tags/block/needs_diamond_tool": list(IMPERIAL),
            "minecraft/tags/block/stairs": ["thatch_stairs", "imperial_stairs"], "minecraft/tags/block/slabs": ["thatch_slab", "imperial_slab"]}
    for path, blocks in tags.items():
        write(D / f"{path}.json", {"values": ["dynasty:" + b for b in blocks]})


main()
