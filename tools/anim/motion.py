"""Reads motion made by animators (glTF, see art-src/motion/SOURCES.md) and carries it over to DYNASTY's skeleton.

Other rigs have other proportions, so nothing is copied but directions: where each part of the body turns, where every limb
points, and how the fist holds a weapon. Feet are placed anew so that they stand on the ground.
"""
import json
import math
import struct
from functools import lru_cache
from pathlib import Path

import numpy as np

import rig

HERE = Path(__file__).resolve().parents[2] / "art-src/motion"

KAYKIT = dict(hips="hips", torso="spine", chest="chest", head="head", arm="upperarm.{}", forearm="lowerarm.{}", hand="hand.{}", tip="handslot.{}", leg="upperleg.{}", shin="lowerleg.{}",
              foot="foot.{}", toe="toes.{}", rest="T-Pose")
QUATERNIUS = dict(hips="pelvis", torso="spine_01", chest="spine_03", head="Head", arm="upperarm_{}", forearm="lowerarm_{}", hand="hand_{}", tip="middle_01_{}", leg="thigh_{}", shin="calf_{}",
                  foot="foot_{}", toe="ball_{}", rest="A_TPose")


def rotation(q):
    """From glTF's x, y, z, w."""
    return rig.matrix(np.array([q[3], q[0], q[1], q[2]]))


class Library:
    """A file of clips over one rig."""

    def __init__(self, path):
        data = Path(path).read_bytes()
        n = struct.unpack("<I", data[12:16])[0]
        self.doc = json.loads(data[20:20 + n])
        self.bin = data[28 + n:]
        self.nodes = self.doc["nodes"]
        self.parent = {c: i for i, node in enumerate(self.nodes) for c in node.get("children", [])}
        self.index = {node.get("name"): i for i, node in enumerate(self.nodes)}
        self.clips = {a["name"]: a for a in self.doc["animations"]}
        self.names = KAYKIT if "handslot.r" in self.index else QUATERNIUS

    @lru_cache(None)
    def numbers(self, i):
        a = self.doc["accessors"][i]
        view = self.doc["bufferViews"][a["bufferView"]]
        wide = {"SCALAR": 1, "VEC3": 3, "VEC4": 4}[a["type"]]
        kind = {5126: "<f4", 5122: "<i2", 5120: "i1", 5121: "u1", 5123: "<u2"}[a["componentType"]]
        start = view.get("byteOffset", 0) + a.get("byteOffset", 0)
        out = np.frombuffer(self.bin, kind, a["count"] * wide, start).astype(float).reshape(a["count"], wide)
        return out / {"<i2": 32767, "i1": 127}.get(kind, 1) if a.get("normalized") else out

    def length(self, clip):
        return max(self.numbers(s["input"])[-1][0] for s in self.clips[clip]["samplers"])

    def world(self, clip, t):
        """Turn and place of every joint at a moment."""
        move = {}
        a = self.clips[clip]
        for c in a["channels"]:
            s = a["samplers"][c["sampler"]]
            xs, ys = self.numbers(s["input"])[:, 0], self.numbers(s["output"])
            if s.get("interpolation") == "CUBICSPLINE":
                ys = ys[1::3]
            i = int(np.clip(np.searchsorted(xs, t, side="right") - 1, 0, len(xs) - 1))
            j = min(i + 1, len(xs) - 1)
            k = 0.0 if i == j or s.get("interpolation") == "STEP" else float(np.clip((t - xs[i]) / (xs[j] - xs[i]), 0, 1))
            path = c["target"]["path"]
            if path == "rotation":
                p, q = ys[i], ys[j]
                q = -q if p @ q < 0 else q
                v = p + (q - p) * k
                v = v / np.linalg.norm(v)
            else:
                v = ys[i] + (ys[j] - ys[i]) * k
            move[c["target"]["node"], path] = v
        turns, places = {}, {}

        def visit(i):
            if i in turns:
                return
            node = self.nodes[i]
            r = rotation(move.get((i, "rotation"), node.get("rotation", (0, 0, 0, 1))))
            p = np.array(move.get((i, "translation"), node.get("translation", (0, 0, 0))), float)
            if i in self.parent:
                up = self.parent[i]
                visit(up)
                r, p = turns[up] @ r, places[up] + turns[up] @ (p * self.scale(up))
            turns[i], places[i] = r, p
        for i in range(len(self.nodes)):
            visit(i)
        return turns, places

    def scale(self, i):
        s = self.nodes[i].get("scale", (1, 1, 1))[0]
        return s * (self.scale(self.parent[i]) if i in self.parent else 1)

    @lru_cache(None)
    def rest(self):
        return self.world(self.names["rest"], 0)

    def joint(self, part, side=""):
        return self.index[self.names[part].format(side)]

    @lru_cache(None)
    def fist(self, side):
        """How the fist would hold a weapon while the arms are stretched out: it points ahead, the knuckles away from the body."""
        _, at = self.rest()
        out = rig.unit(at[self.joint("hand", side)] - at[self.joint("forearm", side)])
        ahead = np.array([0, 0, 1.0])
        if self.names is KAYKIT:
            r, _ = self.rest()
            ahead = r[self.joint("tip", side)] @ np.array([0, 1.0, 0])
        y = -rig.unit(out - ahead * (out @ ahead))
        return np.column_stack([np.cross(y, ahead), y, ahead])

    def frame(self, clip, t):
        """The pose at a moment, as a Frame."""
        turns, at = self.world(clip, t)
        turns0, at0 = self.rest()

        def turned(part, side=""):
            j = self.joint(part, side)
            return turns[j] @ turns0[j].T
        f = Frame()
        legs = np.linalg.norm(at0[self.joint("leg", "r")] - at0[self.joint("shin", "r")]) + np.linalg.norm(at0[self.joint("shin", "r")] - at0[self.joint("foot", "r")])
        k = 10.5 / legs
        h = self.joint("hips")
        f.hips = (at[h] - at0[h]) * k
        f.turn = {p: turned(p) for p in ("hips", "torso", "chest", "head")}
        pose = f.trunk()
        for s in "rl":
            shoulder, elbow, wrist = (at[self.joint(p, s)] for p in ("arm", "forearm", "hand"))
            a, b = rig.unit(elbow - shoulder), rig.unit(wrist - elbow)
            home = pose.at["chest"] + pose.turn["chest"] @ (rig.PIVOT["arm_" + s] - rig.PIVOT["chest"])
            hand = home + 5 * a + 4 * b
            pole = home + 5 * a - (home + hand) / 2
            f.arm(pose, s, hand, rig.unit(pole) if np.linalg.norm(pole) > 0.25 else pose.turn["chest"] @ np.array([-0.4 if s == "r" else 0.4, -0.4, -1.0]), turned("hand", s) @ self.fist(s))
            hip, knee, ankle = (at[self.joint(p, s)] for p in ("leg", "shin", "foot"))
            start = pose.at["hips"] + pose.turn["hips"] @ (rig.PIVOT["leg_" + s] - rig.PIVOT["hips"])
            c, d = rig.unit(knee - hip), rig.unit(ankle - knee)
            foot = start + 6 * c + 4.5 * d
            bend = start + 6 * c - (start + foot) / 2
            q = turned("foot", s)
            f.foot[s] = foot
            f.sole[s] = q
            f.knee[s] = rig.unit(bend) if np.linalg.norm(bend) > 0.3 else q @ np.array([0, 0.1, 1.0])
        return f


class Frame:
    """A pose as goals: how the trunk turns, where fists and feet are. Frames can be mixed and changed before they are solved."""

    def __init__(self):
        self.hips = np.zeros(3)
        self.turn = {p: np.eye(3) for p in ("hips", "torso", "chest", "head")}
        self.hand, self.elbow, self.grip = {}, {}, {}       # in the space of the chest, but turns are the world's
        self.foot, self.sole, self.knee = {}, {}, {}
        self.haft = (0.0, -3.0, 0.0)                          # as on_haft in clips.py

    def copy(self):
        f = Frame()
        f.hips, f.turn, f.haft = self.hips.copy(), dict(self.turn), tuple(self.haft)
        for n in ("hand", "elbow", "grip", "foot", "sole", "knee"):
            setattr(f, n, {k: np.array(v) for k, v in getattr(self, n).items()})
        return f

    def trunk(self):
        pose = rig.Pose()
        pose.place("root")
        pose.shift["hips"] = np.array(self.hips, float)
        pose.place("hips")
        for part in ("hips", "torso", "chest"):
            pose.turn[part] = self.turn[part]
            pose.place(part)
        pose.turn["neck"] = pose.turn["chest"]
        pose.place("neck")
        pose.turn["head"] = self.turn["head"]
        pose.place("head")
        return pose

    def arm(self, pose, s, hand, pole, grip):
        """Notes where a fist is in the world."""
        back = pose.turn["chest"].T
        self.hand[s] = back @ (hand - pose.at["chest"])
        self.elbow[s] = back @ pole
        self.grip[s] = grip

    def place(self, s):
        """Where a fist is in the world."""
        pose = self.trunk()
        return pose.at["chest"] + pose.turn["chest"] @ self.hand[s]

    def solve(self, reach=rig.REACH):
        pose = self.trunk()
        chest, at = pose.turn["chest"], pose.at["chest"]
        right = at + chest @ self.hand["r"]
        rig.arm(pose, "r", right, chest @ self.elbow["r"], self.grip["r"], reach)
        left, grip = at + chest @ self.hand["l"], self.grip["l"]
        w, along, roll = self.haft
        if w > 0.001:
            on = pose.at["hand_r"] + self.grip["r"] @ np.array([0, 0, along])
            left = left * (1 - w) + on * w
            grip = rig.blend(grip, self.grip["r"] @ rig.rz(math.radians(roll)), w)
        rig.arm(pose, "l", left, chest @ self.elbow["l"], grip, reach)
        for s in "rl":
            leg, shin, foot = f"leg_{s}", f"shin_{s}", f"foot_{s}"
            origin = pose.place(leg)
            pose.turn[leg], pose.turn[shin], _ = rig.limb(origin, self.foot[s], 6, 4.5, self.knee[s], 1)
            pose.place(shin)
            pose.turn[foot] = self.sole[s]
            pose.place(foot)
        return pose

    @staticmethod
    def of(pose, haft=(0.0, -3.0, 0.0)):
        """Goals of a pose that has been solved already."""
        f = Frame()
        f.hips = pose.shift["hips"].copy()
        f.turn = {p: pose.turn[p] for p in ("hips", "torso", "chest", "head")}
        for s in "rl":
            elbow = pose.at["forearm_" + s] - (pose.at["arm_" + s] + pose.at["hand_" + s]) / 2
            f.arm(pose, s, pose.at["hand_" + s], rig.unit(elbow), pose.turn["hand_" + s])
            knee = pose.at["shin_" + s] - (pose.at["leg_" + s] + pose.at["foot_" + s]) / 2
            f.foot[s], f.sole[s], f.knee[s] = pose.at["foot_" + s].copy(), pose.turn["foot_" + s], rig.unit(knee)
        f.haft = haft
        return f


def mix(a, b, t, arms=None):
    """Between two frames; `arms` may give the arms a share of their own."""
    if t <= 0 and not arms:
        return a.copy()
    u = t if arms is None else arms
    f = Frame()
    f.hips = a.hips * (1 - t) + b.hips * t
    f.turn = {p: rig.blend(a.turn[p], b.turn[p], t) for p in a.turn}
    for s in "rl":
        f.hand[s] = a.hand[s] * (1 - u) + b.hand[s] * u
        f.elbow[s] = rig.unit(a.elbow[s] * (1 - u) + b.elbow[s] * u + 1e-6)
        f.grip[s] = rig.blend(a.grip[s], b.grip[s], u)
        f.foot[s] = a.foot[s] * (1 - t) + b.foot[s] * t
        f.sole[s] = rig.blend(a.sole[s], b.sole[s], t)
        f.knee[s] = rig.unit(a.knee[s] * (1 - t) + b.knee[s] * t + 1e-6)
    f.haft = tuple(p * (1 - u) + q * u for p, q in zip(a.haft, b.haft))
    return f
