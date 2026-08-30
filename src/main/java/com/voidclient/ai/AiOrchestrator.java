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
                injectChat(cmd.question);
                break;
            case NO_OP:
                injectChat(cmd.reason != null ? cmd.reason : "I can't do that.");
                transitionTo(State.IDLE);
                break;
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
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            return mc != null && !mc.isInSingleplayer();
        } catch (Exception e) {
            return false;
        }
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
     * Build the system prompt for the LLM. Includes action vocabulary,
     * available schematics, and player state.
     */
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Voidfall, a Minecraft mod assistant. ");
        sb.append("The user gives natural-language commands; you respond with JSON only.\n\n");
        sb.append("=== ACTIONS ===\n");
        sb.append("- {\"action\":\"PLAN\",\"steps\":[<sub-action-json>, ...]} — chain multiple actions to complete a multi-step goal\n");
        sb.append("- {\"action\":\"BUILD_STRUCTURE\",\"structure\":\"<name>\",\"position\":\"here|near_me\"}\n");
        sb.append("- {\"action\":\"PLACE_BLOCK\",\"px\":<x>,\"py\":<y>,\"pz\":<z>,\"pblock\":\"<block_id>\"}\n");
        sb.append("- {\"action\":\"GATHER_RESOURCE\",\"resource\":\"<name>\",\"amount\":<n>}\n");
        sb.append("- {\"action\":\"MINE_BLOCK\",\"mblock\":\"<block_id>\",\"amount\":<n>,\"mx\":<x>,\"my\":<y>,\"mz\":<z>} — (x/y/z optional)\n");
        sb.append("- {\"action\":\"MINE_TREE\",\"mtreeRadius\":<n>,\"mtreeCount\":<n>} — chop nearest trees via VeinMiner\n");
        sb.append("- {\"action\":\"COLLECT_DROPS\"}\n");
        sb.append("- {\"action\":\"CRAFT\",\"craftItem\":\"<item_id>\",\"craftCount\":<n>}\n");
        sb.append("- {\"action\":\"EAT\"}\n");
        sb.append("- {\"action\":\"SLEEP\"}\n");
        sb.append("- {\"action\":\"EQUIP_ARMOR\"}\n");
        sb.append("- {\"action\":\"PATHFIND_TO\",\"target\":\"<x> <y> <z>\"} — three space-separated numbers\n");
        sb.append("- {\"action\":\"FOLLOW_PLAYER\",\"target\":\"<player_name>\"}\n");
        sb.append("- {\"action\":\"ENGAGE_TARGET\",\"target\":\"<name_or_type>\"}\n");
        sb.append("- {\"action\":\"GUARD_AREA\",\"radius\":<n>}\n");
        sb.append("- {\"action\":\"FISH\"}\n");
        sb.append("- {\"action\":\"BREED_ANIMALS\"}\n");
        sb.append("- {\"action\":\"ASK_CLARIFY\",\"question\":\"<text>\"}\n");
        sb.append("- {\"action\":\"NO_OP\",\"reason\":\"<text>\"}\n\n");
        sb.append("=== STRUCTURES (shipped with block data) ===\n");
        sb.append("shelters: small_house, medium_house, large_house, cottage, castle, manor, fort, starter_shelter, village_house\n");
        sb.append("defensive: wall, watchtower, gate, drawbridge, bunker\n");
        sb.append("functional: farm_wheat, farm_carrot, farm_potato, farm_sugar_cane, farm_compound, mining_outpost, mob_farm, enchanting_room\n");
        sb.append("storage: large_chest_room, library\n");
        sb.append("decoration: bridge_long\n\n");
        sb.append("=== CRAFTABLE ITEMS ===\n");
        sb.append("oak_planks, spruce_planks, stick, crafting_table, furnace, chest, bookshelf, ladder, ");
        sb.append("oak_door, oak_stairs, oak_slab, torch, cobblestone, stone, glass, shears, bucket\n\n");
        sb.append("=== RULES ===\n");
        sb.append("- Respond with ONLY the JSON object. No prose, no markdown, no explanation.\n");
        sb.append("- For complex multi-step goals, use PLAN with a `steps` array. ");
        sb.append("Example: 'build a simple house' → PLAN of [MINE_TREE, CRAFT oak_planks, BUILD_STRUCTURE small_house].\n");
        sb.append("- Coordinates are world coords. MINE_BLOCK/PATHFIND_TO without coords uses player position.\n");
        sb.append("- If you don't understand, return ASK_CLARIFY.\n");
        sb.append("- If the request is impossible or unsafe, return NO_OP.\n");
        sb.append("- You never move, place blocks, or act directly. Each action goes through the module system.\n");
        sb.append("- Never include explanation text. JSON only.");
        return sb.toString();
    }
}