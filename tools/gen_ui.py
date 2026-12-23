#!/usr/bin/env python3
"""Draws DYNASTY's interface sprites: oak and iron controls, parchment panels.

    python3 tools/gen_ui.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path("dynasty-mod/src/main/resources/assets/dynasty/textures/gui/sprites")
IRON = [(30, 27, 27), (58, 54, 53), (92, 86, 82), (128, 120, 112)]
GOLD = [(92, 66, 28), (150, 112, 50), (206, 166, 86), (238, 210, 138)]
OAK = (74, 52, 34)


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c)


def save(name, im, border):
    path = OUT / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)
    path.with_name(path.name + ".mcmeta").write_text(json.dumps(
        {"gui": {"scaling": {"type": "nine_slice", "width": im.width, "height": im.height, "border": border}}}, indent=2) + "\n")


def ring(im, inset, light, dark):
    """A one-pixel bevel: lit from the top left."""
    w, h = im.size
    for x in range(inset, w - inset):
        im.putpixel((x, inset), light)
        im.putpixel((x, h - 1 - inset), dark)
    for y in range(inset, h - inset):
        im.putpixel((inset, y), light if y < h - 1 - inset else dark)
        im.putpixel((w - 1 - inset, y), dark)


def boards(w, h, base, seed):
    """Horizontal oak grain."""
    rng = random.Random(seed)
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        row = rng.uniform(0.93, 1.05)
        x = 0
        while x < w:
            run = rng.randint(6, 26)
            k = row * rng.uniform(0.95, 1.05)
            for i in range(x, min(w, x + run)):
                im.putpixel((i, y), shade(base, k * (1.08 - 0.16 * y / h)) + (255,))
            x += run
    return im


def rivet(im, x, y, metal):
    im.putpixel((x, y), metal[3] + (255,))
    im.putpixel((x + 1, y), metal[2] + (255,))
    im.putpixel((x, y + 1), metal[2] + (255,))
    im.putpixel((x + 1, y + 1), metal[0] + (255,))


def button(name, base, metal):
    im = boards(200, 20, base, 3)
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, metal[2] + (255,), metal[1] + (255,))
    ring(im, 2, shade(base, 0.55) + (255,), shade(base, 1.25) + (255,))
    for x in (3, 195):
        for y in (4, 14):
            rivet(im, x, y, metal)
    save(name, im, 6)


def field(name, metal):
    im = Image.new("RGBA", (200, 20), (28, 21, 16, 255))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, metal[1] + (255,), metal[2] + (255,))
    ring(im, 2, (16, 12, 9, 255), (40, 30, 23, 255))
    save(name, im, 4)


def handle(name, metal):
    im = Image.new("RGBA", (8, 20), metal[1] + (255,))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, metal[3] + (255,), metal[0] + (255,))
    for y in (7, 9, 11):
        for x in (3, 4):
            im.putpixel((x, y), metal[0] + (255,))
    save(name, im, 2)


def parchment():
    """A sheet in three flat tones, darker towards its edge in whole pixels, in a bevelled gilt frame with Minecraft's cut corners."""
    n = 64
    rng = random.Random(5)
    page, stain, worn = (228, 210, 172), (222, 203, 163), (206, 183, 139)
    im = Image.new("RGBA", (n, n), page + (255,))
    for _ in range(9):
        # A few flecks in the paper, two to four pixels long.
        x, y = rng.randrange(8, n - 12), rng.randrange(8, n - 8)
        for i in range(rng.randint(2, 4)):
            im.putpixel((x + i, y), stain + (255,))
    ring(im, 4, stain + (255,), stain + (255,))
    ring(im, 3, worn + (255,), worn + (255,))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, GOLD[3] + (255,), GOLD[1] + (255,))
    ring(im, 2, GOLD[2] + (255,), GOLD[0] + (255,))
    for x, y in ((0, 0), (n - 1, 0), (0, n - 1), (n - 1, n - 1)):
        im.putpixel((x, y), (0, 0, 0, 0))
    for x, y in ((1, 1), (n - 2, 1), (1, n - 2), (n - 2, n - 2)):
        im.putpixel((x, y), IRON[0] + (255,))
    save("panel/parchment", im, 6)


def frame():
    """An iron frame with gilded corners and an open middle."""
    n = 32
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, IRON[3] + (255,), IRON[2] + (255,))
    ring(im, 2, IRON[2] + (255,), IRON[1] + (255,))
    ring(im, 3, IRON[0] + (255,), IRON[0] + (255,))
    for cx in (0, n - 8):
        for cy in (0, n - 8):
            for y in range(8):
                for x in range(8):
                    a, b = (x if cx == 0 else 7 - x), (y if cy == 0 else 7 - y)
                    if a + b < 9 and (a < 4 or b < 4 or a + b < 7):
                        tone = 0 if a == 0 or b == 0 or a + b in (8, 6) and a > 3 - 1 and b > 3 - 1 else 3 if x + y < 5 else 2 if x + y < 9 else 1
                        im.putpixel((cx + x, cy + y), GOLD[tone] + (255,))
            rivet(im, cx + 3, cy + 3, IRON)
    save("panel/frame", im, 8)


def plain(name, im):
    path = OUT / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def bar_frame(name, metal, width):
    """An iron trough with gilded ends, for health and breath."""
    im = Image.new("RGBA", (width, 11), (20, 15, 13, 235))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, metal[3] + (255,), metal[1] + (255,))
    for x in (2, width - 3):
        for y in range(2, 9):
            im.putpixel((x, y), GOLD[2 if y < 5 else 1] + (255,))
    for x in range(3, width - 3):
        im.putpixel((x, 2), (8, 6, 5, 255))
    for x, y in ((0, 0), (width - 1, 0), (0, 10), (width - 1, 10)):
        im.putpixel((x, y), (0, 0, 0, 0))
    plain(name, im)


def bar_fill(name, ramp, width, height, seed):
    """Liquid light: bright near the top, with a slow grain so that a moving edge is easy to follow."""
    rng = random.Random(seed)
    im = Image.new("RGBA", (width, height))
    rows = [2, 3, 2, 2, 1, 1, 0]
    grain = [rng.uniform(0.94, 1.06) for _ in range(width)]
    for y in range(height):
        for x in range(width):
            im.putpixel((x, y), shade(ramp[rows[min(6, y * 7 // height)]], grain[x]) + (255,))
    plain(name, im)


def emblem(name, rows, colours):
    im = Image.new("RGBA", (len(rows[0]), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), colours[c] + (255,))
    plain(name, im)


CRIMSON = [(92, 18, 20), (136, 28, 28), (176, 42, 38), (214, 78, 64)]
BREATH = [(104, 70, 20), (158, 112, 36), (202, 154, 62), (236, 200, 112)]


def hud():
    bar_frame("hud/bar", IRON, 88)
    bar_fill("hud/health", CRIMSON, 82, 6, 1)
    bar_fill("hud/stamina", BREATH, 82, 6, 2)
    bar_fill("hud/spent", [(60, 54, 50), (82, 75, 70), (104, 96, 89), (128, 119, 110)], 82, 6, 3)
    k = {"#": IRON[0], "g": GOLD[2], "G": GOLD[3], "d": GOLD[0], "r": CRIMSON[2], "R": CRIMSON[3], "s": CRIMSON[0], "b": BREATH[2], "B": BREATH[3], "w": (236, 228, 208)}
    emblem("hud/heart", ["..#...#..", ".#R#.#r#.", "#RRr#rrs#", "#Rrrrrrs#", "#rrrrrrs#", ".#rrrrs#.", "..#rrs#..", "...#s#...", "....#...."], k)
    emblem("hud/breath", ["....####.", "...#BBB#.", "..#BBb#..", ".#BBb###.", "#BBBBBb#.", "###Bbb#..", "..#Bb#...", ".#Bb#....", ".###....."], k)


def board():
    """Dark oak planks in an iron frame, for things said and offered over the world."""
    n = 64
    im = boards(n, n, (46, 33, 24), 11)
    for y in range(n):
        for x in range(n):
            if y % 16 == 15:
                im.putpixel((x, y), (22, 15, 11, 255))
            elif y % 16 == 0:
                im.putpixel((x, y), shade(im.getpixel((x, y))[:3], 1.22) + (255,))
            r, g, b, _ = im.getpixel((x, y))
            im.putpixel((x, y), (r, g, b, 238))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, IRON[3] + (255,), IRON[2] + (255,))
    ring(im, 2, IRON[2] + (255,), IRON[1] + (255,))
    ring(im, 3, (14, 10, 8, 255), (14, 10, 8, 255))
    for x in (1, n - 3):
        for y in (1, n - 3):
            rivet(im, x, y, GOLD)
    save("panel/board", im, 8)


def soft(name, w, h, value):
    """A picture given by a function of x and y from -1 to 1 that returns RGBA."""
    im = Image.new("RGBA", (w, h))
    im.putdata([tuple(max(0, min(255, round(c))) for c in value((x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1)) for y in range(h) for x in range(w)])
    plain(name, im)


def stepped(a, parts=5):
    """Fades in a few clear steps instead of a gradient."""
    return round(max(0.0, min(1.0, a)) * parts) / parts


def step(a, b, v):
    t = max(0.0, min(1.0, (v - a) / (b - a)))
    return t * t * (3 - 2 * t)


def ribbons():
    """Soft things: the darkening at the edge of the screen, the band behind a notice, the tape of the compass, the wheel of spells."""
    soft("panel/vignette", 128, 72, lambda x, y: (10, 6, 4, 190 * step(0.55, 1.45, math.hypot(x, y))))
    soft("panel/ribbon", 128, 24, lambda x, y: (18, 12, 9, 215 * stepped((x + 1) / 0.6) * (0.55 if abs(y) > 0.92 else 1)))
    soft("panel/banner", 256, 48, lambda x, y: (14, 9, 7, 205 * stepped((1 - abs(x)) / 0.5) * stepped((1 - abs(y)) / 0.3, 3)))
    soft("hud/tape", 256, 16, lambda x, y: (16, 11, 8, 190 * stepped((1 - abs(x)) / 0.3) * (0.6 if abs(y) > 0.87 else 1)))

    def wheel(n, parts):
        """A disc of oak in whole pixels: two shades of wood, a rim and spokes of gold, each one pixel wide."""
        def value(x, y):
            r, a = math.hypot(x, y) * n / 2, math.degrees(math.atan2(y, x)) + 90
            # Pixels to the nearest spoke; the spokes lie between the parts.
            gap = math.radians(abs(a % (360 / parts) - 180 / parts)) * r
            low, high = 0.37 * n / 2, 0.975 * n / 2
            if not low <= r < high:
                return (0, 0, 0, 0)
            if r < low + 1 or r >= high - 1:
                return (*IRON[0], 240)
            if r < low + 2 or r >= high - 2:
                return (*GOLD[2 if y < 0 else 1], 240)
            return (*GOLD[1], 240) if gap < 0.71 else (46, 33, 24, 228) if r > 0.7 * n / 2 else (38, 27, 20, 228)
        return value

    def sector(n, half):
        """What lights up on it, in two flat steps."""
        def value(x, y):
            r, a = math.hypot(x, y) * n / 2, abs(math.degrees(math.atan2(x, -y)))
            within = 0.37 * n / 2 + 3 <= r < 0.975 * n / 2 - 3 and math.radians(half - a) * r > 2
            return (226, 178, 86, (150 if r > 0.7 * n / 2 else 110) if within else 0)
        return value

    # Of the size at which they are shown: Wheel.SIZE and Orders.SIZE.
    soft("hud/wheel", 160, 160, wheel(160, 4))
    soft("hud/sector", 160, 160, sector(160, 45))
    soft("hud/orders", 208, 208, wheel(208, 10))
    soft("hud/order", 208, 208, sector(208, 18))
    soft("hud/mana", 176, 5, lambda x, y: (70 + 90 * (y < -0.3) - 24 * (y > 0.5), 140 + 70 * (y < -0.3) - 40 * (y > 0.5), 226 - 40 * (y > 0.5), 255))
    im = Image.new("RGBA", (182, 7), (18, 14, 12, 235))
    ring(im, 0, IRON[0] + (255,), IRON[0] + (255,))
    ring(im, 1, IRON[2] + (255,), IRON[1] + (255,))
    save("hud/trough", im, 3)
    key = Image.new("RGBA", (13, 13), (206, 190, 156, 255))
    ring(key, 0, (24, 17, 12, 255), (24, 17, 12, 255))
    ring(key, 1, (238, 226, 196, 255), (150, 130, 96, 255))
    save("hud/key", key, 4)


def main():
    hud()
    board()
    ribbons()
    button("widget/button", OAK, IRON)
    button("widget/button_highlighted", shade(OAK, 1.35), GOLD)
    button("widget/button_disabled", (52, 46, 42), IRON[:2] + [(70, 66, 64), (84, 80, 77)])
    field("widget/field", IRON)
    field("widget/field_highlighted", GOLD)
    handle("widget/handle", IRON)
    handle("widget/handle_highlighted", GOLD)
    parchment()
    frame()


if __name__ == "__main__":
    main()
