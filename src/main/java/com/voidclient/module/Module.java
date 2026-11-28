package com.voidclient.module;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

public abstract class Module {
    
    protected MinecraftClient client;
    protected ClientPlayerEntity player;
    
    private String name;
    private String description;
    private ModuleCategory category;
    private boolean enabled;
    private boolean paused;
    private int powerLevel = 3; // 0=off, 1=assist, 2=semi-auto, 3=current, 4=strong, 5=godlike
    
    protected int tickDelay;
    protected int tickCounter;
    
    // Per-module configurable settings
    private final List<ModuleSetting> settings = new ArrayList<>();
    
    // Module dependencies
    private final List<ModuleDependency> dependencies = new ArrayList<>();
    private boolean dependenciesMet = true;
    private String failedDependencyDesc = "";
    private boolean autoDisabledByDeps = false;
    
    // State machine support — S1 auto-detect
    private String state = "DISABLED";
    private com.voidclient.ai.ModuleStateMachine.StateMachine stateMachine;
    private Map<String, Object> lastContext = new HashMap<>();

    public String getState() {
        return state;
    }

    public void setState(String state) {
        String prev = this.state;
        this.state = state;
        // S4: Log every transition
        if (!prev.equals(state)) {
            com.voidclient.VoidClientMod.LOGGER.info("[" + name + "] " + prev + " \u2192 " + state);
        }
    }

    public com.voidclient.ai.ModuleStateMachine.StateMachine getStateMachine() { return stateMachine; }
    public Map<String, Object> getLastContext() { return java.util.Collections.unmodifiableMap(lastContext); }
    
    public Module(String name, String description, ModuleCategory category) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = false;
        this.paused = false;
        this.tickDelay = 1;
        this.tickCounter = 0;
        
        client = MinecraftClient.getInstance();

        // S1: Auto-detect state machine type
        try {
            this.stateMachine = com.voidclient.ai.ModuleStateMachine.getInstance().getStateMachineForModule(name);
            if (this.stateMachine != null) {
                // Initialize to initial state
                for (var entry : this.stateMachine.getStates().entrySet()) {
                    if (entry.getValue().type == com.voidclient.ai.ModuleStateMachine.StateType.INITIAL) {
                        this.state = entry.getKey();
                        break;
                    }
                }
            }
        } catch (Exception ignored) {}

        // Subclasses add their settings and dependencies
        registerSettings();
        registerDependencies();
    }
    
    /** Override in subclasses to add configurable settings */
    protected void registerSettings() {}
    
    /** Call from registerSettings() to add a setting */
    protected void addSetting(ModuleSetting setting) {
        settings.add(setting);
    }
    
    /** Override in subclasses to declare dependencies */
    protected void registerDependencies() {}
    
    /** Call from registerDependencies() to add a dependency */
    protected void addDependency(ModuleDependency dep) {
        dependencies.add(dep);
    }
    
    /** Check all dependencies and return true if all are met */
    public boolean checkDependencies() {
        if (dependencies.isEmpty()) {
            dependenciesMet = true;
            return true;
        }
        
        for (ModuleDependency dep : dependencies) {
            if (!dep.isMet(this)) {
                dependenciesMet = false;
                failedDependencyDesc = dep.getDescription();
                return false;
            }
        }
        dependenciesMet = true;
        failedDependencyDesc = "";
        return true;
    }
    
    /** Get whether all dependencies are currently met */
    public boolean areDependenciesMet() { return dependenciesMet; }
    
    /** Get the description of the first failed dependency */
    public String getFailedDependencyDesc() { return failedDependencyDesc; }
    
    /** Get all dependencies */
    public List<ModuleDependency> getDependencies() {
        return Collections.unmodifiableList(dependencies);
    }
    
    /** Check if this module has any dependencies */
    public boolean hasDependencies() { return !dependencies.isEmpty(); }
    
    /** Was this module auto-disabled due to unmet dependencies? */
    public boolean wasAutoDisabledByDeps() { return autoDisabledByDeps; }
    
    /** Get a setting by ID */
    public ModuleSetting getSetting(String id) {
        return settings.stream().filter(s -> s.getId().equals(id)).findFirst().orElse(null);
    }
    
    /** Get all settings */
    public List<ModuleSetting> getSettings() {
        return Collections.unmodifiableList(settings);
    }
    
    /** Check if this module has any settings */
    public boolean hasSettings() {
        return !settings.isEmpty();
    }
    
    /** Convenience: get a toggle setting value */
    public boolean getToggle(String id) {
        ModuleSetting s = getSetting(id);
        return s != null && s.getToggle();
    }
    
    /** Convenience: get a slider setting value */
    public float getSlider(String id) {
        ModuleSetting s = getSetting(id);
        return s != null ? s.getSlider() : 0;
    }
    
    /** Convenience: get a number setting value */
    public int getNumber(String id) {
        ModuleSetting s = getSetting(id);
        return s != null ? s.getNumber() : 0;
    }
    
    /** Convenience: get a dropdown setting value */
    public String getDropdown(String id) {
        ModuleSetting s = getSetting(id);
        return s != null ? s.getDropdownValue() : "";
    }
    
    /** Convenience: get a text setting value */
    public String getString(String id) {
        ModuleSetting s = getSetting(id);
        return s != null ? s.getTextValue() : "";
    }
    
    // Lifecycle methods
    public abstract void onEnable();
    public abstract void onDisable();
    public abstract void onTick();

    /**
     * 7.0.0 P0.6 (S2 fix): safety-critical modules override this to true and
     * get a FIXED 1-tick cadence — the base-class adaptive throttle counts
     * module-ticks, not game-ticks, which corrupts every cooldown inside the
     * module (a "4 tick" totem check at a 5-tick throttle actually runs every
     * 20 game ticks). NoFall/AutoTotem/AutoHeal/AutoEat/CombatGuard-consumers
     * must never be throttled: missing the lethal tick is the whole failure.
     * The dependency check (20 game ticks) still applies; only the cadence
     * throttle is bypassed.
     */
    protected boolean tickEveryTick() { return false; }

    // Called every game tick
    public void tick() {
        if (!enabled || paused) return;

        player = client.player;
        if (player == null) return;

        // Check dependencies every 20 ticks (1 second)
        if (tickCounter % 20 == 0 && !dependencies.isEmpty()) {
            if (!checkDependencies()) {
                // Auto-disable with warning
                autoDisabledByDeps = true;
                disable();
                var p = client.player;
                if (p != null) {
                    p.sendMessage(
                        net.minecraft.text.Text.of("\u00a7c[Void] " + name + " auto-disabled: " + failedDependencyDesc),
                        false
                    );
                }
                VoidClientMod.LOGGER.warn(name + " auto-disabled: " + failedDependencyDesc);
                return;
            }
            autoDisabledByDeps = false;
        }

        tickCounter++;
        if (!tickEveryTick()) {
            if (tickCounter < tickDelay) return;
            tickCounter = 0;
        }
        
        // Adaptive timing wired from AIDecisionEngine (Sprint 2.10) — roadmap fix
        // Use engine's per-module optimal delay as base, then apply human-like variance
        VoidConfig config = VoidConfig.getInstance();
        try {
            int adaptiveMs = com.voidclient.ai.AIDecisionEngine.getInstance().getAdaptiveDelay(name);
            int adaptiveTicks = Math.max(1, adaptiveMs / 50);
            if (config.automation.humanLikeTiming) {
                int minTicks = Math.max(1, config.automation.minDelay / 50);
                int maxTicks = Math.max(minTicks + 1, config.automation.maxDelay / 50);
                // Blend: 50% adaptive, 50% human variance for natural but responsive timing
                int humanTicks = minTicks + (int) (Math.random() * (maxTicks - minTicks));
                tickDelay = (adaptiveTicks + humanTicks) / 2;
                tickDelay = Math.max(1, Math.min(10, tickDelay)); // clamp 1-10 ticks
            } else {
                tickDelay = adaptiveTicks;
            }
        } catch (Exception ignored) {
            // Fallback to old behavior if engine not ready
            if (config.automation.humanLikeTiming) {
                int minTicks = Math.max(1, config.automation.minDelay / 50);
                int maxTicks = Math.max(minTicks + 1, config.automation.maxDelay / 50);
                tickDelay = minTicks + (int) (Math.random() * (maxTicks - minTicks));
            } else {
                tickDelay = 1;
            }
        }
        
        // S2: Populate context map each tick from live game state
        lastContext = buildStateContext();

        // S3: Fire transitions automatically before onTick based on context
        try {
            if (stateMachine != null && enabled) {
                String event = inferEventFromContext(lastContext, state);
                if (event != null) {
                    String next = stateMachine.getNextState(state, event, lastContext);
                    if (next != null && !next.equals(state)) {
                        String prev = state;
                        setState(next);
                        // S4 already logged in setState
                        VoidClientMod.LOGGER.info("[" + name + "] auto-transition: " + prev + " -> " + next + " (" + event + ") ctx=" + lastContext);
                    }
                }
                // S5: Recovery path — if ERROR, auto-trigger ErrorRecovery
                if ("ERROR".equals(state)) {
                    try {
                        var recovery = com.voidclient.ai.ErrorRecovery.getInstance();
                        boolean recovered = recovery.attemptRecovery(name, this);
                        if (recovered) {
                            String next = stateMachine.getNextState(state, "startRecovery", lastContext);
                            if (next != null) setState(next);
                        }
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("State machine tick failed for " + name, e);
        }

        try {
            onTick();
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Module tick failed: " + name, e);
            // S5: Transition to ERROR on crash
            if (stateMachine != null) {
                String errNext = stateMachine.getNextState(state, "onError", lastContext);
                if (errNext != null) setState(errNext);
                else setState("ERROR");
            }
        }

        // S3: Fire transitions after onTick as well (post-action checks)
        try {
            if (stateMachine != null && enabled) {
                Map<String, Object> postContext = buildStateContext();
                String postEvent = inferEventFromContext(postContext, state);
                if (postEvent != null) {
                    String next = stateMachine.getNextState(state, postEvent, postContext);
                    if (next != null && !next.equals(state)) {
                        String prev = state;
                        setState(next);
                        VoidClientMod.LOGGER.info("[" + name + "] post-tick transition: " + prev + " -> " + next + " (" + postEvent + ")");
                    }
                }
                lastContext = postContext;
            }
        } catch (Exception ignored) {}
    }
    
    // S6: Per-category context builders
    private Map<String, Object> buildStateContext() {
        Map<String, Object> ctx = new HashMap<>();
        try {
            var mc = client;
            var player = mc.player;
            var world = mc.world;
            if (player == null || world == null) {
                ctx.put("hasTarget", false);
                ctx.put("atTarget", false);
                ctx.put("inventoryFull", false);
                ctx.put("lowHealth", false);
                ctx.put("inRange", false);
                ctx.put("pathBlocked", false);
                ctx.put("toolBroken", false);
                ctx.put("hasTargets", false);
                ctx.put("hasPath", false);
                return ctx;
            }
            String cat = category != null ? category.name().toLowerCase() : "generic";
            // Common
            ctx.put("hasTarget", hasTarget());
            ctx.put("atTarget", atTarget());
            ctx.put("inRange", inRange());
            ctx.put("pathBlocked", isPathBlocked());
            ctx.put("inventoryFull", isInventoryFull());
            ctx.put("lowHealth", player.getHealth() < 6);
            ctx.put("toolBroken", isToolBroken());
            ctx.put("hasTargets", hasTargets());
            ctx.put("hasPath", !isPathBlocked());
            ctx.put("healed", player.getHealth() > 16);
            ctx.put("safeDistance", isSafeDistance());

            if (cat.contains("mining")) {
                ctx.put("hasTargets", hasMiningTargets());
                ctx.put("blockMined", wasBlockMined());
                ctx.put("depositDone", isDepositDone());
                ctx.put("noStorageSpace", isNoStorage());
                ctx.put("storageAvailable", !isNoStorage());
            } else if (cat.contains("combat")) {
                ctx.put("targetDead", isTargetDead());
                ctx.put("lootDone", isLootDone());
                ctx.put("inRange", inRange());
                ctx.put("hasTarget", hasTarget());
            } else if (cat.contains("farm") || cat.contains("breed")) {
                ctx.put("cropsReady", areCropsReady());
                ctx.put("harvestDone", isHarvestDone());
                ctx.put("replantDone", isReplantDone());
                ctx.put("growthTimeElapsed", isGrowthElapsed());
            }
            // S7: Sub-state tracking for MOVING_TO_TARGET
            if ("MOVING_TO_TARGET".equals(state)) {
                ctx.put("subState", getMovingSubState());
            }
        } catch (Exception e) {
            // Fallback: minimal context
            ctx.put("hasTarget", false);
        }
        return ctx;
    }

    private String inferEventFromContext(Map<String, Object> ctx, String currentState) {
        // Map context to event name for state machine
        if ("IDLE".equals(currentState) || "DISABLED".equals(currentState) || "SCANNING".equals(currentState) || "SCANNING_TARGETS".equals(currentState) || "SCANNING_CROPS".equals(currentState)) {
            if (Boolean.TRUE.equals(ctx.get("hasTarget")) || Boolean.TRUE.equals(ctx.get("hasTargets"))) {
                if ("SCANNING".equals(currentState)) return "targetFound";
                if ("SCANNING_TARGETS".equals(currentState)) return "targetAcquired";
                if ("SCANNING_CROPS".equals(currentState) && Boolean.TRUE.equals(ctx.get("cropsReady"))) return "cropsReady";
                return "startMining";
            }
            if (Boolean.TRUE.equals(ctx.get("pathBlocked"))) return "pathBlocked";
            if (Boolean.TRUE.equals(ctx.get("cropsReady"))) return "cropsReady";
        }
        if ("MOVING_TO_TARGET".equals(currentState)) {
            if (Boolean.TRUE.equals(ctx.get("atTarget"))) return "reachedTarget";
            if (Boolean.TRUE.equals(ctx.get("pathBlocked"))) return "pathBlocked";
        }
        if ("MINING".equals(currentState) || "HARVESTING".equals(currentState)) {
            if (Boolean.TRUE.equals(ctx.get("inventoryFull"))) return "inventoryFull";
            if (Boolean.TRUE.equals(ctx.get("toolBroken"))) return "toolBroken";
            if (Boolean.TRUE.equals(ctx.get("blockMined"))) return "blockMined";
            if (Boolean.TRUE.equals(ctx.get("harvestDone"))) return "harvestDone";
        }
        if ("ENGAGING".equals(currentState) && Boolean.TRUE.equals(ctx.get("inRange"))) return "inRange";
        if ("ATTACKING".equals(currentState)) {
            if (Boolean.TRUE.equals(ctx.get("lowHealth"))) return "lowHealth";
            if (Boolean.TRUE.equals(ctx.get("targetDead"))) return "targetDead";
        }
        if ("RETREATING".equals(currentState) && Boolean.TRUE.equals(ctx.get("safeDistance"))) return "safeDistance";
        if ("HEALING".equals(currentState) && Boolean.TRUE.equals(ctx.get("healed"))) return "healed";
        if ("LOOTING".equals(currentState) && Boolean.TRUE.equals(ctx.get("lootDone"))) return "lootComplete";
        if ("DEPOSITING".equals(currentState) && Boolean.TRUE.equals(ctx.get("depositDone"))) return "depositComplete";
        if ("REPLANTING".equals(currentState) && Boolean.TRUE.equals(ctx.get("replantDone"))) return "replantDone";
        if ("WAITING_GROWTH".equals(currentState) && Boolean.TRUE.equals(ctx.get("growthTimeElapsed"))) return "growthComplete";
        return null;
    }

    // Context helper stubs — override in subclasses for precise behavior, defaults use heuristics
    protected boolean hasTarget() { return false; }
    protected boolean hasTargets() { return false; }
    protected boolean hasMiningTargets() { return false; }
    protected boolean atTarget() { return false; }
    protected boolean inRange() { return false; }
    protected boolean isPathBlocked() { return false; }
    protected boolean isInventoryFull() {
        try {
            var inv = client.player.getInventory();
            int full = 0;
            for (int i=0;i<inv.size();i++) if (!inv.getStack(i).isEmpty()) full++;
            return full * 100 / inv.size() > 90;
        } catch (Exception e) { return false; }
    }
    protected boolean isToolBroken() {
        try {
            var stack = client.player.getMainHandStack();
            return stack.isDamageable() && stack.getDamage() >= stack.getMaxDamage() - 5;
        } catch (Exception e) { return false; }
    }
    protected boolean wasBlockMined() { return false; }
    protected boolean isDepositDone() { return false; }
    protected boolean isNoStorage() { return false; }
    protected boolean isTargetDead() { return false; }
    protected boolean isLootDone() { return false; }
    protected boolean isSafeDistance() {
        try {
            var target = com.voidclient.core.WorldScanner.getInstance().findNearestHostile(client.player.getBlockPos(), 16);
            return target == null || !client.player.getBlockPos().isWithinDistance(target.getBlockPos(), 8);
        } catch (Exception e) { return true; }
    }
    protected boolean areCropsReady() { return false; }
    protected boolean isHarvestDone() { return false; }
    protected boolean isReplantDone() { return false; }
    protected boolean isGrowthElapsed() { return false; }
    protected String getMovingSubState() {
        // S7: PATHFINDING, FOLLOWING_PATH, STUCK_RECOVERY
        if (isPathBlocked()) return "STUCK_RECOVERY";
        if (!atTarget()) return "FOLLOWING_PATH";
        return "PATHFINDING";
    }

    // Enable/Disable
    public void enable() {
        if (!enabled) {
            // Check dependencies before enabling
            if (!dependencies.isEmpty() && !checkDependencies()) {
                autoDisabledByDeps = true;
                var p = client.player;
                if (p != null) {
                    p.sendMessage(
                        net.minecraft.text.Text.of("\u00a7c[Void] Cannot enable " + name + ": " + failedDependencyDesc),
                        false
                    );
                }
                VoidClientMod.LOGGER.warn("Cannot enable " + name + ": " + failedDependencyDesc);
                return;
            }
            autoDisabledByDeps = false;
            enabled = true;
            onEnable();
            VoidClientMod.LOGGER.info("Module enabled: " + name);
            // GLASS_MARROW Vein 6 (RIBBON): anonymous feature counter.
            com.voidclient.telemetry.Telemetry.count("module_enabled");
            // OBSIDIAN_HAND Wave 3 (ECHO): play the module-on blip.
            try {
                com.voidclient.ui.sound.SoundManager.getInstance().playModuleOn();
            } catch (Throwable ignored) {}
        }
    }

    public void disable() {
        if (enabled) {
            enabled = false;
            onDisable();
            VoidClientMod.LOGGER.info("Module disabled: " + name);
            // OBSIDIAN_HAND Wave 3 (ECHO): play the module-off blip.
            try {
                com.voidclient.ui.sound.SoundManager.getInstance().playModuleOff();
            } catch (Throwable ignored) {}
        }
    }
    
    public void toggle() {
        if (enabled) {
            disable();
        } else {
            enable();
        }
    }
    
    // Pause/Resume
    public void pause() {
        paused = true;
    }
    
    public void resume() {
        paused = false;
    }
    
    public void togglePause() {
        paused = !paused;
    }
    
    // Getters
    public String getName() {
        return name;
    }
    
    public String getDescription() {
        return description;
    }
    
    public ModuleCategory getCategory() {
        return category;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public boolean isPaused() {
        return paused;
    }

    /**
     * Get the configured power level (0-5). 0=off, 1=assist, 2=semi-auto,
     * 3=current (default), 4=strong, 5=godlike. May be capped lower by
     * anti-detection on multiplayer servers.
     */
    public int getPowerLevel() {
        return powerLevel;
    }

    public void setPowerLevel(int level) {
        this.powerLevel = Math.max(0, Math.min(5, level));
    }

    /**
     * Get the effective power level after applying anti-detection caps.
     * On multiplayer servers with anti-detection enabled, level is capped at 1.
     * GLASS_MARROW Vein 7 (WELD): delegates to SafetyContext — the single
     * source of truth shared with the orchestrator and HumanLikeMovement.
     */
    public int getEffectivePowerLevel() {
        return com.voidclient.core.SafetyContext.capPowerLevel(powerLevel);
    }

    // ==================== 5.1.0 VOIDFORGE: POWER SCALING ====================

    /**
     * The power ladder — one shared curve so every module scales the same
     * way. P0 = dormant (2x weaker than base), P1 = base, P3 = 2x, P5 = 5x.
     * Modules call this with their base value and a floor.
     */
    public int powerScale(int base, int floor) {
        int p = Math.max(0, Math.min(5, getEffectivePowerLevel()));
        int scaled = switch (p) {
            case 0 -> base / 2;
            case 1 -> base;
            case 2 -> (int) (base * 1.5);
            case 3 -> base * 2;
            case 4 -> base * 3;
            default -> base * 5;
        };
        return Math.max(floor, scaled);
    }

    /** Float variant of the ladder (for ranges, reductions, multipliers). */
    public float powerScaleF(float base, float floor) {
        int p = Math.max(0, Math.min(5, getEffectivePowerLevel()));
        float scaled = switch (p) {
            case 0 -> base * 0.5f;
            case 1 -> base;
            case 2 -> base * 1.5f;
            case 3 -> base * 2.0f;
            case 4 -> base * 3.0f;
            default -> base * 5.0f;
        };
        return Math.max(floor, scaled);
    }

    /**
     * Interval variant of the ladder — for cooldowns/check-intervals where
     * higher power means reacting FASTER, so the multiplier DIVIDES the
     * configured interval: P0 = 2x slower, P1 = the setting as configured,
     * P5 = 5x faster. Floor of 2 ticks so no power level can spin a module
     * every tick off a tiny configured interval. One shared curve so the
     * 7.0.0 inverted-ladder bug class (hand-rolled per-module divide
     * tables) cannot return.
     */
    public int powerInterval(int base) {
        float mult = powerScaleF(1.0f, 0.5f);
        return Math.max(2, Math.round(base / mult));
    }

    /** True when this module is running at godlike power (P5). */
    public boolean isGodlike() {
        return getEffectivePowerLevel() >= 5;
    }
    
    // Status string
    public String getStatus() {
        if (!enabled) return "Disabled";
        if (paused) return "Paused";
        return "Running";
    }
}
