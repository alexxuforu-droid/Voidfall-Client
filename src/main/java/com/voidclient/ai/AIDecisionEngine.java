package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.core.*;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;
import com.voidclient.ai.GoalPlanner.GoalPlan;
import com.voidclient.ai.LLMManager;
import com.voidclient.ai.LLMParser;
import com.voidclient.ai.PlayerPredictor;
import com.voidclient.ai.BlockPredictor;
import com.voidclient.ai.YieldPredictor;
import com.voidclient.ai.WeatherPredictor;
import com.voidclient.ai.TickPredictor;

public class AIDecisionEngine {

    private static AIDecisionEngine instance;

    private final PriorityQueue<AIAction> actionQueue = new PriorityQueue<>(Comparator.comparingDouble(a -> -a.score));
    private final Map<String, ModuleContext> moduleContexts = new ConcurrentHashMap<>();
    private final ContextAwareness contextAwareness = new ContextAwareness();
    private final AdaptiveTiming adaptiveTiming = new AdaptiveTiming();
    private final GoalPlanner goalPlanner = GoalPlanner.getInstance();
    private final ResourceTracker resourceTracker = ResourceTracker.getInstance();
    private final EfficiencyAnalyzer efficiencyAnalyzer = EfficiencyAnalyzer.getInstance();
    private final PatternLearner patternLearner = PatternLearner.getInstance();
    private final LLMManager llmManager = LLMManager.getInstance();
    private final PlayerPredictor playerPredictor = PlayerPredictor.getInstance();
    private final BlockPredictor blockPredictor = BlockPredictor.getInstance();
    private final YieldPredictor yieldPredictor = YieldPredictor.getInstance();
    private final WeatherPredictor weatherPredictor = WeatherPredictor.getInstance();
    private final TickPredictor tickPredictor = TickPredictor.getInstance();

    private boolean running = false;
    private int tickCounter = 0;
    private int llmRequestCounter = 0;

    // Decision history for learning
    private final Map<String, List<DecisionRecord>> decisionHistory = new ConcurrentHashMap<>();
    // Multi-objective weights (configurable via VoidConfig sliders)
    private volatile double weightMiningEfficiency = 0.5;
    private volatile double weightSafetyMargin = 0.3;
    private volatile double weightInventoryManagement = 0.2;

    public static class DecisionRecord {
        public final String actionDesc;
        public final double score;
        public final boolean outcome;
        public final long timestamp;
        public DecisionRecord(String actionDesc, double score, boolean outcome) {
            this.actionDesc = actionDesc; this.score = score; this.outcome = outcome; this.timestamp = System.currentTimeMillis();
        }
    }

    private AIDecisionEngine() {}

    public static AIDecisionEngine getInstance() {
        if (instance == null) {
            instance = new AIDecisionEngine();
        }
        return instance;
    }

    public void start() {
        running = true;
        VoidClientMod.LOGGER.info("AI Decision Engine V3 started");
    }

    public void stop() {
        running = false;
        actionQueue.clear();
        VoidClientMod.LOGGER.info("AI Decision Engine stopped");
    }

    public void tick() {
        if (!running) return;

        tickCounter++;

        // Phase 4B: Advanced World Prediction — tick all predictors
        playerPredictor.tick();
        blockPredictor.tick();
        yieldPredictor.tick();
        weatherPredictor.tick();
        tickPredictor.tick();

        if (tickCounter % 20 == 0) {
            contextAwareness.update();
            adaptiveTiming.update();
            resourceTracker.update();
        }

        if (tickCounter % 100 == 0) {
            efficiencyAnalyzer.analyze();
            patternLearner.update();
            pruneHistory(); // POLISH: age out old decision records
        }

        // Phase 4A: LLM-Enhanced Decision — async, non-blocking, ~every 20 seconds
        if (tickCounter % 400 == 0) {
            llmRequestCounter++;
            if (llmRequestCounter % 1 == 0) { // Every LLM cycle
                requestLLMDecision();
            }
        }

        // Situational override: emergency bypasses queue
        if (adaptiveTiming.isEmergency()) {
            processEmergency();
            return;
        }

        processActionQueue();
        updateModuleContexts();
    }

    private void processEmergency() {
        // Find highest priority emergency action and execute immediately
        AIAction emergency = null;
        for (AIAction a : actionQueue) {
            if (a.isEmergency) { emergency = a; break; }
        }
        if (emergency != null) {
            actionQueue.remove(emergency);
            try { emergency.execute(); recordDecision(emergency, true); } catch (Exception e) { recordDecision(emergency, false); }
            VoidClientMod.LOGGER.info("[AI EMERGENCY] Executed: " + emergency.description);
        } else {
            // Default emergency: try to heal / retreat
            var ctx = getCurrentContext();
            VoidClientMod.LOGGER.warn("[AI EMERGENCY] No emergency action queued, context=" + ctx);
        }
        processActionQueue();
    }

    private void recordDecision(AIAction action, boolean outcome) {
        decisionHistory.computeIfAbsent(action.module.getName(), k -> new ArrayList<>())
            .add(new DecisionRecord(action.description, action.score, outcome));
        // Adjust future scores: failure decreases weight
        if (!outcome) {
            ModuleContext ctx = moduleContexts.get(action.module.getName());
            if (ctx != null) ctx.efficiencyScore = Math.max(0.1, ctx.efficiencyScore - 0.2);
        }
    }

    private void processActionQueue() {
        int processed = 0;
        while (!actionQueue.isEmpty() && processed < 10) {
            AIAction action = actionQueue.poll();
            if (action != null && action.isValid()) {
                // Cooperative awareness: if target module is busy, delay
                ModuleContext ctx = moduleContexts.get(action.module.getName());
                if (ctx != null && ctx.isBusy) {
                    // Re-queue with slight delay
                    actionQueue.offer(action);
                    break;
                }
                try {
                    // Apply fatigue modeling
                    double fatigue = Math.min(1.0, (System.currentTimeMillis() - action.timestamp) / 120000.0 / 60.0);
                    int delay = adaptiveTiming.getOptimalDelay(action.module.getName(), action.actionType);
                    delay = (int)(delay * (1 + fatigue * 0.5));
                    // Add jitter
                    delay += (int)(new Random().nextGaussian() * delay * 0.15);
                    action.execute();
                    recordDecision(action, true);
                    if (ctx != null) { ctx.successfulActions++; ctx.lastActionTime = System.currentTimeMillis(); ctx.isBusy = true; }
                    processed++;
                } catch (Exception e) {
                    VoidClientMod.LOGGER.error("AI action failed: " + action, e);
                    recordDecision(action, false);
                    if (ctx != null) ctx.failedActions++;
                }
            }
        }
        // P1 TRUTH (1.3): busy flags are no longer cleared wholesale —
        // ModuleContext.update() now derives per-module busy state
        // (action window + paused), so cooperative awareness delays only
        // the module that is genuinely mid-action.
    }

    /** Phase 4A: Request LLM decision asynchronously */
    private void requestLLMDecision() {
        VoidConfig config = VoidClientMod.getInstance().getConfig();
        if (config == null || !config.llmEnabled) return;

        GameContext ctx = getCurrentContext();
        if (ctx == null) return;

        llmManager.requestDecision(ctx).thenAccept(action -> {
            if (action != null && action.isValid()) {
                String moduleName = mapActionToModule(action.action);
                if (moduleName != null) {
                    Runnable runnable = createActionFromLLM(action);
                    if (runnable != null) {
                        requestAction(moduleName, runnable, action.priority,
                                "LLM: " + action.action + " " + action.target + " (" + action.reason + ")",
                                "llm", false);
                        VoidClientMod.LOGGER.info("[LLM] Suggested: " + action.action + " " + action.target + " — " + action.reason);
                    }
                }
            }
        });
    }

    private String mapActionToModule(String action) {
        // P1 TRUTH: through the resolver — "build"/"farm"/"loot" map to
        // service-actions now, and every returned name resolves.
        return switch (action) {
            case "mine" -> "Auto Miner";
            case "build" -> "Auto Bridge";
            case "farm" -> "Auto Tool";
            case "fight" -> "Kill Aura";
            case "move" -> "Goto";
            case "loot" -> "Inventory Sort";
            default -> null;
        };
    }

    private Runnable createActionFromLLM(LLMParser.AIAction action) {
        return () -> {
            try {
                String moduleName = mapActionToModule(action.action);
                if (moduleName == null) return;
                // Resolve once: real module or service-action, never a phantom.
                com.voidclient.core.ModuleNameResolver.Resolved resolved =
                    com.voidclient.core.ModuleNameResolver.resolve(moduleName);
                if (!resolved.exists()) return;
                if (resolved.isModule()) {
                    var mod = resolved.module;
                    if (!mod.isEnabled()) mod.enable();
                } else {
                    switch (resolved.action) {
                        case EAT -> {
                            var inv = com.voidclient.core.InventoryManager.getInstance();
                            if (inv.hasFood() && inv.swapToFood()) {
                                net.minecraft.client.MinecraftClient.getInstance().options.useKey.setPressed(true);
                                // P1 TRUTH: scheduled release — a pressed key
                                // with no release eats forever.
                                com.voidclient.core.TaskScheduler.getInstance().schedule(() ->
                                    net.minecraft.client.MinecraftClient.getInstance().options.useKey.setPressed(false), 40);
                            }
                        }
                        case DEPOSIT, SORT -> {
                            var inv = com.voidclient.core.InventoryManager.getInstance();
                            inv.sortInventory();
                            if (inv.getFreeSlots() < 4) inv.dropJunkItems();
                        }
                        case EQUIP_ARMOR -> ArmorService.equipBestArmor();
                        case FISH -> FishService.getInstance().startFishing();
                        case SMELT -> { /* craft-side; CrafterService handles on CRAFT */ }
                        case COMBAT -> {
                            var m = ModuleManager.getInstance().getModule("Kill Aura");
                            if (m != null && !m.isEnabled()) m.enable();
                        }
                    }
                }
            } catch (Exception e) {
                VoidClientMod.LOGGER.debug("[LLM] Action execution failed: " + e.getMessage());
            }
        };
    }

    private void updateModuleContexts() {
        ModuleManager manager = ModuleManager.getInstance();
        for (Module module : manager.getModules()) {
            if (module.isEnabled()) {
                ModuleContext ctx = moduleContexts.computeIfAbsent(module.getName(), k -> new ModuleContext(module));
                ctx.update();
            }
        }
    }

    /** Request an action with utility scoring */
    public void requestAction(String moduleName, Runnable action, int priority, String description) {
        requestAction(moduleName, action, priority, description, "generic", false);
    }

    public void requestAction(String moduleName, Runnable action, int priority, String description, String actionType, boolean isEmergency) {
        Module module = ModuleManager.getInstance().getModule(moduleName);
        if (module != null && module.isEnabled()) {
            var ctx = getCurrentContext();
            double risk = adaptiveTiming.assessRisk(ctx);
            double baseScore = adaptiveTiming.scoreAction(priority, 0.8, risk, 1.0);
            baseScore /= (1 + risk);
            // Per-module learning: multiply by historical efficiency (0.1-1.0)
            double modEff = getModuleEfficiency(moduleName);
            baseScore *= (0.5 + modEff * 0.5); // 0.5x if failing, 1.0x if perfect
            // Resource scarcity boost
            if (description.toLowerCase().contains("diamond") || description.toLowerCase().contains("mine")) {
                if (ctx.inventoryFullness < 50) baseScore *= 1.5;
            }
            // Multi-objective weighted scoring
            double miningScore = description.toLowerCase().contains("mine") || description.toLowerCase().contains("diamond") ? baseScore : baseScore * 0.5;
            double safetyScore = risk < 1.0 ? baseScore : baseScore * 0.3;
            double invScore = ctx.inventoryFullness > 80 ? baseScore * 0.2 : baseScore;
            double weighted = computeWeightedScore(miningScore, safetyScore, invScore);
            // Apply ModuleContext efficiencyScore as well
            var modCtx = moduleContexts.get(moduleName);
            if (modCtx != null) weighted *= modCtx.efficiencyScore;
            AIAction aiAction = new AIAction(module, action, priority, description, weighted, actionType, isEmergency);
            actionQueue.offer(aiAction);
        }
    }

    private double getRiskForContext() {
        return adaptiveTiming.assessRisk(getCurrentContext());
    }

    public GameContext getCurrentContext() {
        return contextAwareness.getCurrentContext();
    }

    public int getAdaptiveDelay(String moduleName) {
        return adaptiveTiming.getOptimalDelay(moduleName, "generic");
    }

    public int getAdaptiveDelay(String moduleName, String actionType) {
        return adaptiveTiming.getOptimalDelay(moduleName, actionType);
    }

    // Phase 4B: Predictor accessors
    public PlayerPredictor getPlayerPredictor() { return playerPredictor; }
    public BlockPredictor getBlockPredictor() { return blockPredictor; }
    public YieldPredictor getYieldPredictor() { return yieldPredictor; }
    public WeatherPredictor getWeatherPredictor() { return weatherPredictor; }
    public TickPredictor getTickPredictor() { return tickPredictor; }

    public GoalPlan planGoal(String goalDescription) {
        return goalPlanner.plan(goalDescription);
    }

    public void executeGoal(GoalPlan plan) {
        goalPlanner.execute(plan);
    }

    public Map<String, List<DecisionRecord>> getDecisionHistory() { return Collections.unmodifiableMap(decisionHistory); }

    // ==================== POLISH — WEIGHTED SCORING & HISTORY PRUNING ====================

    /** Multi-objective weighted scoring: miningEfficiency vs safety vs inventoryManagement */
    public double computeWeightedScore(double miningScore, double safetyScore, double inventoryScore) {
        return miningScore * weightMiningEfficiency + safetyScore * weightSafetyMargin + inventoryScore * weightInventoryManagement;
    }

    public void setWeights(double mining, double safety, double inventory) {
        double sum = mining + safety + inventory;
        if (sum <= 0) sum = 1;
        this.weightMiningEfficiency = mining / sum;
        this.weightSafetyMargin = safety / sum;
        this.weightInventoryManagement = inventory / sum;
    }

    public double[] getWeights() { return new double[]{weightMiningEfficiency, weightSafetyMargin, weightInventoryManagement}; }

    /** Prune history: keep max 100 per module, discard entries older than 10 minutes */
    private void pruneHistory() {
        long cutoff = System.currentTimeMillis() - 10 * 60 * 1000;
        for (var entry : decisionHistory.entrySet()) {
            var list = entry.getValue();
            list.removeIf(r -> r.timestamp < cutoff);
            if (list.size() > 100) {
                // Keep most recent 100
                list.subList(0, list.size() - 100).clear();
            }
        }
    }

    /** Per-module efficiency with moving average over last 20 decisions */
    public double getModuleEfficiency(String moduleName) {
        var list = decisionHistory.get(moduleName);
        if (list == null || list.isEmpty()) return 1.0;
        int take = Math.min(20, list.size());
        int successes = 0;
        for (int i = list.size() - take; i < list.size(); i++) if (list.get(i).outcome) successes++;
        return (double) successes / take;
    }

    public Map<String, Double> getAllModuleEfficiencies() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (String mod : decisionHistory.keySet()) out.put(mod, getModuleEfficiency(mod));
        return out;
    }

    /** Export decision history for debugging / analytics */
    public String exportHistoryAsJson() {
        StringBuilder sb = new StringBuilder("{\n");
        for (var e : decisionHistory.entrySet()) {
            sb.append("  \"").append(e.getKey()).append("\": ").append(e.getValue().size()).append(" records,\n");
        }
        sb.append("  \"weights\": [").append(weightMiningEfficiency).append(",").append(weightSafetyMargin).append(",").append(weightInventoryManagement).append("]\n}");
        return sb.toString();
    }

    // --- Inner Classes ---

    public static class AIAction {
        public final Module module;
        public final Runnable action;
        public final int priority;
        public final String description;
        public final long timestamp = System.currentTimeMillis();
        public final double score;
        public final String actionType;
        public final boolean isEmergency;

        public AIAction(Module module, Runnable action, int priority, String description, double score, String actionType, boolean isEmergency) {
            this.module = module;
            this.action = action;
            this.priority = priority;
            this.description = description;
            this.score = score;
            this.actionType = actionType;
            this.isEmergency = isEmergency;
        }

        public AIAction(Module module, Runnable action, int priority, String description) {
            this(module, action, priority, description, priority, "generic", false);
        }

        public boolean isValid() {
            return module != null && module.isEnabled() && action != null;
        }

        public void execute() {
            action.run();
        }

        @Override public String toString() { return "AIAction{" + description + " score=" + String.format("%.2f", score) + "}"; }
    }

    public static class ModuleContext {
        public final Module module;
        public GameContext lastContext;
        public int successfulActions = 0;
        public int failedActions = 0;
        public long lastActionTime = 0;
        public double efficiencyScore = 1.0;
        public boolean isBusy = false;

        public ModuleContext(Module module) {
            this.module = module;
        }

        public void update() {
            lastContext = AIDecisionEngine.getInstance().getCurrentContext();
            // P1 TRUTH (1.3): per-module busy state — a module is busy if
            // IT is mid-action, not whatever the player's hand is doing.
            // A module that is enabled and paused (mid-recovery) or one
            // whose tick counter is actively advancing counts as busy;
            // hand-swinging is only relevant for the module that swings
            // (combat/interaction), approximated by a short action-window
            // after this module's own lastActionTime.
            try {
                long now = System.currentTimeMillis();
                boolean actionWindow = now - lastActionTime < 1500 && successfulActions > 0;
                boolean paused = module.isEnabled() && module.isPaused();
                isBusy = paused || actionWindow;
            } catch (Exception ignored) {}
        }

        public double getSuccessRate() {
            int total = successfulActions + failedActions;
            return total > 0 ? (double) successfulActions / total : 1.0;
        }
    }

    public static class GameContext {
        public enum GamePhase { PEACEFUL, MINING, COMBAT, BUILDING, FARMING, TRAVELING, EXPLORING, EMERGENCY, CAUTIOUS, TOOL_CRITICAL, SURVIVAL_PRESSURE }
        public enum TimeOfDay { DAY, NIGHT, SUNRISE, SUNSET }
        public enum Dimension { OVERWORLD, NETHER, END }
        public enum Weather { CLEAR, RAIN, THUNDER }

        public GamePhase phase = GamePhase.PEACEFUL;
        public TimeOfDay timeOfDay = TimeOfDay.DAY;
        public Dimension dimension = Dimension.OVERWORLD;
        public Weather weather = Weather.CLEAR;
        public int nearbyHostiles = 0;
        public int nearbyPassives = 0;
        public int nearbyPlayers = 0;
        public double healthPercent = 1.0;
        public double hungerPercent = 1.0;
        public double healthTrend = 0.0; // slope: negative = dropping
        public int inventoryFullness = 0;
        public double inventoryFillRate = 0.0; // slots per minute
        public boolean inWater = false;
        public boolean inLava = false;
        public boolean onFire = false;
        public boolean underground = false;
        public String biome = "unknown";
        public double biomeThreat = 0.0;
        public int lightLevel = 15;
        public double toolDurabilityPercent = 1.0;
        public boolean toolCritical = false;
        public int xpLevel = 0;
        public float xpProgress = 0.0f;
        public double xpGainRate = 0.0;
        public double distanceTraveledPerMin = 0.0;
        public int containerCount = 0;

        // Phase 4B: Predictor data
        public double predictedDiamondsPerHour = 0;
        public String yieldMoveRecommendation = "";
        public boolean fishingBonusActive = false;
        public int ticksUntilClear = 0;
        public int ticksUntilThunderEnds = 0;
        public String weatherForecast = "Clear";
        public double predictedTPS = 20.0;
        public double predictedTPS1sAhead = 20.0;
        public double delayScale = 1.0;
        public int tpsSeverity = 0;
        public boolean tpsDropping = false;
        public List<PlayerPredictor.PlayerTrack> trackedPlayers = Collections.emptyList();
        public List<BlockPredictor.PredictedBlock> pathHazards = Collections.emptyList();

        public long timestamp = System.currentTimeMillis();

        @Override
        public String toString() {
            return String.format("Context{phase=%s, time=%s, dim=%s, weather=%s, health=%.0f%% (trend %.2f), hunger=%.0f%%, inv=%d%%, light=%d, tool=%.0f%%, biome=%s (threat %.1f), hostiles=%d, players=%d, diamonds/hr=%.1f, TPS=%.1f->%.1f}",
                phase, timeOfDay, dimension, weather, healthPercent * 100, healthTrend, hungerPercent * 100, inventoryFullness, lightLevel, toolDurabilityPercent*100, biome, biomeThreat, nearbyHostiles, nearbyPlayers, predictedDiamondsPerHour, predictedTPS, predictedTPS1sAhead);
        }
    }

    // --- Context Awareness V3 — 18 signals ---

    public static class ContextAwareness {
        private GameContext currentContext = new GameContext();
        private final Deque<Float> healthHistory = new ArrayDeque<>(20);
        private final Deque<Integer> inventoryHistory = new ArrayDeque<>(20);
        private final Deque<BlockPos> recentBreaks = new ArrayDeque<>(20);
        private final Deque<Double> xpHistory = new ArrayDeque<>(20);
        private long lastDamageTime = 0;
        private String lastDamageSource = "none";
        private int lastXpLevel = 0;
        private long lastXpCheck = System.currentTimeMillis();
        private double lastPlayerX = 0, lastPlayerZ = 0;
        private double totalDistance = 0;
        private long lastDistanceCheck = System.currentTimeMillis();
        private final Map<String, Double> biomeThreatMap = new HashMap<>();

        public ContextAwareness() {
            // Threat multipliers per biome
            biomeThreatMap.put("desert", 0.6); biomeThreatMap.put("swamp", 0.8); biomeThreatMap.put("deep_dark", 1.0);
            biomeThreatMap.put("nether_wastes", 0.7); biomeThreatMap.put("soul_sand_valley", 0.9); biomeThreatMap.put("basalt_deltas", 0.8);
            biomeThreatMap.put("plains", 0.2); biomeThreatMap.put("forest", 0.3); biomeThreatMap.put("taiga", 0.3);
            biomeThreatMap.put("jungle", 0.5); biomeThreatMap.put("ocean", 0.1); biomeThreatMap.put("river", 0.1);
            biomeThreatMap.put("badlands", 0.4); biomeThreatMap.put("savanna", 0.3); biomeThreatMap.put("snowy_plains", 0.4);
            biomeThreatMap.put("mushroom_fields", 0.0); biomeThreatMap.put("end_highlands", 0.7); biomeThreatMap.put("end_midlands", 0.6);
            biomeThreatMap.put("cherry_grove", 0.2); biomeThreatMap.put("mangrove_swamp", 0.7); biomeThreatMap.put("dripstone_caves", 0.5);
            biomeThreatMap.put("lush_caves", 0.4); biomeThreatMap.put("frozen_ocean", 0.3); biomeThreatMap.put("stony_peaks", 0.3);
            biomeThreatMap.put("grove", 0.3); biomeThreatMap.put("meadow", 0.2); biomeThreatMap.put("old_growth_birch_forest", 0.3);
        }

        public void update() {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var player = mc.player;
            var world = mc.world;

            if (player == null || world == null) return;

            GameContext ctx = new GameContext();

            // C4: Time of day
            long timeOfDayVal = world.getTimeOfDay() % 24000;
            if (timeOfDayVal < 1000) ctx.timeOfDay = GameContext.TimeOfDay.SUNRISE;
            else if (timeOfDayVal < 12000) ctx.timeOfDay = GameContext.TimeOfDay.DAY;
            else if (timeOfDayVal < 13000) ctx.timeOfDay = GameContext.TimeOfDay.SUNSET;
            else ctx.timeOfDay = GameContext.TimeOfDay.NIGHT;

            // C11: Dimension
            var regKey = world.getRegistryKey();
            if (regKey == net.minecraft.world.World.NETHER) ctx.dimension = GameContext.Dimension.NETHER;
            else if (regKey == net.minecraft.world.World.END) ctx.dimension = GameContext.Dimension.END;
            else ctx.dimension = GameContext.Dimension.OVERWORLD;

            // C10: Weather
            if (world.isThundering()) ctx.weather = GameContext.Weather.THUNDER;
            else if (world.isRaining()) ctx.weather = GameContext.Weather.RAIN;
            else ctx.weather = GameContext.Weather.CLEAR;

            // C6: Health & hunger + trend
            ctx.healthPercent = player.getHealth() / player.getMaxHealth();
            ctx.hungerPercent = player.getHungerManager().getFoodLevel() / 20.0f;
            healthHistory.offer((float)(ctx.healthPercent * 20));
            if (healthHistory.size() > 20) healthHistory.poll();
            if (healthHistory.size() >= 5) {
                float first = healthHistory.peekFirst();
                float last = healthHistory.peekLast();
                ctx.healthTrend = (last - first) / healthHistory.size(); // negative = dropping
            }

            // C13: Inventory fullness + fill rate
            int full = 0;
            for (int i = 0; i < player.getInventory().size(); i++) {
                if (!player.getInventory().getStack(i).isEmpty()) full++;
            }
            ctx.inventoryFullness = (full * 100) / player.getInventory().size();
            inventoryHistory.offer(full);
            if (inventoryHistory.size() > 20) inventoryHistory.poll();
            if (inventoryHistory.size() >= 2) {
                int first = inventoryHistory.peekFirst();
                int last = inventoryHistory.peekLast();
                // rate per minute (20 samples = 20 seconds)
                ctx.inventoryFillRate = (last - first) * 3.0; // *3 to get per minute
            }

            // C12: Light level at player
            ctx.lightLevel = world.getLightLevel(player.getBlockPos());

            // C8: Tool durability
            var handStack = player.getMainHandStack();
            if (handStack != null && !handStack.isEmpty() && handStack.isDamageable()) {
                int damage = handStack.getDamage();
                int max = handStack.getMaxDamage();
                ctx.toolDurabilityPercent = 1.0 - (double) damage / max;
                ctx.toolCritical = ctx.toolDurabilityPercent < 0.05;
            }

            // C9: XP level + gain rate
            ctx.xpLevel = player.experienceLevel;
            ctx.xpProgress = player.experienceProgress;
            xpHistory.offer((double) ctx.xpLevel + ctx.xpProgress);
            if (xpHistory.size() > 20) xpHistory.poll();
            long now = System.currentTimeMillis();
            if (now - lastXpCheck > 60000) { // per minute
                if (xpHistory.size() >= 2) {
                    double first = xpHistory.peekFirst();
                    double last = xpHistory.peekLast();
                    ctx.xpGainRate = (last - first) * 60000.0 / (now - lastXpCheck);
                }
                lastXpCheck = now;
                lastXpLevel = ctx.xpLevel;
            }

            // Environmental hazards
            ctx.inWater = player.isTouchingWater();
            ctx.inLava = player.isOnFire() && world.getBlockState(player.getBlockPos()).getBlock() == net.minecraft.block.Blocks.LAVA;
            ctx.onFire = player.isOnFire();

            // Underground
            int skyLight = world.getLightLevel(net.minecraft.util.math.BlockPos.ofFloored(player.getPos()));
            ctx.underground = skyLight < 10 && player.getY() < 60;

            // C5: Biome + threat
            ctx.biome = world.getBiome(player.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("unknown");
            ctx.biomeThreat = biomeThreatMap.getOrDefault(ctx.biome, 0.3);

            // C7: Nearby players (within 32 blocks)
            var players = world.getEntitiesByClass(net.minecraft.entity.player.PlayerEntity.class,
                player.getBoundingBox().expand(32), e -> e != player && e.isAlive());
            ctx.nearbyPlayers = players.size();

            // Nearby entities
            int hostileRange = 16;
            var hostiles = world.getEntitiesByClass(net.minecraft.entity.Entity.class,
                player.getBoundingBox().expand(hostileRange), e -> e instanceof net.minecraft.entity.mob.Monster && e.isAlive());
            ctx.nearbyHostiles = hostiles.size();

            var passives = world.getEntitiesByClass(net.minecraft.entity.Entity.class,
                player.getBoundingBox().expand(hostileRange), e -> e instanceof net.minecraft.entity.passive.PassiveEntity && e.isAlive());
            ctx.nearbyPassives = passives.size();

            // C14: Movement pattern
            double dx = player.getX() - lastPlayerX;
            double dz = player.getZ() - lastPlayerZ;
            double dist = Math.sqrt(dx*dx + dz*dz);
            totalDistance += dist;
            if (now - lastDistanceCheck > 60000) {
                ctx.distanceTraveledPerMin = totalDistance;
                totalDistance = 0;
                lastDistanceCheck = now;
            }
            lastPlayerX = player.getX();
            lastPlayerZ = player.getZ();

            // C16: Container proximity — P1 TRUTH (1.3): actually count
            // chests/barrels/shulkers within 16 blocks via the cached
            // chunk scan (same path WorldUnderstanding's structure
            // detection uses; 5s TTL cache keeps it cheap).
            try {
                var containers = WorldScanner.getInstance().findBlocksCached(
                    player.getBlockPos(), 16,
                    net.minecraft.block.Blocks.CHEST,
                    net.minecraft.block.Blocks.TRAPPED_CHEST,
                    net.minecraft.block.Blocks.BARREL,
                    net.minecraft.block.Blocks.SHULKER_BOX,
                    net.minecraft.block.Blocks.ENDER_CHEST);
                ctx.containerCount = containers.size();
            } catch (Exception ignored) {
                ctx.containerCount = 0;
            }

            ctx.timestamp = now;

            // Phase 4B: Populate predictor data (use static getInstance since ContextAwareness is static)
            ctx.predictedDiamondsPerHour = YieldPredictor.getInstance().getPredictedDiamondsPerHour();
            ctx.yieldMoveRecommendation = YieldPredictor.getInstance().getMoveRecommendation();
            ctx.fishingBonusActive = WeatherPredictor.getInstance().isFishingBonusActive();
            ctx.ticksUntilClear = WeatherPredictor.getInstance().getTicksUntilClear();
            ctx.ticksUntilThunderEnds = WeatherPredictor.getInstance().getTicksUntilThunderEnds();
            ctx.weatherForecast = WeatherPredictor.getInstance().getForecast();
            ctx.predictedTPS = TickPredictor.getInstance().getPredictedTPS();
            ctx.predictedTPS1sAhead = TickPredictor.getInstance().getPredictedTPS1sAhead();
            ctx.delayScale = TickPredictor.getInstance().getDelayScale();
            ctx.tpsSeverity = TickPredictor.getInstance().getSeverity();
            ctx.tpsDropping = TickPredictor.getInstance().isTPSDropping();
            ctx.trackedPlayers = PlayerPredictor.getInstance().getTrackedPlayers();
            ctx.pathHazards = BlockPredictor.getInstance().getHazardsNearPath(new ArrayList<>(), 20);

            ctx.phase = determinePhase(ctx, player);

            currentContext = ctx;
        }

        /** Called by external hooks: block break tracking (C1) */
        public void recordBlockBreak(BlockPos pos, net.minecraft.block.Block block) {
            recentBreaks.offer(pos);
            if (recentBreaks.size() > 20) recentBreaks.poll();
        }

        /** Called by damage callback (C2) */
        public void recordDamage(String sourceType) {
            lastDamageTime = System.currentTimeMillis();
            lastDamageSource = sourceType;
        }

        private GameContext.GamePhase determinePhase(GameContext ctx, net.minecraft.client.network.ClientPlayerEntity player) {
            // C6: Health trend priority
            if (ctx.healthPercent < 0.3 || ctx.healthTrend < -1.5) return GameContext.GamePhase.EMERGENCY;
            if (ctx.toolCritical) return GameContext.GamePhase.TOOL_CRITICAL;
            if (ctx.nearbyPlayers > 0) return GameContext.GamePhase.CAUTIOUS;
            if (ctx.nearbyHostiles > 0) return GameContext.GamePhase.COMBAT;
            if (ctx.dimension == GameContext.Dimension.NETHER && ctx.nearbyHostiles > 2) return GameContext.GamePhase.COMBAT;

            // C4: Time-of-day + Y awareness
            if (ctx.timeOfDay == GameContext.TimeOfDay.NIGHT && !ctx.underground && ctx.lightLevel < 8) {
                // Night surface = danger, prefer mining underground during day
            }

            // C3: Inventory delta
            if (ctx.inventoryFullness > 85 || ctx.inventoryFillRate > 10) return GameContext.GamePhase.TRAVELING;

            // C1/C3: Infer from held item + recent breaks + inventory delta
            var stack = player.getMainHandStack();
            String itemName = stack.getItem().toString().toLowerCase();

            // Thunder weather = skeleton trap risk
            if (ctx.weather == GameContext.Weather.THUNDER) {
                // Could be EMERGENCY if near skeleton
            }

            if (itemName.contains("pickaxe") || itemName.contains("shovel") || itemName.contains("axe")) {
                // Check recent breaks: if stone-family → mining
                return GameContext.GamePhase.MINING;
            }
            if (itemName.contains("sword") || itemName.contains("bow") || itemName.contains("crossbow") || itemName.contains("trident")) {
                return GameContext.GamePhase.COMBAT;
            }
            if (itemName.contains("seed") || itemName.contains("hoe") || itemName.contains("bone_meal") || itemName.contains("water_bucket")) {
                return GameContext.GamePhase.FARMING;
            }
            if (itemName.contains("cobblestone") || itemName.contains("dirt") || itemName.contains("stone") || itemName.contains("planks") || itemName.contains("scaffold")) {
                return GameContext.GamePhase.BUILDING;
            }

            return GameContext.GamePhase.EXPLORING;
        }

        public GameContext getCurrentContext() {
            return currentContext;
        }
    }

    // --- Adaptive Timing V3 ---

    public static class AdaptiveTiming {
        private final Map<String, TimingData> moduleTimings = new ConcurrentHashMap<>();
        private final Map<String, Integer> actionBaseDelays = new HashMap<>();
        private int serverTickRate = 20;
        private int burstCounter = 0;
        private long lastActionTime = 0;
        private final Deque<Long> actionTimestamps = new ArrayDeque<>(20);

        public AdaptiveTiming() {
            // A1: Per-action-type base delays
            actionBaseDelays.put("generic", 50);
            actionBaseDelays.put("breaking", 80);
            actionBaseDelays.put("attacking", 120);
            actionBaseDelays.put("container", 200);
            actionBaseDelays.put("walking", 50);
            actionBaseDelays.put("placing", 90);
            actionBaseDelays.put("eating", 150);
            actionBaseDelays.put("crafting", 180);
        }

        public void update() {
            try {
                // Phase 4B: Use TickPredictor for more accurate TPS prediction
                double predicted = TickPredictor.getInstance().getPredictedTPS1sAhead();
                serverTickRate = (int) Math.round(predicted);
                if (serverTickRate < 1) serverTickRate = 20;
            } catch (Exception e) { serverTickRate = 20; }
        }

        public void recordActionTime(String moduleName, long durationMs) {
            TimingData data = moduleTimings.computeIfAbsent(moduleName, k -> new TimingData());
            data.addSample(durationMs);
            // Burst tracking
            long now = System.currentTimeMillis();
            if (now - lastActionTime < 200) burstCounter++;
            else if (burstCounter > 0) burstCounter = Math.max(0, burstCounter - 1);
            lastActionTime = now;
            actionTimestamps.offer(now);
            if (actionTimestamps.size() > 20) actionTimestamps.poll();
        }

        public int getOptimalDelay(String moduleName) {
            return getOptimalDelay(moduleName, "generic");
        }

        public int getOptimalDelay(String moduleName, String actionType) {
            TimingData data = moduleTimings.get(moduleName);
            int baseDelay = actionBaseDelays.getOrDefault(actionType, 50);
            if (data != null && data.samples.size() >= 10) {
                double avgTime = data.getAverageTime();
                double successRate = data.getSuccessRate();
                int computed = (int) (avgTime * 1.5);
                if (successRate < 0.5) computed *= 2;
                if (successRate > 0.9) computed = (int) (computed * 0.8);
                baseDelay = Math.max(baseDelay, computed);
            }
            // A2: TPS compensation — use TickPredictor delay scale
            double tickDelayScale = TickPredictor.getInstance().getDelayScale();
            baseDelay = (int) (baseDelay * tickDelayScale);
            // A3: Latency compensation
            try {
                var mc = net.minecraft.client.MinecraftClient.getInstance();
                if (mc.player != null && mc.player.networkHandler != null) {
                    var entry = mc.player.networkHandler.getPlayerListEntry(mc.player.getUuid());
                    if (entry != null) {
                        int ping = entry.getLatency();
                        baseDelay += ping / 2;
                    }
                }
            } catch (Exception ignored) {}
            // A4: Burst avoidance
            if (burstCounter > 15) {
                baseDelay += 500 + new Random().nextInt(1500); // 0.5-2s micro-pause
                burstCounter = 0;
            }
            // A6: Jitter variance
            baseDelay += (int)(new Random().nextGaussian() * baseDelay * 0.15);
            // A7: Anti-pattern break — detect periodic timing
            if (isPeriodic()) {
                baseDelay += new Random().nextInt(100);
            }
            return Math.max(10, Math.min(800, baseDelay));
        }

        private boolean isPeriodic() {
            if (actionTimestamps.size() < 10) return false;
            List<Long> times = new ArrayList<>(actionTimestamps);
            List<Long> deltas = new ArrayList<>();
            for (int i = 1; i < times.size(); i++) deltas.add(times.get(i) - times.get(i-1));
            double avg = deltas.stream().mapToLong(Long::longValue).average().orElse(0);
            double variance = deltas.stream().mapToDouble(d -> Math.pow(d - avg, 2)).average().orElse(0);
            // Low variance = periodic = detectable
            return variance < 100 && avg < 200;
        }

        /** U1: Utility-based action scoring: (reward * p) / (risk + time) */
        public double scoreAction(double expectedReward, double successProb, double riskCost, double timeCost) {
            double denom = riskCost + timeCost;
            if (denom < 0.01) denom = 0.01;
            return (expectedReward * successProb) / denom;
        }

        /** U2: Risk assessment */
        public double assessRisk(GameContext ctx) {
            double risk = 0;
            risk += ctx.nearbyHostiles * 0.3;
            risk += (1 - ctx.healthPercent) * 0.5;
            if (ctx.inLava) risk += 1.0;
            if (ctx.onFire) risk += 0.8;
            if (ctx.underground && ctx.timeOfDay == GameContext.TimeOfDay.NIGHT) risk += 0.3;
            risk += ctx.biomeThreat * 0.4;
            if (ctx.nearbyPlayers > 0) risk += 0.5;
            if (ctx.lightLevel < 7) risk += 0.2;
            return Math.min(5.0, risk);
        }

        /** Situational override: emergency? */
        public boolean isEmergency() {
            try {
                var ctx = AIDecisionEngine.getInstance().getCurrentContext();
                if (ctx.healthPercent < 0.2) return true;
                if (ctx.healthTrend < -2.0) return true; // rapidly dropping
                if (ctx.inLava || ctx.onFire) return true;
                if (ctx.toolCritical) return true;
                if (ctx.nearbyHostiles > 3 && ctx.healthPercent < 0.5) return true;
                if (ctx.weather == GameContext.Weather.THUNDER && ctx.nearbyHostiles > 2) return true;
            } catch (Exception ignored) {}
            return false;
        }

        public int getServerTPS() {
            return serverTickRate;
        }

        private static class TimingData {
            private final Queue<Long> samples = new ArrayDeque<>(100);
            private int successes = 0;
            private int failures = 0;

            void addSample(long duration) {
                samples.offer(duration);
                if (samples.size() > 100) samples.poll();
            }

            int getSampleCount() { return samples.size(); }
            double getAverageTime() { return samples.stream().mapToLong(Long::longValue).average().orElse(50); }
            double getSuccessRate() { int total = successes + failures; return total > 0 ? (double) successes / total : 1.0; }
        }
    }
}
