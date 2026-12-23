"""Moves made from recorded and hand-made motion (motion.py), bent to DYNASTY's timing, stances and weapons.

A take names a clip and says which moment of it is shown when (`warp`), so that a blade arrives exactly when the rules say it
cuts. On top come keyed changes, each a table of times: `hips` moves the pelvis, `chest` turns the ribcage further, `grip`
says where the weapon points, `feet` puts the feet down, `far` scales how far the trunk turns. Everything flows out of the
stance and back into it.
"""
import math

import numpy as np

import clips
import motion
import rig

LIBRARY = {k: motion.Library(motion.HERE / f"{v}.glb") for k, v in dict(q="quaternius", m="kaykit_melee", big="kaykit_giant", g="kaykit_general", r="kaykit_ranged", s="kaykit_steps").items()}


def smooth(t):
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


class Keys:
    """Values over time, smooth and without overshoot."""

    def __init__(self, table):
        self.t = np.array(sorted(table), float)
        self.v = np.array([np.atleast_1d(np.array(table[k], float)) for k in sorted(table)])

    def __call__(self, t):
        from build import pchip
        return pchip(self.t, self.v, t)


def stance(channels):
    return motion.Frame.of(rig.solve(channels), tuple(channels["on_haft"]))


def scaled(m, k):
    """The same turn, k times as far."""
    q = rig.quat(m)
    q = -q if q[0] < 0 else q
    a = 2 * math.acos(min(1.0, q[0]))
    if a < 1e-5:
        return m
    axis = q[1:] / math.sin(a / 2)
    h = a * k / 2
    return rig.matrix(np.concatenate([[math.cos(h)], axis * math.sin(h)]))


MIRROR = np.diag([-1.0, 1, 1])


def mirrored(f):
    out = f.copy()
    out.hips = MIRROR @ f.hips
    out.turn = {p: MIRROR @ m @ MIRROR for p, m in f.turn.items()}
    for a, b in ("rl", "lr"):
        for n in ("hand", "elbow", "foot", "knee"):
            getattr(out, n)[a] = MIRROR @ getattr(f, n)[b]
        for n in ("grip", "sole"):
            getattr(out, n)[a] = MIRROR @ getattr(f, n)[b] @ MIRROR
    return out


class Take:
    def __init__(self, length, source=None, warp=None, base=None, end=None, fade=(0.08, 0.7), marks=None, loop=False, far=1.0, root=(1, 1, 1), mirror=False, look=0.8,
                 haft=None, tilt=None, hips=None, chest=None, grip=None, grip_l=None, feet=None, hand=None, hand_l=None, spin=False):
        self.length, self.loop, self.marks = length, loop, marks or {}
        self.source = source
        self.warp = Keys(warp) if warp else None
        self.base = stance(base) if base else None
        self.end = stance(end) if end else self.base
        self.fade, self.root, self.mirror, self.look, self.haft, self.tilt, self.spin = fade, np.array(root, float), mirror, look, haft, tilt, spin
        self.far = Keys(far if isinstance(far, dict) else {0: far})
        table = lambda v: Keys(v) if v else None  # noqa: E731
        self.hips, self.chest, self.grip, self.grip_l, self.hand, self.hand_l = map(table, (hips, chest, grip, grip_l, hand, hand_l))
        self.feet = {s: Keys(k) for s, k in (feet or {}).items()}

    def frame(self, t):
        lib, clip = self.source
        lib = LIBRARY[lib]
        f = lib.frame(clip, float(self.warp(t)[0]))
        if self.mirror:
            f = mirrored(f)
        # The game moves the body; the clip only sways around it.
        gone = f.hips * (1 - self.root)
        f.hips = f.hips - gone
        for s in "rl":
            f.foot[s] = f.foot[s] - gone
        k = float(self.far(t)[0])
        if k != 1:
            for p in ("hips", "torso", "chest"):
                old = f.turn[p]
                f.turn[p] = scaled(old, k)
                if p == "chest":
                    for s in "rl":
                        f.grip[s] = f.turn[p] @ old.T @ f.grip[s]
        if self.hips:
            f.hips = f.hips + self.hips(t)
        if self.chest:
            q = rig.turn(*self.chest(t))
            f.turn["torso"] = scaled(q, 0.5) @ f.turn["torso"]
            f.turn["chest"] = q @ f.turn["chest"]
            for s in "rl":
                f.grip[s] = q @ f.grip[s]
        for s, extra in (("r", self.hand), ("l", self.hand_l)):
            if extra:
                f.hand[s] = f.hand[s] + extra(t)
        if self.tilt:
            f.grip["r"] = f.grip["r"] @ rig.rx(math.radians(self.tilt))
        for s, keys in (("r", self.grip), ("l", self.grip_l)):
            if keys:
                f.grip[s] = rig.grip(*keys(t))
        for s, keys in self.feet.items():
            x, y, z, yaw, pitch = keys(t)
            f.foot[s], f.sole[s] = np.array([x, y, z]), rig.turn(yaw, pitch)
            f.knee[s] = rig.turn(yaw, 0) @ np.array([0, 0.1, 1.0])
        if self.look and not self.spin:
            f.turn["head"] = rig.blend(f.turn["head"], rig.turn(0, 4, 0), self.look)
        if self.haft:
            f.haft = self.haft
        if self.base and not self.loop:
            f = motion.mix(self.base, f, smooth(t / self.fade[0]))
            if self.fade[1] < self.length:  # the dead do not get up again
                f = motion.mix(f, self.end, smooth((t - self.fade[1]) / (self.length - self.fade[1])))
        return f

    def pose(self, t, reach=rig.REACH):
        f = self.frame(t)
        for s in "rl":  # nobody stands in the ground
            f.foot[s][1] = max(f.foot[s][1], 1.5)
        return f.solve(reach)


class Alive:
    """A stance that is held, but never still: breath, weight that shifts, a point that wavers. Everything at its own pace."""

    def __init__(self, base, length, much=1.0, sway=1.0):
        self.base, self.length, self.much, self.sway, self.loop, self.marks = base, length, much, sway, True, {}

    def frame(self, t):
        a = 2 * math.pi * t / self.length
        b, k, w = dict(self.base), self.much, self.sway
        add = lambda n, *v: b.__setitem__(n, tuple(p + q for p, q in zip(b[n], v)))  # noqa: E731
        breath = math.sin(a)
        add("hips", 0.3 * w * math.sin(a + 0.8), -0.28 * k * (0.5 - 0.5 * math.cos(a)), 0.2 * w * math.cos(a))
        add("hips_turn", 1.6 * w * math.sin(a + 0.8), 0, 0.8 * w * math.sin(a + 0.8))
        add("chest", -1.2 * w * math.sin(a + 0.4), -1.6 * k * breath, 0)
        add("hand_r", 0, 0.3 * k * math.sin(a - 0.5), 0.18 * k * math.sin(a - 0.9))
        add("hand_l", 0, 0.3 * k * math.sin(a - 0.7), 0.18 * k * math.sin(a - 1.1))
        add("grip_r", 1.5 * w * math.sin(a - 1.0), 2.4 * k * math.sin(a - 1.2), 0)
        return stance(b)

    def pose(self, t, reach=rig.REACH):
        return self.frame(t).solve(reach)


class Gait(Take):
    """A loop of steps, with longer strides than its maker's: DYNASTY's people have short legs."""

    def __init__(self, length, source, stride=1.0, lift=1.0, narrow=0.75, down=0.0, **o):
        super().__init__(length, source, {0: 0, length: LIBRARY[source[0]].length(source[1])}, loop=True, **o)
        self.stride, self.lift, self.narrow, self.down = stride, lift, narrow, down

    def frame(self, t):
        f = super().frame(t)
        f.hips[1] += self.down
        for s in "rl":
            x, y, z = f.foot[s]
            f.foot[s] = np.array([x * self.narrow, 1.5 + max(0, y - 1.75) * self.lift, z * self.stride])
        return f


SWORD, GREAT, FISTS, BOW, STAND, CASTER, SPEAR = clips.SWORD, clips.GREAT, clips.FISTS, clips.BOW, clips.STAND, clips.CASTER, clips.SPEAR


def marks(start, end, combo, charge=None):
    m = {"active_start": start, "active_end": end, "combo": combo}
    return m if charge is None else {**m, "charge": charge}


def steps(base, **moves):
    """Feet that start and end in the stance: {time: change of the ankle's x, y, z, yaw, pitch}."""
    return {s: {t: tuple(a + b for a, b in zip(base["foot_" + s], d)) for t, d in moves.get(s, {0: (0,) * 5}).items()} for s in "rl"}


O = (0, 0, 0, 0, 0)

TAKES = {
    "idle": Take(2.5, ("q", "Idle_Loop"), {0: 0, 2.5: 2.5}, loop=True, tilt=62, root=(1, 0.5, 1), far=0.8,
                 feet={"r": {0: (-2.7, 1.5, -0.7, -14, 0)}, "l": {0: (2.7, 1.5, 0.7, 12, 0)}}),
    "talk": Take(2.93, ("q", "Idle_Talking_Loop"), {0: 0, 2.93: 2.93}, loop=True, tilt=40, root=(1, 0.5, 1), look=0.45,
                 feet={"r": {0: (-2.7, 1.5, -0.7, -14, 0)}, "l": {0: (2.7, 1.5, 0.7, 12, 0)}}),
    "walk": Gait(1.0, ("q", "Walk_Loop"), stride=1.45, lift=1.0, narrow=0.62, look=0.9, grip={0: (6, -34, 0), 0.25: (8, -40, 0), 0.5: (6, -48, 0), 0.75: (8, -40, 0), 1.0: (6, -34, 0)}),
    "run": Gait(0.64, ("q", "Jog_Fwd_Loop"), stride=1.1, lift=0.95, narrow=0.7, down=-0.4, look=0.9, far=0.38, grip={0: (10, 18, 0), 0.16: (6, 4, 0), 0.32: (0, -8, 0), 0.48: (6, 4, 0), 0.64: (10, 18, 0)}),
    "stance_one_handed": Alive(SWORD, 2.4),
    "stance_spear": Alive(SPEAR, 2.6, 0.8),
    "stance_two_handed": Alive(GREAT, 2.6),
    "stance_unarmed": Alive(FISTS, 1.6, 1.3, 1.4),
    "stance_bow": Alive(BOW, 2.8, 0.8),
    "carry_two_handed": Alive(clips.SHOULDERED, 3.2, 0.7, 0.6),

    # From the right shoulder down across the body.
    "attack_one_handed_light_1": Take(
        0.9, ("q", "Sword_Attack"), {0: 0.08, 0.2: 0.25, 0.3: 0.325, 0.36: 0.37, 0.42: 0.42, 0.5: 0.48, 0.62: 0.6, 0.76: 0.8, 0.9: 0.95}, base=SWORD, fade=(0.1, 0.62),
        marks=marks(0.35, 0.5, 0.65), far=0.82, hips={0: (0, 0, 0), 0.25: (-0.6, 0, -1.6), 0.42: (0.4, 0.6, 3), 0.62: (0.4, 0.8, 3.2), 0.9: (0, 0, 0)},
        grip={0: (14, 50, 0), 0.2: (-60, 60, 20), 0.29: (-128, 52, 52), 0.36: (-72, 34, 68), 0.42: (6, 2, 74), 0.5: (84, -13, 82), 0.64: (112, -16, 86), 0.9: (14, 50, 0)},
        feet=steps(SWORD, l={0: O, 0.2: (0, 0.6, -0.8, 0, -8), 0.29: (0, 1.7, 2, 0, -14), 0.37: (0.2, 0, 4, 0, 0), 0.66: (0.2, 0, 4, 0, 0), 0.8: (0, 0.8, 1.5, 0, 0), 0.9: O},
                   r={0: O, 0.36: O, 0.5: (0, 0.3, 1.4, 18, 22), 0.68: (0, 0.3, 1.4, 18, 22), 0.9: O})),
    # And back again.
    "attack_one_handed_light_2": Take(
        0.85, ("m", "Melee_1H_Attack_Slice_Horizontal"), {0: 0.05, 0.2: 0.17, 0.28: 0.21, 0.33: 0.25, 0.38: 0.285, 0.45: 0.36, 0.6: 0.5, 0.85: 0.9}, base=SWORD, fade=(0.08, 0.55),
        marks=marks(0.3, 0.45, 0.6), far=1.25, hips={0: (0, 0, 0), 0.22: (0.8, -1.6, 0.6), 0.37: (-0.4, -1.4, 1), 0.6: (-0.4, -1.4, 0), 0.85: (0, -0.6, 0)},
        chest={0: (0, 0, 0), 0.24: (22, 8, 6), 0.37: (-8, 8, 0), 0.48: (-24, 4, -4), 0.85: (0, 0, 0)},
        grip={0: (14, 50, 0), 0.22: (146, 24, -74), 0.3: (92, 12, -88), 0.37: (4, 3, -90), 0.45: (-84, -2, -92), 0.58: (-128, 4, -90), 0.85: (14, 50, 0)},
        feet=steps(SWORD, r={0: O, 0.22: O, 0.31: (0, 1.4, 2.4, 14, 10), 0.38: (-0.6, 0, 3.4, 14, 0), 0.62: (-0.6, 0, 3.4, 14, 0), 0.75: (0, 0.9, 1.4, 0, 0), 0.85: O}, l={0: O})),
    # Up, and down with the whole weight.
    "attack_one_handed_light_3": Take(
        1.0, ("m", "Melee_1H_Attack_Chop"), {0: 0.1, 0.24: 0.35, 0.36: 0.52, 0.42: 0.57, 0.48: 0.61, 0.55: 0.67, 0.75: 0.8, 1.0: 1.0}, base=SWORD, fade=(0.1, 0.7),
        marks=marks(0.4, 0.55, 0.75), far=1.3, hips={0: (0, 0, 0), 0.3: (0, 0.4, -1.8), 0.42: (0, 1.4, 1.6), 0.5: (0, -1.2, 3), 0.7: (0, -1.4, 3), 1.0: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.3: (-14, -20, -4), 0.42: (-6, -6, 0), 0.5: (14, 20, 0), 0.6: (18, 26, 0), 0.75: (14, 20, 0), 1.0: (0, 0, 0)},
        hand={0: (0, 0, 0), 0.32: (4.2, 7.5, -3), 0.42: (4, 7, 3), 0.5: (5.4, 1.5, 4.4), 0.6: (6.4, -1, 3.4), 1.0: (0, 0, 0)},
        grip={0: (14, 50, 0), 0.3: (-16, 146, 0), 0.38: (-10, 112, 0), 0.44: (-2, 52, 0), 0.5: (3, -8, 0), 0.57: (8, -46, 0), 0.75: (10, -48, 0), 1.0: (14, 50, 0)},
        feet=steps(SWORD, l={0: O, 0.22: (0, 0.6, -0.8, 0, -6), 0.36: (0, 2.6, 2.4, 0, -14), 0.46: (0, 0, 4.4, 0, 0), 0.74: (0, 0, 4.4, 0, 0), 0.88: (0, 0.8, 1.6, 0, 0), 1.0: O},
                   r={0: O, 0.4: (0, 0.4, 0, 10, 20), 0.5: (0, 0.5, 1.6, 14, 28), 0.74: (0, 0.5, 1.6, 14, 28), 1.0: O})),
    "attack_one_handed_thrust": Take(
        0.8, ("m", "Melee_1H_Attack_Stab"), {0: 0, 0.2: 0.26, 0.29: 0.35, 0.36: 0.41, 0.42: 0.47, 0.5: 0.5, 0.62: 0.58, 0.8: 0.8}, base=SWORD, fade=(0.08, 0.52),
        marks=marks(0.3, 0.45, 0.58), far=1.35, root=(1, 1, 0.5), hips={0: (0, -0.6, 0), 0.2: (0, -1.4, -0.6), 0.42: (0.3, -1.6, 2.4), 0.55: (0.3, -1.6, 2.4), 0.8: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.2: (-26, 2, 0), 0.4: (16, 8, 0), 0.55: (14, 8, 0), 0.8: (0, 0, 0)}, hand={0: (0, 0, 0), 0.2: (3, 0, 0), 0.4: (5.6, 1.6, 0.5), 0.8: (0, 0, 0)},
        grip={0: (14, 50, 0), 0.2: (4, 4, 40), 0.3: (2, 1, 34), 0.4: (0, 0, 24), 0.55: (0, 2, 24), 0.8: (14, 50, 0)},
        feet=steps(SWORD, l={0: O, 0.2: (0, 1.2, 0.8, 0, -14), 0.36: (0, 0, 4.4, 0, 0), 0.54: (0, 0, 4.4, 0, 0), 0.68: (0, 0.8, 1.8, 0, 0), 0.8: O}, r={0: O, 0.36: (0, 0.4, 0.4, 4, 18), 0.54: (0, 0.4, 0.4, 4, 18), 0.8: O})),
    # The big one: coiled like a spring, then through everything.
    "attack_one_handed_heavy": Take(
        1.35, ("q", "Sword_Attack"), {0: 0.05, 0.2: 0.2, 0.4: 0.3, 0.52: 0.335, 0.6: 0.38, 0.65: 0.42, 0.75: 0.5, 0.95: 0.68, 1.15: 0.86, 1.35: 1.05}, base=SWORD, fade=(0.12, 1.0),
        marks=marks(0.55, 0.75, 1.05, 0.4), far=1.05, hips={0: (0, 0, 0), 0.3: (-0.6, -0.8, -2.2), 0.4: (-0.8, -1.2, -2.6), 0.54: (0, 2.2, 1.4), 0.66: (0.4, 0.2, 5), 0.95: (0.4, 0.2, 5), 1.35: (0, 0, 0)},
        grip={0: (14, 50, 0), 0.25: (-80, 86, 20), 0.4: (-140, 50, 48), 0.52: (-112, 58, 50), 0.6: (-34, 40, 56), 0.655: (6, 0, 64), 0.75: (82, -34, 74), 0.95: (108, -40, 80), 1.35: (14, 50, 0)},
        feet=steps(SWORD, l={0: O, 0.3: (0, 0.8, -1.4, 0, -10), 0.42: (0, 1.4, -1.2, 0, -16), 0.54: (0, 3.4, 3.4, 0, -10), 0.64: (0.2, 0, 6.4, 0, 0), 1.0: (0.2, 0, 6.4, 0, 0), 1.2: (0, 1, 2.6, 0, 0), 1.35: O},
                   r={0: O, 0.4: (-0.4, 0, -1, -6, 0), 0.56: (0, 1.2, 0.6, 10, 34), 0.68: (0, 0.5, 2.4, 20, 30), 1.0: (0, 0.5, 2.4, 20, 30), 1.35: O})),

    # Under the rim of a shield, the whole arm behind it.
    "attack_spear_thrust_1": Take(
        0.8, ("m", "Melee_1H_Attack_Stab"), {0: 0, 0.2: 0.26, 0.29: 0.35, 0.36: 0.41, 0.42: 0.47, 0.5: 0.5, 0.62: 0.58, 0.8: 0.8}, base=SPEAR, fade=(0.08, 0.54),
        marks=marks(0.3, 0.45, 0.58), far=1.35, root=(1, 1, 0.5), hips={0: (0, -0.6, 0), 0.2: (0, -1.4, -0.8), 0.42: (0.3, -1.8, 2.6), 0.55: (0.3, -1.8, 2.6), 0.8: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.2: (-24, 2, 0), 0.4: (16, 8, 0), 0.55: (14, 8, 0), 0.8: (0, 0, 0)}, hand={0: (0, 0, 0), 0.2: (1.6, -3.4, -1), 0.4: (4.6, 0.4, 0.5), 0.8: (0, 0, 0)},
        grip={0: (6, 13, 10), 0.2: (3, 6, 30), 0.3: (2, 3, 28), 0.4: (0, 3, 20), 0.55: (0, 5, 20), 0.8: (6, 13, 10)},
        feet=steps(SPEAR, l={0: O, 0.2: (0, 1.2, 0.8, 0, -14), 0.36: (0, 0, 4.4, 0, 0), 0.54: (0, 0, 4.4, 0, 0), 0.68: (0, 0.8, 1.8, 0, 0), 0.8: O}, r={0: O, 0.36: (0, 0.4, 0.4, 4, 18), 0.54: (0, 0.4, 0.4, 4, 18), 0.8: O})),
    # Over the shoulder and down past the rim, as if it were to be thrown.
    "attack_spear_thrust_2": Take(
        0.85, ("g", "Throw"), {0: 0.05, 0.2: 0.44, 0.3: 0.62, 0.38: 0.735, 0.46: 0.8, 0.6: 0.92, 0.85: 1.25}, base=SPEAR, fade=(0.1, 0.56),
        marks=marks(0.3, 0.45, 0.6), far=1.05, root=(1, 1, 0.6), hips={0: (0, 0, 0), 0.2: (0, -0.4, -1.6), 0.4: (0.2, -0.8, 2.8), 0.56: (0.2, -0.8, 2.8), 0.85: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.2: (-10, -6, 0), 0.4: (12, 10, 0), 0.56: (12, 12, 0), 0.85: (0, 0, 0)}, hand={0: (0, 0, 0), 0.2: (0, 0.6, 0), 0.4: (2.6, 1.2, 2), 0.85: (0, 0, 0)},
        grip={0: (6, 13, 10), 0.18: (2, 8, 150), 0.3: (1, 2, 172), 0.4: (0, -7, 176), 0.56: (0, -10, 172), 0.7: (3, 2, 90), 0.85: (6, 13, 10)},
        feet=steps(SPEAR, l={0: O, 0.2: (0, 1.4, 0.8, 0, -14), 0.35: (0, 0, 4.4, 0, 0), 0.56: (0, 0, 4.4, 0, 0), 0.7: (0, 0.8, 1.8, 0, 0), 0.85: O}, r={0: O, 0.38: (0, 0.5, 0.5, 6, 22), 0.56: (0, 0.5, 0.5, 6, 22), 0.85: O})),
    # Everything into one point.
    "attack_spear_heavy": Take(
        1.35, ("m", "Melee_1H_Attack_Stab"), {0: 0, 0.3: 0.2, 0.45: 0.28, 0.54: 0.36, 0.62: 0.42, 0.7: 0.48, 0.95: 0.54, 1.15: 0.66, 1.35: 0.8}, base=SPEAR, fade=(0.12, 1.0),
        marks=marks(0.55, 0.75, 1.05, 0.4), far=1.7, root=(1, 1, 0.5), hips={0: (0, 0, 0), 0.3: (-0.6, -1.6, -2.4), 0.44: (-0.8, -2.2, -3), 0.58: (0.2, -1.6, 2.6), 0.68: (0.5, -2.6, 6), 0.95: (0.5, -2.6, 6), 1.35: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.42: (-34, 0, 0), 0.6: (16, 8, 0), 0.7: (22, 14, 0), 0.95: (20, 14, 0), 1.35: (0, 0, 0)}, hand={0: (0, 0, 0), 0.42: (1.6, -3.4, -1.6), 0.66: (5.4, 0.6, 1), 0.95: (5.4, 0.4, 1), 1.35: (0, 0, 0)},
        grip={0: (6, 13, 10), 0.3: (6, 8, 34), 0.5: (3, 4, 34), 0.64: (0, 1, 24), 0.95: (0, 3, 24), 1.35: (6, 13, 10)},
        feet=steps(SPEAR, l={0: O, 0.3: (0, 0.8, -1.4, 0, -10), 0.42: (0, 1.4, -1.2, 0, -16), 0.54: (0, 3, 3.4, 0, -10), 0.63: (0.2, 0, 7, 0, 0), 1.0: (0.2, 0, 7, 0, 0), 1.2: (0, 1, 2.6, 0, 0), 1.35: O},
                   r={0: O, 0.4: (-0.4, 0, -1, -6, 0), 0.58: (0, 0.6, 0.4, 8, 30), 0.68: (0, 0.4, 0.8, 14, 34), 1.0: (0, 0.4, 0.8, 14, 34), 1.35: O})),

    "attack_two_handed_light_1": Take(
        1.15, ("q", "Sword_Attack"), {0: 0.08, 0.28: 0.27, 0.4: 0.33, 0.47: 0.37, 0.55: 0.42, 0.65: 0.485, 0.8: 0.62, 1.15: 0.95}, base=GREAT, fade=(0.12, 0.82), haft=(1, -3.4, 0),
        marks=marks(0.45, 0.65, 0.85), far=0.72, hips={0: (0, 0, 0), 0.3: (-0.8, 0, -1.8), 0.55: (0.4, 1.4, 3), 0.8: (0.4, 1.6, 3), 1.15: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.5: (0, -8, 0), 0.65: (-10, -20, 0), 0.85: (-10, -18, 0), 1.15: (0, 0, 0)}, hand={0: (0, 0, 0), 0.3: (3.4, -2, 2), 0.55: (2.6, 2, 0), 0.7: (0, 4, 2), 1.15: (0, 0, 0)},
        grip={0: (-24, 52, 0), 0.3: (-124, 36, 60), 0.4: (-104, 24, 74), 0.47: (-66, 12, 84), 0.55: (4, 0, 88), 0.65: (88, -8, 90), 0.82: (128, -6, 92), 1.15: (-24, 52, 0)},
        feet=steps(GREAT, l={0: O, 0.26: (0, 0.6, -0.8, 0, -8), 0.38: (0, 2, 2, 0, -12), 0.48: (0.2, 0, 4, 0, 0), 0.84: (0.2, 0, 4, 0, 0), 1.0: (0, 0.9, 1.6, 0, 0), 1.15: O},
                   r={0: O, 0.46: O, 0.62: (0, 0.4, 1.6, 20, 24), 0.86: (0, 0.4, 1.6, 20, 24), 1.15: O})),
    "attack_two_handed_light_2": Take(
        1.1, ("m", "Melee_2H_Attack_Slice"), {0: 0.05, 0.28: 0.28, 0.38: 0.335, 0.44: 0.37, 0.5: 0.41, 0.6: 0.5, 0.78: 0.7, 1.1: 1.0}, base=GREAT, fade=(0.1, 0.76), haft=(1, -3.4, 0),
        marks=marks(0.4, 0.6, 0.8), far=0.95, hips={0: (0, 0, 0), 0.28: (0.8, -1.2, 0), 0.5: (-0.6, -1.4, 1), 0.78: (-0.8, -1.4, 0), 1.1: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.28: (26, 6, 6), 0.42: (14, 8, 2), 0.6: (8, 4, -4), 1.1: (0, 0, 0)}, hand={0: (0, 0, 0), 0.5: (2.4, -0.6, 4), 0.62: (0, 0, 4), 1.1: (0, 0, 0)},
        grip={0: (-24, 52, 0), 0.28: (136, 22, -78), 0.4: (92, 10, -88), 0.5: (2, 0, -90), 0.6: (-88, -4, -92), 0.76: (-128, -2, -92), 1.1: (-24, 52, 0)},
        feet=steps(GREAT, r={0: O, 0.28: O, 0.4: (0, 1.8, 3, 16, 10), 0.5: (-0.8, 0, 4.4, 18, 0), 0.8: (-0.8, 0, 4.4, 18, 0), 0.96: (0, 1, 1.8, 0, 0), 1.1: O}, l={0: O})),
    # All the way round.
    "attack_two_handed_light_3": Take(
        1.2, ("m", "Melee_2H_Attack_Spin"), {0: 0.3, 0.16: 0.56, 0.3: 0.76, 0.42: 0.98, 0.5: 1.1, 0.57: 1.17, 0.65: 1.27, 0.85: 1.45, 1.2: 2.1}, base=GREAT, fade=(0.1, 0.86), haft=(1, -3.4, 0),
        marks=marks(0.5, 0.65, 0.9), far=1.0, root=(0.6, 1.6, 0.6), spin=True, hips={0: (0, 0, 0), 0.4: (0, 1.4, 0.6), 0.6: (0, -0.6, 1.6), 0.85: (0, -0.6, 1.4), 1.2: (0, 0, 0)}),
    "attack_two_handed_thrust": Take(
        0.95, ("m", "Melee_2H_Attack_Stab"), {0: 0, 0.24: 0.26, 0.34: 0.36, 0.42: 0.43, 0.5: 0.55, 0.7: 0.7, 0.95: 1.1}, base=GREAT, fade=(0.1, 0.62), haft=(1, -3.4, 0),
        marks=marks(0.35, 0.5, 0.7), far=1.0, hips={0: (0, 0, 0), 0.24: (0, -1.2, 0), 0.46: (0.4, -1.6, 2.6), 0.62: (0.4, -1.6, 2.6), 0.95: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.24: (8, 4, 0), 0.46: (22, 10, 0), 0.62: (22, 10, 0), 0.95: (0, 0, 0)}, hand={0: (0, 0, 0), 0.24: (0, 0, 2), 0.46: (5.6, 0.6, 3), 0.95: (0, 0, 0)},
        grip={0: (-24, 52, 0), 0.24: (4, 3, 60), 0.36: (1, 1, 60), 0.46: (0, 0, 60), 0.62: (0, 1, 60), 0.95: (-24, 52, 0)},
        feet=steps(GREAT, l={0: O, 0.24: (0, 1.4, 0.6, 0, -14), 0.42: (0, 0, 4.6, 0, 0), 0.66: (0, 0, 4.6, 0, 0), 0.82: (0, 0.9, 1.8, 0, 0), 0.95: O}, r={0: O, 0.42: (0, 0.4, 0.6, 6, 20), 0.66: (0, 0.4, 0.6, 6, 20), 0.95: O})),
    # Heaved up over the head and brought down on whatever stands there.
    "attack_two_handed_heavy": Take(
        1.75, ("big", "Melee_2H_Slam"), {0: 0.02, 0.3: 0.3, 0.55: 0.62, 0.7: 0.76, 0.79: 0.83, 0.87: 0.885, 0.96: 0.94, 1.1: 1.0, 1.3: 1.2, 1.5: 2.1, 1.75: 2.6}, base=GREAT, fade=(0.16, 1.3), haft=(1, -3.4, 0),
        marks=marks(0.75, 1.0, 1.35, 0.55), far={0: 1, 0.7: 1.1, 0.86: 0.62, 1.0: 0.4, 1.3: 0.4, 1.6: 0.8}, hips={0: (0, 0, 0), 0.5: (0, -0.6, -3), 0.74: (0, 2.2, 0.6), 0.88: (0, 0.4, 2.4), 1.0: (0, 1.4, 1), 1.3: (0, 1.4, 1), 1.75: (0, 0, 0)},
        chest={0: (0, 0, 0), 0.5: (-22, -10, 0), 0.7: (-24, -12, 0), 0.9: (10, 6, 0), 1.0: (20, 6, 0), 1.3: (20, 6, 0), 1.75: (0, 0, 0)},
        grip={0: (-24, 52, 0), 0.3: (-26, 130, 0), 0.55: (-34, 150, 0), 0.7: (-42, 132, 0), 0.79: (-40, 74, 0), 0.86: (-14, 26, 0), 0.92: (20, -8, 0), 1.0: (44, -34, 0), 1.3: (46, -36, 0), 1.75: (-24, 52, 0)},
        feet=steps(GREAT, l={0: O, 0.4: (0, 0.6, -1.4, 0, -10), 0.6: (0, 1.6, -0.6, 0, -16), 0.74: (0, 3, 3.2, 0, -10), 0.84: (0.2, 0, 5.4, 0, 0), 1.34: (0.2, 0, 5.4, 0, 0), 1.55: (0, 1, 2, 0, 0), 1.75: O},
                   r={0: O, 0.5: (-0.4, 0, -1, 0, 0), 0.76: (0, 0.8, 0.4, 8, 30), 0.9: (0, 0.5, 2, 14, 32), 1.34: (0, 0.5, 2, 14, 32), 1.75: O})),

    "attack_unarmed_light_1": Take(0.55, ("q", "Punch_Cross"), {0: 0.08, 0.13: 0.16, 0.2: 0.205, 0.25: 0.25, 0.31: 0.33, 0.55: 0.75}, base=FISTS, fade=(0.06, 0.32), marks=marks(0.2, 0.3, 0.38), far=1.2,
                                   hips={0: (0, 0, 0), 0.12: (0, -0.6, -0.8), 0.25: (0, -0.6, 2.6), 0.33: (0, -0.6, 2.6), 0.55: (0, 0, 0)},
                                   feet=steps(FISTS, l={0: O, 0.12: (0, 0.9, 1, 0, -8), 0.22: (0, 0, 2.6, 0, 0), 0.36: (0, 0, 2.6, 0, 0), 0.55: O}, r={0: O, 0.25: (0, 0.5, 0.6, 20, 26), 0.36: (0, 0.5, 0.6, 20, 26), 0.55: O})),
    "attack_unarmed_light_2": Take(0.55, ("q", "Punch_Jab"), {0: 0.04, 0.13: 0.1, 0.2: 0.15, 0.25: 0.195, 0.31: 0.24, 0.55: 0.6}, base=FISTS, fade=(0.06, 0.32), marks=marks(0.2, 0.3, 0.38), far=1.15,
                                   chest={0: (0, 0, 0), 0.13: (16, 0, 0), 0.25: (0, 4, 0), 0.55: (0, 0, 0)}, hips={0: (0, 0, 0), 0.12: (0, -0.4, -0.4), 0.25: (0, -0.6, 2.2), 0.33: (0, -0.6, 2.2), 0.55: (0, 0, 0)},
                                   feet=steps(FISTS, l={0: O, 0.12: (0, 0.9, 0.8, 0, -8), 0.22: (0, 0, 2.2, 0, 0), 0.36: (0, 0, 2.2, 0, 0), 0.55: O}, r={0: O})),
    "attack_unarmed_heavy": Take(0.95, ("m", "Melee_Unarmed_Attack_Punch_A"), {0: 0.1, 0.3: 0.36, 0.45: 0.45, 0.54: 0.53, 0.62: 0.6, 0.75: 0.75, 0.95: 1.0}, base=FISTS, fade=(0.08, 0.68), marks=marks(0.45, 0.6, 0.75, 0.3), far=1.1, root=(1, 1, 0.3),
                                 chest={0: (0, 0, 0), 0.3: (-34, 6, 0), 0.54: (26, 6, 0), 0.68: (24, 6, 0), 0.95: (0, 0, 0)}, hips={0: (0, 0, 0), 0.3: (0, -1.6, -1.6), 0.54: (0.2, -0.8, 2.6), 0.7: (0.2, -0.8, 2.6), 0.95: (0, 0, 0)},
                                 feet=steps(FISTS, l={0: O, 0.32: (0, 1.2, 0.6, 0, -12), 0.46: (0, 0, 3.6, 0, 0), 0.7: (0, 0, 3.6, 0, 0), 0.95: O}, r={0: O, 0.5: (0, 0.5, 0.8, 20, 28), 0.7: (0, 0.5, 0.8, 20, 28), 0.95: O})),

    # Out of the way.
    "dodge_f": Take(0.45, ("q", "Roll"), {0: 0.08, 0.1: 0.24, 0.2: 0.48, 0.3: 0.7, 0.38: 0.86, 0.45: 0.98}, base=SWORD, fade=(0.07, 0.36), root=(0, 1, 0), look=0),
    "dodge_b": Take(0.45, ("s", "Dodge_Backward"), {0: 0, 0.1: 0.12, 0.28: 0.3, 0.45: 0.4}, base=SWORD, fade=(0.06, 0.3), root=(0, 1, 0), far=1.4, hips={0: (0, 0, 0), 0.12: (0, -1.4, 0), 0.3: (0, -2, 0), 0.45: (0, 0, 0)}),
    "dodge_l": Take(0.45, ("s", "Dodge_Left"), {0: 0, 0.1: 0.12, 0.28: 0.3, 0.45: 0.4}, base=SWORD, fade=(0.06, 0.3), root=(0, 1, 0), far=1.4, hips={0: (0, 0, 0), 0.12: (0, -1.4, 0), 0.3: (0, -2, 0), 0.45: (0, 0, 0)}),
    "dodge_r": Take(0.45, ("s", "Dodge_Right"), {0: 0, 0.1: 0.12, 0.28: 0.3, 0.45: 0.4}, base=SWORD, fade=(0.06, 0.3), root=(0, 1, 0), far=1.4, hips={0: (0, 0, 0), 0.12: (0, -1.4, 0), 0.3: (0, -2, 0), 0.45: (0, 0, 0)}),

    # Hurt.
    "stagger": Take(0.8, ("g", "Hit_B"), {0: 0.02, 0.1: 0.12, 0.22: 0.2, 0.5: 0.5, 0.8: 0.8}, base=SWORD, fade=(0.05, 0.45), far=1.5, look=0.15, tilt=20,
                    hips={0: (0, 0, 0), 0.12: (0, -1.2, -2.6), 0.4: (0, -1.8, -2.2), 0.8: (0, 0, 0)},
                    feet=steps(SWORD, r={0: O, 0.08: (0, 1.4, -1.4, 0, 0), 0.16: (-0.4, 0, -3, 0, 0), 0.5: (-0.4, 0, -3, 0, 0), 0.68: (0, 0.8, -1, 0, 0), 0.8: O}, l={0: O, 0.14: (0, 0.4, -0.6, 0, -16), 0.34: (0, 0, -1, 0, 0), 0.8: O})),
    "reel": Take(1.6, ("g", "Hit_B"), {0: 0.02, 0.14: 0.14, 0.3: 0.22, 0.5: 0.4, 1.1: 0.62, 1.6: 0.86}, base=SWORD, fade=(0.05, 1.15), far=1.9, look=0.1, tilt=40,
                 hips={0: (0, 0, 0), 0.14: (0, -0.8, -3.4), 0.42: (0, -3, -3.6), 1.1: (0, -3.4, -3.2), 1.6: (0, 0, 0)}, chest={0: (0, 0, 0), 0.14: (-10, -12, 4), 0.42: (-6, 14, 2), 1.1: (-4, 18, 0), 1.6: (0, 0, 0)},
                 hand={0: (0, 0, 0), 0.14: (-2, 5, 0), 0.45: (0, -2, 1), 1.6: (0, 0, 0)}, hand_l={0: (0, 0, 0), 0.14: (2, 5, 0), 0.45: (0, -2, 1), 1.6: (0, 0, 0)},
                 feet=steps(SWORD, r={0: O, 0.1: (0, 2, -2, 0, 0), 0.2: (-0.6, 0, -4, 0, 0), 1.2: (-0.6, 0, -4, 0, 0), 1.42: (0, 1, -1.6, 0, 0), 1.6: O}, l={0: O, 0.16: (0.2, 1, -1, 4, -22), 0.36: (0.4, 0, -2, 6, 0), 1.2: (0.4, 0, -2, 6, 0), 1.6: O})),
    # Down.
    "death_1": Take(1.35, ("q", "Death01"), {0: 0.05, 0.2: 0.35, 0.45: 0.72, 0.65: 0.93, 0.85: 1.12, 1.05: 1.31, 1.35: 1.7}, base=SWORD, fade=(0.1, 9), look=0),
    "death_2": Take(1.1, ("g", "Death_A"), {0: 0.02, 0.12: 0.12, 0.5: 0.42, 0.66: 0.52, 0.85: 0.68, 1.1: 0.8}, base=SWORD, fade=(0.08, 9), look=0, root=(1, 0.7, 0.6)),
    "death_3": Take(1.5, ("g", "Death_B"), {0: 0.05, 0.2: 0.3, 0.55: 1.1, 0.8: 1.44, 1.05: 1.68, 1.5: 2.4}, base=SWORD, fade=(0.1, 9), look=0),

    # The left hand does what words cannot.
    "cast_bolt": Take(0.75, ("q", "Punch_Jab"), {0: 0.02, 0.2: 0.1, 0.3: 0.155, 0.36: 0.205, 0.5: 0.26, 0.75: 0.6}, base=CASTER, fade=(0.08, 0.5), marks={"release": 0.35}, far=1.2,
                      chest={0: (0, 0, 0), 0.2: (34, -4, 0), 0.36: (-4, 6, 0), 0.5: (-6, 4, 0), 0.75: (0, 0, 0)}, hand={0: (0, 0, 0), 0.2: (0, -4, 1), 0.4: (-2, -5, -3), 0.75: (0, 0, 0)},
                      hand_l={0: (0, 0, 0), 0.2: (3.4, -3, -5), 0.36: (0, 0, 1), 0.75: (0, 0, 0)},
                      grip={0: (14, 50, 0), 0.36: (0, 24, 0), 0.75: (14, 50, 0)}, grip_l={0: (-10, 60, -90), 0.2: (10, 60, -90), 0.35: (0, 84, -90), 0.5: (0, 90, -90), 0.75: (-10, 60, -90)},
                      hips={0: (0, 0, 0), 0.2: (0, -0.8, -1.8), 0.36: (0, -0.6, 2.6), 0.52: (0, -0.6, 2.2), 0.75: (0, 0, 0)},
                      feet=steps(CASTER, l={0: O, 0.2: (0, 1.2, 0, 0, -12), 0.34: (0, 0, 3, 0, 0), 0.54: (0, 0, 3, 0, 0), 0.75: O}, r={0: O, 0.36: (0, 0.4, 0.4, 10, 20), 0.75: O})),
    "cast_lance": Take(1.05, ("g", "Throw"), {0: 0.05, 0.3: 0.45, 0.44: 0.62, 0.55: 0.735, 0.7: 0.86, 1.05: 1.25}, base=CASTER, fade=(0.1, 0.76), marks={"release": 0.55}, mirror=True, far=1.3,
                       hand={0: (0, 0, 0), 0.5: (0, -2, 0), 1.05: (0, 0, 0)}, grip={0: (14, 50, 0), 0.4: (30, 50, 30), 0.6: (-10, 10, 0), 1.05: (14, 50, 0)},
                       hips={0: (0, 0, 0), 0.4: (0, -0.8, -2.6), 0.56: (0, -0.8, 3.4), 0.76: (0, -1, 3.4), 1.05: (0, 0, 0)}, chest={0: (0, 0, 0), 0.4: (14, -12, 0), 0.56: (-10, 12, 0), 0.76: (-12, 18, 0), 1.05: (0, 0, 0)},
                       feet=steps(CASTER, l={0: O, 0.3: (0, 1.6, -0.6, 0, -14), 0.44: (0, 2, 1.4, 0, -14), 0.54: (0, 0, 4.2, 0, 0), 0.78: (0, 0, 4.2, 0, 0), 1.05: O}, r={0: O, 0.54: (0, 0.6, 0.6, 10, 28), 0.78: (0, 0.6, 0.6, 10, 28), 1.05: O})),
    "cast_wave": Take(1.5, ("big", "Melee_Unarmed_Smash"), {0: 0.05, 0.4: 0.42, 0.7: 0.76, 0.79: 0.84, 0.86: 0.9, 1.0: 0.98, 1.15: 1.1, 1.5: 2.9}, base=CASTER, fade=(0.14, 1.1), marks={"release": 0.85},
                      far={0: 1, 0.7: 1.1, 0.86: 0.55, 1.1: 0.45, 1.5: 0.8}, grip={0: (14, 50, 0), 0.4: (-20, 110, 0), 0.7: (-10, 130, 0), 0.86: (-10, 10, 0), 1.1: (-10, -20, 0), 1.5: (14, 50, 0)},
                      hips={0: (0, 0, 0), 0.7: (0, 1, -2), 0.86: (0, 0, 2), 1.1: (0, 1, 1), 1.5: (0, 0, 0)}, feet=steps(CASTER, l={0: O, 0.6: (0, 1.6, 0, 0, -14), 0.84: (0, 0, 3.4, 0, 0), 1.12: (0, 0, 3.4, 0, 0), 1.5: O}, r={0: O})),
}
