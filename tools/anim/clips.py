"""Animations written as poses: where the fists are and where the blade points. Those made from recorded motion are in takes.py;
where both have a clip of the same name, everybody is seen moving as in takes.py, and first_person.py derives from the one here.

Channels (degrees and pixels in body space, see rig.py):
  hips        offset of the pelvis                      hips_turn, torso, chest   yaw, pitch, roll, each on top of the last
  look        where the head faces, in the world        elbow_r, elbow_l          the way the elbows point
  hand_r/_l   where the fists are                       grip_r/_l                 blade yaw, blade pitch, knuckles (rig.grip)
  on_haft     how firmly the left hand holds the right hand's weapon (0 to 1), how far along it, and turned by how much
  foot_r/_l   ankle x y z, yaw, pitch

A key names only what changes; everything else stays as in the key before.
"""
import math

STAND = dict(hips=(0, 0, 0), hips_turn=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0),
             hand_r=(-7, 13.2, 1.2), grip_r=(-4, -36, 0), elbow_r=(-0.5, -0.2, -1),
             hand_l=(7.4, 13.4, 1.4), grip_l=(0, 34, 90), elbow_l=(0.5, -0.2, -1), on_haft=(0, -3, 0),
             foot_r=(-2.2, 1.5, 0, -8, 0), foot_l=(2.2, 1.5, 0, 8, 0))

# Weight low and on both feet, the blade between oneself and the other's eyes.
SWORD = dict(STAND, hips=(0, -1.7, 0), hips_turn=(-30, 2, 0), torso=(4, 5, 0), chest=(4, 5, 0), look=(0, 3, 0),
             hand_r=(-6.6, 15.4, 5.4), grip_r=(12, 46, 8), elbow_r=(-1, -0.7, -0.5),
             hand_l=(4.4, 16.6, 6.8), grip_l=(-34, 58, -24), elbow_l=(1, -0.8, -0.2),
             foot_r=(-3.6, 1.5, -3.8, -58, 0), foot_l=(2.4, 1.5, 3.6, 4, 0))

GREAT = dict(STAND, hips=(0, -1.9, 0), hips_turn=(-28, 2, 0), torso=(4, 6, 0), chest=(2, 6, 0), look=(0, 3, 0),
             hand_r=(-3.6, 16.6, 7), grip_r=(-14, 56, 0), elbow_r=(-1, -0.6, -0.4), on_haft=(1, -3.4, 0),
             elbow_l=(1, -0.8, -0.2), foot_r=(-4.2, 1.5, -4.2, -54, 0), foot_l=(2.8, 1.5, 3.8, 6, 0))

FISTS = dict(STAND, hips=(0, -1.5, 0), hips_turn=(-26, 3, 0), torso=(4, 6, 0), chest=(2, 8, 0), look=(0, 5, 0),
             hand_r=(-3.4, 20.2, 5.4), grip_r=(24, 78, 10), elbow_r=(-0.7, -1, -0.1),
             hand_l=(2.8, 20.6, 8), grip_l=(-18, 80, -10), elbow_l=(0.7, -1, 0),
             foot_r=(-3.2, 1.5, -3.4, -50, 0), foot_l=(2.4, 1.5, 3.4, 4, 0))

# Long weapons ride on the shoulder.
SHOULDERED = dict(STAND, hand_r=(-6.8, 18, 6.2), grip_r=(-6, 122, 0), elbow_r=(-0.8, -1, -0.2))

# A spear is levelled from the hip, the shield before the heart; at rest it stands beside its owner.
SPEAR = dict(SWORD, hand_r=(-7.0, 14.6, 2.6), grip_r=(6, 13, 10), elbow_r=(-0.9, 0.1, -1))
# A standard is held upright in the left fist, its foot off the ground.
BEARING = dict(STAND, hand_l=(8.6, 18.2, 5.6), grip_l=(6, 84, 0), elbow_l=(0.9, -0.8, -0.3))
UPRIGHT = dict(STAND, hand_r=(-7.6, 17.2, 4.6), grip_r=(-4, 84, 0), elbow_r=(-0.9, -0.8, -0.3))

# In the saddle: thighs around the barrel, heels down, the reins in the left hand.
RIDING = dict(STAND, hips=(0, -0.2, 0), hips_turn=(0, 1, 0), torso=(0, 2, 0), chest=(0, 1, 0),
              hand_r=(-6.4, 13.4, 5.2), grip_r=(14, 8, 0), elbow_r=(-1, -0.2, -0.7), hand_l=(1.8, 14.6, 6.8), grip_l=(-24, 8, 40), elbow_l=(1, -0.3, -0.6),
              foot_r=(-7.0, 3.5, 2.6, -14, -12), foot_l=(7.0, 3.5, 2.6, 14, -12))
RIDING_SWORD = dict(RIDING, hips_turn=(-10, 1, 0), chest=(-6, 2, 0), hand_r=(-8.2, 17, 4.6), grip_r=(-2, 62, 8), elbow_r=(-1, -0.6, -0.4))
RIDING_BOW = dict(RIDING, hips_turn=(-16, 0, 0), chest=(-10, 1, 0), hand_l=(6.4, 16.4, 5.4), grip_l=(-14, 60, 0), elbow_l=(1, -0.6, -0.5), hand_r=(-5.6, 15.4, 4), grip_r=(30, 10, 0))
# The lance stands on the stirrup until the horse runs; then it lies under the arm.
RIDING_LANCE = dict(RIDING, hand_r=(-8.4, 16.4, 3.4), grip_r=(-2, 74, 0), elbow_r=(-1, -0.6, -0.5))
COUCHED = dict(RIDING, hips=(0, -0.2, 0.6), hips_turn=(-6, 8, 0), torso=(0, 6, 0), chest=(-6, 6, 0), hand_r=(-6.8, 16.6, 4.6), grip_r=(7, 1, 12), elbow_r=(-1, -0.1, -0.7),
               hand_l=(2.4, 16.8, 7.4))

BOW = dict(STAND, hips=(0, -0.5, 0), hips_turn=(-26, 0, 0), torso=(0, 2, 0), chest=(-8, 2, 0), look=(0, 0, 0),
           hand_l=(6.4, 15, 5), grip_l=(-20, 48, 0), elbow_l=(1, -0.6, -0.5),
           hand_r=(-6, 15, 3), grip_r=(30, 10, 0), elbow_r=(-1, -0.5, -0.7),
           foot_r=(-3, 1.5, -2.6, -55, 0), foot_l=(2.4, 1.5, 2.6, -5, 0))


def breathe(base, seconds=2.4, rise=0.35):
    h = base["hips"]
    r, l = base["hand_r"], base["hand_l"]
    c = base["chest"]
    return dict(loop=True, length=seconds, base=base, keys=[
        (0, {}),
        (seconds / 2, dict(hips=(h[0], h[1] - rise, h[2]), chest=(c[0], c[1] + 1.5, c[2]),
                           hand_r=(r[0], r[1] - rise * 1.4, r[2] + 0.1), hand_l=(l[0], l[1] - rise * 1.2, l[2] + 0.1))),
        (seconds, dict(hips=h, chest=c, hand_r=r, hand_l=l)),
    ])


def attack(base, length, start, end, combo, keys, charge=None):
    marks = {"active_start": start, "active_end": end, "combo": combo}
    if charge is not None:
        marks["charge"] = charge
    back = {k: v for k, v in base.items()}
    return dict(loop=False, length=length, base=base, keys=[(0, {})] + keys + [(length, back)], marks=marks)


def sidestep(base, seconds, stride, lift, bob):
    """Steps to the left: each foot is planted for half of the cycle and swings over for the other half."""
    keys = []
    n = 16
    for i in range(n + 1):
        p = i / n
        k = {"hips": (0, -0.6 - bob * (0.5 + 0.5 * math.cos(4 * math.pi * p)), 0)}
        for s, phase in (("r", 0.0), ("l", 0.5)):
            q = (p + phase) % 1
            if q < 0.5:
                along, up = 0.5 - 2 * q, 0
            else:
                u = (q - 0.5) * 2
                along, up = -0.5 + (3 * u * u - 2 * u ** 3), math.sin(math.pi * u) * lift
            k["foot_" + s] = ((-2.1 if s == "r" else 2.1) + along * stride, 1.5 + up, 0, 8 if s == "l" else -8, 0)
        keys.append((p * seconds, k))
    return dict(loop=True, length=seconds, base=base, keys=keys)


def cast(base, length, release, keys):
    return dict(loop=False, length=length, base=base, keys=[(0, {})] + keys + [(length, dict(base))], marks={"release": release})


def loop(base, length, keys, marks=None):
    """A piece of work, over and over. It ends as it began."""
    return dict(loop=True, length=length, base=base, keys=[(0, {})] + keys + [(length, dict(base))], marks=marks or {})


R90, L90 = 90, -90

# The weapon hangs in the right hand while the left hand shapes the spell.
CASTER = dict(SWORD, hand_l=(5.5, 17.5, 6), grip_l=(-10, 60, -90))

# A seat is half a block high; the thighs lie on it.
SEATED = dict(STAND, hips=(0, -3.4, -1), hips_turn=(0, -4, 0), torso=(0, 4, 0), chest=(0, 4, 0), look=(0, 4, 0),
              hand_r=(-3.4, 11.4, 6), grip_r=(12, -4, 0), elbow_r=(-1, -0.3, -0.6), hand_l=(3.4, 11.4, 6), grip_l=(-12, -4, 0), elbow_l=(1, -0.3, -0.6),
              foot_r=(-2.6, 1.5, 6.2, -10, 0), foot_l=(2.6, 1.5, 6.6, 10, 0))

LYING = dict(STAND, hips=(0, -9.6, 0), hips_turn=(0, -90, 0), look=(8, -88, 0),
             hand_r=(-3.6, 5.6, -3), grip_r=(60, 0, 0), elbow_r=(-1, -0.2, 0), hand_l=(3.2, 5.8, -4.4), grip_l=(-60, 0, 0), elbow_l=(1, -0.2, 0),
             foot_r=(-2.2, 2.2, 10.2, -10, -70), foot_l=(2.2, 2.2, 10.2, 10, -70))

KNEELING = dict(STAND, hips=(0, -5.4, 0), hips_turn=(0, 0, 0), torso=(0, 6, 0), chest=(0, 8, 0), look=(0, 26, 0),
                hand_r=(-0.9, 14.6, 6.6), grip_r=(10, 66, 90), elbow_r=(-1, -0.6, 0), hand_l=(0.9, 14.6, 6.6), grip_l=(-10, 66, -90), elbow_l=(1, -0.6, 0),
                foot_r=(-2.4, 1.6, -4.6, 0, 62), foot_l=(2.4, 1.5, 3.6, 4, 0))

CLIPS = {
    # ---- standing and moving
    "strafe": sidestep(STAND, 0.8, 6, 1.3, 0.4),

    # ---- one hand
    "block_one_handed": dict(loop=False, length=0.12, base=SWORD, keys=[
        (0, {}),
        (0.12, dict(hips=(0, -1.4, -0.4), hips_turn=(-16, 2, 0), chest=(0, 5, 0), hand_r=(-6.5, 20.5, 8), grip_r=(72, 30, 0), elbow_r=(-1, -0.6, 0.1), hand_l=(6, 17, 5.5))),
    ]),
    # The shaft across the body, point up, one hand on it and the other behind it.
    "block_spear": dict(loop=False, length=0.12, base=SPEAR, keys=[
        (0, {}),
        (0.12, dict(hips=(0, -1.4, -0.4), hips_turn=(-16, 2, 0), chest=(0, 5, 0), hand_r=(-6, 18.2, 7.4), grip_r=(58, 46, 0), elbow_r=(-1, -0.6, 0.1), hand_l=(4.6, 21.6, 7.4), grip_l=(-50, 40, 0))),
    ]),
    "block_shield": dict(loop=False, length=0.12, base=SWORD, keys=[
        (0, {}),
        (0.12, dict(hips=(0, -1.6, -0.2), hips_turn=(-26, 4, 0), chest=(-6, 8, 0), look=(0, 4, 0), hand_l=(1.8, 20.5, 9.2), grip_l=(2, 86, 0), elbow_l=(1, -0.8, 0.1),
                    hand_r=(-9, 17, 0.5), grip_r=(12, 40, 0))),
    ]),

    # ---- two hands
    "block_two_handed": dict(loop=False, length=0.14, base=GREAT, keys=[
        (0, {}),
        (0.14, dict(hips=(0, -1.8, -0.4), hips_turn=(-10, 2, 0), chest=(0, 6, 0), hand_r=(-4.6, 21, 7.6), grip_r=(-86, 28, 0), on_haft=(1, -3.2, 0), elbow_r=(-1, -0.6, 0))),
    ]),

    # ---- bare hands
    "attack_unarmed_light_1": attack(FISTS, 0.55, 0.2, 0.3, 0.38, [
        (0.12, dict(hips_turn=(-32, 0, 0), chest=(-16, 4, 0), hand_r=(-6, 19.5, 1.5))),
        (0.25, dict(hips=(0, -1.1, 1.6), hips_turn=(4, 2, 0), chest=(26, 6, 0), hand_r=(-1, 21.5, 13), grip_r=(60, 20, 80), elbow_r=(-1, -0.4, 0))),
        (0.31, dict(hand_r=(-1, 21.4, 13))),
    ]),
    "attack_unarmed_light_2": attack(FISTS, 0.55, 0.2, 0.3, 0.38, [
        (0.12, dict(hips_turn=(-6, 0, 0), chest=(12, 4, 0), hand_l=(6, 19.5, 3), hand_r=(-3.4, 20, 6))),
        (0.25, dict(hips=(0, -1.1, 1.2), hips_turn=(-30, 2, 0), chest=(-26, 6, 0), hand_l=(1, 21.5, 13), grip_l=(-60, 20, -80), hand_r=(-3, 20.4, 7.5))),
        (0.31, dict(hand_l=(1, 21.4, 13))),
    ]),
    "attack_unarmed_heavy": attack(FISTS, 0.95, 0.45, 0.6, 0.75, [
        (0.3, dict(hips=(-0.6, -2.2, -1.2), hips_turn=(-44, 0, 0), chest=(-34, 8, -6), hand_r=(-9.5, 15.5, -2), grip_r=(10, 10, 40), elbow_r=(-0.6, 0.2, -1))),
        (0.45, dict(hips=(0, -1.6, 1), hips_turn=(-10, 0, 0), chest=(-4, 4, 0), hand_r=(-8.5, 19, 5))),
        (0.54, dict(hips=(0.4, -0.8, 2.4), hips_turn=(18, 0, 0), chest=(36, 0, 4), hand_r=(0, 23, 11.5), grip_r=(80, 30, 80))),
        (0.62, dict(hand_r=(2.4, 23.6, 10))),
    ], charge=0.3),
    "block_unarmed": dict(loop=False, length=0.12, base=FISTS, keys=[
        (0, {}),
        (0.12, dict(hips=(0, -1.6, -0.6), chest=(0, 12, 0), hand_r=(-2.4, 23, 6), hand_l=(2.4, 23.4, 7))),
    ]),

    # ---- bow
    # The string lies on the fingers from NOCK on (see Bowstring.java), so the fists have to be where string and arrow are: behind
    # each other in the line of the shot, the arrow over the left fist, and at the end as far apart as the bow bends.
    "draw_bow": dict(loop=False, length=1.1, base=BOW, keys=[
        (0, {}),
        (0.12, dict(hips_turn=(-32, 0, 0), chest=(-8, 0, 0), hand_l=(1.6, 17.8, 8.6), grip_l=(-10, 74, 0), elbow_l=(1, -0.3, 0), hand_r=(-4.2, 17.6, 6), grip_r=(24, 8, 20))),
        (0.25, dict(hips_turn=(-36, 0, 0), chest=(-10, 0, 0), hand_l=(-1.4, 19, 9.6), grip_l=(0, 89, 0), hand_r=(-2.3, 20.8, 7.6), grip_r=(12, 0, 30), elbow_r=(-1, 0.2, -0.4))),
        (0.8, dict(hips_turn=(-50, 0, 0), chest=(-30, 0, 0), hand_l=(-2, 20.5, 14.3), hand_r=(-2.9, 22.3, 4.5), grip_r=(12, 0, 30), elbow_r=(-1, 0.4, -0.8), look=(0, 0, -4))),
        (1.1, dict(hips_turn=(-51, 0, 0), chest=(-31, 0, 0), hand_l=(-2.1, 20.6, 14.5), hand_r=(-3, 22.4, 3.6))),
    ]),
    "loose_bow": dict(loop=False, length=0.45, base=BOW, keys=[
        (0, dict(hips_turn=(-51, 0, 0), chest=(-31, 0, 0), hand_l=(-2.1, 20.6, 14.5), grip_l=(0, 89, 0), elbow_l=(1, -0.3, 0), hand_r=(-3, 22.4, 3.6), grip_r=(12, 0, 30), elbow_r=(-1, 0.4, -0.8))),
        (0.07, dict(hand_r=(-5.4, 22.6, 0.6), hand_l=(-1.8, 20.4, 14.6), grip_l=(0, 80, 0))),
        (0.2, dict(hand_r=(-6.4, 21.6, -0.6), hand_l=(-1.2, 20, 14), grip_l=(-2, 74, 0))),
        (0.45, dict(BOW)),
    ]),

    # ---- getting out of the way, and failing to
    "dodge_f": dict(loop=False, length=0.45, base=SWORD, keys=[
        (0, {}),
        (0.1, dict(hips=(0, -3, 1.6), hips_turn=(-14, 20, 0), chest=(-6, 16, 0), look=(0, 8, 0), hand_r=(-8, 13.5, 2.5), hand_l=(5, 15, 7), foot_l=(2.6, 2.6, 6, 4, -10), foot_r=(-3, 1.5, -4.6, -20, 24))),
        (0.28, dict(hips=(0, -2.6, 1.2), foot_l=(2.6, 1.5, 2, 4, 0), foot_r=(-3, 2.6, 1, -20, 10))),
        (0.45, dict(SWORD)),
    ]),
    "dodge_b": dict(loop=False, length=0.45, base=SWORD, keys=[
        (0, {}),
        (0.1, dict(hips=(0, -2.6, -1.8), hips_turn=(-18, -8, 0), chest=(-6, 16, 0), look=(0, 4, 0), hand_r=(-7.5, 16, 5), hand_l=(4, 18.5, 7.5), foot_l=(2.6, 2.4, 4.4, 4, -16), foot_r=(-3.2, 2, -5, -30, 10))),
        (0.28, dict(hips=(0, -2.9, -1.2), foot_l=(2.6, 1.5, 1.8, 4, -4), foot_r=(-3.4, 1.5, -4, -40, 0))),
        (0.45, dict(SWORD)),
    ]),
    "dodge_l": dict(loop=False, length=0.45, base=SWORD, keys=[
        (0, {}),
        (0.1, dict(hips=(1.8, -3, 0), hips_turn=(-16, 4, -15), chest=(-4, 10, -8), look=(0, 4, -4), hand_l=(6.5, 16, 6), hand_r=(-6.5, 15.5, 4.5), foot_l=(6.4, 2.2, 1.8, 14, 0), foot_r=(-3.4, 1.5, -2, -30, 16))),
        (0.28, dict(hips=(1, -2.8, 0), foot_l=(3.4, 1.5, 2.6, 8, 0), foot_r=(-1, 2.4, -2, -30, 6))),
        (0.45, dict(SWORD)),
    ]),
    "dodge_r": dict(loop=False, length=0.45, base=SWORD, keys=[
        (0, {}),
        (0.1, dict(hips=(-1.8, -3, 0), hips_turn=(-28, 4, 15), chest=(-8, 10, 8), look=(0, 4, 4), hand_l=(4, 17, 6.5), hand_r=(-9, 15, 3.5), foot_r=(-6.8, 2.2, -1.2, -44, 0), foot_l=(2.6, 1.5, 2, 4, 14))),
        (0.28, dict(hips=(-1, -2.8, 0), foot_r=(-4, 1.5, -2.8, -42, 0), foot_l=(0.8, 2.4, 2.4, 4, 6))),
        (0.45, dict(SWORD)),
    ]),
    "stagger": dict(loop=False, length=0.8, base=SWORD, keys=[
        (0, {}),
        (0.12, dict(hips=(-0.6, -1.2, -2.4), hips_turn=(-34, -10, 4), chest=(-18, -14, 6), look=(-14, -12, 6), hand_r=(-10.5, 17, -1), grip_r=(-50, 20, 0), hand_l=(9.5, 17, 2), grip_l=(60, 60, 0),
                    foot_r=(-3.8, 1.5, -5.6, -50, 0), foot_l=(2.8, 1.5, 1.6, 6, -10))),
        (0.4, dict(hips=(-0.4, -2.2, -2), hips_turn=(-30, 6, 2), chest=(-10, 14, 2), look=(-4, 12, 0), hand_r=(-9, 14, 2.5), grip_r=(-10, 0, 0), hand_l=(7.5, 15, 5), grip_l=(30, 70, 0), foot_l=(2.8, 1.5, 1.6, 6, 0))),
        (0.8, dict(SWORD)),
    ]),
    "reel": dict(loop=False, length=1.6, base=SWORD, keys=[
        (0, {}),
        (0.13, dict(hips=(-0.4, -0.8, -3), hips_turn=(-20, -16, 4), chest=(-8, -20, 4), look=(-8, -18, 4), hand_r=(-12.5, 25, -1), grip_r=(-70, 70, 0), elbow_r=(-1, -0.6, 0), hand_l=(12.5, 23, 0), grip_l=(80, 60, 0),
                    foot_r=(-4, 1.5, -6.2, -48, 0), foot_l=(3, 2.2, 1.4, 8, -18))),
        (0.4, dict(hips=(0, -2.8, -3), hips_turn=(-26, 8, 0), chest=(-4, 18, 0), look=(0, 22, 0), hand_r=(-10.5, 13.5, 1.5), grip_r=(-20, -30, 0), hand_l=(9.5, 13.5, 3), grip_l=(50, 60, 0), foot_l=(3, 1.5, 0.8, 8, 0))),
        (1.15, dict(hips=(0, -3.1, -2.8), chest=(-4, 22, 0), look=(0, 14, 0), hand_r=(-10, 12.8, 2.2), hand_l=(9, 13, 3.6))),
        (1.6, dict(SWORD)),
    ]),
    "death_1": dict(loop=False, length=1.15, base=SWORD, keys=[
        (0, {}),
        (0.18, dict(hips=(0, -2, -2), hips_turn=(-24, -14, 0), chest=(-10, -18, 0), look=(-10, -20, 6), hand_r=(-11, 19, 0), grip_r=(-60, 30, 0), hand_l=(10, 18, 1), grip_l=(60, 60, 0))),
        (0.5, dict(hips=(0, -7, -4), hips_turn=(-22, -42, 0), chest=(-6, -6, 0), look=(-10, -50, 8), hand_r=(-11, 13, -6), grip_r=(-60, 0, 0), hand_l=(10.5, 12, -6), foot_r=(-3, 1.5, 3, -30, -20), foot_l=(3, 1.5, 4.5, 14, -20))),
        (0.8, dict(hips=(0, -9.9, -5), hips_turn=(-20, -86, 0), chest=(0, -2, 0), look=(-16, -86, 8), hand_r=(-10.5, 1.4, -12.5), grip_r=(-60, 0, 90), hand_l=(10.5, 1.4, -11), grip_l=(60, 0, 0), foot_r=(-3.4, 2, 5, -40, -70), foot_l=(3.6, 2, 5.4, 30, -70))),
        (0.9, dict(hips=(0, -9.6, -5))),
        (1.0, dict(hips=(0, -10, -5))),
        (1.15, {}),
    ]),

    # ---- spells
    "cast_bolt": cast(CASTER, 0.75, 0.35, [
        (0.2, dict(hips=(0.8, -1.8, -1.2), hips_turn=(26, 0, 0), chest=(24, 2, 0), hand_l=(8.6, 21, -1.5), grip_l=(-20, 40, -90), elbow_l=(1, -0.2, -0.8),
                   hand_r=(-6.5, 16.5, 5.5), foot_l=(2.6, 2.2, 2.4, 6, -8))),
        (0.35, dict(hips=(0, -1.7, 2.2), hips_turn=(-26, 4, 0), chest=(-30, 6, 0), hand_l=(1.4, 22.4, 14.5), grip_l=(0, 70, -90), elbow_l=(1, -0.5, 0),
                    hand_r=(-8.5, 15, -0.5), foot_l=(2.8, 1.5, 5.2, 4, 0))),
        (0.48, dict(hand_l=(1.6, 23, 14), grip_l=(0, 80, -90))),
    ]),
    "cast_lance": cast(CASTER, 1.05, 0.55, [
        (0.3, dict(hips=(0.6, -1.2, -1.6), hips_turn=(34, -6, 0), chest=(26, -8, 0), hand_l=(8, 29, -3.5), grip_l=(0, 10, -90), elbow_l=(1, 0.2, -0.3),
                   hand_r=(-3.5, 20, 9.5), grip_r=(30, 60, 40), foot_l=(2.6, 2.6, 2.2, 6, -10))),
        (0.44, dict(hips=(0.4, -1.4, -1.2), hand_l=(8, 29.6, -4.5))),
        (0.55, dict(hips=(0, -2.2, 2.8), hips_turn=(-30, 8, 0), chest=(-34, 12, 0), hand_l=(0.4, 22.5, 14), grip_l=(0, -10, -90), hand_r=(-9, 15, -1.5), grip_r=(-10, 20, 0),
                    foot_l=(2.8, 1.5, 6, 4, 0))),
        (0.72, dict(hips=(0, -2.4, 3), hand_l=(-3, 16.5, 11.5), grip_l=(20, -40, -90))),
    ]),
    "cast_mend": cast(CASTER, 1.35, 0.8, [
        (0.3, dict(hips=(0, -1.4, 0), hips_turn=(-6, 2, 0), chest=(0, 8, 0), look=(0, 14, 0), hand_l=(1, 18.5, 7), grip_l=(-60, 10, 180), elbow_l=(1, -0.6, 0), hand_r=(-8.5, 14, 2), grip_r=(10, -30, 0))),
        (0.62, dict(hand_l=(1, 19.5, 7.4))),
        (0.8, dict(hips=(0, -0.4, 0), chest=(0, -6, 0), look=(0, -14, 0), hand_l=(3.5, 28.5, 8), grip_l=(-30, 40, 180), elbow_l=(1, -0.2, 0.2))),
        (1.05, dict(hand_l=(4, 29, 7.6))),
    ]),
    "cast_wave": cast(CASTER, 1.5, 0.85, [
        (0.45, dict(hips=(0, -0.4, -1.8), hips_turn=(-6, -10, 0), chest=(0, -14, 0), look=(0, -4, 0), hand_r=(-9.5, 30, 0), grip_r=(-10, 80, 0), elbow_r=(-1, 0.3, 0),
                    hand_l=(9.5, 30, 0), grip_l=(10, 80, 0), elbow_l=(1, 0.3, 0))),
        (0.72, dict(hand_r=(-9.5, 31, -1), hand_l=(9.5, 31, -1))),
        (0.85, dict(hips=(0, -3.4, 2.4), hips_turn=(0, 16, 0), chest=(0, 22, 0), hand_r=(-5, 12, 11), grip_r=(-8, -40, 0), hand_l=(5, 12, 11), grip_l=(8, -40, 0))),
        (1.1, dict(hips=(0, -3.6, 2.4))),
    ]),

    # The palm sweeps across the body and holds the air there.
    "cast_ward": cast(CASTER, 0.95, 0.5, [
        (0.22, dict(hips=(0.4, -1.8, -1.2), hips_turn=(-16, 0, 0), chest=(-22, 6, 0), hand_l=(-3.5, 17, 7), grip_l=(-40, 30, -40), elbow_l=(1, -0.5, 0), hand_r=(-9, 15.5, 1), foot_l=(2.8, 1.5, 3, 4, 0))),
        (0.5, dict(hips=(0, -2.2, 1.4), hips_turn=(14, 2, 0), chest=(16, 2, 0), hand_l=(7.5, 21.5, 12), grip_l=(10, 80, -90), elbow_l=(1, -0.4, -0.2), hand_r=(-9.5, 14.5, 0.5), foot_l=(2.8, 1.5, 4.8, 4, 0))),
        (0.68, dict(hand_l=(7.8, 22, 12), chest=(17, 1, 0))),
    ]),
    # The fist goes up, and down to the ground.
    "cast_slam": cast(CASTER, 1.25, 0.65, [
        (0.34, dict(hips=(0, -0.8, -1.4), hips_turn=(16, -8, 0), chest=(14, -14, 0), look=(0, 4, 0), hand_l=(7, 30.5, -1), grip_l=(0, 0, -90), elbow_l=(1, 0.3, -0.2), hand_r=(-8.5, 17, 4), foot_l=(2.8, 2.4, 3, 6, -8))),
        (0.5, dict(hand_l=(7, 31.2, -1.8))),
        (0.65, dict(hips=(0, -6.2, 2.2), hips_turn=(-16, 26, 0), chest=(-14, 30, 0), look=(0, -16, 0), hand_l=(3, 5.5, 13), grip_l=(0, -60, -90), elbow_l=(1, 0, -0.4), hand_r=(-10.5, 13, -4), grip_r=(-20, 10, 0),
                    foot_l=(3, 1.5, 7, 4, 0), foot_r=(-3.2, 2.4, -6, -26, 34))),
        (0.88, dict(hips=(0, -6.3, 2.2), hand_l=(3, 5.2, 13))),
    ]),
    # An open hand is held out low, then drawn up, and something rises with it.
    "cast_call": cast(CASTER, 1.45, 0.9, [
        (0.35, dict(hips=(0, -2.6, 0.8), hips_turn=(-10, 10, 0), chest=(-8, 16, 0), look=(0, 0, 0), hand_l=(5, 11.5, 10.5), grip_l=(-40, -30, 180), elbow_l=(1, -0.4, 0), hand_r=(-9, 14, 1), foot_l=(2.8, 1.5, 4.4, 4, 0))),
        (0.55, dict(hand_l=(5, 12.2, 11))),
        (0.9, dict(hips=(0, -0.6, 0), hips_turn=(6, -4, 0), chest=(8, -10, 0), look=(0, -6, 0), hand_l=(7.5, 28, 9), grip_l=(-20, 50, 180), elbow_l=(1, -0.2, 0.2), hand_r=(-10, 15, -1))),
        (1.12, dict(hand_l=(7.8, 28.6, 8.6))),
    ]),
    # Down, and off.
    "cast_leap": cast(CASTER, 0.6, 0.25, [
        (0.14, dict(hips=(0, -5, -0.6), hips_turn=(-6, 18, 0), chest=(0, 18, 0), look=(0, -8, 0), hand_l=(8.5, 12, -5), grip_l=(20, -30, -90), hand_r=(-9, 12.5, -4), grip_r=(-10, -20, 0))),
        (0.25, dict(hips=(0, 0.6, 1.4), hips_turn=(-6, 6, 0), chest=(0, -6, 0), hand_l=(8, 27, 8), grip_l=(0, 60, -90), hand_r=(-9.5, 20, 4), foot_l=(2.6, 2.6, 2.6, 4, 24), foot_r=(-3, 3, -5, -20, 40))),
        (0.4, dict(hips=(0, 0, 1), hand_l=(9.5, 23, 4), foot_l=(2.6, 4, 3.6, 4, 10), foot_r=(-3, 3.4, -4, -20, 30))),
    ]),

    # ---- everyday life
    "carry_spear": breathe(UPRIGHT, 3.0, 0.2),
    "bear_standard": breathe(BEARING, 3.0, 0.2),
    "ride": breathe(RIDING, 2.8, 0.2),
    "ride_one_handed": breathe(RIDING_SWORD, 2.6, 0.25),
    "ride_bow": breathe(RIDING_BOW, 2.8, 0.2),
    "ride_lance": breathe(RIDING_LANCE, 3.0, 0.2),
    "ride_couched": breathe(COUCHED, 1.4, 0.3),
    "sit": breathe(SEATED, 3.6, 0.15),
    "sit_drink": loop(SEATED, 4.5, [
        (1.0, dict(hand_r=(-4.2, 14, 9), grip_r=(8, 0, 0))),
        (1.7, dict(hand_r=(-1.8, 22.6, 7), grip_r=(30, 26, 0), look=(0, -8, 0))),
        (2.5, dict(hand_r=(-1.8, 23.4, 6.8), grip_r=(30, 44, 0), look=(0, -16, 0))),
        (3.3, dict(hand_r=(-4.2, 14, 9), grip_r=(8, 0, 0), look=(0, 4, 0))),
    ]),
    "sleep": breathe(LYING, 4.4, -0.25),
    "pray": breathe(KNEELING, 4.0, 0.12),
    "yield": breathe(dict(KNEELING, look=(0, 16, 0), hips=(0, -5.8, 0), hand_r=(-7.6, 23.5, 4), grip_r=(-10, 86, 0), hand_l=(7.6, 23.5, 4), grip_l=(10, 86, 0),
                         foot_l=(2.4, 1.6, -4.4, 0, 62)), 1.8, 0.4),
    "hurt_sit": breathe(dict(SEATED, hips=(0, -10, 0), hips_turn=(0, -14, 0), chest=(6, 18, 5), look=(6, 30, 6), hand_r=(1.5, 11.5, 3), grip_r=(70, 0, 0), hand_l=(7, 3, -2.5), grip_l=(20, -60, 0),
                             foot_r=(-3, 1.6, 9.6, -14, -20), foot_l=(3.2, 1.5, 7, 10, 0)), 1.9, 0.3),
    "arms_crossed": breathe(dict(STAND, hand_r=(3.2, 18.6, 4.8), grip_r=(86, 6, 0), elbow_r=(-1, -0.8, 0.2), hand_l=(-3, 17.4, 5), grip_l=(-86, 6, 0), elbow_l=(1, -0.8, 0.2)), 3.4, 0.18),
    "work_hammer": loop(dict(STAND, hips=(0, -1, 0), hips_turn=(-16, 0, 0), chest=(0, 10, 0), look=(0, 22, 0), hand_r=(-3.4, 16.5, 9), grip_r=(6, 10, 0),
                             hand_l=(3.6, 14.4, 9.2), grip_l=(-20, 0, 0), foot_r=(-3.2, 1.5, -2.4, -30, 0), foot_l=(2.6, 1.5, 2.4, 6, 0)), 1.3, [
        (0.42, dict(chest=(-10, 2, 0), hand_r=(-7.5, 27, 1), grip_r=(-6, 100, 0), elbow_r=(-1, 0.1, 0.2))),
        (0.56, dict(hand_r=(-7.5, 27.4, 0.4))),
        (0.72, dict(chest=(4, 14, 0), hand_r=(-3.2, 14.8, 9.6), grip_r=(6, -4, 0))),
        (0.82, dict(hand_r=(-3.4, 16.6, 9.2), grip_r=(6, 14, 0))),
    ], {"strike": 0.72}),
    "work_field": loop(dict(STAND, hips=(0, -1.4, 0), hips_turn=(-10, 6, 0), chest=(0, 14, 0), look=(0, 30, 0), hand_r=(-3.4, 17, 8), grip_r=(0, -34, 0), on_haft=(1, 6, 0),
                            foot_r=(-3.4, 1.5, -2.8, -24, 0), foot_l=(2.6, 1.5, 3, 6, 0)), 1.9, [
        (0.6, dict(hips=(0, -0.7, -0.8), chest=(-8, 0, 0), hand_r=(-4.5, 23.5, 5), grip_r=(0, 30, 0), look=(0, 22, 0))),
        (0.95, dict(hips=(0, -2.2, 1), chest=(4, 22, 0), hand_r=(-3, 14.6, 8.4), grip_r=(0, -44, 0))),
        (1.4, dict(hips=(0, -1.6, -0.6), hand_r=(-3.2, 16, 5.4), grip_r=(0, -40, 0))),
    ], {"strike": 0.95}),
    "work_sweep": loop(dict(STAND, hips=(0, -0.6, 0), chest=(0, 8, 0), look=(0, 24, 0), hand_r=(-3, 19.5, 6), grip_r=(-14, -58, 0), on_haft=(1, 6, 0)), 1.7, [
        (0.55, dict(hips_turn=(16, 0, 0), chest=(14, 9, 0), hand_r=(0, 19, 6.4), grip_r=(24, -56, 0))),
        (1.1, dict(hips_turn=(-16, 0, 0), chest=(-14, 9, 0), hand_r=(-5.4, 19.2, 5.4), grip_r=(-40, -56, 0))),
    ], {"strike": 0.6}),
    "work_counter": loop(dict(STAND, chest=(0, 8, 0), look=(0, 20, 0), hand_r=(-4, 16, 7.6), grip_r=(20, 0, 0), hand_l=(4, 16, 7.6), grip_l=(-20, 0, 0)), 3.8, [
        (0.8, dict(chest=(-12, 10, 0), hand_r=(-7, 16, 8), look=(-14, 22, 0))),
        (1.5, dict(hand_r=(-1.5, 18, 8.4), hand_l=(1.5, 18, 8.4), chest=(0, 6, 0), look=(0, 24, 0))),
        (2.6, dict(chest=(12, 10, 0), hand_l=(7, 16, 8), hand_r=(-3, 16, 7.8), look=(14, 22, 0))),
    ]),
    "warm_hands": breathe(dict(STAND, chest=(0, 8, 0), look=(0, 18, 0), hand_r=(-3, 17, 9), grip_r=(4, 34, 0), hand_l=(3, 17, 9), grip_l=(-4, 34, 0)), 2.8, 0.25),
    # Hand over hand, foot over foot, face to the rungs.
    "climb": loop(dict(STAND, hips=(0, -1.2, 1.2), torso=(0, 6, 0), chest=(0, 4, 0), look=(0, -22, 0),
                       hand_r=(-3.4, 29.5, 6.6), grip_r=(70, 10, 0), elbow_r=(-1, -0.7, -0.2), hand_l=(3.4, 21, 6.8), grip_l=(-70, 10, 0), elbow_l=(1, -0.8, -0.2),
                       foot_r=(-2.2, 2.2, 4.2, -4, -14), foot_l=(2.2, 7.6, 5.0, 4, -6)), 0.96, [
        (0.24, dict(hips=(0.6, -0.6, 1.2), chest=(8, 4, 0), hand_l=(3.4, 26.5, 5.4), foot_r=(-2.2, 1.6, 3.8, -4, -20))),
        (0.48, dict(hips=(0, -1.2, 1.2), chest=(0, 4, 0), hand_r=(-3.4, 21, 6.8), hand_l=(3.4, 29.5, 6.6), foot_r=(-2.2, 7.6, 5.0, -4, -6), foot_l=(2.2, 2.2, 4.2, 4, -14))),
        (0.72, dict(hips=(-0.6, -0.6, 1.2), chest=(-8, 4, 0), hand_r=(-3.4, 26.5, 5.4), foot_l=(2.2, 1.6, 3.8, 4, -20))),
    ]),
    "cheer": loop(STAND, 1.0, [
        (0.25, dict(hips=(0, -1.6, 0), hand_r=(-6, 22, 5), grip_r=(0, 60, 0))),
        (0.5, dict(hips=(0, 0.4, 0), chest=(0, -6, 0), look=(0, -10, 0), hand_r=(-6.5, 32, 1.5), grip_r=(0, 90, 0), hand_l=(7, 17, 4))),
    ]),
    "bow_head": dict(loop=False, length=1.6, base=STAND, keys=[
        (0, {}),
        (0.55, dict(hips=(0, -0.4, -1.2), hips_turn=(0, 14, 0), chest=(0, 20, 0), look=(0, 34, 0), hand_r=(1, 18, 6), grip_r=(70, 0, 0))),
        (1.0, dict(look=(0, 36, 0))),
        (1.6, dict(STAND)),
    ]),
}
