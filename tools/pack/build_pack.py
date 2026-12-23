#!/usr/bin/env python3
"""Builds the ready-to-play modpack (.mrpack for the Modrinth App and Prism Launcher).

    ./gradlew :dynasty-mod:jar
    python3 tools/pack/build_pack.py --shaders Velumbra-Shaders-v1.0.0.zip --materials Velumbra-Materials-1.0.0.zip out.mrpack

Mods are linked from Modrinth, never copied into the pack. tools/pack/lock.json pins the exact files; --update looks for
newer ones. The shader pack and its textures are handed in, because they do not live in this repository.
"""
import argparse
import hashlib
import json
import re
import sys
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
LOCK = HERE / "lock.json"
API = "https://api.modrinth.com/v2"
AGENT = {"User-Agent": "dynasty-pack-builder"}


def ask(path, **query):
    url = f"{API}/{path}" + (f"?{urllib.parse.urlencode(query)}" if query else "")
    with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=60) as r:
        return json.load(r)


def update(wanted):
    game = wanted["minecraft"]
    files, ids, needs = [], {}, []
    for mod in wanted["mods"]:
        found = ask(f"project/{mod['slug']}/version", loaders='["fabric"]', game_versions=json.dumps([game]))
        if not found:
            sys.exit(f"{mod['slug']} has no version for Minecraft {game}")
        version = next((v for v in found if v["version_type"] == "release"), found[0])
        file = next((f for f in version["files"] if f["primary"]), version["files"][0])
        ids[version["project_id"]] = mod["slug"]
        needs += [(mod["slug"], d["project_id"]) for d in version["dependencies"] if d["dependency_type"] == "required"]
        files.append({"slug": mod["slug"], "version": version["version_number"], "license": ask(f"project/{mod['slug']}")["license"]["id"],
                      "file": file["filename"], "url": file["url"], "size": file["size"],
                      "hashes": {k: file["hashes"][k] for k in ("sha1", "sha512")}})
        print(f"{mod['slug']}: {version['version_number']} ({version['version_type']})")
    missing = sorted({f"{a} needs {b}" for a, b in needs if b not in ids})
    if missing:
        sys.exit("missing: " + ", ".join(missing))
    LOCK.write_text(json.dumps({"minecraft": game, "files": files}, indent=2) + "\n")


def dynasty():
    """The jar with DYNASTY's modules inside."""
    jars = [j for j in (ROOT / "dynasty-mod/build/libs").glob("dynasty-*.jar") if not re.search(r"-(sources|javadoc|dev)\.jar$", j.name)]
    if len(jars) != 1:
        sys.exit(f"expected one DYNASTY jar in dynasty-mod/build/libs, found {len(jars)}: run ./gradlew :dynasty-mod:jar")
    return jars[0]


def build(args):
    lock = json.loads(LOCK.read_text())
    catalog = (ROOT / "gradle/libs.versions.toml").read_text()
    loader = re.search(r'^fabric-loader = "(.+)"', catalog, re.M).group(1)
    game = re.search(r'^minecraft = "(.+)"', catalog, re.M).group(1)
    if game != lock["minecraft"]:
        sys.exit(f"the mods are for Minecraft {lock['minecraft']}, the game for {game}: change mods.json and use --update")
    jar = dynasty()
    index = {
        "formatVersion": 1, "game": "minecraft", "versionId": args.version, "name": "DYNASTY",
        "summary": "A medieval fantasy RPG built on Minecraft",
        "files": [{"path": f"mods/{f['file']}", "hashes": f["hashes"], "env": {"client": "required", "server": "optional"},
                   "downloads": [f["url"]], "fileSize": f["size"]} for f in lock["files"]],
        "dependencies": {"minecraft": game, "fabric-loader": loader},
    }
    out = Path(args.out)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("modrinth.index.json", json.dumps(index, indent=2))
        z.write(jar, f"overrides/mods/{jar.name}")
        for path in sorted((HERE / "overrides").rglob("*")):
            if path.is_file():
                text = path.read_text().replace("@SHADERS@", Path(args.shaders).name).replace("@MATERIALS@", Path(args.materials).name)
                name = path.relative_to(HERE).as_posix().replace("velumbra.txt", Path(args.shaders).name + ".txt")
                z.writestr(name, text)
        z.write(args.shaders, f"overrides/shaderpacks/{Path(args.shaders).name}")
        z.write(args.materials, f"overrides/resourcepacks/{Path(args.materials).name}")
    print(f"{out}: {len(index['files'])} linked mods, {out.stat().st_size / 1e6:.1f} MB, sha256 {hashlib.sha256(out.read_bytes()).hexdigest()[:16]}")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--update", action="store_true", help="look for newer versions of the mods and pin them")
    p.add_argument("--shaders")
    p.add_argument("--materials")
    p.add_argument("--version", default="0.0.1")
    p.add_argument("out", nargs="?")
    args = p.parse_args()
    if args.update:
        update(json.loads((HERE / "mods.json").read_text()))
    if args.out:
        if not (args.shaders and args.materials):
            p.error("--shaders and --materials are needed")
        build(args)


if __name__ == "__main__":
    main()
