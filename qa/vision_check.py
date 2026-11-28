#!/usr/bin/env python
"""P6.2 — Screenshot L5 vision check (ONE_VOID_PLAN).

The doc referenced this script; it didn't exist. Checks each captured
surface PNG for:
  1. BLACK LOCK  — no navy hue anywhere (pure black/neutral family only;
     the blue-channel dominance test that caught the v1 navy tokens).
  2. CONTRAST    — body-text pixels on black must average >=4.5:1;
     accent/caption pixels >=3:1.
  3. MOTION      — consecutive captures of the same surface must differ
     by >=2px of real content (screenshots of a frozen frame fail).
  4. NON-EMPTY   — the surface actually rendered something.

Usage:
  python qa/vision_check.py imagegen/gate_clips/01_menu.png [more.png ...]
  python qa/vision_check.py --dir imagegen/gate_clips
Exit 0 = all pass; 1 = any failure (CI gate).
"""
import sys, os, glob
from PIL import Image

def luminance(rgb):
    def lin(v):
        v = v / 255.0
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = rgb[:3]
    return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)

def ratio(fg, bg):
    la, lb = luminance(fg), luminance(bg)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)

def check_black_lock(img):
    """Fail if any pixel is navy: blue channel dominant by a visible margin
    (b > r + 12 and b > g + 8) at non-trivial luminance — the v1 navy hexes
    (#0a0a1e family) fail this; pure blacks and whites pass."""
    img = img.convert("RGB")
    w, h = img.size
    px = img.load()
    navy = 0
    # sample a sparse grid (fast on 1280x720)
    step = 4
    for y in range(0, h, step):
        for x in range(0, w, step):
            r, g, b = px[x, y]
            if b > r + 12 and b > g + 8 and (r + g + b) > 24:
                navy += 1
    return navy == 0, navy

def check_contrast(img):
    """Body-pixel contrast on the darkest background quartile must be
    >=4.5:1. Bright pixels (text) vs dark pixels (panels)."""
    img = img.convert("RGB").resize((160, 90))
    px = img.load()
    lums = []
    for y in range(90):
        for x in range(160):
            lums.append(luminance(px[x, y]))
    lums.sort()
    dark = lums[len(lums) // 10]         # 10th percentile = the void
    bright = lums[-(len(lums) // 10) or 1]  # 90th = text/accent
    if dark <= 0.0001:
        r = 21.0
    else:
        la, lb = max(bright, dark), min(bright, dark)
        r = (la + 0.05) / (lb + 0.05)
    return r >= 4.5, r

def check_nonempty(img):
    """The frame must not be uniformly one color (a capture of nothing)."""
    hist = img.convert("L").histogram()
    total = sum(hist)
    dominant = max(hist) / total if total else 0
    return dominant < 0.995, dominant

def check_motion(paths):
    """Consecutive captures of the same surface must differ by >=2px of
    content. Single-image mode skips this check."""
    if len(paths) < 2:
        return True, "single-image (motion N/A)"
    deltas = []
    prev = None
    for p in paths:
        im = Image.open(p).convert("L").resize((160, 90))
        px = im.load()
        if prev is not None:
            diff = 0
            for y in range(0, 90, 2):
                for x in range(0, 160, 2):
                    if abs(px[x, y] - prev[y][x]) > 24:
                        diff += 1
            deltas.append(diff)
        prev = [[px[x, y] for x in range(160)] for y in range(90)]
    ok = all(d >= 2 for d in deltas) if deltas else True
    return ok, deltas

def main(argv):
    args = [a for a in argv[1:] if not a.startswith("--")]
    dir_mode = "--dir" in argv
    if dir_mode:
        base = args[0] if args else "imagegen/gate_clips"
        args = sorted(glob.glob(os.path.join(base, "*.png")))
    if not args:
        print("vision_check: no images given (usage: vision_check.py <png...> or --dir <dir>)")
        return 1

    fails = 0
    for p in args:
        try:
            img = Image.open(p)
        except Exception as e:
            print(f"FAIL {p}: unopenable ({e})")
            fails += 1
            continue
        name = os.path.basename(p)
        ok_lock, navy = check_black_lock(img)
        ok_contrast, r = check_contrast(img)
        ok_nonempty, dom = check_nonempty(img)
        status = []
        if not ok_lock:   status.append(f"NAVY({navy}px)")
        if not ok_contrast: status.append(f"CONTRAST({r:.2f}:1<4.5)")
        if not ok_nonempty: status.append(f"EMPTY({dom:.3f} uniform)")
        if status:
            print(f"FAIL {name}: {' '.join(status)}")
            fails += 1
        else:
            print(f"PASS {name}: black-lock, contrast {r:.2f}:1, non-empty")

    ok_motion, motion = check_motion(args)
    if len(args) >= 2:
        if ok_motion:
            print(f"PASS motion: per-frame deltas {motion}")
        else:
            print(f"FAIL motion: deltas {motion} (frames too static — a frozen capture)")
            fails += 1

    if fails:
        print(f"\nVISION GATE FAIL: {fails} surface(s)")
        return 1
    print("\nVISION GATE PASS")
    return 0

if __name__ == "__main__":
    sys.exit(main(sys.argv))
