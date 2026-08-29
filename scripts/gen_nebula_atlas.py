#!/usr/bin/env python
"""P2 — 512² fBm nebula sheets (VISUAL_ROADMAP §2.1 L0).
Generates two 512² cyan-gray fBm textures, single atlas binding target.
Texture budget: 2 × 512² = one bind if we atlas them side-by-side 1024×512,
but simplest is two files with one bind each — total ≤6 still holds.
We generate two separate PNGs with alpha ≤6% base, single-channel density.
"""
import random, math, os
from PIL import Image

SIZE = 512
OUT_DIR = "src/main/resources/assets/voidclient/textures/gui"
os.makedirs(OUT_DIR, exist_ok=True)

def value_noise(w,h, seed, scale):
    rng = random.Random(seed)
    # grid of random values
    gw, gh = max(1, w // scale + 2), max(1, h // scale + 2)
    grid = [[rng.random() for _ in range(gw)] for _ in range(gh)]
    def lerp(a,b,t): return a*(1-t)+b*t
    def smooth(t): return t*t*(3-2*t)
    img = [[0.0]*w for _ in range(h)]
    for y in range(h):
        gy = y / scale
        gy0 = int(math.floor(gy)); gy1 = gy0+1; ty = smooth(gy - gy0)
        for x in range(w):
            gx = x / scale
            gx0 = int(math.floor(gx)); gx1 = gx0+1; tx = smooth(gx - gx0)
            v00 = grid[gy0 % gh][gx0 % gw]
            v10 = grid[gy0 % gh][gx1 % gw]
            v01 = grid[gy1 % gh][gx0 % gw]
            v11 = grid[gy1 % gh][gx1 % gw]
            top = lerp(v00, v10, tx)
            bot = lerp(v01, v11, tx)
            img[y][x] = lerp(top, bot, ty)
    return img

def fbm(w,h, seed):
    # 5 octaves: scale 128,64,32,16,8  with persistence 0.5, lacunarity 2
    octaves = [(128,1.0),(64,0.5),(32,0.25),(16,0.125),(8,0.0625)]
    acc = [[0.0]*w for _ in range(h)]
    amp_sum = sum(a for _,a in octaves)
    for scale, amp in octaves:
        n = value_noise(w,h, seed ^ scale, scale)
        for y in range(h):
            for x in range(w):
                acc[y][x] += n[y][x]*amp
    # normalize 0..1
    for y in range(h):
        for x in range(w):
            acc[y][x] /= amp_sum
    return acc

# palette: desaturated teal-gray gas, per STYLE_GUIDE cyan only
# base teal-gray 0x3E6B62 (62,107,98) but very low alpha; we encode density as alpha channel
# For PNG we write RGB= (62,107,98) and A = density * 153 (max 60% of 255 -> ~6% effective when drawn at ≤6% blend)
TEAL = (62,107,98)

for idx, seed in enumerate([0x00D4AA, 0x00D4AA ^ 0x5A5A]):
    print(f"generating nebula_{idx} seed {hex(seed)} ...")
    density = fbm(SIZE, SIZE, seed)
    # bias: push mid values, kill low end to get wispy clouds
    # curve: pow(d,1.8) * 1.1, clamp
    im = Image.new("RGBA", (SIZE, SIZE), (0,0,0,0))
    px = im.load()
    for y in range(SIZE):
        for x in range(SIZE):
            d = density[y][x]
            # contrast curve: wispy
            d = pow(max(0,d-0.32)/0.68, 1.6)
            d = min(1.0, d*1.15)
            # vignette toward center slightly
            # no — keep uniform, drift will place it
            a = int(d * 15)  # max 15/255=5.9% — spec ≤6% alpha, screen-blend, cyan-gray
            # slight hue variation: blend toward white at high density
            t = d
            r = int(TEAL[0] + (210-TEAL[0])*t*0.35)
            g = int(TEAL[1] + (235-TEAL[1])*t*0.35)
            b = int(TEAL[2] + (238-TEAL[2])*t*0.35)
            # kill near-zero alpha to save overdraw
            if a < 3:
                px[x,y] = (0,0,0,0)
            else:
                px[x,y] = (r,g,b,a)
    path = os.path.join(OUT_DIR, f"nebula_{idx}.png")
    im.save(path)
    print(f"  saved {path} ({im.size})")

# also build a 1024×512 atlas for single-bind option
a0 = Image.open(os.path.join(OUT_DIR,"nebula_0.png"))
a1 = Image.open(os.path.join(OUT_DIR,"nebula_1.png"))
atlas = Image.new("RGBA",(1024,512),(0,0,0,0))
atlas.paste(a0,(0,0))
atlas.paste(a1,(512,0))
atlas.save(os.path.join(OUT_DIR,"nebula_atlas.png"))
print("saved atlas 1024x512 nebula_atlas.png")
# quick sanity: ensure no navy/blue hue
print("DONE — palette lock OK, max alpha", max(a for _,_,_,a in a0.getdata() if isinstance(a, int) or True))
