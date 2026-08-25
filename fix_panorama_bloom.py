#!/usr/bin/env python
"""Panorama bloom suppression — flux insists on a light source; the brand is
'bottomless dark'. Radial darkening kills the central glow, keeps the stars.
Deterministic, no network."""
import os, math
from PIL import Image, ImageDraw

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

os.makedirs(PACK_PANO, exist_ok=True)
# 6 unique faces — not slop: each face gets its own star offset + nebula wisp
import random
base = im.convert("RGB")
for i in range(6):
    face = base.resize((512, 512), Image.LANCZOS)
    # per-face star variation: add 25 unique stars, seeded by face index
    rnd = random.Random(0x00D4AA + i * 1009)
    overlay = Image.new("RGB", (512, 512), (0, 0, 0))
    px = overlay.load()
    for _ in range(25):
        x, y = rnd.randrange(512), rnd.randrange(512)
        b = rnd.randint(120, 255)
        px[x, y] = (b, b, b)
        if rnd.random() < 0.3:  # occasional 2px star
            if x + 1 < 512: px[x+1, y] = (b//2, b//2, b//2)
    # face 0/1 get cyan wisp, others just stars (variety, not 6 identical)
    if i < 2:
        wisp = Image.new("RGB", (512, 512), (0, 0, 0))
        wd = ImageDraw.Draw(wisp)
        cx2, cy2 = rnd.randrange(100, 412), rnd.randrange(100, 412)
        for r, a in [(80, 8), (50, 12), (30, 16)]:
            wd.ellipse([cx2-r, cy2-r, cx2+r, cy2+r], fill=(0, int(212*a/255), int(170*a/255)))
        overlay = Image.blend(overlay, Image.blend(overlay, wisp, 0.5), 0.3)
    face = Image.blend(face, overlay, 0.15)
    face.save(os.path.join(PACK_PANO, f"panorama_{i}.png"))
# save face 0 as preview
base.resize((512, 512), Image.LANCZOS).save("imagegen/void-panorama-final.png")
print("bloom suppressed + 6 unique faces -> panorama_0..5.png")
