# Usage: python3 tools/gen_wanderer_assets.py dynasty-mod/src/main/resources
"""Generates the spike-A wanderer model, animations and texture (original DYNASTY assets, standard humanoid rig)."""
import json, os, sys
from PIL import Image, ImageDraw

root = sys.argv[1]
A = os.path.join(root, "assets/dynasty")

def cube(origin, size, uv, inflate=0):
    c = {"origin": origin, "size": size, "uv": uv}
    if inflate: c["inflate"] = inflate
    return c

bones = [
    {"name": "root", "pivot": [0, 0, 0]},
    {"name": "hips", "parent": "root", "pivot": [0, 12, 0]},
    {"name": "torso", "parent": "hips", "pivot": [0, 12, 0], "cubes": [cube([-4, 12, -2], [8, 6, 4], [16, 16])]},
    {"name": "chest", "parent": "torso", "pivot": [0, 18, 0], "cubes": [cube([-4, 18, -2], [8, 6, 4], [16, 26])]},
    {"name": "neck", "parent": "chest", "pivot": [0, 24, 0]},
    {"name": "head", "parent": "neck", "pivot": [0, 24, 0], "cubes": [cube([-4, 24, -4], [8, 8, 8], [0, 0]),
                                                                     cube([-4, 24, -4], [8, 8, 8], [32, 0], 0.5)]},
    {"name": "arm_r", "parent": "chest", "pivot": [-5, 22, 0], "cubes": [cube([-8, 18, -2], [4, 6, 4], [40, 16])]},
    {"name": "forearm_r", "parent": "arm_r", "pivot": [-6, 18, 0], "cubes": [cube([-8, 12, -2], [4, 6, 4], [40, 26])]},
    {"name": "hand_r", "parent": "forearm_r", "pivot": [-6, 12, 0]},
    {"name": "item_r", "parent": "hand_r", "pivot": [-6, 11, -1]},
    {"name": "arm_l", "parent": "chest", "pivot": [5, 22, 0], "cubes": [cube([4, 18, -2], [4, 6, 4], [32, 48])]},
    {"name": "forearm_l", "parent": "arm_l", "pivot": [6, 18, 0], "cubes": [cube([4, 12, -2], [4, 6, 4], [48, 48])]},
    {"name": "hand_l", "parent": "forearm_l", "pivot": [6, 12, 0]},
    {"name": "item_l", "parent": "hand_l", "pivot": [6, 11, -1]},
    {"name": "leg_r", "parent": "hips", "pivot": [-1.9, 12, 0], "cubes": [cube([-3.9, 6, -2], [4, 6, 4], [0, 16])]},
    {"name": "shin_r", "parent": "leg_r", "pivot": [-1.9, 6, 0], "cubes": [cube([-3.9, 0, -2], [4, 6, 4], [0, 26])]},
    {"name": "foot_r", "parent": "shin_r", "pivot": [-1.9, 0, 0]},
    {"name": "leg_l", "parent": "hips", "pivot": [1.9, 12, 0], "cubes": [cube([-0.1, 6, -2], [4, 6, 4], [16, 48])]},
    {"name": "shin_l", "parent": "leg_l", "pivot": [1.9, 6, 0], "cubes": [cube([-0.1, 0, -2], [4, 6, 4], [0, 48])]},
    {"name": "foot_l", "parent": "shin_l", "pivot": [1.9, 0, 0]},
]
geo = {"format_version": "1.12.0", "minecraft:geometry": [{
    "description": {"identifier": "geometry.dynasty.wanderer", "texture_width": 64, "texture_height": 64,
                    "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1.5, 0]},
    "bones": bones}]}

def kf(pairs):
    return {f"{t:.2f}".rstrip("0").rstrip(".") if t else "0.0": v for t, v in pairs}

anims = {"format_version": "1.8.0", "animations": {
    "idle": {"loop": True, "animation_length": 3.0, "bones": {
        "chest": {"rotation": kf([(0, [0, 0, 0]), (1.5, [-2, 0, 0]), (3.0, [0, 0, 0])])},
        "head": {"rotation": kf([(0, [0, 0, 0]), (1.5, [2, 0, 0]), (3.0, [0, 0, 0])])},
        "arm_r": {"rotation": kf([(0, [0, 0, 3]), (1.5, [0, 0, 5]), (3.0, [0, 0, 3])])},
        "arm_l": {"rotation": kf([(0, [0, 0, -3]), (1.5, [0, 0, -5]), (3.0, [0, 0, -3])])},
        "forearm_r": {"rotation": [-8, 0, 0]}, "forearm_l": {"rotation": [-8, 0, 0]}}},
    "walk": {"loop": True, "animation_length": 1.0, "bones": {
        "leg_r": {"rotation": kf([(0, [30, 0, 0]), (0.5, [-30, 0, 0]), (1.0, [30, 0, 0])])},
        "leg_l": {"rotation": kf([(0, [-30, 0, 0]), (0.5, [30, 0, 0]), (1.0, [-30, 0, 0])])},
        "shin_r": {"rotation": kf([(0, [0, 0, 0]), (0.25, [25, 0, 0]), (0.5, [5, 0, 0]), (1.0, [0, 0, 0])])},
        "shin_l": {"rotation": kf([(0, [5, 0, 0]), (0.5, [0, 0, 0]), (0.75, [25, 0, 0]), (1.0, [5, 0, 0])])},
        "arm_r": {"rotation": kf([(0, [-25, 0, 0]), (0.5, [25, 0, 0]), (1.0, [-25, 0, 0])])},
        "arm_l": {"rotation": kf([(0, [25, 0, 0]), (0.5, [-25, 0, 0]), (1.0, [25, 0, 0])])},
        "forearm_r": {"rotation": [-15, 0, 0]}, "forearm_l": {"rotation": [-15, 0, 0]},
        "root": {"position": kf([(0, [0, 0, 0]), (0.25, [0, 0.5, 0]), (0.5, [0, 0, 0]), (0.75, [0, 0.5, 0]), (1.0, [0, 0, 0])])}}},
    # Windup 0-0.25 s, active 0.25-0.4 s, recovery to 0.7 s (timeline markers drive hitboxes from M3).
    "attack_one_handed_light_1": {"animation_length": 0.7, "bones": {
        "arm_r": {"rotation": kf([(0, [0, 0, 0]), (0.25, [-150, 20, 0]), (0.4, [-20, -30, 0]), (0.7, [0, 0, 0])])},
        "forearm_r": {"rotation": kf([(0, [0, 0, 0]), (0.25, [-30, 0, 0]), (0.4, [0, 0, 0]), (0.7, [0, 0, 0])])},
        "chest": {"rotation": kf([(0, [0, 0, 0]), (0.25, [0, 25, 0]), (0.4, [8, -20, 0]), (0.7, [0, 0, 0])])},
        "hips": {"rotation": kf([(0, [0, 0, 0]), (0.25, [0, 10, 0]), (0.4, [0, -10, 0]), (0.7, [0, 0, 0])])}},
        "timeline": {"0.25": "active_start", "0.4": "active_end"}},
}}

# Texture: palette from art/palettes/ostrane (deep madder tunic, undyed linen, oiled leather).
SKIN, SKIN_D = (196, 148, 112), (168, 120, 88)
HAIR = (74, 52, 34)
TUNIC, TUNIC_D, TRIM = (128, 36, 38), (98, 26, 30), (196, 160, 82)
LINEN = (204, 190, 160)
TROUSER, TROUSER_D = (88, 74, 58), (70, 58, 46)
BOOT = (54, 38, 28)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
def box(u, v, sx, sy, sz, fill, shade):
    d.rectangle([u + sz, v, u + sz + 2 * sx - 1, v + sz - 1], fill=shade)  # top/bottom
    d.rectangle([u, v + sz, u + 2 * (sx + sz) - 1, v + sz + sy - 1], fill=fill)  # sides
    d.rectangle([u + sz + sx, v + sz, u + 2 * sz + sx - 1, v + sz + sy - 1], fill=shade)  # right-hand side face
# head
box(0, 0, 8, 8, 8, SKIN, SKIN_D)
d.rectangle([0, 8, 31, 9], fill=HAIR); d.rectangle([8, 0, 15, 7], fill=HAIR); d.rectangle([24, 8, 31, 15], fill=HAIR)
d.point([(10, 12), (13, 12)], fill=(40, 30, 24)); d.rectangle([11, 14, 12, 14], fill=SKIN_D)
d.rectangle([9, 15, 14, 15], fill=HAIR)  # short beard line
# hood overlay (inflated layer): linen hood on back/top only
d.rectangle([40, 0, 47, 7], fill=LINEN); d.rectangle([56, 8, 63, 15], fill=LINEN); d.rectangle([32, 8, 39, 10], fill=LINEN); d.rectangle([48, 8, 55, 10], fill=LINEN)
# torso (lower) and chest
box(16, 16, 8, 6, 4, TUNIC, TUNIC_D); d.rectangle([16, 24, 39, 25], fill=BOOT); d.point([(22, 24)], fill=TRIM)
box(16, 26, 8, 6, 4, TUNIC, TUNIC_D); d.rectangle([22, 30, 25, 31], fill=TRIM)
# arms (sleeves upper, linen forearm)
for u, v in [(40, 16), (32, 48)]: box(u, v, 4, 6, 4, TUNIC, TUNIC_D)
for u, v in [(40, 26), (48, 48)]:
    box(u, v, 4, 6, 4, LINEN, SKIN_D); d.rectangle([u, v + 8, u + 15, v + 9], fill=SKIN)
# legs (trousers) and shins (boots)
for u, v in [(0, 16), (16, 48)]: box(u, v, 4, 6, 4, TROUSER, TROUSER_D)
for u, v in [(0, 26), (0, 48)]: box(u, v, 4, 6, 4, BOOT, (40, 28, 20)); d.rectangle([u, v + 4, u + 15, v + 4], fill=TROUSER_D)

os.makedirs(f"{A}/geckolib/models/entity", exist_ok=True)
os.makedirs(f"{A}/geckolib/animations/entity", exist_ok=True)
os.makedirs(f"{A}/textures/entity", exist_ok=True)
json.dump(geo, open(f"{A}/geckolib/models/entity/wanderer.geo.json", "w"), indent=2)
json.dump(anims, open(f"{A}/geckolib/animations/entity/wanderer.animation.json", "w"), indent=2)
img.save(f"{A}/textures/entity/wanderer.png")
print("ok")
