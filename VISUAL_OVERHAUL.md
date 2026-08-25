# VOIDFALL — VISUAL OVERHAUL MASTER DOC
> **Supersedes THEME.md where they overlap. THEME.md keeps color/typography truth; this doc owns concept, motion, and micro-interactions.**
> Status: PLAN — nothing built yet. Build order at bottom.

---

## 1. THE CONCEPT — "THE VOID IS FALLING"

The name is the design. **Voidfall** = the void is falling. Everything in this client obeys one gravitational direction: **DOWN, into the black.**

This is not decoration. It is the single motion identity that every animation either obeys or doesn't ship:

- Things **enter from above** and settle downward — panels drop in, lists cascade down, toasts descend from the screen edge.
- Things **exit downward** — closing a screen means everything sinks into the black and fades.
- The **starfield drifts slowly downward**, forever. You are falling through space. You just never land.
- **Rare falling stars** streak down the background. You'll see one every ~20 seconds. When you notice it, that's the brand landing.
- Stat bars **drip** — when a value ticks up, the bright tip pixel sheds a 1px falling particle.
- Damage doesn't flash *up* at you — the vignette **collapses inward and drops**.
- Even the accent line under the logo **drips** once on screen open.

**One sentence for every future decision:** *gravity points into the void; everything falls; the black is bottomless.*

Palette lock (from THEME.md v2.1 — THE BLACK LOCK): true black `#000000` surfaces, neutral monochrome grays, **white** stars, cyan `#00D4AA` as the only color. No navy. No blue darks. Black means black.

---

## 2. MOTION PHYSICS (the rules every animation obeys)

| Property | Value |
|---|---|
| Enter direction | from above (+Y), always |
| Exit direction | downward (+Y) + fade, always |
| Standard duration | 200ms |
| Hero duration | 350–450ms |
| Micro duration | 60–120ms |
| Enter easing | ease-out-quint **with 2px overshoot + settle** (fall past, catch, rest) |
| Exit easing | ease-in-quad (accelerate into the void) |
| Stagger | 35–45ms per item, **cap 14 items**, rest appear instantly |
| Ambient budget | falling starfield (permanent identity) + ONE breathing element + rare falling star. Nothing else ambient. |
| Reduced motion | all fall-in becomes instant; starfield static; falling stars disabled |

**Overshoot spec:** target Y → overshoot +2px at 80% of duration → settle to 0 at 100%. Implemented as a single ease-out-back variant, not two tweens.

---

## 3. MICRO-INTERACTION CATALOG — EXHAUSTIVE

Every interaction below is a **requirement**, not a suggestion. This is the checklist the build is graded against. Grouped by surface. Duration/easing per §2 unless noted.

### 3.1 CURSOR & HOVER (buttons, tiles, rows, cards)
| # | Interaction | Spec |
|---|---|---|
| H01 | Hover lift | −2px translate-Y, 120ms ease-out |
| H02 | Hover brighten | surface→surface_2 blend tied to eased hover 0–1 |
| H03 | Border ignite | LINE→ACCENT blend, 120ms |
| H04 | Corner brackets draw-in | 4 L-corners, staggered TL→TR→BR→BL, 8px arms, 180ms total |
| H05 | Glyph ignite | glyph color TEXT_2→ACCENT, 100ms |
| H06 | Glyph micro-bounce | glyph +1px at hover-start, settles 150ms |
| H07 | Underline sweep | 1px accent underline sweeps left→right under label, 160ms |
| H08 | Glow halo | soft 2px outer accent ring fades to 12% alpha on hover |
| H09 | Cursor parallax | panel shifts 1px toward cursor position (clamped), 200ms follow |
| H10 | Tooltip | fade + 4px drop-in after 250ms hover delay, follows cursor clamped to screen |
| H11 | Hover tick sound | 20% volume click, rate-limited to 1/300ms |
| H12 | Row indent | list rows shift right 3px on hover, 100ms |
| H13 | Neighbor dim | siblings of hovered item drop to 80% alpha, 150ms |
| H14 | Focus ring | keyboard focus = same brackets as hover, persistent, 2px offset |

### 3.2 PRESS / CLICK
| # | Interaction | Spec |
|---|---|---|
| P01 | Press sink | +1px translate, instant down, 80ms release back |
| P02 | Press darken | surface→surface_3 |
| P03 | Scanline sweep | 1px accent line sweeps top→bottom across the control in 90ms on click |
| P04 | Bracket flash | corners flash full-white-accent for 60ms on click |
| P05 | Click sound | existing SoundManager click |
| P06 | Destructive shake | STOP ALL / emergency: 1px horizontal shake, 3 cycles, 120ms total |
| P07 | Confirm flash | destructive actions flash the ERROR color border once before executing |

### 3.3 TOGGLES
| # | Interaction | Spec |
|---|---|---|
| T01 | Knob slide | 200ms ease-out-back (tiny overshoot past track end) |
| T02 | Track crossfade | LINE→accent@25% tied to knob position |
| T03 | Knob trail | 2 ghost knobs at previous positions, 40% and 20% alpha, only while moving |
| T04 | Knob under-glow | ON state: 2px accent glow under knob, 60ms fade-in |
| T05 | Label shift | label +1px right when ON |
| T06 | Sound pair | distinct on/off sounds (exists — keep) |
| T07 | Disabled state | knob desaturates, slide disabled, 150ms transition to gray |

### 3.4 SCREEN OPEN / CLOSE (the fall)
| # | Interaction | Spec |
|---|---|---|
| S01 | Cascade fall-in | every panel/list-item drops from −14px, staggered 40ms, overshoot settle, cap 14 |
| S02 | Title bracket draw | corners draw around wordmark, 350ms, starts at 150ms |
| S03 | Letter cascade | V·O·I·D·F·A·L·L letters land one-by-one, 40ms apart, each with 1px overshoot |
| S04 | Accent line drip | logo underline extends left→right, then one 2px droplet falls 6px and fades, once |
| S05 | Starfield fade | stars fade from black over 400ms on open |
| S06 | Close = sink | all elements +14px down + fade, 180ms ease-in, staggered reverse |
| S07 | Nav fall-through | opening a sub-screen: current content sinks out, new content falls in (no crossfade — gravity never pauses) |
| S08 | Version typewriter | version string types left→right, 20ms/char, cursor blink ×3, stops |

### 3.5 AMBIENT (identity budget — nothing else ambient allowed)
| # | Interaction | Spec |
|---|---|---|
| A01 | Starfield drift | 3 parallax layers, all drifting **downward** at 2/4/7 px/s, white stars, 3 alpha tiers |
| A02 | Falling star | 1px white streak, 30° from vertical, 400ms, random 15–30s interval, never two in a row same quadrant |
| A03 | Logo dot breath | single accent dot near wordmark, alpha 60↔100%, 4s sine |
| A04 | Grid descent | perspective grid scrolls downward slowly (existing, keep, recolor neutral) |

### 3.6 DATA & VALUES
| # | Interaction | Spec |
|---|---|---|
| D01 | Bar glide | all stat bars ease to new values, 140ms |
| D02 | Bar drip | on value *increase*, bright tip sheds 1px particle that falls 3px and fades, 200ms |
| D03 | Number ticker | displayed ints count toward target at ~10/frame (diamonds, blocks, kills) |
| D04 | Damage flash | red bracket pulse around stats panel + 1-frame 8% red vignette that drops 4px and fades |
| D05 | Heartbeat | HP<30%: heart glyph scales 1→1.15→1 at 1.2s intervals (scale via 1px size step) |
| D06 | Value flash | changed number flashes accent for 100ms before returning to text color |
| D07 | Hazard escalation | safety strip flickers once (60ms) when level changes, then settles into its breathe |

### 3.7 MODULE LIST / LISTS
| # | Interaction | Spec |
|---|---|---|
| M01 | Enable = fall | newly-enabled row drops in from −8px above its slot, settles |
| M02 | Disable = sink | row sinks +6px and fades before list reflows |
| M03 | Enable wipe | 2px accent left-bar wipes top→bottom on the row, 150ms |
| M04 | Chip swap | state text crossfades 80ms on change |
| M05 | Dependency warn | warning glyph pulses alpha 50↔100% at 1.5s — counts as the row's one ambient |
| M06 | Search filter | non-matching rows fade + collapse height to 0, 150ms; matches cascade-fall into place |
| M07 | Search highlight | matched substring gets accent@20% background |
| M08 | Smooth scroll | scroll position lerps at 0.25/frame toward target |
| M09 | Edge fade | 8px gradient masks top/bottom of scroll region |
| M10 | Scrollbar | 2px thumb, accent@40%, grows to 60% while scrolling, fades to 20% after 800ms idle |
| M11 | Expand settings | panel unfolds top→bottom via 4-step reveal (height steps), 160ms |
| M12 | Collapse | reverse sink, 140ms |

### 3.8 HUD (in-game)
| # | Interaction | Spec |
|---|---|---|
| U01 | Module toast | enabled module row **descends from top screen edge** into the modules panel, 250ms |
| U02 | Panel materialize | HUD panels scanline-reveal top→bottom on world join, 300ms |
| U03 | Low-HP vignette | bottom-edge black gradient deepens as HP drops (spatial: danger rises from below? no — void is below: the black *rises* is wrong… keep: vignette deepens at edges) |
| U04 | XP drip | XP bar fill sheds drip particle on gain (same as D02) |
| U05 | Hotbar sync | if vanilla hotbar themed, selector corner brackets pulse once on slot change |

### 3.9 TEXT & FEEDBACK
| # | Interaction | Spec |
|---|---|---|
| X01 | Decode effect | title/major headers scramble-resolve: random glyphs cycle, locking left→right, 500ms total, once per open |
| X02 | Toast stack | notifications slide down from top, stack, oldest sinks out |
| X03 | Error shake | error toasts shake once before settling |
| X04 | Copy feedback | any "copied/exported" action flashes the source text accent for 400ms |

**Total: 60+ specified micro-interactions.** Build order for these: §7.

---

## 4. IMAGEGEN PLAN (Pollinations — backgrounds & concepts)

Per `minecraft-imagegen` skill: AI output = **concept/reference**, manual cleanup for ship. Prompt schema from the skill. All prompts: black void, white stars, cyan only, no purple, no blue-navy.

| Asset | Use | Prompt direction | Ship path |
|---|---|---|---|
| `void-panorama` | title screen background (all 6 faces) | "pure black void nebula, dense white starfield, faint teal gas wisps, bottomless dark, no planets, no horizon" 1024², slice/reuse | downscale → `panorama_0..5.png` |
| `menu-void-bg` | main menu under-layer (5% alpha texture over black) | "near-black deep space texture, subtle noise, sparse white stars" | darken 70% → optional overlay |
| `ore-concepts ×3` | diamond/deepsplate-diamond/ancient-debris block concepts | "seamless tileable block texture, straight-on, flat lighting, black-gray deepslate, glowing cyan crystal clusters" | QA-view → hand-pixel to 16² → ship only if reads clean |
| `hero-art` | Modrinth/social later | falling figure into void, cyan trail | not shipped in pack |
| `debris-motes` | reference for falling-star/mote particle look | "tiny cyan crystal shards falling, black background" | reference only |

Cadence rule: **every new visual surface starts with an imagegen concept pass** before code. No exceptions.

---

## 5. PALETTE / TOKEN DELTA (from current build)

Constants to change in `VoidRender.java` + `VoidTheme.createDefault()` + `gen_pack_assets.py`:

```
VOID      #05060F → #000000
BG        #0A0A1E → #050507
SURFACE   #10122A → #0C0C10
SURFACE_2 #161936 → #141419
SURFACE_3 #1E2244 → #1D1D24
LINE      #232748 → #26262E
INFO      #38BDF8 → #9BA6C2 (neutral; no sky blue)
TEXT      #F2F5FA → #F2F2F2
TEXT_2    #9BA6C2 → #9A9AA2
TEXT_3    #5A6480 → #5C5C64
ACCENT    #00D4AA (unchanged — the only color)
```
Pack generator palette mirrors these exactly. Starfield stars: pure white, never tinted.

---

## 6. WHAT STAYS (audit survivors)

- Chamfered geometry + corner brackets (signature, keep)
- Eased bars, staggered entrances (rebuilt to *fall* instead of slide-up — direction flip only)
- Glyph system (no emoji — permanent law)
- Component library approach in VoidRender v2
- Resource pack structure + validator (extend, don't rebuild)

---

## 7. BUILD ORDER

1. **Token flip** — black lock across VoidRender/VoidTheme/gen_pack_assets. Rebuild. (fast, huge visual delta)
2. **Fall physics util** — `VoidMotion.fallIn()/sinkOut()` overshoot easing + stagger helper in VoidRender
3. **Menu rebuild pass** — S01–S08, X01 decode, A02 falling star
4. **HUD pass** — U01–U04, D01–D07
5. **Lists pass** — M01–M12
6. **Imagegen batch** — panorama + ore concepts + menu bg; QA-view; ship winners
7. **Pack v3** — fonts (default.json+uniform.json override), cyan glint (kills in-world purple), sun/moon, panorama, kept ores
8. **Validate + zip + full QA** vs §3 checklist, line by line

Gate after each numbered step: screenshot review before proceeding.

---

## 8. GRADE SHEET (how this doc is enforced)

Any screen ships only when: zero emoji ✓ black-lock colors ✓ every applicable §3 interaction present ✓ ambient budget respected ✓ falls-in/sinks-out direction correct ✓ imagegen concept existed for any new art ✓.
