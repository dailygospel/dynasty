#!/usr/bin/env python3
"""Paints the spirit of a wolf on the sheet that Minecraft's wolf is cut from: fur of mist, signs of light, and paws that are hardly there.

    python3 tools/art/spirits.py [preview.png]
"""
import random
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/textures/entity/spirit_wolf.png"
FUR = [(12, 66, 78), (22, 96, 104), (40, 134, 134), (78, 184, 170), (134, 226, 204), (206, 255, 238)]
LIGHT = (236, 255, 248)
# Boxes on the sheet: corner, then width, height and depth.
HEAD, EAR, SNOUT = (0, 0, 6, 6, 4), (16, 14, 2, 2, 1), (0, 10, 3, 3, 4)
BODY, MANE, LEG, TAIL = (18, 14, 6, 9, 6), (21, 0, 8, 6, 7), (0, 18, 2, 8, 2), (9, 18, 2, 8, 2)


def faces(box):
    """Name, corner and size of every side of a box."""
    u, v, w, h, d = box
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
            "back": (u + 2 * d + w, v + d, w, h)}


def fur(im, box, rng, tone, alpha):
    """Strands that run along the box, each darker at its root. ``tone`` and ``alpha`` go from the box's start to its end."""
    for name, (x0, y0, w, h) in faces(box).items():
        for x in range(w):
            strand, left = rng.uniform(-0.8, 0.8), 0
            for y in range(h):
                if left <= 0:
                    strand, left = rng.uniform(-0.9, 0.9), rng.randint(2, 4)
                    root = True
                t = y / max(1, h - 1) if name not in ("top", "bottom") else float(name == "bottom")
                k = tone[0] + (tone[1] - tone[0]) * t + strand - (0.9 if root else 0) + (0.5 if name == "top" else -0.7 if name == "bottom" else 0)
                a = alpha[0] + (alpha[1] - alpha[0]) * t
                im.putpixel((x0 + x, y0 + y), (*FUR[max(0, min(5, round(k)))], round(a + rng.uniform(-8, 8))))
                left -= 1
                root = False


def dots(im, box, side, pixels, colour=LIGHT, alpha=255):
    x0, y0, w, h = faces(box)[side]
    for x, y in pixels:
        assert 0 <= x < w and 0 <= y < h, (side, x, y)
        im.putpixel((x0 + x, y0 + y), (*colour, alpha))


def main():
    rng = random.Random(9)
    im = Image.new("RGBA", (64, 32))
    fur(im, HEAD, rng, (3.2, 2.4), (225, 215))
    fur(im, EAR, rng, (1.4, 2.6), (220, 220))
    fur(im, SNOUT, rng, (3.6, 3.2), (225, 215))
    fur(im, MANE, rng, (3.4, 2.2), (215, 195))
    fur(im, BODY, rng, (2.4, 1.9), (195, 170))
    fur(im, LEG, rng, (2.3, 3.4), (190, 46))
    fur(im, TAIL, rng, (2.2, 4.2), (190, 90))
    # Eyes that burn, with a brow above them, and a dark nose.
    dots(im, HEAD, "front", [(0, 3), (5, 3)])
    dots(im, HEAD, "front", [(1, 3), (4, 3)], (124, 246, 255))
    dots(im, HEAD, "front", [(0, 2), (1, 2), (4, 2), (5, 2)], FUR[0], 235)
    dots(im, HEAD, "front", [(2, 0), (3, 0), (2, 1), (3, 1)], FUR[5], 240)
    dots(im, SNOUT, "front", [(1, 0)], (6, 30, 40))
    dots(im, SNOUT, "front", [(0, 2), (1, 2), (2, 2)], FUR[1], 230)
    # A sign on either shoulder and a line of light along the back.
    for side in ("left", "right"):
        dots(im, MANE, side, [(3, 0), (2, 1), (4, 1), (3, 2), (3, 3), (2, 4), (4, 4), (3, 5)])
        dots(im, MANE, side, [(3, 1), (3, 4)], (124, 246, 255))
        dots(im, BODY, side, [(2, 1), (3, 2), (2, 3), (3, 4), (2, 5), (3, 6)], (152, 250, 226), 230)
    for box in (MANE, BODY):
        for side in ("front", "back"):
            w, h = faces(box)[side][2:]
            dots(im, box, side, [(w // 2 - i, y) for y in range(h) for i in (0, 1)], (170, 250, 228), 225)
    im.save(OUT)
    if len(sys.argv) > 1:
        back = Image.new("RGBA", (640, 320), (70, 74, 82, 255))
        back.alpha_composite(im.resize((640, 320), Image.NEAREST))
        back.save(sys.argv[1])


if __name__ == "__main__":
    main()
