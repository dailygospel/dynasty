#!/usr/bin/env python3
"""Builds a language nobody speaks, to see in the game what has been forgotten: every text of DYNASTY is English with marks over
its letters, and a third longer, as many languages are. Whatever still reads as plain English is not translated anywhere.

    ./gradlew :dynasty-mod:test --tests '*LanguageTest'      # writes dynasty-mod/build/words/en_us.json
    python3 tools/lang/pseudo.py <folder of the game> [share by which texts grow, 0.3]

Writes the resource pack `dynasty-pseudo` and switches it and its language on in options.txt.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MARKED = str.maketrans("ACEGINOSUYZaceginosuyz", "ÅÇÉĞÎÑÖŠÛÝŽåçéğîñöšûýž")
KEEP = re.compile(r"(%(?:\d+\$)?[sd]|%%|\n|\{[a-z0-9_]+\})")


def strange(text, more):
    parts = [p if KEEP.fullmatch(p) else p.translate(MARKED) for p in KEEP.split(text)]
    letters = sum(c.isalpha() for p in parts if not KEEP.fullmatch(p) for c in p)
    # Added as words, so that it can be broken into lines like any other text.
    extra = round(letters * more)
    return "".join(parts) + "".join(" " + "~" * min(5, extra - i) for i in range(0, extra, 6))


def main():
    game, more = Path(sys.argv[1]), float(sys.argv[2]) if len(sys.argv) > 2 else 0.3
    words = json.loads((ROOT / "dynasty-mod/build/words/en_us.json").read_text())
    pack = game / "resourcepacks/dynasty-pseudo"
    (pack / "assets/dynasty/lang").mkdir(parents=True, exist_ok=True)
    (pack / "assets/dynasty/lang/xx_dy.json").write_text(json.dumps({k: strange(v, more) for k, v in words.items()}, ensure_ascii=False, indent=1))
    (pack / "pack.mcmeta").write_text(json.dumps({"pack": {"description": "DYNASTY in a language nobody speaks", "min_format": [104, 0], "max_format": [104, 99]},
                                                  "language": {"xx_dy": {"name": "Pseudo", "region": "DYNASTY", "bidirectional": False}}}))
    options = game / "options.txt"
    kept = [x for x in options.read_text().splitlines() if not x.startswith(("lang:", "resourcePacks:"))] if options.exists() else []
    options.write_text("\n".join(kept + ["lang:xx_dy", 'resourcePacks:["vanilla","fabric","file/dynasty-pseudo"]']) + "\n")
    print(len(words), "texts")


if __name__ == "__main__":
    main()
