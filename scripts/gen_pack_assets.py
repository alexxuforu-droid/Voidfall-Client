#!/usr/bin/env python
"""VOIDFALL — Deep Void Terminal asset forge v2.
Full vanilla HUD theming: hearts, food, armor, crosshair, XP bar, hotbar
selector, widget buttons (nine-slice safe), blaze rod -> Voidfall Wand,
pack logo (glowing diamond motif per menu-hero.png reference).

Palette-locked to THEME.md v2.1 (BLACK LOCK). Deterministic. Forward-slash-safe
zip via build_zip() (PowerShell Compress-Archive backslash bug killed).

VERSIONING — semver in pack.version (source of truth), stamped into the pack:
  major: MC target / pack_format change, breaking pack layout
  minor: shipped visual-overhaul pass / new assets (VISUAL_OVERHAUL.md §7)
  patch: art + palette fixes
Usage:
  python gen_pack_assets.py                        # forge at current version
  python gen_pack_assets.py --bump minor --note "black lock flip"
  python gen_pack_assets.py --set 3.0.0 --note "mc 1.21.9"
"""
from PIL import Image, ImageDraw
import argparse, os, json, re, sys, time, zipfile, random, shutil

# ==== THEME.md v2.1 BLACK LOCK tokens (neutral monochrome darks) ====
VOID      = (0x00,0x00,0x00,255)
BG        = (0x05,0x05,0x07,255)
SURFACE   = (0x0C,0x0C,0x10,255)
SURFACE_2 = (0x14,0x14,0x19,255)
LINE      = (0x26,0x26,0x2E,255)
ACCENT    = (0x00,0xD4,0xAA,255)
ACCENT_HI = (0xB8,0xFF,0xF2,255)
ACCENT_DIM= (0x00,0x80,0x6A,255)
TEXT_3    = (0x5C,0x5C,0x64,255)
# semantic HUD colors (readability first, voidfall shading second)
HP        = (0xFF,0x3B,0x5C,255)   # ERROR red — hearts must read as danger
HP_DARK   = (0x7A,0x1D,0x2E,255)
HP_HI     = (0xFF,0xB8,0xC4,255)
FOOD      = (0xFF,0xB3,0x00,255)   # WARN amber
FOOD_DARK = (0x6B,0x4A,0x00,255)
FOOD_HI   = (0xFF,0xE0,0x9A,255)
ARM       = (0x9A,0x9A,0xA2,255)   # TEXT_2 steel (neutral — no blue hue)
ARM_DARK  = (0x3A,0x3A,0x40,255)
WHITE     = (242,242,242)          # TEXT — pure neutral white-gray

# v5 (THE VOID — P4.3): the locked identity — white is the only accent on
# pure black. Semantic HUD colors (hearts red / food amber / armor steel)
# stay: gameplay clarity beats monochrome (same rule as launcher status).
BG        = (0x05,0x05,0x05,255)
SURFACE   = (0x0A,0x0A,0x0A,255)
SURFACE_2 = (0x14,0x14,0x16,255)
LINE      = (0x26,0x26,0x2B,255)
ACCENT    = (0xFF,0xFF,0xFF,255)
ACCENT_HI = (0xFF,0xFF,0xFF,255)
ACCENT_DIM= (0x9E,0x9E,0xA6,255)
TEXT_3    = (0x7A,0x7E,0x86,255)
WHITE     = (247,248,250)

PACK = "voidfall-theme-pack"
MC_TEX = os.path.join(PACK, "assets", "minecraft", "textures")

def ensure(p): os.makedirs(p, exist_ok=True)
def out(rel): 
    p = os.path.join(MC_TEX, rel); ensure(os.path.dirname(p)); return p

# ============================================================
# VERSION — semver source of truth (pack.version) + bump CLI
# ============================================================
VERSION_FILE = "pack.version"

def _load_vfile():
    if os.path.exists(VERSION_FILE):
        try:
            with open(VERSION_FILE, encoding="utf-8") as f:
                d = json.load(f)
            if isinstance(d.get("version"), str):
                return d
        except Exception:
            pass
    return {"version": "2.0.0", "history": []}

def _parse_ver(s):
    m = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", s.strip())
    if not m:
        sys.exit(f"FAIL bad version {s!r} — need X.Y.Z")
    return tuple(int(g) for g in m.groups())

_ap = argparse.ArgumentParser(description="VOIDFALL pack forge")
_bump = _ap.add_mutually_exclusive_group()
_bump.add_argument("--bump", choices=("major", "minor", "patch"),
                   help="increment version before forging")
_bump.add_argument("--set", dest="set_ver", metavar="X.Y.Z",
                   help="force exact version before forging")
_ap.add_argument("--note", default="manual bump",
                 help="changelog note stored with this bump")
_args = _ap.parse_args()

_VF = _load_vfile()
MAJ, MIN, PAT = _parse_ver(_VF["version"])
if _args.bump or _args.set_ver:
    if _args.bump == "major":   MAJ, MIN, PAT = MAJ + 1, 0, 0
    elif _args.bump == "minor": MIN += 1; PAT = 0
    elif _args.bump == "patch": PAT += 1
    else:                       MAJ, MIN, PAT = _parse_ver(_args.set_ver)
    _VF["history"] = [{"version": f"{MAJ}.{MIN}.{PAT}",
                       "date": time.strftime("%Y-%m-%d"),
                       "note": _args.note}] + _VF.get("history", [])
    del _VF["history"][20:]
    _VF["version"] = f"{MAJ}.{MIN}.{PAT}"
    with open(VERSION_FILE, "w", encoding="utf-8", newline="\n") as f:
        json.dump(_VF, f, indent=2)
        f.write("\n")
PACK_VERSION = f"{MAJ}.{MIN}.{PAT}"

# ============================================================
# pack.mcmeta (+ version stamp + in-pack marker)
# ============================================================
with open(os.path.join(PACK,"pack.mcmeta"),"w",encoding="utf-8",newline="\n") as f:
    json.dump({"pack":{"pack_format":34,
    "description":f"\u00a7fVOIDFALL v{PACK_VERSION} \u00a78// \u00a7fthe void"}}, f, indent=2)

with open(os.path.join(PACK,"voidfall.version"),"w",encoding="utf-8",newline="\n") as f:
    f.write(PACK_VERSION + "\n")

# ============================================================
# helpers
# ============================================================
def chamfer_draw(d, x, y, w, h, c, fill=None, outline=None, width=1):
    pts = [(x+c,y),(x+w-1,y),(x+w-1,y+h-c),(x+w-1-c,y+h-1),(x,y+h-1),(x,y+c)]
    d.polygon(pts, fill=fill, outline=outline, width=width)

def new(w,h): 
    im = Image.new("RGBA",(w,h),(0,0,0,0)); return im, ImageDraw.Draw(im)

# ============================================================
# pack.png — P4.3 v5: the white diamond on black (The Void identity)
# (replaces both v2 cyan crystal and the v4 ivory+cyan-core pass)
# ============================================================
S=128; im,d = new(S,S)
chamfer_draw(d,4,4,S-8,S-8,14,fill=BG,outline=LINE,width=2)
cx=S//2
# soft white bloom — the star the launcher's margins wear
for r,a in [(46,36),(38,64),(30,100)]:
    d.polygon([(cx,cx-r),(cx+r,cx),(cx,cx+r),(cx-r,cx)],fill=(255,255,255,a))
# the diamond: pure white, one dark seam separating the facets
d.polygon([(cx,cx-36),(cx+36,cx),(cx,cx+36),(cx-36,cx)],fill=WHITE)
d.polygon([(cx,cx-36),(cx+36,cx),(cx,cx)],fill=(255,255,255,255))
d.line([(cx,cx-36),(cx,cx+36)],fill=(255,255,255,255))
d.line([(cx-36,cx),(cx+36,cx)],fill=(0x1D,0x1D,0x21,255))
im.save(os.path.join(PACK,"pack.png"))

# ============================================================
# TITLE PANORAMA â€” white stars falling into a bottomless void
# ============================================================
# Minecraft's title panorama is static, so the motion language is expressed
# through directional streaks and staggered depth layers. The in-game menu
# supplies the actual animation through VoidBackdrop.
PAN = os.path.join(MC_TEX, "gui", "title", "background")
ensure(PAN)
for face in range(6):
    pim = Image.new("RGBA", (512, 512), VOID)
    pd = ImageDraw.Draw(pim)
    rng = random.Random(0xFA11000 + face * 7919)
    # Sparse pinpoints: the black remains dominant and the stars stay white.
    for i in range(92):
        x = rng.randrange(8, 504)
        y = rng.randrange(8, 504)
        tier = i % 7
        if tier == 0:
            pd.point((x, y), fill=(255, 255, 255, 230))
            if x + 1 < 512: pd.point((x + 1, y), fill=(255, 255, 255, 100))
        else:
            a = 80 + (tier * 18)
            pd.point((x, y), fill=(255, 255, 255, a))
    # Diagonal fall streaks create depth without pretending the panorama is
    # animated. Each face has a distinct phase so rotation feels continuous.
    for i in range(11):
        x = rng.randrange(-40, 512)
        y = rng.randrange(-80, 430)
        length = rng.randrange(9, 28)
        alpha = rng.randrange(45, 105)
        pd.line((x, y, x - length // 3, y + length), fill=(255, 255, 255, alpha), width=1)
        if i % 4 == 0:
            pd.point((x, y), fill=(255, 255, 255, 205))
    # The lower edge is a quiet event horizon: falling light is swallowed
    # into black instead of ending against a flat empty panorama.
    for y in range(416, 512):
        depth = (y - 416) / 96.0
        shade = int(7 * (1.0 - depth))
        pd.line((0, y, 511, y), fill=(shade, shade + 1, shade + 2, 255))
    pd.line((56, 418, 456, 418), fill=(239, 255, 252, 48), width=1)
    pd.line((118, 420, 394, 420), fill=(99, 216, 210, 34), width=1)
    for i in range(18):
        x = rng.randrange(0, 512)
        y = rng.randrange(-20, 350)
        length = rng.randrange(18, 48)
        alpha = rng.randrange(70, 170)
        pd.line((x, y, x - length // 4, y + length), fill=(247, 248, 250, alpha), width=1)
    pim.save(os.path.join(PAN, f"panorama_{face}.png"))

# ============================================================
# WIDGET BUTTONS — nine-slice safe (uniform border 5, chamfer 5)
# ============================================================
W,H,CUT,B = 200,20,5,5
BTN = os.path.join("gui","sprites","widget")
def button(fill, border, corners=False, top_hi=True):
    im,d = new(W,H)
    chamfer_draw(d,0,0,W,H,CUT,fill=border)
    chamfer_draw(d,1,1,W-2,H-2,CUT-1,fill=fill)
    if top_hi: d.line([(1+CUT,1),(W-2-CUT,1)],fill=(*WHITE,14))
    if corners:
        L=7
        for (px,py,dx,dy) in [(0,0,1,1),(W-1,0,-1,1),(0,H-1,1,-1),(W-1,H-1,-1,-1)]:
            d.line([(px,py),(px+dx*L,py)],fill=ACCENT)
            d.line([(px,py),(px,py+dy*L)],fill=ACCENT)
    return im
button(SURFACE, LINE).save(out(os.path.join(BTN,"button.png")))
button(SURFACE_2, ACCENT, corners=True).save(out(os.path.join(BTN,"button_highlighted.png")))
button((0x0B,0x0B,0x0E,255),(0x1B,0x1B,0x21,255)).save(out(os.path.join(BTN,"button_disabled.png")))
# slider widgets (vanilla: slider_button + slider_handle)
button(SURFACE, LINE).save(out(os.path.join(BTN,"slider_button.png")))
button(SURFACE_2, ACCENT, corners=True).save(out(os.path.join(BTN,"slider_button_highlighted.png")))
button((0x0B,0x0B,0x0E,255),(0x1B,0x1B,0x21,255)).save(out(os.path.join(BTN,"slider_button_disabled.png")))
im,d = new(8,20)
chamfer_draw(d,0,0,8,20,2,fill=TEXT_3,outline=LINE)
d.line([(3,5),(3,15)],fill=(*WHITE,220))
im.save(out(os.path.join(BTN,"slider_handle.png")))
for name in ("button","button_highlighted","button_disabled","slider_button",
             "slider_button_highlighted","slider_button_disabled"):
    with open(out(os.path.join(BTN,name+".png.mcmeta")),"w") as f:
        json.dump({"texture":{"width":200,"height":20},"border":{"left":B,"top":B,"right":B,"bottom":B}}, f)

# ============================================================
# HOTBAR — selector + full hotbar bg
# ============================================================
# hotbar_selection: 24x24, vanilla is 24x24 with 1px border box
im,d = new(24,24)
chamfer_draw(d,0,0,24,24,4,fill=(0,0,0,0),outline=ACCENT,width=1)
d.line([(4,0),(19,0)],fill=ACCENT_HI)  # top edge bright
im.save(out(os.path.join("gui","sprites","hud","hotbar_selection.png")))
# hotbar background 182x22
im,d = new(182,22)
chamfer_draw(d,0,0,182,22,4,fill=(*BG[:3],150),outline=(*LINE[:3],220))
im.save(out(os.path.join("gui","sprites","hud","hotbar.png")))

# ============================================================
# HEARTS — 9x9 (container / full / half)
# ============================================================
HEART_SHAPE = [
    ".##...##.",
    "####.####",
    "#########",
    "#########",
    "#########",
    ".#######.",
    "..#####..",
    "...###...",
    "....#....",
]
def heart(fill, outline, hi=None, half=False):
    im,d = new(9,9); px = im.load()
    for y,row in enumerate(HEART_SHAPE):
        for x,ch in enumerate(row):
            if ch != '#': continue
            if half and x > 4: continue
            # outline = edge pixels of shape
            edge = False
            for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)):
                nx,ny = x+dx,y+dy
                if not (0<=nx<9 and 0<=ny<9) or HEART_SHAPE[ny][nx] != '#':
                    edge = True; break
            px[x,y] = outline if edge else fill
    if hi:
        px[2,1] = hi; px[3,1] = hi
    return im
heart((0,0,0,0), (*LINE[:3],255)).save(out(os.path.join("gui","sprites","hud","heart","container.png")))
heart(HP, HP_DARK, HP_HI).save(out(os.path.join("gui","sprites","hud","heart","full.png")))
heart(HP, HP_DARK, HP_HI, half=True).save(out(os.path.join("gui","sprites","hud","heart","half.png")))
# hardcore variants reuse same art (marker differs in vanilla by golden bg; keep same)
heart((0,0,0,0), (*LINE[:3],255)).save(out(os.path.join("gui","sprites","hud","heart","hardcore_container.png")))
heart(HP, HP_DARK, HP_HI).save(out(os.path.join("gui","sprites","hud","heart","hardcore_full.png")))
heart(HP, HP_DARK, HP_HI, half=True).save(out(os.path.join("gui","sprites","hud","heart","hardcore_half.png")))

# ============================================================
# FOOD — 9x9 drumstick
# ============================================================
FOOD_SHAPE = [
    "....####.",
    "...######",
    "...######",
    "..#######",
    ".##.####.",
    "##..###..",
    "#...##...",
    "....#....",
    ".........",
]
def food(fill, outline, hi=None, half=False):
    im,d = new(9,9); px = im.load()
    for y,row in enumerate(FOOD_SHAPE):
        for x,ch in enumerate(row):
            if ch != '#': continue
            if half and x < 4: continue   # food halves drain left->right? vanilla: right half
            edge = any(not (0<=x+dx<9 and 0<=y+dy<9) or FOOD_SHAPE[y+dy][x+dx] != '#'
                       for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)))
            px[x,y] = outline if edge else fill
    if hi: px[5,1] = hi; px[6,1] = hi
    return im
food((0,0,0,0), (*LINE[:3],255)).save(out(os.path.join("gui","sprites","hud","food","container.png")))
food(FOOD, FOOD_DARK, FOOD_HI).save(out(os.path.join("gui","sprites","hud","food","full.png")))
food(FOOD, FOOD_DARK, FOOD_HI, half=True).save(out(os.path.join("gui","sprites","hud","food","half.png")))

# ============================================================
# ARMOR — 9x9 chestplate
# ============================================================
ARMOR_SHAPE = [
    ".#######.",
    "###...###",
    "###...###",
    "#########",
    "#########",
    ".#######.",
    ".#######.",
    "..#####..",
    ".........",
]
def armor(fill, outline, empty=False):
    im,d = new(9,9); px = im.load()
    for y,row in enumerate(ARMOR_SHAPE):
        for x,ch in enumerate(row):
            if ch != '#': continue
            edge = any(not (0<=x+dx<9 and 0<=y+dy<9) or ARMOR_SHAPE[y+dy][x+dx] != '#'
                       for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)))
            px[x,y] = outline if edge else fill
    return im
armor((0,0,0,0), (*LINE[:3],255)).save(out(os.path.join("gui","sprites","hud","armor_empty.png")))
armor(ARM, ARM_DARK).save(out(os.path.join("gui","sprites","hud","armor_full.png")))
armor(ARM, ARM_DARK, empty=True).save(out(os.path.join("gui","sprites","hud","armor_half.png")))

# ============================================================
# CROSSHAIR — 15x15 cyan, center gap
# ============================================================
im,d = new(15,15); px = im.load()
C = ACCENT; CH = ACCENT_HI
for i in range(15):
    if 6 <= i <= 8: continue
    px[i,7] = C; px[7,i] = C
px[7,7] = (0,0,0,0)
# bright tips
px[0,7]=CH; px[14,7]=CH; px[7,0]=CH; px[7,14]=CH
im.save(out(os.path.join("gui","sprites","hud","crosshair.png")))

# ============================================================
# XP BAR — 182x5 background + fill
# ============================================================
im,d = new(182,5)
chamfer_draw(d,0,0,182,5,1,fill=(*BG[:3],200),outline=(*LINE[:3],255))
im.save(out(os.path.join("gui","sprites","hud","experience_bar_background.png")))
im,d = new(182,5)
d.rectangle([0,0,181,4],fill=ACCENT)
d.rectangle([0,0,181,0],fill=ACCENT_HI)
im.save(out(os.path.join("gui","sprites","hud","experience_bar_progress.png")))

# ============================================================
# BLAZE ROD -> VOIDFALL WAND (16x16, bloom glow per reference)
# ============================================================
im = Image.new("RGBA",(16,16),(0,0,0,0)); p = im.load()
def put(x,y,c):
    if 0<=x<16 and 0<=y<16: p[x,y]=c
def blend(x,y,c,a):
    if 0<=x<16 and 0<=y<16:
        r,g,b,_ = p[x,y]
        p[x,y] = (min(255,r+(c[0]-r)*a//255), min(255,g+(c[1]-g)*a//255), min(255,b+(c[2]-b)*a//255), 255)
# soft halo along rod (bloom)
for t in range(12):
    x,y = 2+t, 13-t
    blend(x, y+2, ACCENT, 40); blend(x-2, y, ACCENT, 40)
# rod body
for t in range(11):
    x,y = 2+t, 13-t
    put(x,y-1, LINE); put(x-1,y, LINE)
    put(x,y, SURFACE_2); put(x-1,y-1, SURFACE)
    put(x-2,y, ACCENT_DIM if t%4 else ACCENT)
    put(x-1,y, ACCENT if t%2 else SURFACE_2)
# tip crystal
tx,ty = 13,2
blend(tx+1,ty+1, ACCENT, 90)
for dx,dy in [(0,-2),(0,2),(-2,0),(2,0)]: put(tx+dx,ty+dy, ACCENT)
for dx in (-1,0,1):
    for dy in (-1,0,1):
        put(tx+dx,ty+dy, ACCENT_HI)
put(tx,ty,(245,255,252,255))
# trailing motes
for (mx,my,m) in [(3,15,120),(6,12,200),(10,7,255),(12,5,255)]:
    blend(mx,my, ACCENT_HI, m)
im.save(out(os.path.join("item","blaze_rod.png")))

# PACK fonts - 5.1.0 REMOVED: the global ttf override died with the P5.3 font-JSON deletion (vanilla fonts stay).
# ============================================================
# PACK V3 — cyan glint (kills in-world purple)
# ============================================================
GLINT = os.path.join(MC_TEX,"misc")
ensure(GLINT)
im,d = new(64,64)
d.rectangle([0,0,63,63],fill=(0,0,0,255))
rng = random.Random(0x00D4AA)
for i in range(-64,128,6):                      # diagonal streak field
    a = 70 + (i*37) % 100
    d.line([(i,0),(i+64,64)],fill=(255,255,255,a),width=1 if i%3 else 2)
for _ in range(48):                              # sparkle noise
    x,y = rng.randrange(64),rng.randrange(64)
    d.point((x,y),fill=(255,255,255,rng.randint(90,200)))
im.save(os.path.join(GLINT,"enchanted_glint_item.png"))
im.save(os.path.join(GLINT,"enchanted_glint_armor.png"))

# ============================================================
# PACK V3 — sun / moon (neutral white, cyan rim only)
# ============================================================
ENV = os.path.join(MC_TEX,"environment")
ensure(ENV)
im,d = new(32,32)
chamfer_draw(d,5,5,22,22,6,fill=(*ACCENT_DIM[:3],150),outline=(*ACCENT[:3],255),width=1)
chamfer_draw(d,9,9,14,14,4,fill=(*ACCENT[:3],230))
d.rectangle([12,12,19,19],fill=(226,255,248,255))
for px,py in [(2,2),(29,2),(2,29),(29,29)]:
    d.point((px,py),fill=(*ACCENT_HI[:3],210))
im.save(os.path.join(ENV,"sun.png"))
# moon phases: 4x2 grid of 32px cells, 8 phases, neutral white-gray
im = Image.new("RGBA",(128,64),(0,0,0,0))
p = im.load()
OFFS = [99,10,16,22,99,22,16,10]                 # shadow-disc x offset per phase
for ph in range(8):
    cx,cy = (ph%4)*32+16,(ph//4)*32+16
    ox = OFFS[ph] * (-1 if ph>4 else 1)
    for yy in range(-12,13):
        for xx in range(-12,13):
            dist2 = xx*xx+yy*yy
            if dist2 > 121: continue             # r=11 disc
            sx = xx-ox
            shadow = sx*sx+yy*yy <= 121 and ph != 0 and ph != 4
            if ph == 4: shadow = True            # new moon: dark disc
            if shadow:
                if dist2 >= 100: p[cx+xx,cy+yy] = (52,54,60,140)
            else:
                rim = dist2 >= 96
                p[cx+xx,cy+yy] = (176,186,194,255) if rim else (226,231,236,255)
im.save(os.path.join(ENV,"moon_phases.png"))

# ============================================================
# PACK V3 — kept ores, hand-pixeled 16x16 from QA'd concepts
# ============================================================
def clamp8(v): return max(0,min(255,v))
def ore_base(base, varr, seed, grain_col=False):
    im = Image.new("RGBA",(16,16),(0,0,0,255)); p = im.load()
    rng = random.Random(seed)
    col_off = [rng.randint(-3,3) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            n = rng.randint(-varr,varr)
            if grain_col: n += col_off[x]        # deepslate vertical grain
            r,g,b = base
            p[x,y] = (clamp8(r+n),clamp8(g+n),clamp8(b+n),255)
    return im,p
def cluster(p, cx, cy):
    pts = {(cx,cy):(*ACCENT_HI[:3],255),(cx-1,cy):ACCENT,(cx+1,cy):ACCENT,
           (cx,cy-1):ACCENT,(cx,cy+1):ACCENT,
           (cx-1,cy-1):(*ACCENT_DIM[:3],255),(cx+1,cy+1):(*ACCENT_DIM[:3],255)}
    for (x,y),c in pts.items():
        if 0<=x<16 and 0<=y<16: p[x,y]=c
def vein(p, x0, y0, seed):
    rng = random.Random(seed)
    x,y = x0,y0
    for _ in range(14):
        if 0<=x<16 and 0<=y<16:
            p[x,y] = (*ACCENT_DIM[:3],255)
            if rng.random() < 0.3: p[x,y] = ACCENT
        x += rng.choice((1,1,0)); y += rng.choice((0,1,1))
# diamond_ore — neutral gray stone
im,p = ore_base((122,122,126),9,11)
for cx,cy in [(4,4),(11,6),(7,12)]: cluster(p,cx,cy)
im.save(out(os.path.join("block","diamond_ore.png")))
# deepslate_diamond_ore — dark charcoal, vertical grain
im,p = ore_base((62,62,68),7,22,grain_col=True)
for cx,cy in [(4,5),(11,4),(8,11),(12,12)]: cluster(p,cx,cy)
im.save(out(os.path.join("block","deepslate_diamond_ore.png")))
# ancient_debris — desaturated dark base, teal veins (side + top)
im,p = ore_base((72,66,60),6,33)
vein(p,1,2,7); vein(p,3,13,8); vein(p,10,1,9)
im.save(out(os.path.join("block","ancient_debris_side.png")))
im,p = ore_base((72,66,60),6,44)
for inset,col in [(2,(*ACCENT_DIM[:3],255)),(5,(*ACCENT_DIM[:3],255))]:
    for i in range(inset,16-inset):
        for edge in (i,15-i):
            p[i,edge] = col if (i+edge)%2==0 else p[i,edge]
            p[edge,i] = col if (i+edge)%2==0 else p[edge,i]
im.save(out(os.path.join("block","ancient_debris_top.png")))

# ============================================================
# GUI CONTAINERS — 5.1.0: NOT drawn by hand anymore.
# The hand-drawn layouts put slots in wrong places (5.0.0 bug); the
# real fix is scripts/repack_vanilla_gui.py, which recolors the ACTUAL
# vanilla textures pixel-for-pixel. Run that after this forge; it owns
# gui/container/*.png. Nothing is written here.
# ============================================================

# ============================================================
# PACK V5 COVERAGE (P4.4) — full chrome: every vanilla screen still
# looking default gets at minimum black-panel + white-rule.
# ============================================================

# ---- chat: 5.1.0 REMOVED — the hand-drawn chat.png/chat_input_field.png
#      fought vanilla's real chat renderer (wrong path, wrong size). The
#      chat panel is themed via the container/menu recolor pass instead. ----

# ---- toasts: advancement frame (gui/advancements/toast.png 160x32 + task frame) ----
ensure(os.path.join(MC_TEX,"gui","advancements"))
im,d = new(160,32)
chamfer_draw(d, 0, 0, 160, 32, 4, fill=(0,0,0,230), outline=(*LINE[:3],255), width=1)
d.rectangle([3,3,156,29], fill=SURFACE)
# white corner brackets — the launcher's focus affordance
for (px,py,dx,dy) in [(2,2,1,1),(157,2,-1,1),(2,29,1,-1),(157,29,-1,-1)]:
    d.line([(px,py),(px+dx*5,py)], fill=WHITE)
    d.line([(px,py),(px,py+dy*5)], fill=WHITE)
im.save(out(os.path.join("gui","advancements","toast.png")))
im.save(out(os.path.join("gui","advancements","task_frame.png")))

# ---- boss bar (gui/bossbar.png 182x5 sprite atlas: notched + unnotched) ----
im,d = new(182,10)
d.rectangle([0,0,181,9], fill=(*LINE[:3],255))
d.rectangle([1,1,180,8], fill=(0,0,0,220))
for x in range(2,180): d.point((x,2), fill=(*WHITE,26))
im.save(out(os.path.join("gui","bossbar.png")))
# bossbar overlay (the fill, white)
im,d = new(182,10)
d.rectangle([0,0,181,9], fill=(0,0,0,0))
d.rectangle([1,1,180,8], fill=WHITE)
d.rectangle([1,1,180,2], fill=(255,255,255,255))
im.save(out(os.path.join("gui","bossbar_fill.png")))

# ---- mob effect backgrounds (gui/container/inventory effects + sprites) ----
im,d = new(24,24)
chamfer_draw(d, 0, 0, 24, 24, 3, fill=(0,0,0,200), outline=(*LINE[:3],255), width=1)
d.rectangle([2,2,21,21], fill=SURFACE)
im.save(out(os.path.join("gui","container","effect_background.png")))

# ---- recipe book + button borders (gui/sprites/recipe_book) ----
RB = os.path.join("gui","sprites")
im,d = new(24,24)  # recipe book button body
chamfer_draw(d, 0, 0, 24, 24, 4, fill=SURFACE, outline=LINE, width=1)
im.save(out(os.path.join(RB,"recipe_book_button.png")))
# hover/pressed
im,d = new(24,24)
chamfer_draw(d, 0, 0, 24, 24, 4, fill=SURFACE_2, outline=WHITE, width=1)
im.save(out(os.path.join(RB,"recipe_book_button_highlighted.png")))
# filter/enchant borders
im,d = new(200,20)
chamfer_draw(d, 0, 0, 200, 20, 5, fill=SURFACE, outline=LINE, width=1)
im.save(out(os.path.join(RB,"recipe_book_tab.png")))

# ---- horse + all other container GUIs: 5.1.0 recolor pass owns them
#      (repack_vanilla_gui.py — hand-drawn layouts removed, slots were
#      landing in wrong places). Nothing drawn here. ----

# ---- title logo backdrop rule (gui/title/logo.png gets a white
#      bracketing rule at minimum — the vanilla logo stays vanilla shape) ----
# The title screen's black backdrop + white accents come from the panorama +
# widget set; the logo itself is untouched (no fake brand swap).


# ============================================================
# ZIP — forward slashes, deterministic (THE fix)
# ============================================================
def build_zip():
    zp = os.path.join("build","libs","voidfall-theme-pack.zip")
    ensure("build/libs")
    if os.path.exists(zp): os.remove(zp)
    with zipfile.ZipFile(zp,"w",zipfile.ZIP_DEFLATED) as z:
        for root,_,files in os.walk(PACK):
            for fn in sorted(files):
                full = os.path.join(root,fn)
                rel = os.path.relpath(full, PACK).replace("\\","/")
                z.write(full, rel)
    return zp
zp = build_zip()

count = sum(len(f) for _,_,f in os.walk(PACK))
print(f"FORGED {count} files @ v{PACK_VERSION} -> {zp}")
for root,_,files in os.walk(PACK):
    for fn in sorted(files):
        print("  ", os.path.relpath(os.path.join(root,fn), PACK).replace("\\","/"))
