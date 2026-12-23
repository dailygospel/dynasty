#!/usr/bin/env python3
"""Pictures of the armour in the inventory, taken of the very pieces that people wear, and the item models that show them.

    python3 tools/art/gear_icons.py [preview.png]
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import wardrobe as W  # noqa: E402
from figure import draw  # noqa: E402
from model import dump  # noqa: E402
from weapons import OUT, graded  # noqa: E402

KINDS = ("padded", "leather", "mail", "plate")
SIZE, FINE = 64, 6
KEY = (255, 0, 255)
CLOTH = {"skin": "fair", "hair": "chestnut", "eyes": "eyes_blue", "a": "woad", "b": "soot", "c": "linen", "d": "hide"}
HIP, WRIST = 11.5, 13.0


def lit(faces, corners, helmet):
    """Leaves out what is below the hem, and the hands."""
    if helmet:
        return faces
    keep = []
    for f in faces:
        c = corners[list(f.v)]
        if c[:, 1].mean() > HIP and not (abs(c[:, 0].mean()) > 4 and c[:, 1].mean() < WRIST):
            keep.append(f)
    return keep


def shot(job):
    name, helmet = job
    m, corners, picture, dye = W.bake(name)[0]
    look = W.S.dyed(picture, dye, {k: W.RAMPS[CLOTH[k]] for k in W.S.SLOTS})
    big = SIZE * FINE
    kept = lit(m.faces, corners, helmet)
    ys = corners[[i for f in kept for i in f.v]][:, 1]
    xs = corners[[i for f in kept for i in f.v]][:, 0]
    zoom = big / (max(ys.max() - ys.min(), (xs.max() - xs.min()) * 1.02) + 1.6)
    im = np.asarray(draw([(corners, kept, look)], (big, big), -28, 10, zoom, (0, (ys.max() + ys.min()) / 2, 0), back=KEY).convert("RGB"), float)
    alpha = (np.abs(im - KEY).sum(-1) > 6).astype(float)
    # Premultiplied, so that nothing of the background is left at the rim.
    cut = lambda a: a.reshape(SIZE, FINE, SIZE, FINE, -1).mean((1, 3))  # noqa: E731
    a = cut(alpha[..., None])
    rgb = cut(im * alpha[..., None]) / np.maximum(a, 1e-6)
    solid = (a > 0.4) * 255.0
    return Image.fromarray(np.concatenate([np.clip(rgb * 1.08, 0, 255) * (solid > 0), solid], -1).round().astype(np.uint8), "RGBA")


def main():
    jobs = [(f"{'hat' if helmet else 'outfit'}/gear_{make}{kind}", helmet) for kind in KINDS for helmet in (False, True) for make in ("", "fine_")]
    with ProcessPoolExecutor(4) as pool:
        shots = list(pool.map(shot, jobs))
    for (name, helmet), im in zip(jobs, shots):
        make = "_rich" if "fine_" in name else ""
        item = name.split("gear_")[1].replace("fine_", "") + ("_helmet" if helmet else "_armour")
        im.save(OUT / f"textures/item/{item}{make}.png")
        dump(OUT / f"models/item/{item}{make}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dynasty:item/{item}{make}"}})
        if not make:
            part = lambda m: {"type": "minecraft:model", "model": f"dynasty:item/{item}{m}"}  # noqa: E731
            # On somebody's head it is part of their clothes, and the picture of it must not float there too.
            dump(OUT / f"items/{item}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context", "fallback": graded(part(""), part("_rich")),
                                                        "cases": [{"when": "head", "model": {"type": "minecraft:empty"}}]}})
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (8 * 200, 2 * 200), (139, 139, 139, 255))
        for i, im in enumerate(shots):
            sheet.alpha_composite(im.resize((192, 192), Image.NEAREST), (i % 8 * 200 + 4, i // 8 * 200 + 4))
        sheet.save(sys.argv[1])
    print(f"{len(shots)} pictures of armour")


if __name__ == "__main__":
    main()
