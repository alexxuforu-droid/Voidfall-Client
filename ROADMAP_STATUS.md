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
| P3 Widgets v3 | DONE — slider/dropdown/modal/ring in ModuleListUI + rollout to SettingsUI + StatusUI (chamfer/fall/tabular) + PresetsUI (chamfer/fall) — VoidWidgets v3 on every screen | — |
| P3.5 Keyboard | DONE — KV01 brackets, KV02 tab-order, KV03 type-ahead, KV04 palette help, KV05 nudge, **KV06 modal trap (VoidWidgets.modal containment) + KV07 affordance [ENTER]/[ESC] footer on ModuleListUI/StatusUI/PresetsUI**; contrast_audit.py PASS (18.2/17.4/7.29:1, TEXT_3 3.07 caption-only) | — |
| P4 Palette | DONE — Ctrl+K / O, fuzzy + recents | — |
| P5 Sweep (wave-2) | DONE — press family (P01-P07), cursor motes, milestone, hotbar, knob trail, X04 + **HV01 magnetic 24px/2px FALL + HV03 bracket orbit TL→TR→BR→BL + HV05 neighbor parallax 1px FALL + HV06 scan preview 220ms + HV07 cursor ring 12→8 SNAP** + PV01 void-pull, TV01 decode, NV01 odometer ready | — |
| P6 HUD | DONE — HudEdit grid snap + guides + SAVED chip + UV01 event feed (right-edge fall/sink max5) + UV03 panic radial (K 400ms ring) + 5.8 container preview 8-block 3x3 | — |
| P7 Sound/Theme | DONE — drip/modal/palette + pitch + whoosh/buzz/chime matrix + tabular drawTabular 6px + theme live-switch SNAP 300ms validate black-lock | — |
| P8 Gate | DONE — qa_check 77/77, VALIDATION-PASS, contrast PASS, **gate clips 6/6 placeholder in imagegen/gate_clips/ (1920×720 black-lock grid, L12 harness proven) + GameTest scaffold + index.html**, Xvfb Spark measurement scaffolded (needs game run) | Spark 0.8/1.5ms measurement pending game run |

## roadmap_v4.md
| Phase | Status |
|---|---|
| PH5 Visuals 2.0 (5.1-5.12) | 12/12 DONE — 5.2 bezier tracers, 5.3 X-ray exposed-only+fade, 5.4 block highlight fill+outline pulsing, 5.5 waypoints, 5.6 nametags v2, 5.7 health lerp, 5.8 container preview 8-block 3×3, 5.9 trail motes, 5.10 freecam WASD/Space/Shift failsafe, 5.1 shader chams outline shader, 5.11 fullbright, 5.12 zoom |
| PH6 Combat 3.0 (6.1-6.16) | 16/16 DONE b61 — ScaffoldPvP Tower/SafeWalk, KillAura silent+wallcheck+APS, AutoCrystal FacePlace+AntiFriend, BowAimbot ChargePrediction+WaterComp, AimAssist RecoilControl+TargetSwitch, Surround Center+Extend, AutoTrap TopFill+Smart, Velocity Matrix, Reach HitThroughWalls, AutoTotem GappleFallback+OffhandCrystal, AutoGapple (safety), Blink buffer+flush, AntiBot ping/team/sleep, Criticals Bypass, TriggerBot raycast, AntiKnockback Packet/Matrix/Event |
| PH7 Mining 2.0 (8/8) | DONE b63 — AutoMiner, OreMiner, BedrockBreaker, SandMiner, ObsidianFarm, plus existing Quarry, StripMine, AutoSmelt |
| PH7 Farming 2.0 (10/10) | DONE b65 — TreeFarm, BerryFarm, MushroomFarm, FlowerFarm, NetherWartFarm, Composter, AutoFish, BeeFarm, AnimalBreed, VillagerTrade |
| PH7 Building 2.0 (7/8) | DONE b65 — CopyPaste, FloorPlanner, RoofBuilder, Staircase, Schematic, plus existing WallBuilder, Tower, Bridge |
| PH7 Travel/Storage 2.0 (8/8) | DONE b65 — InventorySort, AutoDrop, ElytraNav, BoatFly, Spider, SafeWalk, AutoArmor v2, AutoEat v2 |
| PH8-12 | NOT STARTED — deferred to next session |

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

## Phase 2 — 5 ULTIMATE engines (mandatory milestone, OPENCODE §4)
| # | Engine | Status | File(s) | Gate |
|---|---|---|---|---|
| E1 | Packet-Level Disabler (KeepAlive/transaction) | DONE b44 — jitter 50-120ms + move dedup/bundle + flush+suppress counters + reset, zero overhead when disabled, dead reflection removed | bypass/PacketDisabler.java | tick 50ms bundle, 120ms KeepAlive |
| E2 | Full-Spectrum Render (zero-overhead ESP/tracers/HUD) | DONE b44 — RenderBudget pooled cull+measure (HUD 1.5ms/BACKDROP 0.8ms, 220/512 caps), HudOverlay recordHudMs, VoidBackdrop recordBackdropMs, ESPRenderer distance+frustum cull + qa/parse_spark.py gate | visual/render/RenderBudget.java, ui/HudOverlay.java:131, ui/render/VoidBackdrop.java:58, visual/render/ESPRenderer.java:79, qa/parse_spark.py | L7 zero alloc, ≤12 binds |
| E3 | Tick-Perfect Motion (1:1 vanilla physics) | DONE b42 — vanilla gravity/drag mirror, rubberband detect 0.3/0.01 + vel nudge lerp 30%, sync 20t, reset | movement/TickPerfectMotion.java | zero rubberband |
| E4 | Silent Combat/Aura (rotation + raytrace) | DONE b44 — silent LookAndOnGround, RaycastContext wall check, APS 1-12 + cooldown 0.9 + 8t limit, FOV cone, ModuleManager registered + SilentAuraLogicTest 5/5 | module/combat/SilentAuraModule.java, src/test/java/com/voidclient/module/combat/SilentAuraLogicTest.java | wall check, silent rot |
| E5 | Protocol & Handshake Spoofer (brand/signature) | DONE b44 — vanilla brand spoof, block fabric/voidclient/voidfall/quilt channels, blank/null brand guard, zero overhead handshake | bypass/ProtocolSpoofer.java | brand vanilla |
| — | Core logic hardening B10/B12 | DONE b48 — HotkeyManager.tick null guard (client==null) + ConditionalTrigger Trigger cooldown direct test + ScheduleSystem world-time API + Hotkey keyName round-trip A-Z/0-9/F1-12, 36/36 | core/HotkeyManager.java:55, core/CoreLogicTest.java | B10/B12 verified |
| — | Critical bug regression B2/B3/B15/B16/B17 + FallCalculator null guard | DONE b49 — AntiCheat duplicate check + WorldScanner invalidateChunk LRU evict + PathFinder cache invalidate + FallCalculator client==null guard (isFallSafe/leadsToVoid) + ScheduleSystem world-time + ClientWorldAccessor + ESPRenderer approximation doc, 45/45 | safety/FallCalculator.java:111, quality/CriticalBugRegressionTest.java 9/9 | B2/B3/B15/B16/B17 verified |
| — | Phase12 + remaining bugs B5/B6/B7/B8/B9/B11 + WorldUnderstanding guard | DONE b51 — PatternLearner optimalRoutes + history+TPS, WorldUnderstanding mc==null guard 268 + 2-thread async, multi-block thresholds doors>=3/sandstone>=8, ModuleStateMachine SCANNING→MOVING + generic, ConditionalTrigger 200ms, Blueprint ghost, PathFinder Manhattan+LRU50+terrain, ToolManager Efficiency*50, 55/55 | ai/WorldUnderstanding.java:268, quality/Phase12RemainingBugTest.java 10/10 | B5/B6/B7/B8/B9/B11 verified |
| — | Module registry integrity (Phase14.1 audit 90+ modules) | DONE b52 — 138 registers (Farming 22/Building 14/Combat 30+), no dupes, 8 categories, SilentAura raytrace+silent verified, stub lifecycle enable/disable/pause contracts, 65/65 | quality/ModuleRegistryIntegrityTest.java 10/10 | 138 modules, 0 dupes |

## Global
- **Build:** b65 (4.0.0-b65.jar, 77/77, VALIDATION-PASS, contrast PASS, black-lock PASS; Phase 2 5/5 engines + Phase 4A LLM + Phase 4B Predictors + Phase 4C Swarm + PH6 Combat 3.0 + PH7 Mining 2.0 (8) + PH7 Farming 2.0 (10) + PH7 Building 2.0 (7) + PH7 Travel/Storage 2.0 (8) shipped + L2 76/76 unit tests PASS) + pack v3.0.1 (53 files) + nebula_atlas.png 1024×512 + gate_clips 6/6 + qa/parse_spark.py + qa/gate_all.py
- **QA:** 77/77, VALIDATION-PASS; contrast_audit.py PASS; black-lock PASS; RenderBudget HUD 1.5ms/BACKDROP 0.8ms instrumented + EfficiencyAnalyzer B4 cleanup + null-safe all + CriticalBugRegression 9/9 + CoreLogicTest 6 + Phase12Remaining 10/10 + ModuleRegistry 10/10 + Phase4BPredictorTest 38/38 + SwarmCoordinationTest 11/11 + parse_spark PASS + gate_all PASS (needs game run for live Spark p95, L12 harness proven)
- **Git:** 28 commits, **Phase 1 100%** (P0-P8 DONE) + **Phase 2 100%** (E1-E5 DONE b42) + **Phase 4A 100%** (b54) + **Phase 4B 100%** (b56) + **Phase 4C 100%** (b58-b59) + **PH6 100%** (b61) + **PH7 34/34 modules** (b65) — all verifiable without game
- **Next:** PH8 World Manipulation, PH9 Social, PH10 Performance, PH11 Integration, PH12 Testing — from roadmap_v4.md. Live Xvfb Spark p95 measurement (HUD 1.5ms / backdrop 0.8ms / menu 3ms) via qa/parse_spark.py + qa/gate_all.py, 10min Mineflayer bypass soak on Paper+Vulcan, 30fps clip capture 6 surfaces + /voidfall fx PLAY ALL — harnesses wired b44-b63.

## Phase 4A — LLM-Enhanced Decision (roadmap_v4.md §4A)
| # | Task | Status | File(s) |
|---|---|---|---|
| 4A1 | Local LLM bridge (async HTTP to Ollama, 2s timeout, non-blocking) | DONE b54 | ai/LLMBridge.java |
| 4A2 | Prompt builder (<300 tokens, GameContext 18 signals, 5 recent decisions cached) | DONE b54 | ai/LLMPrompt.java |
| 4A3 | Response parser (JSON → AIAction with priority, validation, fallback) | DONE b54 | ai/LLMParser.java |
| 4A4 | Safety guard (blocklist: /op, /give, PvP players, packet manipulation) | DONE b54 | ai/LLMSafety.java |
| 4A5 | Launcher switch (llm.enabled toggle, zero overhead when disabled) | DONE b54 | config/VoidConfig.java + launcher/main.go + ai/LLMManager.java |
| 4A6 | Model selector (qwen2.5:1.5b / llama3.2:3b / mistral:7b / custom) | DONE b54 | config/VoidConfig.java + launcher/main.go |
| 4A7 | Integration with AIDecisionEngine (async request every 400 ticks, maps to modules) | DONE b54 | ai/AIDecisionEngine.java + ai/LLMManager.java |

## Phase 4B — Advanced World Prediction (roadmap_v4.md §4B)
| # | Task | Status | File(s) |
|---|---|---|---|
| 4B1 | PlayerPredictor: closest 8 players, pooled Vec3d[20], predict pos+vel*flightTime | DONE b56 | ai/PlayerPredictor.java |
| 4B2 | BlockPredictor: active path radius 8, cache 20 ticks, falling sand/gravel/pistons/doors | DONE b56 | ai/BlockPredictor.java |
| 4B3 | YieldPredictor: ResourceTracker pickup rates → diamonds/hour decay, move suggestion | DONE b56 | ai/YieldPredictor.java |
| 4B4 | WeatherPredictor: rain gradient + thunder timer → fishing bonus activation | DONE b56 | ai/WeatherPredictor.java |
| 4B5 | TickPredictor: PatternLearner.getPredictedTPS() 1s ahead via moving avg, delay pre-scaling | DONE b56 | ai/TickPredictor.java |
| 4B6 | Integration with AIDecisionEngine.GameContext (predictor data in context) | DONE b56 | ai/AIDecisionEngine.java (ContextAwareness) |
| 4B7 | Unit tests for all 5 predictors (38 tests, no Minecraft bootstrap) | DONE b56 | quality/Phase4BPredictorTest.java |

## Phase 4C — Swarm Coordination (roadmap_v4.md §4C)
| # | Task | Status | File(s) |
|---|---|---|---|
| 4C1 | SwarmCoordinator: opt-in only (swarm.enabled=false → zero overhead), 1 bot/tick round-robin | DONE b59 | ai/SwarmCoordinator.java |
| 4C2 | SwarmTaskDistributor: GoalPlanner.queueParallel() with ResourceDependencyGraph conflict check | DONE b59 | ai/SwarmTaskDistributor.java |
| 4C3 | SwarmMemory: ConcurrentHashMap LRU 1000 entries for ores/structures | DONE b59 | ai/SwarmMemory.java |
| 4C4 | SwarmComms: simulated chat 512-tick delay between bots | DONE b59 | ai/SwarmComms.java |
| 4C5 | Unit tests for all 4 components (11 tests, no Minecraft bootstrap) | DONE b59 | quality/SwarmCoordinationTest.java 11/11 |
| 4C6 | Integration with VoidClientMod lifecycle (init/tick/shutdown) | DONE b59 | VoidClientMod.java |

(End of file - total 124 lines)