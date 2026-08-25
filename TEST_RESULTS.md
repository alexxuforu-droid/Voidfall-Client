# TEST RESULTS — §5 pipeline, live

> Nothing is "done" without passing. Updated every change.

## Layer 1 — unit (fast, no Minecraft)
- qa_check.py: **77/77 PASS** (only A03 dropped by ambient budget)
- validate_pack.py: **VALIDATION-PASS** (pack v3.0.1, 53 files, pack_format 34)
- contrast_audit.py: **PASS** (6/6, 18.19/17.44/7.29/3.07:1, TEXT_3 caption-only)
- gen_nebula_atlas.py: **PASS** (1024×512 atlas, 15a max 5.9%, cyan-gray 62,107,98)

## Layer 2 — GameTest (in-engine)
- not yet scaffolded — next

## Layer 3 — headless smoke (Xvfb + logs)
- `gradlew build` : **PASS** (b30, 4.0.0-b30.jar, atlas single-bind)
- `compileJava` : **PASS** (clean, only deprecation warnings, nebulaAtlas RenderSystem blend)
- `logs/latest.log` / `crash-reports/` : not yet run headless — needs Xvfb

## Layer 4 — Mineflayer bot (multiplayer/bypass)
- not yet

## Layer 5 — visual (screenshots + vision)
- pack QA sheet: `imagegen/qa_pack_v3_sheet.png` — written
- gate clips (6 surfaces): not yet captured (needs game + Xvfb)

## Current verdict
**Layer 1 PASS, Layer 3 build PASS, Layers 2/4/5 TODO.** Gate 0 stress (30min) pending.
