# VOIDFALL — MASTER VISUAL DESIGN SYSTEM v2.0
> Generated via `design-taste-frontend` + `ui-ux-pro-max` + audit of existing code.
> **This file is the single source of truth for ALL visual work.** Every UI file, texture, and launcher screen must conform.

> **v4 redesign override:** The implementation now uses graphite/black surfaces,
> ivory-white hero text and stars, and restrained signal cyan. The older v2.1
> all-cyan examples below are historical; use the v4 tokens from
> `UI_REDESIGN_PLAN.md` and the Java/resource-pack implementation.

---

## 0. AUDIT VERDICT (taste skill: audit-first protocol)

### KEEP (intentional brand choices)
| Asset | Why |
|-------|-----|
| Palette: `#0a0a1e` / `#00d4aa` | Core identity. Cyan-on-void is distinctive, NOT slop. |
| Panel blur/transparency language | Correct for game HUD overlay |
| Stagger concept on module lists | Right idea, wrong execution |

### KILL (slop detected)
| Asset | Why | Replacement |
|-------|-----|-------------|
| **Emoji icons** (⚡🏗️📁📊⚙️❓⚔⛏🌾⏹♥☠◆⏱⏸▸) | Pro-max rule #4: "No emojis as icons." Renders inconsistently, looks cheap | Drawn glyph primitives (`VoidGlyphs`) — vector-drawn icons via fill() calls |
| **Purple/magenta accent** (`#FF00ff`, purple gradients) | Taste anti-pattern: purple = AI slop | Cyan family only; magenta demoted to rare error-adjacent accent |
| **Rounded corners everywhere** (radius 6–12) | Rounded = friendly SaaS. Wrong mood for void/technical client | **Chamfered corners** (cut corners, 45° notch, 3–6px cut) = tactical/military/technical |
| **Scattered sin() pulses on everything** | Motion without meaning; reads as noise | Motion budget per §4 — one hero animation per screen, purposeful micro-motion only |
| **Solid-color panel backgrounds** | No depth/atmosphere | Layered surfaces + 1px inner highlight + scanline texture |
| **`Math.random()` in render loops** (noise/grid) | Flickers every frame = seizure-adjacent garbage | Precomputed static noise buffer OR time-seeded deterministic noise |

---

## 1. DESIGN DIRECTION — "DEEP VOID TERMINAL"

**One-line pitch:** A tactical terminal floating in space — precise, angular, quietly glowing.

**Three words:** Angular · Luminous · Precise

**Style fusion (from pro-max):**
- Base: **Dark Mode OLED** (deep layered blacks, minimal glow, 7:1 contrast)
- Accent style: **Technical schematic / military HUD** (corner brackets, hairline rules, chamfers, monospace data)
- Energy: **Gaming** (Chakra Petch/Russo One typography, confident motion 200–350ms)

**The One Thing someone remembers:** Chamfered cyan-edged panels with corner brackets that draw themselves in when a screen opens.

---

## 2. COLOR TOKENS (final, no exceptions)

> **REVISION v2.1 — THE BLACK LOCK:** Prior tokens (#0A0A1E family) read as *navy*. Void means **black**. All darks are now neutral monochrome — zero blue hue in any surface. White stars. Cyan is the ONLY color in the entire product. If a dark surface would show blue under a color picker, it is wrong.

```java
// === Voidfall Color System v2.1 — TRUE VOID (monochrome + cyan) ===
// SURFACES — neutral blacks. Hue ≈ 240° at ≤4% saturation. NO navy.
COLOR_VOID        = 0xFF000000   // pure black — deepest layer, screen bg
COLOR_BG          = 0xFF050507   // near-black, whisper of neutral
COLOR_SURFACE     = 0xFF0C0C10   // panel surface (neutral!)
COLOR_SURFACE_2   = 0xFF141419   // raised / hover
COLOR_SURFACE_3   = 0xFF1D1D24   // active / pressed

// ACCENT (the ONLY color — max ~10% pixel coverage)
COLOR_ACCENT      = 0xFF00D4AA   // primary cyan-teal
COLOR_ACCENT_DIM  = 0xFF00806A
COLOR_ACCENT_GLOW = 0x5500D4AA

// STATUS (semantic only)
COLOR_OK          = 0xFF00E676
COLOR_WARN        = 0xFFFFB300
COLOR_ERROR       = 0xFFFF3B5C
COLOR_INFO        = 0xFF9BA6C2   // demoted from sky-blue: info is neutral now

// TEXT
COLOR_TEXT        = 0xFFF2F2F2   // pure neutral white
COLOR_TEXT_2      = 0xFF9A9AA2   // neutral gray
COLOR_TEXT_3      = 0xFF5C5C64

// STRUCTURE — neutral hairlines
COLOR_LINE        = 0xFF26262E
COLOR_LINE_ACCENT = ACCENT @ 40%

// STARS: always pure white (FFFFFF), never tinted.
```

**Usage rules:**
1. **THE BLACK LOCK:** every dark surface is neutral monochrome. Blue-tinted darks are a build-breaking bug.
2. Cyan = only color. If >10% of pixels are cyan, failing.
3. Status colors never decorative. Green = on. Nothing else.
4. Text ≥4.5:1 on surfaces; primary ≥7:1.
5. Stars white. Void black. No exceptions, no "but navy looked richer".

---

## 3. TYPOGRAPHY & GLYPHS

### Fonts (bundle in resource pack: `assets/voidclient/font/`)
| Role | Font | Size (GUI scale) | Usage |
|------|------|------------------|-------|
| Display | **Russo One** (bundled TTF) | 2× title screens only | "VOIDFALL", section heroes |
| UI / Body | **Chakra Petch Medium** (bundled TTF) | default | buttons, labels, module names |
| Data / Mono | **Chakra Petch SemiBold** or JetBrains Mono | default−1 | coordinates, stats, TPS, timers |

*Minecraft supports bundled TTFs via font providers JSON — this instantly upgrades every screen from bitmap-Minecraft-font to branded type.*

### Icons — `VoidGlyphs.java` (NEW utility)
Vector glyphs drawn with `fill()`/hairlines on a 16×16 logical grid. NO EMOJIS.
Required set (drawn once, cached): `modules(grid)`, `build(hammer-angle)`, `presets(layers)`, `status(pulse-wave)`, `settings(sliders)`, `help(question-mark-path)`, `pvp(crossed-lines)`, `mine(pick-shape)`, `farm(sprout)`, `stop(square)`, `heart`, `hunger(drumstick-simplified)`, `shield`, `bolt`, `clock`, `diamond`, `cube`, `arrow-right`, `check`, `x`, `warning-triangle`, `pause(bars)`, `play(triangle)`.

Each glyph = one static method taking `(DrawContext ctx, int x, int y, int size, int color)`. Pixel-snapped, no antialiasing surprises.

---

## 4. MOTION SYSTEM (strict budget)

| Tier | Duration | Easing | Allowed uses |
|------|----------|--------|--------------|
| Hero | 350ms | ease-out-quint | Screen-open panel reveal, corner-bracket draw-in. **ONE per screen.** |
| Standard | 200ms | ease-out | Hover lift/brighten, toggle slide, expand/collapse |
| Micro | 80ms | linear | Press feedback, focus ring fade-in |
| Ambient | 4–8s loop | sine | Single breathing glow on ONE element max (e.g., logo dot). Everything else static. |

**Rules:**
- No element may have >1 simultaneous ambient animation.
- Entrance = stagger 40ms/item, translate-y 8px + alpha, capped at first 12 items (rest appear immediately).
- All motion gated by config `visuals.reducedMotion` (respects MC accessibility).
- Never animate width/height (layout thrash); animate alpha + offset only.
- Hover feedback ALWAYS: brightness +12% and border→accent within 150ms. No instant state changes (pro-max CRITICAL rule).

---

## 5. COMPONENT LIBRARY (build these FIRST in `VoidRender` v2)

Every screen composes ONLY these primitives. No ad-hoc drawing.

| Component | Spec |
|-----------|------|
| **Panel** | Chamfered rect (cut 5px top-left & bottom-right corners). Fill SURFACE, 1px LINE border, 1px inner top-highlight (white @6%), optional corner brackets (8px L-shapes, ACCENT) on hover/focus. |
| **Button** | Panel + label centered. States: idle(SURFACE/LINE) → hover(SURFACE_2/ACCENT border + bracket corners) → press(SURFACE_3, y+1). Disabled: TEXT_3, no interaction. Focus ring = 1px ACCENT outline offset 2px. |
| **Toggle** | 36×18 chamfered track. Off: LINE track, knob TEXT_3. On: ACCENT@25% track w/ ACCENT 1px edge, knob ACCENT. Knob slides 200ms ease-out. Click target ≥ 44px wide incl. padding. |
| **ModuleCard** | Panel + [glyph 14px] name(Chakra) / desc(TEXT_2, 1 line ellipsis) / state chip / Toggle right-aligned. Enabled card gets 2px left accent bar + subtle glow. Dependency warn icon replaces chip when unmet. |
| **StatBar** | 100×5 track(LINE) + fill. Fill color = semantic (OK/WARN/ERROR by threshold). Tip pixel brighter. Label row: glyph + value mono. |
| **Chip** | 4px-pad capsule-less chamfer tag: `[RUNNING]` OK@15% bg, OK text, 1px OK@40% edge. Same pattern WARN/ERROR/INFO. |
| **Tooltip** | BG@95% panel, 1px ACCENT@40% edge, title + body(TEXT_2), 8px pad, appears after 250ms hover, follows mouse clamped to screen. |
| **SectionHeader** | Hairline rule + small-caps Chakra label + trailing rule. Glyph optional left. |
| **CornerBrackets** | The signature. Four 8px L-strokes, ACCENT, drawn-in over 350ms on focus/open (hero anim). |

---

## 6. SCREEN SPECS (rebuild order)

### 6.1 `HudOverlay` (in-game HUD) — rebuild FIRST, most visible
- **Modules panel (top-left):** Panel v2. Header: glyph+VOIDFALL wordmark small caps, count chip right. Rows: play/pause micro-glyph (not emoji), name, state chip. Safety footer strip: full-width 3px status bar (color = hazard) + label. Idle state: single line "◇ VOIDFALL — V to open".
- **Stats panel (top-right):** Compact. Heart glyph + StatBar, hunger glyph + StatBar, XP + armor mono row. Low HP → ERROR bar + slow pulse on THAT bar only.
- **Session strip (bottom-left):** mono clock ◇ diamonds ◇ blocks. One hairline top edge, no box — quieter than current.
- Ambient budget: ONE breathing element (logo dot). Nothing else pulses.

### 6.2 `VoidUI` (main menu, V key)
- BG: COLOR_VOID flat + precomputed starfield (static, generated once from seed) + perspective grid at 2.5% alpha, scrolling slowly (ambient tier).
- Title block: Russo One "VOIDFALL" (ACCENT), Chakra "CLIENT" letterspaced (TEXT_2), version mono. CornerBrackets draw around title on open = hero animation.
- Menu: 2×3 Button grid (glyphs not emoji). Hover = brackets + brighten. 
- Preset row: 4 compact Buttons with glyph + label.
- Footer hint: TEXT_3 mono, single line.
- Kill: hue-shifting rainbow particles (slop), noise-per-frame, double accent lines, pulsing everything.

### 6.3 `ModulesUI` (category grid) & `ModuleListUI`
- Category cards: Panel + glyph + name + "n modules" mono + mini progress StatBar. Hover brackets.
- ModuleList rows: ModuleCard component exactly. Toggle animates 200ms. Expand settings = smooth height reveal via clip (alpha+slide, 200ms).
- Search: input panel w/ ACCENT edge on focus; match substring highlighted ACCENT@20% bg.

### 6.4 `StatusUI` / `SettingsUI` / `HelpUI` / `PresetsUI` / `BuildUI`
- Conform to components. Two-column Status layout stays but panels become chamfered, stats go mono, headers use SectionHeader. Settings rows: label left / control right, 32px rhythm.

---

## 7. RESOURCE PACK SCOPE (`minecraft-resource-pack` skill governs)

Pack ID: `voidfall-theme`. Format targets 1.21.1 (pack_format 34).

| Area | Assets | Direction |
|------|--------|-----------|
| **Fonts** | `font/russo_one.ttf`, `chakra_petch.ttf` + `font/default.json` providers | Instant brand uplift everywhere |
| **GUI** | `gui/sprites/` widgets: buttons(normal/hover/disabled), toggles, sliders, container borders — chamfered cyan-edged, matching §5 | Replaces vanilla gray |
| **Items** | Blaze rod → Voidfall Wand (cyan filament, dark core); totem, gapple accents | Keep readable at 16×16 |
| **Blocks** (phase 2) | Ores get faint cyan emissive speckle; NOT full retexture | X-ray-friendly consistency |
| **Sky/Environment** (phase 3) | End sky tint toward void-navy | Subtle |
| **HUD icons** | heart/hunger/armor recolors to palette | Coherence |

Generation: Pollinations prompts per `pollinations-ai` skill library, then hand-pixel-downscale to 16×16/32×32 with palette lock to §2 tokens.

---

## 8. LAUNCHER TUI THEME (`longtermgoal.md` Approach D)

- Colors: exact §2 tokens mapped to ANSI 256/truecolor. Border=LINE, accent=ACCENT, ok/warn/error semantic.
- Layout: same chamfer philosophy via `╭─╮ │ ╰─╯` replaced with square `┌─┐│└─┘` + corner `◆` markers.
- Tabs: `MODULES ▏ACCOUNTS ▏LLM ▏LOGS` — active tab ACCENT underline bar.
- Progress bars: `▰▰▰▱▱` ACCENT fill / LINE empty.
- Splash ASCII: "VOIDFALL" figlet-style in ACCENT, version mono under.

---

## 9. POLLINATIONS REFERENCE BATCH (run once before coding)

Generate to `pollinations-ref/v2/` (1920×1080 unless noted), using prompt template: `{subject}, deep void terminal aesthetic, near-black navy #0a0a1e surfaces #10122a, single cyan-teal accent #00d4aa used sparingly, chamfered angular panels with corner brackets, hairline borders, technical schematic details, monospace data readouts, minimal glow, OLED dark mode, high contrast, no purple, no rounded corners, retro-futuristic military HUD`

1. `menu-hero.png` — main menu layout
2. `hud-overlay.png` — in-game HUD composition  
3. `module-list.png` — module cards + toggles
4. `settings.png` — settings rows
5. `wand-icon.png` (512²) — item texture ref
6. `gui-kit.png` (1024²) — widget sprite sheet ref

---

## 10. BUILD ORDER TODAY (sequential, each gates the next)

1. ☐ `VoidTheme` v2 tokens + reduced-motion flag → config
2. ☐ `VoidGlyphs.java` — all 24 glyphs (kills every emoji)
3. ☐ `VoidRender` v2 — Panel/Button/Toggle/Card/StatBar/Chip/Tooltip/SectionHeader/CornerBrackets + starfield + static-noise cache
4. ☐ Font bundling + provider JSON (resource pack skeleton `voidfall-theme`)
5. ☐ `HudOverlay` rebuild → test in-game
6. ☐ `VoidUI` rebuild → test
7. ☐ `ModulesUI` + `ModuleListUI` rebuild → test
8. ☐ `StatusUI`/`SettingsUI`/`HelpUI`/`PresetsUI`/`BuildUI` conform
9. ☐ Pollinations batch → pick refs → GUI widget sprites → pack
10. ☐ Item textures (wand first)
11. ☐ Launcher TUI theme constants doc update
12. ☐ Full pass: `/voidfall selftest` + `/voidfall quality` + screenshot review vs refs

**Gate between 5/6/7: user screenshots or "looks right".**

---

## 11. PRE-DELIVERY CHECKLIST (every screen, from pro-max)

- [ ] Zero emoji characters in rendered UI
- [ ] All clickable elements have hover state ≤150ms
- [ ] Contrast: body text ≥4.5:1, primary ≥7:1
- [ ] Exactly ≤1 ambient animation per screen
- [ ] Entrance stagger ≤12 items then instant
- [ ] Focus/keyboard nav visible ring
- [ ] `reducedMotion` honored
- [ ] No purple, no rounded-only identity, no per-frame `Math.random()`
- [ ] Cyan coverage <10% of pixels
- [ ] Chamfer + bracket language consistent

---

*Version: v2.0 — supersedes all prior HUD/UI attempts. If an implementation conflicts with this file, THIS FILE WINS.*
