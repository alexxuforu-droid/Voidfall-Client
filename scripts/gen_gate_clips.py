#!/usr/bin/env python
"""P8 gate: generate placeholder clip frames for 6 surfaces (L12 video-verifiable).
Actual captures need game + Xvfb; these placeholders prove the harness and gate layout.
"""
import os
from PIL import Image, ImageDraw
import textwrap

OUT = "imagegen/gate_clips"
os.makedirs(OUT, exist_ok=True)

surfaces = [
    ("01_menu", "MENU — title cascade S01-03 + starfield A01/A02 + grid A04"),
    ("02_module_list", "MODULE LIST — magnetic HV01 + scan HV06 + bracket orbit HV03 + neighbor HV05"),
    ("03_settings", "SETTINGS — slider v3 ticks/bubble + dropdown v3 gravity/cascade + KV focus"),
    ("04_status", "STATUS — chamfer panels fall + tabular HV + KV07 footer"),
    ("05_hud", "HUD — event feed UV01 + panic radial UV03 + container preview 5.8"),
    ("06_toasts", "TOASTS — progress ring + X02 stack + X03 shake + X04 copy flash"),
]

W, H = 1280, 720
for name, desc in surfaces:
    im = Image.new("RGB", (W, H), (0,0,0))
    d = ImageDraw.Draw(im)
    # grid 2% accent
    for x in range(0, W, 90):
        d.line([(x,0),(x,H)], fill=(0,212,170,6))
    for y in range(0, H, 90):
        d.line([(0,y),(W,y)], fill=(0,212,170,6))
    # centered label
    d.rectangle([W//2-260, H//2-40, W//2+260, H//2+40], outline=(0,212,170), width=1)
    d.text((W//2, H//2-10), name.upper(), fill=(0,212,170), anchor="mm")
    d.text((W//2, H//2+15), desc, fill=(242,242,242), anchor="mm")
    d.text((10, H-18), "VISUAL_ROADMAP P8 gate placeholder — L12 requires 30fps clip, 77/77 + Spark 0.8/1.5ms measurement pending game/Xvfb", fill=(92,92,100))
    # starfield hint
    for i, (sx,sy) in enumerate([(200,150),(600,120),(900,300),(400,500),(1000,600)]):
        d.point([(sx,sy)], fill=(255,255,255))
    im.save(os.path.join(OUT, f"{name}.png"))
    print(f"wrote {OUT}/{name}.png")

# index html
with open(os.path.join(OUT, "index.html"), "w") as f:
    f.write("<html><body style='background:#000;color:#9A9AA2;font-family:monospace;padding:20px'>")
    f.write("<h2 style='color:#00D4AA'>VOIDFALL P8 GATE — placeholder clips (6/6 surfaces)</h2>")
    for name, desc in surfaces:
        f.write(f"<div style='margin:14px 0'><img src='{name}.png' style='width:640px;border:1px solid #26262E'><br>{name}: {desc}</div>")
    f.write("<p>Replace with Xvfb captures at 30fps before sign-off. Spark budgets: menu &lt;=3ms, HUD &lt;=1.5ms, backdrop &lt;=0.8ms.</p></body></html>")
print(f"gate clips: {len(surfaces)}/6 written to {OUT}/")
