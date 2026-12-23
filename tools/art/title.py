#!/usr/bin/env python3
"""Paints the main menu: a dusk over the Ostrane in five layers that drift apart, and the logo, both in whole pixels.

    python3 tools/art/title.py [preview.png]

Needs numpy and Pillow.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSETS = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty"
OUT = ASSETS / "textures/gui/title"
W, H = 1280, 720
# Painted at twice the size, and then cut into the pixels of the game: every layer has these many and a handful of colours.
S = 2
PIXELS = (512, 288)
SUN = (0.615, 0.565)


def ridge(seed, rough, octaves=9, base=3):
    """A line of hills between 0 and 1 across the picture."""
    r = np.random.default_rng(seed)
    x = np.linspace(0, 1, W * S)
    y, amp, total = np.zeros_like(x), 1.0, 0
    for o in range(octaves):
        n = base * 2 ** o + 2
        k = x * (n - 2)
        i = k.astype(int)
        f = k - i
        # Pointed like rock for high roughness, rounded like meadows for low.
        f = f * f * (3 - 2 * f)
        v = r.uniform(-1, 1, n + 1)
        y += amp * (v[i] * (1 - f) + v[i + 1] * f)
        total += amp
        amp *= rough
    y /= total
    return (y - y.min()) / (y.max() - y.min())


def noise(w, h, cells, seed, octaves=5):
    """Clouds: layered soft noise, 0 to 1."""
    r = np.random.default_rng(seed)
    out, amp, total = np.zeros((h, w), np.float32), 1.0, 0
    for o in range(octaves):
        cx, cy = cells[0] * 2 ** o + 1, cells[1] * 2 ** o + 1
        im = Image.fromarray((r.random((cy, cx)) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
        out += amp * np.asarray(im, np.float32) / 255
        total += amp
        amp *= 0.52
    return out / total


def mix(a, b, k):
    k = np.clip(k, 0, 1)[..., None]
    return np.asarray(a, np.float32) * (1 - k) + np.asarray(b, np.float32) * k


def ramp(stops, v):
    xs = [s[0] for s in stops]
    return np.stack([np.interp(v, xs, [s[1][c] for s in stops]) for c in range(3)], -1).astype(np.float32)


def sky():
    y, x = np.mgrid[0:H, 0:W].astype(np.float32)
    u, v = x / W, y / H
    c = ramp([(0, (24, 26, 52)), (0.22, (52, 44, 80)), (0.4, (124, 72, 92)), (0.52, (214, 116, 78)), (0.6, (250, 176, 96)), (0.7, (255, 206, 130)), (1, (250, 200, 140))], v)
    d = np.hypot((u - SUN[0]) * W / H, v - SUN[1])
    c = mix(c, (255, 214, 140), 0.75 * np.exp(-(d / 0.26) ** 1.2))
    r = np.random.default_rng(4)
    for _ in range(260):
        sx, sy, b = r.integers(0, W), int(r.random() ** 1.6 * H * 0.42), r.uniform(0.2, 1)
        c[sy, sx] = c[sy, sx] * (1 - b * 0.75) + np.array((255, 244, 220)) * b * 0.75
    # Long torn clouds, lit from below where the sun stands.
    n = noise(W, H, (4, 13), 11, 6) - 0.15 * np.abs(v - 0.34) * 4
    body = np.clip((n - 0.46) * 5.5, 0, 1) * np.clip((0.62 - v) * 6, 0, 1)
    under = np.clip((n - np.roll(n, -7, 0)) * 26 + 0.35, 0, 1)
    warm = np.exp(-(d / 0.6) ** 1.5)[..., None]
    lit = np.array((255, 176, 110)) * warm + np.array((168, 92, 104)) * (1 - warm)
    dark = np.array((112, 62, 84)) * warm + np.array((44, 36, 66)) * (1 - warm)
    cloud = dark * (1 - under[..., None]) + lit * under[..., None]
    c = c * (1 - 0.85 * body[..., None]) + cloud * 0.85 * body[..., None]
    c = mix(c, (255, 246, 214), np.clip((0.052 - d) * 160, 0, 1))
    c = mix(c, (255, 226, 160), 0.8 * np.exp(-(np.maximum(d - 0.05, 0) / 0.035)))
    c += r.uniform(-1.3, 1.3, c.shape)
    return Image.fromarray(np.clip(c, 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def land(line, colour, haze, seed, texture=0.16, lit=None):
    """Everything below a line, hazier towards its foot."""
    hh, ww = H * S, W * S
    y = np.arange(hh, dtype=np.float32)[:, None]
    top = line[None, :] * hh
    depth = (y - top) / hh
    n = noise(ww // 2, hh // 2, (70, 40), seed, 4)
    n = np.asarray(Image.fromarray((n * 255).astype(np.uint8)).resize((ww, hh)), np.float32) / 255 - 0.5
    c = mix(colour, haze, depth * 3.2) * (1 + texture * n[..., None] * 2)
    if lit is not None:
        slope = np.gradient(line) * ww
        near = np.exp(-((np.arange(ww) / ww - SUN[0]) / 0.33) ** 2)
        # Faces that look at the sun catch it.
        side = np.where(np.arange(ww) / ww < SUN[0], -slope, slope)
        catch = np.clip(-np.convolve(side, np.ones(15) / 15, "same") * 0.8, 0, 1) * near
        # Ribs of rock run down and outwards from every summit, broken by ledges.
        x = np.arange(ww)[None, :] + (n * 60 + np.sin(np.arange(ww) / 190)[None, :] * depth * hh * 0.8)
        rib = catch[np.clip(x, 0, ww - 1).astype(int)]
        c = mix(c, np.asarray(colour) * 0.62, np.clip(0.75 - rib * 2, 0, 1) * np.exp(-depth * 9) * 0.55)
        c = mix(c, lit, rib * np.clip(n * 3 + 0.8, 0, 1) * np.exp(-depth * 13))
        snow = np.clip((0.47 - y / hh) * 16 + n * 5, 0, 1) * np.exp(-depth * 14)
        c = mix(c, np.array((178, 132, 150)) * (1 - rib[..., None]) + np.array((255, 220, 190)) * rib[..., None], snow * 0.8)
    a = np.clip(depth * hh + 0.5, 0, 1) * 255
    return Image.fromarray(np.dstack([np.clip(c, 0, 255), a]).astype(np.uint8), "RGBA")


def tower(d, x, base, w, h, colour, roof=None, windows=(), crown=True):
    d.rectangle([x, base - h, x + w, base + 80], fill=colour)
    if roof:
        d.polygon([(x - 7, base - h), (x + w + 7, base - h), (x + w / 2, base - h - roof)], fill=shade(colour, 0.82))
        d.line([(x + w / 2, base - h - roof), (x + w / 2, base - h - roof - 26)], fill=shade(colour, 0.7), width=3)
    elif crown:
        d.rectangle([x - 5, base - h - 6, x + w + 5, base - h + 8], fill=colour)
        n = max(3, w // 14)
        step = (w + 10) / (2 * n - 1)
        for i in range(n):
            d.rectangle([x - 5 + 2 * i * step, base - h - 18, x - 5 + (2 * i + 1) * step, base - h - 4], fill=colour)
    for wx, wy in windows:
        d.rounded_rectangle([x + wx, base - h + wy, x + wx + 5, base - h + wy + 13], 2, fill=(255, 208, 120, 255))


def shade(c, k):
    return tuple(int(v * k) for v in c[:3]) + (255,)


def flag(d, x, y, colour):
    d.line([(x, y), (x, y - 40)], fill=(40, 26, 34, 255), width=3)
    d.polygon([(x, y - 40), (x + 34, y - 36), (x + 25, y - 29), (x + 36, y - 20), (x, y - 22)], fill=colour)


def castle(im, x, base):
    d = ImageDraw.Draw(im)
    c = (62, 40, 58, 255)
    back = (82, 54, 70, 255)
    tower(d, x + 150, base, 46, 214, back, 74, [(20, 40), (20, 88)])
    tower(d, x + 236, base, 34, 170, back, 60, [(14, 36)])
    tower(d, x + 60, base, 110, 150, c, None, [(22, 40), (50, 40), (78, 40), (50, 84)])
    tower(d, x + 184, base, 54, 196, c, 92, [(24, 34), (24, 78), (24, 120)])
    tower(d, x, base, 44, 132, c, 66, [(18, 38)])
    tower(d, x + 262, base, 48, 142, c, 70, [(20, 34), (20, 76)])
    d.rectangle([x + 20, base - 70, x + 300, base + 90], fill=c)
    for i in range(17):
        d.rectangle([x + 20 + i * 17, base - 80, x + 29 + i * 17, base - 68], fill=c)
    d.rounded_rectangle([x + 128, base - 44, x + 156, base + 14], 13, fill=(30, 18, 30, 255))
    d.rounded_rectangle([x + 134, base - 34, x + 150, base + 14], 7, fill=(244, 170, 88, 255))
    for wx in (40, 74, 100, 180, 214, 250, 280):
        d.rounded_rectangle([x + wx, base - 48, x + wx + 5, base - 37], 2, fill=(250, 194, 110, 255))
    flag(d, x + 211, base - 300, (176, 40, 40, 255))
    flag(d, x + 114, base - 166, (176, 40, 40, 255))


def pines(im, line, count, size, colour, seed, gap=None):
    d = ImageDraw.Draw(im)
    r = np.random.default_rng(seed)
    for _ in range(count):
        u = r.random()
        if gap and gap[0] < u < gap[1]:
            continue
        x = u * W * S
        y = line[min(int(x), W * S - 1)] * H * S + 6
        h = size * r.uniform(0.55, 1.15)
        k = r.uniform(0.82, 1.12)
        for j in range(7):
            f = j / 7
            ww = h * 0.23 * (1 - f) ** 0.85 * r.uniform(0.85, 1.15)
            yy = y - h * (0.1 + 0.86 * f)
            d.polygon([(x - ww, yy), (x + ww, yy), (x, yy - h * 0.27)], fill=shade(colour, k * (1 + 0.1 * f)))
        d.rectangle([x - 2, y - h * 0.14, x + 2, y + 4], fill=shade(colour, 0.7))


def wanderer(im, x, y, s):
    """A cloaked traveller, seen from behind, looking at what lies ahead."""
    d = ImageDraw.Draw(im)
    dark, cloak, rim = (22, 15, 22, 255), (38, 24, 32, 255), (255, 176, 104, 255)
    p = lambda *q: [(x + a * s, y + b * s) for a, b in q]
    # staff, legs, sword under the cloak
    d.line(p((23, -84), (26, 2)), fill=dark, width=int(2.6 * s))
    d.polygon(p((-8, -20), (-2, -20), (-3, 1), (-10, 1)), fill=dark)
    d.polygon(p((3, -20), (10, -20), (10, 1), (3, 1)), fill=dark)
    d.line(p((-12, -36), (-27, -4)), fill=dark, width=int(3 * s))
    d.line(p((-15, -39), (-8, -35)), fill=dark, width=int(3 * s))
    d.polygon(p((-8, -62), (8, -62), (14, -46), (17, -16), (21, -8), (9, -12), (2, -7), (-8, -12), (-19, -7), (-15, -24), (-13, -48)), fill=cloak)
    d.polygon(p((10, -56), (23, -50), (24, -44), (11, -46)), fill=cloak)
    d.ellipse([x - 7.5 * s, y - 78 * s, x + 7.5 * s, y - 60 * s], fill=cloak)
    d.polygon(p((-8, -68), (0, -82), (8, -68), (10, -58), (-10, -58)), fill=cloak)
    # The low sun draws a line down the side that faces it.
    d.line(p((1, -81), (8, -68), (10, -58), (14, -46), (17, -17), (20, -9)), fill=rim, width=max(1, int(1.3 * s)))
    d.line(p((24.4, -84), (27.4, 1)), fill=rim, width=max(1, int(0.8 * s)))
    d.line(p((10, -56), (22, -51)), fill=rim, width=max(1, int(s)))


def grass(im, line, seed, count, tall, colours):
    d = ImageDraw.Draw(im)
    r = np.random.default_rng(seed)
    for _ in range(count):
        x = r.uniform(0, W * S - 1)
        y = line[int(x)] * H * S + r.uniform(0, 60) ** 1.0
        h = tall * r.uniform(0.35, 1)
        lean = r.uniform(-0.35, 0.5) * h
        c = colours[r.integers(len(colours))]
        d.polygon([(x - 2, y + 4), (x + 2, y + 4), (x + lean, y - h)], fill=c + (255,))


def pixels(im, colours, bright=()):
    """Cuts a painting into whole pixels of a few flat colours. What is bright and thin, as windows and stars are, is kept."""
    a = np.asarray(im.convert("RGBA").resize(PIXELS, Image.BOX))
    rgb, seen = a[..., :3].copy(), a[..., 3] >= 128
    # The palette comes from what is seen, never from what lies under the clear parts.
    strip = Image.fromarray(rgb[seen][None], "RGB")
    palette = strip.quantize(colours, Image.MEDIANCUT, kmeans=3)
    flat = np.asarray(Image.fromarray(rgb, "RGB").quantize(palette=palette, dither=Image.Dither.NONE).convert("RGB")).copy()
    for colour, near in bright:
        hit = np.abs(rgb.astype(int) - colour).sum(-1) < near
        flat[hit] = colour
    return Image.fromarray(np.dstack([flat, seen * 255]).astype(np.uint8), "RGBA")


def paint():
    layers = {"sky": pixels(sky(), 26)}
    far = 0.60 - 0.235 * ridge(21, 0.53) ** 1.25 * (0.72 + 0.28 * np.cos(np.linspace(-2.6, 3.0, W * S)))
    layers["far"] = pixels(land(far, (112, 74, 104), (232, 146, 108), 1, 0.05, (255, 186, 132)), 9)

    mid = 0.665 - 0.10 * ridge(35, 0.42, 8, 2)
    ux = np.linspace(0, 1, W * S)
    mid -= 0.085 * np.exp(-((ux - 0.765) / 0.085) ** 4)
    castle_at = int(0.70 * W * S)
    crag = land(mid, (72, 48, 66), (196, 116, 92), 2, 0.08, (240, 150, 100))
    body = Image.new("RGBA", crag.size)
    castle(body, castle_at, int(mid[castle_at + 170] * H * S) + 16)
    # Mist climbs the walls from the valley.
    a = np.asarray(body, np.float32).copy()
    foot = mid[castle_at + 170] * H * S
    k = np.clip((np.arange(H * S) - foot + 150) / 330, 0, 0.4)[:, None]
    a[..., :3] = mix(a[..., :3], (214, 132, 100), np.broadcast_to(k, a.shape[:2]))
    body = Image.fromarray(a.astype(np.uint8), "RGBA")
    pines(crag, mid, 240, 46, (64, 42, 58, 255), 5, (0.70, 0.83))
    layers["mid"] = pixels(Image.alpha_composite(body, crag), 14, [((255, 208, 120), 150), ((176, 40, 40), 90)])

    near = 0.80 - 0.105 * ridge(52, 0.4, 7, 2)
    wood = land(near, (42, 30, 42), (112, 66, 66), 3, 0.08)
    pines(wood, near, 360, 112, (38, 26, 38, 255), 6, (0.165, 0.325))
    layers["near"] = pixels(wood, 7)

    front = 0.93 - 0.05 * ridge(70, 0.35, 6, 2) - 0.115 * np.exp(-((ux - 0.215) / 0.15) ** 2)
    hill = land(front, (27, 19, 26), (14, 10, 14), 4, 0.1)
    grass(hill, front, 8, 5200, 34, [(30, 21, 27), (40, 27, 30), (24, 17, 23), (58, 36, 34)])
    at = int(0.235 * W * S)
    wanderer(hill, at, int(front[at] * H * S) + 10, 2.55)
    grass(hill, front + 0.012, 9, 1800, 24, [(28, 19, 25), (22, 15, 21)])
    layers["front"] = pixels(hill, 7, [((255, 176, 104), 190)])
    return layers


def logo():
    """Chiselled gold, one texel to a pixel: five shades in clear bands, lit from the upper left."""
    w, h = 320, 80
    f = ImageFont.truetype(str(ASSETS / "font/cinzel.ttf"), 56)
    try:
        f.set_variation_by_axes([900])
    except OSError:
        pass
    text = "DYNASTY"
    im = Image.new("1", (w, h))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    gap = 4
    widths = [round(d.textlength(c, font=f)) for c in text]
    x = (w - sum(widths) - gap * (len(text) - 1)) // 2
    for c, cw in zip(text, widths):
        d.text((x, 66), c, font=f, fill=1, anchor="ls")
        x += cw + gap
    m = np.asarray(im)
    at = lambda dx, dy: np.roll(m, (dy, dx), (0, 1))  # noqa: E731
    rows = np.flatnonzero(m.any(1))
    y = np.broadcast_to(((np.arange(h) - rows[0]) / (rows[-1] - rows[0]))[:, None], m.shape)
    out = np.zeros((h, w, 4), np.uint8)
    around = lambda n: np.any([at(a, b) for a in range(-n, n + 1) for b in range(-n, n + 1) if abs(a) + abs(b) <= n], 0)  # noqa: E731
    rim = around(2)
    out[np.roll(rim, (3, 0), (0, 1))] = (18, 9, 12, 255)
    out[rim] = (44, 22, 16, 255)
    for top, colour in ((0, (250, 220, 142)), (0.3, (232, 182, 92)), (0.55, (188, 128, 56)), (0.68, (240, 196, 112)), (0.86, (204, 146, 70))):
        out[m & (y >= top)] = colour + (255,)
    out[m & ~(at(-1, 0) & at(0, -1))] = (132, 80, 34, 255)
    out[m & ~(at(1, 0) & at(0, 1))] = (255, 244, 200, 255)
    return Image.fromarray(out, "RGBA")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    layers = paint()
    for name, im in layers.items():
        if name == "sky":
            im = im.convert("RGB")
        im.save(OUT / f"{name}.png")
    mark = logo()
    mark.save(OUT / "logo.png")
    if len(sys.argv) > 1:
        out = layers["sky"]
        for n in ("far", "mid", "near", "front"):
            out = Image.alpha_composite(out, layers[n])
        out.alpha_composite(mark, (96, 16))
        out.convert("RGB").resize((PIXELS[0] * 3, PIXELS[1] * 3), Image.NEAREST).save(sys.argv[1])


if __name__ == "__main__":
    main()
