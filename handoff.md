# VOIDFALL CLIENT — HANDOFF (Aug 24, 2026)

> **STATUS UPDATE (Aug 25, autonomous session):** the 17 errors below are FIXED — project compiles clean. Recovery is COMPLETE. Visual overhaul v1 (VISUAL_OVERHAUL.md) + roadmap v2 (VISUAL_ROADMAP.md) P0–P5 shipped same-session. **Remaining mandatory items: git init (user deferred) + in-game smoke test.** See VISUAL_ROADMAP.md §16 for reconciliation with roadmap_v4.md.

> **Read this first.** The project is in recovery from a partial source corruption incident. Everything you need to finish the job is below. Do not skip "THE ONE THING IN PROGRESS".

---

## 0. TL;DR — CURRENT STATE

*   **Version:** 4.0.0 (`gradle.properties:7`), MC 1.21.1, Yarn `1.21.1+build.3`, Java 21, Loom 1.10, Loader 0.16.5, Fabric API 0.105.0+1.21.1.
*   **Build:** ❌ **FAILING — 17 compile errors remain** (was 100+; down from a corruption + intermediary-mapping accident).
*   **Roadmap v3 (sprints 1–8) was fully implemented and built successfully** before this incident. All features exist: Phase 3 AI (RecipeDatabase 300+, ResourceDependencyGraph, PrerequisiteResolver, GoalPlanner 50 templates, AIDecisionEngine 18 signals, WorldUnderstanding V3 async/flood-fill/structures, ModuleStateMachine), Sprint 4 visuals (12 real renders incl. minimap/chest ESP/waypoints/trail), Sprint 5 combat/mining/farming/building/travel/storage (~37 new modules), Sprint 6 UI search/tooltips/keyboard-nav + anti-cheat realism, Sprint 7 analytics/macros/integrations, Sprint 8 quality gates + config migration v1→v3.
*   Roadmap for next cycle: `roadmap_v4.md` (HUGE). Archived v3: `roadmap_v2_ARCHIVED.md`.

---

## 1. WHAT HAPPENED (Incident Report)

1.  A buggy PowerShell batch replace overwrote **21 `.java` files with 0 bytes** (silent catch replacement gone wrong).
2.  Recovered all 21 files from `build/libs/void-client-4.0.0-sources.jar` (built 02:45, pre-corruption).
3.  **Problem:** that jar is **intermediary-mapped** (Loom's `remapSourcesJar` remaps named→intermediary for publishing). Files contained `class_1792`, `method_8709`, etc.
4.  Wrote `C:\Users\Admin\AppData\Local\Temp\opencode\deintermediary.py` which parses Yarn `mappings.tiny` (extracted from `C:\Users\Admin\.gradle\caches\fabric-loom\1.21.1\net.fabricmc.yarn.1_21_1.1.21.1+build.3-v2\mappings.jar`) and reverse-maps classes/methods/fields. **Ran successfully** on all 21 files (8262 classes / 41696 methods / 37630 fields mapped).
5.  Build went from 100+ errors → **17 errors**, all understood (list below).

**Lesson:** never run bulk regex replaces across the repo without git. **ACTION: init a git repo once build is green.**

---

## 2. THE ONE THING IN PROGRESS — FIX THE LAST 17 ERRORS

The de-intermediary script missed two categories:
*   **Record component accessors**: `comp_NNNN` — these ARE in mappings.tiny but as `comp_349 → value`, `comp_2491 → nutrition`, `comp_1933 → value`. The script only regexed `method_/field_/class_`.
*   **Nested/inner classes** referenced short-form (`MatrixStack.Entry` was `class_4665` inner class) and static member access like `Heightmap.Type.WORLD_SURFACE` where `Type` was `class_2903`.
*   Plus my own bad edit in EfficiencyAnalyzer referencing getters that don't exist.

### Fix steps (in order):

**Step A — extend the script to also map `comp_\d+`:**
Add to `deintermediary.py`:
```python
comp_re = re.compile(r"\bcomp_(\d+)\b")
# build map from mappings: lines ' | m | ... | comp_NNNN | name' -> method_map already contains them!
# so just: out = comp_re.sub(lambda m: method_map.get("comp_"+m.group(1), m.group(0)), out)
```
Re-run script on the affected files only (it's idempotent for already-mapped names).

**Step B — manual fixes the script can't do (inner-class short names & my own bugs):**

| # | File:Line | Error | Fix |
|---|-----------|-------|-----|
| 1 | `visual/render/ESPRenderer.java:281,434,758` | `class_4665` inside MatrixStack | Replace with `MatrixStack.Entry` (the code does `matrices.peek()` then uses entry — original code used `MatrixStack.Entry`) |
| 2 | `visual/render/ESPRenderer.java:456` | `HitResult.class_240` | That's `HitResult.Type` — code checks `mc.crosshairTarget.getType() != HitResult.Type.BLOCK` |
| 3 | `visual/render/ESPRenderer.java:516` | `Heightmap.class_2903` | `Heightmap.Type.WORLD_SURFACE` |
| 4 | `ai/WorldUnderstanding.java:739,755` | `Heightmap.class_2903` | Same: `net.minecraft.world.Heightmap.Type.WORLD_SURFACE` |
| 5 | `module/combat/VelocityModule.java:57` | `PlayerMoveC2SPacket.class_2829` | `PlayerMoveC2SPacket.PositionAndOnGround` |
| 6 | `core/AlertSystem.java:91` | `RegistryEntry.class_6883` | `RegistryEntry.Reference` (code: `RegistryEntry.Reference<SoundEvent>`) |
| 7 | `ai/EfficiencyAnalyzer.java:62-78` (5 errors) | My own edit calls `getPotionsBrewed()/getItemsSmelted()/getBlocksMined()/getProgress()` which don't exist on those modules | Rewrite the switch to NOT call unknown getters: either add real getters to those 4 modules (AutoBrewerModule, AutoSmeltModule, VeinMinerModule, TNTQuarryModule — check their actual counter fields and expose them), or simplify EfficiencyAnalyzer to set `metrics.itemsPerHour = 0` with a TODO comment. **Recommended: add the getters** (each module has an int counter field; grep for it) |
| 8 | `ai/RecipeDatabase.java:653` | `RecipeEntry.comp_1933()` | Step A handles it (`value()`); if not, manually change to `entry.value()` |
| 9 | `core/InventoryManager.java:201` | `FoodComponent.comp_2491()` | Step A handles it (`nutrition()`); else manually |

**Step C — rebuild loop:**
```
gradlew build --warning-mode all
```
Fix any stragglers the same way (grep mappings.tiny for any remaining `class_\d+|method_\d+|field_\d+|comp_\d+` tokens in src):
```powershell
Select-String -Path "Z:\Roblox HACKER\Void client\src\main\java\com\voidclient\**\*.java" -Pattern '\b(class|method|field|comp)_\d+\b'
```

**Step D — verify restored files still contain the latest features.** The jar restore point was AFTER sprints 1–8 but BEFORE a few last genocide fixes. Check/reapply if missing:

| File | Lost fix | Reapply |
|------|----------|---------|
| `ai/WorldUnderstanding.java` | silent catches → logged (cosmetic) | Optional; low priority |
| `core/MacroSystem.java` | `getTimingMultiplier()` read `variables.get("timing")` clamp 0.1–2.0 instead of `return 1.0 // TODO` | Grep `getTimingMultiplier` — if body is `return 1.0`, restore version that reads macro/global variable "timing" |
| `stats/Statistics.java` | Was fully rewritten by hand post-corruption with `hourlyYield` LRU cap 24 + session tracking — **verify current file has LRU cap** (`removeEldestEntry ... size() > 24`) | Already rewritten; just confirm it compiled in last run (not in error list, so OK) |

Everything else (PathFinder LRU cache, FallCalculator armor/Feather-Falling math, SafetySystem null guards, VoidClientMod guarded init, BlueprintSystem litematic parser + autoCollect, SmeltModule furnace slot logic, InGameHudMixin RenderTickCounter fix, SettingsUI search/tooltips/keys, AntiDetectionSystem Gaussian AFK/sprint/packets, EfficiencyAnalyzer direct-getter attempt, ResourceDependencyGraph synchronizedMap) — **either in files that were never zeroed or included in the jar restore. Spot-check via grep.**

---

## 3. AFTER BUILD IS GREEN — MANDATORY

1.  **git init + initial commit** (nothing is version controlled! This incident is why):
    ```
`
    git init && git add -A && git commit -m "v4.0.0 recovery complete"
    `
2.  **Smoke test in-game** (Modrinth App profile `Fabric 1.21.1`): drop `build/libs/void-client-4.0.0.jar` + fabric-api jar in mods/, launch, confirm no crash at `KnotClassDelegate` (that was the original InGameHudMixin signature bug — fixed via `RenderTickCounter`, verify mixin file intact).
3.  Run `QualityGates.runAll()` (via `/voidfall quality` command if wired, or temporarily call from init) → expect fuzz PASS, load <5000KB, scan <5ms.
4.  Then start the user's planned **manual testing + feedback cycle** (Phase 3 gates from archived roadmap §"Overall Exit Criteria": resolver chain, diamond_gear end-to-end, chaining, EMERGENCY lava test, persistence, TPS throttle, obsidian path-block retry).

---

## 4. OPEN BUGS FROM roadmap_v4.md §CRITICAL BUGFIXES (post-recovery backlog)

B1 networkHandler accessor · B2/B3 AntiCheatProfile dup fields/builder verify · B4 EfficiencyAnalyzer reflection (partially fixed — finish per #7 above) · B5 PatternLearner optimalRoutes verify · B6 WorldUnderstanding <5ms verify · B7 StructureRecognition false positives · B9 ConditionalTriggerEngine cooldown · B10 HotkeyManager poll leak · B11 Blueprint ghost render hook · B12 ScheduleSystem world time · B13 FallCalculator armor (**DONE** during genocide — verify) · B14 PathFinder cache (**DONE** — LRU 50 + invalidateCache added) · B15 WorldScanner invalidateChunk on place/break · B16 projectToScreen approximation · B17 getBlockBreakingInfos reflection → accessor mixin · B18/B19/B20 verify-only items.

---

## 5. KEY FILE MAP (for orientation)

*   Entry: `src/main/java/com/voidclient/VoidClientMod.java` (guarded init, keybinds V/J/K/P/H, world render hook AFTER_ENTITIES, tick order)
*   AI core: `ai/` — RecipeDatabase(300+ recipes), ResourceDependencyGraph(LRU caches), PrerequisiteResolver(station/fuel/durability/shulker), GoalPlanner(50 templates + chaining), AIDecisionEngine(18 signals + utility scoring + emergency bypass), PatternLearner, WorldUnderstanding(W1-W12 async/heuristics/flood-fill/fluids/heightmap), ModuleStateMachine(+building machine), ErrorRecovery, PipelineSystem, ScheduleSystem
*   Modules: ~90 registered in `module/ModuleManager.java` (incl. 16 combat, 15 mining, 6 farming V3, 3 building V3, 3 travel V3, 3 storage V3)
*   Visuals: `visual/render/ESPRenderer.java` (boxes/tracers/chams/xray/blockOverlay/reach circle/targetHUD/health/nametags/minimap/chestESP/itemESP/waypoints/breakProgress/voidfallTrail)
*   Mixins: `src/main/java/com/voidclient/mixin/` — 3 mixins; **InGameHudMixin uses `RenderTickCounter`** (do not revert to float tickDelta)
*   Quality: `quality/QualityGates.java` (thread-safety audit, memory caps, perf profile, fuzz 200 IDs, load 12k ticks, AW audit)
*   Config: `config/VoidConfig.java` (configVersion=3 migration w/ corrupted-backup fallback)

## 6. RECOVERY ASSETS (temp dir, may be cleaned — re-extract if needed)

*   `C:\Users\Admin\AppData\Local\Temp\opencode\src_extract\` — full intermediary sources of ALL 208 files (from `void-client-4.0.0-sources.jar`)
*   `C:\Users\Admin\AppData\Local\Temp\opencode\mappings\mappings.tiny` — Yarn mappings (intermediary→named)
*   `C:\Users\Admin\AppData\Local\Temp\opencode\deintermediary.py` — the mapping script (extend with comp_ support per Step A)
