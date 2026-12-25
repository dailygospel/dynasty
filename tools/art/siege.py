#!/usr/bin/env python3
"""What a host builds before the walls of somebody else: ram, ladders, siege tower and trebuchet, and what the latter throws.

    python3 tools/art/siege.py            # write them for the game
    python3 tools/art/siege.py OUT.png    # look at them

Everything stands on the ground at Y 0 and faces +Z, towards the wall; the front of whatever is pushed is at Z 0. Parts that
move are meshes of their own, with the axle at the origin. Meshes are written at a third of their size, because a siege tower
is taller than the numbers of a mesh go; BaggageRenderer draws them three times as large.
"""
import math
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import figure as F  # noqa: E402
import stuff as S  # noqa: E402
from figure import Ring  # noqa: E402
from paint import noise  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/camp"
BONE = "root"
SMALL = 3.0
B = 16.0
# Heights of the walls people climb, in blocks: a town's and a castle's.
WALLS = {"low": 7, "high": 12}
BEAM, BEAM_X, BEAM_Z = (S.wood(S.OAK, 3, 0.5, a) for a in (1, 0, 2))
FRESH, FRESH_X, FRESH_Z = (S.wood(S.ASH, 5, 0.5, a) for a in (1, 0, 2))
IRON = S.metal(S.IRON, 5, 0.46, rust=0.2)
ROPE = S.cloth(S.SAND, 0.3, 5, 0.42)
STONE = S.metal(S.WOLF, 7, 0.48, polish=0.05)


def planks(colours, seed, along, across, wide=5.0, light=0.47):
    """Boards side by side: axes 0 to 2 for the way they run and the way they are laid."""
    grain = S.wood(colours, seed, light, along)

    def f(p, s):
        c = grain(p, s)
        n = np.floor(p[..., across] / wide)
        tint = 0.84 + 0.3 * ((np.sin(n * 12.9898 + seed) * 43758.5453) % 1)
        gap = (p[..., across] / wide - n) * wide < 0.8
        nail = (np.abs((p[..., along] % 22) - 11) < 0.7) & (np.abs((p[..., across] / wide - n) * wide - wide / 2 - 0.4) < 0.7)
        c = c * tint[..., None]
        c = np.where(gap[..., None], c * 0.42, c)
        return np.where(nail[..., None], c * 0.55, c)
    return f


def hides(seed=0):
    """Raw hides, sewn together and kept wet, so that fire finds nothing to eat."""
    def f(p, s):
        u = p[..., 2] if abs(s.n[2]) < 0.7 else p[..., 0]
        v = p[..., 1] if abs(s.n[1]) < 0.9 else p[..., 0]
        row = np.floor(v / 15 + 0.12 * np.sin(u / 5))
        col = np.floor(u / 19 + 0.5 * (row % 2) + 0.1 * np.sin(v / 4))
        kind = (np.sin(row * 7.1 + col * 13.7 + seed) * 43758.5453) % 1
        light = S.lit(p, s, 0.46 + 0.26 * (noise(p, (5, 5, 5), seed) - 0.5) + 0.14 * (noise(p, (1.2, 2.5, 1.2), seed + 1) - 0.5))
        out = np.where((kind < 0.4)[..., None], S.tone(S.HIDE, light), np.where((kind < 0.75)[..., None], S.tone(S.DARKHIDE, light + 0.06), S.tone(S.TANNED, light - 0.1)))
        a, b = (v / 15 + 0.12 * np.sin(u / 5)) - row, (u / 19 + 0.5 * (row % 2) + 0.1 * np.sin(v / 4)) - col
        seam = (a < 0.07) | (b < 0.055)
        return np.where(seam[..., None], out * 0.5, out)
    return f


def wheel(m, x, z, r, thick=3.0):
    """A wheel of solid boards on the end of an axle."""
    def side(p, s):
        d = np.hypot(p[..., 1] - r, p[..., 2] - z)
        c = planks(S.OAK, 9, 1, 2, 5.5, 0.44)(p, s)
        c = np.where((d > r - 1.6)[..., None], S.metal(S.IRON, 3, 0.42)(p, s), c)
        return np.where((d < 2.6)[..., None], S.metal(S.IRON, 3, 0.5)(p, s), c)
    n = 10 if m.detail else 6
    ring = [(r + math.cos(k * 2 * math.pi / n) * r, z + math.sin(k * 2 * math.pi / n) * r) for k in range(n)]
    for k in range(n):
        (y0, z0), (y1, z1) = ring[k], ring[(k + 1) % n]
        m.face([m.vertex((x - thick / 2, y0, z0), [(BONE, 1.0)]), m.vertex((x - thick / 2, y1, z1), [(BONE, 1.0)]),
                m.vertex((x + thick / 2, y1, z1), [(BONE, 1.0)]), m.vertex((x + thick / 2, y0, z0), [(BONE, 1.0)])], side)
    for way in (-1, 1):
        for k in range(1, n - 2, 2):
            q = [ring[0], ring[k], ring[k + 1], ring[min(k + 2, n - 1)]]
            q = q if way > 0 else q[::-1]
            m.face([m.vertex((x + way * thick / 2, y, zz), [(BONE, 1.0)]) for y, zz in q], side)


def ram(_, detail=1):
    """A shed on wheels. Inside hangs a tree trunk that has had enough of standing in a wood."""
    m = F.Figure(detail)
    half, long, eaves, ridge = 24.0, 98.0, 36.0, 60.0
    front, back = -6.0, -6.0 - long
    for x in (-half, half):
        m.box((x - 2, 9, back), (x + 2, 14, front), BEAM_Z, BONE)
        for z in (front - 3, (front + back) / 2, back + 3):
            m.box((x - 2, 9, z - 2), (x + 2, eaves, z + 2), BEAM, BONE)
        m.box((x - 2.4, eaves - 3, back - 1), (x + 2.4, eaves + 1, front + 1), BEAM_Z, BONE)
        for z in (front - 14, back + 14):
            wheel(m, x + (4 if x > 0 else -4), z, 9)
    for z in (front - 14, back + 14):
        m.box((-half - 5, 7.6, z - 1.4), (half + 5, 10.4, z + 1.4), BEAM_X, BONE)
    for z in (front - 3, (front + back) / 2, back + 3):
        m.box((-half, eaves - 3, z - 2), (half, eaves + 1, z + 2), BEAM_X, BONE)
        m.box((-1.8, eaves, z - 1.8), (1.8, ridge, z + 1.8), BEAM, BONE)
    skin = hides(4)
    under = planks(S.OAK, 6, 2, 0, 5.0, 0.3)
    m.mirrored(lambda: m.sheet([[(half * 1.22 * t + 0.4, ridge + 2 - (ridge - eaves + 5) * t, z) for z in np.linspace(front + 7, back - 5, 6 if detail else 2)] for t in np.linspace(0, 1, 3 if detail else 2)],
                               [[[(BONE, 1.0)]] * (6 if detail else 2)] * (3 if detail else 2), under, back=skin))
    m.box((-1.6, ridge + 0.8, back - 5), (1.6, ridge + 3.4, front + 7), BEAM_Z, BONE)
    # Boards against arrows, on both sides, down to the hands that push.
    boards = planks(S.OAK, 8, 2, 1, 6.0, 0.45)
    for x in (-half - 1, half + 1):
        m.box((x - 0.8, 22, back + 4), (x + 0.8, eaves - 3, front - 4), boards, BONE)
    return m


def ram_beam(_, detail=1):
    """The trunk, on its ropes. It swings about the ridge, so its origin is up there."""
    m = F.Figure(detail)
    y, n = -34.0, 8 if detail else 6
    bark = S.wood(S.OAK, 12, 0.44, 2)
    for z in (-28.0, 28.0):
        for x in (-5.0, 5.0):
            m.lock([(x * 0.3, 0, z * 0.9), (x, y / 2, z), (x, y, z)], [0.9] * 3, ROPE, BONE, depth=1.0)
        m.box((-5.8, y - 5.8, z - 1.2), (5.8, y + 5.8, z + 1.2), IRON, BONE)

    def bar(z0, z1, r0, r1, paint):
        a = [(math.cos((k + 0.5) * 2 * math.pi / n), math.sin((k + 0.5) * 2 * math.pi / n)) for k in range(n)]
        for k in range(n):
            (c0, s0), (c1, s1) = a[k], a[(k + 1) % n]
            m.face([m.vertex(q, [(BONE, 1.0)]) for q in ((c0 * r0, y + s0 * r0, z0), (c1 * r0, y + s1 * r0, z0), (c1 * r1, y + s1 * r1, z1), (c0 * r1, y + s0 * r1, z1))][::1], paint)
        for z, r, way in ((z0, r0, -1), (z1, r1, 1)):
            for k in range(1, n - 2, 2):
                q = [(a[j][0] * r, y + a[j][1] * r, z) for j in (0, k, k + 1, min(k + 2, n - 1))]
                m.face([m.vertex(v, [(BONE, 1.0)]) for v in (q if way > 0 else q[::-1])], paint)
    bar(-52, 40, 5.0, 5.0, bark)
    bar(40, 51, 6.2, 6.6, IRON)
    bar(51, 57, 5.2, 2.6, IRON)
    return m


def ladder(size, detail=1):
    """Two poles and as many rungs as it takes. It stands on its foot and leans later."""
    m = F.Figure(detail)
    high = (WALLS[size] + 2.6) * B
    for x in (-6.4, 6.4):
        m.box((x - 1.2, 0, -1.2), (x + 1.2, high, 1.2), FRESH, BONE)
        m.box((x - 1.5, high - 9, 0.4), (x + 1.5, high - 6, 5.0), IRON, BONE)
    for i in range(int(high / 8.5)):
        y = 7 + i * 8.5
        if detail or i % 2 == 0:
            m.box((-6.4, y - 0.9, -0.8), (6.4, y + 0.9, 0.8), FRESH_X, BONE)
    return m


def tower(size, detail=1):
    """Four storeys of green oak with hides before it, and room for a bridge at the top."""
    m = F.Figure(detail)
    deck = (WALLS[size] + 1) * B
    top = deck + 40
    half, deep = 30.0, 68.0
    z0, z1 = -deep, -2.0

    def lean(y):
        return 1 - 0.12 * y / top

    def post(x, z):
        m.lock([(x * lean(0), 12, z), (x * lean(top), top, (z - z1 / 2 + deep / 2) * lean(top) - deep / 2)], [3.0, 3.0], BEAM, BONE, depth=1.0)
    for x in (-half, half):
        for z in (z0 + 2, z1 - 2):
            post(x, z)
        for z in (z0 + 12, z1 - 12):
            wheel(m, x + (6 if x > 0 else -6), z, 12, 5)
        m.box((x - 3, 10, z0), (x + 3, 17, z1), BEAM_Z, BONE)
    for z in (z0 + 2, z1 - 2):
        m.box((-half - 2, 10, z - 3), (half + 2, 17, z + 3), BEAM_X, BONE)
    for z in (z0 + 12, z1 - 12):
        m.box((-half - 9, 10.4, z - 1.8), (half + 9, 13.6, z + 1.8), BEAM_X, BONE)
    floors = [17 + (deck - 17) * k / 3 for k in range(1, 4)] if size == "high" else [17 + (deck - 17) * k / 2 for k in range(1, 3)]
    floor = planks(S.OAK, 11, 0, 2, 6.0, 0.42)
    for y in floors:
        w = half * lean(y)
        m.box((-w, y - 3, z0 + 3), (w, y, z1 - 3), floor, BONE)
        m.box((-w - 3, y - 6, z0 + 0), (w + 3, y - 2, z0 + 4), BEAM_X, BONE)
    # Hides over boards on three sides; behind it is open, for those who climb.
    skin, inner = hides(8), planks(S.OAK, 13, 1, 0, 6.0, 0.33)
    n, k = (7, 3) if detail else (2, 2)
    for x0, x1, y0, y1 in ((-1, 1, 15, deck - 1), (-1, -0.62, deck - 1, top - 4), (0.62, 1, deck - 1, top - 4), (-0.62, 0.62, deck + 33, top - 4)):
        ys = np.linspace(y1, y0, n if y1 - y0 > 60 else 2)
        m.sheet([[((x0 + (x1 - x0) * t) * (half + 1.5) * lean(y), y, z1 + 1.4 - 3.0 * y / top) for t in np.linspace(0, 1, k)] for y in ys], [[[(BONE, 1.0)]] * k] * len(ys), inner, back=skin)

    def flank():
        ys = np.linspace(top - 4, 20, n)
        m.sheet([[((half + 2.4) * lean(y), y, z) for z in np.linspace(z1, z0 + 5, 3 if detail else 2)] for y in ys], [[[(BONE, 1.0)]] * (3 if detail else 2)] * n, planks(S.OAK, 14, 1, 2, 6.0, 0.33), back=skin)
    m.mirrored(flank)
    # Teeth on top, as if it were a tower of stone.
    w = (half + 2) * lean(top)
    board = planks(S.OAK, 15, 1, 0, 5.0, 0.48)
    m.box((-w, top - 6, z0 + 6), (w, top - 3, z1 - 3), floor, BONE)
    for i in range(3):
        x = -w + i * (2 * w - 12) / 2
        m.box((x, top - 3, z1 - 5), (x + 12, top + 11, z1 - 2.6), board, BONE)
    for x in (-w, w - 2.4):
        for z in (z1 - 24, z0 + 14):
            m.box((x, top - 3, z), (x + 2.4, top + 11, z + 14), planks(S.OAK, 15, 1, 2, 5.0, 0.48), BONE)
    # Ladders inside, seen from behind.
    before = 17.0
    for i, y in enumerate(floors):
        x = -9 if i % 2 else 9
        for d in (-5, 5):
            m.box((x + d - 1, before, z0 + 10), (x + d + 1, y + 12, z0 + 12), FRESH, BONE)
        if detail:
            r = before + 6
            while r < y + 10:
                m.box((x - 5, r, z0 + 10.3), (x + 5, r + 1.6, z0 + 11.7), FRESH_X, BONE)
                r += 8
        before = y
    return m


def bridge(_, detail=1):
    """What falls on the parapet when the tower has arrived. Its hinge is the origin; raised, it stands before the opening."""
    m = F.Figure(detail)
    m.box((-17, 0, -1.4), (17, 38, 1.4), planks(S.OAK, 17, 1, 0, 6.5, 0.5), BONE)
    for y in (5, 20, 33):
        m.box((-18, y, 1.2), (18, y + 3.4, 3.2), BEAM_X, BONE)
    for x in (-14, 0, 14):
        m.box((x - 1.6, 37, -1.0), (x + 1.6, 43, 1.0), IRON, BONE)
    return m


def trebuchet(_, detail=1):
    """The frame. The axle of its arm is 88 pixels above the ground."""
    m = F.Figure(detail)
    axle = 88.0
    for x in (-19.0, 19.0):
        m.box((x - 3, 0, -58), (x + 3, 7, 58), BEAM_Z, BONE)
        m.lock([(x, axle + 5, 0), (x, 5, -42)], [3.0, 3.0], BEAM, BONE, depth=1.0)
        m.lock([(x, axle + 5, 0), (x, 5, 42)], [3.0, 3.0], BEAM, BONE, depth=1.0)
        m.box((x - 3, 5, -3), (x + 3, axle + 4, 3), BEAM, BONE)
        m.box((x - 2, 38, -25), (x + 2, 42, 25), BEAM_Z, BONE)
        m.box((x - 4, axle - 4, -4), (x + 4, axle + 4, 4), IRON, BONE)
    for z in (-54, -20, 20, 54):
        m.box((-26, 2, z - 3), (26, 8, z + 3), BEAM_X, BONE)
    m.box((-24, axle - 1.8, -1.8), (24, axle + 1.8, 1.8), IRON, BONE)
    # The windlass that hauls the arm down.
    m.box((-22, 14, -46), (22, 20, -40), BEAM_X, BONE)
    for x in (-24, 24):
        for a in (0, 90):
            m.box((x - 1, 6, -44), (x + 1, 28, -42), FRESH, BONE, tilt=(a, 0, 0), pivot=(x, 17, -43))
    m.box((-13, 7, -56), (13, 9, 20), planks(S.OAK, 19, 0, 2, 6.0, 0.42), BONE)
    return m


def arm(_, detail=1):
    """Long to the back, where the sling hangs, and short to the front, where the weight does. It turns about its origin."""
    m = F.Figure(detail)
    m.lock([(0, 0, 30), (0, 0, 0), (0, 0, -104)], [5.0, 5.0, 2.4], BEAM_Z, BONE, depth=1.0, side=(1, 0, 0))
    for z in (-70, -44, -18, 14):
        m.box((-5.4 + abs(z) * 0.02, -5.4 + abs(z) * 0.02, z - 1.6), (5.4 - abs(z) * 0.02, 5.4 - abs(z) * 0.02, z + 1.6), ROPE, BONE)
    m.box((-0.8, 1, -110), (0.8, 3, -100), IRON, BONE)
    return m


def weight(_, detail=1):
    """A box of stones as heavy as a house. It always hangs, whatever the arm does."""
    m = F.Figure(detail)
    for x in (-9, 9):
        m.box((x - 1.4, -16, -1.4), (x + 1.4, 3, 1.4), IRON, BONE)
    m.box((-14, -46, -15), (14, -16, 15), planks(S.OAK, 21, 0, 1, 6.0, 0.46), BONE)
    for x in (-12, 9):
        m.box((x, -47, -15.8), (x + 3, -15, 15.8), IRON, BONE)
    for i, (x, z, w) in enumerate(((-7, -6, 6), (6, 5, 6.5), (5, -8, 5), (-6, 7, 5.5), (0, 0, 6))):
        m.box((x - w, -18, z - w), (x + w, -11 + i % 3, z + w), STONE, BONE, tilt=(0, i * 25, 0))
    return m


def boulder(_, detail=1):
    """Cut round, so that it flies straight."""
    m = F.Figure(detail)
    r, y = 7.5, 0.0
    m.wrap([Ring((0, y + r, 0), 2.6, 2.6, 0, BONE), Ring((0, y + r * 0.62, 0), r * 0.82, r * 0.82, 0, BONE), Ring((0, y, 0), r, r, 0, BONE), Ring((0, y - r * 0.62, 0), r * 0.82, r * 0.82, 0, BONE),
            Ring((0, y - r, 0), 2.6, 2.6, 0, BONE)], STONE)
    return m


THINGS = {"ram": (ram, None), "ram_beam": (ram_beam, None), "ladder_low": (ladder, "low"), "ladder_high": (ladder, "high"), "tower_low": (tower, "low"), "tower_high": (tower, "high"), "bridge": (bridge, None),
          "trebuchet": (trebuchet, None), "trebuchet_arm": (arm, None), "trebuchet_weight": (weight, None), "boulder": (boulder, None)}


def look(path):
    shots = []
    for kind, zoom, yaw, y in (("ram", 3.4, 35, 25), ("ram", 3.4, 200, 25), ("ram_beam", 4, 60, -25), ("tower_high", 1.5, 35, 120), ("tower_high", 1.5, 205, 120), ("tower_low", 1.9, 35, 80), ("ladder_low", 2.2, 30, 70), ("bridge", 6, 30, 18),
                               ("trebuchet", 2.8, 35, 45), ("trebuchet_arm", 3, 70, 0), ("trebuchet_weight", 6, 30, -20), ("boulder", 14, 30, 0)):
        build, arg = THINGS[kind]
        m = build(arg)
        p, pic, _ = F.finish(m, 1)
        print(kind, len(m.faces), pic.shape)
        shots.append(F.draw([(p, m.faces, pic)], (480, 460), yaw=yaw, pitch=14, zoom=zoom, centre=(0, y, -30 if kind[0] in "rt" and "beam" not in kind and kind != "trebuchet" and "_" not in kind[6:] else 0)))
    sheet = Image.new("RGB", (480 * 4, 460 * 3))
    for k, s in enumerate(shots):
        sheet.paste(s, (k % 4 * 480, k // 4 * 460))
    sheet.save(path)


def make(kind):
    build, arg = THINGS[kind]
    meshes = []
    for detail in (1, 0):
        m = build(arg, detail)
        p, pic, _ = F.finish(m, 1, width=256)
        meshes.append((m, p / SMALL, (pic.shape[1], pic.shape[0])))
        Image.fromarray(pic).save(OUT.parent / "textures/entity/camp" / f"{kind}{'' if detail else '_far'}.png")
    F.write(OUT / f"{kind}.json", meshes)
    return kind, [(len(m.faces), size) for m, _, size in meshes]


def write():
    with ProcessPoolExecutor() as pool:
        for done in pool.map(make, THINGS):
            print(*done)


if __name__ == "__main__":
    look(sys.argv[1]) if len(sys.argv) > 1 else write()
