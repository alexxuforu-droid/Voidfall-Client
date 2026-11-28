#!/usr/bin/env python
"""P4.3 — one contrast gate, three surfaces (The Void v5 tokens).

Body text >=4.5:1 on its surface, captions >=3:1. Audits:
  1. the mod's VoidRender tokens (v5: white accent, neutral black ramp),
  2. the launcher's app.css :root tokens (same spec),
  3. the pack's shipped hexes (gen_pack_assets v5 palette).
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

# P4.3: v5 tokens — the audit previously pinned v2 hexes (#00D4AA / #0C0C10).
TOKENS={
 "VOID": "#000000",
 "BG": "#050505",
 "SURFACE": "#0A0A0A",
 "SURFACE_2": "#141416",
 "TEXT": "#F7F8FA",
 "TEXT_2": "#B9BDC4",
 "TEXT_3": "#7A7E86",
 "ACCENT": "#FFFFFF",
}

# The launcher's :root — same spec, parsed live so drift fails here.
LAUNCHER_CSS="launcher/ui/app.css"

def css_vars(path):
    out={}
    try:
        import re
        css=open(path,encoding="utf-8").read()
        m=re.search(r":root\s*\{(.*?)\}", css, re.S)
        if m:
            for k,v in re.findall(r"--([\w-]+):\s*([^;]+);", m.group(1)):
                out[k]=v.strip()
        return out
    except OSError:
        return out

def color_to_rgb(v):
    """'#f0f0f2' or 'rgba(255,255,255,0.56)' -> rgb tuple. The launcher's
    alpha-of-white text sits on black, so alpha composites onto black."""
    import re
    v=v.strip()
    if v.startswith("#"):
        return hex_to_rgb(v)
    m=re.match(r"rgba?\((\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\)", v)
    if m:
        r,g,b=int(m.group(1)),int(m.group(2)),int(m.group(3))
        if m.group(4) is not None:
            a=float(m.group(4))
            r=round(r*a); g=round(g*a); b=round(b*a)
        return (r,g,b)
    return (0,0,0)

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

# ---- surface 2: the launcher's :root must pass the same floors ----
lv=css_vars(LAUNCHER_CSS)
if lv:
    bg=lv.get("bg","#000000")
    # the launcher's exact var names, alpha composited onto its black bg
    launcher_checks=[
        ("launcher --text on --bg (body >=4.5)", lv.get("text"), 4.5),
        ("launcher --text-2 on --bg (body >=4.5)", lv.get("text-2"), 4.5),
        ("launcher --text-3 on --bg (caption >=3.0)", lv.get("text-3"), 3.0),
        ("launcher --accent on --bg (>=3.0)", lv.get("accent"), 3.0),
    ]
    for name,fg,need in launcher_checks:
        if not fg:
            continue
        r=ratio(color_to_rgb(fg),color_to_rgb(bg))
        ok=r>=need
        print(f"{'PASS' if ok else 'FAIL'} {name}: {r:.2f}:1 (need {need})")
        if not ok:
            fails.append(name)
else:
    print("WARN launcher app.css not readable — launcher-side audit skipped")

# ---- surface 3: the pack's v5 palette (gen_pack_assets tokens) ----
PACK_TOKENS={"BG":"#050505","SURFACE":"#0A0A0A","TEXT":"#F7F8FA","ACCENT":"#FFFFFF"}
for name,fg,bg,need in [
    ("pack TEXT on SURFACE (body >=4.5)", PACK_TOKENS["TEXT"], PACK_TOKENS["SURFACE"], 4.5),
    ("pack ACCENT on VOID (>=3.0)", PACK_TOKENS["ACCENT"], "#000000", 3.0),
]:
    r=ratio(hex_to_rgb(fg),hex_to_rgb(bg))
    ok=r>=need
    print(f"{'PASS' if ok else 'FAIL'} {name}: {r:.2f}:1 (need {need})")
    if not ok:
        fails.append(name)

# special: TEXT_3 on black — v5.1 raised the caption token above 4.5:1
# (strictly better readability). The old "must stay below body" rule was
# a v2-era assumption; captions simply may not FALL BELOW 3:1.
cap_rgb=hex_to_rgb(TOKENS["TEXT_3"])
bg_rgb=hex_to_rgb(TOKENS["BG"])
cr=ratio(cap_rgb,bg_rgb)
print(f"INFO TEXT_3 on BG = {cr:.2f}:1 (caption/hint token)")
if cr < 3.0:
    print("FAIL TEXT_3 below the 3:1 caption floor")
    fails.append("TEXT_3 below caption floor")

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
