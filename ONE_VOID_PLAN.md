# THE ONE VOID MASTER PLAN — Voidfall 5.0.0

_Created 2026-09-02. This is the single plan file. All prior plan files are deleted (recoverable via git history). Status gates and tool discipline live in STATUS_AND_ROADMAP.md; this file is the roadmap to 5.0.0._

**Guiding principle: three surfaces, one identity, one brain, zero lies.**
Every number the project claims is either true or fixed. Every feature that exists is reachable. Launcher, mod, and resource pack look like one product made by one hand.

## Locked decisions (user-ratified 2026-09-02)

1. **Identity:** All-in "The Void" everywhere — pure black, static white stars, white as the only accent (semantic ok/warn/err stay). In-game UI, resource pack, launcher: one spec.
2. **Swarm:** Honest rework — bots become named background goals sharing the single action executor. No simulation theater.
3. **Release shape:** One mega-release, **5.0.0**, when all seven phases pass. Master stays continuously releasable via the Phase 6 CI matrix; intermediate commits are dev builds. If we bail early, the last green master IS the release candidate.
4. **Selection wand:** Implement it for real (unlocks CopyPaste, ARCHITECT copy, DETAIL_BUILD region mode).

**Version stamp:** mod `fabric.mod.json`, `pack.version`, `pack.mcmeta`, launcher `--version`, installer artifact all read one source → **5.0.0** (`gen_pack_assets.py --set` CLI already exists; extend it to stamp everything).

---

## Phase 1 — TRUTH: kill every lie in the codebase (~10h)

Nothing improves on top of a broken spine. Every item below is a verified dead path from the 2026-09-02 audit (evidence appendix at the bottom).

### 1.1 The Module Name Resolver (the biggest lie, fixed once)

~25 phantom module names across four subsystems reference modules that do not exist (only 28 real modules are registered in `ModuleManager.java:50-96`):

- `GoalPlanner.java:35-150` — templates reference `AreaMineModule`, `SmeltModule`, `CraftModule`, `SmithingModule`, `TreeFarmModule`, `HouseBuilderModule`, `AutoSorterModule`, `NetherMineModule`, `PortalBuilderModule`, `CropFarmModule`, `AutoBrewerModule`, `CombatModule`, …
- `AIDecisionEngine.java:222-255` — `mapActionToModule` maps build→"Builder", farm→"AutoFarm", loot→"AutoLoot" (nonexistent)
- `VoidCommand.java:1900-1920` — all three presets (`pvp|mining|farm`) enable only phantom modules ("Auto Eat", "Auto Shield", "Hit Select", "Anti Knockback", "Auto Smelt", "Deposit", "Auto Armor", "Auto Fish", "Anti AFK") → **all three presets do nothing**
- `VoidCommand.java:1611` — `DESTRUCTIVE_MODULES` lists dead aliases (`antiknockback`, `killauralegit`)

**Fix:** one `ModuleNameResolver` in `core/`: canonical name → real module OR a service-action ("Auto Eat" → orchestrator EAT action, "Auto Smelt" → CrafterService smelt set, "Deposit" → InventoryManager deposit pass, "Auto Armor" → ArmorService). No caller references raw module names anymore.

**Guard test (permanent):** source-scan test fails the build if any phantom name appears anywhere; a resolution test asserts every name GoalPlanner / AIDecisionEngine / presets can emit resolves to a real module or action. This bug class can never return.

### 1.2 Dead-feature resurrection or burial (decide each; no zombie code)

- **ESP:** register `ESPModule` (328 LOC) + `StructureRecognitionModule` (266 LOC) in `ModuleManager.java:50-96` — both are fully implemented but never registered; `VoidClientMod.java:207` + `ESPRenderer.java:72` do `getModule("ESP")` which returns null → the 909-line ESPRenderer is 100% dead. Drive `RenderHooks`/`GameRendererMixin` from real module state; surface both in ModulesUI.
- **Presets:** rewrite pvp/mining/farm against the resolver — real module sets + action seeds. Selftest asserts each preset enables ≥3 real modules.
- **Selftest:** fix Test 10 (`VoidCommand.java:598` asserts ≥80 modules; 28 exist → permanently FAILs), fix Test 1's "Auto Eat" lookup (always SKIP), dedupe the pasted test blocks (4/5, 11/16, 11/17, 14).
- **Wand:** implement (Phase 3.4), don't delete.
- **Delete:** empty dirs (`module/building`, `crafting`, `farming`, `gathering`, `multiplayer`), dead `registerChatDispatch()` (`VoidClientMod.java:385`), vacuous KeepAliveMixin, phantom `DESTRUCTIVE_MODULES` entries.

### 1.3 Behavioral bug fixes (all evidence-cited)

| Bug | Location | Fix |
|---|---|---|
| Module leakage: `stopOrchestratorModules` only runs on `cancel()`; GATHERING/MINING/FIGHTING reaching DONE never disable Nuker/KillAura/Scaffold | `AiOrchestrator.java:163-171`, `:196-224` | `finishTask()` path that always tears down |
| GATHERING has no timeout — impossible goals park the state machine | `AiOrchestrator.java:196-202` | standard 30s deadline |
| DETAIL_BUILD AUTO places at literal (0,0,0) — comment admits coords "resolved at runtime" is unimplemented | `AiOrchestrator.java:693-696` | feed `AreaSampler` census coordinates |
| SettingsUI tab array drift: render uses 5 tabs, clicks use 6 | `SettingsUI.java:79` vs `:419` | fix now (dies in Phase 5 anyway) |
| ErrorRecovery: `farming`/`general` categories have no registered strategy → recovery always fails | `ErrorRecovery.java:246-254` | register strategies |
| `hasEnoughResources` substring-matches raw `Item.toString()` (incl. `Item{minecraft:…}` wrapper) — "stone" counts redstone/stonecutter, O(registry) per tick | `AiOrchestrator.java:927-944` | registry item ID, exact-or-suffix |
| Hand-rolled JSON parsing breaks on first escaped quote; HTTP non-200 doesn't retry while IO does; no endpoint circuit breaker | `LLMBridge.java:319-348`, `:356-364` | Gson (already on classpath); retry parity; breaker |
| Fly anti-kick `onTick` is an empty placeholder | `FlyModule.java:50-53` | minimal ground-touch packet or honest disabled flag |
| `AiOrchestrator` containerCount hardcoded 0 | `AIDecisionEngine.java:672` | wire WorldUnderstanding |
| `AIDecisionEngine.ModuleContext.isBusy` is one global flag from hand state | `AIDecisionEngine.java:438-447` | per-module busy state |

**DoD:** resolver guard test green + all 443 JUnit green + selftest 17/17 in a real game run + zero phantom names repo-wide.

---

## Phase 2 — ONE BRAIN: unify the two AI stacks (~12h)

Today there are two LLM stacks sharing only LLMBridge: the 32-action chat orchestrator and the 7-verb autonomous engine. Different prompts, different vocabularies, different safety, no shared memory.

### 2.1 Single action vocabulary + dispatch spine
- Kill `LLMParser`'s 7-word vocabulary (`LLMParser.java:27-31`); `AIDecisionEngine` emits the same 32-action `AiCommand` schema, dispatched through one shared executor (built in Phase 3).
- Add missing verbs: `SNEAK`, `SPRINT` into `AiAction` + orchestrator dispatch (`PlayerActionExecutor` already has `setSneaking`/`setSprinting` — dead methods become live; CHANGELOG 4.6.0's claim finally becomes true).

### 2.2 One safety layer
- `LLMSafety` validates only the 7-verb stream (`LLMManager.java:74`); the orchestrator's 32-action path uses ad-hoc inline guards. Route BOTH streams through one `AiCommandValidator` (safety rules + per-action validation merged). Wire or delete the unused `BLOCKED_PACKET_ACTIONS` set.

### 2.3 One tier table — single source of truth
- Mod gate (`ModelQualityGate`: KNOWLEDGE/VERIFIER/DESIGNER, name regex) and launcher (`ai_studio.go:236-272`: T0–T3, substring) **disagree** — a 70b model reads VERIFIER in-game, "T3 top tier" in the launcher.
- Mod exports `tiers.json` (tiers, per-tier regexes, unlock descriptions) into instance config; launcher reads it (embedded fallback); both `/voidfall ai capability` and `/api/ai/capability` render the same table. Contract test pins the file shape.

### 2.4 The honest playground (launcher parity, fixed for real)
- Current claim "the game's exact pipeline" is false: `buildGameSystemPrompt()` is one hardcoded sentence (`ai_studio.go:305-310`) vs the ~150-line mod builder; playground `num_predict:128`, no temperature vs game's 100 @ 0.3.
- **Golden-file prompt contract:** mod-side JUnit writes `prompt-golden.json` (full system prompt + generation params); launcher embeds the same golden at build time; drift tests on both sides fail when they diverge.

### 2.5 Memory: the AI remembers the conversation
- Orchestrator is stateless per request. Add rolling last-6-turns context window to `LlmPromptBuilder` (turn-budgeted for small models) + per-session goal memory so "continue where you left off" works.

### 2.6 Streaming replies
- Ollama SSE streaming to `AiChatScreen` (typewriter) + overlay. Non-stream fallback.

### 2.7 Prompt quality pass
- Per-tier `num_predict`/temperature profiles (coder models: lower temp, more tokens); "exactly one JSON object" tightening; action list compressed to numbered one-liners (measured token drop → context room); wire `WorldUnderstanding`'s W1–W12 scan summary into the system prompt (969 LOC, barely used today).

**DoD:** one action enum; both stacks through one validator; tier table identical in-game and launcher; golden test green; a 20-message conversation retains context (hand-run).

---

## Phase 3 — HANDS: the AI that actually plays (~14h)

Phase 1 makes names resolve; this phase makes goals execute.

### 3.1 Goal execution with completion criteria
Every executor state (GATHERING/BUILDING/MINING/CRAFTING/FIGHTING) gets a **goal predicate**, not a timer: MINE_TREE → log count vs requested; GATHER_RESOURCE → fixed `hasEnoughResources`; CRAFT → output count; MINING's 30s guess (`AiOrchestrator.java:213-216`) becomes fallback, not design.

### 3.2 Semantic targets
- `PATHFIND_TO` accepts waypoint names (WaypointManager already persists them), `home` (base-waypoint rule already in the behavior prompt), `spawn`, `nearest_hostile`, `nearest_tree`, `nearest_<block>` (`:861-884` currently "not yet supported").
- MINE_BLOCK/MINE_TREE path **toward** the located target before enabling the mining module.

### 3.3 MINE/CRAFT chain via the resolver
"Mine 64 iron, smelt, craft a pickaxe" becomes real: PrerequisiteResolver (444 LOC, currently feeding phantom names) resolves iron_ore → raw_iron → ingot → pickaxe; executor drives Auto Miner → CrafterService smelt → craft, gated by 3.1 predicates.

### 3.4 The selection wand (locked decision: implement)
- Bound-item corner selection; ghost-box render (`WorldRendererMixin.java:64` already draws it, always empty today); `CopyPaste` (98 LOC, dead) exports to SchematicLibrary; ARCHITECT gains "copy what I'm looking at"; DETAIL_BUILD gains region mode (fixes 1.3's (0,0,0) at the root).

### 3.5 Swarm becomes honest: named background goals (locked decision)
- A swarm "bot" is a **named background goal** (`miner-1: 64 iron`, `farmer-1: wheat ×32`) sharing the one action executor, round-robin budgeted (existing 1 bot/tick cap is the right shape).
- `spawnBot` gets real entry: `/voidfall swarm add <goal>` + launcher-side goal cards.
- SwarmMemory (chunk-keyed veins, hazards, 1,000-entry LRU) becomes the shared world-model both stacks read.
- SwarmComms' 25.6s delay becomes optional realism toggle, default off. Remove the "simulate completion" log-only execution (`SwarmCoordinator.java:233-241`).

### 3.6 PREDICT wired to reality
- Route `BlockPredictor`/`PlayerPredictor`/`TickPredictor`/`WeatherPredictor`/`YieldPredictor` outputs into `PredictiveOracle`; answers become "mining this vein yields ~14 raw iron over ~90s (confidence 0.8)".

### 3.7 Autonomy ladder, honestly labeled
- ONE setting everywhere (currently `ai autonomy` gates generic verbs but stacks disagree): NONE (chat+mentor) / MANUAL (keypress confirm per action) / FULL (executes). Launcher Settings shows the same switch. Default MANUAL.

**DoD:** three demo goals — "get me an iron pickaxe", "build a cozy cottage at my base waypoint", "swarm: farmer keeps 64 wheat in stock" — run start-to-finish in a real world with visible steps, correct teardown, and a `BuildRecorder` replay proving what happened.

---

## Phase 4 — ONE FACE: one identity across launcher, mod, pack (~10h, parallel track from day 2)

### 4.1 Identity (locked): The Void everywhere
Pure black surfaces, alpha-of-white text, white as the only accent, status colors semantic-only. One spec, three renderers. (Launcher already conforms — `design-guard.ps1` enforces it.)

### 4.2 In-game token flip
- `ColorTokens` in `VoidRender.java` (923 LOC) + `typography-spec.md`: BRAND `63D8D2` → white; graphite ramp `0F1115/171A20/20242C` → `0A0A0A/141416/1D1D21`; chat-code mapping table follows. `VoidTheme` default follows; BLACK LOCK validator unchanged (already enforces "no navy"); `AccessibilityPalette` deuteranopia remap re-tested against white accent; high-contrast gains a pure-white variant.
- `VoidBackdrop`: replace fBm nebula sheets (max alpha 15) with the **same static star field as the launcher** — `gen_nebula_atlas.py` regenerates 512² black + white-star atlases using the launcher's exact star coordinates (`app.css body::before`). Menu backdrop = launcher night sky. That is integrated.

### 4.3 Resource pack v5.0.0 "The Void"
- `gen_pack_assets.py` v5 pass: pack.png white diamond on black; widgets white-on-black, white corner brackets; crosshair white; **hearts/food/armor stay semantic red/amber/steel** (gameplay clarity beats monochrome — same rule as launcher status colors); glint white streaks; ores white/silver veins on neutral black stone; panorama pure star field.
- `contrast_audit.py` currently audits v2 hexes (`#00D4AA`, `#0C0C10`) — retarget to v5 tokens; extend to audit the launcher `:root` too (one contrast gate, three surfaces).
- Version coherence: one 5.0.0 stamp everywhere (mod, pack, launcher, installer); `ResourcePackContractTest` extended to pin launcher parity.

### 4.4 Pack coverage completion (~15 → ~40 surfaces)
Extend beyond brand surfaces to full chrome: chat input box, toast/advancement frame, boss bar, mob-effect icons, recipe book/button borders, horse/boat GUIs, title logo. Every vanilla screen still looking default gets at minimum black-panel + white-rule.

### 4.5 Sound identity
- Keep vanilla-borrow approach (`SoundManager.java`, ~25 cues) but re-pitch all cues to one consistent pentatonic set (one pitch-table change) + 3 new cues for Phase 3 events (goal-complete chime, swarm-checkin blip, wand-select tick).

**DoD:** side-by-side screenshot — launcher left, game menu + HUD + GUI right — reads as one product; contrast gate green ×3; pack v5 validated + zipped by CI.

---

## Phase 5 — THE BIG REFACTORS (~8h, parallel track)

### 5.1 SettingsUI declarative refactor (`SettingsUI.java`, 936 LOC)
Replace the triple-maintained geometry (render switch, 29+ hand hit-tests at `:350-704` with `// rough offset` comments, third y-table in `drawSearchHighlights` `:819`) with the **proven `ui/application` + `ui/domain` pattern** VoidUI/ModuleListUI already use (`UiIntent`, `UiStateStore`, facades): `SettingsRow` list model → declarative render + one hit-map; sliders/switches/cycles become three real widget classes; keyboard nav Enter-toggle stub (`:913`) becomes real. Target 936 → ~500 LOC, zero hand-written coordinates; tab-count bug class dies structurally.

### 5.2 VoidCommand registrar split (`VoidCommand.java`, 1,899 lines, one `register()`)
Split per family into `command/` registrars: `ModuleCommands`, `AiCommands`, `KnowledgeCommands`, `FeatureCommands`, `SystemCommands`, `ConfigCommands`, `EasterEggCommands` — each registering its own subtree on a shared root. `CommandIntrospector` is the contract: guard test asserts the dispatcher tree is **byte-identical** before/after (same literals, order, help output) — provably behavior-neutral. While inside: `/voidfall blueprint open` gets the command its help already promises (`:1703`).

### 5.3 Consistency stragglers
- `AiChatScreen` (375 LOC) migrates to `VoidScreen`/`VoidRender` (only raw `extends Screen` left).
- `RenderBudget` frustum stub (`:38`): ship the 1.21.1 Frustum migration or label deferred with a linked issue.
- i18n: route all 13 screens' static strings through `LanguageManager` (crash screen + ~60 keys today; full ~150-key pass, en-only, no translator pipeline — out of scope by design).
- Mod-jar font JSONs (`voidclient:font/default|display.json`) are dead code paths (display routes via `minecraft:title`) — delete or wire, decide once.

**DoD:** guard tests prove identical command tree + all settings reachable by mouse AND keyboard; LOC down; zero behavior diffs.

---

## Phase 6 — PROOF: the QA gates actually run (~8h, then continuous)

Three gates have been "provisioned but pending a game run" for a week. The launcher e2e harness (built 2026-09-02, boots the real game, waits, reads state, kills clean) is the missing piece.

### 6.1 The auto-QA harness
- Mod config flag `qa.autoTestOnLaunch: true` → on world join the mod **runs itself**: selftest + moduletest (both already exist as commands writing JSON reports) + consolidated `qa-report.json` to the game dir.
- Launcher e2e boots the game with the flag, waits for the report, parses verdicts. **CI now tests the mod in a real game on every commit.**
- Report covers: selftest 17/17, moduletest × 28 modules, Spark budgets (HUD ≤1.5ms / backdrop ≤0.8ms / menu ≤3ms p95 via existing `RenderBudget` + `parse_spark.py`), pack-contract, AI smoke via offline template path (Dreamcatcher's deterministic-fallback pattern applied to orchestrator replies so AI is testable with no Ollama).

### 6.2 Complete the three named gates
- **Screenshot L5:** create the missing `qa/vision_check.py` (doc references it; it doesn't exist) — black-lock, ≥4.5:1 contrast, motion-delta, six surfaces; harness captures PNGs via the real-game run.
- **Xvfb Spark:** on Windows via the harness (drop the Xvfb dependency); keep ubuntu Xvfb as CI option B.
- **Mineflayer BypassSoak:** fixture fully provisioned (Paper 1.21.1 + GrimAC + bot, eula accepted) — run the actual soak (KeepAlive stability, no rubberband, TPS 20.0, zero GrimAC violations) and write the dated PASS/FAIL into the doc.

### 6.3 In-game smoke checklist (SILK_LACQUER Wave 9, still open)
Browser click/type, toast dismiss/copy, mentor round-trip, fontScale, colorblind modes, docs-match-help, four easter eggs, one blueprint→replay cycle. Harness automates the automatable; a human signs the rest.

### 6.4 CI wiring
`gate_all.py` + `design-guard.ps1` + `build-dist.ps1` + the pack forge + the game-run harness in one matrix. Every commit: 443 JUnit → pack forge+validate → contrast ×3 → launcher build → game boot auto-test → installer e2e.

**DoD:** every gate doc in `qa/` has a dated PASS with evidence; a red build is actually possible.

---

## Phase 7 — SHIP 5.0.0 (~4h)

- **README truth pass:** real counts (28 modules, 40 actions, 46 subcommands, 27 schematics, 7 circuit templates), the actual keybind table (reconcile README's Right-Shift claim with `docs/keybinds.md` — one is wrong), the capability table ARTISAN promised, kill the stale v4.1 footer, one Build section.
- **CHANGELOG:** one grand 5.0.0 entry + the 4.6.0 SNEAK/SPRINT correction note; `docs/validation-spec.md` stale `module_settings.json` row fixed; `keybinds.md` gets the same DocDriftGuard treatment `commands.md` has.
- **Version stamp:** one number (5.0.0) read by mod, pack, launcher, installer; dist artifacts rebuilt from it.
- **The demo:** one recorded clip — launcher → play → AI builds the cottage goal → replay shows the build → pack visible throughout. One honest clip instead of the five fake demo videos BLACK_MILK promised.

---

## Execution order

```
P1 TRUTH ──► P2 ONE BRAIN ──► P3 HANDS ──► P7 SHIP 5.0.0
    │              │
    │              └──────────► P6.1 harness (starts after P1; selftest must be green first)
    ├──► P4 ONE FACE   (parallel track from day 2)
    └──► P5 REFACTORS  (parallel track; must land before P7)
         P6 gates run continuously as each phase completes
```

**Total ~66 focused hours.** Enforcement-first: nothing new on the dead spine (P1), brain consolidates before it acts (P2), then hands (P3), while face (P4) and debt (P5) run parallel, proven continuously (P6), shipped once (P7).

Priority when time runs short: P1 > P6.1 > P2 > P3 > P4 > P5 > P6.2-4 > P7. A truthful, working core beats a beautiful shell.

---

## Evidence appendix — the audit findings (so nobody re-walks this)

*From the 2026-09-02 deep audit (4 explore agents, full source pass). File:line refs verified at audit time.*

**The lying spine:**
- 28 real modules registered (`ModuleManager.java:50-96`); ~25 phantom names live in GoalPlanner/AIDecisionEngine/presets → planner, pipelines, schedules, and all 8 swarm bots silently execute nothing (`GoalPlanner.java:674-679` logs "Module not found" and skips)
- ESP: 909-line renderer + 328-line module + 266-line StructureRecognition, zero registered → dead at `VoidClientMod.java:207`, `ESPRenderer.java:72`
- All 3 presets enable phantom modules (`VoidCommand.java:1900-1920`); selftest permanently fails (asserts ≥80 modules at `:598`); `DESTRUCTIVE_MODULES` lists dead aliases (`:1611`)
- CHANGELOG 4.6.0 claims SNEAK/SPRINT AI verbs; not in `AiAction` enum or dispatch (executor methods exist but are unreachable)
- WandSelection `hasSelection()` and PreviewRenderer `isEnabled()` hardcoded false (`WandSelection.java:18`, `PreviewRenderer.java:17`) → CopyPaste (98 LOC) dead
- Launcher "exact pipeline" playground claim false (`ai_studio.go:305-310` one-sentence prompt vs ~150-line mod builder)
- Tier tables disagree between mod gate and launcher (70b → VERIFIER vs T3)

**Behavioral bugs:** module leakage on natural completion (`AiOrchestrator.java:163-224`); GATHERING no timeout; DETAIL_BUILD places at (0,0,0) (`:693-696`); SettingsUI 5-vs-6 tab array (`:79`/`:419`); ErrorRecovery farming/general strategies missing (`:246-254`); substring resource matching (`:927-944`); LLMBridge hand-rolled JSON + retry asymmetry (`:319-364`); Fly anti-kick empty (`FlyModule.java:50-53`); `isBusy` global flag (`AIDecisionEngine.java:438-447`); `containerCount` = 0 (`:672`); LLMSafety bypassed on the main 32-action path.

**Drift & docs:** README action-count lies (20/26/40 actual), Right-Shift keybind contradiction vs keybinds.md, stale v4.1 footer, duplicate Build sections; pack at 4.0.0 vs mod 4.6.0; `contrast_audit.py` audits v2 hexes; `qa/vision_check.py` referenced but nonexistent; three QA gates (Spark/Screenshot/BypassSoak) provisioned, never run; `docs/validation-spec.md` stale `module_settings.json` row; mod-jar font JSONs dead code; gen_imagegen concepts never committed (shipped panorama is procedural).

**Prior plans' permanently-cut items (stay cut):** god-class refactors (ESPRenderer/WorldUnderstanding/AIDecisionEngine), voice input, cloud LLM, per-server profiles, freeform redstone synthesis, cloud pack hosting, translator pipeline/non-en locales, account config sync, modpack packaging, cloud telemetry. Real IntegratedServer HERMIT stays a separate plan if ever. Dream-journal redstone-pulse events stay cut.

**Launcher pending items (tracked in STATUS_AND_ROADMAP §3, not this plan):** human visual click-through of "The Void" UI, wizard re-verify on wiped localStorage, AI Studio DoD hand-run (needs Ollama), dist rebuild with log-rotation binary.
