# VOIDFALL CLIENT — Development Roadmap v3

> **Version:** 1.1.0 → 3.0.0
> **MC Version:** 1.21.1 (Fabric, Yarn mappings)
> **Java:** 21 / Gradle 8.14 / Fabric Loom 1.10
> **Philosophy:** Client-side only automation that behaves like a skilled human player

---

## CRITICAL BUG FIXES

### Build System
| Issue | Description | Done? |
|-------|-------------|-------|
| ESPRenderer duplicate methods | `renderReachDisplay`, `renderTargetHUD`, `renderMinimap` each defined 2-3 times | ✅ |
| ESPRenderer duplicate Vec2d record | `private record Vec2d(int x, int y) {}` defined twice | ✅ |
| VoidfallClientMod import failures | `import com.voidfallclient.VoidfallClientMod;` fails in Module.java, ESPModule.java, ESPRenderer.java | ✅ |
| GameRenderer.getProjectionMatrix() | Method doesn't exist in MC 1.21.1 Yarn — need alternative projection | ✅ |
| TextRenderer.draw() signature | Use `context.drawTextWithShadow()` not `mc.textRenderer.draw()` | ✅ |
| PlayerEntity.networkHandler | Need `player.networkHandler` accessor fix | |
| Camera.getProjectionMatrix() | Manual projection calculation via GameRenderer internals | ✅ |
| AntiCheatProfile duplicate fields | Fields declared twice | |
| AntiCheatProfile constructor mismatch | Builder pattern rewrite needs verification | |

### Runtime Bugs
| Issue | Description | Done? |
|-------|-------------|-------|
| ESP rendering never called | No render hook/mixin calls ESPRenderer.render() | ✅ |
| No world render event | Need Fabric WorldRenderEvents or WorldRenderer mixin | ✅ |
| GoalPlanner steps don't check completion | Timeout estimate instead of real completion | ✅ |
| TaskChainEngine trivial predicates | Most transitions `return true` | ✅ |
| PipelineSystem timer advancement | Stages advance on timer not completion | ✅ |
| EfficiencyAnalyzer reflection | Fragile private field reads | |
| ResourceTracker stub | `analyzeInventoryChanges()` never compares snapshots | ✅ |
| PatternLearner no influence | Records but nothing reads patterns | |
| WorldUnderstanding expensive scans | ~10K block reads per second synchronous | |
| StructureRecognition false positives | Heuristic triggers on any cobblestone | |
| ServerDetector command spam | Sends `/plugins` on join — visible to admins | ✅ |
| ChatIntegrator random messages | Auto-sends obvious bot messages | ✅ |
| AFKSimulator random movement | Unnatural yaw/pitch | |
| ModuleStateMachine never transitions | No module calls `transition()` | |
| ConditionalTriggerEngine spam | No cooldown between evaluations | |
| HotkeyManager polling leak | Polls GLFW every tick | |
| BlueprintBuilder no render | Ghost blocks never rendered | |
| ScheduleSystem wrong time | Uses ZonedDateTime not world time | |
| FallCalculator no armor | Ignores Feather Falling/armor | |
| PathFinder no cache | Recalculates A* every call | |
| WorldScanner invalidation | `invalidateChunk()` not called on place/break | |

---

## PHASE 3 — AI SYSTEMS OVERHAUL (Major Focus)

> Previous Phase 3 was ~200 lines of stubs with `return true`. This is the real implementation. Do not attempt in one sitting — 4 sub-sprints with manual in-game verification gates.

### Sprint 3A — Core AI Data Layer

#### 3.1A — RecipeDatabase (`ai/RecipeDatabase.java`)

**Current:** Does not exist. Hardcoded `Map.of("recipe", "diamond_pickaxe")` with no validation.

| # | Task | File | DoD |
|---|------|------|-----|
| 15a | Singleton `Map<String,Recipe> recipes` with `Recipe {id, outputId, outputCount, Map<ingredientId,count>, RecipeType, stationRequired}` | `RecipeDatabase.java` | `getInstance()` works |
| 15b | **Crafting Recipes — Tools/Weapons (32 recipes):** wooden/stone/iron/diamond/netherite pickaxe, axe, shovel, hoe, sword (5x5), bow, crossbow, shield, fishing_rod | `RecipeDatabase.java` | Counts match vanilla wiki |
| 15c | **Crafting Recipes — Armor (24 recipes):** leather/chain/iron/diamond/netherite helmet/chestplate/leggings/boots, plus turtle helmet | `RecipeDatabase.java` | All 4 sets validated |
| 15d | **Crafting Recipes — Utility/Blocks (45 recipes):** stick, planks (6 variants), crafting_table, furnace, chest, trapped_chest, barrel, torch, ladder, bucket, glass, iron_block, gold_block, diamond_block, emerald_block, netherite_block, beacon, enchanting_table, bookshelf, anvil, lodestone, etc. | `RecipeDatabase.java` | Spot-check beacon = 5 glass +3 obsidian +1 nether_star |
| 15e | **Crafting Recipes — Redstone (35 recipes):** hopper, observer, piston, sticky_piston, dispenser, dropper, comparator, repeater, daylight_detector, target_block, crafter, etc. | `RecipeDatabase.java` | Redstone dust counts correct |
| 15f | **Crafting Recipes — Decoration (40 recipes):** all 16 wool colors, concrete, terracotta variants, fences, walls, stairs, slabs, doors, trapdoors | `RecipeDatabase.java` | Tag-based: `#wool` resolves |
| 15g | **Smelting/Blasting/Smoking (28 recipes):** iron_ingot, gold_ingot, copper_ingot, glass, cooked meats (6), charcoal, netherite_scrap, cracked bricks | `RecipeDatabase.java` | Furnace vs blast furnace differentiated |
| 15h | **Smithing (12 recipes):** netherite upgrades (4 armor + 5 tools + sword), trim templates — requires `smithing_table` station | `RecipeDatabase.java` | `hasRecipe("netherite_pickaxe")` true |
| 15i | **Stonecutting (18 recipes):** stairs/slabs/walls via stonecutter — alternative cheaper paths | `RecipeDatabase.java` | Alternative path flagged |
| 15j | **Brewing awareness (8 recipes):** awkward potion base + 7 effect potions tracked for dependency graph (blaze_powder, nether_wart, etc.) | `RecipeDatabase.java` | `getRecipe("potion_of_healing")` exists |
| 15k | Tag resolution: `#planks` → any planks, `#logs` → any log, `#stone_tool_materials` etc. via `Registries.ITEM` tag lookup | `RecipeDatabase.java` | `getIngredients("stick")` resolves via tag |
| 15l | `tryPopulateFromRegistry()` — when `world != null`, merge `world.getRecipeManager().values()` including datapack/custom recipes, handle Registry safely | `RecipeDatabase.java` | Size grows beyond hardcoded on world load |
| 15m | `normalize(id)` — handles `minecraft:` prefix, case-insensitive, trims, converts `minecraft:oak_planks` == `oak_planks` | `RecipeDatabase.java` | Case test passes |
| 15n | Public API: `getRecipe(id)`, `getIngredients(id)`, `hasRecipe(id)`, `getAllRecipes()`, `getRecipesByType()`, `getRecipesForStation()`, `size()`, lazy `init()` idempotent | `RecipeDatabase.java` | All APIs correct |
| 15o | `resolveItem(String id) -> Item` via `Registries.ITEM.get(Identifier.of("minecraft", norm))` with fallback | `RecipeDatabase.java` | `resolveItem("diamond")==Items.DIAMOND` |
| 15p | Fuel registry: `Map<Item, Integer> fuelValues` — coal 80, charcoal 80, lava_bucket 1000, blaze_rod 12, etc. + `getFuelValue()` | `RecipeDatabase.java` | Fuel lookup works |
| 15q | **Manual gate:** `/voidfall resourcetree diamond_pickaxe` prints `3xdiamond +2xstick → 2xplanks → 1xlog` chain. Test 5 items: diamond_pickaxe, netherite_chestplate, beacon, enchanting_table, observer | In-game | Command output correct |

Total: 250+ recipes covering full vanilla 1.21.1.

#### 3.16A — ResourceDependencyGraph (`ai/ResourceDependencyGraph.java`)

| # | Task | Detail |
|---|------|--------|
| 16a | `ResourceNode {id, ingredients Map, recipeType, station, isRaw()}` | Empty ingredients = raw |
| 16b | `init()` building nodes from `RecipeDatabase.getAllRecipes()` + `ensureRaw()` for 80+ raw: all ores, logs (6 types), crops, mob drops, nether materials | Must call `db.init()` first |
| 16c | Tag expansion: when ingredient is `#planks`, expand to cheapest available planks variant based on inventory/biome | Picks oak if near oak forest, else any |
| 16d | `getPrerequisites(id) -> Map` delegation | |
| 16e | `getFlattenedRequirements(targetId, qty)` BFS with `Req(id,qty)` queue, `totals.merge`, shared dep handling, cycle guard via `visiting` set | Test: diamond_pickaxe x1 → `{diamond:3, stick:2, planks:2, oak_log:1}` |
| 16f | `getFlattenedRequirements` with fuel: if recipe needs smelting, adds fuel to totals (coal per 8 items) | `iron_ingot x8` → includes `coal:1` |
| 16g | Multi-path support: `getAlternativePaths(id) -> List<List<Ingredient>>` — e.g., iron via mining vs village trading vs loot, each with `estimatedCost {time, risk, resources}` | Groundwork for resolver choice |
| 16h | `getBuildOrder(targetId)` DFS leaves-first with `visited` + `stack` cycle guard, returns dependency order (planks before stick before pickaxe) | Order validated |
| 16i | `getBuildOrder` with station ordering: stations (crafting_table, furnace, smithing_table) appear before items needing them | Furnace before iron_ingot |
| 16j | `getEstimatedSteps(targetId)` — count of distinct craft/mine/smelting operations | For progress UI |
| 16k | `getNode(id)` with lazy init and normalize | |
| 16l | Cycle test: mock `a->b->a` doesn't stack overflow, logs warning | |
| 16m | Cost estimation: `estimateGatherTime(targetId)` using yield tables (blocks/min) per resource type | `diamond x24` → ~45 min estimate |
| 16n | **Manual gate:** Debug command printing flattened tree for `netherite_pickaxe x1` — verify includes `netherite_scrap:4 + gold_ingot:4 + diamond_pickaxe:1 + smithing_template:1` | |

#### 3.17A — PrerequisiteResolver (`ai/PrerequisiteResolver.java`)

| # | Task | Detail |
|---|------|--------|
| 17a | `ResolvedPlan {target, qty, List<GoalStep> steps, Map<missing>, int estimatedTime, List<String> warnings}` | |
| 17b | `resolve(targetId, qty)` — call `graph.getFlattenedRequirements` then subtract `InventoryManager.getItemCount(resolveItem(id))` for each entry to get missing only, including offhand/armor slots + ender chest if scanned | Live inventory check |
| 17c | `resolve(targetId)` overload qty=1 | |
| 17d | Build ordered steps from `graph.getBuildOrder(normTarget)`: for each itemId in order, if need==null && !isTarget skip, else create GoalStep with `mapRawToModule(itemId)` for raw or `CraftModule`/`SmeltModule`/`SmithModule` for crafted | Raw→TreeFarm/AreaMine, smelt→AutoSmelt |
| 17e | `mapRawToModule(itemId)` — log/planks/stick→TreeFarm, ores/stone/deepslate→AreaMine/BranchMine, nether items→NetherMine, crops→CropFarm, mob drops→MobGrinder | Biome-aware: desert→sand, ocean→ship scan |
| 17f | Station injection: before any craft step needing crafting_table, verify `WorldScanner.findBlocksCached(pos, 8, CRAFTING_TABLE)` else inject `CraftModule:crafting_table` step first. Same for furnace, smithing_table, brewing_stand | Scans world |
| 17g | Fuel injection: if plan contains any smelt step, sum fuel needed via `RecipeDatabase.getFuelValue`, check inventory fuel, inject `AreaMine:coal` if deficit | Fuel math |
| 17h | Tool durability simulation: estimate tool uses from leaf counts (`diamond_ore:24` → 24 pickaxe uses), check active tool `getDamage()` vs max, if will break mid-task inject `CraftModule:spare_pickaxe` with correct tier | Prevents mid-mine break |
| 17i | Byproduct tracking: when crafting `planks:4` from `log:1` but only need `planks:2`, record surplus `planks:2` as available for later steps (reduces stick cost) | Accurate counts |
| 17j | Shulker math: if total items > 2304 (64*36), inject shulker_box craft + packing steps | Inventory overflow handling |
| 17k | `getOwnedCount(itemId)` via InventoryManager + resolveItem + container scan (chests within 16 blocks via WorldScanner) | |
| 17l | Guard: if `missing.size()==1 && missing.containsKey(normalizedTarget)` skip injection | |
| 17m | Multi-path selection: query `WorldUnderstanding` biome + `PatternLearner` yield tables to pick best path (near village→trade vs mine), log choice via NotificationManager | Future: full weighted A* |
| 17n | Quantity scaling: `diamond_chestplate x3` → correctly 24 diamonds, test via `getFlattenedRequirements` | |
| 17o | **Manual gate:** Empty inventory `/voidfall resolver diamond_pickaxe` → 10+ step wood→stone→iron→diamond chain. With iron_pickaxe in inventory → only `diamond ore → craft`. With missing furnace → injects furnace craft before smelt. 3 screenshots. | |

**Sprint 3A Exit Criteria:** RecipeDatabase 250+ recipes, graph 80+ raw nodes, resolver handles station/fuel/durability/shulker, debug command correct for 8 items, no cycles, inventory subtraction works in-game.

---

### Sprint 3B — GoalPlanner Rewrite

#### Part 1 — Real Completion Detection

| # | Task | Detail |
|---|------|--------|
| 19a | Replace timeout-only `scheduleStepCompletion` with polling checker every 5s that calls `isStepComplete()` — timeout becomes fallback only (2x estimate) | |
| 19b | `isStepComplete()` for mine steps: `resolveItem(target)` + `InventoryManager.getItemCount >= need` | |
| 19c | For craft/smithing: `getItemCount(recipe)>=1` + check output slot | |
| 19d | For build/portal: module `isEnabled()` + structure verification via WorldScanner | |
| 19e | `BlocksMined` detection: hook BlockBreakCallback or `Statistics.blocksMined` delta since step start | Mixin or event |
| 19f | `EntityKilled` detection: EntityDeathEvent near player, match target type, count | |
| 19g | `LocationReached`: `player.getBlockPos().isWithinDistance(target, 3)` + dimension check | |
| 19h | `ExperienceGained`: `player.experienceLevel` delta | |
| 19i | `ItemSmelted`: furnace output count delta | |
| 19j | `CustomPredicate` lambda in GoalStep for complex like `PotionEffectActive`, `EnchantmentAcquired` | |
| 19k | `StructureBuilt` verification: scan build area, count matching blocks vs blueprint | |
| 19l | **Manual gate:** Start `diamond_gear` plan, verify it waits until 24 diamonds before advancing — record 10-min observation | |

#### Part 2 — Inventory Checking & Sub-Goals

| # | Task | Detail |
|---|------|--------|
| 18a | `ensurePrerequisites(plan, step)` before `module.enable()` via PrerequisiteResolver | |
| 18b | Inject missing steps before current step with `injectedMarkers` guard to prevent infinite injection | |
| 18c | Fuel planning: SmeltModule step checks coal/charcoal/lava count, injects AreaMine coal if missing | |
| 18d | Station check: scans for nearby station, injects craft station if none | |
| 18e | Tool durability planning: estimates uses, injects spare tool craft | |
| 18f | Enchantment check: if step needs silk_touch/fortune tool, verify via ToolManager, else inject enchanting chain | |
| 18g | Food check: if hunger <6 and food stock <10, inject food_stockpile prerequisite | Survival pressure |
| 18h | **Manual gate:** Craft `diamond_pickaxe` with empty inventory — should auto-inject full wood→stone→iron chain before it | |

#### Part 3 — Failure Classification & Recovery

| # | Task | Detail |
|---|------|--------|
| 20a | `FailureType` enum `OUT_OF_RESOURCES, PATH_BLOCKED, PLAYER_DIED, MODULE_CRASHED, TIMEOUT, WRONG_LOCATION, WRONG_DIMENSION, INVENTORY_FULL, TOOL_BROKEN, STATION_MISSING, UNKNOWN` | 11 types |
| 20b | `classifyFailure(step)` checks `player.isAlive`, inventory, `isModuleDone`, chunk loaded, path state, tool durability | |
| 20c | OUT_OF_RESOURCES → `ErrorRecovery.recordFailure` + inject PrerequisiteResolver corrective goals one step ahead | |
| 20d | PATH_BLOCKED → retry up to 3x with PathFinder recalc (try alternative Y, try break obstruction, try detour) before escalate | |
| 20e | PLAYER_DIED → save `player.getLastDeathPos` + dimension, path back, resume from `currentStep` (progress persistence) | |
| 20f | TOOL_BROKEN → pause plan, craft replacement via resolver, resume | |
| 20g | INVENTORY_FULL → inject storage deposit (chest/barrel/shulker) before continue | |
| 20h | WRONG_DIMENSION → inject portal build + travel steps | |
| 20i | Progress persistence: serialize `GoalPlan {currentStep, steps, injectedMarkers}` to JSON on disk, restore on `execute()` | |
| 20j | User notification: `NotificationManager.info()` for blocking failures | |
| 20k | **Manual gate:** Block path with obsidian mid-mine → 3 retries then PATH_BLOCKED. Kill player → verify return to death pos. Fill inventory → verify deposit injection. | |

#### Part 4 — Expanded Templates (40+ Goals)

| Category | Templates |
|----------|-----------|
| **Early Game (8)** | `wood_collection` (3 steps), `stone_age` (4), `iron_gear` (8), `food_stockpile` (4), `shelter` (5), `torch_supply` (3), `basic_enchant` (6), `iron_farm_prep` (6) |
| **Mid Game (10)** | `diamond_gear` (10), `enchant_setup` (6), `potion_brewing` (5), `nether_ready` (7), `go_nether` (4), `fortress_hunt` (6), `blaze_farm` (5), `netherite_scrap` (8), `netherite_gear` (9), `elytra_prep` (5) |
| **Late Game (10)** | `beacon_construction` (6), `beacon_pyramid` (8), `elytra_acquisition` (5), `end_raid` (7), `shulker_farm` (6), `xp_farm_setup` (5), `villager_trading_hall` (6), `iron_farm_full` (8), `gold_farm_nether` (7), `guardian_farm` (8) |
| **Mega Builds (8)** | `auto_smelter_array` (12), `nether_highway` (8), `storage_system` (6), `raid_farm` (8), `conduit_frame` (7), `ender_chest_network` (6), `auto_crafter_hall` (9), `mega_beacon_network` (10) |
| **Specialized (6)** | `redstone_trap` (7), `slime_farm` (6), `witch_farm` (7), `witherskeleton_farm` (8), `trial_chamber_farm` (7), `ancient_city_loot` (6) |

| # | Task | Detail |
|---|------|--------|
| 22a | Implement all 42 templates with correct `GoalStep {moduleName, settings Map, count, target, recipe, predicate}` per vanilla requirements | |
| 22b | Quantity calculation tests: `full diamond gear` must compute 24 diamonds via `getFlattenedRequirements` correctly | |
| 22c | Template validation: every template's moduleName must exist in ModuleManager, `settings` keys must match ModuleSetting | |
| 22d | **Manual gate:** Run each of 42 templates from command, verify no `Module not found` warnings, first step starts correctly | |

#### Part 5 — Goal Chaining

| # | Task | Detail |
|---|------|--------|
| 23a | `pendingQueue` + `queueSequential(List<String>)` + `checkChained()` on completion | |
| 23b | `queueConditional(first, condition, second)` with `pendingCondition` | |
| 23c | `queueParallel(List<String>)` starting multiple GoalPlans simultaneously | |
| 23d | Conflict detection: if two active plans both need furnace (scan activePlans steps for same moduleName), serialize instead of parallel | |
| 23e | Resource conflict detection: if both need diamonds but only 12 available for 24 needed, serialize or inject more mining | |
| 23f | Chained progress UI: `getChainedProgress()` returns completed/total across queue for HUD | |
| 23g | Cancel chaining: `clearQueue()` + `stopAll()` cancels pendingQueue and activePlans | |
| 23h | Priority chaining: high priority chain preempts low priority, low resumes after | |
| 23i | **Manual gate:** Queue `iron_gear → go_nether → potion_brewing` sequential → verify order. Queue two conflicting craft goals parallel → verify serialization. | |

**Sprint 3B Exit:** All 42 templates start without warnings, prerequisites inject correct chains, isStepComplete waits for items, failure classification logs correctly, chaining queue executes 3 sequential goals end-to-end.

---

### Sprint 3C — AI Decision Engine, Pattern Learner, Adaptive Timing

#### 3.1 — AI Decision Engine (`ai/AIDecisionEngine.java`)

**Context Awareness Expansion — 18 signals**

| # | Signal | How |
|---|--------|-----|
| C1 | Block interaction tracking | `BlockBreakCallback` + `BlockPlace` event, Deque last 20 breaks, infer MINING if stone-family, BUILDING if planks |
| C2 | Damage event monitoring | `LivingEntityDamageCallback` tracking last 5 DamageSource types → COMBAT vs ENVIRONMENTAL |
| C3 | Inventory delta analysis | `ResourceTracker.getTopCollected(3)` — rapid ore pickup >5/min → MINING, rapid food consumption → SURVIVAL_PRESSURE |
| C4 | Time-of-day awareness | `NIGHT + surface Y>60 → danger` vs `DAY + underground → safe mining window` |
| C5 | Biome threat profiles | Expand BiomeProfile 8→30 biomes, threatMultiplier: desert→husk, swamp→witch/slime, deep_dark→warden alert |
| C6 | Health/hunger trend | `Deque<Float> healthHistory 20 samples`, slope → EMERGENCY earlier than flat `health<0.3` |
| C7 | Nearby player detection | `world.getPlayers()` within 32 blocks → CAUTIOUS, count in GameContext |
| C8 | Tool durability monitoring | `player.getMainHandStack().getDamage()` vs max → TOOL_CRITICAL |
| C9 | XP level tracking | `experienceLevel` + `xpGainRate` per minute |
| C10 | Weather detection | `world.isRaining()`, `isThundering()` → fishing bonus, skeleton trap risk |
| C11 | Dimension awareness | Overworld/Nether/End changes all phases, portal proximity |
| C12 | Light level at player | `world.getLightLevel(pos)` → mob spawn risk assessment |
| C13 | Inventory fullness trend | `filledSlots/totalSlots` + rate of filling → predicts when to deposit |
| C14 | Recent mob kills | Kill rate per minute → combat efficiency vs mining efficiency |
| C15 | Movement pattern | Distance traveled/min, sprint vs walk ratio → fatigue inference |
| C16 | Container proximity | Nearby chests/barrels/furnaces via WorldScanner within 16 blocks |
| C17 | Redstone activity | Pistons/dispensers firing nearby → player base detection |
| C18 | Sound events | `SoundEvents` near player (explosion, guardian beam) → threat context |

*Each requires new GameContext fields + determinePhase branch.*

**Utility-Based Decision Making — 10 improvements**

| # | Improvement | Detail |
|---|-------------|--------|
| U1 | Action scoring | Formula `(reward*p)/(risk+time)`, priorityQueue ordered by score not FIFO |
| U2 | Risk assessment | `danger = nearbyHostiles*0.3 + (1-health)*0.5 + isLava?1:0 + isUnderground&&night?0.3:0` |
| U3 | Multi-objective optimization | Weight config miningEfficiency vs safety vs inventory (3 sliders in VoidConfig) |
| U4 | Decision history logging | `Map<String,List<DecisionRecord {score,outcome,timestamp}>>` with moving average weight tuning |
| U5 | Situational overrides | `isEmergency()` bypasses queue — executes immediately |
| U6 | Cooperative module awareness | If AutoEat wants to eat but PlayerController is mid-swing, delay until swing completes via `isBusy()` |
| U7 | Fatigue modeling | `fatigueFactor = min(1.0, sessionMinutes/120)` increases error, `getOptimalDelay *= (1+fatigue*0.5)` |
| U8 | Learning from failure | ErrorRecovery failure → decrease future utility score by 0.2 |
| U9 | Resource scarcity weighting | When diamonds <5 but need 24, boost mining utility 3x |
| U10 | Threat-aware pathing | High danger → weight PathFinder cost with danger map from WorldUnderstanding |

**Adaptive Timing Integration**

| # | Improvement | Detail |
|---|-------------|--------|
| A1 | Per-action-type timing | Breaking 80ms, attacking 120ms, containers 200ms, walking 50ms via `actionType -> baseDelay` map |
| A2 | Server TPS compensation | Reads `PatternLearner.getPredictedTPS`, scales 1.5x/2x/3x |
| A3 | Latency-aware timing | `player.networkHandler.getLatency()/2` added to delays |
| A4 | Burst avoidance | After 15 rapid actions, insert 0.5-2s micro-pause |
| A5 | Success-rate feedback | 0.5 success → 2x slower, 0.9 → 0.8x faster |
| A6 | Jitter variance | `delay += Gaussian(0, delay*0.15)` human-like irregularity |
| A7 | Anti-pattern break | Detect periodic timing (FFT) and inject randomization if detected |

**Sprint 3C Exit:** GameContext has 18 fields populated each tick, determinePhase uses 5+ signals, isEmergency bypasses queue (lava test), adaptive timing scales with TPS, 1h watching bot in different biomes tuning thresholds.

#### 3.5 — Pattern Learner (`ai/PatternLearner.java`)

| # | Task | Detail |
|---|------|--------|
| P1 | Mining route optimization | `MiningPattern.recordAction` stores actionCount/successCount/yieldMap with BlockPos->oreCount from WorldUnderstanding |
| P2 | Ore vein memory | `oreVeinMemory` + `recordOreVein`/`getKnownOreVeins` with 30-day aging, wired to `WorldUnderstanding.scanCavesAndOres()` and `WorldScanner.findBlocksCached` bias toward known chunks |
| P3 | Farm cycle learning | CropFarmModule queries `predictFarmingCycle("wheat")` for avgCycleTime, harvest at predicted ± variance | 
| P4 | Mob spawn patterns | Track `spawnLocations Map<BlockPos,Long>`, learn light levels/block types producing spawns, feed to SpawnerFarm |
| P5 | Server TPS adaptation | Global ServerPerformance facade for all modules |
| P6 | Player behavior mimicry | Record nearbyPlayers movement speed/jump frequency via EntityTracker, use for AntiDetectionSystem realism |
| P7 | Cross-session persistence | Serialize to `config/voidfall/learned_*.json` (4 files), load on construction, save every 5 min + shutdown |
| P8 | A/B testing framework | Alternate branch strategies (straight vs staggered), track yield/hour, prefer higher after 20 samples |
| P9 | Yield prediction | `predictYield(biome, yLevel)` → `~15 diamonds/hour` string for HUD |
| P10 | Per-server profiles | Separate learned data per `serverIP/worldName` — nether vs overworld yields don't pollute each other |
| P11 | Time-series analysis | `Map<Long, Integer> hourlyYield` — detect best time-of-day for specific farms (if server has time-based mechanics) |
| P12 | Anomaly detection | If yield drops 50% vs historical at same Y/biome, notify "Vein depleted? Move 32 blocks" |
| P13 | Path heatmap | Track `Map<BlockPos, Integer> visitCount` per chunk, prefer less-visited chunks to avoid strip-mine overlap |
| P14 | Enchantment learning | Track which enchant combos succeed per goal, bias future enchanting toward high-success combos |

*Exit: Mining routes persist across restarts (JSON exists), TPS halves tick rate at TPS<12, 45 min mining in same area → second session prefers productive Y-level.*

---

### Sprint 3D — World Understanding & State Machines

#### 3.6 — World Understanding (`ai/WorldUnderstanding.java`)

| # | Task | Detail | DoD |
|---|------|--------|-----|
| W1 | Async scanning | ForkJoinPool worker thread with result caching, only rescan dirty chunks (`WorldChunk.isDirty`). Main thread reads cached. | FPS no longer drops, <5ms main thread |
| W2 | Structure heuristics | Villages need ≥3 structures within 64 blocks each with door+bed+workstation; temples need sandstone+chest+TNT; min size 8 blocks, multi-block signatures | No false positives on random cobble |
| W3 | Biome ore tables | Real MC generation per biome/Y-level: badlands Y=32 copper 3x, deepslate Y=-59 diamonds 3x; desert→temples/gold, ocean→shipwrecks | Mining at wrong Y notifies 3x rate hint |
| W4 | Cave flood-fill | BFS flood-fill to map connected cave systems; rate caves by `size * accessibility` (distance+openings) for CaveFinder prioritization | CaveFinder prefers large connected |
| W5 | Ore vein grouping | Group adjacent ore blocks via BFS; estimate vein size from visible 3 → 5-8 total; prioritize larger | OreAlert shows "Vein est. 7" |
| W6 | Terrain scoring comprehensive | `distanceToWater*0.2 + trees*0.2 + caveProximity*0.15 + mobRate*0.15 + elevation*0.1 + villageDist*0.2` | isGoodForBuilding correct |
| W7 | Spawner rating | `spawnerType * darkness * killSpace * playerDistance` — only recommend worth farming | Sorted by rating |
| W8 | Entity relationships | Track `villager -> workstation`, `animal -> food source`, `hostile -> aggro` for VillagerBreeder/AnimalFarm | Bindings visible |
| W9 | Chunk history aging | `Map<ChunkPos, Long> lastScanned` — rescan if >5 min old or player placed/broke block there, else use cache | No stale data |
| W10 | Light level propagation | Calculate actual light after block changes, not just `world.getLightLevel` (which lags 1 tick), predict mob spawns | Accurate spawn prediction |
| W11 | Fluid mapping | Track water/lava flow, source blocks vs flowing, for FarmPlanner irrigation and Nether lava lake avoidance | |
| W12 | Heightmap caching | Cache `world.getTopY` per x,z, invalidate on block change — used for scaffolding and building elevation | |

*Manual gate: Fly over 3 biomes, verify structure detection, check cave map via debug overlay.*

#### 3.7 — ModuleStateMachine (`ai/ModuleStateMachine.java`)

| # | Task | Detail |
|---|------|--------|
| S1 | Auto-detect machine type | `Module` constructor calls `getStateMachineForModule(name)` and stores reference |
| S2 | Populate context map each tick | Build `{hasTarget, atTarget, inventoryFull, lowHealth, inRange, pathBlocked, toolBroken, dimension}` from live state |
| S3 | Fire transitions automatically | After `onTick()`, evaluate `transition(event)` with matching event | 
| S4 | Log state changes | Every transition `[MobGrinder] SCANNING → MOVING_TO_TARGET (targetFound)` |
| S5 | Recovery paths | When ERROR, auto-trigger `ErrorRecovery.attemptRecovery()`, transition to RECOVERING on success |
| S6 | Per-category context builders | Mining `{hasTargets, atTarget, inventoryFull, toolBroken, pathBlocked}`, Combat `{hasTarget, inRange, lowHealth, targetDead, safeDistance}`, Farming `{cropsReady, harvestDone, replantDone}` |
| S7 | Sub-state support | `MOVING_TO_TARGET` has sub-states `PATHFINDING, FOLLOWING_PATH, STUCK_RECOVERY` |
| S8 | Parallel state machines | Modules running two machines (e.g., AutoEat + MobGrinder) don't interfere — each has isolated context |
| S9 | **Manual gate** | Enable MobGrinder, watch console for transitions as it finds→moves→kills→loots; verify no stuck in SCANNING |

**Sprint 3D Exit:** World scan FPS <5ms, structure false positives eliminated, cave map accurate, state machine logs visible transitions.

---

### Phase 3 Overall Exit Criteria

1. Prerequisite Chain Test: Empty inventory, `/voidfall resolver diamond_pickaxe` → 10+ step chain correct. Then `diamond_gear` plan end-to-end survival without timer skips. Video recorded.
2. Chaining Test: Queue `iron_gear → go_nether → potion_brewing` sequential, verify order. Then parallel conflicting goals → verify serialization.
3. Context Awareness Test: Take damage → EMERGENCY override fires. Change biome/time → phase changes.
4. Persistence Test: Mine 20 diamonds at Y=-59, restart, verify `learned_mining_routes.json` exists and second session prefers Y=-59.
5. TPS Adaptation Test: Throttle server to TPS 10, verify delays scale 2-3x.
6. Failure Injection: Block path with obsidian mid-mine → 3 retries then PATH_BLOCKED and corrective sub-goal.

**If any of 6 fails, Phase 3 not done.**

---

## MODULES THAT ARE STUBS OR INCOMPLETE

### Visual Systems — Sprint 4

| Feature | Status | What's Missing |
|---------|--------|----------------|
| 3D Box rendering | ✅ Done | VertexConsumer impl done |
| Tracer lines | ✅ Done | VertexConsumer line done |
| Chams (through-wall) | Stub | Mixin into EntityRenderDispatcher to override render layers, or post-processing shader |
| X-Ray block highlighting | Stub | Scan for target ores via cached chunk data, render filled boxes around them depth-test disabled, age out after 30s |
| Block Overlay | Partial | Needs async ore scan, highlight only target ores |
| Reach Display circle | Stub | Render line segments on ground plane via VertexConsumer |
| Target HUD panel | Stub | DrawContext text panel below crosshair: name, HP bar, distance, ping via InGameHudMixin |
| Minimap | Stub | Top-down terrain snapshot using block colors, overlay entity dots, player arrow; cache terrain texture every 2s |
| FPS/TPS Display | Partial | Wire via renderCoordinatesDisplay, TPS from PatternLearner |
| Health bars | Stub | Background rect + foreground rect proportional to health via DrawContext.fill |
| Name tags | Stub | Semi-transparent background + text centered above entity via VertexConsumer |
| Chest ESP | Not started | Highlight chests/barrels/shulkers through walls, color by contents value (scanned via container preview), range filter |
| Item ESP | Not started | Highlight dropped items, filter by value (diamond/netherite glow), despawn timer text |
| Waypoints | Not started | 3D beacon beam + distance text for death pos, base, ores; persistent across dimensions with nether coord conversion |
| Block Break Progress | Not started | Show other players' break progress on blocks (via BlockBreakingInfo packets) |
| Voidfall Trail | Not started | Particle trail behind player with accent color, configurable length |

Each requires WorldRenderEvents or InGameHudMixin wiring + in-game verification.

### Combat Modules — Sprint 5A

| Module | Status | Implementation Spec |
|--------|--------|---------------------|
| Scaffold PvP | Not implemented | State machine: IDLE→BRIDGING→FIGHTING→TRAPPING. Block selection obsidian>cobble>dirt. Place on `player.getBlockPos().down()` when air. Trap: 4 around feet +1 above head |
| Combo System | Not implemented | Only swing at `getAttackCooldownProgress>=1.0`. After hit, if target has knockback velocity, sprint-jump to close gap. Crit requires `!isOnGround`. Chain: normal→jump→crit→sprint→knockback. Reset on target change |
| Bow Aimbot | Not implemented | Gravity -0.05/tick², drag 0.99/tick, speed 3.0. Predict `current + velocity * flight_time`. Pitch from ballistic: `atan2(v² ± sqrt(v⁴ - g(g·d² + 2y·v²)), g·d)` |
| Aim Assist | Not implemented | Nearest LivingEntity within 30° FOV cone. Delta × `(assist%/100)*0.3` per tick, smoothstep easing, stop within 2° |
| PvP Aura | Partial | Iterate ALL entities within kill range, min 10 ticks between swings, respect vanilla cooldown |
| Surround | Not implemented | Trigger: EndCrystal within 6 blocks or explosion damage. Place feet N/S/E/W then head-level within 3 ticks. Hold until no crystals within 8 blocks for 5s |
| Auto-Trap | Not implemented | Target within 4 blocks, obsidian in hotbar, line of sight. Sequence feet N/E/S/W → head top. Recalc if target moves |
| Hit Select | Not implemented | `abs(wrapDegrees(target_yaw - angle_to_us)) > 90°` = looking away. Also attack if eating/drinking |
| Velocity | Not implemented | On knockback after damage: send position packet offsetting knockback by configured % (e.g. 80% reduction). Stay within anti-cheat tolerance |
| Reach | Not implemented | Extend 3.0→3.5 via interaction packets within server tolerance. Slider 3.0-3.5 in 0.05 increments |
| Auto-Crystal | Not implemented | Place obsidian → crystal → explode chain; calculate damage to self vs target, only if targetDamage > selfDamage*1.5, respect blast resistance |
| Shield Breaker | Not implemented | Detect target blocking with shield, switch to axe, sprint-hit to disable shield 5s, then sword crit |
| Auto-Totem | Not implemented | Monitor offhand totem count, auto-refill from inventory when totem pops, predict lethal damage via FallCalculator+combat threat |
| Bow Spam | Not implemented | Rapid low-charge bow shots (charge 3 ticks) for suppression, configurable CPS |
| Pearl Phase | Not implemented | Throw pearl at wall clip point to phase through 1-block wall for escapes |
| Sword Swap | Not implemented | Hotbar scan for highest DPS sword vs target armor (via ToolManager scoring), auto-switch mid-combat |

Each requires 1-2h PvP testing on test server with dummies.

### Mining Modules — Sprint 5B

| Module | Status | Implementation Spec |
|--------|--------|---------------------|
| Netherite Hunter | Not implemented | At Y=15 Nether: place bed→right-click→explosion exposes ancient_debris ~7 radius. Loop place→trigger→scan via WorldScanner(8, ANCIENT_DEBRIS)→mine→move 12. Require fire resistance, 3-block distance before trigger |
| Deepslate Mining | Not implemented | Data table `{diamond: {best_y: -59}, redstone: {best_y: -59}, lapis: {best_y: 0}, copper: {best_y: 48}}`. Recommend optimal Y, notify if wrong Y |
| Ore Alert | Not implemented | WorldScanner every 20 ticks, targets diamond/ancient_debris/emerald/gold configurable. On discovery: sound + toast + coords. No re-alert same vein within 60s. Range 16 |
| Mining Route Planner | Not implemented | For diamonds Y=-59: main tunnel, branches every 3 blocks, length 24 each side. Return as `List<BlockPos>` for PathFinder. Safety stops every 8 branches |
| Auto-Trade | Not implemented | Interact villager, parse trade offers, score `output_value/input_cost`, priority emerald→diamond > emerald→iron > crop→emerald. Click trade, fill via QUICK_MOVE, 40 ticks between batches |
| Tunnel Bore | Not implemented | 3x3 tunnel boring machine: break 3x3 ahead while moving forward, place torches every 8, rails every 16 if configured |
| Strip Miner | Not implemented | Optimal strip pattern: 2-high, 1-wide, branches offset 2 blocks for max exposure. Auto-return to deposit when inventory 90% |
| Vein Miner Expansion | Partial | Current VeinMiner breaks ore veins. Expand: configurability per ore type, max blocks per tick limit (3), don't break if would cause lava fall |
| Auto-Sieve / Hammer | Not implemented | For modpack compat: auto-process sieve/hammer recipes if Create/Ex Nihilo detected |
| Bedrock Breaker | Not implemented | Piston+BE piston head glitch for bedrock breaking at Y=-64 for void access (configurable enable) |

### Farming Modules — Sprint 5C

| Module | Status | Notes |
|--------|--------|-------|
| Crop Analyzer | Not implemented | Scan farm area, count mature vs immature, yield/hour, suggest layout improvements |
| Potion Dispenser | Not implemented | Monitor status effects, auto-drink when expires or combat starts / low health |
| Raid Farm | Not implemented | Trigger raid via bad omen, manage waves, collect drops, handle vex/ravager threat |
| Guardian Farm | Not implemented | Navigate to guardian farm, activate spawner, collect drops, handle mining fatigue |
| Gold Farm | Not implemented | Portal-based: aggro piglins through portal, kill on other side, handle zombification |
| Enderman XP Farm | Not implemented | End platform: stare to aggro, kill as they approach, handle endermite bait if configured |
| Kelp/Bamboo/Flower/Mushroom/Berry Farms | Not implemented | Each crop-specific with growth detection and harvest logic (6 modules) |
| Auto-Breeder | Not implemented | Feed animals when cooldown ready, handle baby growth, separate to prevent overcrowding (max 24 per chunk) |
| Auto-Fisher | Not implemented | Cast at water with sky access, detect bobber dip via EntityTracker, reel with timing variance, handle lure/luck |
| Honey Farm | Not implemented | Harvest honeycomb/bottles when hive level 5, place campfire under hive to pacify, handle bee pollination |
| Nether Wart Farm | Not implemented | Soul sand layout, harvest at age 3 only (not 0-2), replant immediately |
| Cocoa Farm | Not implemented | Jungle log side-placement logic, harvest at age 2, handle vine growth direction |
| Auto-Composter | Not implemented | Feed excess seeds/crops into composter, collect bonemeal, route to crop farms |
| Tree Farm Expansion | Partial | Current TreeFarm exists. Expand: all 6 log types, sapling replant with bonemeal acceleration, leaf decay handling |

### Building Modules — Sprint 5D

| Module | Status | Notes |
|--------|--------|-------|
| Schematic Import (.schematic) | Stub | Sponge format parser: palette, decompress block data, convert to BlockData array |
| Schematic Import (.litematic) | Stub | Litematica NBT: region decomposition, palette resolution |
| Schematic Import (.schem via WorldEdit) | Not started | WorldEdit 1.13+ schematic NBT, offset handling |
| Copy-Paste System | Partial | Capture blocks in selection, store as blueprint, paste at offset with rotation/mirror support |
| Terraforming | Not implemented | Level terrain: fill below target Y, remove above within selection |
| Cannon Builder | Not implemented | Pre-built TNT cannon: water dispensers, TNT loading, redstone trigger |
| Auto-Roof | Not implemented | Generate flat/gabled/hipped/domed roof over wall structure |
| Wall Builder | Not implemented | Generate walls with material palette, door/window gaps via blueprint |
| Floor Planner | Not implemented | Generate floor patterns: checker, herringbone, random — with material costs via RecipeDatabase |
| Blueprint Rotation | Not implemented | Rotate blueprint 90/180/270, handle directional blocks (stairs, pistons, observers) correctly |
| Material Estimator | Not implemented | Show `need: 124 oak_planks, 32 glass` for blueprint before building |
| Scaffold Assist | Not implemented | Place temporary scaffold for tall builds, auto-remove after |

### Travel & Storage — Sprint 5E

| Module | Status | Notes |
|--------|--------|-------|
| Nether Hub Navigation | Not implemented | Overworld÷8 = nether conversion, navigate to nearest portal, travel nether highway |
| Pearl Clip | Not implemented | Throw pearl through gap, teleport through solid blocks for shortcuts |
| Speed Walk | Not implemented | Optimal sprint-jump timing (~5.6 m/s vs 4.3 walking) |
| Sprint Jump Chain | Not implemented | Chain sprint-jumps with 0.6 block jump distance, handle head bumps via ceiling check |
| Item Filter System | Not implemented | Per-container whitelist/blacklist |
| Bulk Transport | Not implemented | Move all items of type X from container A to B, handle shulker boxing |
| Storage Monitor | Not implemented | Dashboard showing contents of all known containers within range, searchable/filterable |
| Auto-Deposit | Not implemented | When inventory >80% full, path to nearest chest with matching filter and deposit |
| Shulker Unpacker | Not implemented | Place shulker, open, move contents to nearby chests, break and re-collect shulker |
| Elytra Navigator | Not implemented | Firework-boosted elytra flight: pitch -30 for distance, pitch +30 for altitude, handle kinetic energy crash avoid |
| Nether Roof Travel | Not implemented | Break bedrock ceiling via piston method, travel on nether roof 8x speed, avoid void holes via WorldScanner |

---

## UI IMPROVEMENTS NEEDED — Sprint 6A

| Feature | Current State | What Needs To Happen |
|---------|--------------|---------------------|
| Settings search | Not implemented | Search bar filtering settings by label/description + highlight matching substring |
| Settings tooltips | Stored but not rendered | Show description on hover with 300ms delay, max 300px |
| Range sliders | +/- buttons only | Draggable slider widget with min/max label and value bubble |
| Right-click context menu | Not implemented | Right-click module → submenu: Disable All Others, Reset Settings, Copy Config, Export |
| Keyboard navigation | Not implemented | Arrow keys + Enter navigate list, Tab cycles focus |
| Scroll acceleration | Constant | Faster when user scrolls rapidly (track velocity, lerp) |
| Screen transitions | Instant | Smooth slide/fade 200ms ease-out, respect prefers-reduced-motion |
| Extended descriptions | One-liner only | Expandable tooltip with usage tips, "Learn more" |
| Module categories collapsible | Not implemented | Collapse/expand category groups, persist state to config |
| Config profiles | Not implemented | Save/load full config as named profile, share via base64 code |
| Theme switcher | Not implemented | Toggle voidfall theme on/off, custom accent color picker |
| HUD editor | Partial | Drag to reposition HUD elements, snap to grid, live preview |
| Keybind manager | Partial | Central keybind screen showing all module binds, conflict detection, reset |
| Search history | Not implemented | Recent searches dropdown, clear history |

---

## ANTI-CHEAT & DETECTION IMPROVEMENTS — Sprint 6B

| Area | Current State | What Needs To Happen |
|------|--------------|---------------------|
| ServerDetector command sending | ✅ Fixed | Passive only |
| ChatIntegrator random messages | ✅ Fixed | Default disabled |
| AFKSimulator movement patterns | Random yaw/pitch fixed intervals | Realistic: occasionally jump, look at nearby entities (EntityTracker), small strafe 0.1, Gaussian timing |
| Movement randomization | Random offset to vector | Variable sprint 3-7s bursts, 2% direction change per 100 blocks, human acceleration curves via lerp |
| Session breaks | Pauses all modules | Also stop moving, close GUIs, optionally send brb, resume staggered 500ms apart |
| Packet rate limiting | Not implemented | Queue outgoing packets, max 20/tick, spread bulk ops, log throttled warnings |
| TPS monitoring integration | Wired but needs test | Integration test: 5 modules, throttle to TPS 12, verify getOptimalDelay doubles |
| Entity limit awareness | Not implemented | Count entities in loaded chunks, reduce spawn module activity when >100 |
| AntiDetection profiles | Partial | Per-server profile: stricter on hypixel-like vs lenient on vanilla — detect via ServerDetector |
| Action spacing variance | Not implemented | Ensure no two actions have identical delta — enforce Gaussian jitter |
| Inventory click mimicy | Not implemented | Human-like inventory clicks: variable delay 80-250ms, occasional mis-click correction |
| Look smoothing | Not implemented | All rotations via smoothstep with overshoot correction, never instant snap |

---

## ANALYTICS & REPORTING — Sprint 7A

All unimplemented:

| Feature | Description |
|---------|-------------|
| Session Dashboard | Real-time overlay: blocks/min, mobs killed, items collected, XP gained, distance, uptime — updates every tick via HudOverlay |
| Efficiency Report | Per-module items/hour over time via EfficiencyAnalyzer, comparison graphs via in-game chart renderer |
| Resource Graphs | Line charts of resource accumulation (iron/day, diamonds/session) with ResourceTracker lifetime data |
| Session History | Save stats to `config/voidfall/sessions/session-*.json`, load previous, compare performance |
| Export Stats | CSV: timestamp, module_name, action_type, count. JSON via `/voidfall export` |
| Milestone System | Achievement notifications: "First Diamond!", "1000 Blocks Mined!", configurable thresholds via VoidConfig |
| Leaderboard | Personal records: fastest diamond gear, blocks/hour, longest AFK, total playtime → `config/voidfall/leaderboard.json` |
| Heatmap Visualization | Chunk visit frequency heatmap rendered on minimap overlay, shows mined vs unexplored |
| Profit Calculator | Items collected × current server economy price (if detectable) → coins/hour |
| Downtime Analysis | Track time spent idle vs active, suggest optimizations for low-efficiency periods |
| Comparison Mode | Compare current session vs average of last 10 sessions |

---

## MACRO SYSTEM v2 — Sprint 7B

Current MacroSystem is basic recording/playback only.

| Feature | Description |
|---------|-------------|
| Visual Recorder | Overlay showing recorded actions in timeline, start/stop via keybind (R), red dot indicator |
| Macro Editor | GUI to edit: delete, reorder via drag, adjust timing (slider 0.1x-2x), insert pauses, preview |
| Conditional Macros | `if health < 50% then eat else continue` — parser for `if <condition> then <action>` |
| Loop Macros | Repeat N times, repeat until condition, repeat while true — add LoopNode to macro tree |
| Variable Macros | Store `$my_x = player.x`, use `if $health < 10` — Map<String,Object> |
| Macro Library | Save/load `config/voidfall/macros/*.json`, import/export as base64 via MacroSerializer |
| Scheduled Macros | Run at specific time, every N minutes, on server join — integrate with ScheduleSystem |
| Macro Sharing | Export as shareable code + preview image of actions |
| Macro Debugging | Step-through execution with breakpoint, inspect variables per step |
| Nested Macros | Call macro from within macro, with argument passing |

---

## INTEGRATION — Sprint 7C

All unimplemented:

| Feature | Description |
|---------|-------------|
| Discord RPC | Show module status in Discord: "Mining diamonds — 24 found" via DiscordIPC, update every 15s |
| Screenshot System | Auto-screenshot on milestone (`ScreenshotRecorder.saveScreenshot`), save to `screenshots/voidfall/` with metadata JSON |
| Structured Logging | Log to rotating files: `[2026-08-23 14:32:01] [MobGrinder] Killed Zombie at (100,64,200)` via VoidLogger 5MB rotation |
| Crash Recovery | Save module states to `config/voidfall/crash-recovery.json` every 30s via ShutdownHook, restore on next launch |
| JEI Compatibility | Detect JEI via `FabricLoader.isModLoaded("jei")`, query IJeiHelpers for CraftModule ingredients |
| Data Pack Recipes | Already in RecipeDatabase.tryPopulateFromRegistry — expand to watch DataPack reload events |
| Modpack Detection | Detect installed mods (Create, AE2, Botania) via `FabricLoader.getModContainer`, adjust/disable conflicting features |
| Replay Mod Compat | Detect ReplayMod, add Voidfall timeline markers for module start/stop events |
| WorldEdit Compat | Use WorldEdit selection as BlueprintSystem source if WorldEdit present |

---

## TESTING & QUALITY — Sprint 8

| Item | Priority | Description |
|------|----------|-------------|
| Unit tests for core systems | HIGH | Zero tests exist. Test PathFinder cost, InventoryManager slots, ToolManager scoring, FallCalculator math, AntiCheatProfile builder, TargetPriority selection |
| Integration tests | MEDIUM | Test module enable/disable cycles, task chain execution (start→full→transition), trigger firing, pipeline stage advancement (mock InventoryManager) |
| Thread safety audit | MEDIUM | ScheduledExecutorService vs main thread races on `activePlans`, `pendingQueue`, `oreVeinMemory`. Add synchronized/ConcurrentHashMap, document threading model |
| Memory leak detection | MEDIUM | WorldUnderstanding caches grow unbounded (knownCaves etc.). Add LRU eviction (1000 caves, 500 veins per type, 100 terrain entries). PatternLearner history capped at 10K but never pruned |
| Performance profiling | MEDIUM | Profile WorldScanner.findBlocksCached block read throughput via System.nanoTime, move heavy scans to async worker |
| Null safety audit | MEDIUM | Many render methods dereference mc.player without null checks — add `if (mc.player==null) return` guards |
| Config migration testing | MEDIUM | Old configs may crash on new versions. Test v1.0→v3.0 migration, graceful fallback |
| Access widener audit | LOW | Review voidclient.accesswidener for unnecessary entries |
| Fuzz testing | MEDIUM | Random item IDs, malformed blueprints, null worlds — verify no crashes |
| Load testing | MEDIUM | Run 15 modules simultaneous for 2h, monitor memory/GC, ensure no leak |

---

## PRIORITY ORDER

> **Total realistic effort: 120-150 hours of focused work including manual testing gates. Phase 3 alone is 45-60 hours. This is a 6-8 week project at 2h/day.**

### Sprint 1 — Fix The Build & Core Rendering — ✅ DONE
1. Fix ESPRenderer compilation
2. Fix VoidfallClientMod imports
3. Set up world render hook
4. Implement 3D box rendering
5. Implement tracer rendering
6. Get ESP visually rendering

### Sprint 2 — Make Existing Systems Actually Work — ✅ DONE
7. Wire GoalPlanner completion detection
8. Fix TaskChainEngine transitions
9. Implement ErrorRecovery actions
10. Wire AdaptiveTiming into Module.tick()
11. Fix ServerDetector passive only
12. Default ChatIntegrator disabled
13. Fix PipelineSystem completion
14. Make ResourceTracker compare snapshots

### Sprint 3A — Core AI Data Layer — ✅ DONE
15. Build RecipeDatabase (250+ recipes + registry scan)
16. Build ResourceDependencyGraph (80+ raw nodes, multi-path)
17. Implement PrerequisiteResolver (inventory subtraction + station/fuel/durability)

### Sprint 3B — GoalPlanner Rewrite — ✅ DONE (core) / POLISH NEEDED
18. Inventory checking + sub-goals (fuel/station/durability/food/enchant)
19. Real step completion (9 predicate types)
20. Failure classification (11 types)
21. Corrective sub-goal insertion + persistence
22. Expand templates 4→42 goals
23. Goal chaining sequential/conditional/parallel + conflict detection

### Sprint 3C — AI Decision Engine, Pattern Learner, Adaptive Timing — ✅ DONE (core) / POLISH NEEDED
24. PatternLearner ore memory + WorldScanner bias
25. PatternLearner TPS → AdaptiveTiming scaling
26. Utility-based action scoring
27. Situational override system
> **Remaining polish:** ContextAwareness 10→18 signals, PatternLearner P7-P14 persistence/A-B/yield/server profiles, adaptive jitter/anti-pattern

### Sprint 3D — World Understanding & State Machines — NOT STARTED
28. World Understanding 12 improvements (W1 async, W2 heuristics, W3 ore tables, W4 flood-fill, W5 vein grouping, W6 terrain scoring, W7 spawner rating, W8 relationships, W9 aging, W10 light, W11 fluid, W12 heightmap)
29. ModuleStateMachine integration + sub-states + parallel machines

### Sprint 4 — Complete Visual Suite — NOT STARTED (2/16 done)
30. Remaining 14 visual features (chams, xray, chest/item ESP, waypoints, minimap, target HUD, etc.)

### Sprint 5 — Remaining Modules & Polish — NOT STARTED
31. PvP combat 16 modules
32. Mining 10 modules
33. Farming 14 modules
34. Building 12 modules
35. Travel & Storage 11 modules

### Sprint 6 — UI, Anti-Cheat Polish — NOT STARTED
36. UI improvements 14 items
37. Anti-cheat polish 12 items

### Sprint 7 — Analytics, Macros, Integration — NOT STARTED
38. Analytics 11 features
39. Macro System v2 10 features
40. Integration 9 features

### Sprint 8 — Testing & Quality — NOT STARTED
41. Unit tests
42. Integration tests
43. Thread safety / memory / performance / null safety / config migration / fuzz / load audits

---

## DEFINITION OF DONE — FOR EVERY PHASE 3 TASK

1. `gradlew build` passes (no warnings for new code)
2. Unit test or manual in-game verification performed (screenshot or 2-min video)
3. Logged transition / decision visible in logs (grep `Void: `)
4. No `return true` stubs remain in modified file (grep `return true;`)
5. Update roadmap checkbox from ⏳ to ✅ with file:line reference

Phase 3 tasks that skip step 2 are not done.

---

*Last updated: August 2026 — V3 scaled from 35→250+ recipes, 15→42 templates, Context 10→18 signals, Visuals 11→16, Combat 10→16, Mining 5→10, Farming 8→14, Building 6→12, Travel 6→11. All time estimates removed. This is the real roadmap.*
*See `longtermgoal.md` for Voidfall standalone client conversion.*
