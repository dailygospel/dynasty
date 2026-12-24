"""The same fighting animations as seen through the fighter's own eyes.

The swings of weapons are written for the screen and keep the times of takes.py, so that a blade crosses the picture when it
cuts. Everything else is derived from clips.py. What differs there: the body is not seen and stands still, fists that would leave the picture are held where the eye can follow them, and the resting guard is
lower and further out so as not to hide the enemy. SHIFT moves the whole rig relative to the eyes.
"""
import clips
import takes

SHIFT = (0, 2.6, 2.0)
EYE_FREE = 0.55  # how much of a wind-up behind the shoulder is kept

# Lowered shoulders let the arms rise into the picture instead of crossing it.
STILL = dict(hips=(0, -5.5, -2), hips_turn=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0),
             foot_r=(-2, 1.5, 0, 0, 0), foot_l=(2, 1.5, 0, 0, 0))
ARMS = ("hand_r", "grip_r", "elbow_r", "hand_l", "grip_l", "elbow_l", "on_haft")

BASES = {
    "one_handed": dict(clips.SWORD, hand_r=(-8.2, 17.2, 9), grip_r=(8, 62, 14), hand_l=(8.4, 14.6, 8.5), grip_l=(24, 80, 0)),
    "spear": dict(clips.SPEAR, hand_r=(-8.0, 15.4, 8), grip_r=(5, 20, 20), hand_l=(8.4, 14.6, 8.5), grip_l=(24, 80, 0)),
    "two_handed": dict(clips.GREAT, hand_r=(-6, 16.4, 9.5), grip_r=(-14, 58, 14), elbow_r=(-1, -0.8, -0.2)),
    "unarmed": dict(clips.FISTS, hand_r=(-6.4, 18, 8.5), grip_r=(18, 68, 0), hand_l=(6, 18.4, 9.5), grip_l=(-14, 70, 0)),
    "bow": dict(clips.BOW, hand_l=(7.4, 15.6, 12.5), grip_l=(-10, 66, -6), hand_r=(-8.5, 14, 7), grip_r=(30, 20, 0)),
}


def seen(p):
    """Pulls a fist forward into the picture if it is far back."""
    x, y, z = p
    if z < 6:
        z = 6 - (6 - z) * EYE_FREE
    return x, y, z


def base_for(name):
    for k in ("two_handed", "unarmed", "bow", "spear"):
        if k in name:
            return BASES[k]
    return BASES["one_handed"]


def shown(g):
    """Tips a level blade up, so that it is seen in its length and not only from behind."""
    yaw, pitch, roll = g
    return yaw, pitch + max(0, 26 - abs(pitch) * 0.6), roll


def derive(name, clip, override=None):
    base = {**base_for(name), **STILL}
    old = clip["base"]
    keys = []
    for t, change in clip["keys"]:
        arms = {}
        for k in ARMS:
            if k in change:
                v = change[k]
                # A key that goes back to the stance goes back to this rig's stance.
                arms[k] = base[k] if v == old[k] else seen(v) if k.startswith("hand") else shown(v) if k == "grip_r" and "attack" in name else v
        keys.append((t, arms))
    for t, change in (override or {}).items():
        keys = [(kt, {**k, **change} if abs(kt - t) < 1e-6 else k) for kt, k in keys]
    return dict(clip, base=base, keys=keys)


def swing(kind, name, *keys):
    """An attack made for the eye alone: (seconds, fist, grip[, other hand]). The weapon winds up at the edge of the picture, crosses
    it when it cuts, and is seen again where it comes to rest."""
    take = takes.TAKES[f"attack_{kind}_{name}"]
    base = {**BASES[kind], **STILL}
    out = [(0, {})]
    for t, hand, grip, *left in keys:
        k = dict(hand_r=hand, grip_r=grip)
        if left:
            k["hand_l"] = left[0]
        out.append((t, k))
    turns = round((keys[-1][2][0] - base["grip_r"][0]) / 360) * 360  # once round is home again
    x, y, z = base["grip_r"]
    out.append((take.length, dict(hand_r=base["hand_r"], grip_r=(x + turns, y, z), hand_l=base["hand_l"])))
    return dict(loop=False, length=take.length, base=base, keys=out, marks=take.marks)


SWINGS = {
    ("one_handed", "light_1"): [
        (0.2, (-10.4, 22.4, 7.5), (-52, 64, 30), (7.6, 15.6, 9.5)), (0.3, (-10.8, 23.2, 7), (-70, 60, 40)), (0.36, (-6.5, 23, 11), (-30, 46, 58)),
        (0.42, (0, 21, 13.4), (22, 40, 70), (9, 13.6, 7)), (0.5, (6.4, 17.8, 12), (66, 12, 82)), (0.62, (8.2, 16.6, 10.5), (82, 4, 86))],
    ("one_handed", "light_2"): [
        (0.2, (6.4, 19, 9), (84, 40, -60), (10.5, 12, 6)), (0.29, (7.2, 19.6, 8.8), (98, 38, -70)), (0.35, (3.4, 20.6, 12), (48, 32, -82)),
        (0.4, (-2.4, 20.4, 13.4), (0, 42, -86), (9.5, 13, 7)), (0.45, (-8, 19.6, 11.6), (-46, 22, -90)), (0.58, (-10.6, 18.8, 9), (-64, 30, -84))],
    ("one_handed", "light_3"): [
        (0.24, (-7, 25.4, 8), (-12, 104, 0), (7.4, 17, 10)), (0.36, (-6.6, 26.8, 7.4), (-10, 118, 0)), (0.43, (-4.4, 26, 11.5), (-4, 78, 0)),
        (0.48, (-2.8, 22, 14), (0, 34, 0), (9.4, 13, 7)), (0.55, (-2.2, 17.6, 13.4), (4, 8, 0)), (0.72, (-2.6, 17, 12.4), (6, 10, 0))],
    ("one_handed", "thrust"): [
        (0.2, (-8.8, 19.6, 5), (6, 16, 40), (7, 16, 11)), (0.29, (-9.2, 19.8, 4.4), (6, 14, 38)), (0.38, (-3.4, 20.4, 15), (3, 13, 26), (9.6, 13, 6.5)),
        (0.45, (-2.8, 20.6, 16.4), (2, 12, 24)), (0.56, (-3.2, 20.2, 15.4), (3, 15, 24))],
    ("one_handed", "heavy"): [
        (0.2, (-10.2, 23.8, 7), (-40, 84, 16), (7.4, 16, 10)), (0.4, (-11, 25.4, 5.6), (-62, 82, 30)), (0.52, (-10.8, 26.4, 6), (-64, 78, 36)),
        (0.6, (-4.6, 25, 12.4), (-20, 52, 54), (9.6, 13, 6.5)), (0.66, (2, 20.6, 14.2), (30, 20, 66)), (0.75, (7.6, 16.4, 12), (74, -6, 78)), (0.95, (8.6, 15.6, 10.8), (82, -4, 80))],
    ("spear", "thrust_1"): [
        (0.2, (-9, 17.4, 4), (6, 15, 30), (7, 16, 11)), (0.29, (-9.4, 17.6, 3.2), (6, 14, 30)), (0.38, (-4.4, 18.6, 14.6), (3, 12, 22), (9.6, 13, 6.5)),
        (0.45, (-3.8, 18.8, 16.2), (2, 11, 20)), (0.56, (-4.2, 18.4, 15.2), (3, 13, 20))],
    ("spear", "thrust_2"): [
        (0.2, (-8.6, 24.4, 5), (4, 4, 150), (7, 16, 11)), (0.3, (-9, 25, 4), (4, 2, 170)), (0.38, (-4.6, 24.6, 14), (2, -4, 176), (9.6, 13, 6.5)),
        (0.46, (-3.8, 23.6, 15.8), (1, -7, 176)), (0.58, (-4.2, 23.4, 14.8), (2, -7, 172)), (0.72, (-6.6, 19, 11), (4, 10, 90))],
    ("spear", "heavy"): [
        (0.25, (-9.4, 17, 4), (8, 17, 30), (7, 16.6, 11)), (0.42, (-10, 17.2, 2.4), (9, 16, 34)), (0.53, (-10, 17.4, 2.2), (9, 15, 34)),
        (0.63, (-3.8, 18.8, 15.4), (3, 11, 22), (9.6, 13, 6.5)), (0.72, (-3, 19, 17), (2, 10, 20)), (0.98, (-3.2, 18.8, 16.6), (2, 11, 20))],
    ("two_handed", "light_1"): [
        (0.28, (-8, 20.4, 8.4), (-52, 54, 46)), (0.42, (-8.6, 20.8, 7.8), (-66, 50, 58)), (0.5, (-4.2, 21, 12), (-18, 36, 76)), (0.57, (1, 20.2, 13.4), (32, 36, 82)),
        (0.65, (5.6, 19, 12), (72, 14, 88)), (0.82, (6.4, 18.4, 11), (82, 16, 90))],
    ("two_handed", "light_2"): [
        (0.26, (3.6, 19.4, 9), (70, 44, -56)), (0.38, (4.6, 19.8, 8.8), (86, 42, -70)), (0.45, (1.6, 20.6, 12), (44, 32, -84)), (0.51, (-2.8, 20.2, 13.4), (-8, 36, -87)),
        (0.6, (-7.6, 19, 11.6), (-60, 14, -91)), (0.76, (-8.4, 18.6, 10.6), (-70, 18, -90))],
    # All the way round, and back into the picture from the other side.
    ("two_handed", "light_3"): [
        (0.16, (3, 19, 10), (62, 30, 60)), (0.3, (7, 13, 4), (140, 4, 76)), (0.4, (-3, 9, 0), (236, 6, 84)), (0.48, (-9, 18, 7.6), (296, 26, 86)),
        (0.57, (0.6, 20.6, 13.8), (374, 34, 86)), (0.65, (6.4, 19.6, 12), (430, 16, 90)), (0.85, (7.2, 19, 10.8), (446, 20, 90))],
    ("two_handed", "thrust"): [
        (0.24, (-6.6, 18.8, 6.6), (6, 18, 60)), (0.34, (-7, 19, 6), (6, 16, 60)), (0.43, (-2.2, 20, 14.4), (3, 13, 60)), (0.5, (-1.8, 20.2, 15.6), (2, 12, 60)), (0.64, (-2.2, 19.8, 14.8), (3, 15, 60))],
    ("two_handed", "heavy"): [
        (0.3, (-4.6, 23.6, 9.6), (-10, 100, 0)), (0.55, (-4, 25.4, 9), (-8, 116, 0)), (0.74, (-3.8, 26.6, 9), (-6, 120, 0)), (0.82, (-2.4, 25.6, 12.4), (-2, 80, 0)),
        (0.88, (-1.6, 21.6, 14), (0, 36, 0)), (0.95, (-1, 17.4, 13.4), (0, 8, 0)), (1.3, (-1, 17, 13), (0, 8, 0))],
}

OVERRIDES = {
    # The shield is raised to the chin, not to the eyes: one must see what one blocks.
    "block_shield": {0.12: dict(hand_l=(2.2, 18.2, 10.5), grip_l=(4, 82, 0), hand_r=(-9, 15.5, 8), grip_r=(16, 50, 14))},
    "block_one_handed": {0.12: dict(hand_r=(-6.4, 19.2, 10.5), grip_r=(74, 24, 0), hand_l=(7, 16.4, 9.5))},
    "block_spear": {0.12: dict(hand_r=(-6.6, 16.8, 10), grip_r=(56, 38, 0), hand_l=(5.4, 19.4, 10.4))},
    "block_two_handed": {0.14: dict(hand_r=(-5.4, 19.4, 10.5), grip_r=(-82, 22, 0))},
    # The bow stands left of the middle and leans out of the picture; the arrow points at what the eye looks at.
    "draw_bow": {0.12: dict(hand_l=(5, 16.4, 13.4), grip_l=(-20, 76, 0), hand_r=(-3.4, 15.4, 8)),
                 0.25: dict(hand_l=(3.4, 17.6, 14.6), grip_l=(88, 80, -88), hand_r=(2.3, 19.2, 12.7), grip_r=(12, 0, 30)),
                 0.8: dict(hand_l=(3, 18, 15.2), grip_l=(88, 80, -88), hand_r=(1.4, 19.7, 5.4), grip_r=(12, 0, 30)),
                 1.1: dict(hand_l=(2.9, 18.1, 15.4), grip_l=(88, 80, -88), hand_r=(1.2, 19.8, 4.5), grip_r=(12, 0, 30))},
    "loose_bow": {0: dict(hand_l=(2.9, 18.1, 15.4), grip_l=(88, 80, -88), hand_r=(1.2, 19.8, 4.5), grip_r=(12, 0, 30)),
                  0.07: dict(hand_l=(3.1, 17.8, 15.6), grip_l=(80, 78, -80), hand_r=(-2.4, 18.6, 3.4)),
                  0.2: dict(hand_l=(3.8, 17.2, 14.8), grip_l=(60, 74, -60), hand_r=(-6, 16.4, 4))},
    "block_unarmed": {0.12: dict(hand_r=(-3.4, 20.6, 9.5), hand_l=(3.4, 21, 10.5))},
}
SEEN = [n for n in clips.CLIPS if n.startswith(("attack_", "block_", "draw_", "loose_", "dodge_", "stagger", "reel", "cast_"))]


def stance(kind):
    return clips.breathe({**BASES[kind], **STILL}, 2.6, 0.25)


CLIPS = {f"stance_{kind}": stance(kind) for kind in BASES}
CLIPS.update({n: derive(n, clips.CLIPS[n], OVERRIDES.get(n)) for n in SEEN})
CLIPS.update({f"attack_{kind}_{name}": swing(kind, name, *keys) for (kind, name), keys in SWINGS.items()})
for c in CLIPS.values():
    c["reach"] = 14
