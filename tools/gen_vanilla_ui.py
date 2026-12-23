#!/usr/bin/env python3
"""Redraws the parts of Minecraft's own interface a DYNASTY player still meets: options, hotbar, tooltips, inventory.

    python3 tools/gen_vanilla_ui.py

Every picture is drawn from scratch in DYNASTY's oak, iron and parchment; only names and sizes follow Minecraft's.
"""
import json
import random
from pathlib import Path

from PIL import Image

from gen_ui import GOLD, IRON, OAK, boards, ring, rivet, shade

ROOT = Path("dynasty-mod/src/main/resources/assets/minecraft")
GUI = ROOT / "textures/gui"
DARK = (28, 21, 16)
PAPER = (222, 204, 166)
CLEAR = (0, 0, 0, 0)


def full(c, a=255):
    return tuple(c) + (a,)


def save(name, im, border=None):
    path = GUI / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)
    if border is not None:
        path.with_name(path.name + ".mcmeta").write_text(json.dumps(
            {"gui": {"scaling": {"type": "nine_slice", "width": im.width, "height": im.height, "border": border}}}, indent=2) + "\n")


def button(w, h, base, metal, rivets=True):
    im = boards(w, h, base, 3)
    ring(im, 0, full(IRON[0]), full(IRON[0]))
    ring(im, 1, full(metal[2]), full(metal[1]))
    ring(im, 2, full(shade(base, 0.55)), full(shade(base, 1.25)))
    if rivets and w > 30:
        for x in (3, w - 5):
            for y in (4, h - 6):
                rivet(im, x, y, metal)
    return im


def sunken(w, h, metal, fill=DARK):
    im = Image.new("RGBA", (w, h), full(fill))
    ring(im, 0, full(IRON[0]), full(IRON[0]))
    ring(im, 1, full(metal[1]), full(metal[2]))
    return im


def stamp(im, rows, x, y, colours):
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c != ".":
                im.putpixel((x + i, y + j), full(colours[c]))


TICK = [".......gG", "......gGg", ".....gGg.", "g...gGg..", "Gg.gGg...", ".GgGg....", "..Gg.....", "...g....."]
LOCK = ["..####..", ".#....#.", ".#....#.", "########", "#gggggg#", "#gg##gg#", "#gg##gg#", "#gggggg#", "########"]
OPEN = ["..####..", ".#....#.", ".#......", "########", "#gggggg#", "#gg##gg#", "#gg##gg#", "#gggggg#", "########"]
CROSS = ["w....w", ".w..w.", "..ww..", "..ww..", ".w..w.", "w....w"]
INKS = {"g": GOLD[1], "G": GOLD[3], "#": IRON[0], "w": (232, 220, 192)}


def widgets():
    lit = shade(OAK, 1.28)
    for name, base, metal in (("button", OAK, IRON), ("button_highlighted", lit, GOLD), ("button_disabled", (44, 40, 37), [shade(c, 0.7) for c in IRON])):
        save(f"sprites/widget/{name}", button(200, 20, base, metal), 6)
        save(f"sprites/widget/realms_{name}", button(200, 20, base, metal), 6)
        small = "" if name == "button" else name[6:]
        for kind, rows in (("locked", LOCK), ("unlocked", OPEN)):
            im = button(20, 20, base, metal)
            stamp(im, rows, 6, 5, INKS)
            save(f"sprites/widget/{kind}_button{small}", im)
    for name, metal in (("", IRON), ("_highlighted", GOLD)):
        save(f"sprites/widget/slider{name}", sunken(200, 20, metal), 4)
        save(f"sprites/widget/text_field{name}", sunken(200, 20, metal), 4)
        im = Image.new("RGBA", (8, 20), full(metal[1]))
        ring(im, 0, full(IRON[0]), full(IRON[0]))
        ring(im, 1, full(metal[3]), full(metal[0]))
        for y in (7, 9, 11):
            for x in (3, 4):
                im.putpixel((x, y), full(metal[0]))
        save(f"sprites/widget/slider_handle{name}", im, 2)
        for ticked in (False, True):
            im = sunken(20, 20, metal)
            if ticked:
                stamp(im, TICK, 5, 6, INKS)
            save(f"sprites/widget/checkbox{'_selected' if ticked else ''}{name}", im)
        im = button(14, 14, (112, 34, 30) if not name else (150, 46, 40), metal, False)
        stamp(im, CROSS, 4, 4, INKS)
        save(f"sprites/widget/cross_button{name}", im)
        for chosen in (False, True):
            base = shade(OAK, (1.35 if chosen else 0.72) * (1.15 if name else 1))
            im = boards(130, 24, base, 6)
            ring(im, 0, full(IRON[0]), full(IRON[0]))
            ring(im, 1, full((GOLD if chosen or name else IRON)[2]), full((GOLD if chosen or name else IRON)[1]))
            if chosen:
                for x in range(1, 129):
                    for y in (22, 23):
                        im.putpixel((x, y), full(shade(base, 0.95)))
            save(f"sprites/widget/tab{'_selected' if chosen else ''}{name}", im, {"left": 3, "top": 3, "right": 3, "bottom": 2})
        for kind in ("forward", "backward"):
            im = Image.new("RGBA", (23, 13), CLEAR)
            c = GOLD if name else [shade(g, 0.72) for g in GOLD]
            for x in range(18):
                for y in range(5, 8):
                    im.putpixel((x + 1, y), full(c[1 if y == 7 else 2]))
            for k in range(7):
                for y in range(6 - k, 7 + k):
                    im.putpixel((21 - k, y), full(c[3 if y < 6 else 2]))
            save(f"sprites/widget/page_{kind}{name}", im if kind == "forward" else im.transpose(Image.FLIP_LEFT_RIGHT))
        im = button(20, 18, OAK if not name else lit, metal, False)
        stamp(im, ["wwww.wwww", "w##ww##ww", "wwwwwwwww", "w##ww##ww", "wwwwwwwww", "gggg.gggg"], 5, 6, INKS)
        save(f"sprites/recipe_book/button{name}", im)
    im = Image.new("RGBA", (6, 32), full(IRON[2]))
    ring(im, 0, full(IRON[0]), full(IRON[0]))
    ring(im, 1, full(IRON[3]), full(IRON[1]))
    save("sprites/widget/scroller", im, 2)
    im = Image.new("RGBA", (6, 32), full(DARK))
    save("sprites/widget/scroller_background", im, 1)


def hud():
    im = Image.new("RGBA", (182, 22), full((24, 18, 14), 225))
    ring(im, 0, full(IRON[0]), full(IRON[0]))
    ring(im, 1, full(IRON[2]), full(IRON[1]))
    for i in range(1, 9):
        x = 20 * i
        for y in range(2, 20):
            im.putpixel((x, y), full(IRON[1]))
            im.putpixel((x + 1, y), full(IRON[0]))
    for i in range(9):
        for y in range(3, 19):
            for x in range(16):
                k = 1 + 0.55 * (1 - abs(x - 7.5) / 8) * (1 - abs(y - 10.5) / 9)
                im.putpixel((3 + 20 * i + x, y), full(shade((32, 24, 18), k), 215))
    for x in (1, 179):
        for y in (1, 19):
            rivet(im, x, y, GOLD)
    save("sprites/hud/hotbar", im)
    im = Image.new("RGBA", (24, 23), CLEAR)
    ring(im, 0, full(GOLD[0]), full(GOLD[0]))
    ring(im, 1, full(GOLD[3]), full(GOLD[2]))
    ring(im, 2, full(GOLD[1]), full(GOLD[0]))
    for x, y in ((0, 0), (23, 0), (0, 22), (23, 22)):
        im.putpixel((x, y), CLEAR)
    save("sprites/hud/hotbar_selection", im)
    for side, x0 in (("left", 0), ("right", 7)):
        im = Image.new("RGBA", (29, 24), CLEAR)
        slot = Image.new("RGBA", (22, 22), full((30, 23, 17), 225))
        ring(slot, 0, full(IRON[0]), full(IRON[0]))
        ring(slot, 1, full(IRON[2]), full(IRON[1]))
        for x in (1, 19):
            for y in (1, 19):
                rivet(slot, x, y, GOLD)
        im.paste(slot, (x0, 1))
        save(f"sprites/hud/hotbar_offhand_{side}", im)


def tooltip():
    im = Image.new("RGBA", (100, 100), CLEAR)
    for y in range(6, 94):
        for x in range(6, 94):
            im.putpixel((x, y), full((26, 19, 14), 244))
    save("sprites/tooltip/background", im, 9)
    im = Image.new("RGBA", (100, 100), CLEAR)
    ring(im, 6, full((14, 10, 8)), full((14, 10, 8)))
    ring(im, 7, full(GOLD[2]), full(GOLD[1]))
    for x in (6, 92):
        for y in (6, 92):
            rivet(im, x, y, GOLD)
    save("sprites/tooltip/frame", im, 10)
    for name, h in (("system", 64), ("now_playing", 32), ("advancement", 32), ("recipe", 32), ("tutorial", 32)):
        im = boards(160, h, (46, 33, 24), 9)
        ring(im, 0, full(IRON[0]), full(IRON[0]))
        ring(im, 1, full(GOLD[2]), full(GOLD[1]))
        save(f"sprites/toast/{name}", im, 6)


def backgrounds():
    def tile(name, c, a, n=16):
        save(name, Image.new("RGBA", (n, n), full(c, a)))

    tile("menu_background", (20, 12, 10), 150)
    tile("inworld_menu_background", (18, 12, 8), 165)
    tile("menu_list_background", (12, 8, 6), 120)
    tile("inworld_menu_list_background", (12, 8, 6), 120)
    tile("tab_header_background", (14, 9, 7), 215)
    for name in ("header_separator", "footer_separator", "inworld_header_separator", "inworld_footer_separator"):
        im = Image.new("RGBA", (32, 2), full(GOLD[1]))
        for x in range(32):
            im.putpixel((x, 1 if "header" in name else 0), full(GOLD[0]))
        save(name, im)


def paper(w, h):
    r = random.Random(w * 1000 + h)
    cells = [[r.uniform(-1, 1) for _ in range(w // 14 + 3)] for _ in range(h // 14 + 3)]
    im = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            i, j, fx, fy = x // 14, y // 14, x % 14 / 14, y % 14 / 14
            v = (cells[j][i] * (1 - fx) + cells[j][i + 1] * fx) * (1 - fy) + (cells[j + 1][i] * (1 - fx) + cells[j + 1][i + 1] * fx) * fy
            edge = min(x, y, w - 1 - x, h - 1 - y)
            im.putpixel((x, y), full(shade(PAPER, 1 + 0.03 * v + r.uniform(-0.01, 0.01) - 0.2 * max(0, (9 - edge) / 9) ** 2)))
    ring(im, 0, full(IRON[0]), full(IRON[0]))
    ring(im, 1, full(GOLD[2]), full(GOLD[1]))
    ring(im, 2, full(GOLD[0]), full(GOLD[0]))
    return im


def slot(im, x, y, size=18):
    """A sunken place; the item goes one pixel in from here."""
    for j in range(size):
        for i in range(size):
            edge = i in (0, size - 1) or j in (0, size - 1)
            c = (GOLD[0] if i + j < size else GOLD[1]) if edge else shade((150, 124, 88), 0.84 + 0.2 * (i + j) / (2 * size))
            im.putpixel((x + i, y + j), full(c))


def pack(im, y):
    for row in range(3):
        for col in range(9):
            slot(im, 7 + 18 * col, y + 18 * row)
    for col in range(9):
        slot(im, 7 + 18 * col, y + 58)


def arrow(im, x, y, w=22, h=15):
    c = shade(PAPER, 0.62)
    for i in range(w - 8):
        for j in range(h // 2 - 1, h // 2 + 2):
            im.putpixel((x + i, y + j), full(c))
    for k in range(8):
        for j in range(h // 2 - k, h // 2 + k + 1):
            if 0 <= j < h:
                im.putpixel((x + w - 1 - k, y + j), full(c))


def sheet(name, im):
    page = Image.new("RGBA", (256, 256), CLEAR)
    page.paste(im, (0, 0))
    save(f"container/{name}", page)


def containers():
    im = paper(176, 166)
    pack(im, 83)
    for i in range(4):
        slot(im, 7, 7 + 18 * i)
    slot(im, 76, 61)
    for i in range(2):
        for j in range(2):
            slot(im, 97 + 18 * i, 17 + 18 * j)
    slot(im, 153, 27)
    arrow(im, 135, 29, 16, 13)
    for y in range(7, 79):
        for x in range(25, 76):
            edge = x in (25, 75) or y in (7, 78)
            im.putpixel((x, y), full(GOLD[1] if edge else shade((44, 33, 25), 1.25 - 0.4 * (y - 7) / 72)))
    sheet("inventory", im)

    im = paper(176, 222)
    for row in range(6):
        for col in range(9):
            slot(im, 7 + 18 * col, 17 + 18 * row)
    pack(im, 139)
    # Minecraft puts smaller chests together from the top rows and everything below 126.
    sheet("generic_54", im)

    im = paper(176, 166)
    pack(im, 83)
    for i in range(3):
        for j in range(3):
            slot(im, 29 + 18 * i, 16 + 18 * j)
    slot(im, 119, 30, 26)
    arrow(im, 90, 35)
    sheet("crafting_table", im)

    im = paper(176, 166)
    pack(im, 83)
    slot(im, 55, 16)
    slot(im, 55, 52)
    slot(im, 111, 30, 26)
    arrow(im, 79, 35)
    for k in range(7):
        for x in range(57 + k, 71 - k):
            im.putpixel((x, 49 - k), full(shade(PAPER, 0.7)))
    sheet("furnace", im)

    im = Image.new("RGBA", (18, 18))
    slot(im, 0, 0)
    save("sprites/container/slot", im)
    for name, a in (("back", 60), ("front", 45)):
        im = Image.new("RGBA", (24, 24), CLEAR)
        for y in range(4, 20):
            for x in range(4, 20):
                edge = x in (4, 19) or y in (4, 19)
                im.putpixel((x, y), full(GOLD[3], 230 if edge and name == "front" else a))
        save(f"sprites/container/slot_highlight_{name}", im)


def letters():
    """The body type becomes the letters of the whole game."""
    font = json.loads((ROOT.parent / "dynasty/font/bold.json").read_text())
    font["providers"] = [p for p in font["providers"] if p["type"] != "reference"]
    path = ROOT / "font/default.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(font, indent=2) + "\n")


if __name__ == "__main__":
    widgets()
    hud()
    tooltip()
    backgrounds()
    containers()
    letters()
