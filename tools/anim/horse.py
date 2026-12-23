#!/usr/bin/env python3
"""Horses: carries the motion of an animator's horse (see art-src/motion/SOURCES.md) over to DYNASTY's.

    python3 tools/anim/horse.py            # write the clips for the game
    python3 tools/anim/horse.py OUT.png    # draw them

Every bone turns as its model does. The legs are then solved anew, because our horses have farther to go: a stride reaches
further ahead and behind than it was drawn, and a hoof that stands stays on the ground. Nobody has drawn a trot, so it is made
of the walk: legs in diagonal pairs, less time on the ground, knees higher, and the back rising twice in a stride.
"""
import base64
import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import motion  # noqa: E402
import rig  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "dynasty-mod/src/main/resources/assets/dynasty/horses/horse.animation.json"
K = 7.2  # pixels to one of its units
REST = ("Idle", 0.0)

# name, parent, joint of the model that it turns with and whose place is its pivot
RIG = [("root", None, None), ("croup", "root", "Back"), ("barrel", "croup", "Torso"), ("breast", "barrel", "Torso2"), ("neck", "breast", "Neck1"), ("crest", "neck", "Neck3"),
       ("head", "crest", "Head"), ("ear_r", "head", "Ear1R"), ("ear_l", "head", "Ear1L"), ("dock", "croup", "Tail1"), ("tail", "dock", "Tail3"), ("switch", "tail", "Tail5"),
       ("arm_r", "breast", "FrontUpperLegR"), ("shank_r", "arm_r", "FrontLowerLegR"), ("hoof_r", "shank_r", "IKFrontLegR"),
       ("arm_l", "breast", "FrontUpperLegL"), ("shank_l", "arm_l", "FrontLowerLegL"), ("hoof_l", "shank_l", "IKFrontLegL"),
       ("thigh_r", "croup", "BackLegR"), ("gaskin_r", "thigh_r", "BackUpperLegR"), ("cannon_r", "gaskin_r", "BackLowerLegR"), ("heel_r", "cannon_r", "IKBackLegR"),
       ("thigh_l", "croup", "BackLegL"), ("gaskin_l", "thigh_l", "BackUpperLegL"), ("cannon_l", "gaskin_l", "BackLowerLegL"), ("heel_l", "cannon_l", "IKBackLegL")]
BONES = [n for n, _, _ in RIG]
PARENT = {n: p for n, p, _ in RIG}
JOINT = {n: j for n, _, j in RIG}
LEGS = {"front_r": ("arm_r", "shank_r", "hoof_r"), "front_l": ("arm_l", "shank_l", "hoof_l"), "back_r": ("thigh_r", "gaskin_r", "cannon_r", "heel_r"),
        "back_l": ("thigh_l", "gaskin_l", "cannon_l", "heel_l")}

LIBRARY = motion.Library(motion.HERE / "quaternius_horse.glb")
TURN0, AT0 = LIBRARY.world(*REST)
PIVOT = {n: np.zeros(3) if j is None else np.round(AT0[LIBRARY.index[j]] * K * 8) / 8 for n, _, j in RIG}
for _n in BONES:
    if not _n.endswith(("_r", "_l")):
        PIVOT[_n][0] = 0.0
    elif _n.endswith("_l"):  # the left is the right, mirrored
        PIVOT[_n] = PIVOT[_n[:-1] + "r"] * [-1, 1, 1]


class Pose:
    """Turns against the world and places of all bones."""

    def __init__(self):
        self.turn = {n: np.eye(3) for n in BONES}
        self.at = {}
        self.root = np.zeros(3)

    def place(self, bones=BONES):
        for n in bones:
            p = PARENT[n]
            self.at[n] = self.root.copy() if p is None else self.at[p] + self.turn[p] @ (PIVOT[n] - PIVOT[p])
        return self

    def copy(self):
        q = Pose()
        q.turn, q.root = dict(self.turn), self.root.copy()
        return q.place()


def source(clip, t):
    """The model's pose, and where its hooves are."""
    turns, at = LIBRARY.world(clip, t)
    pose = Pose()
    for n, _, j in RIG:
        if j is not None:
            i = LIBRARY.index[j]
            pose.turn[n] = turns[i] @ TURN0[i].T
    i = LIBRARY.index["Back"]
    shift = (at[i] - AT0[i]) * K
    pose.root = np.zeros(3)
    pose.place()
    pose.root = PIVOT["croup"] + shift - pose.at["croup"]
    pose.place()
    hooves = {}
    for leg, bones in LEGS.items():
        i = LIBRARY.index[JOINT[bones[-1]]]
        hooves[leg] = (at[i] - AT0[i]) * K + PIVOT[bones[-1]]
    return pose, hooves


def reach(pose, leg, target):
    """Bends a leg until the hoof is where it should be, no further from the pose it has than need be."""
    *chain, hoof = LEGS[leg]
    first = [pose.turn[b] for b in chain]
    angles = np.zeros(len(chain))
    own = np.array([1.0, 0.9, 0.9][:len(chain)])
    base = pose.at[chain[0]]
    ends = [PIVOT[b] - PIVOT[a] for a, b in zip(chain, (*chain[1:], hoof))]

    def solve(a):
        # An angle turns its bone and all that hang from it, fore and aft.
        at, total, places = base, 0.0, []
        for m, e, x in zip(first, ends, a):
            total += x
            places.append(at)
            at = at + rig.rx(total) @ m @ e
        return at, places
    for _ in range(40):
        at, places = solve(angles)
        miss = target - at
        if np.linalg.norm(miss[1:]) < 0.01:
            break
        j = np.array([np.cross([1.0, 0, 0], at - p) for p in places]).T[1:] * own
        step = j.T @ np.linalg.solve(j @ j.T + 1.5 * np.eye(2), miss[1:]) * own
        angles += np.clip(step, -0.25, 0.25)
    total = 0.0
    for b, m, x in zip(chain, first, angles):
        total += x
        pose.turn[b] = rig.rx(total) @ m
    pose.place()
    return pose


def sample(times, clip, longer=1.0):
    """A clip as drawn, with longer strides."""
    n = 48
    length = LIBRARY.length(clip)
    middle = {leg: np.mean([source(clip, i / n * length)[1][leg][2] for i in range(n)]) for leg in LEGS} if longer != 1 else {}
    out = []
    for t in times:
        pose, hooves = source(clip, t)
        for leg, h in hooves.items():
            h = h.copy()
            if middle:
                h[2] = middle[leg] + (h[2] - middle[leg]) * longer
            reach(pose, leg, h)
        out.append(pose)
    return out


# When a front and a hind hoof come down in the walk, in shares of the stride.
LANDS = {"front_l": 0.45, "front_r": 0.955, "back_l": 0.24, "back_r": 0.785}


def trot(n):
    """Two beats: a front leg and the hind leg across from it, then the other two."""
    length = LIBRARY.length("Walk")
    lands = {"front_l": 0.0, "back_r": 0.0, "front_r": 0.5, "back_l": 0.5}
    stance, walked = 0.42, 0.56  # shares of the stride on the ground, here and in the walk
    middle = {leg: np.mean([source("Walk", i / 48 * length)[1][leg][2] for i in range(48)]) for leg in LEGS}
    out = []
    for i in range(n):
        s = i / n
        pose, _ = source("Idle", 0.0)
        beat = math.cos(4 * math.pi * (s - stance / 2))  # highest between the beats
        pose.root = pose.root + [0, 0.25 - 1.15 * beat, 0]
        nod = rig.rx(math.radians(2.2 * math.cos(4 * math.pi * (s - 0.05))))
        for b in ("neck", "crest", "head", "ear_r", "ear_l"):
            pose.turn[b] = nod @ rig.rx(math.radians(-7 if b == "neck" else -4 if b == "crest" else 3)) @ pose.turn[b]
        swing = math.sin(4 * math.pi * s)
        for b, k in (("dock", 16), ("tail", 26), ("switch", 34)):
            pose.turn[b] = rig.rx(math.radians(k + 4 * swing)) @ pose.turn[b]
        pose.place()
        for leg, bones in LEGS.items():
            u = (s - lands[leg]) % 1.0
            # Less time on the ground than in the walk, more in the air.
            w = u / stance * walked if u < stance else walked + (u - stance) / (1 - stance) * (1 - walked)
            t = ((LANDS[leg] + w) % 1.0) * length
            drawn, hooves = source("Walk", t)
            for b in bones:
                pose.turn[b] = drawn.turn[b]
            pose.place()
            h = hooves[leg].copy()
            h[2] = middle[leg] + (h[2] - middle[leg]) * 1.5
            low = PIVOT[bones[-1]][1]
            air = 0.0 if u < stance else math.sin(math.pi * (u - stance) / (1 - stance))
            h[1] = low + (h[1] - low) * 1.25 + 1.6 * air
            reach(pose, leg, h)
        out.append(pose)
    return out


def loop(clip, n, **more):
    length = LIBRARY.length(clip)
    return dict(length=length, loop=True, poses=sample([i / n * length for i in range(n)], clip, **more))


def once(clip, start=0.0, end=None, rate=30):
    end = LIBRARY.length(clip) if end is None else end
    n = round((end - start) * rate)
    return dict(length=end - start, loop=False, poses=sample([start + (end - start) * i / n for i in range(n + 1)], clip))


def clips():
    return {
        "idle": loop("Idle", 40), "look": loop("Idle_2", 48), "graze": loop("Idle_Headlow", 40),
        # A stride covers so many blocks at ease; see Hooves.java for how it grows with the speed.
        "walk": loop("Walk", 28, longer=1.5), "trot": dict(length=0.72, loop=True, poses=trot(24)), "gallop": loop("Gallop", 24, longer=1.3),
        "jump": once("Gallop_Jump"), "hit_l": once("Idle_HitReact_Left"), "hit_r": once("Idle_HitReact_Right"), "death": once("Death"),
    }


def bake(clip):
    """Turns against the bone before, as four shorts, and the way of the root in 1/256 pixel."""
    turns, shifts, last = [], [], {}
    for pose in clip["poses"]:
        for n in BONES:
            p = PARENT[n]
            q = rig.quat(pose.turn[n] if p is None else pose.turn[p].T @ pose.turn[n])
            if n in last and q @ last[n] < 0:
                q = -q
            last[n] = q
            turns.extend(np.round(q * 32767).astype(int))
        shifts.extend(np.round(pose.root * 256).astype(int))
    pack = lambda v: base64.b64encode(np.array(v, "<i2").tobytes()).decode()  # noqa: E731
    return dict(length=round(clip["length"], 4), loop=clip["loop"], frames=len(clip["poses"]), turns=pack(turns), shifts=pack(shifts))


def bones_of(pose):
    """As figure.skin wants them."""
    return {n: (pose.turn[n], pose.at[n], PIVOT[n]) for n in BONES}


def draw(path, names=None):
    """Contact sheets with the horse as the game draws it."""
    sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "art"))
    import horses
    from PIL import Image, ImageDraw
    fig, p, pic = horses.model(coat=0, tack=True)
    rows = []
    for name, clip in clips().items():
        if names and name not in names:
            continue
        row = Image.new("RGB", (8 * 300, 260))
        for k in range(8):
            poses = clip["poses"]
            i = k * len(poses) // 8 if clip["loop"] else round(k * (len(poses) - 1) / 7)
            q = horses.F.skin(fig, p, bones_of(poses[i]))
            floor = horses.floor()
            row.paste(horses.F.draw([floor, (q, fig.faces, pic)], (300, 260), yaw=80, pitch=6, zoom=5.6, centre=(0, 17, 4)), (k * 300, 0))
        ImageDraw.Draw(row).text((6, 4), name, fill=(255, 255, 255))
        rows.append(row)
    sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height
    sheet.save(path)


if __name__ == "__main__":
    if len(sys.argv) > 1:
        draw(sys.argv[1], sys.argv[2:])
    else:
        OUT.parent.mkdir(parents=True, exist_ok=True)
        rig_out = [[n, BONES.index(PARENT[n]) if PARENT[n] else -1, *PIVOT[n].tolist()] for n in BONES]
        lines = ",\n".join(f"    {json.dumps(n)}: {json.dumps(bake(c), separators=(',', ':'))}" for n, c in clips().items())
        OUT.write_text('{\n  "bones": ' + json.dumps(rig_out, separators=(",", ":")) + ',\n  "clips": {\n' + lines + "\n  }\n}\n")
