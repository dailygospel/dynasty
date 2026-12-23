#!/usr/bin/env python3
"""Turns the poses in clips.py into animation files that Blockbench can open and the game reads.

    python3 tools/anim/build.py            # write the files
    python3 tools/anim/build.py --report   # also list fists that cannot reach their target
"""
import json
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import rig  # noqa: E402

OUT = Path("dynasty-combat/src/main/resources/data/dynasty/combat")
STEP = 0.0125  # a blade covers half a circle in a tenth of a second


def pchip(xs, ys, x):
    """Smooth, and never overshoots a key: a held pose stays held."""
    n = len(xs)
    if n == 1 or x <= xs[0]:
        return ys[0]
    if x >= xs[-1]:
        return ys[-1]
    h = np.diff(xs)
    d = np.diff(ys, axis=0) / h[:, None]
    i = int(np.searchsorted(xs, x, side="right")) - 1

    def slope(k):
        if k == 0 or k == n - 1:
            return np.zeros_like(ys[0])
        a, b = d[k - 1], d[k]
        w1, w2 = 2 * h[k] + h[k - 1], h[k] + 2 * h[k - 1]
        same = a * b > 0
        out = np.zeros_like(a)
        out[same] = (w1 + w2) / (w1 / a[same] + w2 / b[same])
        return out

    t = (x - xs[i]) / h[i]
    m0, m1 = slope(i) * h[i], slope(i + 1) * h[i]
    return ((2 * t ** 3 - 3 * t ** 2 + 1) * ys[i] + (t ** 3 - 2 * t ** 2 + t) * m0
            + (-2 * t ** 3 + 3 * t ** 2) * ys[i + 1] + (t ** 3 - t ** 2) * m1)


class Track:
    def __init__(self, clip):
        self.clip = clip
        state = dict(clip["base"])
        times, states = [], []
        for t, change in clip["keys"]:
            state = {**state, **change}
            times.append(t)
            states.append(state)
        self.times = np.array(times, float)
        self.channels = {k: np.array([s[k] for s in states], float) for k in state}

    def at(self, t):
        return {k: pchip(self.times, v, t) for k, v in self.channels.items()}

    def pose(self, t):
        return rig.solve(self.at(t), self.clip.get("reach", rig.REACH))


def thin(times, values, error):
    """Drops keys that lie on the way between their neighbours."""
    keep = [0]
    i = 0
    while i < len(times) - 1:
        j = len(times) - 1
        while j > i + 1:
            if all(error(values[i], values[j], (times[k] - times[i]) / (times[j] - times[i]), values[k]) for k in range(i + 1, j)):
                break
            j -= 1
        keep.append(j)
        i = j
    return keep


def close_turn(a, b, t, v):
    return abs(float(np.dot(rig.slerp(a, b, t), v))) > 0.99999


def close_shift(a, b, t, v):
    return float(np.abs(a + (b - a) * t - v).max()) < 0.04


def num(v):
    r = round(float(v), 2)
    return int(r) if r == int(r) else r


class Plain:
    """Lets a clip from clips.py and a take from takes.py be asked the same things."""

    def __init__(self, clip):
        keyed = isinstance(clip, dict)
        self.length, self.loop, self.marks = (clip["length"], clip["loop"], clip.get("marks")) if keyed else (clip.length, clip.loop, clip.marks)
        self.pose = Track(clip).pose if keyed else clip.pose


def bake(name, clip):
    track = Plain(clip)
    n = round(track.length / STEP)
    times = [round(i * STEP, 4) for i in range(n + 1)]
    poses = [track.pose(t) for t in times]
    bones = {}
    for bone in rig.PIVOT:
        entry = {}
        quats = [rig.quat(p.local(bone)) for p in poses]
        if any(abs(q[0]) < 0.999999 for q in quats):
            keep = thin(times, quats, close_turn)
            keys = {}
            for i in keep:
                a, b, c = rig.euler(rig.matrix(quats[i]))
                keys[f"{times[i]:g}" if times[i] else "0.0"] = [num(a), num(-b), num(-c)]
            entry["rotation"] = keys if len(keys) > 1 else next(iter(keys.values()))
        shifts = [p.shift[bone] for p in poses]
        if any(np.abs(s).max() > 0.02 for s in shifts):
            keep = thin(times, shifts, close_shift)
            entry["position"] = {(f"{times[i]:g}" if times[i] else "0.0"): [num(shifts[i][0]), num(shifts[i][1]), num(-shifts[i][2])] for i in keep}
        if entry:
            bones[bone] = entry
    out = {"loop": True} if track.loop else {}
    out["animation_length"] = track.length
    out["bones"] = bones
    if track.marks:
        out["timeline"] = {f"{t:g}": m for m, t in sorted(track.marks.items(), key=lambda e: e[1])}
    return out


def report(name, clip):
    track = Track(clip)
    worst = {}
    for i in range(round(clip["length"] / STEP) + 1):
        c = track.at(i * STEP)
        p = rig.solve(c)
        want = {"r": c["hand_r"]}
        if c["on_haft"][0] > 0.5:
            want["l"] = p.at["hand_r"] + rig.grip(*c["grip_r"]) @ np.array([0, 0, c["on_haft"][1]])
        else:
            want["l"] = c["hand_l"]
        for s, w in want.items():
            miss = float(np.linalg.norm(p.at["hand_" + s] - w))
            if miss > worst.get(s, (0, 0))[0]:
                worst[s] = (miss, i * STEP)
        for s in "rl":
            miss = float(np.linalg.norm(p.at["foot_" + s] - c["foot_" + s][:3]))
            if miss > worst.get("foot_" + s, (0, 0))[0]:
                worst["foot_" + s] = (miss, i * STEP)
    bad = {k: f"{m:.1f}px at {t:.2f}s" for k, (m, t) in worst.items() if m > 0.7}
    if bad:
        print(name, bad)


def write(path, clips):
    lines = []
    with ProcessPoolExecutor() as pool:
        done = list(pool.map(bake, clips.keys(), clips.values()))
    for name, baked in zip(clips, done):
        bones = ",\n".join(f"        {json.dumps(b)}: {json.dumps(v, separators=(',', ':'))}" for b, v in baked.pop("bones").items())
        head = "".join(f"      {json.dumps(k)}: {json.dumps(v)},\n" for k, v in baked.items())
        lines.append(f"    {json.dumps(name)}: {{\n{head}      \"bones\": {{\n{bones}\n      }}\n    }}")
    path.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n' + ",\n".join(lines) + "\n  }\n}\n")


if __name__ == "__main__":
    import clips
    import first_person
    import takes
    write(OUT / "humanoid.animation.json", {**clips.CLIPS, **takes.TAKES})
    write(OUT / "first_person.animation.json", first_person.CLIPS)
    if "--report" in sys.argv:
        for n, c in clips.CLIPS.items():
            if n not in takes.TAKES:
                report(n, c)
