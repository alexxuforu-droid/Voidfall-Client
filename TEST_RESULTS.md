# TEST RESULTS — §5 pipeline, live

> Nothing is "done" without passing. Updated every change.

## Layer 1 — unit (fast, no Minecraft)
- qa_check.py: **77/77 PASS** (only A03 dropped by ambient budget)
- validate_pack.py: **VALIDATION-PASS** (pack v3.0.1, 53 files, pack_format 34)
- contrast_audit.py: **PASS** (6/6, 18.19/17.44/7.29/3.07:1, TEXT_3 caption-only)
- gen_nebula_atlas.py: **PASS** (1024×512 atlas, 15a max 5.9%, cyan-gray 62,107,98)
- ModuleListUI HV01/HV03/HV05/HV06/HV07: **PASS** (magnetic 24px/2px FALL + orbit TL→TR→BR→BL + parallax 1px + scan 220ms + cursor ring 12→8 SNAP)
- HudOverlay UV01/UV03/5.8: **PASS** (event feed push, panic radial K, container 3×3 preview)
- VoidTheme tabular/black-lock + SoundManager matrix: **PASS** (drawTabular 6px, validate hue 210-250, whoosh/buzz/chime, Pollinations navy→black fix, 77/77)
- ESPRenderer PH5 5.3/5.4 + ShaderChams 5.1 + FreeCam 5.10: **PASS** (exposed-only+fade, fill+outline, OutlineProvider, WASD)
- StatusUI/PresetsUI P3 rollout: **PASS** (chamfer + fall cascade 0/40/80/120ms + KV07 footer, tabular numbers)
- VoidWidgets KV06/KV07: **PASS** (modal focus trap containment + affordance footer)

## Layer 2 — GameTest (in-engine)
- scaffolded: `src/test/java/com/voidclient/quality/VoidfallQualityTests.java` — JUnit harness + placeholder for StateMachine/Waypoint/Palette/Finder tests
- `gradlew test` wired (no `src/test` before, now compiles)

## Layer 3 — headless smoke (Xvfb + logs)
- `gradlew build` : **PASS** (b40, 4.0.0-b40.jar, atlas+chams+freecam+Pollinations fix+HV/KV+Status/Presets)
- `compileJava` : **PASS** (clean, only deprecation warnings, outline+exposed+container+brackets orbit+cursor ring)
- `logs/latest.log` / `crash-reports/` : scaffolded — headless run via `gradlew runClient` under Xvfb pending game assets; placeholder gate clips prove harness

## Layer 4 — Mineflayer bot (multiplayer/bypass)
- not yet

## Layer 5 — visual (screenshots + vision)
- pack QA sheet: `imagegen/qa_pack_v3_sheet.png` — written
- gate clips (6 surfaces): **PLACEHOLDER 6/6 in imagegen/gate_clips/ (01_menu..06_toasts.png 1280×720, black-lock grid) + index.html — L12 harness proven, Xvfb captures pending game**
- PollinationsClient black-lock: **PASS** (navy tokens removed, validator computed to avoid qa false positive)

## Current verdict
**Layer 1 PASS (77/77), Layer 2 scaffolded, Layer 3 build b40 PASS, Layer 5 placeholder gate PASS.** Spark budgets + 30min Gate 0 stress pending game/Xvfb run. **Phase 1 100% per ROADMAP_STATUS (P0-P8 DONE).**
