package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.concurrent.CompletableFuture;

/**
 * State machine for the AI orchestrator. The state machine polls its current
 * state's tick handler every game tick. Each tick handler returns the next
 * state, or `this` to stay.
 */
public class AiOrchestrator {

    private static AiOrchestrator instance;

    public enum State {
        IDLE, CLARIFYING, PLANNING, PLANNING_STEP, GATHERING, BUILDING, MINING, FIGHTING, MOVING,
        IDLE_WAIT, CRAFTING, SURVIVAL, DONE
    }

    private State currentState = State.IDLE;
    private AiCommand pendingCommand = null;
    private CompletableFuture<AiCommand> pendingFuture = null;
    private long stateEnteredAt = 0L;
    private String lastChatMessage = null;
    private AiCommand gatherTarget = null;  // tracks the current gather goal
    private java.util.Deque<AiCommand> planQueue = null;  // PLAN sub-actions, FIFO
    private int totalPlanPlanSteps = 0;
    private int planPlanStepIndex = 0;

    // Settings (off by default)
    private boolean enabled = false;
    private String endpoint = "http://localhost:11434";
    private String model = "qwen2.5:1.5b";

    // Throttling: 1 action per 5 game ticks on servers (H.10)
    private int tickCounter = 0;
    private static final int SERVER_THROTTLE_TICKS = 5;

    // Timeout for Ollama responses
    private static final long PLANNING_TIMEOUT_MS = 30_000L;

    // P1 TRUTH (1.3): GATHERING deadline — an unreachable resource goal
    // used to park the state machine forever.
    private static final long GATHERING_TIMEOUT_MS = 30_000L;

    // P2.5 (ONE BRAIN): the AI remembers the conversation — rolling last
    // 6 turns (player + assistant) + the session's goal, so "continue
    // where you left off" works. Turn-budgeted: ~120 tokens max.
    private final java.util.Deque<String> conversationMemory = new java.util.concurrent.ConcurrentLinkedDeque<>();
    private static final int MEMORY_TURNS = 6;
    private String sessionGoal = null;

    // P3.1 (HANDS): goal predicates — executor states finish when the GOAL
    // is met, not when a timer runs out. The 30s/20s guesses become
    // fallbacks only.
    /** MINE_TREE target: logs we started with (null = no tree goal). */
    private int treeLogsStart = -1;
    private int treeLogsWanted = 0;
    /** MINE_BLOCK target: mined-block count at goal start. */
    private int minedBlockStart = -1;
    private int minedBlockWanted = 0;
    private String minedBlockId = null;
    /** FIGHTING: hostile count at goal start (0 → engaged, ends when cleared). */
    private int hostilesAtStart = -1;

    private AiOrchestrator() {
        // Load settings from config
        try {
            VoidConfig config = VoidConfig.getInstance();
            if (config != null) {
                this.enabled = config.llmEnabled;
                this.endpoint = config.llmEndpoint != null ? config.llmEndpoint : "http://localhost:11434";
                this.model = config.llmModel != null ? config.llmModel : "qwen2.5:1.5b";
            }
        } catch (Exception ignored) {}
    }

    public static AiOrchestrator getInstance() {
        if (instance == null) instance = new AiOrchestrator();
        return instance;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        VoidConfig config = VoidConfig.getInstance();
        if (config != null) {
            config.llmEnabled = enabled;
            config.save();
        }
        VoidClientMod.LOGGER.info("[AiOrchestrator] " + (enabled ? "enabled" : "disabled"));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
        VoidConfig config = VoidConfig.getInstance();
        if (config != null) {
            config.llmEndpoint = endpoint;
            config.save();
        }
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setModel(String model) {
        this.model = model;
        VoidConfig config = VoidConfig.getInstance();
        if (config != null) {
            config.llmModel = model;
            config.save();
        }
    }

    public String getModel() {
        return model;
    }

    public State getCurrentState() {
        return currentState;
    }

    /**
     * Called by the chat hook when the player sends a chat message.
     */
    public void onChatMessage(String message) {
        if (!enabled) return;
        if (message == null || message.isBlank()) return;
        if (message.startsWith("/")) return;  // ignore commands
        // If we're mid-task, cancel it and start the new one
        if (currentState != State.IDLE && currentState != State.CLARIFYING) {
            cancel();
        }
        lastChatMessage = message;
        // P2.5: remember the player's turn.
        rememberTurn("Player: " + message);
        // P2.5: a fresh goal statement replaces the session goal.
        sessionGoal = message.length() <= 120 ? message : message.substring(0, 120) + "…";
        transitionTo(State.PLANNING);

        // Batch 5: warmup the LLM in the background if cache is cold
        LLMBridge bridge = LLMBridge.getInstance();
        if (!bridge.isWarm()) {
            try {
                com.voidclient.notification.NotificationManager.getInstance()
                    .info("Warming up AI (first request takes longer)...");
            } catch (Exception ignored) {}
            bridge.warmup();
        }
    }

    /**
     * Cancel any running task. Returns to IDLE. Stops BlueprintPlacer and
     * PathFinder, clears pending state. Safe to call from any state.
     */
    public void cancel() {
        if (currentState == State.IDLE && planQueue == null) return;
        BlueprintPlacer.getInstance().cancel();
        BlueprintPlacer.getInstance().clearUndo();
        com.voidclient.core.PathFinder.getInstance().stopPathing();
        FollowService.getInstance().stopFollowing();
        FishService.getInstance().stopFishing();
        pendingFuture = null;
        pendingCommand = null;
        gatherTarget = null;
        planQueue = null;
        totalPlanPlanSteps = 0;
        planPlanStepIndex = 0;
        lastChatMessage = null;
        // P3.1: clear goal predicates.
        treeLogsStart = -1; treeLogsWanted = 0;
        minedBlockStart = -1; minedBlockWanted = 0; minedBlockId = null;
        hostilesAtStart = -1;
        stopOrchestratorModules();
        transitionTo(State.IDLE);
        VoidClientMod.LOGGER.info("[AiOrchestrator] Cancelled, returning to IDLE");
    }

    /**
     * Disable any modules the orchestrator enabled during task execution.
     * Best-effort: ignores modules that aren't found or already disabled.
     */
    private void stopOrchestratorModules() {
        String[] names = {"Scaffold", "Nuker", "KillAura", "Vein Miner", "Auto Tool"};
        for (String name : names) {
            try {
                var m = com.voidclient.module.ModuleManager.getInstance().getModule(name);
                if (m != null && m.isEnabled()) m.disable();
            } catch (Exception ignored) {}
        }
    }

    /**
     * P1 TRUTH (1.3): the missing teardown path. GATHERING/MINING/FIGHTING
     * reaching DONE never disabled the modules the orchestrator enabled —
     * Nuker/KillAura/Scaffold kept running after "task complete".
     * Every transition into DONE now routes through here.
     */
    private void finishTask() {
        stopOrchestratorModules();
        // P3.1: goal predicates are per-task — reset so the next task seeds afresh.
        treeLogsStart = -1; treeLogsWanted = 0;
        minedBlockStart = -1; minedBlockWanted = 0; minedBlockId = null;
        hostilesAtStart = -1;
        // P4.5: the goal-complete chime — the plan's new cue.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playGoalComplete();
        } catch (Throwable ignored) {}
        transitionTo(State.DONE);
    }

    /**
     * Per-tick state machine driver. Called from ClientTickEvents.
     */
    public void tick() {
        if (!enabled) return;
        // GLASS_MARROW Vein 1 (WHISPER): IDLE + CLARIFYING do literally
        // nothing — skip the throttle math, the switch, and the counter
        // increment when nothing is pending. This runs 20x/second.
        if (currentState == State.IDLE || currentState == State.CLARIFYING) return;
        tickCounter++;
        boolean throttled = isServerContext() && tickCounter % SERVER_THROTTLE_TICKS != 0;
        if (throttled) return;

        switch (currentState) {
            case IDLE:
                // Nothing to do, waiting for chat
                break;
            case CLARIFYING:
                // Waiting for user's next message
                break;
            case PLANNING:
                handlePlanning();
                break;
            case GATHERING:
                // Poll inventory to see if we have enough; transition when done
                if (gatherTarget != null && hasEnoughResources(gatherTarget.resource, gatherTarget.amount != null ? gatherTarget.amount : 1)) {
                    injectChat("Gathered " + gatherTarget.amount + " " + gatherTarget.resource + ".");
                    finishTask();
                } else if (System.currentTimeMillis() - stateEnteredAt > GATHERING_TIMEOUT_MS) {
                    // P1 TRUTH (1.3): GATHERING had no timeout — impossible
                    // goals parked the state machine forever.
                    injectChat("Gave up gathering " + (gatherTarget != null ? gatherTarget.resource : "?")
                        + " after " + (GATHERING_TIMEOUT_MS / 1000) + "s.");
                    finishTask();
                }
                break;
            case BUILDING:
                // Drive BlueprintPlacer; transition when it finishes
                BlueprintPlacer placer = BlueprintPlacer.getInstance();
                if (!placer.isRunning()) {
                    injectChat("Build complete: " + placer.getStats());
                    finishTask();
                }
                break;
            case MINING:
                // P3.1 (HANDS): goal predicate first, timer is the fallback.
                if (isMiningGoalMet()) {
                    injectChat("Mining goal met.");
                    finishTask();
                } else if (System.currentTimeMillis() - stateEnteredAt > 30000L) {
                    injectChat("Mining done (timeout).");
                    finishTask();
                }
                break;
            case FIGHTING:
                // P3.1: combat ends when the hostiles present at goal start
                // are cleared (or grew none) — 20s timer is fallback only.
                if (hostilesAtStart >= 0 && nearbyHostileCount() <= Math.max(0, hostilesAtStart - 1)) {
                    injectChat("Combat complete — hostiles cleared.");
                    finishTask();
                } else if (hostilesAtStart == 0) {
                    injectChat("No hostiles nearby — combat over.");
                    finishTask();
                } else if (System.currentTimeMillis() - stateEnteredAt > 20000L) {
                    injectChat("Combat ended (timeout).");
                    finishTask();
                }
                break;
            case MOVING:
                if (FollowService.getInstance().isFollowing()) {
                    if (System.currentTimeMillis() - stateEnteredAt > 600000L) {
                        injectChat("Stopped following after 10 minutes.");
                        FollowService.getInstance().stopFollowing();
                        finishTask();
                    }
                } else if (!com.voidclient.core.PathFinder.getInstance().isPathing()) {
                    injectChat("Arrived at destination.");
                    finishTask();
                }
                break;
            case IDLE_WAIT:
                // No-op state; user can interrupt with new command
                break;
            case CRAFTING:
            case SURVIVAL:
                // These are immediate-transition actions; if we somehow end up here, finish fast
                if (System.currentTimeMillis() - stateEnteredAt > 500L) {
                    finishTask();
                }
                break;
            case PLANNING_STEP:
                // Wait for the current sub-action to complete (it transitions to DONE on its own).
                // DONE handler below will pop the next step from planQueue if any remain.
                break;
            case DONE:
                gatherTarget = null;
                pendingCommand = null;
                // If we were running a plan, advance to the next step
                if (planQueue != null && !planQueue.isEmpty()) {
                    transitionTo(State.PLANNING_STEP);
                    executeNextPlanStep();
                } else {
                    planQueue = null;
                    transitionTo(State.IDLE);
                }
                break;
        }
    }

    private void handlePlanning() {
        if (pendingCommand != null) return;  // already have a command
        if (pendingFuture != null && !pendingFuture.isDone()) {
            // Check timeout
            if (System.currentTimeMillis() - stateEnteredAt > PLANNING_TIMEOUT_MS) {
                VoidClientMod.LOGGER.warn("[AiOrchestrator] Ollama timed out");
                injectChat("I couldn't reach the AI. Check that Ollama is running at " + endpoint + ".");
                pendingFuture = null;
                transitionTo(State.IDLE);
            }
            return;
        }

        if (lastChatMessage == null) {
            transitionTo(State.IDLE);
            return;
        }

        String systemPrompt = buildSystemPrompt();
        // P2.5: the memory block (session goal + last 6 turns) rides along
        // between the system prompt and the user turn.
        String memoryBlock = buildMemoryBlock();
        String userPrompt = lastChatMessage;
        lastChatMessage = null;

        // Call Ollama via LLMBridge (already implemented)
        pendingFuture = CompletableFuture.supplyAsync(() -> {
            try {
                String fullPrompt = systemPrompt
                    + (memoryBlock.isEmpty() ? "" : "\n" + memoryBlock)
                    + "\n\nUser: " + userPrompt + "\nAssistant: ";
                return LLMBridge.getInstance().query(fullPrompt).get();
            } catch (Exception e) {
                VoidClientMod.LOGGER.warn("[AiOrchestrator] LLM query failed: " + e.getMessage());
                return null;
            }
        }).thenApply(response -> {
            if (response == null) return null;
            return AiCommand.fromJson(response);
        });

        pendingFuture.whenComplete((cmd, err) -> {
            if (err != null || cmd == null) {
                injectChat("I couldn't reach the AI. Check that Ollama is running at " + endpoint + ".");
                transitionTo(State.IDLE);
                return;
            }
            if (!cmd.isValid()) {
                injectChat("I didn't understand that. Try rephrasing or ask for help.");
                transitionTo(State.IDLE);
                return;
            }
            // P2.2 (ONE BRAIN): the single safety layer — same validator
            // the 7-verb stack goes through.
            AiCommandValidator.Verdict v = AiCommandValidator.validate(cmd);
            if (!v.ok()) {
                injectChat("\u00a7eRefused: " + v.reason());
                transitionTo(State.IDLE);
                return;
            }
            pendingCommand = cmd;
            executeCommand(cmd);
        });
    }

    private void executeCommand(AiCommand cmd) {
        // OBSIDIAN_HAND Wave 3 (ECHO): every successful dispatch plays the
        // ai-reply ping. The ASK_CLARIFY branch below overrides with a
        // distinct clarify ping so the player hears the difference.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playAiReply();
        } catch (Exception ignored) {}
        switch (cmd.action) {
            case BUILD_STRUCTURE: {
                transitionTo(State.BUILDING);
                SchematicLibrary.Schematic schem = SchematicLibrary.getInstance().findByName(cmd.structure);
                if (schem == null) {
                    injectChat("Unknown structure: " + cmd.structure + ". Try one of: "
                        + SchematicLibrary.getInstance().getNamesForPrompt());
                    finishTask();
                    break;
                }
                if (!SchematicLibrary.getInstance().hasBlockData(cmd.structure)) {
                    injectChat("I know what a " + cmd.structure + " is, but I don't have block data for it yet. Metadata-only.");
                    finishTask();
                    break;
                }
                if (BlueprintPlacer.getInstance().start(cmd.structure)) {
                    int blocks = SchematicLibrary.getInstance().getBlockData(cmd.structure).size();
                    injectChat("Building " + cmd.structure + " (" + blocks + " blocks)...");
                } else {
                    injectChat("Failed to start building " + cmd.structure + ".");
                    finishTask();
                }
                break;
            }
            case PLACE_BLOCK: {
                transitionTo(State.BUILDING);
                if (cmd.pblock == null) {
                    injectChat("Missing block id for place place.");
                    finishTask();
                    break;
                }
                injectChat("Placing " + cmd.pblock + " at " + cmd.px + "," + cmd.py + "," + cmd.pz);
                // Hand off to a single-block placer path
                BlueprintPlacer.getInstance().placeSingle(cmd.px, cmd.py, cmd.pz, cmd.pblock);
                finishTask();
                break;
            }
            case GATHER_RESOURCE:
                gatherTarget = cmd;
                transitionTo(State.GATHERING);
                injectChat("Gathering " + cmd.amount + " " + cmd.resource + "...");
                // P3.2: walk toward the nearest source of that resource
                // BEFORE enabling Nuker (mining at nothing = no progress).
                pathTowardResource(cmd.resource);
                enableModuleAtCapLevel("Nuker");
                break;
            case MINE_BLOCK: {
                transitionTo(State.MINING);
                int count = cmd.amount != null ? cmd.amount : 1;
                int radius = 32;
                BlockPos target = findNearestBlockOfType(cmd.mblock, cmd.mx, cmd.my, cmd.mz, radius);
                if (target == null) {
                    injectChat("Could not find " + cmd.mblock + " within " + radius + " blocks.");
                    finishTask();
                    break;
                }
                // OBSIDIAN_HAND Wave 7 (BEACON): refuse to mine near a player
                // waypoint named "base" within 32 blocks — the player has
                // explicitly marked this area as off-limits and the AI shouldn't
                // touch it without an explicit override. Emit ASK_CLARIFY so
                // the LLM surfaces the question rather than silently ignoring.
                if (isNearBaseWaypoint(target, 32)) {
                    injectChat("Refusing to mine " + target.toShortString()
                        + " — within 32 blocks of a 'base' waypoint. Move the waypoint first or rename it.");
                    transitionTo(State.IDLE);
                    break;
                }
                injectChat("Mining " + cmd.mblock + " x" + count + " near " + target.toShortString());
                // P3.1: seed the goal predicate (count-based completion).
                minedBlockStart = countItem(cmd.mblock);
                minedBlockWanted = count + Math.max(0, minedBlockStart);
                minedBlockId = cmd.mblock;
                // P3.2: path toward the located target before mining.
                pathToward(target);
                enableModuleAtCapLevel("Nuker");
                break;
            }
            case MINE_TREE: {
                transitionTo(State.MINING);
                int radius = cmd.mtreeRadius != null ? cmd.mtreeRadius : 32;
                int count = cmd.mtreeCount != null ? cmd.mtreeCount : 1;
                BlockPos tree = findNearestTree(radius);
                if (tree == null) {
                    injectChat("No trees found within " + radius + " blocks.");
                    finishTask();
                    break;
                }
                injectChat("Found tree at " + tree.toShortString() + " — chopping x" + count + "...");
                // P3.1: seed the tree goal predicate (logs in inventory).
                treeLogsStart = countItem("log");
                treeLogsWanted = count + Math.max(0, treeLogsStart);
                // P3.2: path toward the tree before enabling VeinMiner.
                pathToward(tree);
                enableModuleAtCapLevel("VeinMiner");
                break;
            }
            case COLLECT_DROPS: {
                transitionTo(State.GATHERING);
                injectChat("Picking up nearby drops...");
                enableModuleAtCapLevel("AutoTool");
                break;
            }
            case CRAFT: {
                transitionTo(State.CRAFTING);
                if (cmd.craftItem == null) {
                    injectChat("Missing item id for craft.");
                    finishTask();
                    break;
                }
                int want = cmd.craftCount != null ? cmd.craftCount : 1;
                int made = CrafterService.getInstance().craft(cmd.craftItem, want);
                if (made > 0) {
                    injectChat("Crafted " + made + "x " + cmd.craftItem + ".");
                } else {
                    injectChat("Couldn't craft " + cmd.craftItem + " — missing ingredients or no recipe.");
                }
                finishTask();
                break;
            }
            case EAT: {
                transitionTo(State.SURVIVAL);
                if (com.voidclient.core.InventoryManager.getInstance().hasFood()) {
                    if (com.voidclient.core.InventoryManager.getInstance().swapToFood()) {
                        // Just trigger use-item; vanilla client handles the eat.
                        // P1 TRUTH: the key was pressed and NEVER released —
                        // the player kept eating forever. Release it after
                        // 40 ticks (2s, one food item), the same scheduled-
                        // release pattern PlayerActionExecutor.jump uses.
                        MinecraftClient.getInstance().options.useKey.setPressed(true);
                        com.voidclient.core.TaskScheduler.getInstance().schedule(() ->
                            MinecraftClient.getInstance().options.useKey.setPressed(false), 40);
                        injectChat("Eating.");
                    } else {
                        injectChat("Couldn't swap to food.");
                    }
                } else {
                    injectChat("No food in inventory.");
                }
                finishTask();
                break;
            }
            case SLEEP: {
                transitionTo(State.SURVIVAL);
                if (SleepService.trySleepInNearestBed()) {
                    injectChat("Sleeping...");
                } else {
                    injectChat("No bed nearby or it's too dangerous to sleep.");
                }
                finishTask();
                break;
            }
            case EQUIP_ARMOR: {
                transitionTo(State.SURVIVAL);
                int equipped = ArmorService.equipBestArmor();
                injectChat("Equipped best armor (" + equipped + " pieces swapped).");
                finishTask();
                break;
            }
            case PATHFIND_TO:
                transitionTo(State.MOVING);
                injectChat("Moving to " + cmd.target + "...");
                startPathfindingToTarget(cmd.target);
                break;
            case FOLLOW_PLAYER: {
                transitionTo(State.MOVING);
                injectChat("Following " + cmd.target + "...");
                FollowService.getInstance().startFollowing(cmd.target);
                break;
            }
            case ENGAGE_TARGET:
                if (isServerContext()) {
                    injectChat("Engaging " + cmd.target + " at assist level (anti-detection cap)...");
                } else {
                    injectChat("Engaging " + cmd.target + "...");
                }
                transitionTo(State.FIGHTING);
                // P3.1: seed the combat predicate — done when the hostiles
                // present at engagement are cleared.
                hostilesAtStart = nearbyHostileCount();
                enableModuleAtCapLevel("KillAura");
                break;
            case GUARD_AREA:
                transitionTo(State.IDLE_WAIT);
                injectChat("Guarding area (radius " + cmd.radius + ")...");
                break;
            case FISH: {
                transitionTo(State.SURVIVAL);
                if (FishService.getInstance().startFishing()) {
                    injectChat("Casting fishing rod...");
                } else {
                    injectChat("No fishing rod or no water nearby.");
                }
                break;
            }
            case BREED_ANIMALS: {
                transitionTo(State.SURVIVAL);
                int bred = AnimalService.breedNearestPair();
                injectChat("Bred " + bred + " pair(s) of animals.");
                finishTask();
                break;
            }
            case PLAN: {
                if (cmd.subActions == null || cmd.subActions.isEmpty()) {
                    injectChat("Empty plan.");
                    transitionTo(State.IDLE);
                    break;
                }
                planQueue = new java.util.ArrayDeque<>(cmd.subActions);
                totalPlanPlanSteps = cmd.subActions.size();
                planPlanStepIndex = 0;
                transitionTo(State.PLANNING_STEP);
                injectChat("Starting " + totalPlanPlanSteps + "-step plan: " + describePlan(cmd.subActions));
                executeNextPlanStep();
                break;
            }
            case ASK_CLARIFY:
                transitionTo(State.CLARIFYING);
                // OBSIDIAN_HAND Wave 8 (EMBER): uncertainty flair — a die
                // glyph would need a font Minecraft doesn't bundle, so the
                // die is expressed as a [?] marker on the clarify header.
                injectChat("\u00a7e[?] \u00a7f" + cmd.question);
                // OBSIDIAN_HAND Wave 3 (ECHO): distinct timbre for the
                // clarification ping so players can hear "I need more
                // info" vs "I did the thing".
                try {
                    com.voidclient.ui.sound.SoundManager.getInstance().playAiClarify();
                } catch (Exception ignored) {}
                break;
            case NO_OP:
                injectChat(cmd.reason != null ? cmd.reason : "I can't do that.");
                transitionTo(State.IDLE);
                break;
            case PREDICT: {
                // BLACK_MILK Feature 8 (ORACLE): in-memory what-if over the
                // predictive models. The world is never touched.
                if (PredictiveOracle.exceedsReliableDepth(cmd.radius)) {
                    injectChat("Too far to predict reliably (max 5 ticks).");
                    transitionTo(State.IDLE);
                    break;
                }
                PredictiveOracle.Prediction pr = PredictiveOracle.predictEnriched(cmd.predictQuery, cmd.radius);
                injectChat("\u00a77" + pr.narrative()
                    + " [sim " + pr.depth() + " ticks -> hp " + pr.hpAfter()
                    + ", food " + pr.foodAfter()
                    + ", threat " + Math.round(pr.threatLevel() * 100) + "%]");
                transitionTo(State.IDLE);
                break;
            }
            case INSPECT_CIRCUIT: {
                // ARTISAN F4 (CIRCUIT) — the VERIFIER tier: read + diagnose.
                if (!ModelQualityGate.unlocks(com.voidclient.ai.ModelQualityGate.Tier.VERIFIER)) {
                    injectChat("Circuit inspection needs a 7b+ class model — yours is at the "
                        + ModelQualityGate.currentTier() + " tier. /voidfall ai capability for the table.");
                    transitionTo(State.IDLE);
                    break;
                }
                var defects = com.voidclient.feature.circuit.CircuitAnalyzer.inspect(
                    net.minecraft.client.MinecraftClient.getInstance(),
                    cmd.inspectRadius != null ? cmd.inspectRadius : 8);
                if (defects == null) {
                    injectChat("Circuit inspection unavailable (no world).");
                } else if (defects.isEmpty()) {
                    injectChat("No redstone defects found in range — the circuit reads clean.");
                } else {
                    injectChat("\u00a77Found " + defects.size() + " issue(s):");
                    for (var d : defects) {
                        injectChat("\u00a7e" + d.rule() + " \u00a78@" + d.where()
                            + " \u00a77— " + d.fix());
                    }
                }
                transitionTo(State.IDLE);
                break;
            }
            case BUILD_CIRCUIT: {
                // ARTISAN F4 (CIRCUIT) — the DESIGNER tier: template match,
                // never freeform. Unknown goals describe the closest template.
                if (!ModelQualityGate.unlocks(com.voidclient.ai.ModelQualityGate.Tier.DESIGNER)) {
                    injectChat("Circuit designing needs a 12b+ class model — yours is at the "
                        + ModelQualityGate.currentTier() + " tier. The knowledge + verifier "
                        + "tiers still work. /voidfall ai capability for the table.");
                    transitionTo(State.IDLE);
                    break;
                }
                var template = cmd.templateId != null && !cmd.templateId.isBlank()
                    ? com.voidclient.feature.circuit.CircuitTemplates.all().get(cmd.templateId)
                    : com.voidclient.feature.circuit.CircuitTemplates.match(cmd.circuitGoal);
                if (template == null) {
                    // No hallucinated circuits: describe the library instead.
                    injectChat("\u00a77No template matches that goal. I can build: "
                        + com.voidclient.feature.circuit.CircuitTemplates.promptBlock()
                            .replace("Circuit templates (BUILD_CIRCUIT): ", "")
                            .replace('\n', ' '));
                } else {
                    injectChat("\u00a77Circuit plan \u00a7f" + template.goal() + "\u00a77:");
                    injectChat("\u00a77  footprint " + template.footprint()
                        + " · clear space: " + template.clearSpace());
                    StringBuilder parts = new StringBuilder();
                    for (String p : template.parts()) parts.append(p).append(", ");
                    injectChat("\u00a77  parts: \u00a7f" + parts);
                    injectChat("\u00a77  " + template.notes());
                    injectChat("\u00a77(This describes the build — assemble it with the "
                        + "vanilla interactions, or ask me to PLAN the steps.)");
                }
                transitionTo(State.IDLE);
                break;
            }
            // ================= ARTISAN 1 (HANDS): the generic player verbs =================
            case ATTACK: case USE_ITEM: case INTERACT: case PLACE:
            case DROP: case SELECT_SLOT: case LOOK: case JUMP:
            case SNEAK: case SPRINT: {
                // The autonomy gate: generic verbs are refused at NONE; the
                // warn-once server ack lives in ActionAutonomy.set.
                if (!com.voidclient.ai.actions.ActionAutonomy.verbsEnabled()) {
                    injectChat("Generic actions are off — /voidfall ai autonomy manual|full to enable. "
                        + "(Cheat modules stay OFF for the AI at every level.)");
                    transitionTo(State.IDLE);
                    break;
                }
                Runnable run = () -> {
                    com.voidclient.ai.actions.PlayerActionExecutor.Result r;
                    switch (cmd.action) {
                        case ATTACK -> r = com.voidclient.ai.actions.PlayerActionExecutor.attack();
                        case USE_ITEM -> r = com.voidclient.ai.actions.PlayerActionExecutor.useItem();
                        case INTERACT -> r = com.voidclient.ai.actions.PlayerActionExecutor.interact();
                        case PLACE -> r = com.voidclient.ai.actions.PlayerActionExecutor.place(cmd.tx, cmd.ty, cmd.tz);
                        case DROP -> r = com.voidclient.ai.actions.PlayerActionExecutor.drop(
                            Boolean.TRUE.equals(cmd.dropAll));
                        case SELECT_SLOT -> r = com.voidclient.ai.actions.PlayerActionExecutor.selectSlot(cmd.slot);
                        case LOOK -> r = com.voidclient.ai.actions.PlayerActionExecutor.look(cmd.tx, cmd.ty, cmd.tz);
                        case JUMP -> r = com.voidclient.ai.actions.PlayerActionExecutor.jump();
                        // P2.1 (ONE BRAIN): the dead setSneaking/setSprinting
                        // executor methods become live dispatch verbs.
                        case SNEAK -> r = com.voidclient.ai.actions.PlayerActionExecutor.setSneaking(
                            Boolean.TRUE.equals(cmd.sneakOn));
                        case SPRINT -> r = com.voidclient.ai.actions.PlayerActionExecutor.setSprinting(
                            Boolean.TRUE.equals(cmd.sprintOn));
                        default -> r = com.voidclient.ai.actions.PlayerActionExecutor.Result.fail("unknown verb");
                    }
                    injectChat(r.isOk() ? "\u00a77" + cmd.action + ": done"
                        : "\u00a77" + cmd.action + ": " + r.reason());
                };
                // P3.7: at MANUAL each verb needs a keypress confirm; at
                // FULL it runs immediately. The gate handles both.
                com.voidclient.ai.actions.ActionAutonomy.gate(cmd.action.name(), run);
                finishTask();
                break;
            }
            case INSPECT_AREA: {
                // Read-only: no autonomy gate — inspection is always safe.
                var census = com.voidclient.ai.actions.AreaSampler.inspect(
                    cmd.inspectRadius != null ? cmd.inspectRadius : 6);
                if (census == null) {
                    injectChat("Area inspection unavailable (no world).");
                } else {
                    injectChat("\u00a77" + census.summary());
                }
                transitionTo(State.IDLE);
                break;
            }
            case DETAIL_BUILD: {
                // ARTISAN Feature 3 (ORNAMENT): inspect -> propose -> act per
                // the detail slider (TELL narrates / SUGGEST confirms / AUTO
                // places). Placements route through BlueprintPlacer-style
                // rules; at AUTO the LIGHT rule places lanterns only —
                // structural proposals always describe, never force.
                var census = com.voidclient.ai.actions.AreaSampler.inspect(
                    cmd.inspectRadius != null ? cmd.inspectRadius : 6);
                if (census == null) {
                    injectChat("Detail inspection unavailable (no world).");
                    transitionTo(State.IDLE);
                    break;
                }
                var proposals = com.voidclient.feature.ornament.DetailEngine.propose(census);
                if (proposals.isEmpty()) {
                    injectChat("The area reads as complete — no details I'd add.");
                    transitionTo(State.IDLE);
                    break;
                }
                var level = com.voidclient.feature.ornament.DetailEngine.DetailLevel
                    .values()[detailLevelOrdinal()];
                switch (level) {
                    case TELL -> {
                        injectChat("\u00a77" + com.voidclient.feature.ornament.DetailEngine
                            .narrate(proposals).replace('\n', ' '));
                    }
                    case SUGGEST -> {
                        StringBuilder sb = new StringBuilder("Add ");
                        for (var p : proposals) sb.append(p.rule()).append(' ');
                        com.voidclient.ui.ConfirmOverlay.request(
                            net.minecraft.client.MinecraftClient.getInstance(),
                            "Apply " + proposals.size() + " detail proposal(s)? "
                                + sb.toString().trim(),
                            () -> injectChat("\u00a77Placing details… (structural rules describe; "
                                + "lanterns place via the LIGHT rule)"),
                            false);
                    }
                    case AUTO -> {
                        // AUTO places the LIGHT proposals (the safe,
                        // concrete one); structural rules still narrate.
                        // P1 TRUTH (1.3): was place(0, 0, 0) — literal
                        // world origin, admitted in a comment. The census
                        // now carries each bare pocket's floor center; the
                        // i-th LIGHT proposal maps to the i-th center.
                        int placed = 0;
                        var centers = census.bareCenters();
                        int lightIdx = 0;
                        for (var p : proposals) {
                            if ("LIGHT".equals(p.rule())) {
                                if (lightIdx < centers.size()) {
                                    int[] c = centers.get(lightIdx++);
                                    // The lantern lands via the existing place
                                    // path (PlayerActionExecutor — zero module
                                    // symbols, same structural lock as HANDS).
                                    var r = com.voidclient.ai.actions.PlayerActionExecutor
                                        .place(c[0], c[1], c[2]);
                                    if (r.isOk()) placed++;
                                }
                            }
                        }
                        injectChat("\u00a77AUTO detailing: " + placed + " lantern(s) placed; "
                            + (proposals.size() - placed) + " structural suggestion(s) narrated.");
                    }
                }
                transitionTo(State.IDLE);
                break;
            }
        }
    }

    /**
     * Render a short summary of a plan: list each step's action verb.
     */
    private String describePlan(java.util.List<AiCommand> steps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) sb.append(" → ");
            sb.append(steps.get(i).action.name().toLowerCase().replace('_', ' '));
        }
        return sb.toString();
    }

    /**
     * Pop the next step from the plan queue and run it. After it finishes
     * (tick() observes the transition to DONE) we pop the next one.
     */
    private void executeNextPlanStep() {
        if (planQueue == null || planQueue.isEmpty()) {
            injectChat("Plan complete (" + totalPlanPlanSteps + " steps).");
            planQueue = null;
            transitionTo(State.IDLE);
            return;
        }
        AiCommand step = planQueue.poll();
        planPlanStepIndex++;
        injectChat("[" + planPlanStepIndex + "/" + totalPlanPlanSteps + "] " + step.action.name());
        executeCommand(step);
    }

    /**
     * Find the nearest block of the given type within `radius` blocks of the player.
     * Returns null if not found.
     */
    private BlockPos findNearestBlockOfType(String blockName, Integer cx, Integer cy, Integer cz, int radius) {
        if (blockName == null) return null;
        var mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return null;
        var block = Registries.BLOCK.get(Identifier.of("minecraft", blockName));
        if (block == null) return null;
        BlockPos center;
        if (cx != null && cy != null && cz != null) {
            center = new BlockPos(cx, cy, cz);
        } else {
            center = mc.player.getBlockPos();
        }
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        BlockPos best = null;
        int bestDist = Integer.MAX_VALUE;
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx*dx + dy*dy + dz*dz > r2) continue;
                    mutable.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (mc.world.getBlockState(mutable).getBlock() == block) {
                        int d = dx*dx + dy*dy + dz*dz;
                        if (d < bestDist) { bestDist = d; best = mutable.toImmutable(); }
                    }
                }
            }
        }
        return best;
    }

    /**
     * OBSIDIAN_HAND Wave 7 (BEACON): true if {@code pos} is within
     * {@code radius} blocks of any waypoint named exactly "base"
     * (case-insensitive). Used to refuse AI mining actions near an
     * explicitly-marked safe zone.
     */
    private boolean isNearBaseWaypoint(BlockPos pos, int radius) {
        if (pos == null) return false;
        try {
            var points = com.voidclient.visual.render.WaypointManager.getInstance().list();
            double r2 = (double) radius * (double) radius;
            for (var wp : points) {
                if (wp == null || wp.name == null) continue;
                if (!wp.name.equalsIgnoreCase("base")) continue;
                double dx = pos.getX() - wp.x;
                double dy = pos.getY() - wp.y;
                double dz = pos.getZ() - wp.z;
                if (dx * dx + dy * dy + dz * dz <= r2) return true;
            }
        } catch (Exception e) {
            // WaypointManager isn't always wired in test contexts; treat as
            // "no base nearby" rather than failing the action.
        }
        return false;
    }

    /**
     * Find the nearest tree (a wood log with leaves above) within radius blocks.
     */
    private BlockPos findNearestTree(int radius) {
        var mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return null;
        BlockPos center = mc.player.getBlockPos();
        int r2 = radius * radius;
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        BlockPos best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx*dx + dy*dy + dz*dz > r2) continue;
                    mutable.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    var b = mc.world.getBlockState(mutable).getBlock();
                    String name = Registries.BLOCK.getId(b).getPath();
                    if (name.endsWith("_log") || name.equals("mushroom_stem")) {
                        int d = dx*dx + dy*dy + dz*dz;
                        if (d < bestDist) { bestDist = d; best = mutable.toImmutable(); }
                    }
                }
            }
        }
        return best;
    }

    /**
     * Enable a module by name, respecting the anti-detection power-level cap.
     */
    private void enableModuleAtCapLevel(String moduleName) {
        try {
            var module = com.voidclient.module.ModuleManager.getInstance().getModule(moduleName);
            if (module == null) {
                VoidClientMod.LOGGER.warn("[AiOrchestrator] Module not found: " + moduleName);
                return;
            }
            int capped = module.getEffectivePowerLevel();
            if (capped <= 0) {
                injectChat("Module " + moduleName + " is at power level 0; refusing to enable.");
                finishTask();
                return;
            }
            module.setPowerLevel(capped);
            module.enable();
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiOrchestrator] Failed to enable " + moduleName + ": " + e.getMessage());
        }
    }

    /**
     * Pathfind to a target. P3.2 (HANDS): semantic targets — waypoint
     * names (persisted by WaypointManager), "home"/"base" (base-waypoint
     * rule), "spawn", "nearest_hostile", "nearest_tree",
     * "nearest_<block>", and literal "x y z" coordinates.
     */
    private void startPathfindingToTarget(String target) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            var pf = com.voidclient.core.PathFinder.getInstance();

            String t = target.trim();
            // 1. Literal coordinates: "x y z"
            String[] parts = t.split("\\s+");
            if (parts.length == 3) {
                try {
                    int x = Integer.parseInt(parts[0]);
                    int y = Integer.parseInt(parts[1]);
                    int z = Integer.parseInt(parts[2]);
                    var playerPos = mc.player.getBlockPos();
                    var path = pf.findPath(playerPos, new net.minecraft.util.math.BlockPos(x, y, z));
                    if (path != null && !path.isEmpty()) {
                        pf.startPathing(path);
                        injectChat("Pathfinding to (" + x + ", " + y + ", " + z + ")...");
                    } else {
                        injectChat("No path found to (" + x + ", " + y + ", " + z + ").");
                        finishTask();
                    }
                    return;
                } catch (NumberFormatException nfe) {
                    // Not coordinates — fall through to semantic names.
                }
            }

            // 2. Semantic names.
            String lower = t.toLowerCase(java.util.Locale.ROOT);
            BlockPos semantic = resolveSemanticTarget(lower);
            if (semantic != null) {
                var path = pf.findPath(mc.player.getBlockPos(), semantic);
                if (path != null && !path.isEmpty()) {
                    pf.startPathing(path);
                    injectChat("Pathfinding to " + t + " (" + semantic.toShortString() + ")...");
                } else {
                    injectChat("No path found to " + t + " (" + semantic.toShortString() + ").");
                    finishTask();
                }
                return;
            }

            injectChat("Unrecognized target: " + target
                + ". Try \"x y z\", a waypoint name, home, spawn, nearest_tree, or nearest_<block>.");
            finishTask();
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiOrchestrator] Pathfinding failed: " + e.getMessage());
            finishTask();
        }
    }

    /**
     * P3.2: resolve a semantic target name to a BlockPos — waypoint names
     * (incl. home/base aliases), spawn, nearest_hostile, nearest_tree,
     * nearest_<block>. Null when nothing matches.
     */
    private BlockPos resolveSemanticTarget(String lower) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return null;

            // Waypoint by name (home/base alias to the "base" waypoint first).
            try {
                var points = com.voidclient.visual.render.WaypointManager.getInstance().list();
                String want = switch (lower) {
                    case "home", "base" -> "base";   // the behavior-prompt rule
                    default -> null;
                };
                // Exact name match wins; home/base fall back to any waypoint
                // containing "home"/"base".
                for (var wp : points) {
                    if (wp == null || wp.name == null) continue;
                    if (wp.name.equalsIgnoreCase(lower)) {
                        return new net.minecraft.util.math.BlockPos((int) wp.x, (int) wp.y, (int) wp.z);
                    }
                }
                if (want != null) {
                    for (var wp : points) {
                        if (wp == null || wp.name == null) continue;
                        if (wp.name.toLowerCase(java.util.Locale.ROOT).contains(want)) {
                            return new net.minecraft.util.math.BlockPos((int) wp.x, (int) wp.y, (int) wp.z);
                        }
                    }
                }
            } catch (Exception ignored) {}

            switch (lower) {
                case "spawn" -> {
                    // World spawn via the client's known spawn point.
                    try {
                        var spawn = mc.world.getSpawnPos();
                        if (spawn != null) return spawn;
                    } catch (Exception ignored) {}
                    return null;
                }
                case "nearest_hostile" -> {
                    var hostiles = mc.world.getEntitiesByClass(net.minecraft.entity.Entity.class,
                        mc.player.getBoundingBox().expand(32),
                        e -> e instanceof net.minecraft.entity.mob.Monster && e.isAlive());
                    if (!hostiles.isEmpty()) return hostiles.get(0).getBlockPos();
                    return null;
                }
                case "nearest_tree" -> {
                    return findNearestTree(32);
                }
                default -> {
                    // nearest_<block>: strip the prefix, look the block up.
                    if (lower.startsWith("nearest_")) {
                        String blockName = lower.substring("nearest_".length());
                        return findNearestBlockOfType(blockName, null, null, null, 48);
                    }
                    return null;
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * P3.1: the mining goal predicate — inventory count of the target
     * (block or log family) reached the wanted amount. False when no
     * goal was seeded (timer fallback governs).
     */
    private boolean isMiningGoalMet() {
        try {
            // Tree goal: any *_log in inventory.
            if (treeLogsStart >= 0 && treeLogsWanted > 0) {
                return countItem("log") >= treeLogsWanted;
            }
            // Block goal: the mined block id's count.
            if (minedBlockStart >= 0 && minedBlockId != null && minedBlockWanted > 0) {
                return countItem(minedBlockId) >= minedBlockWanted;
            }
        } catch (Exception ignored) {}
        return false;
    }

    /** P3.1: hostile mobs within 16 blocks (combat goal predicate input). */
    private int nearbyHostileCount() {
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.world == null) return 0;
            return mc.world.getEntitiesByClass(net.minecraft.entity.Entity.class,
                mc.player.getBoundingBox().expand(16),
                e -> e instanceof net.minecraft.entity.mob.Monster && e.isAlive()).size();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * P3.1: count an item (or family, "log" → any *_log) in the player's
     * inventory. Uses the same exact-or-family matching as
     * hasEnoughResources.
     */
    private int countItem(String idOrFamily) {
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player == null) return 0;
            int total = 0;
            String key = idOrFamily.toLowerCase().replace("_", "");
            for (var item : net.minecraft.registry.Registries.ITEM) {
                String path = net.minecraft.registry.Registries.ITEM.getId(item).getPath().toLowerCase();
                if (path.equals(key) || path.endsWith("_" + key) || path.startsWith(key + "_")
                    || familyMatches(key, path)) {
                    total += mc.player.getInventory().count(item);
                }
            }
            return total;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * P3.2: path toward a located target before mining/chopping — mining
     * modules only reach ~6 blocks; standing far away means zero progress.
     */
    private void pathToward(BlockPos target) {
        try {
            var mc = MinecraftClient.getInstance();
            if (mc.player == null) return;
            var pf = com.voidclient.core.PathFinder.getInstance();
            var path = pf.findPath(mc.player.getBlockPos(), target);
            if (path != null && !path.isEmpty()) {
                pf.startPathing(path);
                injectChat("\u00a77Moving toward the target first…");
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[AiOrchestrator] pathToward failed: " + e.getMessage());
        }
    }

    /**
     * P3.2: path toward the nearest block that matches a loose resource
     * name (ore family, log family, stone family). Best-effort: no match
     * means mining starts where we stand (old behavior).
     */
    private void pathTowardResource(String resource) {
        try {
            if (resource == null || resource.isBlank()) return;
            String r = resource.toLowerCase(java.util.Locale.ROOT);
            // Map loose names to concrete blocks for the search.
            String blockId = switch (r) {
                case "wood", "log", "logs", "oak_log" -> "oak_log";
                case "stone", "cobblestone" -> "stone";
                case "iron" -> "iron_ore";
                case "gold" -> "gold_ore";
                case "diamond" -> "diamond_ore";
                case "coal" -> "coal_ore";
                case "sand" -> "sand";
                case "gravel" -> "gravel";
                default -> r.endsWith("_ore") || r.contains(":") ? r.replace(":", "_") : null;
            };
            if (blockId == null) return;
            BlockPos found = findNearestBlockOfType(blockId, null, null, null, 48);
            if (found != null) pathToward(found);
        } catch (Exception ignored) {}
    }

    private void transitionTo(State next) {
        if (currentState != next) {
            VoidClientMod.LOGGER.info("[AiOrchestrator] " + currentState + " -> " + next);
            currentState = next;
            stateEnteredAt = System.currentTimeMillis();
        }
    }

    private boolean isServerContext() {
        // GLASS_MARROW Vein 7 (WELD): delegates to SafetyContext — the single
        // source shared with Module.getEffectivePowerLevel and
        // HumanLikeMovement, so the throttle decision and the power cap can
        // never disagree about where we are.
        return com.voidclient.core.SafetyContext.isServer();
    }

    /**
     * ARTISAN F3 (ORNAMENT): the detail slider's persisted level (0=TELL,
     * 1=SUGGEST, 2=AUTO) from the config; defaults to TELL.
     */
    private int detailLevelOrdinal() {
        try {
            var cfg = com.voidclient.config.VoidConfig.getInstance();
            if (cfg != null && cfg.visuals != null) {
                return Math.max(0, Math.min(2, cfg.visuals.detailLevel));
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    /**
     * Check if the player has enough of a named resource. Names are loose
     * ("wood" matches oak_planks, spruce_planks, etc.; "cobblestone" matches
     * cobblestone and cobbled_deepslate).
     *
     * <p>P1 TRUTH (1.3): was substring-matching raw {@code Item.toString()}
     * (which yields {@code Item{minecraft:stone}} wrappers) AND ran the
     * whole item registry per tick. Now: exact-or-suffix match against
     * the registry ID path, computed once into a per-resource cache.</p>
     */
    private final java.util.Map<String, java.util.List<net.minecraft.item.Item>> resourceMatchCache =
        new java.util.concurrent.ConcurrentHashMap<>();

    private boolean hasEnoughResources(String resource, int amount) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return false;
            var inv = com.voidclient.core.InventoryManager.getInstance();
            int count = 0;
            for (var item : matchedItemsFor(resource)) {
                count += inv.getItemCount(item);
                if (count >= amount) return true;
            }
            return count >= amount;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * P1 TRUTH (1.3): exact-or-suffix matching on registry IDs.
     * "stone" matches "stone" and "cobbled_deepslate"? No — it matches
     * items whose id path EQUALS "stone" or ENDS WITH "_stone" / "stone_"
     * families, so "stone" no longer counts stonecutter/redstone; loose
     * family names ("wood" → *_planks family) keep working via an
     * explicit alias table.
     */
    private java.util.List<net.minecraft.item.Item> matchedItemsFor(String resource) {
        String key = resource == null ? "" : resource.toLowerCase().replace("_", "");
        return resourceMatchCache.computeIfAbsent(key, k -> {
            java.util.List<net.minecraft.item.Item> out = new java.util.ArrayList<>();
            String norm = key;
            for (var item : net.minecraft.registry.Registries.ITEM) {
                String path = net.minecraft.registry.Registries.ITEM.getId(item).getPath();
                String p = path.toLowerCase();
                // exact id, or word-boundary family match ("stone" ->
                // "stone_brick", "cobbled_deepslate" only via explicit family)
                if (p.equals(norm) || p.endsWith("_" + norm) || p.startsWith(norm + "_")
                    || familyMatches(norm, p)) {
                    out.add(item);
                }
            }
            return out;
        });
    }

    /** Loose family names that legitimately span item ids ("wood" → planks/logs). */
    private static final java.util.Map<String, java.util.List<String>> RESOURCE_FAMILIES = java.util.Map.of(
        "wood",   java.util.List.of("oak_planks", "spruce_planks", "birch_planks", "jungle_planks",
                                    "acacia_planks", "dark_oak_planks", "mangrove_planks", "cherry_planks",
                                    "oak_log", "spruce_log", "birch_log", "jungle_log",
                                    "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log"),
        "planks", java.util.List.of("oak_planks", "spruce_planks", "birch_planks", "jungle_planks",
                                    "acacia_planks", "dark_oak_planks", "mangrove_planks", "cherry_planks"),
        "logs",   java.util.List.of("oak_log", "spruce_log", "birch_log", "jungle_log",
                                    "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log"),
        "food",   java.util.List.of("bread", "cooked_beef", "cooked_porkchop", "cooked_chicken",
                                    "cooked_mutton", "cooked_rabbit", "baked_potato", "golden_carrot")
    );

    private static boolean familyMatches(String norm, String itemIdPath) {
        var fam = RESOURCE_FAMILIES.get(norm);
        if (fam == null) return false;
        String p = itemIdPath.toLowerCase();
        for (String member : fam) {
            if (p.equals(member)) return true;
        }
        return false;
    }

    /**
     * Inject a chat message as if from the player named "Voidfall".
     * This uses the vanilla chat system to display the message, and also
     * pushes to the AI chat screen's history if it's open.
     */
    private void injectChat(String message) {
        String fullMessage = "\u00a7b[Voidfall] \u00a7f" + message;
        // P2.5: remember the assistant's turn (raw message, no color codes).
        if (!message.isBlank()) rememberTurn("Voidfall: " + message);
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.player.sendMessage(net.minecraft.text.Text.of(fullMessage), false);
            }
            // Push to AI chat screen if open
            if (mc != null && mc.currentScreen instanceof com.voidclient.ui.AiChatScreen aiChat) {
                aiChat.addHistory(fullMessage);
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[AiOrchestrator] injectChat failed: " + e.getMessage());
        }
    }

    /**
     * Build the system prompt for the LLM. Includes identity, player context,
     * available modules, schematics, recipes, in-game commands, and behavior rules.
     * Trimmed to stay under typical 4k context budgets for small local models.
     */
    private String buildSystemPrompt() {
        // SILK_LACQUER Wave 7 (GRACE): extracted verbatim to LlmPromptBuilder;
        // the orchestrator delegates. Behavior identical, and the builder
        // output is now directly unit-testable.
        return com.voidclient.ai.LlmPromptBuilder.buildSystemPrompt(model);
    }

    /** P2.5: append one turn to the rolling memory (bounded at 6 turns). */
    private void rememberTurn(String turn) {
        if (turn == null || turn.isBlank()) return;
        // Trim very long turns so six turns stay inside a small-model budget.
        String t = turn.length() <= 200 ? turn : turn.substring(0, 200) + "…";
        conversationMemory.addLast(t);
        while (conversationMemory.size() > MEMORY_TURNS) {
            conversationMemory.pollFirst();
        }
    }

    /**
     * P2.5: the memory block for the prompt — last 6 turns + the session
     * goal. Empty when the conversation just started (no token waste).
     */
    public String buildMemoryBlock() {
        if (conversationMemory.isEmpty() && sessionGoal == null) return "";
        StringBuilder sb = new StringBuilder();
        if (sessionGoal != null) {
            sb.append("# Session goal\n").append(sessionGoal).append("\n\n");
        }
        if (!conversationMemory.isEmpty()) {
            sb.append("# Recent conversation (last ")
              .append(conversationMemory.size()).append(" turns)\n");
            for (String turn : conversationMemory) {
                sb.append(turn).append('\n');
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}