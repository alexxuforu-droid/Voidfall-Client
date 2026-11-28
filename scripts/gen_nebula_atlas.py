#!/usr/bin/env python
"""P4.2 (THE VOID) — 512² black + white-star atlases.

The menu backdrop is the launcher's night sky: pure black sheets with
static white stars placed at the EXACT coordinates of the launcher's
`app.css body::before` (18 far stars) and `body::after` (6 near stars).
One identity, three renderers: launcher CSS, in-game atlas, pack panorama.

Generates two 512² PNGs (side-by-side atlas 1024×512 is assembled by the
existing draw path): nebula_0 = far stars, nebula_1 = near stars, both
white-on-transparent so the in-game black shows through.
"""
import os
from PIL import Image, ImageDraw

SIZE = 512
OUT_DIR = "src/main/resources/assets/voidclient/textures/gui"
os.makedirs(OUT_DIR, exist_ok=True)

# ---- the launcher's exact stars (app.css body::before / ::after) ----
# (x%, y%, alpha 0..255). Coordinates are percentage-of-viewport; the
# atlas maps them to percentage-of-texture so any draw scale matches.
FAR_STARS = [
    (7, 12, .38), (19, 84, .22), (26, 33, .30), (33, 61, .16),
    (41, 8,  .24), (48, 47, .14), (57, 76, .30), (63, 15, .18),
    (71, 52, .26), (78, 88, .20), (84, 24, .34), (91, 67, .16),
    (95, 41, .28), (12, 55, .18), (37, 92, .24), (55, 6,  .20),
    (66, 95, .22), (88, 9,  .30),
]
NEAR_STARS = [
    (14, 26, .50), (44, 71, .44), (69, 37, .48), (87, 78, .42),
    (29, 8,  .40), (76, 90, .46),
]


def sheet(stars, near):
    """One 512² transparent sheet with the given white stars."""
    im = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for (xp, yp, a) in stars:
        x = round(xp / 100 * (SIZE - 1))
        y = round(yp / 100 * (SIZE - 1))
        alpha = int(a * 255)
        if near:
            # the launcher's near stars: 1px core + faint 2px halo
            d.point((x, y), fill=(255, 255, 255, alpha))
            for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                d.point((x + dx, y + dy), fill=(255, 255, 255, alpha // 3))
        else:
            # far stars: single faint white pixels
            d.point((x, y), fill=(255, 255, 255, alpha))
    return im


for idx, (stars, near) in enumerate([(FAR_STARS, False), (NEAR_STARS, True)]):
    out = sheet(stars, near)
    path = os.path.join(OUT_DIR, f"nebula_{idx}.png")
    out.save(path)
    print(f"wrote {path} ({len(stars)} stars, {'near' if near else 'far'})")

# the combined atlas the draw path binds (1024×512: far | near)
atlas = Image.new("RGBA", (SIZE * 2, SIZE), (0, 0, 0, 0))
atlas.paste(sheet(FAR_STARS, False), (0, 0))
atlas.paste(sheet(NEAR_STARS, True), (SIZE, 0))
atlas_path = os.path.join(OUT_DIR, "nebula_atlas.png")
atlas.save(atlas_path)
print(f"wrote {atlas_path} (atlas: far|near)")
