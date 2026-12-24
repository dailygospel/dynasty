#!/usr/bin/env python3
"""Writes DYNASTY's biomes, plant placement and world preset into the mod's resources.

Biomes share most of their content, and Minecraft demands that features appear in the same relative order in every
biome, so they are described here once and expanded to JSON. Run from the repository root after changing this file:

    python3 tools/gen_worldgen_data.py
"""
import json
import shutil
from pathlib import Path

ROOT = Path("dynasty-mod/src/main/resources/data/dynasty")
WG = ROOT / "worldgen"
M = "minecraft:"
AIR = {"type": M + "matching_block_tag", "tag": M + "air"}

features = {}
placed = {}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def state(block, **properties):
    out = {"id": M + block}
    if properties:
        out["properties"] = {k: str(v) for k, v in properties.items()}
    return out


# --- Placement -------------------------------------------------------------------------------------------------------

def survives(block):
    return {"type": M + "block_predicate_filter", "predicate": {"type": M + "would_survive", "state": M + block}}


def count(n):
    return {"type": M + "count", "count": n}


def groves(ratio, offset, scale=60.0):
    """Trees per chunk that swell into groves and thin out into clearings."""
    return {"type": M + "noise_based_count", "noise_to_count_ratio": ratio, "noise_factor": scale, "noise_offset": offset}


def rarity(chance):
    return {"type": M + "rarity_filter", "chance": chance}


def wild(margin=0, verge=False, max_slope=127):
    return {"type": "dynasty:wild_land", "margin": margin, "verge": verge, "max_slope": max_slope}


def tree_placement(amount, margin=3, max_slope=3):
    return amount + [{"type": M + "in_square"}, {"type": M + "surface_water_depth_filter", "max_water_depth": 0},
                     {"type": M + "heightmap", "heightmap": "OCEAN_FLOOR"}, wild(margin, max_slope=max_slope), {"type": M + "biome"}]


def plant_placement(amount, tries=1, spread=6, extra=None, verge=True):
    out = amount + [{"type": M + "in_square"}, {"type": M + "heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": M + "biome"}]
    if tries > 1:
        around = {"type": M + "trapezoid", "min": -spread, "max": spread, "plateau": 0}
        out += [count(tries), {"type": M + "offset", "x": around, "y": {"type": M + "trapezoid", "min": -2, "max": 2, "plateau": 0}, "z": around}]
    predicate = AIR if extra is None else {"type": M + "all_of", "predicates": [AIR, extra]}
    return out + [{"type": M + "block_predicate_filter", "predicate": predicate}, wild(verge=verge)]


def place(name, feature, placement):
    placed[name] = {"feature": feature, "placement": placement}
    return "dynasty:" + name


def simple(name, provider):
    features[name] = {"type": M + "simple_block", "to_place": provider}
    return "dynasty:" + name


def rooted(feature):
    """A selector takes placed features. Ours, and the vanilla ones without a placed twin, only need soil to stand on."""
    if feature.startswith("dynasty:") or feature in (M + "swamp_oak", M + "huge_brown_mushroom", M + "huge_red_mushroom"):
        return {"feature": feature, "placement": [survives("oak_sapling")]}
    return feature


def mixed(name, default, choices):
    features[name] = {"type": M + "random_selector", "default": rooted(default),
                      "features": [{"chance": c, "feature": rooted(f)} for f, c in choices]}
    return "dynasty:" + name


def boulder(name, block):
    features[name] = {"type": M + "block_blob", "can_place_on": {"type": M + "matching_block_tag", "tag": "dynasty:boulders_rest_on"},
                      "state": state(block)}
    return "dynasty:" + name


def near_water(survivor):
    sides = [[1, -1, 0], [-1, -1, 0], [0, -1, 1], [0, -1, -1]]
    return {"type": M + "all_of", "predicates": [
        {"type": M + "would_survive", "state": M + survivor},
        {"type": M + "any_of", "predicates": [{"type": M + "matching_fluids", "fluids": M + "water", "offset": s} for s in sides]}]}


# --- Our own trees ---------------------------------------------------------------------------------------------------

def tree(name, log, leaves, trunk, foliage, decorators=(), soil=M + "soil_beneath_tree"):
    features[name] = {
        "type": M + "tree", "below_trunk_provider": soil, "decorators": list(decorators), "foliage_placer": foliage,
        "foliage_provider": leaves, "ignore_vines": True,
        "minimum_size": {"type": M + "two_layers_feature_size", "limit": 0, "lower_size": 0, "upper_size": 0, "min_clipped_height": 4},
        "trunk_placer": trunk, "trunk_provider": state(log, axis="y")}
    return "dynasty:" + name


def leaf(block):
    return state(block, distance=7, persistent="false", waterlogged="false")


def bare_limbs(base, a):
    """A trunk with two or three unbroken boughs, for trees without leaves to hide the joints."""
    def between(lo, hi):
        return {"type": M + "uniform", "min_inclusive": lo, "max_inclusive": hi}
    return {"type": M + "cherry_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": 0, "branch_count": between(1, 3),
            "branch_horizontal_length": between(2, 3), "branch_start_offset_from_top": {"min_inclusive": -4, "max_inclusive": -3},
            "branch_end_offset_from_top": between(-1, 0)}


def fancy_trunk(base, a, b=0):
    return {"type": M + "fancy_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def blob(radius, height, offset=0, kind="blob"):
    return {"type": M + kind + "_foliage_placer", "height": height, "offset": offset, "radius": radius}


BARE = state("air")
great_oak = tree("great_oak", "oak_log", leaf("oak_leaves"), fancy_trunk(9, 9, 2), blob(2, 4, 4, "fancy"))
dead_tree = tree("dead_tree", "pale_oak_wood", BARE, bare_limbs(7, 3), blob(0, 0, 0))
charred_tree = tree("charred_tree", "dark_oak_wood", BARE, bare_limbs(6, 4), blob(0, 0, 0))
ley_tree = tree("ley_tree", "birch_log",
                {"type": M + "weighted", "entries": [{"data": leaf("azalea_leaves"), "weight": 5}, {"data": leaf("flowering_azalea_leaves"), "weight": 3}]},
                fancy_trunk(9, 8), blob(2, 4, 4, "fancy"))
steppe_thorn = tree("steppe_thorn", "acacia_log", leaf("acacia_leaves"),
                    {"type": M + "forking_trunk_placer", "base_height": 4, "height_rand_a": 1, "height_rand_b": 1},
                    {"type": M + "acacia_foliage_placer", "offset": 0, "radius": 1})

# --- Mixtures --------------------------------------------------------------------------------------------------------

heart_trees = mixed("heartland_trees", M + "oak_bees_0002_leaf_litter",
                    [(great_oak, 0.18), (M + "fancy_oak_bees_002", 0.35), (M + "birch_bees_0002_leaf_litter", 0.22), (M + "fallen_oak_tree", 0.01)])
forest_trees = mixed("forest_trees", M + "oak_leaf_litter",
                     [(great_oak, 0.10), (M + "fancy_oak_leaf_litter", 0.26), (M + "birch_leaf_litter", 0.24), (M + "dark_oak_leaf_litter", 0.22),
                      (M + "fallen_oak_tree", 0.03), (M + "fallen_birch_tree", 0.015)])
highland_trees = mixed("highland_trees", M + "spruce_checked", [(M + "pine_checked", 0.4), (M + "birch_checked", 0.2), (M + "fallen_spruce_tree", 0.03)])
mountain_trees = mixed("mountain_trees", M + "spruce_checked", [(M + "mega_spruce_checked", 0.06), (M + "pine_checked", 0.35), (M + "fallen_spruce_tree", 0.02)])
marsh_trees = mixed("marsh_trees", M + "swamp_oak", [(dead_tree, 0.15), (M + "fallen_oak_tree", 0.05)])
wood_ley = mixed("enchanted_trees", ley_tree, [(M + "super_birch_bees_0002", 0.30), (M + "cherry_checked", 0.10), (M + "dark_oak_leaf_litter", 0.18),
                                               (M + "huge_brown_mushroom", 0.03), (M + "huge_red_mushroom", 0.03)])
blighted_trees = mixed("blighted_trees", charred_tree, [(dead_tree, 0.35), (M + "fallen_oak_tree", 0.04)])

fern = simple("fern", state("fern"))
rock_moss, rock_stone = boulder("mossy_boulder", "mossy_cobblestone"), boulder("stone_boulder", "stone")
rock_andesite, rock_sand = boulder("andesite_boulder", "andesite"), boulder("sandstone_boulder", "sandstone")
rock_black, rock_granite = boulder("basalt_boulder", "smooth_basalt"), boulder("granite_boulder", "granite")
heath = simple("heath", {"type": M + "weighted", "entries": [
    {"data": state("short_grass"), "weight": 9}, {"data": state("fern"), "weight": 5}, {"data": state("bush"), "weight": 4},
    {"data": state("allium"), "weight": 2}]})
steppe_grass = simple("steppe_grass", {"type": M + "weighted", "entries": [
    {"data": state("short_grass"), "weight": 10}, {"data": state("tall_grass", half="lower"), "weight": 3}, {"data": state("bush"), "weight": 1}]})
glade = simple("glade", {"type": M + "weighted", "entries": [
    {"data": state("short_grass"), "weight": 8}, {"data": state("fern"), "weight": 6}, {"data": state("large_fern", half="lower"), "weight": 2},
    {"data": state("azure_bluet"), "weight": 1}, {"data": state("lily_of_the_valley"), "weight": 1}]})

# --- Placed features, in the one order every biome keeps -------------------------------------------------------------

ORES = [M + o for o in ("ore_granite_lower ore_diorite_lower ore_andesite_lower ore_tuff ore_coal_upper ore_coal_lower "
                        "ore_iron_upper ore_iron_middle ore_iron_small ore_gold ore_gold_lower ore_redstone ore_redstone_lower ore_diamond "
                        "ore_diamond_medium ore_diamond_large ore_diamond_buried ore_lapis ore_lapis_buried ore_copper").split()]
# Loose pockets stay well below ground, or they would open holes in walls and bridges.
ORES += [place("deep_" + kind, M + "ore_" + kind, [count(8), {"type": M + "in_square"}, {"type": M + "height_range", "height": {
    "type": M + "uniform", "min_inclusive": {"absolute": 0}, "max_inclusive": {"absolute": 52}}}, {"type": M + "biome"}]) for kind in ("dirt", "gravel")]
BEDS = [M + "disk_sand", M + "disk_clay", M + "disk_gravel"]


def boulders(name, feature, chance):
    return place(name, feature, tree_placement([rarity(chance)], 3, 4))


def noisy(above, below, level=0.1):
    return {"type": M + "noise_threshold_count", "above_noise": above, "below_noise": below, "noise_level": level}


LOCAL = {
    "boulders": boulders("forest_boulders", rock_moss, 5),
    "boulders_heartland": boulders("heartland_boulders", rock_stone, 28),
    "boulders_highland": boulders("highland_boulders", rock_andesite, 3),
    "boulders_steppe": boulders("steppe_boulders", rock_granite, 14),
    "boulders_arid": boulders("arid_boulders", rock_sand, 9),
    "boulders_blighted": boulders("blighted_boulders", rock_black, 5),
}
VEGETATION = {
    "heart_trees": place("heartland_trees", heart_trees, tree_placement([groves(9, -0.32, 90.0)])),
    "heart_lone": place("heartland_lone_trees", great_oak, tree_placement([rarity(7)], 4) + [survives("oak_sapling")]),
    "forest_trees": place("forest_trees", forest_trees, tree_placement([groves(7, 1.35, 70.0)])),
    "highland_trees": place("highland_trees", highland_trees, tree_placement([groves(10, -0.15, 60.0)], 2)),
    "mountain_trees": place("mountain_trees", mountain_trees, tree_placement([groves(9, 0.55, 60.0)], 2)),
    "steppe_trees": place("steppe_trees", steppe_thorn, tree_placement([rarity(9)]) + [survives("acacia_sapling")]),
    "marsh_trees": place("marsh_trees", marsh_trees, [groves(5, 0.6, 50.0), {"type": M + "in_square"},
                         {"type": M + "surface_water_depth_filter", "max_water_depth": 2}, {"type": M + "heightmap", "heightmap": "OCEAN_FLOOR"},
                         wild(3), {"type": M + "biome"}]),
    "tundra_trees": place("tundra_trees", highland_trees, tree_placement([rarity(5)], 2)),
    "enchanted_trees": place("enchanted_trees", wood_ley, tree_placement([groves(6, 1.3, 50.0)])),
    "blighted_trees": place("blighted_trees", blighted_trees, tree_placement([groves(3, 0.7, 40.0)])),
    "coast_trees": place("coast_trees", heart_trees, tree_placement([rarity(6)])),
    "bushes": place("bushes", M + "bush", plant_placement([rarity(3)], 20, 5)),
    "berries": place("berries", M + "berry_bush", plant_placement([rarity(14)], 40, 5, {"type": M + "matching_blocks", "blocks": M + "grass_block", "offset": [0, -1, 0]}, False)),
    "ferns": place("ferns", fern, plant_placement([count(3)], 14, 6)),
    "large_ferns": place("large_ferns", M + "large_fern", plant_placement([rarity(3)], 40, 6, verge=False)),
    "forest_flowers": place("forest_flowers", M + "wildflower", plant_placement([rarity(4)], 40, 6)),
    "meadow_flowers": place("meadow_flowers", M + "flower_plain", plant_placement([noisy(1, 0, 0.0), rarity(2)], 40, 7)),
    "wildflowers": place("wildflowers", M + "wildflower", plant_placement([noisy(2, 0, 0.2)], 24, 6)),
    "marsh_flowers": place("marsh_flowers", M + "flower_swamp", plant_placement([rarity(8)], 30, 6)),
    "tall_grass": place("tall_grass", M + "tall_grass", plant_placement([noisy(2, 0, -0.1)], 26, 6, verge=False)),
    "grass": place("grass", M + "grass", plant_placement([noisy(75, 38, -0.2)])),
    "grass_sparse": place("grass_sparse", M + "grass", plant_placement([count(16)])),
    "heath": place("heath", heath, plant_placement([noisy(70, 30, -0.1)])),
    "steppe_grass": place("steppe_grass", steppe_grass, plant_placement([count(80)])),
    "glade": place("glade", glade, plant_placement([count(70)])),
    "dry_grass": place("dry_grass", M + "dry_grass", plant_placement([noisy(14, 3, 0.0)])),
    "dead_bushes": place("dead_bushes", M + "dead_bush", plant_placement([count(2)])),
    "cactus": place("cactus", M + "cactus", plant_placement([rarity(4)], 8, 7, {"type": M + "would_survive", "state": M + "cactus"}, False)),
    "leaf_litter": place("leaf_litter", M + "leaf_litter", plant_placement([count(2)], 26, 6, {"type": M + "matching_blocks", "blocks": M + "grass_block", "offset": [0, -1, 0]})),
    "mushrooms": place("mushrooms", M + "brown_mushroom", plant_placement([rarity(6)], 12, 5, {"type": M + "would_survive", "state": M + "brown_mushroom"}, False)),
    "reeds": place("reeds", M + "sugar_cane", plant_placement([rarity(2)], 26, 5, near_water("sugar_cane"), False)),
    "marsh_reeds": place("marsh_reeds", M + "sugar_cane", plant_placement([count(4)], 26, 5, near_water("sugar_cane"), False)),
    "fireflies": place("fireflies", M + "firefly_bush", plant_placement([count(2)], 6, 5, near_water("firefly_bush"), False)),
    "ley_fireflies": place("ley_fireflies", M + "firefly_bush", plant_placement([count(3)], 2, 5, None, False)),
    "lilies": M + "patch_waterlily",
    "seagrass": M + "seagrass_river",
    "kelp": M + "kelp_cold",
}
FREEZE = [M + "freeze_top_layer"]

# --- Biomes ----------------------------------------------------------------------------------------------------------

FARM = [("sheep", 12, 4), ("chicken", 8, 4), ("cow", 8, 4), ("pig", 6, 3), ("dynasty:wild_rouncey", 4, 4), ("rabbit", 4, 3)]
WOOD = [("sheep", 4, 3), ("pig", 10, 4), ("wolf", 5, 4), ("fox", 6, 2), ("rabbit", 8, 3)]
HIGH = [("sheep", 14, 4), ("goat", 8, 3), ("rabbit", 6, 3), ("wolf", 3, 3)]


def biome(name, temperature, downfall, sky, animals, local, plants, water="#3a6f8f", fog=None, grass=None, foliage=None, dry=None,
          modifier=None, water_animals=(), fog_end=None):
    effects = {"water_color": water}
    if grass:
        effects["grass_color"] = grass
    if foliage:
        effects["foliage_color"] = foliage
    if dry:
        effects["dry_foliage_color"] = dry
    if modifier:
        effects["grass_color_modifier"] = modifier
    spawns = {"creature": [{"type": t if ":" in t else M + t, "weight": w, "count": n} for t, w, n in animals],
              "ambient": [{"type": M + "bat", "weight": 10, "count": 4}]}
    for category, entries in water_animals:
        spawns[category] = [{"type": M + t, "weight": w, "count": n} for t, w, n in entries]
    attributes = {
        M + "gameplay/natural_mob_spawns": {"modifier": "overlay", "argument": {"spawn_costs": {}, "spawns_by_category": spawns}},
        M + "visual/sky_color": sky}
    if fog:
        attributes[M + "visual/fog_color"] = fog
    unknown = set(plants) - set(VEGETATION)
    assert not unknown, unknown
    steps = [[] for _ in range(11)]
    steps[2] = [v for k, v in LOCAL.items() if k in local]
    steps[6] = ORES + (BEDS[1:2] if name in ("marsh", "blighted") else BEDS)
    steps[8] = [M + "spring_water"]
    steps[9] = [M + "glow_lichen"] + [v for k, v in VEGETATION.items() if k in plants]
    steps[10] = FREEZE
    write(WG / "biome" / f"{name}.json", {
        "has_precipitation": temperature < 1.5, "temperature": temperature, "downfall": downfall, "effects": effects,
        "attributes": attributes, "carvers": [M + "cave", M + "cave_extra_underground"], "features": steps})


FISH = [("water_ambient", [("salmon", 5, 3)]), ("water_creature", [("squid", 2, 2)])]
SEA_FISH = [("water_ambient", [("cod", 12, 5), ("salmon", 4, 3)]), ("water_creature", [("squid", 4, 3), ("dolphin", 1, 2)])]


def main():
    for d in ("biome", "feature", "placed_feature", "world_preset"):
        shutil.rmtree(WG / d, ignore_errors=True)
    # Veins replace plain stone only. Masonry uses every other rock, so no ore ever shows in a wall or a road.
    write(WG.parents[1] / "minecraft/tags/block/stone_ore_replaceables.json", {"replace": True, "values": [M + "stone"]})
    biome("heartland", 0.75, 0.6, "#7fb0f0", FARM, ["boulders_heartland"],
          ["heart_trees", "heart_lone", "bushes", "meadow_flowers", "wildflowers", "tall_grass", "grass", "reeds", "fireflies"],
          grass="#8bb45a", foliage="#6fa044")
    biome("temperate_forest", 0.65, 0.8, "#79a8ea", WOOD, ["boulders"],
          ["forest_trees", "bushes", "berries", "ferns", "large_ferns", "forest_flowers", "grass", "leaf_litter", "mushrooms", "reeds", "fireflies"],
          grass="#6f9c4a", foliage="#578a38")
    biome("highland", 0.32, 0.7, "#86abdf", HIGH, ["boulders_highland"],
          ["highland_trees", "bushes", "berries", "wildflowers", "heath"], grass="#8a9f5e", foliage="#6f8c4c")
    biome("mountain", 0.2, 0.7, "#8fb2e8", HIGH, ["boulders_highland"],
          ["mountain_trees", "ferns", "large_ferns", "grass_sparse"], grass="#7c9a62", foliage="#5f8450")
    biome("steppe", 0.9, 0.3, "#8ab8ee", [("dynasty:wild_courser", 6, 5), ("dynasty:wild_rouncey", 4, 5), ("sheep", 8, 4), ("cow", 6, 4), ("rabbit", 5, 3)], ["boulders_steppe"],
          ["steppe_trees", "bushes", "meadow_flowers", "tall_grass", "steppe_grass", "reeds"], grass="#b9b05a", foliage="#a1a04c")
    biome("marsh", 0.7, 0.95, "#8ba6bd", [("frog", 10, 3), ("sheep", 3, 2), ("pig", 5, 3)], [],
          ["marsh_trees", "bushes", "ferns", "marsh_flowers", "tall_grass", "grass", "mushrooms", "marsh_reeds", "fireflies", "lilies", "seagrass"],
          water="#4f6b52", fog="#b4c2bd", grass="#6e7f45", foliage="#66753b", dry="#7b5334", water_animals=FISH)
    biome("tundra", 0.05, 0.5, "#98b7e6", [("sheep", 6, 3), ("fox", 6, 2), ("rabbit", 8, 3), ("wolf", 5, 4), ("polar_bear", 1, 1)], ["boulders_highland"],
          ["tundra_trees", "berries", "grass_sparse"], water="#3d57a6", grass="#8d9f78")
    biome("arid", 1.7, 0.05, "#8fbdf0", [("rabbit", 8, 2), ("camel", 2, 1), ("dynasty:wild_rouncey", 3, 3)], ["boulders_arid"],
          ["dry_grass", "dead_bushes", "cactus", "reeds"], fog="#e6d3ae", grass="#b7ab63", foliage="#a59b4c")
    biome("enchanted_woods", 0.7, 0.9, "#8c9ef0", [("rabbit", 10, 3), ("fox", 8, 2), ("sheep", 3, 2)], ["boulders"],
          ["enchanted_trees", "ferns", "large_ferns", "forest_flowers", "wildflowers", "glade", "leaf_litter", "mushrooms", "ley_fireflies", "lilies"],
          water="#3fa6b8", fog="#b9c6f2", grass="#5fae7c", foliage="#58a878")
    biome("blighted", 0.6, 0.3, "#8d8790", [("wolf", 3, 3)], ["boulders_blighted"],
          ["blighted_trees", "dry_grass", "dead_bushes"], water="#5a5b52", fog="#8c8683", grass="#7d7a64", foliage="#6d6852", dry="#75685a")
    biome("coast", 0.7, 0.6, "#7fb4f2", [("sheep", 8, 4), ("turtle", 3, 2), ("rabbit", 4, 2)], [],
          ["coast_trees", "bushes", "wildflowers", "tall_grass", "grass", "dry_grass"], grass="#93b165", foliage="#7a9f52")
    biome("ocean", 0.5, 0.5, "#7bb0f2", [], [], ["seagrass", "kelp"], water="#2f6a95", water_animals=SEA_FISH)
    biome("lake", 0.6, 0.6, "#7fb0f0", [], [], ["reeds", "fireflies", "lilies", "seagrass"], water="#39789a", water_animals=FISH)
    biome("river", 0.6, 0.6, "#7fb0f0", [], [], ["reeds", "fireflies", "seagrass"], water="#3d7f9c", grass="#86ae58", foliage="#6b9b45", water_animals=FISH)
    for name, f in features.items():
        write(WG / "feature" / f"{name}.json", f)
    for name, f in placed.items():
        write(WG / "placed_feature" / f"{name}.json", f)
    write(WG / "world_preset" / "campaign.json", {"dimensions": {M + "overworld": {
        "type": M + "overworld",
        "generator": {"type": "dynasty:continent", "biome_source": {"type": "dynasty:continent"},
                      "campaign": {"size": 12288, "kingdoms": 6, "history_years": 100, "difficulty": "standard"}}}}})
    write(ROOT / "tags/block/boulders_rest_on.json", {"values": [
        "#minecraft:dirt", M + "grass_block", M + "moss_block", M + "sand", M + "red_sand", M + "coarse_dirt", M + "gravel", "#minecraft:base_stone_overworld", M + "soul_soil"]})


main()
