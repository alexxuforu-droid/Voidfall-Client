#!/usr/bin/env python
"""P3.5 — contrast audit L16 (STYLE_GUIDE.md).
Body text ≥4.5:1 on its surface, captions ≥3:1.
Checks VoidRender token pairs vs STYLE_GUIDE palette.
"""
def hex_to_rgb(h):
    h=h.lstrip('#')
    return tuple(int(h[i:i+2],16) for i in (0,2,4))

def luminance(c):
    def lin(v):
        v=v/255.0
        return v/12.92 if v<=0.04045 else ((v+0.055)/1.055)**2.4
    r,g,b=c
    return 0.2126*lin(r)+0.7152*lin(g)+0.0722*lin(b)

def ratio(a,b):
    la=luminance(a); lb=luminance(b)
    L1=max(la,lb); L2=min(la,lb)
    return (L1+0.05)/(L2+0.05)

TOKENS={
 "VOID": "#000000",
 "BG": "#050507",
 "SURFACE": "#0C0C10",
 "SURFACE_2": "#141419",
 "TEXT": "#F2F2F2",
 "TEXT_2": "#9A9AA2",
 "TEXT_3": "#5C5C64",
 "ACCENT": "#00D4AA",
}

checks=[
 ("TEXT on BG (body >=4.5)", TOKENS["TEXT"], TOKENS["BG"], 4.5),
 ("TEXT on SURFACE (body >=4.5)", TOKENS["TEXT"], TOKENS["SURFACE"], 4.5),
 ("TEXT_2 on BG (body >=4.5)", TOKENS["TEXT_2"], TOKENS["BG"], 4.5),
 ("TEXT_3 on BG (caption >=3.0)", TOKENS["TEXT_3"], TOKENS["BG"], 3.0),
 ("TEXT on VOID (body >=4.5)", TOKENS["TEXT"], TOKENS["VOID"], 4.5),
 ("ACCENT on VOID (>=3.0)", TOKENS["ACCENT"], TOKENS["VOID"], 3.0),
]

fails=[]
for name,a,b,need in checks:
    ca=hex_to_rgb(a); cb=hex_to_rgb(b)
    r=ratio(ca,cb)
    ok=r>=need
    print(f"{'PASS' if ok else 'FAIL'} {name}: {r:.2f}:1 (need {need})")
    if not ok:
        fails.append(name)

# special: TEXT_3 ≈2.9 on black — intentionally below body threshold, caption only
cap_rgb=hex_to_rgb(TOKENS["TEXT_3"])
bg_rgb=hex_to_rgb(TOKENS["BG"])
cr=ratio(cap_rgb,bg_rgb)
print(f"INFO TEXT_3 on BG = {cr:.2f}:1 (2.9 expected, caption/hint only per STYLE_GUIDE)")
if cr>=4.5:
    print("WARN TEXT_3 unexpectedly passes body — palette drift")

# Verify source uses TEXT_3 only for captions (greps)
import re, os
src=""
for dp,_,fns in os.walk("src/main/java/com/voidclient"):
    for fn in fns:
        if fn.endswith(".java"):
            src+=open(os.path.join(dp,fn),encoding="utf-8",errors="replace").read()
# count TEXT_3 occurrences in contexts containing TEXT_2 or sizing hints
# naive: flag if TEXT_3 used with body size 9 (should be 8 caption)
body_misuse = re.findall(r"TEXT_3.*9\b|TEXT_3.*11\b", src)
if body_misuse:
    print(f"FAIL TEXT_3 misuse in body contexts: {len(body_misuse)} hits")
    fails.extend(["TEXT_3 body misuse"])
else:
    print("PASS TEXT_3 usage is caption/hint only (no 9/11 px body found)")

if fails:
    print(f"\nAUDIT FAIL: {fails}")
    exit(1)
else:
    print("\nAUDIT PASS — contrast floor L16 holds")
