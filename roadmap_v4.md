# VOIDFALL CLIENT — Roadmap v4 (HUGE)

> **Version:** 4.0.0 → 5.0.0
> **MC Version:** 1.21.1 (Fabric, Yarn 1.21.1+build.3, Java 21, Loom 1.10, Loader 0.16.5, Fabric API 0.105.0+1.21.1)
> **Previous:** v3 (1.1.0→3.0.0) completed; its superseded planning files were retired. `ROADMAP_STATUS.md` contains the current completion record.
> **Philosophy:** Client-side only, human-like automation, zero stubs, everything actually renders / actually mines / actually crafts
> **Scope:** This is the real next cycle — no fluff, no time boxes, just tasks with file:line DoD

---

## DEPENDENCIES (Current Mod) — `gradle.properties:1` + `fabric.mod.json:26` + `build.gradle:22`

| Dependency | Version | File |
|------------|---------|------|
| Minecraft | 1.21.1 | `gradle.properties:2` |
| Yarn mappings | 1.21.1+build.3 | `gradle.properties:3` |
| Fabric Loader | 0.16.5 | `gradle.properties:4` |
| Fabric API | 0.105.0+1.21.1 | `gradle.properties:12` |
| Java | 21 (release 21) | `build.gradle:38` / `fabric.mod.json:29` |
| Gradle | 8.14 | (wrapper) |
| Loom | 1.10-SNAPSHOT | `build.gradle:2` |
| Access Widener | `voidclient.accesswidener` | `build.gradle:15` |
| Mixins | `voidclient.mixins.json` | `fabric.mod.json:22` |

All `modImplementation` via `fabric-loom` maven `https://maven.fabricmc.net` `settings.gradle:4`.

---

## CRITICAL BUGFIXES STILL OPEN (Do First)

| # | Bug | File(s) | DoD |
|---|-----|---------|-----|
| B1 | `PlayerEntity.networkHandler` field doesn't exist — use `player.networkHandler` getter via accessor | `core/PlayerController.java` | No compile error, ping fetch works |
| B2 | `AntiCheatProfile` duplicate fields still present in some branches (verify) | `multiplayer/AntiCheatProfile.java` | Clean build, no duplicate error |
| B3 | `AntiCheatProfile` builder mismatch (enum constants vs constructor) | same | Builder builds all profiles without exception |
| B4 | `EfficiencyAnalyzer` reflection fragile — field renames fail silently | `ai/EfficiencyAnalyzer.java` | Replace with accessor mixin or public API, no reflection |
| B5 | `PatternLearner` `optimalRoutes` never populated (recordAction stub) — now fixed in V3 but verify via `PatternLearner.java:200` | `ai/PatternLearner.java` | After 20 mining actions, `optimalRoutes` size >0 |
| B6 | `WorldUnderstanding` light scan `~10K` reads/sec lag — V3 async fixes but verify main thread <5ms | `ai/WorldUnderstanding.java:65` | F3 profile <5ms |
| B7 | `StructureRecognition` false positives on cobble/planks | `visual/StructureRecognitionModule.java` | No trigger on random cobble, only multi-block signatures |
| B8 | `ModuleStateMachine` never called `transition()` — V3 fixed via `Module.java:36` auto-detect, verify no state stays DISABLED | `module/Module.java:140` | Enable MobGrinder, log shows SCANNING→MOVING→MINING |
| B9 | `ConditionalTriggerEngine` fires every tick no cooldown | `core/ConditionalTriggerEngine.java` | Add 20-tick cooldown per trigger, verify not spam |
| B10 | `HotkeyManager` GLFW poll every tick | `core/HotkeyManager.java` | Only poll when hotkeys bound, else idle |
| B11 | `BlueprintBuilder` no render — ghost blocks never drawn | `build/PreviewRenderer.java` | Ghost renders via WorldRender hook |
| B12 | `ScheduleSystem` uses `ZonedDateTime` not world time | `ai/ScheduleSystem.java` | Use `world.getTimeOfDay()` for day/night triggers |
| B13 | `FallCalculator` ignores Feather Falling/armor | `safety/FallCalculator.java` | Factor `EnchantmentHelper.getLevel(FeatherFalling)` + `ArmorItem` reduction |
| B14 | `PathFinder` no cache | `core/PathFinder.java` | `Map<startGoal, Path>` LRU 50, hit rate logged |
| B15 | `WorldScanner` `invalidateChunk()` not called on place/break | `core/WorldScanner.java:188` | Call from `PlayerController.placeBlock/breakBlock` |
| B16 | `ESPRenderer` `projectToScreen` is approximation (no `GameRenderer.getProjectionMatrix`) — works but inaccurate at edges | `visual/render/ESPRenderer.java:515` | Replace with `WorldRenderer` matrix or document as approximation |
| B17 | `WorldUnderstanding.getBlockBreakingInfos()` via reflection — fragile | `visual/render/ESPRenderer.java:685` | Add accessor mixin `ClientWorldAccessor` |
| B18 | `Statistics.getScreenshotRecorder()` used wrong API (fixed via `IntegrationManager`) — verify | `stats/Statistics.java:97` | Uses `IntegrationManager.screenshotMilestone` not direct |
| B19 | `MacroSystem` `globalVariables` `Map` missing import (fixed) — verify no other missing imports | `core/MacroSystem.java:53` | Clean build |
| B20 | `WandSelection.getSelection()` vs `getMinCorner/getMaxCorner` mismatch (fixed) — verify | `build/WandSelection.java:80` | Terraforming uses `getMinCorner` |

---

## PHASE 4 — NEXT-GEN AI (v4 core, no fluff)

### 4A — LLM-Enhanced Decision (Optional, Client-Side, Launcher-Gated)

| # | Task | File | DoD |
|---|------|------|-----|
| 4A1 | Local LLM bridge: expose `GameContext` 18 signals + inventory + nearby entities as JSON to optional local LLM via `http://localhost:11434` (Ollama) — **async, non-blocking, 2s timeout** | `ai/LLMBridge.java` (new) | No crash when LLM offline, falls back to utility scoring, main thread <1ms |
| 4A2 | Prompt builder: `You are Voidfall AI, phase=MINING, health=0.8, nearbyHostiles=2, inventoryFull=60%... Recommend next action:` — **prompt <300 tokens, cache last 5 decisions** | `ai/LLMPrompt.java` | Prompt <300 tokens, includes 5 recent decisions |
| 4A3 | Response parser: LLM returns `{"action":"mine","target":"diamond_ore","reason":"low diamonds"}` → queue as `AIAction` with `priority=8` | `ai/LLMParser.java` | Invalid JSON falls back, logs warning |
| 4A4 | Safety guard: LLM never suggests chat spam, illegal packet manipulation, or disallowed server commands | `ai/LLMSafety.java` | Blocklist tested: `/op`, `/give` rejected |
| 4A5 | **Launcher switch**: Voidfall Launcher toggles `llm.enabled` (writes `config/voidfall/llm.json`), mod reads on startup — if off, **all LLM code paths disabled, zero overhead** | `config/VoidConfig.java` + `launcher/llm_switch.go` | Launcher toggle → mod respects instantly, no LLM classes loaded |
| 4A6 | Model selector: Launcher dropdown `mistral:7b` / `llama3.2:3b` / `qwen2.5:1.5b` / `custom` — smaller models for low-end hardware | `launcher/model_selector.go` | Selected model written to `llm.json`, mod uses endpoint + model |
| 4A7 | Manual gate: With Ollama running selected model, watch bot for 10 min, LLM suggests mining when diamonds low vs building when shelter needed — verify different suggestions per context | In-game | 2 suggestions differ by context |

**Performance Reality Check:**
- `mistral:7b` = ~4.1GB RAM, 2-5s response on CPU, 0.5-1s on GPU — **too slow for real-time decisions**
- **Recommended default**: `qwen2.5:1.5b` (~1GB RAM, 200-500ms CPU) or `llama3.2:3b` (~2GB RAM, 500ms-1s CPU)
- **Fallback**: Utility scoring (existing `AIDecisionEngine`) runs in <0.1ms, always available
- **Architecture**: LLM runs **async on separate thread**, main thread never blocks. If LLM times out (>2s), falls back silently.

### 4B — Advanced World Prediction (Lightweight, Cached)

| # | Task | File | DoD |
|---|------|------|-----|
| 4B1 | Player prediction: track **closest 8 players** velocity + yaw/pitch history `Vec3d[20]` **pooled array (no allocations)**, predict `pos + vel*flightTime` for BowAimbot/PvP | `ai/PlayerPredictor.java` (new) | Bow hits moving target >50% at 20 blocks, <0.2ms/tick |
| 4B2 | Block prediction: only for blocks **in PathFinder's active path** (radius 8), cache results 20 ticks — falling sand/gravel, piston extensions, door toggles | `ai/BlockPredictor.java` | PathFinder avoids predicted falling blocks, <0.1ms/tick |
| 4B3 | Market prediction: track `ResourceTracker` item pickup rates per hour → predict `diamonds/hour` decay, suggest moving when `yield <50% avg` | `ai/YieldPredictor.java` | Notification "Yield down 60% — move 32 blocks" |
| 4B4 | Weather prediction: `world.getRainGradient` + thunder timer → predict rain in 30s, suggest fishing bonus | `ai/WeatherPredictor.java` | Fishing module activates pre-rain |
| 4B5 | Tick prediction: `PatternLearner.getPredictedTPS()` 1s ahead via `serverTicks` moving avg → pre-scale delays | `ai/TickPredictor.java` | TPS drop predicted before it happens |

**Performance Notes:**
- **Pooled `Vec3d` arrays** — zero GC allocations per tick
- **Radius-limited** — only process entities/blocks near player
- **Cached** — block predictions valid 20 ticks, player predictions 5 ticks
- **Total budget**: <0.5ms/tick for all 4B predictors combined

### 4C — Swarm Coordination (Opt-In, Lightweight, Single-Player)

| # | Task | File | DoD |
|---|------|------|-----|
| 4C1 | **Opt-in only**: `VoidConfig.swarm.enabled` (default `false`) — when off, zero code runs, zero allocations | `config/VoidConfig.java` | Toggle persists, no overhead when disabled |
| 4C2 | Virtual swarm: **1 simulated bot per tick (round-robin)**, not 3-5 parallel. Roles: `miner/fighter/builder/farmer` assigned via `AIDecisionEngine` weighted scoring | `ai/SwarmCoordinator.java` (new) | Logs role assignment per tick, <0.5ms/tick |
| 4C3 | Task delegation: `GoalPlanner.queueParallel()` — distribute: miner gets `diamond_ore`, builder gets `shelter`, farmer gets `wheat` | `ai/SwarmTaskDistributor.java` | No resource conflict (vs `ResourceDependencyGraph.getCommonIngredients`) |
| 4C4 | Shared memory: `SwarmMemory` `ConcurrentHashMap<String,BlockPos>` for discovered ores/structures — **max 1000 entries, LRU eviction** | `ai/SwarmMemory.java` | Second bot prefers known vein via `PatternLearner` |
| 4C5 | Communication delay: simulated chat `512` ticks between bots, not instant | `ai/SwarmComms.java` | Logs delayed messages |

**Performance Reality Check:**
- Original 3-5 bots × full decision engine = 3-5x CPU — **unacceptable**
- **Fixed**: 1 bot/tick round-robin = ~20% of one decision cycle/tick
- **Memory**: LRU 1000 entries = ~200KB, bounded
- **Gated**: `swarm.enabled=false` → classes not instantiated, no GC pressure

---

## PHASE 5 — VISUALS 2.0 (Post-Processing + Shaders)

| # | Feature | What's New vs v3 (already has Chams/XRay/Minimap/Chest/Item/Waypoints/Health/NameTags/Reach/TargetHUD/Trail) | File | DoD |
|---|---------|----------------------------------------------------------------------------------------------------------------|------|-----|
| 5.1 | Shader Chams | Real outline shader via `RenderLayer.getOutline()` + `OutlineVertexConsumerProvider` instead of box lines | `visual/render/ShaderChams.java` | Entity glows through walls with outline, not just box |
| 5.2 DONE-IN-SESSION | ESP Tracers v2 | Bezier curve tracers from screen center to entity with gradient alpha, not straight lines | `visual/render/TracerRenderer.java` | Curve visible, gradient fades |
| 5.3 | X-Ray v2 | Include `BlockState` nbt check: only highlight ores with `exposed` (air adjacent), hide buried ores until cave found, age-based fade | `visual/render/ESPRenderer.java:305` | Buried diamonds not highlighted |
| 5.4 | Block Highlight v2 | Fill + outline with `RenderLayer.getDebugFilledBox` + `getLines`, pulsing per-block | `visual/render/BlockHighlight.java` | Filled translucent + outline |
| 5.5 DONE-IN-SESSION | Waypoints v2 | Import/export via `waypoints.json` + share via base64, minimap waypoint icons, death auto-create | `visual/render/WaypointManager.java` | `/voidfall waypoint add base` persists after restart |
| 5.6 DONE-IN-SESSION | Nametags v2 | Health-based color lerp + armor preview (small icons), ping + TPS, distance + dimension | `visual/render/NametagRenderer.java` | Armor icons visible |
| 5.7 DONE-IN-SESSION | Health Bars v2 | Animated `lerp` on damage, absorption (yellow) overlay, poison/wither tint | `visual/render/HealthBarRenderer.java` | Smooth animation, not snap |
| 5.8 | Inventory Preview | Hover over chest ESP shows `Container` contents as `DrawContext` tooltip (9 slots) without opening | `visual/render/ContainerPreview.java` | Preview on hover within 8 blocks |
| 5.9 DONE-IN-SESSION | Particle Trail v2 | `TrailRenderer` with `Particle` `END_ROD` + `DRAGON_BREATH` per `Voidfall Trail` toggle, length 64, per-module color | `visual/render/TrailRenderer.java` | Trail visible behind player, per-module |
| 5.10 | FreeCam | `FreeCamModule` — detach camera, move `WASD` + `Space/Shift`, player stays, chunk culling disabled | `module/visual/FreeCamModule.java` | Camera moves, player not |
| 5.11 DONE-IN-SESSION | Fullbright v2 | Gamma `16` + `NightVision` effect + `Lightmap` override, not just gamma | `module/visual/FullbrightModule.java` | Cave fully lit, not just bright |
| 5.12 DONE-IN-SESSION | Zoom | `ZoomModule` — hold `C` to lerp FOV `70→15` with `0.2s` ease, mouse sensitivity scaled | `module/visual/ZoomModule.java` | Zoom smooth, not snap |

---

## PHASE 6 — COMBAT 3.0 (More PvP, More Packets, More Legit)

| # | Module | Impl Spec (Unchanged from v3 + new) | File | DoD |
|---|--------|--------------------------------------|------|-----|
| 6.1 | Scaffold PvP v2 | Add `Tower` mode (place below + jump), `SafeWalk` edge check `BlockPos.down().isAir()` → `sneak=true` | `module/combat/ScaffoldPvPModule.java` | Tower 10 blocks without falling |
| 6.2 | KillAura | Rotate via `PlayerController.lookAtEntity()` + `getAttackCooldownProgress>=1` + `min 8 ticks` between hits, wall check via `RaycastContext` | `module/combat/KillAuraModule.java` (new) | Hits 3 dummies within 4 blocks, no hit through wall |
| 6.3 | CrystalAura | Already `AutoCrystal` — add `FacePlace` (place even if targetDamage <6 if target health <4) + `AntiFriend` (don't hit friends via `PlayerEntity.getTeam`) | `module/combat/AutoCrystalModule.java` | FacePlace triggers on low HP |
| 6.4 | BowAimbot v2 | Already exists — add `ChargePrediction` (full charge 1.0s vs quick 0.2s) + `WaterCompensation` (+0.1 pitch when target in water) | `module/combat/BowAimbotModule.java` | Hits moving target in water 60% |
| 6.5 | AimAssist v2 | Add `RecoilControl` (compensate bow recoil) + `TargetSwitch` delay 200ms before switching | `module/combat/AimAssistModule.java` | No jitter when switching |
| 6.6 | Surround v2 | Add `Center` (pull to center of block via `PlayerController.moveTo`) before placing, `Extend` (place 2nd layer if 1st broken) | `module/combat/SurroundModule.java` | Centered before place, 2-layer if needed |
| 6.7 | AutoTrap v2 | Add `TopFill` (place above head even if not air via `piston` helper) + `Smart` (skip if target already trapped 4/5) | `module/combat/AutoTrapModule.java` | Top placed even when target jumps |
| 6.8 | Velocity v2 | Add `Matrix` mode (alternative to packets: `player.setVelocity` with `0.6` horizontal) for stricter anti-cheats | `module/combat/VelocityModule.java` | Matrix mode reduces without packet |
| 6.9 | Reach v2 | Add `HitThroughWalls` toggle (false by default) for `RaycastContext` ignore vs `COLLIDER` | `module/combat/ReachModule.java` | Wall hits only when enabled |
| 6.10 | AutoTotem v2 | Already `AutoTotemModule` in safety — add `Gapple` fallback (if no totem, gapple) + `OffhandCrystal` (place crystal then totem) | `module/safety/AutoTotemModule.java` | Gapple used when no totem |
| 6.11 | AutoGapple | New: eat gapple at `<8 HP` or when `absortion<2`, prioritize `enchanted>normal` | `module/combat/AutoGappleModule.java` (new) | Eats at threshold, not spam |
| 6.12 | Blink | `BlinkModule` — buffer packets in `PacketRateLimiter`, send on disable for teleport desync | `module/combat/BlinkModule.java` (new) | Buffer 100 packets, flush on disable, no desync kick |
| 6.13 | AntiBot | Detect bots via `PlayerListEntry` ping 0 or NPC `getTeam==null` + `isSleeping` check, ignore in aura | `module/combat/AntiBotModule.java` (new) | Bot not targeted |
| 6.14 | Criticals v2 | Already exists — add `Bypass` (packet + edit combo for NCP) | `module/combat/CriticalsModule.java` | Bypass works on NCP test server |
| 6.15 | TriggerBot | `TriggerBotModule` — only click when crosshair `EntityHitResult` within 4 ticks of `getAttackCooldownProgress>=1` | `module/combat/TriggerBotModule.java` (new) | No swing when not over entity |
| 6.16 | AntiKnockback | Alias of Velocity but with `KnockbackEvent` mixin cancel | `module/combat/AntiKnockbackModule.java` | Same as Velocity but via event cancel |

---

## PHASE 7 — MINING/FARMING/BUILDING 2.0 (More Automation)

### Mining 2.0 (8 new)

| # | Module | Spec | File | DoD |
|---|--------|------|------|-----|
| 7A1 | AutoMiner | `VeinMiner` + `TunnelBore` hybrid: mine 3×3 tunnel, auto-detect ore adjacent via `WorldScanner` within 2, detour to vein then return | `module/mining/AutoMinerModule.java` | Mines tunnel + detours to 2-block adjacent diamonds |
| 7A2 | OreMiner | Target specific ore via `OreAlert` list, path via `MiningRoutePlanner` Y-level, ignore others | `module/mining/OreMinerModule.java` | Only mines diamonds when set |
| 7A3 | BedrockBreaker | Already `TunnelBore` — add piston head glitch at `Y=-64` via `BlockPos` piston placement + `WorldScanner` for bedrock | `module/mining/BedrockBreakerModule.java` | Breaks bedrock at -64 (if enabled) |
| 7A4 | AutoSmelt v2 | Already `AutoSmelt` — add `AutoDeposit` when furnace out full, `FuelCheck` via `RecipeDatabase.getFuelValue` | `module/mining/AutoSmeltModule.java` | Deposits when full, not overflow |
| 7A5 | Quarry v2 | Already `QuarryModule` — add `ChunkLoader` via `ChunkPos` keep loaded, `YLevel` per ore table | `module/mining/QuarryModule.java` | Keeps chunk loaded while mining |
| 7A6 | StripMine v2 | Already `StripMineModule` — add `VeinFollow` (when vein found, switch to `VeinMiner` until vein done) | `module/mining/StripMineModule.java` | Follows vein |
| 7A7 | SandMiner | Mine sand/gravel at `Y=63` near water, handle falling, place torch below | `module/mining/SandMinerModule.java` | Mines sand without suffocate |
| 7A8 | ObsidianFarm | Nether portal obsidian farm: place water on lava via `FluidInfo` `W11`, break obsidian | `module/mining/ObsidianFarmModule.java` | Farms 16 obsidian/hour |

### Farming 2.0 (10 new)

| # | Module | Spec | File | DoD |
|---|--------|------|------|-----|
| 7B1 | AutoFish v2 | Cast at water with sky access `world.canSeeSky(pos)`, detect bobber dip via `FishingBobberEntity.isInWater()` + `velocity.y<0` + `onGround`, reel `use` + `lure/luck` handling | `module/farming/AutoFishModule.java` | Catches fish 80% casts |
| 7B2 | BeeFarm | Already `KelpFarm` covers honey — split to dedicated: `Beehive` `honey_level 5` via `BlockState.get(HoneyLevel)`, place campfire `BlockPos.down()` to pacify, shears vs bottle | `module/farming/BeeFarmModule.java` | Harvests 5-level hives only |
| 7B3 | TreeFarm v2 | Already `TreeFarmModule` — add `Bonemeal` acceleration `isFertilizable` check + `AutoReplant` sapling 2×2 spruce/dark oak handling | `module/farming/TreeFarmModule.java` | Bonemeals small trees |
| 7B4 | AnimalBreed v2 | Already `AnimalFarm` — add `AutoBreed` limit `24 per chunk` via `world.getEntitiesByClass(Animal, Box)` + `isBaby` check | `module/farming/AnimalBreedModule.java` | Caps at 24 |
| 7B5 | VillagerTrade v2 | Already `AutoTrade` — add `Reroll` (break workstation → place → check offer) + `Zombify` (splash `Weakness` + `Golden Apple`) | `module/farming/VillagerTradeModule.java` | Rerolls to mending |
| 7B6 | BerryFarm | Separate from `KelpFarm`: `SweetBerryBush` age `3` via `SweetBerryBushBlock.AGE`, `CaveVines` `hasBerries` | `module/farming/BerryFarmModule.java` | Only harvest age 3 |
| 7B7 | MushroomFarm | `HugeMushroom` via bonemeal on `Mushroom` on `Podzol/Mycelium`, harvest 5×5 | `module/farming/MushroomFarmModule.java` | Grows huge, harvests |
| 7B8 | FlowerFarm | `BoneMeal` on `GrassBlock` → `Flower` via `WorldScanner` find `Flower` within 6, break | `module/farming/FlowerFarmModule.java` | Farms poppy/dandelion |
| 7B9 | NetherWart v2 | Already `NetherWartModule` — add `SoulSand` layout 8×8 with ` soul_sand` not `soul_soil` check | `module/farming/NetherWartModule.java` | 8×8 layout |
| 7B10 | Composter | Auto-feed excess `SEEDS`/`WHEAT` into `Composter` `LEVEL` 0-7 via `ComposterBlock.LEVEL`, collect `BoneMeal` at 7 | `module/farming/ComposterModule.java` | Feeds until 7 |

### Building 2.0 (8 new)

| # | Module | File | DoD |
|---|--------|------|-----|
| 7C1 | Schematic v2 | `Sponge .schem` + `Litematica .litematica` + `WorldEdit .schem` parsers already stub — now full NBT `Palette` decompress + `BlockData` array + `Identifier` resolve | `build/SchematicSystem.java` | Loads 100×100 schematic without crash |
| 7C2 | CopyPaste v2 | `WandSelection` copy `BlockPos` area → `BlueprintSystem.BlockData[]` + paste at offset with `Rotation` 0/90/180/270 handling `Stairs`/`Piston` `FACING` | `build/CopyPaste.java` | Rotates stairs correctly |
| 7C3 | WallBuilder v2 | Already `WallBuilder` — add `Window` gap 2×2 every 5 + `Door` gap via `Blueprint` | `build/WallBuilderModule.java` | Windows every 5 |
| 7C4 | FloorPlanner | Already exists as `RoadBuilder` — add checker/herringbone/random via `Block` palette cost via `RecipeDatabase` | `build/FloorPlanner.java` | Costs via RecipeDatabase |
| 7C5 | RoofBuilder | Already `AutoRoof` — add `Gabled`/`Hipped`/`Domed` already done, now add `Mansard` + `Gambrel` | `build/AutoRoofModule.java` | 5 shapes now |
| 7C6 | Staircase | Already `StaircaseBuilder` — add `Spiral` vs `Straight` via `Direction` rotate | `build/StaircaseBuilderModule.java` | Spiral works |
| 7C7 | Bridge v2 | Already `BridgeModule` — add `Arch` vs `Flat` + `Railing` | `build/BridgeModule.java` | Arch + railing |
| 7C8 | Tower v2 | Already `TowerModule` — add `Watchtower` with `Ladder` + `Trapdoor` + `Scaffolding` auto-remove | `build/TowerModule.java` | Scaffolding removed after |

### Travel/Storage 2.0 (8 new)

| # | Module | File | DoD |
|---|--------|------|-----|
| 7D1 | ElytraNav v2 | Already `ElytraModule` + `ElytraRoute` — add `Firework` boost `pitch -30` distance vs `+30` altitude + `Kinetic` crash avoid via `FallCalculator` | `module/travel/ElytraNavModule.java` | No kinetic death |
| 7D2 | BoatFly | `BoatFlyModule` — `Boat` `isOnGround=false` + `velocity.y` control `Space/Shift` | `module/travel/BoatFlyModule.java` | Boat flies |
| 7D3 | Spider | `SpiderModule` — `player.isClimbing` via `BlockPos` wall check + `velocity.y` up | `module/travel/SpiderModule.java` | Climbs walls |
| 7D4 | SafeWalk | `SafeWalkModule` — `sneak=true` when `BlockPos.down().isAir()` edge check | `module/travel/SafeWalkModule.java` | No fall off edge |
| 7D5 | InventorySort | Already `SortInventory` — add `Smart` (group `tools/food/blocks` via `ItemCategory` + `RecipeDatabase` tag) | `module/storage/SortInventoryModule.java` | Groups tools together |
| 7D6 | AutoDrop | `AutoDropModule` — blacklist `Cobble/Dirt/Gravel` via `ItemFilter` + `drop` via `player.dropItem` | `module/storage/AutoDropModule.java` | Drops dirt |
| 7D7 | AutoArmor v2 | Already `AutoArmorModule` — add `Enchant` score via `ToolManager` + `Curse` avoid `Binding` | `module/utility/AutoArmorModule.java` | Best armor with enchants |
| 7D8 | AutoEat v2 | Already `AutoEatModule` — add `Gapple` at `<6 HP` vs `Steak` otherwise + `Saturation` check | `module/utility/AutoEatModule.java` | Gapple when low |

---

## PHASE 8 — WORLD MANIPULATION & AUTOMATION 2.0

| # | Feature | Spec | File | DoD |
|---|---------|------|------|-----|
| 8.1 | Nuker | `NukerModule` — break blocks in `radius 3-6` via `WorldScanner.findBlocksCached` + `PlayerController.breakBlock` 3/tick max, filter `whitelist/blacklist` | `module/mining/NukerModule.java` | Breaks 3/tick within 6 |
| 8.2 | AutoTool | `AutoToolModule` — `ToolManager` scoring per `BlockState` + `Enchantment` + `Durability` vs `InventoryManager` | `module/utility/AutoToolModule.java` | Switches to correct tool before break |
| 8.3 | FastBreak | `FastBreakModule` — `ClientPlayerInteractionManager.updateBlockBreakingProgress` + `0.5` speed multiplier via mixin `BlockBreakSpeed` | `mixin/FastBreakMixin.java` | Breaks 2x faster |
| 8.4 | NoFall | `NoFallModule` — `FallCalculator` predicts damage via `EnchantmentHelper.getLevel(FeatherFalling)` + `StatusEffects.SLOW_FALLING` + water bucket clutch at `4` blocks | `module/safety/NoFallModule.java` | No fall damage from 20 blocks |
| 8.5 | Scaffold v2 | Already `ScaffoldWalkModule` — add `Tower` + `Bridge` + `SafeWalk` integration already done | `module/travel/ScaffoldWalkModule.java` | Integrated |
| 8.6 | AutoFarm v2 | Already `AutoFertilize` — add `Composter` + `BoneMeal` + `WaterSystem` integration via `FarmPlanner` | `module/farming/AutoFarmModule.java` | Self-sustaining farm |

---

## PHASE 9 — SOCIAL & MULTIPLAYER 2.0

| # | Feature | Spec | File | DoD |
|---|---------|------|------|-----|
| 9.1 | ChatBot | `ChatBotModule` — respond to `!hello`/`!help` via `ChatIntegrator` with `responseChance` 0.3, not spam | `multiplayer/ChatBotModule.java` | Responds within 2s |
| 9.2 | Party | `PartyModule` — `warps`/`invites` via `/party invite` + follow leader via `GotoModule` | `multiplayer/PartyModule.java` | Follows leader |
| 9.3 | Friend | `FriendManager` — `friend add <name>` via `PlayerListEntry` + `ESP` green vs `AntiBot` ignore friends | `multiplayer/FriendManager.java` | Friend not targeted by aura |
| 9.4 | Spammer | `SpammerModule` — `delay 60s` + `randomize` `nextGaussian` + `ChatIntegrator` integration, default disabled | `multiplayer/SpammerModule.java` | Disabled by default, as v3 fixed |
| 9.5 | AutoReply | `AutoReplyModule` — `onChatReceived` with `mention` + `question` detection via `String.contains("?")` + `responseChance` | `multiplayer/AutoReplyModule.java` | Replies to mentions 30% |

---

## PHASE 10 — PERFORMANCE & POLISH 2.0

| # | Task | File | DoD |
|---|------|------|-----|
| 10.1 | FPS HUD | Already `HudOverlay` — add `FPS` via `MinecraftClient.getCurrentFps()` + `TPS` via `PatternLearner.getPredictedTPS()` + `Ping` via `PlayerListEntry.getLatency()` + `Coords` `XYZ` + `Biome` | `ui/HudOverlay.java` | All 4 displayed |
| 10.2 | Lag Machine Detect | `LagMachineDetector` — count `Entities` >100 in chunk via `WorldUnderstanding.getTrackedEntities()` → warn `Entity limit awareness` | `multiplayer/LagDetector.java` | Warns when >100 entities |
| 10.3 | Packet Optimizer | Already `PacketRateLimiter` 20/tick — add `Bundle` (combine `PlayerMove` packets) + `Compress` (skip duplicate `Look`) | `multiplayer/PacketOptimizer.java` | Bundles, not send duplicates |
| 10.4 | Render Optimizer | `RenderOptimizer` — cull ESP `distanceSq>maxDistSq` already done + `frustum` check via `Camera.isBoxInFrustum(Box)` | `visual/render/RenderOptimizer.java` | Frustum culled, FPS +5 |
| 10.5 | Config Cloud | `ConfigCloud` — export `voidclient/config.json` → base64 `voidfall://` link via `MacroSystem.exportAsBase64` style + import | `config/ConfigCloud.java` | Share via link |
| 10.6 | Theme Editor | `ThemeEditor` — `VoidTheme` accent picker `ColorPicker` + live preview `HudOverlay` | `ui/theme/ThemeEditor.java` | Live preview |
| 10.7 | Keybind Manager v2 | Implemented: persisted profiles, validated import/export, vanilla/module conflict detection, profile application | `module/utility/KeybindManagerModule.java`, `core/HotkeyManager.java` | Conflicts reported; live UI verification pending |
| 10.8 | Search v2 | Implemented: search result state/history fixes and cyan substring match bands in Settings | `module/utility/SearchModule.java`, `ui/SettingsUI.java` | Highlighted; live UI verification pending |

---

## PHASE 11 — INTEGRATION 2.0 (Discord, JEI, Data Packs, Modpack)

| # | Feature | Spec | File | DoD |
|---|---------|------|------|-----|
| 11.1 | Discord RPC v2 | Already `IntegrationManager` — add `Idle` vs `Mining (24 diamonds)` vs `Combat (3 kills)` presence via `DiscordIPC` 15s | `integration/DiscordRPC.java` | Presence updates |
| 11.2 | Screenshot v2 | Already `screenshotMilestone` — add `AutoScreenshot` on `Milestone` + `Death` + `Base` via `ScreenshotRecorder` | `integration/ScreenshotManager.java` | Auto on milestone |
| 11.3 | Logging v2 | Already `voidLogger` 5MB*3 — add `Structured JSON` `{"time":123,"module":"MobGrinder","action":"kill","pos":"100,64,200"}` via `Gson` | `integration/StructuredLogger.java` | JSON logs |
| 11.4 | Crash Recovery v2 | Already `config/voidfall/crash-recovery.json` 30s + `ShutdownHook` — add `Module` state `currentStep` restore via `GoalPlanner` JSON | `integration/CrashRecovery.java` | Restores currentStep |
| 11.5 | JEI v2 | Already `isJEILoaded` — add `IJeiHelpers.getRecipeManager` query for `CraftModule` ingredients vs registry | `integration/JEICompat.java` | JEI recipes shown |
| 11.6 | Data Packs v2 | Already `onDataPackReload` — add `ServerResourcePack` reload `DataPack` event `ReloadableResourceManager` | `integration/DataPackWatcher.java` | Watches reload |
| 11.7 | Modpack v2 | Already `detectModpacks` Create/AE2/Botania — add `Disable` `AutoSmelt` if `Create` + `AE2` storage `BulkTransport` adjust | `integration/ModpackDetector.java` | Disables correctly |
| 11.8 | ReplayMod | `ReplayCompat` — detect `isModLoaded("replaymod")` + `addMarker` for `GoalPlan` start/stop via `ReplayMod` API | `integration/ReplayCompat.java` | Markers in replay |
| 11.9 | WorldEdit | `WorldEditCompat` — `WandSelection` as `BlueprintSystem` source if `isModLoaded("worldedit")` → `Schematic` via `WorldEdit` API | `integration/WorldEditCompat.java` | Uses WE selection |

---

## PHASE 12 — TESTING & QUALITY 2.0 (No More Stubs)

| # | Task | File | DoD |
|---|------|------|-----|
| 12.1 | Unit tests | Test `PathFinder` cost `Manhattan vs Euclidean`, `InventoryManager` slot 0-35, `ToolManager` enchant score `Efficiency V`, `FallCalculator` `20 blocks→6.5 HP`, `AntiCheatProfile` builder | `src/test/java/...` | 20 tests PASS |
| 12.2 | Integration tests | `Module` enable/disable cycle → `StateMachine` `DISABLED→ENABLING→ENABLED→DISABLING→DISABLED`, `TaskChainEngine` `start→full→transition`, `Pipeline` stage `->true` → `isModuleDone` | `src/test/java/...` | 10 tests PASS |
| 12.3 | Thread safety | Already audited `QualityGates.auditThreadSafety()` — add `synchronized` or `ConcurrentHashMap` for `flattenedCache/buildOrderCache` already LRU, document `main thread` owns `Module.tick` + `scanExecutor` 2-thread | `quality/QualityGates.java:1` | Audit log shows no races |
| 12.4 | Memory leak | Already `QualityGates.checkMemoryLeaks()` — `WorldUnderstanding` LRU 1000 caves/500 veins, `PatternLearner` 10K cap prune, `ResourceDependencyGraph` LRU 100, `AIDecisionEngine` 10min/100 | `quality/QualityGates.java:1` | `used<80% max` PASS |
| 12.5 | Performance | Already `profilePerformance()` — `WorldScanner.findBlocksCached` `nanoTime` <5ms main thread, async `ForkJoinPool` | `quality/QualityGates.java:1` | <5ms PASS |
| 12.6 | Null safety | Add `if (mc.player==null||mc.world==null) return;` to every `render()` `tick()` — `ESPRenderer.render()`, `HudOverlay.render()`, `WorldUnderstanding.tick()` already have | `quality/QualityGates.java:1` | No NPE on disconnect |
| 12.7 | Config migration | Already `VoidConfig.load()` `v1→v3` with backup `.corrupted` + graceful fallback — test `v1.0 config.json` with `v4.0` code | `config/VoidConfig.java:69` | Loads v1 config without crash |
| 12.8 | Access widener | Review `voidclient.accesswidener` for unused entries `getBlockBreakingInfos` etc. — remove if not needed | `src/main/resources/voidclient.accesswidener` | No unused |
| 12.9 | Fuzz | Already `fuzzTest()` 200 random `recipeId` + `blueprint` null world → no crash | `quality/QualityGates.java:1` | 0 failures |
| 12.10 | Load | Already `loadTest()` 12k ticks (~10min) 15 modules → `mem delta <5000KB` | `quality/QualityGates.java:1` | <5000KB PASS |

---

## DEFINITION OF DONE — v4

1. `gradlew build` PASS (no warnings for new code)
2. Manual in-game verification performed (screenshot or 2-min video) — required, not optional
3. Logged transition/decision visible (`grep Void: `)
4. No `return true` stubs remain (`grep "return true;"` only in legitimate guards)
5. `GameContext` 18 signals populated each tick, `determinePhase` uses 5+ signals, `isEmergency()` bypasses queue
6. `RecipeDatabase` 300+ recipes, `size()>=300` spot-check `diamond_pickaxe=3 diamond+2 stick`
7. `ResourceDependencyGraph` 100+ raw, `invalidateCache()` works, alternative paths 16
8. `GoalPlanner` 50 templates start without `Module not found` warnings
9. `WorldUnderstanding` async <5ms main thread, structure false positives eliminated
10. `ModuleStateMachine` logs visible transitions, no stuck in `SCANNING`
11. Visuals all render: Chams/XRay/BlockOverlay/Minimap/Chest/Item/Waypoints/Health/NameTags/Reach/TargetHUD/Trail actual `VertexConsumer`/`DrawContext` draw, not `setShaderColor` stub
12. Combat 16 modules have real packet/physics impl, not one-liners, PvP tested on dummy
13. Update `roadmap_v4.md` checkbox to ✅ with `file:line` + date

## PHASE 13 — VOIDFALL THEME & UX OVERHAUL

| # | Task | File | DoD |
|---|------|------|-----|
| 13.1 | **Voidfall Texture Pack** — Full resource pack: custom item/block textures, GUI sprites, font, particles, sky, UI elements all in voidfall palette (`#0a0a1e` bg, `#00d4aa` accent, `#16213e` panels). Pack format 15+, auto-loaded via launcher. | `assets/voidfall/` | Pack loads, all vanilla textures replaced, no pink/black missing |
| 13.2 | **Tab Menu HUD Integration** — Move HUD toggle + active modules display to pause/tab menu overlay. Press `Tab` → shows active modules, safety status, session stats in voidfall theme. Press `V` → opens full UI. | `ui/TabMenuHud.java`, `mixin/GuiIngameMixin.java` | Tab menu shows modules + safety + session, voidfall themed |
| 13.3 | **HUD Overhaul v2** — Animated panels with voidfall glow/pulse, safety indicator (CRITICAL/HIGH/MED/SAFE pulsing), session mini (time + diamonds/blocks), player stats (HP/hunger/XP/armor) with animated bars. Draggable via `/voidfall hud`. | `ui/HudOverlay.java`, `ui/HudEditScreen.java` | All panels animate, safety pulses, drag works, persists |
| 13.4 | **Main UI v2** — Voidfall grid + particles, animated title glow, slide-in entrance, 6 main buttons with hover glow, 4 quick presets (PvP/Mining/Farm/Stop), animated status bar (safety + active count + TPS). | `ui/VoidUI.java`, `ui/render/VoidRender.java` | All animations smooth, presets work, status bar updates |
| 13.5 | **ModuleListUI v2** — Category cards with progress bars, animated toggle switches (slide + glow), expandable settings panel, search with highlight, favorites tab, dependency icons. | `ui/ModuleListUI.java`, `ui/ModulesUI.java` | Toggles animate, search highlights, favorites persist |
| 13.6 | **Wand & Blueprint UI** — Voidfall wand model/texture, preview ghost blocks with animated outline, rotate/mirror/elevate preview, material collection list. | `ui/BlueprintScreen.java`, `build/PreviewRenderer.java` | Wand is voidfall themed, preview animates |
| 13.7 | **Command Updates** — `/voidfall` opens UI, `/voidfall preset pvp|mining|farm|stop`, `/voidfall wand` gives Voidfall Wand (custom model), `/voidfall hud` opens editor. Help text updated. | `command/VoidCommand.java` | All commands work, help text accurate |

---

## PHASE 14 — MODULE RELIABILITY PASS

| # | Task | File | DoD |
|---|------|------|-----|
| 14.1 | **Audit all 90+ modules** — Each module: enables/disables cleanly, no "Module not found" warnings, state machine transitions logged, dependencies met, settings persist. | All `module/*.java` | `/voidfall selftest` passes, no warnings in log |
| 14.2 | **Fix broken modules** — Auto Miner, Auto Smelt, Deposit, Vein Miner, Auto Tool, Auto Armor, Auto Eat, Auto Totem, Auto Shield, Reach, Hit Select, Anti Knockback, Anti AFK, Auto Fish, Auto Smelt, Deposit. | Respective module files | `/voidfall start <module>` works for all |
| 14.3 | **Preset System** — `/voidfall preset pvp|mining|farm|stop` enables correct module sets. UI preset buttons call same logic. | `command/VoidCommand.java`, `ui/VoidUI.java` | Presets enable correct modules |

---

*Last updated: August 2026 — Added Phases 13-14 for Voidfall theme overhaul + module reliability. Version: 4.0.0-b13 `gradle.properties:7`*
