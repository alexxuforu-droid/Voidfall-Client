#!/usr/bin/env python
"""Panorama bloom suppression — flux insists on a light source; the brand is
'bottomless dark'. Radial darkening kills the central glow, keeps the stars.
Deterministic, no network."""
import os, math
from PIL import Image

SRC = "imagegen/concepts/void-panorama.png"
PACK_PANO = os.path.join("voidfall-theme-pack", "assets", "minecraft", "textures",
                         "gui", "title", "background")

im = Image.open(SRC).convert("L")
w, h = im.size
px = im.load()
cx, cy = w / 2, h / 2
sigma = (w / 2) * 0.42       # bloom radius guess
strength = 0.88              # how much of the glow to eat at center

for y in range(h):
    for x in range(w):
        v = px[x, y]
        r2 = ((x - cx) ** 2 + (y - cy) ** 2) / (2 * sigma * sigma)
        damp = 1.0 - strength * math.exp(-r2)
        px[x, y] = int(v * damp)

face = im.convert("RGB").resize((512, 512), Image.LANCZOS)
os.makedirs(PACK_PANO, exist_ok=True)
for i in range(6):
    face.save(os.path.join(PACK_PANO, f"panorama_{i}.png"))
face.save("imagegen/void-panorama-final.png")
print("bloom suppressed -> panorama_0..5.png + imagegen/void-panorama-final.png")
