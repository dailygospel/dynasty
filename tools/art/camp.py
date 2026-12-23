#!/usr/bin/env python3
"""What a host carries along: its standard, tents, a pavilion for the marshal, a pot over the fire and racks for its arms.

    python3 tools/art/camp.py            # write them for the game
    python3 tools/art/camp.py OUT.png    # look at them

Everything stands on the ground at Y 0 and faces +Z. The cloth of a standard is not a mesh: the game makes it wave, and
needs no more than its picture.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import figure as F  # noqa: E402
import heraldry as H  # noqa: E402
import stuff as S  # noqa: E402
from figure import Ring  # noqa: E402
from paint import noise  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/camp"
BONE = "root"
POLE, PLANK = S.wood(S.ASH, 3, 0.46), S.wood(S.OAK, 4, 0.5)
ROPE = S.cloth(S.SAND, 0.3, 5, 0.42)
IRON, BRASS = S.metal(S.IRON, 5, 0.5), S.metal(S.BRASS, 6, 0.52)
CANVAS = S.ramp("4a4335", "857a62", "b9ad90", "d9cfb4", "efe8d3")
INSIDE = S.ramp("0d0a08", "1b1510", "2b2219", "3d3126", "524434")
# A standard's cloth, in texels: from the pole outwards, and from the top down.
CLOTH = (48, 40)


def folds(p, seed=0, deep=1.0):
    """Light on canvas that hangs between ropes."""
    along = 0.5 + 0.2 * deep * (0.38 - np.abs(2 * noise(p, (5, 14, 5), seed) - 1))
    return along + 0.1 * (noise(p, (2, 3, 2), seed + 1) - 0.5) + 0.08 * (noise(p, (11, 11, 11), seed + 2) - 0.5)


def canvas(livery, low=0.0, high=35.0, seam=9.0):
    """Tent cloth: seams every few feet, dirt at the bottom, a painted border at hem and ridge."""
    def f(p, s):
        v = folds(p, 3)
        v = v - 0.2 * np.clip((low + 5 - p[..., 1]) / 5, 0, 1) * (0.6 + 0.8 * noise(p, (3, 2, 3), 9))
        v = v - 0.12 * ((p[..., 2] % seam) < 0.9)
        light = S.lit(p, s, v)
        out = S.tone(CANVAS, light)
        band = (p[..., 1] > low + 3) & (p[..., 1] < low + 6)
        out = np.where(band[..., None], S.tone(livery.field, light + 0.04), out)
        tooth = (p[..., 1] >= low + 6) & (p[..., 1] < low + 6 + 2 * np.abs(((p[..., 2] if abs(s.n[2]) < 0.7 else p[..., 0]) / 3) % 2 - 1))
        out = np.where(tooth[..., None], S.tone(livery.field, light + 0.04), out)
        ridge = p[..., 1] > high - 3
        return np.where(ridge[..., None], S.tone(livery.second if livery.people != "celestine" else livery.field, light), out)
    return f


def dark(p, s):
    return S.tone(INSIDE, S.lit(p, s, 0.35 + 0.2 * (noise(p, (4, 8, 4), 2) - 0.5)))


def peg(m, x, z, to):
    """A peg in the ground and the rope from it."""
    m.box((x - 0.5, 0, z - 0.5), (x + 0.5, 2.5, z + 0.5), PLANK, BONE, tilt=(0, 0, 18 if x > 0 else -18))
    m.lock([(x, 1.8, z), tuple((np.array(to) + (x, 1.8, z)) / 2 - [0, 0.7, 0]), to], [0.5, 0.5, 0.5], ROPE, BONE, depth=1.0)


def tent(name, detail=1):
    """Two poles, a ridge and a cloth over it, for five who do not mind each other."""
    m, livery = F.Figure(detail), H.LIVERIES[name]
    half, wide, top = 27.0, 21.0, 33.0
    cloth = canvas(livery, 0, top)

    def side():
        # The cloth sags a little between ridge and ground.
        m.sheet([[(-wide * t + 0.6 * math.sin(math.pi * t), top * (1 - t) - 0.8 * math.sin(math.pi * t), z) for z in np.linspace(half, -half, 7 if detail else 2)]
                 for t in np.linspace(0, 1, 4 if detail else 2)], [[[(BONE, 1.0)]] * (7 if detail else 2)] * (4 if detail else 2), cloth, back=dark)
        # The door: one flap tied back.
        m.sheet([[(-0.4, top - 1, half - 0.2), (-0.8, top - 1.2, half - 0.2)], [(-7.5, top * 0.5, half + 0.6), (-wide * 0.52, top * 0.48, half - 0.2)],
                 [(-wide * 0.62, 0, half + 1.2), (-wide + 0.4, 0, half - 0.2)]], [[[(BONE, 1.0)]] * 2] * 3, cloth, back=dark)
        if detail:
            peg(m, -wide - 9, half - 3, (-wide * 0.62, top * 0.4, half - 3))
            peg(m, -wide - 9, -half + 3, (-wide * 0.62, top * 0.4, -half + 3))
            peg(m, -wide - 8, 0, (-wide * 0.62, top * 0.4, 0))
    m.mirrored(side)
    # Behind it is closed.
    m.sheet([[(-0.1, top - 0.4, -half + 0.2), (0.1, top - 0.4, -half + 0.2)], [(-wide * 0.5, top * 0.5, -half - 0.4), (wide * 0.5, top * 0.5, -half - 0.4)],
             [(-wide, 0, -half), (wide, 0, -half)]], [[[(BONE, 1.0)]] * 2] * 3, cloth, back=dark)
    m.box((-0.75, 0, half - 1.4), (0.75, top + 4, half + 0.1), POLE, BONE)
    m.box((-0.75, 0, -half - 0.3), (0.75, top + 4, -half + 1.2), POLE, BONE)
    m.box((-0.75, top - 1.4, -half - 2), (0.75, top + 0.1, half + 2), POLE, BONE)
    # Straw to lie on.
    m.box((-wide + 5, 0, -half + 3), (wide - 5, 1.2, half - 7), S.fur(S.STRAW, 4, 0.36), BONE)
    return m


def pavilion(name, detail=1):
    """Striped, with a valance and a gilded knob: a marshal does not sleep like everybody else."""
    m, livery = F.Figure(detail), H.LIVERIES[name]
    wide, high, top = 38.0, 34.0, 66.0

    def stripes(p):
        a = np.arctan2(p[..., 0], p[..., 2])
        return (np.floor(a / (np.pi / 8) + 0.5) % 2) == 0

    def wall(p, s):
        v = folds(p, 6) - 0.16 * np.clip((5 - p[..., 1]) / 5, 0, 1)
        light = S.lit(p, s, v)
        out = np.where(stripes(p)[..., None], S.tone(livery.field, light), S.tone(CANVAS, light + 0.02))
        return np.where((p[..., 1] < 2)[..., None], S.tone(livery.sign, light), out)

    def roof(p, s):
        light = S.lit(p, s, folds(p, 8, 0.7) + 0.05)
        out = np.where(stripes(p)[..., None], S.tone(CANVAS, light), S.tone(livery.field, light))
        return np.where((p[..., 1] > top - 5)[..., None], S.tone(livery.sign, light), out)

    def valance(p, s):
        a = p[..., 0] if abs(s.n[2]) > 0.5 else p[..., 2]
        light = S.lit(p, s, folds(p, 9, 0.5) + 0.04)
        out = S.tone(livery.sign, light)
        inner = p[..., 1] > high - 2 + 2.2 * np.abs((a / 3) % 2 - 1)
        return np.where(inner[..., None], S.tone(livery.second if livery.people != "druhmar" else livery.field, light), out)
    m.wrap([Ring((0, high, 0), wide, wide, 0, BONE), Ring((0, 0, 0), wide + 1.5, wide + 1.5, 0, BONE)], wall, caps=(False, False))
    m.wrap([Ring((0, top, 0), 1.6, 1.6, 0, BONE), Ring((0, high + 12, 0), wide * 0.5, wide * 0.5, 0, BONE), Ring((0, high + 1, 0), wide + 3, wide + 3, 0, BONE)], roof, caps=(True, True))
    m.wrap([Ring((0, high + 1.2, 0), wide + 3.2, wide + 3.2, 0, BONE), Ring((0, high - 5, 0), wide + 3.4, wide + 3.4, 0, BONE)], valance, caps=(False, False))
    # The door: a dark gap, and the cloth drawn aside like curtains.
    m.box((-7.5, 0, wide + 0.6), (7.5, high - 6, wide + 1.8), dark, BONE)
    m.mirrored(lambda: m.lock([(-5.5, high - 5, wide + 2.4), (-8.0, 15, wide + 2.8), (-10.0, 0.5, wide + 3.4)], [6.0, 3.0, 5.0], S.cloth(livery.field, 1.2, 4, 0.52), BONE, depth=0.35))
    m.box((-0.9, top - 1, -0.9), (0.9, top + 10, 0.9), POLE, BONE)
    m.box((-1.75, top + 9, -1.75), (1.75, top + 12.5, 1.75), BRASS, BONE)
    if detail:
        for k in range(8):
            a = (k + 0.5) * math.pi / 4
            x, z = math.sin(a), math.cos(a)
            m.lock([(x * (wide + 3), high + 1, z * (wide + 3)), (x * (wide + 11), 18, z * (wide + 11)), (x * (wide + 19), 1.5, z * (wide + 19))], [0.5] * 3, ROPE, BONE, depth=1.0)
            m.box((x * (wide + 19) - 0.6, 0, z * (wide + 19) - 0.6), (x * (wide + 19) + 0.6, 3, z * (wide + 19) + 0.6), PLANK, BONE)
    return m


def pole(_, detail=1):
    """Of a standard: as long as two men are tall, with a gilded point."""
    m = F.Figure(detail)
    m.box((-0.7, 0, -0.7), (0.7, 58, 0.7), POLE, BONE)
    m.box((-1.1, 0, -1.1), (1.1, 2.4, 1.1), IRON, BONE)
    for y in (31.5, 54.5):
        m.box((-1.0, y, -1.0), (1.0, y + 1.5, 1.0), BRASS, BONE)
    m.box((-1.5, 58, -1.5), (1.5, 60, 1.5), BRASS, BONE)
    m.box((-1.25, 60, -0.4), (1.25, 63.5, 0.4), BRASS, BONE)
    m.box((-0.6, 63.5, -0.4), (0.6, 66, 0.4), BRASS, BONE)
    return m


def foot(_, detail=1):
    """Wedges and a heap of stones that keep a standard upright."""
    m = F.Figure(detail)
    stone = S.metal(S.WOLF, 7, 0.46, polish=0.1)
    for i, (x, z, w, h) in enumerate(((-3.2, 1.0, 2.2, 3.0), (2.6, 2.4, 2.4, 2.4), (0.4, -3.4, 2.6, 2.8), (3.4, -1.6, 1.8, 2.0), (-2.4, -2.6, 1.7, 2.2), (-0.8, 3.6, 1.8, 1.8))):
        m.box((x - w, 0, z - w * 0.85), (x + w, h, z + w * 0.85), stone, BONE, tilt=(0, i * 23, 0))
    return m


def pot(_, detail=1):
    """Three poles over a fire, and supper."""
    m = F.Figure(detail)
    iron = S.metal(S.IRON, 8, 0.36, rust=0.25)
    for k in range(3):
        a = k * math.pi * 2 / 3 + 0.5
        x, z = math.sin(a) * 12, math.cos(a) * 12
        m.lock([(-x * 0.12, 31, -z * 0.12), (x * 0.45, 15.5, z * 0.45), (x, 0, z)], [1.1, 1.1, 1.1], POLE, BONE, depth=1.0)
    m.box((-0.3, 19, -0.3), (0.3, 28.5, 0.3), iron, BONE)
    m.wrap([Ring((0, 18.5, 0), 4.6, 4.6, 0, BONE), Ring((0, 17.2, 0), 4.2, 4.2, 0, BONE), Ring((0, 13.4, 0), 5.0, 5.0, 0, BONE), Ring((0, 11, 0), 3.4, 3.4, 0, BONE)], iron)
    m.box((-3.6, 18.2, -3.6), (3.6, 18.8, 3.6), S.cloth(S.OCHRE, 0.6, 3, 0.4), BONE)
    return m


def rack(name, detail=1):
    """Spears against a rail, and a shield or two."""
    m, livery = F.Figure(detail), H.LIVERIES[name]
    for x in (-15.0, 15.0):
        m.lock([(x, 24, 0), (x, 0, 6.5)], [1.4, 1.4], PLANK, BONE, depth=1.0)
        m.lock([(x, 24, 0), (x, 0, -6.5)], [1.4, 1.4], PLANK, BONE, depth=1.0)
    m.box((-18, 21, -0.8), (18, 22.6, 0.8), PLANK, BONE)
    steel = S.metal(S.STEEL, 4, 0.55)
    for i, x in enumerate((-12.0, -8.5, -5.5, 7.0, 10.5)):
        t = 7 + (i * 7) % 5
        m.lock([(x + 0.4, 37 - i % 2 * 2, -2.6), (x, 0, t)], [1.0, 1.0], POLE, BONE, depth=1.0)
        d = F.unit(np.array([0.4, 37, -2.6 - t]))
        tip = np.array([x + 0.4, 37 - i % 2 * 2, -2.6])
        m.lock([tuple(tip + d * 5.5), tuple(tip + d * 2.2), tuple(tip - d * 0.5)], [0.4, 1.7, 1.0], steel, BONE, depth=0.4)

    def shield(p, s):
        u, v = p[..., 0] - 1.0, 13.0 - p[..., 1]
        light = S.lit(p, s, 0.5 + 0.12 * (noise(p, (2, 7, 2), 5) - 0.5))
        out = np.where(H.parted(livery, u, v)[..., None], S.tone(livery.second, light), S.tone(livery.field, light))
        out = np.where(H.sign(livery, u, v, 13)[..., None], S.tone(livery.sign, light + 0.12), out)
        rim = (np.abs(u) > 7.6) | (v < -9.2) | (np.abs(u) + np.maximum(0, v - 1.5) * 0.85 > 8.4)
        return np.where(rim[..., None], S.tone(S.IRON, light + 0.1), out)
    m.wrap([Ring((1, 23, 5.0), 8.5, 0.6, 0, BONE), Ring((1, 12, 7.0), 8.5, 0.6, 0, BONE), Ring((1, 5.5, 8.2), 5.0, 0.6, 0, BONE), Ring((1, 2, 8.8), 1.0, 0.6, 0, BONE)], shield)
    return m


def cloth(name):
    """The picture of a standard's cloth, torn a little where the wind takes it, with a swallow's tail."""
    livery = H.LIVERIES[name]
    w, h = CLOTH
    x, y = np.meshgrid(np.arange(w) + 0.5, np.arange(h) + 0.5)
    p = np.stack([x / 2, -y / 2, np.zeros_like(x)], axis=-1)
    light = 0.55 + 0.1 * (noise(p, (1.1, 0.9, 1), 3) - 0.5) + 0.06 * ((np.floor(x) + np.floor(y)) % 2 - 0.5)
    u, v = (x - 20) / 2, (y - 20) / 2
    out = np.where(H.parted(livery, u, v)[..., None], S.tone(livery.second, light), S.tone(livery.field, light))
    disc = np.hypot(u, v)
    if livery.parted in ("quarters", "plaid", "rays", "chevrons", "waves"):
        out = np.where((disc < 8.2)[..., None], S.tone(livery.field, light - 0.02), out)
        out = np.where(((disc >= 7.6) & (disc < 8.2))[..., None], S.tone(livery.sign, light + 0.05), out)
    out = np.where(H.sign(livery, u, v, 13)[..., None], S.tone(livery.sign, light + 0.16), out)
    hem = (y < 2) | (y > h - 2)
    out = np.where(hem[..., None], S.tone(livery.sign, light), out)
    out = np.where((x < 3)[..., None], S.tone(S.LINEN, light - 0.05), out)
    # The tail: cut to a point in the middle, with a few threads missing.
    gone = x > w - 12 + np.abs(y - h / 2) * 0.62 + 1.6 * (noise(p, (0.8, 0.8, 1), 7) - 0.5)
    alpha = np.where(gone, 0, 255)
    return np.dstack([np.clip(out, 0, 255), alpha]).astype(np.uint8)


THINGS = {"tent": tent, "pavilion": pavilion, "rack": rack, "pole": pole, "foot": foot, "pot": pot}
LIVERIED = ("tent", "pavilion", "rack")


def finished(m, per):
    p, pic, _ = F.finish(m, per)
    return p, pic


def look(path):
    shots = []
    for kind, name, zoom, yaw, y in (("tent", "ostrane", 6, 35, 14), ("tent", "vaelmark", 6, 215, 14), ("pavilion", "ostrane", 4.2, 25, 30), ("pavilion", "sarith", 4.2, 200, 30),
                                     ("rack", "grael", 8, 30, 14), ("rack", "vaelmark", 8, 205, 14), ("pot", None, 9, 20, 14), ("pole", None, 6, 20, 30), ("pavilion", "grael", 4.2, 0, 30), ("foot", None, 14, 20, 4)):
        m = THINGS[kind](name)
        p, pic = finished(m, 1 if kind in ("tent", "pavilion") else 2)
        print(kind, len(m.faces), pic.shape)
        shots.append(F.draw([(p, m.faces, pic)], (480, 400), yaw=yaw, pitch=16, zoom=zoom, centre=(0, y, 0)))
    sheet = Image.new("RGB", (480 * 5, 400 * 2 + 480))
    for k, s in enumerate(shots):
        sheet.paste(s, (k % 5 * 480, k // 5 * 400))
    for k, name in enumerate(H.LIVERIES):
        c = Image.fromarray(cloth(name)).resize((CLOTH[0] * 5, CLOTH[1] * 5), 0)
        sheet.paste(c, (k % 6 * 260 + 10, 820 + k // 6 * 240), c)
    sheet.save(path)


def write():
    OUT.mkdir(parents=True, exist_ok=True)
    pictures = OUT.parent / "textures/entity/camp"
    pictures.mkdir(parents=True, exist_ok=True)
    for kind, build in THINGS.items():
        meshes, sizes = [], set()
        for detail, per in ((1, 1 if kind in ("tent", "pavilion") else 2), (0, 1)):
            for i, name in enumerate(H.LIVERIES if kind in LIVERIED else [None]):
                m = build(name, detail)
                p, pic = finished(m, per)
                if i == 0:
                    meshes.append((m, p, (pic.shape[1], pic.shape[0])))
                sizes.add((detail, pic.shape))
                Image.fromarray(pic).save(pictures / f"{kind}{'_' + name if name else ''}{'' if detail else '_far'}.png")
        if len(sizes) != 2:
            raise ValueError(f"the pictures of {kind} do not fit one mesh: {sizes}")
        F.write(OUT / f"{kind}.json", meshes)
        print(kind, [(len(m.faces), size) for m, _, size in meshes])
    for name in H.LIVERIES:
        Image.fromarray(cloth(name)).save(pictures / f"standard_{name}.png")


if __name__ == "__main__":
    look(sys.argv[1]) if len(sys.argv) > 1 else write()
