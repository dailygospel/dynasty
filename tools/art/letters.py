#!/usr/bin/env python3
"""DYNASTY's titles in pixels, one texel to a pixel of the interface and no smoothing: headings are lettered by hand below, after
inscriptions; the name of the game and of great places is Cinzel, large enough to be cut without a loss.

    python3 tools/art/letters.py

Everything that is read uses Minecraft's own letters (see the providers below); only titles have a face of their own.
"""
import json
import unicodedata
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


# What other languages put over their letters, two pixels high and one above the letter.
MARKS = {"\u0300": "##.,.##", "\u0301": ".##,##.", "\u0302": ".##.,#..#", "\u0303": ".#.#,#.#.", "\u0304": "....,####", "\u0306": "#..#,.##.", "\u0307": "##,##", "\u0308": "##.##,##.##",
         "\u030a": ".##.,.##.", "\u030b": ".#.#,#.#.", "\u030c": "#..#,.##."}
BELOW = {"\u0327", "\u0328", "\u0326"}


def marked(letters):
    """All letters of the Latin alphabets of Europe that are one of `letters` with a mark: (sign, rows of bits, three rows of it above the letter and one below)."""
    out = []
    for sign in map(chr, range(0xC0, 0x180)):
        parts = unicodedata.normalize("NFD", sign)
        if len(parts) != 2 or parts[0] not in letters or parts[1] not in MARKS and parts[1] not in BELOW:
            continue
        a = np.pad(letters[parts[0]], ((3, 1), (0, 0)))
        middle = a.shape[1] / 2
        if parts[1] in BELOW:
            a[-1, int(middle):int(middle) + 2] = True
        else:
            m = np.array([[c == "#" for c in r] for r in MARKS[parts[1]].split(",")])
            wide = max(a.shape[1], m.shape[1])
            a = np.pad(a, ((0, 0), (0, wide - a.shape[1])))
            left = round((wide - m.shape[1]) / 2)
            a[:2, left:left + m.shape[1]] = m
        out.append((sign, a))
    return out


def headings(name, tall, small, gap):
    """Capitals of two sizes instead of large and small letters. What is not among them comes from Minecraft's own font."""
    large, little = lettered(tall), {k.lower(): v for k, v in lettered(small).items() if k.isalpha()}
    glyphs = [*large.items(), *little.items()]
    plain = sheet(name, [(k, np.pad(v, ((tall - len(v), 1), (0, 9 - v.shape[1])))) for k, v in glyphs], 9, tall + 1, tall)
    foreign = sheet(name + "_marked", [(k, np.pad(v, ((tall + 4 - len(v), 0), (0, 9 - v.shape[1])))) for k, v in marked(large) + marked(little)], 9, tall + 4, tall + 3)
    write(name, [space(gap), plain, foreign, *VANILLA])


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
    write(name, [space(gap), sheet(name, glyphs, w, h, base), *VANILLA])


def space(gap):
    return {"type": "space", "advances": {" ": gap}}


def sheet(name, glyphs, w, h, base):
    """Writes cells of one size and says how a font uses them; the letters stand `base` pixels below the top of their cells."""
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
    return {"type": "bitmap", "file": f"dynasty:font/{name}.png", "height": h, "ascent": base, "chars": ["".join(r) for r in chars]}


def write(name, providers):
    path = OUT / f"font/{name}.json"
    path.write_text(json.dumps({"providers": providers}, indent=2) + "\n")


def main():
    headings("title", 9, 7, 4)
    headings("caption", 7, 6, 3)
    face("display", 30, 9)
    for name in ("body", "bold", "italic", "small"):
        write(name, [{"type": "reference", "id": "minecraft:include/space"}, *VANILLA])


if __name__ == "__main__":
    main()
