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
| P2 Living Void (5 layers + shower/comet/wisp, grain, vignette) | DONE — VoidBackdrop.java (bloom clusters, not yet 512² fBm atlas) | texture-grade nebula atlas + 0.8ms measurement pending |
| P3 Widgets v3 | DONE — slider/dropdown/modal/ring in ModuleListUI | rollout to all screens remaining |
| P3.5 Keyboard | DONE — KV01 brackets, KV05 nudge, Shift registry | KV02-04/06-07, contrast audit |
| P4 Palette | DONE — Ctrl+K / O, fuzzy + recents | — |
| P5 Sweep (wave-2) | DONE — press family (P01-P07), cursor motes, milestone, hotbar, knob trail, X04 | HV01-03/05-07, PV/TV/MV/WV/UV full sets |
| P6 HUD | DONE — HudEdit grid snap + guides + SAVED chip | event feed, panic radial |
| P7 Sound/Theme | PARTIAL — 3 sounds (drip/modal/palette) + pitch | theme live-switch, tabular numbers, full matrix |
| P8 Gate | qa_check 77/77, parallel reviewers not yet dispatched on clips | — |

## roadmap_v4.md
| Phase | Status |
|---|---|
| PH5 Visuals 2.0 (5.1-5.12) | 7/12 DONE — 5.2 bezier tracers, 5.5 waypoints, 5.6 nametags v2, 5.7 health lerp, 5.9 trail motes, 5.11 fullbright, 5.12 zoom. OPEN: 5.1 shader chams (mapping-risky), 5.3 X-ray exposure, 5.4 block highlight fill, 5.8 container preview, 5.10 freecam (camera detach = crash class) |
| PH6-12 (combat/mining/etc.) | NOT STARTED — outside visual scope, deferred to Phase 2 backlog |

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
- **Build:** b25 (4.0.0-b25.jar, 12:22 PM) + pack v3.0.1 (53 files)
- **QA:** 77/77, VALIDATION-PASS
- **Git:** 4 commits (d605093, b7ad972, 289b712, f3da05a), nothing left uncommitted except build counter
- **Next to 100%:** P2 atlas, P3 rollout, P3.5 KV, P5 full wave-2, P6 event feed, P7 theme/tabul ar, PH5 5.1/5.3/5.4/5.8/5.10, launcher Go build, clip gates (all need game/Xvfb)
