"""What DYNASTY's people wear and are made of: paints for figure.py.

A paint gets places on the body and a Spot (which way they face, how dark the corner is, how close a sharp edge) and answers
with colours. Colours come from ramps that shift in hue as well as in brightness, light falls from above, and every pattern
is a thing somebody made: folds, stitches, rings, rivets. No grain for grain's sake.
"""
import numpy as np

from paint import _hash, noise


def ramp(*colours):
    """Seven steps from the deepest shadow to the brightest light, made from three or more given ones."""
    given = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in colours], float)
    at = np.linspace(0, len(given) - 1, 7)
    return np.stack([np.interp(at, range(len(given)), given[:, k]) for k in range(3)], axis=1)


# Cloth
WOOL = ramp("2a2119", "5b4a34", "8c7553", "b89d74", "d2bc96")
LINEN = ramp("5b4c3b", "94815f", "c4b18a", "e2d4b4", "f4ebd4")
MADDER = ramp("2a0a10", "5c1719", "962a25", "bd4a36", "d87455")
WINE = ramp("1d0817", "41102b", "6d1f42", "93365a", "b75d78")
MOSS = ramp("141c14", "2c3b22", "4c5e30", "728345", "9aa765")
FOREST = ramp("0c1a17", "173229", "27523c", "41744f", "69966a")
WOAD = ramp("0f1829", "1f3350", "355778", "56809b", "86abb9")
NIGHT = ramp("0b0d1f", "181c3b", "2a3159", "454f7c", "6a76a2")
OCHRE = ramp("3a1f0c", "744316", "ad7426", "d19d41", "ebc673")
RUSSET = ramp("2a120b", "5a2a14", "8d4a22", "b56e39", "d3965c")
SOOT = ramp("0d0c10", "1f1d22", "35323a", "504c55", "716c74")
SHROUD = ramp("0b1620", "172b36", "28444d", "42656a", "658a88")
GREY = ramp("1f1f24", "3e3f45", "64656a", "8d8d8f", "b4b2ae")
# Hide, hair, skin
HIDE = ramp("1f110b", "442616", "6e4224", "97643a", "bd8b58")
DARKHIDE = ramp("120b0a", "281a14", "432d20", "624530", "866347")
TANNED = ramp("38200f", "6d431f", "a06b36", "c69354", "e2b97f")
SKIN = ramp("5e2f25", "95543c", "c98360", "e3a881", "f5cba6")
TAN = ramp("43201a", "74402a", "a8693f", "c98d5d", "e2b084")
PALE = ramp("6f3d38", "ab6d5e", "dca08a", "f0c4ad", "fde2cd")
DEEP = ramp("24110f", "44231b", "6f3f2b", "94603f", "b88459")
CLAY = ramp("0c211f", "1d423b", "376a5b", "5f9480", "93bda4")
BROWN_HAIR = ramp("160c08", "321d11", "53331c", "7a502e", "a47747")
BLACK_HAIR = ramp("08070c", "17151d", "2a2731", "454150", "68637a")
RED_HAIR = ramp("2b0c06", "5e1f0c", "963e17", "c56829", "e59a52")
GREY_HAIR = ramp("2c2a2c", "575455", "85817e", "b0aba4", "d5d0c6")
BLOND_HAIR = ramp("46290f", "7f561f", "b8873a", "dcb260", "f4d894")
# Metal, wood, the rest
STEEL = ramp("20252f", "444d5b", "76828f", "aebac3", "eef4f6")
IRON = ramp("131418", "2b2d33", "494c54", "71757c", "a5a9ac")
RUST = ramp("1c110e", "422519", "744126", "a3683f", "c39468")
BRASS = ramp("33190a", "6f4412", "b27d22", "e0b448", "fff0a8")
VERDIGRIS = ramp("0a221f", "1b4a42", "36796a", "64a890", "a8dcbf")
OAK = ramp("20120b", "422917", "6b4727", "946a3f", "bb935f")
STRAW = ramp("4a3010", "8b6524", "c49a43", "e6c66b", "faeaa5")
BONE = ramp("4f4436", "8d7e64", "c4b594", "e6dbbd", "f9f4e2")
WOLF = ramp("1a191c", "3a383b", "625f60", "918d89", "c4bfb6")
BEAR = ramp("150d0a", "322117", "553a28", "7e5b40", "aa8661")
FOX = ramp("2b0f07", "672b10", "a9551f", "d58943", "f2c288")


# More of all that, for people who should not look alike
ROSY = ramp("632d2a", "9c5447", "d18b72", "ecb79d", "f9d9c4")
OLIVE = ramp("3d2a18", "6d4c2c", "a07a4a", "c39c68", "ddbf8d")
GOLDEN = ramp("4c2a18", "845030", "bd8450", "dcab74", "f0cd9c")
UMBER = ramp("331a12", "5c3220", "87543a", "ab7550", "cc9a72")
EBONY = ramp("150b0b", "2c1814", "4b2b20", "6b4231", "8f6048")
AUBURN = ramp("1f0b08", "481a10", "72301b", "97502c", "c07f4c")
CHESTNUT = ramp("1c0e08", "432412", "6b4021", "916034", "bb8d58")
ASH = ramp("33291e", "5f4f3a", "8f7b5c", "b8a581", "dccda9")
WHITE_HAIR = ramp("4b4a4e", "7d7c7f", "b2b0ae", "d8d5cf", "f1eee6")
TEAL = ramp("0a1c20", "163a3f", "27605f", "468783", "7fb0a6")
PLUM = ramp("190e1e", "35203f", "57385f", "7a5682", "a585a8")
SAGE = ramp("23281e", "444d38", "6e785a", "96a07e", "bec4a4")
SLATE = ramp("15191f", "2b333d", "485462", "6b7988", "98a4ae")
BRICK = ramp("2b120d", "5a261a", "8c412c", "b36247", "d59174")
SAND = ramp("40311f", "755d3d", "a88b60", "cdb286", "e8d5af")
UMBRA = ramp("1c130d", "3b2a1c", "5f4631", "836548", "ab8c69")
ROSE = ramp("3b1a20", "6f3840", "a45f63", "c98a88", "e6b7ae")
SKY = ramp("22303e", "456078", "7396ac", "9fbcc9", "cbdde0")
RAM = ramp("4a4034", "857861", "bfb193", "ded3b8", "f3ecd9")

# Cloth, hair and skin that are dyed only when somebody puts them on. A paint uses them like any other colours; what it makes of
# them is written down as a place between shadow and light instead of a colour, see Dyes.
SLOTS = ("skin", "hair", "eyes", "a", "b", "c", "d")
DYE = {k: np.zeros((7, 3)) for k in SLOTS}
MARK = 1000.0


def marked(on):
    """While marked, a dye paints (light, share, number of the slot) times MARK; otherwise nothing at all."""
    for n, k in enumerate(SLOTS):
        for i in range(7):
            DYE[k][i] = np.array([i / 6, 1, n + 1]) * MARK if on else 0


def dyed(plain_, dye, ramps):
    """The picture that results when every slot gets its colours; the game does the same in Dyes.java."""
    out = plain_[..., :3].astype(float)
    for n, k in enumerate(SLOTS):
        there = dye[..., 2] == n + 1
        if there.any():
            c = ramps[k]
            v = dye[there][:, 0] / 255 * 6
            i = np.minimum(v.astype(int), 5)
            f = (v - i)[:, None]
            out[there] += (c[i] * (1 - f) + c[i + 1] * f) * (dye[there][:, 1:2] / 127.0)
    return np.dstack([np.clip(np.round(out), 0, 255).astype(np.uint8), plain_[..., 3]])


SHADES = 9


def tone(colours, v):
    """Between two steps of a ramp. Few shades with a clear step between them, as Minecraft's own textures have: see SHADES."""
    v = np.clip(np.round(np.clip(v, 0, 1) * (SHADES - 1)) / (SHADES - 1), 0, 1) * (len(colours) - 1)
    i = np.minimum(v.astype(int), len(colours) - 2)
    f = (v - i)[..., None]
    return colours[i] * (1 - f) + colours[i + 1] * f


def lit(p, s, v, soft=1.0):
    """Light from above, dark in the corners."""
    return v + soft * (0.13 * s.n[1] + 0.04 * s.n[2]) - 0.46 * s.dark


def cell(p, fine, *more):
    q = np.floor(np.asarray(p) / fine + 1e-3).astype(int)
    return q


def around(p, s):
    """How far a place lies along the way around the body."""
    return p[..., 0] * abs(s.n[2]) * np.sign(s.n[2] or 1) + p[..., 2] * abs(s.n[0]) * -np.sign(s.n[0] or 1)


def cloth(colours, folds=1.0, seed=0, light=0.5, weave=0.035, joints=()):
    """Falls in folds; `joints` are heights at which it creases."""
    def f(p, s):
        a = noise(p, (1.5, 9, 1.5), seed)
        b = noise(p + 40, (3.2, 14, 3.2), seed + 1)
        ridge = 1 - np.abs(2 * a - 1)
        v = light + folds * (0.30 * (ridge - 0.62) + 0.22 * (b - 0.5))
        for y in joints:
            near = np.exp(-((p[..., 1] - y) / 1.3) ** 2)
            crease = noise(p + 7, (3.0, 0.8, 3.0), seed + 2)
            v = v + near * 0.34 * (crease - 0.5)
        q = cell(p, s.fine)
        v = v + weave * (((q[..., 0] + q[..., 1] + q[..., 2]) % 2) - 0.5)
        return tone(colours, lit(p, s, v + 0.05 * s.edge))
    return f


def quilt(colours, seed=0, light=0.5, across=1.5):
    """A gambeson: stuffed channels with a seam between them."""
    def f(p, s):
        u = np.where(abs(s.n[2]) > 0.7, p[..., 0], np.where(abs(s.n[0]) > 0.7, p[..., 2], (p[..., 0] - np.sign(s.n[0] * s.n[2] or 1) * p[..., 2]) * 0.7))
        # A channel of two pixels and a seam of one.
        t = np.floor(u / s.fine + 1e-3) % max(2, round(across / s.fine + 1))
        v = light + np.where(t == 0, -0.2, 0.06) + 0.1 * (noise(p, (2, 3, 2), seed) - 0.5)
        return tone(colours, lit(p, s, v))
    return f


def leather(colours, seed=0, light=0.46, stitch=None, worn=1.0):
    """Smooth, dark where it is handled, bright where it is rubbed. `stitch` is the colour of its seams."""
    def f(p, s):
        v = light + 0.2 * (noise(p, (2.6, 3.4, 2.6), seed) - 0.5) + 0.1 * (noise(p, (0.9, 1.2, 0.9), seed + 1) - 0.5)
        scratch = noise(p + p[..., 1:2] * [1.2, 0, 1.2], (0.5, 5, 0.5), seed + 2) > 0.84
        v = v + 0.10 * worn * scratch + 0.26 * worn * s.edge
        return tone(colours, lit(p, s, v))
    return f


def metal(colours, seed=0, light=0.42, rust=0.0, polish=1.0, dents=0.6):
    """Every face mirrors sky or ground; edges catch the light."""
    def f(p, s):
        sky = 0.5 + 0.5 * float(np.dot(s.n, (-0.32, 0.74, 0.59)))
        sweep = np.sin(p[..., 1] * 0.9 + p[..., 0] * 0.35 - p[..., 2] * 0.35 + seed)
        v = light + polish * (0.34 * (sky - 0.5) + 0.12 * sweep) + 0.16 * dents * (noise(p, (1.8, 1.8, 1.8), seed) - 0.5)
        v = np.where(noise(p + p[..., :1] * [0, 1.5, 0], (4, 0.42, 4), seed + 3) > 0.86, v + 0.1 * polish, v)
        v = lit(p, s, v, 0.7) + 0.34 * s.edge
        c = tone(colours, v)
        if rust:
            k = noise(p, (1.6, 2.2, 1.6), seed + 9) + 0.35 * (noise(p, (0.6, 0.6, 0.6), seed + 5) - 0.5) + 0.25 * s.dark
            c = np.where((k > 1.05 - rust * 0.6)[..., None], tone(RUST, v * 0.9), c)
        return c
    return f


def mail(colours, seed=0, light=0.4):
    """Rows of rings, each hanging in the gap of the two above."""
    def f(p, s):
        u = np.where(abs(s.n[2]) > 0.7, p[..., 0], np.where(abs(s.n[0]) > 0.7, p[..., 2], (p[..., 0] - np.sign(s.n[0] * s.n[2] or 1) * p[..., 2]) * 0.7))
        row = np.floor(p[..., 1] / s.fine + 1e-3).astype(int)
        col = np.floor(u / s.fine + 1e-3).astype(int)
        v = light + np.where((row + col) % 2 == 0, 0.2, -0.12) + 0.16 * (noise(p, (2.4, 4, 2.4), seed) - 0.5)
        return tone(colours, lit(p, s, v))
    return f


def scales(colours, seed=0, light=0.44, wide=1.5, high=1.5, edge=None):
    """Overlapping plates, each with a bright lower rim."""
    def f(p, s):
        u = np.where(abs(s.n[2]) > 0.7, p[..., 0], np.where(abs(s.n[0]) > 0.7, p[..., 2], (p[..., 0] - np.sign(s.n[0] * s.n[2] or 1) * p[..., 2]) * 0.7))
        row = np.floor(p[..., 1] / high)
        t = p[..., 1] / high - row
        a = (u / wide + 0.5 * (row % 2)) % 1.0
        k = np.floor(u / wide + 0.5 * (row % 2)).astype(int)
        v = light + 0.24 * (_hash(k, row.astype(int), k * 0, seed) - 0.5) + 0.22 * (0.5 - t)
        v = np.where(t < 0.34, v + 0.14, v)
        v = np.where(t > 0.67, v - 0.2, v)
        v = np.where(a < 0.5 / wide, v - 0.18, v)
        c = tone(colours, lit(p, s, v))
        return np.where(((t < 0.34) & (a >= 0.5 / wide))[..., None], tone(edge, lit(p, s, v)), c) if edge is not None else c
    return f


def fur(colours, seed=0, light=0.5):
    def f(p, s):
        a = noise(p + p[..., 1:2] * [0.25, 0, 0.25], (0.7, 2.4, 0.7), seed)
        b = noise(p, (2.6, 3.2, 2.6), seed + 1)
        v = light + 0.62 * (a - 0.5) + 0.26 * (b - 0.5)
        return tone(colours, lit(p, s, v))
    return f


def hair(colours, seed=0, light=0.46, shine=29.6):
    """Strands, with a band of light where the head turns towards the sky."""
    def f(p, s):
        a = noise(p, (0.55, 7, 0.55), seed)
        v = light + 0.5 * (a - 0.5) + 0.14 * (noise(p, (2, 5, 2), seed + 1) - 0.5)
        v = v + 0.26 * np.exp(-((p[..., 1] - shine - 0.8 * (a - 0.5)) / 0.75) ** 2) + 0.12 * s.edge
        return tone(colours, lit(p, s, v))
    return f


def flesh(colours, seed=0, light=0.6):
    def f(p, s):
        v = light + 0.1 * (noise(p, (2.2, 2.6, 2.2), seed) - 0.5)
        return tone(colours, lit(p, s, v, 0.9) + 0.04 * s.edge)
    return f


def wood(colours, seed=0, light=0.48, axis=1):
    def f(p, s):
        size = [0.7, 0.7, 0.7]
        size[axis] = 7
        v = light + 0.42 * (noise(p, size, seed) - 0.5) + 0.2 * s.edge
        return tone(colours, lit(p, s, v))
    return f


def plait(colours, seed=0, light=0.52):
    """Plaited straw."""
    def f(p, s):
        q = cell(p, s.fine)
        r = np.sqrt(p[..., 0] ** 2 + p[..., 2] ** 2)
        ring = np.floor((r if abs(s.n[1]) > 0.5 else p[..., 1]) / 1.0).astype(int)
        v = light + np.where((q[..., 0] + q[..., 2] + ring) % 3 == 0, -0.16, 0.05) + 0.12 * (ring % 2 - 0.5) + 0.12 * s.edge
        return tone(colours, lit(p, s, v))
    return f


def plain(colour, shine=False):
    def f(p, s):
        c = np.broadcast_to(np.asarray(colour, float), (*p.shape[:-1], 3)).copy()
        return np.concatenate([c, np.full((*p.shape[:-1], 1), 1.0 if shine else 0.0)], axis=-1)
    return f


def even(colours, light=0.5):
    """No pattern at all, only light."""
    return lambda p, s: tone(colours, lit(p, s, np.full(p.shape[:-1], light)) + 0.12 * s.edge)


def over(base, *layers):
    """Paints on top: each layer is (test, paint or colour); the test tells which places it covers."""
    def f(p, s):
        c = base(p, s)
        for test, paint in layers:
            m = np.broadcast_to(test(p, s), p.shape[:-1])
            if not m.any():
                continue
            d = paint(p, s) if callable(paint) else np.broadcast_to(np.asarray(paint, float), (*p.shape[:-1], 3))
            if d.shape[-1] != c.shape[-1]:
                c, d = (np.concatenate([x, np.zeros((*x.shape[:-1], 1))], axis=-1) if x.shape[-1] == 3 else x for x in (c, d))
            c = np.where(m[..., None], d, c)
        return c
    return f


def cut(base, test):
    """Leaves out what the test covers: a hole, through which one sees what lies under it."""
    def f(p, s):
        c = np.array(base(p, s), float)
        c[np.broadcast_to(test(p, s), c.shape[:-1])] = np.nan
        return c
    return f


def torn(base, top, long, seed=0):
    """A hem in tatters: strips a pixel wide, the longest `long` below `top`."""
    def gone(p, s):
        strip = np.floor(around(p, s) + 1e-3).astype(int)
        deep = 0.25 + 0.75 * _hash(strip, strip * 0 + int(round(s.n[2] * 2 + s.n[0])), strip * 0, seed)
        return p[..., 1] < top - np.round(deep * long / s.fine) * s.fine
    return cut(base, gone)


# ---- tests for layers

def reach(x, a, b, fine):
    """Whether texels lie between two edges. What is thinner than a texel gets the whole of the one it lies in: nothing on a person
    is smaller than a pixel, and nothing that was meant to be seen gets lost."""
    if b - a < fine - 1e-3:
        a = np.floor((a + b) / 2 / fine + 1e-3) * fine
        b = a + fine
    return (x >= a - 1e-3) & (x < b - 1e-3)


def band(y0, y1):
    return lambda p, s: reach(p[..., 1], y0, y1, s.fine)


def ahead(x0, x1, y0=-99, y1=99):
    """On the front, between two distances from the middle."""
    return lambda p, s: (s.n[2] > 0.3) & reach(p[..., 0], x0, x1, s.fine) & reach(p[..., 1], y0, y1, s.fine)


def every(test, step, on=1, axis="around"):
    """Broken into dashes: stitches, rivets, embroidery."""
    def f(p, s):
        u = p[..., 1] if axis == "up" else p[..., 0] if abs(s.n[2]) > 0.7 else p[..., 2] if abs(s.n[0]) > 0.7 else (p[..., 0] + p[..., 2]) * 0.7
        long = max(2, round(step * 0.5 / s.fine))
        return test(p, s) & (np.floor(u / s.fine + 1e-3).astype(int) % long < max(1, min(long - 1, round(on * 0.5 / s.fine))))
    return f


def blots(share, size, seed):
    return lambda p, s: noise(p, (size, size, size), seed) > 1 - share


def stamp(rows, x, y, front=0.25, mirror=False, letter=None, z=None):
    """A small picture on the front, upper left corner at (x, y) as the viewer sees it (x counts from the figure's right).
    Give the letter this layer paints; `mirror` puts the same on the other side of the nose. A letter is a whole texel: signs that
    were drawn for half pixels keep their middle and grow to twice the size."""
    wide = max(map(len, rows))
    grid = np.array([[c == letter for c in r.ljust(wide, ".")] for r in rows])

    def f(p, s):
        if s.n[2] < front:
            return np.zeros(p.shape[:-1], bool)
        px, k = p[..., 0], s.fine
        # Around the same middle, on the grid of the texels.
        left = np.round((x + wide * 0.25 - wide * k / 2) / k) * k
        top = np.round((y - len(rows) * 0.25 + len(rows) * k / 2) / k) * k
        j = np.floor((top - p[..., 1]) / k + 1e-3).astype(int)
        hit = np.zeros(p.shape[:-1], bool)
        for q in ((px, -px) if mirror else (px,)):
            i = np.floor((q - left) / k + 1e-3).astype(int)
            ok = (i >= 0) & (j >= 0) & (i < grid.shape[1]) & (j < grid.shape[0])
            if z is not None:
                ok &= p[..., 2] > z
            hit |= ok & grid[np.clip(j, 0, grid.shape[0] - 1), np.clip(i, 0, grid.shape[1] - 1)]
        return hit
    return f


def picture(rows, x, y, colours, **more):
    """All letters of a stamp at once: {letter: paint or colour}."""
    return [(stamp(rows, x, y, letter=k, **more), c) for k, c in colours.items()]
