"""The DYNASTY humanoid skeleton for animation scripts, with the inverse kinematics that turn "the fist goes here, the blade
points there" into joint angles.

Body space, as in dev.dynasty.combat.anim: pixels, Y up, facing +Z, left hand towards +X.
"""
import math

import numpy as np

BONES = [  # name, parent, pivot; the same as Bone.java
    ("root", None, (0, 0, 0)), ("hips", "root", (0, 12, 0)), ("torso", "hips", (0, 12, 0)), ("chest", "torso", (0, 17, 0)),
    ("neck", "chest", (0, 24, 0)), ("head", "neck", (0, 24, 0)),
    ("arm_r", "chest", (-6, 22, 0)), ("forearm_r", "arm_r", (-6, 17, 0)), ("hand_r", "forearm_r", (-6, 13, 0)),
    ("arm_l", "chest", (6, 22, 0)), ("forearm_l", "arm_l", (6, 17, 0)), ("hand_l", "forearm_l", (6, 13, 0)),
    ("leg_r", "hips", (-2, 12, 0)), ("shin_r", "leg_r", (-2, 6, 0)), ("foot_r", "shin_r", (-2, 1.5, 0)),
    ("leg_l", "hips", (2, 12, 0)), ("shin_l", "leg_l", (2, 6, 0)), ("foot_l", "shin_l", (2, 1.5, 0)),
]
PIVOT = {n: np.array(p, float) for n, _, p in BONES}
PARENT = {n: p for n, p, _ in BONES}


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def turn(yaw=0, pitch=0, roll=0):
    """Degrees. Yaw turns to the left, pitch bends forward, roll leans to the left hand... of the viewer in front."""
    return ry(math.radians(yaw)) @ rx(math.radians(pitch)) @ rz(math.radians(roll))


def grip(yaw, pitch, roll):
    """How a fist is held: where the weapon points (yaw to the left, pitch up) and which way the knuckles face.

    Roll 0 has the knuckles down, 90 to the left, -90 to the right.
    """
    return ry(math.radians(yaw)) @ rx(math.radians(-pitch)) @ rz(math.radians(roll))


def unit(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def limb(origin, target, upper, lower, pole, hinge):
    """Two-bone chain hanging along -Y. Returns world turns of both bones.

    pole: the way the middle joint should point. hinge: -1 for elbows (bend forward), 1 for knees (bend backward).
    """
    d = target - origin
    dist = np.linalg.norm(d)
    dist = min(max(dist, abs(upper - lower) + 0.05), upper + lower - 0.02)
    axis = unit(d)
    side = unit(pole - axis * np.dot(pole, axis))
    cos_a = (upper ** 2 + dist ** 2 - lower ** 2) / (2 * upper * dist)
    a = math.acos(max(-1, min(1, cos_a)))
    joint = origin + axis * math.cos(a) * upper + side * math.sin(a) * upper
    end = origin + axis * dist
    # The hinge axis is the limb's own X. An elbow sits behind the line from shoulder to hand.
    x = unit(np.cross(side, axis)) * hinge

    def frame(direction):
        y = -unit(direction)
        z = np.cross(x, y)
        return np.column_stack([x, y, z])

    return frame(joint - origin), frame(end - joint), end


def euler(m):
    """Angles in degrees such that m = Rz(z) Ry(y) Rx(x)."""
    y = math.asin(max(-1, min(1, -m[2, 0])))
    if abs(m[2, 0]) < 0.99999:
        return np.degrees([math.atan2(m[2, 1], m[2, 2]), y, math.atan2(m[1, 0], m[0, 0])])
    return np.degrees([math.atan2(-m[1, 2], m[1, 1]), y, 0])


class Pose:
    """World transforms of all bones."""

    def __init__(self):
        self.turn = {n: np.eye(3) for n in PIVOT}   # world
        self.shift = {n: np.zeros(3) for n in PIVOT}  # local
        self.at = {}

    def place(self, name):
        p = PARENT[name]
        if p is None:
            self.at[name] = PIVOT[name] + self.shift[name]
        else:
            self.at[name] = self.at[p] + self.turn[p] @ (PIVOT[name] - PIVOT[p] + self.shift[name])
        return self.at[name]

    def local(self, name):
        p = PARENT[name]
        return self.turn[name] if p is None else self.turn[p].T @ self.turn[name]


REACH = 2.6  # how far a shoulder may slide towards what the hand holds


def solve(c, reach=REACH):
    """Channels to pose. See clips.py for what the channels mean."""
    pose = Pose()
    pose.turn["root"] = np.eye(3)
    pose.place("root")
    pose.shift["hips"] = np.array(c["hips"], float)
    pose.place("hips")
    pose.turn["hips"] = turn(*c["hips_turn"])
    pose.turn["torso"] = pose.turn["hips"] @ turn(*c["torso"])
    pose.place("torso")
    pose.turn["chest"] = pose.turn["torso"] @ turn(*c["chest"])
    pose.place("chest")
    pose.turn["neck"] = pose.turn["chest"]
    pose.place("neck")
    pose.turn["head"] = turn(*c["look"])  # the eyes stay on the enemy whatever the body does
    pose.place("head")

    hand_r = np.array(c["hand_r"], float)
    grip_r = grip(*c["grip_r"])
    arm(pose, "r", hand_r, np.array(c["elbow_r"], float), grip_r, reach)
    if c["on_haft"][0] > 0.001:
        # The second hand holds the weapon some way along it; grip_l then only matters for the part that lets go.
        w = c["on_haft"][0]
        along = pose.at["hand_r"] + grip_r @ np.array([0, 0, c["on_haft"][1]])
        hand_l = np.array(c["hand_l"], float) * (1 - w) + along * w
        q = grip_r @ rz(math.radians(c["on_haft"][2]))
        grip_l = blend(grip(*c["grip_l"]), q, w)
    else:
        hand_l, grip_l = np.array(c["hand_l"], float), grip(*c["grip_l"])
    arm(pose, "l", hand_l, np.array(c["elbow_l"], float), grip_l, reach)

    for s in "rl":
        foot = np.array(c["foot_" + s][:3], float)
        yaw, pitch = c["foot_" + s][3:]
        leg, shin, ankle = f"leg_{s}", f"shin_{s}", f"foot_{s}"
        origin = pose.place(leg)
        toes = turn(yaw, 0)
        a, b, _ = limb(origin, foot, 6, 4.5, toes @ np.array([0, 0.1, 1.0]), 1)
        pose.turn[leg], pose.turn[shin] = a, b
        pose.place(shin)
        pose.turn[ankle] = turn(yaw, pitch)
        pose.place(ankle)
    return pose


def arm(pose, s, target, pole, fist, reach):
    upper, lower, hand = f"arm_{s}", f"forearm_{s}", f"hand_{s}"
    origin = pose.place(upper)
    gap = target - origin
    over = np.linalg.norm(gap) - 8.9
    if over > 0:
        slide = unit(gap) * min(over, reach)
        pose.shift[upper] = pose.turn["chest"].T @ slide
        origin = pose.place(upper)
    a, b, _ = limb(origin, target, 5, 4, pole, -1)
    pose.turn[upper], pose.turn[lower] = a, b
    pose.place(lower)
    pose.turn[hand] = fist
    pose.place(hand)


def quat(m):
    t = np.trace(m)
    if t > 0:
        s = math.sqrt(t + 1) * 2
        q = [s / 4, (m[2, 1] - m[1, 2]) / s, (m[0, 2] - m[2, 0]) / s, (m[1, 0] - m[0, 1]) / s]
    else:
        i = int(np.argmax(np.diag(m)))
        j, k = (i + 1) % 3, (i + 2) % 3
        s = math.sqrt(max(1e-12, m[i, i] - m[j, j] - m[k, k] + 1)) * 2
        q = [0.0] * 4
        q[0] = (m[k, j] - m[j, k]) / s
        q[i + 1] = s / 4
        q[j + 1] = (m[j, i] + m[i, j]) / s
        q[k + 1] = (m[k, i] + m[i, k]) / s
    return np.array(q)


def matrix(q):
    w, x, y, z = q / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y)],
                     [2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x)],
                     [2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y)]])


def slerp(a, b, t):
    d = float(np.dot(a, b))
    if d < 0:
        b, d = -b, -d
    if d > 0.9995:
        q = a + (b - a) * t
        return q / np.linalg.norm(q)
    o = math.acos(d)
    return (math.sin((1 - t) * o) * a + math.sin(t * o) * b) / math.sin(o)


def blend(a, b, t):
    return matrix(slerp(quat(a), quat(b), t))
