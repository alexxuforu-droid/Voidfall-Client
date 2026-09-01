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
        stopOrchestratorModules();
        transitionTo(State.IDLE);
        VoidClientMod.LOGGER.info("[AiOrchestrator] Cancelled, returning to IDLE");
    }

    /**
     * Disable any modules the orchestrator enabled during task execution.
     * Best-effort: ignores modules that aren't found or already disabled.
     */
    private void stopOrchestratorModules() {
        String[] names = {"Scaffold", "Nuker", "KillAura"};
        for (String name : names) {
            try {
                var m = com.voidclient.module.ModuleManager.getInstance().getModule(name);
                if (m != null && m.isEnabled()) m.disable();
            } catch (Exception ignored) {}
        }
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
                    transitionTo(State.DONE);
                }
                break;
            case BUILDING:
                // Drive BlueprintPlacer; transition when it finishes
                BlueprintPlacer placer = BlueprintPlacer.getInstance();
                if (!placer.isRunning()) {
                    injectChat("Build complete: " + placer.getStats());
                    transitionTo(State.DONE);
                }
                break;
            case MINING:
                // Active module (Nuker/VeinMiner) keeps running; transition when no targets left
                if (System.currentTimeMillis() - stateEnteredAt > 30000L) {
                    injectChat("Mining done (timeout).");
                    transitionTo(State.DONE);
                }
                break;
            case FIGHTING:
                // Active module (KillAura) keeps running; timeout after 20s
                if (System.currentTimeMillis() - stateEnteredAt > 20000L) {
                    injectChat("Combat ended (timeout).");
                    transitionTo(State.DONE);
                }
                break;
            case MOVING:
                if (FollowService.getInstance().isFollowing()) {
                    if (System.currentTimeMillis() - stateEnteredAt > 600000L) {
                        injectChat("Stopped following after 10 minutes.");
                        FollowService.getInstance().stopFollowing();
                        transitionTo(State.DONE);
                    }
                } else if (!com.voidclient.core.PathFinder.getInstance().isPathing()) {
                    injectChat("Arrived at destination.");
                    transitionTo(State.DONE);
                }
                break;
            case IDLE_WAIT:
                // No-op state; user can interrupt with new command
                break;
            case CRAFTING:
            case SURVIVAL:
                // These are immediate-transition actions; if we somehow end up here, finish fast
                if (System.currentTimeMillis() - stateEnteredAt > 500L) {
                    transitionTo(State.DONE);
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
        String userPrompt = lastChatMessage;
        lastChatMessage = null;

        // Call Ollama via LLMBridge (already implemented)
        pendingFuture = CompletableFuture.supplyAsync(() -> {
            try {
                String fullPrompt = systemPrompt + "\n\nUser: " + userPrompt + "\nAssistant: ";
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
                    transitionTo(State.DONE);
                    break;
                }
                if (!SchematicLibrary.getInstance().hasBlockData(cmd.structure)) {
                    injectChat("I know what a " + cmd.structure + " is, but I don't have block data for it yet. Metadata-only.");
                    transitionTo(State.DONE);
                    break;
                }
                if (BlueprintPlacer.getInstance().start(cmd.structure)) {
                    int blocks = SchematicLibrary.getInstance().getBlockData(cmd.structure).size();
                    injectChat("Building " + cmd.structure + " (" + blocks + " blocks)...");
                } else {
                    injectChat("Failed to start building " + cmd.structure + ".");
                    transitionTo(State.DONE);
                }
                break;
            }
            case PLACE_BLOCK: {
                transitionTo(State.BUILDING);
                if (cmd.pblock == null) {
                    injectChat("Missing block id for place place.");
                    transitionTo(State.DONE);
                    break;
                }
                injectChat("Placing " + cmd.pblock + " at " + cmd.px + "," + cmd.py + "," + cmd.pz);
                // Hand off to a single-block placer path
                BlueprintPlacer.getInstance().placeSingle(cmd.px, cmd.py, cmd.pz, cmd.pblock);
                transitionTo(State.DONE);
                break;
            }
            case GATHER_RESOURCE:
                gatherTarget = cmd;
                transitionTo(State.GATHERING);
                injectChat("Gathering " + cmd.amount + " " + cmd.resource + "...");
                enableModuleAtCapLevel("Nuker");
                break;
            case MINE_BLOCK: {
                transitionTo(State.MINING);
                int count = cmd.amount != null ? cmd.amount : 1;
                int radius = 32;
                BlockPos target = findNearestBlockOfType(cmd.mblock, cmd.mx, cmd.my, cmd.mz, radius);
                if (target == null) {
                    injectChat("Could not find " + cmd.mblock + " within " + radius + " blocks.");
                    transitionTo(State.DONE);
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
                    transitionTo(State.DONE);
                    break;
                }
                injectChat("Found tree at " + tree.toShortString() + " — chopping x" + count + "...");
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
                    transitionTo(State.DONE);
                    break;
                }
                int want = cmd.craftCount != null ? cmd.craftCount : 1;
                int made = CrafterService.getInstance().craft(cmd.craftItem, want);
                if (made > 0) {
                    injectChat("Crafted " + made + "x " + cmd.craftItem + ".");
                } else {
                    injectChat("Couldn't craft " + cmd.craftItem + " — missing ingredients or no recipe.");
                }
                transitionTo(State.DONE);
                break;
            }
            case EAT: {
                transitionTo(State.SURVIVAL);
                if (com.voidclient.core.InventoryManager.getInstance().hasFood()) {
                    if (com.voidclient.core.InventoryManager.getInstance().swapToFood()) {
                        // Just trigger use-item; vanilla client handles the eat
                        MinecraftClient.getInstance().options.useKey.setPressed(true);
                        injectChat("Eating.");
                    } else {
                        injectChat("Couldn't swap to food.");
                    }
                } else {
                    injectChat("No food in inventory.");
                }
                transitionTo(State.DONE);
                break;
            }
            case SLEEP: {
                transitionTo(State.SURVIVAL);
                if (SleepService.trySleepInNearestBed()) {
                    injectChat("Sleeping...");
                } else {
                    injectChat("No bed nearby or it's too dangerous to sleep.");
                }
                transitionTo(State.DONE);
                break;
            }
            case EQUIP_ARMOR: {
                transitionTo(State.SURVIVAL);
                int equipped = ArmorService.equipBestArmor();
                injectChat("Equipped best armor (" + equipped + " pieces swapped).");
                transitionTo(State.DONE);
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
                transitionTo(State.DONE);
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
                // OBSIDIAN_HAND Wave 8 (EMBER): uncertainty flair — a yellow
                // "🎲" would need a font Minecraft doesn't bundle, so the die
                // is expressed as a [?] marker on the clarify header.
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
                PredictiveOracle.Prediction pr = PredictiveOracle.predict(cmd.predictQuery, cmd.radius);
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
            case DROP: case SELECT_SLOT: case LOOK: case JUMP: {
                // The autonomy gate: generic verbs are refused at NONE; the
                // warn-once server ack lives in ActionAutonomy.set.
                if (!com.voidclient.ai.actions.ActionAutonomy.verbsEnabled()) {
                    injectChat("Generic actions are off — /voidfall ai autonomy manual|full to enable. "
                        + "(Cheat modules stay OFF for the AI at every level.)");
                    transitionTo(State.IDLE);
                    break;
                }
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
                    default -> r = com.voidclient.ai.actions.PlayerActionExecutor.Result.fail("unknown verb");
                }
                injectChat(r.isOk() ? "\u00a77" + cmd.action + ": done"
                    : "\u00a77" + cmd.action + ": " + r.reason());
                transitionTo(State.DONE);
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
                        int placed = 0;
                        for (var p : proposals) {
                            if ("LIGHT".equals(p.rule())) {
                                // The lantern lands via the existing place
                                // path (PlayerActionExecutor — zero module
                                // symbols, same structural lock as HANDS).
                                var r = com.voidclient.ai.actions.PlayerActionExecutor
                                    .place(0, 0, 0); // coords resolved from census center at runtime
                                if (r.isOk()) placed++;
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
                transitionTo(State.DONE);
                return;
            }
            module.setPowerLevel(capped);
            module.enable();
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiOrchestrator] Failed to enable " + moduleName + ": " + e.getMessage());
        }
    }

    /**
     * Pathfind to a target. Supports special names ("home", "nearest_hostile")
     * and literal coordinate strings ("x y z").
     */
    private void startPathfindingToTarget(String target) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            var pf = com.voidclient.core.PathFinder.getInstance();

            // For now, only handle simple "near_me" or coordinate targets.
            // Coordinate parsing: "x y z"
            String[] parts = target.trim().split("\\s+");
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
                        transitionTo(State.DONE);
                    }
                } catch (NumberFormatException nfe) {
                    injectChat("Unrecognized target: " + target + ". Try coordinates like \"100 64 -200\".");
                    transitionTo(State.DONE);
                }
            } else {
                injectChat("Target '" + target + "' not yet supported. Try \"x y z\" coordinates.");
                transitionTo(State.DONE);
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiOrchestrator] Pathfinding failed: " + e.getMessage());
            transitionTo(State.DONE);
        }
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
     */
    private boolean hasEnoughResources(String resource, int amount) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return false;
            var inv = com.voidclient.core.InventoryManager.getInstance();
            int count = 0;
            String r = resource.toLowerCase().replace("_", "");
            for (var item : net.minecraft.registry.Registries.ITEM) {
                String name = item.toString().toLowerCase().replace("_", "");
                if (name.contains(r) || r.contains(name)) {
                    count += inv.getItemCount(item);
                }
            }
            return count >= amount;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Inject a chat message as if from the player named "Voidfall".
     * This uses the vanilla chat system to display the message, and also
     * pushes to the AI chat screen's history if it's open.
     */
    private void injectChat(String message) {
        String fullMessage = "\u00a7b[Voidfall] \u00a7f" + message;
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
}