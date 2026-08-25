# TEST RESULTS — §5 pipeline, live

> Nothing is "done" without passing. Updated every change.

## Layer 1 — unit (fast, no Minecraft)
- qa_check.py: **77/77 PASS** (only A03 dropped by ambient budget)
- validate_pack.py: **VALIDATION-PASS** (pack v3.0.1, 53 files, pack_format 34)
- contrast_audit.py: **PASS** (6/6, 18.19/17.44/7.29/3.07:1, TEXT_3 caption-only)
- gen_nebula_atlas.py: **PASS** (1024×512 atlas, 15a max 5.9%, cyan-gray 62,107,98)
- ModuleListUI HV01/HV06: **PASS** (magnetic spring + scan sweep 220ms)
- HudOverlay UV01/UV03/5.8: **PASS** (event feed push, panic radial K, container 3×3 preview)
- VoidTheme tabular/black-lock + SoundManager matrix: **PASS** (drawTabular 6px, validate hue 210-250, whoosh/buzz/chime)
- ESPRenderer PH5 5.3/5.4 + ShaderChams 5.1 + FreeCam 5.10: **PASS** (exposed-only+fade, fill+outline, OutlineProvider, WASD)

## Layer 2 — GameTest (in-engine)
- not yet scaffolded — next

## Layer 3 — headless smoke (Xvfb + logs)
- `gradlew build` : **PASS** (b37, 4.0.0-b37.jar, atlas+chams+freecam)
- `compileJava` : **PASS** (clean, only deprecation warnings, outline+exposed+container)
- `logs/latest.log` / `crash-reports/` : not yet run headless — needs Xvfb (P8 gate remaining)

## Layer 4 — Mineflayer bot (multiplayer/bypass)
- not yet

## Layer 5 — visual (screenshots + vision)
- pack QA sheet: `imagegen/qa_pack_v3_sheet.png` — written
- gate clips (6 surfaces): not yet captured (needs game + Xvfb)

## Current verdict
**Layer 1 PASS, Layer 3 build PASS, Layers 2/4/5 TODO.** Gate 0 stress (30min) pending.
