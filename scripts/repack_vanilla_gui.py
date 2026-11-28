#!/usr/bin/env python
"""5.1.0 VOIDFORGE — recolor the REAL vanilla 1.21.1 GUI textures.

The hand-drawn v5 pack redrew inventory/chest/horse/chat layouts with
guessed slot coordinates — menus rendered with slots in wrong places.
This script fixes it the safe way: extract the actual vanilla textures
from the loom-cached client jar and RECOLOR them to The Void palette,
pixel-for-pixel. Layouts are vanilla's own — slots land exactly right.

Recolor rules (The Void identity):
  - Gray/panel pixels   -> neutral black ramp (0A0A0A / 141416 / 1D1D21)
  - Light text/edge px  -> keep white-ish, desaturated
  - Colored accent px   -> white (the only accent)
  - Fully transparent   -> untouched

Usage: python scripts/repack_vanilla_gui.py
"""
import os, sys, zipfile
from PIL import Image

# The loom-cached vanilla client jar (1.21.1).
CANDIDATE_JARS = [
    os.path.expanduser("~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar"),
    os.path.expanduser("~/.gradle/caches/fabric-loom/1.21.1/minecraft-merged.jar"),
]
PACK = "voidfall-theme-pack/assets/minecraft/textures"

# The GUI surfaces to recolor (container layouts + recipe book + menu bg).
# Paths are relative to assets/minecraft/textures/ in the vanilla jar.
TARGETS = [
    "gui/container/inventory.png",
    "gui/container/generic_54.png",
    "gui/container/horse.png",
    "gui/container/hopper.png",
    "gui/container/dispenser.png",
    "gui/container/furnace.png",
    "gui/container/blast_furnace.png",
    "gui/container/smoker.png",
    "gui/container/crafter.png",
    "gui/container/crafting_table.png",
    "gui/container/anvil.png",
    "gui/container/beacon.png",
    "gui/container/brewing_stand.png",
    "gui/container/enchanting_table.png",
    "gui/container/villager.png",
    "gui/container/loom.png",
    "gui/container/cartography_table.png",
    "gui/container/stonecutter.png",
    "gui/container/grindstone.png",
    "gui/container/smithing.png",
    "gui/container/shulker_box.png",
    "gui/container/gamemode_switcher.png",
    "gui/recipe_book.png",
    "gui/menu_background.png",
    "gui/book.png",
    "gui/hud/heart.png",
    "gui/hud/food.png",
    "gui/sprites/icon/new_badge.png",
]

# The Void ramp (ARGB): darkest -> panel -> raised -> line.
RAMP = [
    (0x05, 0x05, 0x05),   # near-void
    (0x0A, 0x0A, 0x0A),   # panel
    (0x14, 0x14, 0x16),   # raised
    (0x1D, 0x1D, 0x21),   # popover
    (0x26, 0x26, 0x2B),   # line
    (0x3A, 0x3A, 0x40),   # strong line
]


def find_jar():
    for c in CANDIDATE_JARS:
        if os.path.exists(c):
            return c
    sys.exit("FAIL: no loom-cached vanilla jar found (run a gradle build first)")


def luminance(rgb):
    return (rgb[0] * 299 + rgb[1] * 587 + rgb[2] * 114) / 1000


def recolor(px):
    """Map one RGBA pixel to The Void palette. Alpha preserved."""
    r, g, b, a = px
    if a == 0:
        return px
    lum = luminance((r, g, b))
    sat = max(r, g, b) - min(r, g, b)

    if sat > 24:
        # Colored pixel (vanilla's blue/gray tints): desaturate toward
        # neutral, keep its lightness band -> reads as the white accent.
        gray = int(lum)
        # Bright colored pixels (text edges, selection) -> white family.
        if gray > 160:
            v = min(255, gray + 40)
            return (v, v, v, a)
        # Dark colored (panel tints) -> neutral dark of same band.
        idx = int((gray / 255) * (len(RAMP) - 1))
        return (*RAMP[min(idx, len(RAMP) - 1)], a)

    # Neutral pixel: remap luminance onto the Void ramp so every panel
    # shade snaps to the identity scale (kills vanilla's blue-gray cast).
    if lum < 12:
        return (*RAMP[0], a)
    if lum < 40:
        return (*RAMP[1], a)
    if lum < 80:
        return (*RAMP[2], a)
    if lum < 120:
        return (*RAMP[3], a)
    if lum < 160:
        return (*RAMP[4], a)
    if lum < 200:
        return (*RAMP[5], a)
    # Bright slots/highlights: white family, alpha preserved.
    v = int(lum)
    return (min(255, v + 12), min(255, v + 12), min(255, v + 14), a)


def main():
    jar = find_jar()
    written = 0
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        for target in TARGETS:
            in_jar = "assets/minecraft/textures/" + target
            if in_jar not in names:
                print(f"SKIP {target} (not in jar)")
                continue
            raw = z.read(in_jar)
            img = Image.open(__import__("io").BytesIO(raw)).convert("RGBA")
            out_img = Image.new("RGBA", img.size)
            src = img.load()
            dst = out_img.load()
            for y in range(img.size[1]):
                for x in range(img.size[0]):
                    dst[x, y] = recolor(src[x, y])
            out_path = os.path.join(PACK, target)
            os.makedirs(os.path.dirname(out_path), exist_ok=True)
            out_img.save(out_path)
            written += 1
            print(f"recolored {target} ({img.size[0]}x{img.size[1]})")
    print(f"\nDONE: {written} vanilla surfaces recolored into {PACK}")
    return 0 if written else 1


if __name__ == "__main__":
    sys.exit(main())
