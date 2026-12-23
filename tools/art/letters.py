#!/usr/bin/env python3
"""DYNASTY's titles in pixels, one texel to a pixel of the interface and no smoothing: headings are lettered by hand below, after
inscriptions; the name of the game and of great places is Cinzel, large enough to be cut without a loss.

    python3 tools/art/letters.py

Everything that is read uses Minecraft's own letters (see the providers below); only titles have a face of their own.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
SIGNS = [chr(c) for c in (*range(0x21, 0x7F), *range(0xA1, 0xAD), *range(0xAE, 0x100), 0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2026)]
VANILLA = [{"type": "reference", "id": "minecraft:include/default", "filter": {"uniform": False}}, {"type": "reference", "id": "minecraft:include/unifont"}]
ACROSS = 16
# Seven pixels high, from the top row down.
DRAWN = """
A ..##..,..##..,.#.##.,.#.##.,.#####,.#..##,##..##
B #####.,.##.##,.##.##,.####.,.##.##,.##.##,#####.
C .####.,##..##,##....,##....,##....,##..##,.####.
D #####.,.##.##,.##.##,.##.##,.##.##,.##.##,#####.
E ######,.##..#,.##...,.####.,.##...,.##..#,######
F ######,.##..#,.##...,.####.,.##...,.##...,####..
G .####.,##..##,##....,##.###,##..##,##..##,.####.
H ##..##,##..##,##..##,######,##..##,##..##,##..##
I ####,.##.,.##.,.##.,.##.,.##.,####
J .####,..##.,..##.,..##.,..##.,#.##.,###..
K ###.##,.##.#.,.###..,.###..,.####.,.##.##,###.##
L ####..,.##...,.##...,.##...,.##...,.##..#,######
M ##...##,###.###,#######,##.#.##,##...##,##...##,##...##
N ##...#,###..#,####.#,##.###,##..##,##...#,##...#
O .####.,##..##,##..##,##..##,##..##,##..##,.####.
P #####.,.##.##,.##.##,.####.,.##...,.##...,####..
Q .####.,##..##,##..##,##..##,##.###,##..##,.#####
R #####.,.##.##,.##.##,.####.,.###..,.##.#.,###.##
S .#####,##...#,###...,.####.,...###,#...##,#####.
T ######,#.##.#,..##..,..##..,..##..,..##..,.####.
U ##..##,##..##,##..##,##..##,##..##,##..##,.####.
V ##..##,##..##,##..##,.##.#.,.##.#.,..##..,..##..
W ##.#..#,##.#..#,##.##.#,##.##.#,#######,.##.##.,.##.##.
X ##..##,##..#.,.###..,..##..,..###.,.#..##,##..##
Y ##..##,##..##,.##.#.,..##..,..##..,..##..,.####.
Z ######,#..##.,...##.,..##..,.##...,.##..#,######
0 .####.,##..##,##..##,##..##,##..##,##..##,.####.
1 .##.,###.,.##.,.##.,.##.,.##.,####
2 .####.,##..##,....##,...##.,..##..,.##..#,######
3 .####.,##..##,....##,..###.,....##,##..##,.####.
4 ...##.,..###.,.#.##.,#..##.,######,...##.,..####
5 ######,##...#,#####.,....##,....##,##..##,.####.
6 ..###.,.##...,##....,#####.,##..##,##..##,.####.
7 ######,#...##,...##.,...##.,..##..,..##..,..##..
8 .####.,##..##,##..##,.####.,##..##,##..##,.####.
9 .####.,##..##,##..##,.#####,....##,...##.,.###..
? .####.,##..##,....##,...##.,..##..,......,..##..
! ##,##,##,##,##,..,##
. ..,..,..,..,..,##,##
: ..,##,##,..,##,##,..
' ##,##,#.,..,..,..,..
- ....,....,....,####,....,....,....
"""


def lettered(high):
    """The letters above, {sign: rows of bits}: seven pixels as they are, nine with taller stems, six with shorter ones."""
    pick = {7: range(7), 9: (0, 1, 1, 2, 3, 4, 5, 5, 6), 6: (0, 1, 2, 3, 5, 6)}[high]
    out = {}
    for line in DRAWN.strip().split("\n"):
        sign, rows = line.split(" ")
        rows = rows.split(",")
        out[sign] = np.array([[c == "#" for c in rows[i]] for i in pick])
    return out


def headings(name, tall, small, gap):
    """Capitals of two sizes instead of large and small letters. What is not among them comes from Minecraft's own font."""
    glyphs = [(k, v) for k, v in lettered(tall).items()] + [(k.lower(), v) for k, v in lettered(small).items() if k.isalpha()]
    sheet(name, [(k, np.pad(v, ((tall - len(v), 1), (0, 9 - v.shape[1])))) for k, v in glyphs], 9, tall + 1, tall, gap)


def cut(font, sign, w, h, base):
    """One letter in its cell, its left edge at the left. None if the font does not have it."""
    im = Image.new("L", (w * 2, h))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    d.text((w // 2, base), sign, font=font, fill=255, anchor="ls")
    a = np.asarray(im) > 0
    if not a.any():
        return None
    left = int(np.argmax(a.any(0)))
    return a[:, left:left + w]


def face(name, size, gap):
    """A sheet of letters and the font that uses it; `gap` is the width of a space."""
    fonts = [ImageFont.truetype(str(OUT / f"font/{f}.ttf"), size) for f in ("cinzel", "cinzel_ext")]
    none = [f.getmask("\uffff").getbbox() for f in fonts]
    w, h = size + size // 2, size + size // 2
    base = size + size // 8
    glyphs = []
    for sign in SIGNS:
        for f, tofu in zip(fonts, none):
            a = cut(f, sign, w, h, base) if f.getmask(sign).getbbox() not in (None, tofu) else None
            if a is not None:
                glyphs.append((sign, a))
                break
    sheet(name, glyphs, w, h, base, gap)


def sheet(name, glyphs, w, h, base, gap):
    """Writes cells of one size and the font that uses them, whose letters stand `base` pixels below the top of their cells."""
    rows = -(-len(glyphs) // ACROSS)
    pic = np.zeros((rows * h, ACROSS * w, 4), np.uint8)
    pic[..., :3] = 255
    chars = [["\0"] * ACROSS for _ in range(rows)]
    for i, (sign, a) in enumerate(glyphs):
        y, x = divmod(i, ACROSS)
        pic[y * h:y * h + h, x * w:x * w + w, 3] = a * 255
        chars[y][x] = sign
    (OUT / "textures/font").mkdir(parents=True, exist_ok=True)
    Image.fromarray(pic).save(OUT / f"textures/font/{name}.png", optimize=True)
    write(name, [{"type": "space", "advances": {" ": gap}},
                 {"type": "bitmap", "file": f"dynasty:font/{name}.png", "height": h, "ascent": base, "chars": ["".join(r) for r in chars]}, *VANILLA])


def write(name, providers, space="dynasty"):
    path = OUT.parent / space / f"font/{name}.json"
    path.write_text(json.dumps({"providers": providers}, indent=2) + "\n")


def main():
    headings("title", 9, 7, 4)
    headings("caption", 7, 6, 3)
    face("display", 30, 9)
    for name in ("body", "bold", "italic", "small"):
        write(name, [{"type": "reference", "id": "minecraft:include/space"}, *VANILLA])
    write("default", [{"type": "reference", "id": "minecraft:include/space"}, *VANILLA], space="minecraft")


if __name__ == "__main__":
    main()
