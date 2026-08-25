# VOIDFALL — VISUAL ROADMAP v2 · "THE DESCENT"
> **Supersedes VISUAL_OVERHAUL.md as the forward plan.** That doc (v1) shipped: black lock, VoidMotion, cascade menu, HUD pass, lists pass, pack v3. It is now the *baseline*, not the ceiling.
> Status: **IN PROGRESS — P0–P4 + P5 sweep SHIPPED (same-session build, all green):** failsafe renderer (VoidScreen), LRU-capped motion maps, spring engine + fling/rubber-band scroll, recalibration wave + Specimen Gallery (`/voidfall fx`), Living Void backdrop (5 layers + events), VoidWidgets v3 (slider/dropdown/modal/ring), keyboard focus + shortcut registry, Command Palette (Ctrl+K / `O`), cursor motes, milestone bursts. Remaining: P2 texture-grade nebula, widget rollout to all screens, P6 HUD docking, P7 sound kit/theme engine, P8 clip gates.
> Phase 0 exists because the client crashed. Stability is a visual feature: a beautiful UI that crashes is a screenshot, not a UI.
> **REV 2 — skill-audited:** consulted `ui-ux-pro-max` (119 UX guidelines, motion/GSAP catalog), `ux-toolkit` (game-UI/interaction patterns), `performance-smell-detection` (Java hot-path smells), `minecraft-testing`/`minecraft-resource-pack`/`minecraft-imagegen`. Changes are marked **[SKILL]** throughout and summarized in §15.

---
## 0.1 THE VISIBILITY CRISIS — why you "didn't see 60 micro-interactions"

Honest audit, three causes:

1. **Whisper intensity.** v1 specs like "1px shift, 60ms" are physically invisible at 60fps. A 1px change reads as antialiasing jitter, not interaction. The spec was technically shipped and perceptually absent.
2. **No proof surface.** Interactions live on 6+ screens; nobody sees hover ticks unless they hover slowly. There was no place to *see the catalog*.
3. **No verification harness.** qa_check greps for anchor strings — code existing ≠ effect visible.

**Fixes, all mandatory:**
- **L11 — Intensity floor:** every interaction must move ≥2px, or ≥15% alpha/color delta, or ≥60ms of a ≥25% color shift. Below that = banned (it doesn't exist).
- **L12 — Video-verifiable:** if a screen-recorded clip at 30fps can't show the effect, the interaction isn't shipped. Grade sheet requires clips, not code greps.
- **§4.9 Specimen Gallery** — `/voidfall fx` opens a built-in gallery screen that fires every catalog interaction on demand, grouped, labeled, replayable. The catalog becomes visible in one place.
- **§4.8 Recalibration table** — every whisper-scale v1 value gets re-tuned up to the floor.

---

## 0. THE LAWS — extended canon

The v1 laws stand (gravity points down · black means black · cyan is the only color · no emoji · ambient budget). New laws join them:

| # | Law |
|---|---|
| L6 | **Nothing snaps.** Every state change is a spring. If it can be interrupted mid-flight, it must be. |
| L7 | **Zero allocation in render loops.** No `new` per frame on the hot path. Object pools or static scratch. |
| L8 | **The UI never crashes the game.** Any render-path exception falls back to a plain screen + log. Failsafe renderer is mandatory before any Phase 1 work ships. |
| L9 | **Vanilla widgets are banned** in Voidfall surfaces. If we draw it, we own every pixel of its behavior. |
| L10 | **Motion has mass.** Big things move slow and settle heavy. Small things flick. Nothing moves at one uniform speed. |
| L11 | **Intensity floor.** ≥2px, or ≥15% alpha/color delta, or it doesn't ship. Invisible feedback is no feedback. **[SKILL: ux "instant state changes" + visibility crisis §0.1]** |
| L12 | **Video-verifiable.** Effects must survive a 30fps clip. Graded from clips, not code. |
| L13 | **Exit faster than enter.** Exits run ~0.7× enter duration, always. v1 already did this by accident; now it's law. **[SKILL: gsap/motion]** |
| L14 | **MAXIMAL MOTION, CHOREOGRAPHED.** The void never sits still — motion volume *is* the identity. The enemies are not "too much", they are **chaos and jank**: identical feedback never stacks on the same element (a new effect replaces the running one), everything obeys gravity + springs, and the frame budget holds. If it moves and it is smooth, ship it. **[REV 2: user overrule — the ux skill's restraint guidance deliberately rejected; maximalism is the brand]** |
| L15 | **No overshoot on data.** `WOBBLE`/back-out easing is for cards, toggles, knobs — never list rows or dense tables; overshoot reads as sloppiness on informational UI. **[SKILL: gsap "back.out on dense data tables"]** |
| L16 | **Contrast floor.** Body text ≥4.5:1 on its surface, captions ≥3:1. TEXT_3 (#5C5C64, ≈2.9:1 on black) is caption/hint only — never body. Audited by script. **[SKILL: ux accessibility priority #1]** |
| L17 | **Keyboard-first.** Every interaction reachable without a mouse; focus always visible (2px brackets, 3:1). H14 graduates from OPEN to a full phase (§4.8 KV). **[SKILL: ux focus states — High severity]** |

---

## 1. PHASE 0 — STABILITY GATE (before any new pixels)

The crash comes first. A roadmap built on a crashing client is fiction.

| # | Task | Exit criteria |
|---|---|---|
| 0.1 | **Crash triage**: pull `logs/crash-reports/*.txt`, identify the stack, fix root cause | crash not reproducible after 20 open/close cycles |
| 0.2 | **Failsafe renderer**: wrap every custom Screen's `render()` in try/catch → on exception, render a bare fallback (black + text) and log once | any forced exception in a screen = ugly-but-alive, never a crash |
| 0.3 | **Render-path audit** — **[SKILL: performance-smell-detection, concrete smells]**: unbounded collections (🔴 `ARMS`/`ANIM`/`visMap`/`chipPrev` grow forever → cap 512 + LRU evict), boxing in hot path (🔴 `HashMap<String,Long>` boxes every query → primitive scratch arrays / pooled entries), streams in render (🟡 `modules.stream().filter()` runs per-frame in `ModuleListUI.render` + `VoidUI.activeCount()` → precompute on tick), string concat in render loops (🟡 status lines build per-frame → cache dirty), regex compile in loop (🔴 none found — keep it that way, qa_check enforces) | zero `new` in per-frame paths; all maps capped; streams/concat hoisted out of render |
| 0.4 | **Null walls**: every `mc.player` / `client` dereference in render paths guarded | 10 min of world join/leave spam, menu open/close across dimension change: zero errors |
| 0.5 | **Frame budget baseline**: measure current UI cost (Spark/profiler) | menu frame ≤ 3ms, HUD frame ≤ 1.5ms at 1080p |
| 0.6 | **Interaction verification harness** — **[SKILL: minecraft-testing]**: scripted input-driver test that opens every screen, hovers/clicks/types, asserts no exceptions and screenshots each state | harness runs green in CI-style local run; screenshots archived as the v1 "before" evidence |
| 0.7 | **git init + initial commit** (from handoff.md — the corruption incident happened with zero version control) | repo committed; never run bulk replaces outside git again |
| 0.0 | **Crash triage** — pull the crash report from the game instance's `logs/crash-reports/`, fix root cause | crash not reproducible across 20 open/close cycles |

**Gate 0:** 30-minute stress session (menu↔world↔lists×50, toasts×20, search typing×200) with zero crashes and frame budget met. *Then we earn the fun.*

---

## 2. THE LIVING VOID — background v2

The current starfield is 150 static seeded pixels. That's a placeholder. The void should feel **deep enough to fall into**.

### 2.1 Depth layers (replaces static starfield)

| Layer | Content | Count | Drift | Alpha | Notes |
|---|---|---|---|---|---|
| L0 | Nebula sheets | 2 × 512² fBm noise textures | 1–2 px/s diagonal | ≤ 6% | precomputed once, screen-blend, cyan-gray |
| L1 | Far stars | 220 | 2 px/s ↓ | 20–38 | 1px, no twinkle |
| L2 | Mid stars | 90 | 4 px/s ↓ | 50–90 | 1px, sine twinkle ±15%, 3–7s periods |
| L3 | Near stars | 30 | 7 px/s ↓ | 120–180 | 1–2px, twinkle, rare 4-point cross flare (2px arms) |
| L4 | Dust motes | 40 | 12 px/s ↓ + 1px horizontal sway | 30–60 | 1px cyan-gray, the eye reads "we are moving" |

- All layers **wrap vertically** — drift is infinite, zero pop-in.
- Parallax responds subtly to cursor: layers shift ±2/4/6px against cursor position (eased 400ms). The void leans when you look.
- Master toggle `voidDepth` (off = current static field) for low-end machines.

### 2.2 Events (the sky is alive, on a budget)

| Event | Cadence | Spec |
|---|---|---|
| **Star** (exists, keep) | 15–30s | 1px streak, 30° off vertical, 400ms |
| **Shower** | 90–180s | 5–9 stars in one quadrant over 1.2s, 60–120ms apart, shared angle |
| **Comet** | ~1 per session (4–6 min) | 3px white-cyan head, 60px decaying tail, crosses 40% of screen height in 900ms, silent |
| **Wisp bloom** | ~1 per 2 min | one nebula region brightens +30% over 4s, fades over 6s |

Budget law: events are **menu-only** (in-world HUD never runs sky events — frame budget belongs to the game).

### 2.3 Finish layers
- **Vignette**: precomputed radial gradient, edges −35% luminance. The screen is a porthole.
- **Film grain**: 128² noise, 2 alternating frames @ 8fps, alpha 3/255. Barely there. Kills banding on the black.
- **Bottomless gradient**: extra −20% luminance in the bottom third. The dark is deeper *below*. Always.
- **Scanline pass** (optional toggle): 2px-pitch 2% alpha horizontal lines, static. CRT terminal ghost.

### 2.4 Backdrop performance contract
- ≤ 6 texture binds/frame for the entire backdrop.
- All noise/nebula/grain textures generated once at startup into a single atlas.
- Layer compositing cost target: **≤ 0.8ms** at 1080p. Measured, not vibes.

---

## 3. MOTION ENGINE v2 — springs, not tweens

`VoidMotion` v1 is time-boxed tweens: fixed duration, fixed curve, uninterruptible. v2 replaces the *feel* of everything:

### 3.1 Damped spring core
```
accel = stiffness * (target - pos) - damping * vel
vel += accel * dt;  pos += vel * dt
```
| Preset | stiffness | damping | Feel | Used for |
|---|---|---|---|---|
| `SNAP` | 320 | 26 | instant, no overshoot | state colors, alpha |
| `FALL` | 140 | 15 | the v1 fall, but interruptible | panels, rows, toasts |
| `HEAVY` | 90 | 13 | slow settle, lands with weight | modals, screen containers |
| `FLICK` | 420 | 30 | 1-frame flick | glyph hops, ticks |
| `WOBBLE` | 150 | 9 | one visible overshoot | toggles, knobs, likes |

### 3.2 What springs unlock
- **Interruptibility**: reverse a fall mid-air; velocity carries through. Clicking fast feels *obedient*.
- **Velocity inheritance**: release a drag → element keeps its velocity, decays via spring into its slot.
- **Scroll v2**: fling with velocity tracking, friction 0.92/frame, **rubber-band** at both ends (overshoot allowed to 40px, resistance ramps 0.3). Current scroll is a dead lerp; this is the single biggest "feels alive" upgrade.
- **Press-drag on sliders/knobs**: value follows finger 1:1 with rubber-band at limits, snaps via spring on release.
- **Per-element mass** (L10): modal = mass 2.2, tile = 1.0, glyph = 0.4. Same spring preset, different weight.

### 3.3 API shape (VoidMotion v2)
```java
spring(key, target)          -> float pos   // auto-creates spring w/ default preset
spring(key, target, preset)  -> float pos
springVel(key)               -> float       // for stretch/squash effects
interrupt(key, preset)                      // re-target keeping velocity
```
- v1 `progress()/fallIn()` stay as thin wrappers over `FALL` springs so existing call sites migrate free.
- Reduced motion: springs resolve to target in 1 frame. Nothing else changes.

---

## 4. MICRO-INTERACTION CATALOG V2

v1 shipped the floor. This is the ceiling. IDs continue from v1; **every item is a requirement of its phase, graded at Gate 8.**

### 4.1 Hover v2 (HV)
| ID | Interaction | Spec |
|---|---|---|
| HV01 | **Magnetic cursor** | within 24px of a control, it leans up to 2px toward the cursor, spring `FALL` |
| HV02 | **Per-glyph repel** | label glyphs within 12px of cursor shift 1px away, settle 150ms after leave |
| HV03 | **Corner bracket orbit** | brackets rotate their draw order TL→TR→BR→BL on each new hover, 180ms |
| HV04 | **Depth shadow** | hover lifts element 2px AND drops a 1px 40%-alpha void shadow beneath — it floats |
| HV05 | **Neighbor parallax** | siblings shift 1px *away* from the hovered element (spatial pressure) |
| HV06 | **Scan preview** | list rows show a 2px accent scanline sweeping their card once per hover-in |
| HV07 | **Cursor ring** | custom cursor: 3px crosshair dot + 12px ring; ring shrinks to 8px over interactive elements, spring `SNAP` |

### 4.2 Press / Hold / Gesture v2 (PV)
| ID | Interaction | Spec |
|---|---|---|
| PV01 | **Void-pull click** | click inverts a 24px radial disc under cursor for 90ms — a gravity blip, not a ripple |
| PV02 | **Press sink + shadow collapse** | +1px sink AND shadow from HV04 collapses to 0 — mass lands |
| PV03 | **Hold-to-confirm** | destructive actions (STOP ALL, delete preset): hold 600ms, accent ring fills clockwise, tick at 25/50/75%, release early = abort with 120ms unwind |
| PV04 | **Shake v2** | STOP ALL abort/exec: 3-cycle 1px shake with spring return (not fixed keyframes) |
| PV05 | **Scanline sweep v2** | 1px accent line top→bottom 90ms, but *bends* 1px toward click point |
| PV06 | **Bracket flash + eject** | corners flash white-accent 60ms then eject 2px outward, spring back |
| PV07 | **Drag-anywhere scroll** | press-drag on any list = scroll (mobile rule), with PV-fling |

### 4.3 Text v2 (TV)
| ID | Interaction | Spec |
|---|---|---|
| TV01 | **Decode v2** | v1 scramble, but locked glyphs flash accent for 60ms at lock-in — the word *assembles* |
| TV02 | **Number roll** | odometer: digits roll vertically in a 9px column, spring `FALL`, for all tickers (replaces fade-tick) |
| TV03 | **Caret v2** | search caret = 2px accent bar with soft blink (alpha 100↔255 at 530ms) + 1px stretch on type |
| TV04 | **Type-ahead ghost** | search shows best match as 40%-alpha ghost text inline; TAB accepts |
| TV05 | **Error text shake** | invalid input: 2-cycle 1px horizontal shake + red flash 120ms |

### 4.4 Lists v2 (MV)
| ID | Interaction | Spec |
|---|---|---|
| MV01 | **Sticky category headers** | section headers dock to top edge with 1px accent under-rule while their section is in view |
| MV02 | **Reorder spring** | (config lists) drag row → others spring open to make room, drop settles with `WOBBLE` |
| MV03 | **Multi-select sweep** | shift-click range: selection bar falls down the range 8ms/row |
| MV04 | **Row detail peek** | hover 400ms → row expands 8px revealing one-line detail, no click needed |
| MV05 | **Empty-state constellation** | zero results: faint star constellation draws in the empty area + "no signal" in TEXT_3 |
| MV06 | **Bulk action bar** | select >1 → bottom bar falls in with count + actions; dismisses by sinking |

### 4.5 Windows / Modals / Nav v2 (WV)
| ID | Interaction | Spec |
|---|---|---|
| WV01 | **Modal = meteor** | backdrop dims to 70% black; panel falls from −24px with `HEAVY` spring + shadow; scrim click = panel sinks, backdrop lifts |
| WV02 | **Stacked sinks** | closing a modal while a toast dies: both sink on independent springs — gravity never queues |
| WV03 | **Tab underline spring** | accent underline slides between tabs with velocity (overshoots 2px on long jumps) |
| WV04 | **Breadcrumb fall** | sub-screen breadcrumb trail: each level drops in 40ms apart; back = levels sink |
| WV05 | **Split-flap transitions** | screen change: old content splits into 8px horizontal strips, strips sink at staggered 12ms (the terminal tears down) |

### 4.6 HUD v2 (UV)
| ID | Interaction | Spec |
|---|---|---|
| UV01 | **Event feed** | right-edge kill-feed style: module events fall in, expire by sinking, max 5 |
| UV02 | **Damage direction** | 20px accent arc on the hit side of a ring around crosshair, fades 400ms |
| UV03 | **Panic hold** | K hold 400ms → radial ring fills → all modules stop → screen edge flashes ERROR once |
| UV04 | **XP burst** | level up: 6 motes burst from XP readout and fall (gravity!) with `WOBBLE` |
| UV05 | **Panel breathing** | panels' border alpha breathes ±4% at 8s — alive, subliminal (counts as HUD's one ambient) |

### 4.7 Ambient v2 (AV) — budget still law
| ID | Interaction | Spec |
|---|---|---|
| AV01 | **Void pulse** | every 20s the entire backdrop luminance breathes ±2% over 3s — the void inhales |
| AV02 | **Logo drip v2** | the S04 droplet returns every 90s on the menu, single, silent |

### 4.8 Wave 2 — keyboard, cursor, gestures, data, feedback **[SKILL: ux-toolkit keyboard-shortcuts/modal/drag-drop/status-viz]**

| ID | Group | Interaction | Spec |
|---|---|---|---|
| KV01 | Keyboard | **Focus brackets** (fixes v1 H14) | persistent corner brackets on keyboard-focused control, 2px offset, 3:1 contrast, never removed — replaces hover brackets while tabbing |
| KV02 | Keyboard | Tab-order sweep | Tab order = visual order everywhere; first Tab on a screen draws a 1-frame accent sweep down the focus chain |
| KV03 | Keyboard | Type-ahead jump | typing in any list jumps selection to first match, row flashes accent 100ms |
| KV04 | Keyboard | **Shortcut registry** | hold `?` (or `/`): keybind cheat-sheet overlay falls in, grouped, dims backdrop — the client teaches itself |
| KV05 | Keyboard | Arrow nudge (HUD edit) | focused HUD panel nudges 1px/arrow, 8px with Ctrl — keyboard alternative to drag |
| KV06 | Keyboard | Modal focus trap | open modal: focus falls into first control; Tab cycles inside; close returns focus to opener with 120ms bracket echo |
| KV07 | Keyboard | Enter/ESC affordance | footer of every modal shows `[ENTER] confirm · [ESC] sink` in TEXT_3 |
| CV01 | Cursor | **Custom cursor** | 3px crosshair dot + 12px ring; ring shrinks to 8px over interactives (spring `SNAP`), turns accent on click |
| CV02 | Cursor | Cursor motes | 3-pixel decaying trail, only while moving fast (>15px/frame), pooled, budget 6 live |
| CV03 | Cursor | Precision mode | hold SHIFT: cursor ring doubles, movement 1:2 — for HUD edit and sliders |
| SV01 | Scroll | Fling | velocity tracking, friction 0.92/frame |
| SV02 | Scroll | Rubber-band | overscroll allowed 40px, resistance ramps 0.3, springs back `FALL` |
| SV03 | Scroll | Scrollbar drag | thumb is grabbable; while dragging it grows 2→4px wide |
| SV04 | Scroll | Edge glow | at scroll limits, the pressed edge shows a 6px accent gradient @ 12% |
| GV01 | Drag | Ghost preview | dragged element renders as 60%-alpha ghost at cursor; original slot shows dashed bracket |
| GV02 | Drag | Drop bloom | valid drop target: brackets bloom outward 2px + accent border 100% |
| GV03 | Drag | Lift shadow | dragged card gains HV04 shadow ×2 — it's off the table |
| NV01 | Data | Odometer digits | TV02 everywhere: session strip, stat cards, palette counts |
| NV02 | Data | Delta chips | ▲/▼ chip beside changed stats, accent/error, fades 400ms |
| NV03 | Data | Sparkline draw-in | charts draw left→right 300ms on open, latest point pulses once |
| NV04 | Data | Milestone burst | round numbers (100/1000 diamonds): 6 motes burst from the number and fall |
| FV01 | Feedback | Success draw | check glyph draws in (stroke reveal 120ms) + chime |
| FV02 | Feedback | Error state | red border + TV05 shake + buzz; error text sits *under* the field, never a title-only error |
| FV03 | Feedback | Progress ring | any wait >400ms shows a draining ring around the triggering element |
| FV04 | Feedback | Skeleton fall-in | loading lists: placeholder rows fall in staggered, shimmer 2% alpha |
| FV05 | Feedback | Empty states | zero-result lists get the MV05 constellation + one actionable hint |
| FV06 | Feedback | Copy/export flash | X04 finally wired: source text flashes accent 400ms + "COPIED" chip falls in |
| LV01 | Loading | World-join v2 | U02 scanline reveal upgraded: panels materialize with 1px accent leading edge |
| LV02 | Loading | Dimension wipe | dimension change: full-screen void wipe — black rises from bottom 200ms, falls away revealing new world |
| LV03 | Loading | Screen teardown | WV05 split-flap strips on nav away from heavy screens (lists, settings) |
| ZV01 | Inspect | Long-press inspector | hold 400ms on any module row: detail card springs open (scale 0.94→1 `HEAVY`) with description, deps, sparkline, recent log |

### 4.9 PROOF — recalibration + the Specimen Gallery **[the "make them work" phase]**

**Recalibration table** — every v1 whisper re-tuned to the L11 floor (old → new):

| v1 item | Was | Becomes |
|---|---|---|
| H01 hover lift | −2px | −3px + HV04 shadow (shadow is what sells lift) |
| H06 glyph hop | 1px | 2px, spring `FLICK` |
| H07 underline sweep | 1px | 2px, 160ms, accent 200 alpha |
| H09 cursor parallax | 1px clamp | 2px clamp, eased 200ms |
| H12 row indent | 3px | 4px |
| H13 neighbor dim | 80% | 70% |
| H11 hover tick | 20% vol | 30% vol, pitch-mapped (§9) |
| D02 drip | 1px, 3px fall | 2px particle, 4px fall, 220ms |
| D05 heartbeat | ±1px hop | 2px hop + 20% brighten, double-thump kept |
| D06 value flash | 100ms | 140ms, flash to ACCENT_HI not ACCENT |
| M04 chip crossfade | 80ms | 120ms with 1px rise on the incoming chip |
| M10 scrollbar idle | fades to 20% | fades to 25%, thumb widens while active |
| S03 letter overshoot | 1px | 2px (matches §2 spec) |
| U01 row descend | clamp 26px | full slot-depth travel, no clamp |
| T01 knob slide | linear ease | `WOBBLE` spring (real overshoot past track end) |

**The Specimen Gallery — `/voidfall fx`** (flagship #2):
- A built-in screen: every catalog interaction as a labeled, replayable specimen tile. Press a tile's hotkey → the effect fires on a demo element, name + ID + spec shown beneath.
- Grouped tabs: HOVER · PRESS · TEXT · LISTS · WINDOWS · HUD · AMBIENT · KEYBOARD · DATA.
- "PLAY ALL" runs the entire catalog in sequence with a progress ring (FV03) — the 60-interactions claim becomes a 90-second video you can literally watch.
- Reduced-motion mode: gallery shows each effect's instant-state end frame instead.
- This screen is also the regression harness: qa_check v2 drives it via the 0.6 input harness and diffs screenshots.

**Per-screen clip checklist (L12):** each of the 6 surfaces gets a scripted 30–60s capture: menu, module list, settings, status, HUD world-join, toasts. Clips archived in `imagegen/gate_clips/`. A gate without clips is not a gate.

---

## 5. WIDGET LIBRARY V3 — we own every pixel (L9)

Vanilla widgets die in Voidfall surfaces. Full custom set, each with hover/press/focus/disabled/reduced-motion states:

| Widget | Signature spec |
|---|---|
| **Slider v3** | 2px track, 10px chamfered knob, tick marks every step, **value bubble** floats above while dragging, tick "click" sound per detent, rubber-band at limits |
| **Dropdown v3** | panel falls open from the control (gravity), options cascade 25ms apart, selected row carries a 2px accent left-bar, type-to-jump, closes by sinking |
| **Searchable combo** | dropdown + inline filter row (M06 rules apply inside) |
| **Tabs** | WV03 underline spring + inactive tab labels dim to TEXT_3 with 200ms spring |
| **Switch v3** | knob with 2-ghost trail (v1 T03, now real), ON = accent under-glow bloom 60ms, track shows micro-ticks |
| **Keybind capture** | "PRESS KEY" state: brackets orbit the field while listening, ESC cancels, conflict = TV05 shake + red |
| **Palette picker** | swatches ONLY from the locked palette + semantic set; custom colors are impossible by law |
| **Modal v3** | WV01; optional input row; Enter confirms (accent flash), ESC sinks |
| **Toast v3** | progress **ring** around leading glyph replaces bottom bar; ring drains clockwise; error = ring red + shake |
| **Sparkline** | 60-sample micro-graph (TPS, XP/h, blocks/h) in Status cards; 1px accent line, 20% area fill, updates with TV02 roll on latest value |
| **Stat card v3** | label caps TEXT_3 + big tabular number + sparkline + delta chip (▲ accent / ▼ error) |
| **Radial panic** | hold K (UV03): 5-slot radial menu blooms around cursor (spring open 160ms), release selects, ESC sinks |

---

## 6. FLAGSHIP — THE COMMAND PALETTE (`Ctrl+K`)

The feature that makes it feel like a terminal from a better future.

- **Open**: Ctrl+K anywhere (menu or world). Backdrop dims, palette falls in from −20px `HEAVY`, 380ms, input focused with TV03 caret.
- **Search**: fuzzy subsequence match across **modules, settings, presets, screens, commands**. Scoring: prefix > word-start > subsequence; recency boost ×1.2.
- **Results**: max 8, cascade-fall 30ms apart, match substring highlighted M07-style, right-aligned kind chip `[MODULE] [SETTING] [GO]`.
- **Actions**: Enter runs; modules toggle with their M01/M03 fanfare; settings deep-link (list opens pre-expanded to that row, MV04 peek fires once).
- **Memory**: last 5 actions under "RECENT" when query empty.
- **Close**: ESC or run → palette sinks, world/menu lifts.
- Budget: open-to-interactive ≤ 420ms; keystroke-to-results ≤ 1 frame (prebuilt index, zero allocation per keystroke).

---

## 7. HUD v3 — docked, editable, alive

- **Docking zones**: corners + edges; panels snap to 8px grid; while dragging in edit mode, alignment guides flash when panel center crosses screen thirds.
- **Edit mode v2**: grid overlay (2% alpha), drag with spring-follow 1-frame lag, ghost outline at snap target, "SAVED" chip falls in on release.
- **Fake depth**: panels get HV04-style 1px under-shadow + 2% luminance lift on the top edge — physical cards on glass, not text on world.
- **Context strips**: safety strip becomes a full-width 3px bottom-edge bar option (the void's horizon), breathing only under threat (budget preserved).
- **In-world cost contract**: HUD total ≤ 1.5ms/frame; sky events never run in-world (§2.2).

---

## 8. TYPOGRAPHY & ICONOGRAPHY

- **Roles**: Display = Russo One (wordmark, screen titles, stat numbers). UI = Chakra Petch. Caps labels letterspaced +1px, TEXT_3.
- **Tabular numbers**: all tickers/stats render digits from a fixed-width glyph run (custom 0-9 bitmap provider at 6px) — no more dancing numbers.
- **Scale**: 18 display / 11 section / 9 body / 8 caption. Line-height 1.25. Nothing smaller than 8. Ever.
- **Glyph system v2**: expand VoidGlyphs to a 32-glyph set on a strict 1px grid: nav, module categories, HUD, feedback (check/x/warn/pause/play), objects (wand, chest, ore, mob). Every glyph hand-drawn at 8², scaled ×1/×2 only. Emoji stay banned forever.

## 9. SOUND DESIGN — the audible fall

| Event | Sound | Rule |
|---|---|---|
| Hover tick | 6ms filtered click | 20% vol, pitch varies ±8% by element width (big = low) |
| Click | current click | pitch +4% on small controls |
| Toggle on/off | pair (exists) | on = rising 5th, off = falling |
| Screen fall-in | soft whoosh, lowpass | volume by panel count, 35% cap |
| Sink-out | reverse whoosh | 25% |
| Modal land | sub-thump | 30%, only on `HEAVY` settle |
| Drip | single water tick | 15%, pitch by bar height |
| Error | 2-cycle buzz | 40%, never longer than 180ms |
| Success | 3-note chime | accent-pitched, 30% |
| Palette open | airlock | 35% |
| Comet/shower | — | **silent. the sky does not talk** |

All UI sounds: max simultaneous 4, global UI bus at 80%, per-event rate limits (hover 300ms, click 80ms).

## 10. THEME ENGINE

- Runtime theme switch (Default / Neon / Light) with a **cross-dissolve**: all colors spring `SNAP` to new tokens over 300ms — the client re-tints itself live.
- `VoidTheme.validate()` enforces the black lock at load: any dark surface with blue hue > 2% gets rejected + logged. Broken themes cannot render.
- Accent is data, not code: swapping `ACCENT` re-tints glint, brackets, drips, charts everywhere (single source).

---

## 11. PERFORMANCE BUDGETS (hard numbers, measured at 1080p)

| Surface | Budget | Measured by |
|---|---|---|
| Menu backdrop (all layers) | ≤ 0.8ms | Spark section profiling |
| Menu total frame | ≤ 3ms | ditto |
| HUD total frame | ≤ 1.5ms | ditto |
| Command palette keystroke | ≤ 0.3ms | prebuilt index, no alloc |
| Particles (all systems) | ≤ 220 live | pooled, LRU cull |
| Motion map entries | ≤ 512 | LRU eviction |
| Texture binds for UI frame | ≤ 12 | atlas everything static |
| GC in render loop | **zero allocation** | L6 — audited by grep in qa_check v2 |

## 12. BUILD ORDER

| Phase | Deliverable | Gate (all must pass) |
|---|---|---|
| **P0** | Stability: triage crash, failsafe renderer, smell audit 0.3, input harness 0.6 | 30-min stress, zero crashes, budgets met, harness green |
| **P1** | Spring engine + scroll v2 + migration of v1 call sites | every v1 interaction interruptible; scroll flings |
| **P1.5** | **PROOF**: recalibration table §4.9 + Specimen Gallery `/voidfall fx` + per-screen clips | every recalibrated effect visible in clips; gallery PLAY ALL runs clean |
| **P2** | Living Void backdrop + events + finish layers | §2 contract numbers met; side-by-side vs v1 is a knockout |
| **P3** | Widget library v3 core: slider, dropdown, tabs, modal, switch, toast v3 | each widget passes hover/press/focus/disabled/reduced matrix |
| **P3.5** | **Keyboard-first**: KV01–KV07, focus system, contrast audit (L16/L17) | full menu walkthrough, zero mouse; contrast script green |
| **P4** | Command palette | §6 budget met; 50-action fuzz session |
| **P5** | Micro-interaction sweep v2: HV/PV/TV/MV/WV/UV/AV + wave-2 KV/CV/SV/GV/NV/FV/LV/ZV | catalog coverage ≥ 95% in qa_check v2 **+ clips for every item** |
| **P6** | HUD v3: docking, edit mode, event feed, panic radial, KV05 nudge | edit-mode session: 10 repositions (mouse + keyboard), zero desync |
| **P7** | Sound kit + theme engine + tabular numbers | sound matrix complete; live theme switch clean |
| **P8** | Full grade + screenshot gate vs §4 catalog line-by-line — **[SKILL: ux-toolkit]** dispatch parallel reviewers (`interaction-reviewer`, `game-ui-reviewer`, `settings-reviewer`) against the clips before sign-off | §13 grade sheet + reviewer sign-off |

Gate rule from v1 stands: **no phase ships without its gate.** Screenshot review per phase, in-game, no exceptions.

## 13. GRADE SHEET v2 (how this doc is enforced)

A surface ships only when: zero emoji ✓ black-lock colors ✓ zero render-loop allocation ✓ every applicable §4 interaction present **and visible in a clip** (L11/L12) ✓ springs interruptible ✓ maximal motion holds the frame budget (L14) ✓ no stacked identical feedback ✓ no overshoot on data rows (L15) ✓ contrast L16 ✓ keyboard-complete L17 ✓ falls-in/sinks-out, exits faster than enters (L13) ✓ budgets §11 met ✓ failsafe path proven (force-exception test) ✓.

## 14. ANTI-ROADMAP — what we are NOT doing

- Real blur/bloom shaders on GUI (unstable across drivers — fake depth instead, §7)
- Rounded corners. Ever. Chamfers are the geometry.
- Gradient decoration (gradients only where they model *light or depth*, never as paint)
- Parallax in-world HUD (frame budget belongs to the game)
- Emoji, pixel-art memes, animated logos, splash-text jokes, "gamer" fonts
- Any animation longer than 450ms that isn't a deliberate hero moment
- **Invisible interactions** — sub-2px, sub-15% "feedback" (L11). If we can't see it, we don't count it, we don't ship it, we don't claim it.

## 15. REV 2 CHANGELOG — what the skills changed

| Source | Finding | Change made |
|---|---|---|
| `ux-guidelines` (accessibility = priority #1) | focus rings, keyboard nav, contrast were gaps (H14 was OPEN; TEXT_3 fails 4.5:1) | **L16/L17 laws + P3.5 phase + KV01–KV07 catalog** |
| `ux-guidelines` (excessive motion = High) | 100+ interactions risks noise | **L14 motion discipline** — one hero/screen, feedback never stacks |
| `motion.csv` (GSAP presets) | validated 20–40ms staggers + cap; **back.out reads sloppy on dense data** | **L15** — WOBBLE banned on list rows; stagger numbers confirmed |
| `motion.csv` | exit-faster-than-enter principle | **L13** law |
| `ux-guidelines` (success/error feedback, silent failures) | X04 copy feedback was OPEN; errors title-only | FV01/FV02/FV03/FV06 catalog; errors move under fields |
| `performance-smell-detection` | unbounded maps 🔴, boxing 🔴, streams-in-render 🟡, concat 🟡 | Phase 0.3 now names the exact smells + files to kill |
| `ux-toolkit` (parallel reviewers, game-UI patterns) | no independent review pass | P8 dispatches `interaction-reviewer`/`game-ui-reviewer`/`settings-reviewer` on gate clips |
| `ux-toolkit` (keyboard-shortcuts-patterns) | shortcut discoverability | KV04 shortcut registry overlay |
| `ux-toolkit` (drag-drop-patterns) | drags need keyboard alternatives | KV05 arrow nudge + GV01–GV03 ghost/bloom/lift |
| `minecraft-testing` | code-grep QA ≠ visible QA | Phase 0.6 input harness + L12 clip protocol + gallery-driven regression |
| user report: "didn't see 60 micro-interactions" | whisper intensity + no proof surface | **§0.1 visibility crisis + L11 floor + §4.9 recalibration + Specimen Gallery** |
| **user overrule**: "excessive motion is tuff" | skill said restrain (L14 v1) | **L14 rewritten: MAXIMAL MOTION, CHOREOGRAPHED** — volume is identity; chaos/jank/budget are the only limits |

## 16. RECONCILIATION — roadmap_v4 + handoff.md

**Boundary with `roadmap_v4.md` §PHASE 5 "VISUALS 2.0":** that phase is **world-space** rendering (shader chams, bezier tracers, X-ray v2, container preview, freecam, zoom). This doc is **UI-space** (screens, motion, backdrop, widgets). They share three systems and must not fork them:

1. **Spring engine (§3)** drives world visuals too — tracer curve tension, chams pulse, health-bar lerps (5.7) become springs, not per-feature lerps.
2. **Black lock + palette law** governs ESP/waypoint/trail colors — world visuals pick from the same token table; ESP cyan == UI cyan.
3. **Failsafe renderer (0.2)** wraps world render hooks too — an ESP exception must never crash the game either.

`roadmap_v4` PHASE 13 (theme overhaul) = what VISUAL_OVERHAUL.md v1 already shipped — mark it done there; point it here for the successor.

**handoff.md status (Aug 24):** its "17 compile errors" are **fixed** — this session compiled clean repeatedly. Still open and now absorbed into Phase 0:

| handoff item | Phase 0 task |
|---|---|
| "git init once build is green" (nothing version controlled — the corruption incident happened because of this) | **0.7 git init + initial commit BEFORE any Phase 1 work** |
| original crash: `KnotClassDelegate` / InGameHudMixin signature (fixed via RenderTickCounter — verify intact) | 0.4 null walls includes mixin smoke test |
| current crash (user-reported, log not yet provided) | **0.0 triage `logs/crash-reports/` from the game instance — log required from user** |
| smoke test in Modrinth profile + QualityGates.runAll() | folded into Gate 0 stress session |

---

*One sentence for every decision in this doc: **you are falling through a living void, in a machine that never misses a frame.***
