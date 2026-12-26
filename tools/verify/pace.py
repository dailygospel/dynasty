#!/usr/bin/env python3
"""Says where the thread that draws spends a picture of a battle, from the stacks that the scene `pace` of the tour `battle` writes.

    python3 tools/verify/pace.py dynasty-mod/build/run/clientGameTest [deepest]

Milliseconds are those of the machine it ran on: compare runs on one machine, and leave out the graphics driver, which on a
machine without a graphics card does the card's work.
"""
import re
import sys
from collections import Counter
from pathlib import Path

GROUPS = [
    ("people", r"PersonMesh\.|Flag\.draw"), ("horses", r"HorseRenderer"), ("weapons in hands", r"ItemFeature|ItemStackRenderState|ItemRenderer|ItemModel"),
    ("poses and states", r"extractRenderState|extractEntity|Onlooker|Cloth\.|Skeleton\."), ("effects", r"Particle|Motes|Glow|Trail\.|Fleck|Clash"),
    ("culling of entities", r"[Cc]ulling|shouldRender"), ("entities, anything else", r"Entit|submit|FeatureRender|SubmitNode"), ("ticks", r"ClientLevel\.tick|Minecraft\.tick\b"),
    ("interface", r"Gui\b|Hud|GuiRenderer"),
]


def main():
    run = Path(sys.argv[1])
    for name in sorted(p.stem[5:] for p in run.glob("pace-*.txt")):
        lines = (run / f"pace-{name}.txt").read_text().splitlines()
        ms, stacks = float(lines[0]), [(int(n), s) for n, s in (x.split(" ", 1) for x in lines[1:] if " " in x)]
        total = sum(n for n, _ in stacks)
        by, leaf = Counter(), Counter()
        for n, s in stacks:
            top = s.split(";")
            driver = bool(re.match(r"(GL\w*C?|JNI|EGL|GL)\.", top[0])) or "SwapBuffers" in top[0]
            waits = bool(re.match(r"(Unsafe\.park|Object\.wait|Thread\.sleep)", top[0]))
            group = "waiting" if waits else "graphics driver" if driver else next((g for g, r in GROUPS if re.search(r, s)), "world and the rest")
            shadow = "shadow" if re.search(r"ShadowRenderer", s) else "main"
            by[(group, shadow)] += n
            leaf[(shadow, " < ".join(top[:4]))] += n
        print(f"{name}: {ms:.1f} ms a picture")
        for g in sorted({g for g, _ in by}, key=lambda g: -by[(g, "main")] - by[(g, "shadow")]):
            print(f"  {g:26s} {ms * by[(g, 'main')] / total:7.2f} + {ms * by[(g, 'shadow')] / total:6.2f} for shadows")
        for (p, s), n in leaf.most_common(int(sys.argv[2]) if len(sys.argv) > 2 else 0):
            print(f"    {ms * n / total:6.2f} {p:6s} {s}")


if __name__ == "__main__":
    main()
