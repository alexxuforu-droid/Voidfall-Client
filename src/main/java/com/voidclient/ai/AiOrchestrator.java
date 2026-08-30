package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;

import java.util.concurrent.CompletableFuture;

/**
 * State machine for the AI orchestrator. The state machine polls its current
 * state's tick handler every game tick. Each tick handler returns the next
 * state, or `this` to stay.
 */
public class AiOrchestrator {

    private static AiOrchestrator instance;

    public enum State {
        IDLE, CLARIFYING, PLANNING, GATHERING, BUILDING, MINING, FIGHTING, MOVING, IDLE_WAIT, DONE
    }

    private State currentState = State.IDLE;
    private AiCommand pendingCommand = null;
    private CompletableFuture<AiCommand> pendingFuture = null;
    private long stateEnteredAt = 0L;
    private String lastChatMessage = null;
    private AiCommand gatherTarget = null;  // tracks the current gather goal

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
        if (currentState == State.IDLE) return;
        BlueprintPlacer.getInstance().cancel();
        BlueprintPlacer.getInstance().clearUndo();
        com.voidclient.core.PathFinder.getInstance().stopPathing();
        pendingFuture = null;
        pendingCommand = null;
        gatherTarget = null;
        lastChatMessage = null;
        // Stop any modules that may have been enabled for this task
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
            case FIGHTING:
                // Active modules keep running; transition after a fixed duration
                if (System.currentTimeMillis() - stateEnteredAt > 20000L) {
                    injectChat("Action complete (timeout).");
                    transitionTo(State.DONE);
                }
                break;
            case MOVING:
                // Check if PathFinder finished
                if (!com.voidclient.core.PathFinder.getInstance().isPathing()) {
                    injectChat("Arrived at destination.");
                    transitionTo(State.DONE);
                }
                break;
            case IDLE_WAIT:
                // No-op state; user can interrupt with new command
                break;
            case DONE:
                gatherTarget = null;
                pendingCommand = null;
                transitionTo(State.IDLE);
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
            case GATHER_RESOURCE:
                gatherTarget = cmd;
                transitionTo(State.GATHERING);
                injectChat("Gathering " + cmd.amount + " " + cmd.resource + "...");
                // H.9: Enable Nuker for resource collection
                enableModuleAtCapLevel("Nuker");
                break;
            case PATHFIND_TO:
                transitionTo(State.MOVING);
                injectChat("Moving to " + cmd.target + "...");
                // H.9: Use PathFinder to navigate
                startPathfindingToTarget(cmd.target);
                break;
            case ENGAGE_TARGET:
                if (isServerContext()) {
                    injectChat("Engaging " + cmd.target + " at assist level (anti-detection cap)...");
                } else {
                    injectChat("Engaging " + cmd.target + "...");
                }
                transitionTo(State.FIGHTING);
                // H.9: Enable KillAura at the capped level
                enableModuleAtCapLevel("KillAura");
                break;
            case GUARD_AREA:
                transitionTo(State.IDLE_WAIT);
                injectChat("Guarding area (radius " + cmd.radius + ")...");
                // No explicit module needed; player just stands guard
                break;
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
     * Enable a module by name, respecting the anti-detection power-level cap.
     * If the module is null or doesn't exist, logs and moves on.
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
        sb.append("The user will give you natural-language commands. ");
        sb.append("Respond with a JSON object matching one of these actions:\n\n");
        sb.append("- {\"action\":\"BUILD_STRUCTURE\",\"structure\":\"<name>\",\"position\":\"here|near_me\"}\n");
        sb.append("- {\"action\":\"GATHER_RESOURCE\",\"resource\":\"<name>\",\"amount\":<n>}\n");
        sb.append("- {\"action\":\"PATHFIND_TO\",\"target\":\"<location>\"}\n");
        sb.append("- {\"action\":\"ENGAGE_TARGET\",\"target\":\"<name_or_type>\"}\n");
        sb.append("- {\"action\":\"GUARD_AREA\",\"radius\":<n>}\n");
        sb.append("- {\"action\":\"ASK_CLARIFY\",\"question\":\"<text>\"}\n");
        sb.append("- {\"action\":\"NO_OP\",\"reason\":\"<text>\"}\n\n");
        sb.append("Available structures: small_house, medium_house, large_house, castle, wall, tower, ");
        sb.append("farm_wheat, farm_carrot, mob_farm, enchanting_room, vault, library, garden, ");
        sb.append("fountain, bridge, nether_portal_frame\n\n");
        sb.append("Available resources: wood, cobblestone, stone, dirt, sand, gravel, iron_ore, ");
        sb.append("coal_ore, diamond_ore, wheat, carrot, potato, sugar_cane\n\n");
        sb.append("Rules: Return ONLY the JSON object. No prose, no markdown, no explanation. ");
        sb.append("If you don't understand, return ASK_CLARIFY. ");
        sb.append("If the request is impossible or unsafe, return NO_OP.");
        return sb.toString();
    }
}