"""Paint for DYNASTY's models: colours come in short ramps, and a material decides which step of its ramp a texel gets.

A material is a function of where on the model a texel lies, so patterns run on from one box to the next and a sleeve keeps
its folds across the elbow. Every material takes an array of points (h, w, 3) in body space, the side of the box they lie on
and the box itself, and returns colours (h, w, 3).
"""
import numpy as np


def hexes(*colours):
    """A ramp from dark to light."""
    return np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in colours], float)


# Ostrane: river clay, undyed wool, oak bark; outlaws wear the same, only older.
WOOL = hexes("3d3428", "554a39", "6f624c", "897b60", "a39577")
LINEN = hexes("7a6d55", "978a6e", "b3a688", "ccc0a2", "ded4ba")
MADDER = hexes("3a1513", "561f1b", "722b24", "8d3a2f", "a64e3e")
MOSS = hexes("22281a", "323a25", "454f32", "5a6641", "717d54")
WOAD = hexes("1b2531", "283747", "384b5e", "4b6176", "64798d")
OCHRE = hexes("4a3215", "6b4a1e", "8c652b", "aa803c", "c49b55")
SOOT = hexes("1a1817", "272423", "35312f", "45403c", "58524c")
HIDE = hexes("2b1c12", "3f2a1a", "573b25", "704e32", "8a6443")
DARKHIDE = hexes("1c1410", "2a1e17", "3a2a1f", "4c382a", "5f4837")
SKIN = hexes("8a5a40", "a9714f", "c48b66", "d8a27b", "e6b893")
TAN = hexes("6b432c", "87573a", "a16c4a", "b8815c", "ca9670")
PALE = hexes("9a6b57", "b98672", "d3a18b", "e4b9a2", "f0cdb8")
BROWN_HAIR = hexes("1f140d", "2f1f14", "432d1d", "583d28", "6d4e35")
RED_HAIR = hexes("3a170b", "562411", "74351a", "914a27", "ab6238")
GREY_HAIR = hexes("3c3936", "57534e", "76716a", "969087", "b4aea3")
BLOND_HAIR = hexes("5c4322", "7c5e31", "9c7a43", "b8965a", "d0b178")
STEEL = hexes("3b4048", "59616b", "7e8892", "a5afb8", "ccd5db")
IRON = hexes("24262a", "373a40", "4e5258", "686d73", "868b90")
RUST = hexes("2c2320", "46362e", "64503f", "7c6a58", "938676")
BRASS = hexes("4b3414", "755321", "a37a33", "c9a04c", "e6c777")
OAK = hexes("2e2015", "443020", "5d432d", "77583c", "91704f")
ASH = hexes("5b462c", "7a603d", "99794f", "b39264", "c8aa7e")
YEW = hexes("4c2f18", "6b4522", "8a5d2f", "a87840", "c39657")
FUR = hexes("2a2019", "413227", "5b4837", "77604a", "957c61")
WOLF = hexes("2e2d2d", "474543", "64605c", "837e78", "a59f96")
BONE = hexes("8c8069", "ab9f86", "c8bda3", "ddd4bd", "eee8d6")
STRAW = hexes("6d5426", "8f7135", "b08f48", "cbaa5f", "dfc47e")


def _hash(ix, iy, iz, seed):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(p, scale, seed=0):
    """Smooth noise, 0 to 1; scale is the size of a blotch per axis."""
    q = p / np.asarray(scale, float)
    i = np.floor(q).astype(int)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = np.where(dx, f[..., 0], 1 - f[..., 0]) * np.where(dy, f[..., 1], 1 - f[..., 1]) * np.where(dz, f[..., 2], 1 - f[..., 2])
                out = out + w * _hash(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
    return out


def grain(p, seed=0, fine=1.0):
    """A different value for every texel."""
    i = np.floor(p / fine + 1e-4).astype(int)
    return _hash(i[..., 0], i[..., 1], i[..., 2], seed)


def ramp(colours, v):
    return colours[np.clip(np.round(v * (len(colours) - 1)), 0, len(colours) - 1).astype(int)]


def height(p, box):
    return (p[..., 1] - box.lo[1]) / max(1e-6, box.hi[1] - box.lo[1])


def cloth(colours, folds=0.34, worn=0.12, hem=True, seed=0, light=0.52, unit=1.0):
    def f(p, side, box):
        v = light + folds * (noise(p, (1.7 * unit, 9 * unit, 1.7 * unit), seed) - 0.5) + worn * (grain(p, seed, unit) - 0.5)
        v = v + 0.10 * (height(p, box) - 0.5)
        if hem and side not in ("up", "down"):
            v = np.where(p[..., 1] < box.lo[1] + unit, v - 0.2, v)
        return ramp(colours, v)
    return f


def leather(colours, seed=0, light=0.5, stitch=False, unit=1.0):
    def f(p, side, box):
        v = light + 0.36 * (noise(p, (3 * unit, 3 * unit, 3 * unit), seed) - 0.5) + 0.12 * (grain(p, seed + 3, unit) - 0.5)
        if side not in ("up", "down"):
            v = np.where(p[..., 1] > box.hi[1] - unit, v + 0.22, v)
            v = np.where(p[..., 1] < box.lo[1] + unit, v - 0.16, v)
            if stitch:
                edge = (p[..., 1] > box.hi[1] - 2 * unit) & (p[..., 1] < box.hi[1] - unit)
                v = np.where(edge & (np.floor((p[..., 0] + p[..., 2]) / unit) % 2 == 0), v + 0.3, v)
        return ramp(colours, v)
    return f


def metal(colours, seed=0, light=0.55, unit=1.0, dents=0.25, rust=0.0):
    def f(p, side, box):
        # A soft band of light, as on a rounded sheet.
        a = p[..., 0] if side in ("north", "south") else p[..., 2]
        lo, hi = (box.lo[0], box.hi[0]) if side in ("north", "south") else (box.lo[2], box.hi[2])
        t = (a - lo) / max(1e-6, hi - lo)
        v = light + 0.22 * np.cos((t - 0.35) * 3.0) - 0.1 + dents * (noise(p, (2.5 * unit,) * 3, seed) - 0.5)
        v = np.where(p[..., 1] > box.hi[1] - unit, v + 0.16, v)
        c = ramp(colours, v)
        if rust:
            spots = noise(p, (1.6 * unit,) * 3, seed + 9) > 1 - rust
            c = np.where(spots[..., None], ramp(RUST, v), c)
        return c
    return f


def wood(colours, axis=1, seed=0, light=0.52, unit=1.0, boards=None):
    def f(p, side, box):
        s = [0.8 * unit] * 3
        s[axis] = 7 * unit
        v = light + 0.5 * (noise(p, s, seed) - 0.5) + 0.12 * (grain(p, seed, unit) - 0.5)
        if boards:
            across, width = boards
            k = np.floor(p[..., across] / width)
            v = v + 0.24 * (_hash(k.astype(int), k.astype(int) * 0, k.astype(int) * 0, seed + 5) - 0.5)
            v = np.where((p[..., across] / width - k) * width < unit * 0.99, v - 0.26, v)
        return ramp(colours, v)
    return f


def fur(colours, seed=0, light=0.5, unit=1.0):
    def f(p, side, box):
        v = light + 0.6 * (noise(p, (0.9 * unit, 2.2 * unit, 0.9 * unit), seed) - 0.5) + 0.35 * (grain(p, seed + 1, unit) - 0.5)
        if side not in ("up", "down"):
            v = np.where((p[..., 1] < box.lo[1] + unit) & (grain(p, seed + 2, unit) > 0.45), v - 0.3, v)
        return ramp(colours, v)
    return f


def mail(colours, seed=0, light=0.5):
    def f(p, side, box):
        a = np.floor(p[..., 0] + p[..., 2] + 64).astype(int)
        b = np.floor(p[..., 1] + 64).astype(int)
        v = light + np.where((a + b) % 2 == 0, 0.18, -0.2) + 0.14 * (noise(p, (3, 3, 3), seed) - 0.5)
        return ramp(colours, v)
    return f


def flesh(colours, seed=0, light=0.62):
    def f(p, side, box):
        v = light + 0.2 * (noise(p, (2.5, 2.5, 2.5), seed) - 0.5) + 0.08 * (grain(p, seed) - 0.5)
        if side == "down":
            v = v - 0.25
        return ramp(colours, v)
    return f


def hair(colours, seed=0, light=0.5):
    def f(p, side, box):
        v = light + 0.55 * (noise(p, (0.9, 5, 0.9), seed) - 0.5) + 0.1 * (height(p, box) - 0.5)
        return ramp(colours, v)
    return f


def flat(colour):
    def f(p, side, box):
        return np.broadcast_to(np.asarray(colour, float), p.shape).copy()
    return f


def over(base, *decals):
    """Paints details on top: each decal is (test, colour), the test telling which texels it covers."""
    def f(p, side, box):
        c = base(p, side, box)
        for test, colour in decals:
            m = np.broadcast_to(test(p, side, box), c.shape[:-1])
            c = np.where(m[..., None], colour if not callable(colour) else colour(p, side, box), c)
        return c
    return f
