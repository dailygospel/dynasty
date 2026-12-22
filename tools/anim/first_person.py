"""The same fighting animations as seen through the fighter's own eyes.

They are derived from clips.py, so that a blade crosses the screen when and where it cuts. What differs: the body is not
seen and stands still, fists that would leave the picture are held where the eye can follow them, and the resting guard is
lower and further out so as not to hide the enemy. SHIFT moves the whole rig relative to the eyes.
"""
import clips

SHIFT = (0, 2.6, 2.0)
EYE_FREE = 0.55  # how much of a wind-up behind the shoulder is kept

# Lowered shoulders let the arms rise into the picture instead of crossing it.
STILL = dict(hips=(0, -5.5, -2), hips_turn=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0),
             foot_r=(-2, 1.5, 0, 0, 0), foot_l=(2, 1.5, 0, 0, 0))
ARMS = ("hand_r", "grip_r", "elbow_r", "hand_l", "grip_l", "elbow_l", "on_haft")

BASES = {
    "one_handed": dict(clips.SWORD, hand_r=(-8.2, 17.2, 9), grip_r=(8, 62, 14), hand_l=(8.4, 14.6, 8.5), grip_l=(24, 80, 0)),
    "two_handed": dict(clips.GREAT, hand_r=(-6, 16.4, 9.5), grip_r=(-14, 58, 14), elbow_r=(-1, -0.8, -0.2)),
    "unarmed": dict(clips.FISTS, hand_r=(-6.4, 18, 8.5), grip_r=(18, 68, 0), hand_l=(6, 18.4, 9.5), grip_l=(-14, 70, 0)),
    "bow": dict(clips.BOW, hand_l=(6.4, 16.5, 10), grip_l=(-12, 62, -18), hand_r=(-8.5, 15, 7), grip_r=(30, 20, 0)),
}


def seen(p):
    """Pulls a fist forward into the picture if it is far back."""
    x, y, z = p
    if z < 6:
        z = 6 - (6 - z) * EYE_FREE
    return x, y, z


def base_for(name):
    for k in ("two_handed", "unarmed", "bow"):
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


OVERRIDES = {
    # The shield is raised to the chin, not to the eyes: one must see what one blocks.
    "block_shield": {0.12: dict(hand_l=(2.2, 18.2, 10.5), grip_l=(4, 82, 0), hand_r=(-9, 15.5, 8), grip_r=(16, 50, 14))},
    "block_one_handed": {0.12: dict(hand_r=(-6.4, 19.2, 10.5), grip_r=(74, 24, 0), hand_l=(7, 16.4, 9.5))},
    "block_two_handed": {0.14: dict(hand_r=(-5.4, 19.4, 10.5), grip_r=(-82, 22, 0))},
    # Raised beside the head: arms in front of the eyes would hide everything.
    "attack_two_handed_light_3": {0.36: dict(hand_r=(-10.5, 28, 5), grip_r=(-14, 120, 0)), 0.5: dict(hand_r=(-8, 26.5, 8), grip_r=(-8, 88, 0))},
    "draw_bow": {0.25: dict(hand_l=(2.6, 20.4, 13)), 0.8: dict(hand_l=(1.8, 20.6, 14), hand_r=(-4.4, 20, 6.4), grip_r=(24, 4, 40)),
                 1.1: dict(hand_l=(1.6, 20.6, 14.2), hand_r=(-4.8, 20, 5.6))},
    "loose_bow": {0: dict(hand_l=(1.6, 20.6, 14.2), hand_r=(-4.8, 20, 5.6)), 0.07: dict(hand_l=(1.8, 20.3, 14), hand_r=(-7.6, 19.6, 3.4)),
                  0.2: dict(hand_l=(2.2, 20, 13.6), hand_r=(-8.4, 18.4, 4))},
    "block_unarmed": {0.12: dict(hand_r=(-3.4, 20.6, 9.5), hand_l=(3.4, 21, 10.5))},
}
SEEN = [n for n in clips.CLIPS if n.startswith(("stance_", "attack_", "block_", "draw_", "loose_", "dodge_", "stagger", "reel", "cast_"))]


def stance(kind):
    return clips.breathe({**BASES[kind], **STILL}, 2.6, 0.25)


CLIPS = {n: stance(n[len("stance_"):]) if n.startswith("stance_") else derive(n, clips.CLIPS[n], OVERRIDES.get(n)) for n in SEEN}
for c in CLIPS.values():
    c["reach"] = 14
