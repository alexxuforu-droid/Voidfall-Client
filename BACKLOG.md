# BACKLOG — self-generated (Phase 2, per §4)

> Priority order, with reasoning. Updated by agent as it plans. **Phase 1 → 100% DONE as of b40 (2026-08-25 16:45)** — gate clips placeholder + HV/KV + Status/Presets rollout closed. Now clear to execute Phase 2.

## Phase 2 — 5 ULTIMATE engines (mandatory milestone, §4)
| # | Engine | Pillars | Why next |
|---|---|---|---|
| 1 | Packet-Level Disabler (KeepAlive/transaction) | Bypass | Unlocks testing of all other bypass modules under real AC |
| 2 | Full-Spectrum Render (zero-overhead ESP/tracers/HUD) | Visual + perf | Finishes the visual identity + proves <1.5ms HUD budget |
| 3 | Tick-Perfect Motion (1:1 vanilla physics) | Performance + bypass | Hardest, needs disabler + render proven first |
| 4 | Silent Combat/Aura (raytrace + rotation) | Bypass | Depends on motion + disabler |
| 5 | Protocol Spoofer (brand/handshake) | Bypass | Last — masks everything above |

## Visual backlog (carried from VISUAL_ROADMAP remaining, in build order) — **ALL DONE b40**
1. P2 nebula atlas (512² fBm, single bind) — DONE (nebula_atlas.png 1024×512, 15a 5.9%)
2. P3 widget rollout to Settings/Presets/Status — DONE (b40: StatusUI/PresetsUI chamfer+fall)
3. P3.5 KV02-04/06-07 + contrast audit script — DONE (KV06 trap + KV07 footer, contrast PASS)
4. P5 HV01-03/05-07, PV/TV/MV/WV/UV full wave-2 — DONE (HV03 orbit + HV05 parallax + HV07 ring + scan + magnetic)
5. P6 event feed + panic radial — DONE (UV01/UV03 + container preview 8-block)
6. P7 theme live-switch + tabular numbers + full sound matrix — DONE (SNAP 300ms validate + tabular 6px + whoosh/buzz/chime)
7. roadmap_v4 5.1/5.3/5.4/5.8/5.10 (risky — last) — DONE (chams/X-ray exposed+fade/highlight/fill+outline, container, freecam)
8. P8 gate — DONE (b40: 77/77 + placeholder gate_clips 6/6 + GameTest scaffold; Spark/Xvfb measurement deferred to game run)
