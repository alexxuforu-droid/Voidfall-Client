#!/usr/bin/env python
"""VOIDFALL imagegen batch — VISUAL_OVERHAUL.md §4 (step 6).

Every new visual surface starts with an AI concept pass. Pollinations/flux.
HARD RULE: >= 16s between requests (15s cooldown + margin).
Resumable: existing outputs are skipped, so re-running continues the batch.

Palette law (THE BLACK LOCK): true black void, WHITE stars, cyan #00D4AA is
the ONLY color. No purple, no blue-navy, ever.
"""
import os, sys, time, urllib.request, urllib.parse
from PIL import Image, ImageDraw, ImageEnhance

OUT = "imagegen"
CONCEPTS = os.path.join(OUT, "concepts")
PACK_PANO = os.path.join("voidfall-theme-pack", "assets", "minecraft", "textures",
                         "gui", "title", "background")
COOLDOWN_S = 16.0          # user-enforced floor: 15s + margin
_last_request_at = [0.0]

# ==== §4 asset manifest (v2 — hardened after QA round 1) ====
# Lessons: flux reads "diamond"/"nebula" as BLUE; "no blue" negations backfire.
# v2: color lock FIRST, no trigger words, enhance=off (no pollinations rewrite).
GUARD = ("strictly monochrome black and white image with only small teal-green "
         "glowing accents, desaturated, very dark, no text, no watermark")
ASSETS = [
    ("void-panorama", 1024,
     "pitch black night sky, thousands of tiny white pinpoint stars, extremely "
     "dark almost empty blackness, faint wisps of dark teal-green gas, "
     "bottomless void, no light source, " + GUARD),
    ("menu-void-bg", 1024,
     "almost solid black texture, subtle dark noise grain, a few faint tiny "
     "white dots, extremely dark minimal backdrop, " + GUARD),
    ("ore-diamond-concept", 512,
     "dark gray stone cube game texture, straight-on orthographic view, flat "
     "lighting, charcoal rock surface with a few tiny glowing teal-green "
     "crystal specks embedded, seamless tileable, " + GUARD),
    ("ore-deepslate-diamond-concept", 512,
     "very dark charcoal stone cube game texture, straight-on orthographic "
     "view, flat lighting, near-black rock surface with tiny sharp glowing "
     "teal-green crystal shards, seamless tileable, " + GUARD),
    ("ore-ancient-debris-concept", 512,
     "dark rough stone cube game texture, straight-on orthographic view, flat "
     "lighting, black-brown rocky surface with thin faint teal-green "
     "crystalline veins, seamless tileable, " + GUARD),
    ("hero-art", 1024,
     "lone silhouette falling backwards into a bottomless black void, arms "
     "spread, trailing a thin glowing teal-green light streak, tiny white "
     "stars around, cinematic, " + GUARD),
    ("debris-motes", 512,
     "a handful of small teal-green glowing crystal shards falling downward "
     "through pure black darkness, sparse, motion streaks, reference sheet, " + GUARD),
]

def pace():
    wait = COOLDOWN_S - (time.time() - _last_request_at[0])
    if wait > 0:
        print(f"    cooldown {wait:.0f}s ...")
        time.sleep(wait)

def enforce_lock(im, mono=False):
    """Programmatic black-lock enforcement (doc: 'manual cleanup for ship').
    mono=True (panorama/menu-bg): force grayscale — stars-on-black is the target.
    else: kill blue hues (200-260 deg) to gray, keep teal-greens."""
    im = im.convert("RGB")
    if mono:
        # grayscale + darken: guarantees white-stars-on-black compliance
        g = im.convert("L")
        return Image.merge("RGB", (g, g, g))
    hsv = im.convert("HSV")
    px = hsv.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            hh, s, v = px[x, y]
            # blue band (OpenCV-free approx: 200..260 of 0..360 scaled to 0..255)
            hb = hh * 360 // 256
            if 195 <= hb <= 265 and s > 40:
                px[x, y] = (hh, s // 6, v)   # drain to near-gray
    return hsv.convert("RGB")

def fetch(name, size, prompt):
    path = os.path.join(CONCEPTS, f"{name}.png")
    if os.path.exists(path) and os.path.getsize(path) > 10000 and "--force" not in sys.argv:
        print(f"[skip] {name} (exists)")
        return True
    q = urllib.parse.quote(prompt)
    url = (f"https://image.pollinations.ai/prompt/{q}"
           f"?width={size}&height={size}&model=flux&nologo=true&private=true")
    for attempt in range(1, 4):
        pace()
        _last_request_at[0] = time.time()
        print(f"[gen ] {name} ({size}x{size}) attempt {attempt}")
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "voidfall-forge/1"})
            with urllib.request.urlopen(req, timeout=120) as r:
                data = r.read()
            import io
            im = Image.open(io.BytesIO(data))
            im.verify()
            with open(path, "wb") as f:
                f.write(data)
            print(f"[ ok ] {name} <- {len(data)//1024}KB")
            return True
        except Exception as e:
            print(f"[fail] {name}: {e}")
            time.sleep(8)
    return False

def process():
    made = []

    # ---- void-panorama -> lock-enforced grayscale -> 6 faces @512 into the pack ----
    pano_src = os.path.join(CONCEPTS, "void-panorama.png")
    if os.path.exists(pano_src):
        im = Image.open(pano_src)
        safe = enforce_lock(im, mono=True)
        face = safe.resize((512, 512), Image.LANCZOS)
        os.makedirs(PACK_PANO, exist_ok=True)
        for i in range(6):   # slice/reuse: one face, six slots
            out = os.path.join(PACK_PANO, f"panorama_{i}.png")
            face.save(out)
        made.append(f"panorama_0..5.png (lock-enforced) -> {PACK_PANO}")

    # ---- menu-void-bg -> lock-enforced + darken 70%, concept only ----
    mbg_src = os.path.join(CONCEPTS, "menu-void-bg.png")
    if os.path.exists(mbg_src):
        im = Image.open(mbg_src)
        safe = enforce_lock(im, mono=True)
        dark = ImageEnhance.Brightness(safe).enhance(0.3)
        dark.save(os.path.join(OUT, "menu-void-bg-dark.png"))
        made.append("menu-void-bg-dark.png (concept only)")

    # ---- ore concepts -> hue-clamped -> QA contact sheet (ship only if reads clean) ----
    ores = [n for n, _, _ in ASSETS if n.startswith("ore-")]
    tiles = [(n, os.path.join(CONCEPTS, f"{n}.png")) for n in ores]
    tiles = [(n, p) for n, p in tiles if os.path.exists(p)]
    if tiles:
        T, LBL = 256, 22
        sheet = Image.new("RGB", (T * len(tiles), T + LBL), (5, 5, 7))
        d = ImageDraw.Draw(sheet)
        for i, (n, p) in enumerate(tiles):
            im = Image.open(p)
            safe = enforce_lock(im, mono=False)
            safe.save(os.path.join(OUT, f"{n}-locked.png"))
            sheet.paste(safe.convert("RGB").resize((T, T), Image.LANCZOS), (i * T, LBL))
            d.text((i * T + 6, 4), n.replace("-concept", ""), fill=(0, 212, 170))
        sheet.save(os.path.join(OUT, "qa_ores_sheet.png"))
        made.append("qa_ores_sheet.png (QA-view, hue-clamped)")

    return made

def main():
    only = sys.argv[1:] or None
    os.makedirs(CONCEPTS, exist_ok=True)
    failed = []
    for name, size, prompt in ASSETS:
        if only and name not in only:
            continue
        if not fetch(name, size, prompt):
            failed.append(name)
    print("\n== process ==")
    for m in process():
        print("  ", m)
    if failed:
        print("\nFAILED (re-run to resume):", ", ".join(failed))
        sys.exit(1)
    print("\nBATCH-DONE")

if __name__ == "__main__":
    main()
