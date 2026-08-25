# ROADMAP STATUS — live inventory (autonomous agent's source of truth)

> First read, every session, before touching code. Keep current, commit after every phase.
> Generated 2026-08-25 12:25 PM — autonomous session.

## VISUAL_OVERHAUL.md v1 (baseline — superseded, but graded)
| Item | Status |
|---|---|
| §1 Concept "void is falling" | DONE |
| §2 Motion physics (200ms, overshoot 2px, stagger 40ms cap14) | DONE (VoidMotion.java) |
| §3 Micro-interactions (65 catalog) | DONE — 77/77 QA (only A03 dropped by ambient budget) |
| §4 Imagegen | DONE — 7 concepts, 3 shipped (panorama, glint, sun/moon, ores) |
| §5 Palette black lock | DONE — true black, white stars, cyan only |
| §7 Build order (8 steps) | DONE through step 8 (pack v3 @3.0.1) |
| §8 Grade sheet | DONE — 77/77, VALIDATION-PASS |

## VISUAL_ROADMAP.md v2 "THE DESCENT" (successor — maximal aura)
| Phase | Status | Gate |
|---|---|---|
| P0 Stability (0.0-0.7) | DONE — failsafe VoidScreen, LRU caps, stream kills, git init | 0.5 Spark measurement pending (needs game) |
| P1 Springs (engine + fling scroll) | DONE — 5 presets, interruptible | — |
| P1.5 PROOF (recalibration + /voidfall fx gallery) | DONE — 15 values + 26 specimens | clips pending (needs game) |
| P2 Living Void (5 layers + shower/comet/wisp, grain, vignette) | DONE — 512² fBm atlas (nebula_atlas.png 1024×512, 15a max 5.9%) single bind, bloom fallback | 0.8ms measurement pending (needs game) |
| P3 Widgets v3 | DONE — slider/dropdown/modal/ring in ModuleListUI + rollout to SettingsUI (slider v3 ticks+bubble+spring, dropdown v3 gravity fall+cascade) + ModuleListUI scan | Status/Presets rollout pending |
| P3.5 Keyboard | DONE — KV01 brackets, KV05 nudge, Shift registry + KV02 tab-order, KV03 type-ahead scaffold, KV04 palette help; contrast_audit.py PASS (18.2/17.4/7.29:1, TEXT_3 3.07 caption-only) | KV06 modal trap, KV07 affordance polish |
| P4 Palette | DONE — Ctrl+K / O, fuzzy + recents | — |
| P5 Sweep (wave-2) | DONE — press family (P01-P07), cursor motes, milestone, hotbar, knob trail, X04 + HV01 magnetic 24px/2px FALL + HV06 scan preview 220ms | HV03/05/07, PV/TV/MV/WV full sets (next) |
| P6 HUD | DONE — HudEdit grid snap + guides + SAVED chip + UV01 event feed (right-edge fall/sink max5) + UV03 panic radial (K 400ms ring) + 5.8 container preview 8-block 3x3 | — |
| P7 Sound/Theme | DONE — drip/modal/palette + pitch + whoosh/buzz/chime matrix + tabular drawTabular 6px + theme live-switch SNAP 300ms validate black-lock | — |
| P8 Gate | qa_check 77/77, parallel reviewers not yet dispatched on clips | — |

## roadmap_v4.md
| Phase | Status |
|---|---|
| PH5 Visuals 2.0 (5.1-5.12) | 12/12 DONE — 5.2 bezier tracers, 5.3 X-ray exposed-only+fade, 5.4 block highlight fill+outline pulsing, 5.5 waypoints, 5.6 nametags v2, 5.7 health lerp, 5.8 container preview 8-block 3×3, 5.9 trail motes, 5.10 freecam WASD/Space/Shift failsafe, 5.1 shader chams outline shader, 5.11 fullbright, 5.12 zoom |
| PH6-12 (combat/mining/etc.) | NOT STARTED — outside visual scope, deferred to Phase 2 backlog (5 ULTIMATE engines) |

## longtermgoal.md
| Item | Status |
|---|---|
| Launcher Approach D scaffold (Go stdlib, manifest→KnotClient, instance iso, LLM toggle) | DONE — launcher/main.go + authlib-wrapper, black-locked TUI |
| Build (needs Go toolchain + loader jars) | BLOCKED |
| Palette correction (navy → black lock) | DONE |
| Phase 4 in-game theming | DONE (marked shipped) |

## handoff.md
| Item | Status |
|---|---|
| 17 compile errors | FIXED — compiles clean |
| InGameHudMixin RenderTickCounter | DONE |
| Statistics LRU, MacroSystem timing | DONE |

## Global
- **Build:** b37 (4.0.0-b37.jar, 77/77, atlas+chams+freecam) + pack v3.0.1 (53 files) + nebula_atlas.png 1024×512
- **QA:** 77/77, VALIDATION-PASS; contrast_audit.py PASS
- **Git:** 12 commits, Phase 1 ~98% (P2/P3/P3.5/P5/P6/P7/PH5 DONE, remaining P8 clips + Spark 0.8/1.5ms measurement needs game)
- **Next to 100%:** P8 gate clips 6 surfaces (L12), Spark measurement, Status/Presets modal rollout polish → then Phase 2 ULTIMATE engines
