"""Writes what the same building can be made of: other stone, timber, plaster, roofing and cloth.

The templates are drawn once, in grey stone, dark oak, white plaster and slate. A look swaps blocks for others of the same
shape while a building is put up, so every town has colours of its own and no two houses in a row need match. Which
looks a people favours is in ``PEOPLES``; a name that is listed twice is picked twice as often.

    python3 tools/structures/looks.py
"""
import json
from pathlib import Path

OUT = Path("dynasty-terrain/src/main/resources/data/dynasty/blueprints/looks.json")
WOODS = ("{}_planks", "{}_log", "{}_wood", "stripped_{}_log", "stripped_{}_wood", "{}_stairs", "{}_slab", "{}_fence", "{}_fence_gate", "{}_door", "{}_trapdoor",
         "{}_pressure_plate", "{}_button")


def stone(bricks, bricks_shape, cracked, mossy, chiseled, rough, rough_shape, smooth, polished, polished_shape, pillar=None):
    """``*_shape`` is what the names of stairs, slabs and walls begin with."""
    out = {"stone_bricks": bricks, "cracked_stone_bricks": cracked, "mossy_stone_bricks": mossy, "chiseled_stone_bricks": chiseled,
           "cobblestone": rough, "mossy_cobblestone": rough, "andesite": smooth, "polished_andesite": polished, "mossy_cobblestone_wall": rough_shape + "_wall"}
    for shape in ("stairs", "slab", "wall"):
        out["stone_brick_" + shape] = f"{bricks_shape}_{shape}"
        out["cobblestone_" + shape] = f"{rough_shape}_{shape}"
    for shape in ("stairs", "slab"):
        out["polished_andesite_" + shape] = f"{polished_shape}_{shape}"
    return out


def timber(dark, light):
    out = {}
    for shape in WOODS:
        if dark != "dark_oak":
            out[shape.format("dark_oak")] = shape.format(dark)
        if light != "spruce":
            out[shape.format("spruce")] = shape.format(light)
    return out


def roof(block, shape):
    out = {}
    for old, old_shape in (("deepslate_tiles", "deepslate_tile"), ("bricks", "brick")):
        out[old] = block
        out[old_shape + "_stairs"] = shape + "_stairs"
        out[old_shape + "_slab"] = shape + "_slab"
    return {k: v for k, v in out.items() if k != v}


def cloth(one, two):
    """Awnings, blankets, hangings and flags in a town's own colours."""
    out = {}
    for old, new in (("blue", one), ("red", one), ("green", two), ("yellow", two)):
        for shape in ("wool", "wool_slab", "wool_stairs", "bed"):
            if old != new:
                out[f"{old}_{shape}"] = f"{new}_{shape}"
    return out


LOOKS = {
    "stone": {
        "grey": {},
        "brick": stone("bricks", "brick", "bricks", "bricks", "chiseled_stone_bricks", "cobblestone", "cobblestone", "bricks", "polished_andesite", "polished_andesite"),
        "tuff": stone("tuff_bricks", "tuff_brick", "polished_tuff", "tuff_bricks", "chiseled_tuff_bricks", "tuff", "tuff", "polished_tuff", "polished_tuff", "polished_tuff"),
        "dark": stone("deepslate_bricks", "deepslate_brick", "cracked_deepslate_bricks", "deepslate_bricks", "chiseled_deepslate", "cobbled_deepslate",
                      "cobbled_deepslate", "polished_deepslate", "polished_deepslate", "polished_deepslate"),
        "pale": stone("polished_calcite_bricks", "polished_calcite_brick", "polished_calcite_bricks", "polished_calcite_bricks", "polished_calcite", "calcite",
                      "calcite", "polished_calcite", "polished_calcite", "polished_calcite"),
        "sand": stone("cut_sandstone", "sandstone", "smooth_sandstone", "cut_sandstone", "chiseled_sandstone", "sandstone", "sandstone", "smooth_sandstone",
                      "smooth_sandstone", "smooth_sandstone"),
        "mud": stone("mud_bricks", "mud_brick", "packed_mud", "mud_bricks", "chiseled_sandstone", "mud_bricks", "mud_brick", "packed_mud",
                     "smooth_sandstone", "smooth_sandstone"),
    },
    "timber": {
        "dark": {},
        "spruce": timber("spruce", "spruce"),
        "oak": timber("oak", "oak"),
        "mangrove": timber("mangrove", "mangrove"),
        "pale": timber("pale_oak", "pale_oak"),
        "acacia": timber("acacia", "acacia"),
    },
    "wall": {
        "white": {},
        "ochre": {"dynasty:plaster": "dynasty:ochre_plaster"},
        "rose": {"dynasty:plaster": "dynasty:rose_plaster"},
        "sage": {"dynasty:plaster": "dynasty:sage_plaster"},
        "blue": {"dynasty:plaster": "dynasty:blue_plaster"},
        "brick": {"dynasty:plaster": "bricks"},
        "mud": {"dynasty:plaster": "mud_bricks"},
        "wood": {"dynasty:plaster": "stripped_spruce_wood"},
    },
    "roof": {
        "drawn": {},
        "slate": roof("deepslate_tiles", "deepslate_tile"),
        "tile": roof("bricks", "brick"),
        "crimson": roof("red_nether_bricks", "red_nether_brick"),
        "shingle": roof("spruce_planks", "spruce"),
        "mud": roof("mud_bricks", "mud_brick"),
        "copper": roof("waxed_oxidized_cut_copper", "waxed_oxidized_cut_copper"),
        "glazed": roof("dark_prismarine", "dark_prismarine"),
        "thatch": roof("dynasty:thatch", "dynasty:thatch"),
    },
    "cloth": {
        "drawn": {},
        "blue_white": cloth("blue", "white"),
        "red_yellow": cloth("red", "yellow"),
        "green_white": cloth("green", "white"),
        "black_orange": cloth("black", "orange"),
        "purple_yellow": cloth("purple", "yellow"),
        "cyan_red": cloth("cyan", "red"),
    },
}

# What a town builds with. ``roof`` is for houses; churches and halls take ``crest``.
PEOPLES = {
    "ostrane": {"stone": "grey grey brick tuff pale", "timber": "dark dark spruce oak", "wall": "white white ochre rose sage blue", "roof": "slate tile tile crimson shingle drawn",
                "crest": "slate slate copper tile", "cloth": "blue_white red_yellow drawn"},
    "vaelmark": {"stone": "grey dark tuff", "timber": "spruce spruce dark", "wall": "wood wood white blue", "roof": "shingle shingle slate thatch",
                 "crest": "slate shingle", "cloth": "blue_white cyan_red"},
    "sarith": {"stone": "sand mud", "timber": "acacia oak mangrove", "wall": "ochre ochre mud rose white", "roof": "mud mud tile",
               "crest": "glazed copper tile", "cloth": "purple_yellow cyan_red black_orange"},
    "druhmar": {"stone": "tuff grey", "timber": "mangrove spruce dark", "wall": "sage sage wood ochre", "roof": "shingle thatch shingle",
                "crest": "shingle copper", "cloth": "green_white"},
    "celestine": {"stone": "pale pale grey", "timber": "pale dark", "wall": "blue white white", "roof": "glazed slate copper",
                  "crest": "copper glazed", "cloth": "purple_yellow blue_white"},
    "grael": {"stone": "dark dark brick", "timber": "dark mangrove", "wall": "rose brick white ochre", "roof": "crimson crimson slate",
              "crest": "slate crimson", "cloth": "black_orange red_yellow"},
}


def main():
    data = {"looks": LOOKS, "peoples": {k: {p: v.split() for p, v in s.items()} for k, s in PEOPLES.items()}}
    for people, style in data["peoples"].items():
        for part, names in style.items():
            unknown = set(names) - set(LOOKS["roof" if part == "crest" else part])
            if unknown:
                raise ValueError(f"{people} wants {part} {unknown}")
    OUT.write_text(json.dumps(data, indent=1) + "\n")


if __name__ == "__main__":
    main()
