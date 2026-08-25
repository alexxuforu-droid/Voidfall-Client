package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import net.minecraft.util.math.BlockPos;

import java.util.*;
import java.util.concurrent.*;

/**
 * Pattern Learner (Phase 3.1): Detects farming/mining patterns and optimizes for efficiency.
 * - Learns optimal routes for mining
 * - Detects farm cycles
 * - Predicts resource depletion
 * - Adapts to server lag patterns
 */
public class PatternLearner {

    private static PatternLearner instance;

    // Mining patterns
    private final Map<String, MiningPattern> miningPatterns = new ConcurrentHashMap<>();
    
    // Farming patterns
    private final Map<String, FarmingPattern> farmingPatterns = new ConcurrentHashMap<>();
    
    // Server timing patterns
    private final Deque<Long> serverTicks = new ArrayDeque<>(1000);
    private long lastServerTick = System.currentTimeMillis();
    
    // Action sequences
    private final List<ActionEvent> actionHistory = new ArrayList<>();
    private static final int MAX_HISTORY = 10000;

    private PatternLearner() {}

    public static PatternLearner getInstance() {
        if (instance == null) {
            instance = new PatternLearner();
        }
        return instance;
    }

    public void update() {
        // Record server tick timing
        long now = System.currentTimeMillis();
        serverTicks.offer(now - lastServerTick);
        if (serverTicks.size() > 1000) serverTicks.poll();
        lastServerTick = now;

        // Learn from active modules
        ModuleManager manager = ModuleManager.getInstance();
        for (Module module : manager.getModules()) {
            if (module.isEnabled()) {
                learnFromModule(module);
            }
        }

        // Prune history
        if (actionHistory.size() > MAX_HISTORY) {
            actionHistory.subList(0, actionHistory.size() - MAX_HISTORY).clear();
        }
    }

    private void learnFromModule(Module module) {
        String name = module.getName();
        
        // Learn mining patterns
        if (name.contains("Mine") || name.contains("Quarry") || name.contains("Vein")) {
            MiningPattern pattern = miningPatterns.computeIfAbsent(name, k -> new MiningPattern());
            pattern.recordAction(module);
        }
        
        // Learn farming patterns
        if (name.contains("Farm") || name.contains("Breed") || name.contains("Crop")) {
            FarmingPattern pattern = farmingPatterns.computeIfAbsent(name, k -> new FarmingPattern());
            pattern.recordAction(module);
        }
    }

    /** Record an action for sequence learning */
    public void recordAction(String moduleName, String action, BlockPos pos, boolean success) {
        actionHistory.add(new ActionEvent(moduleName, action, pos, success, System.currentTimeMillis()));
    }
    
    /** Record a mining target for route learning — called by mining modules */
    public void recordMiningTarget(String moduleName, BlockPos target, boolean success) {
        MiningPattern pattern = miningPatterns.computeIfAbsent(moduleName, k -> new MiningPattern());
        pattern.moduleName = moduleName;
        pattern.recordMiningTarget(target, success);
    }

    /** Get predicted server TPS */
    public double getPredictedTPS() {
        if (serverTicks.size() < 10) return 20.0;
        double avg = serverTicks.stream().mapToLong(Long::longValue).average().orElse(50);
        return 1000.0 / avg;
    }

    /** Get server lag prediction */
    public boolean isServerLagging() {
        return getPredictedTPS() < 18.0;
    }

    /** Get optimal mining route for a target */
    public List<BlockPos> predictOptimalMiningRoute(BlockPos start, net.minecraft.block.Block targetBlock, int radius) {
        MiningPattern pattern = miningPatterns.values().stream()
            .max(Comparator.comparingInt(p -> p.successCount))
            .orElse(null);
        
        if (pattern != null && pattern.optimalRoutes.containsKey(targetBlock.toString())) {
            return pattern.optimalRoutes.get(targetBlock.toString());
        }
        
        // Fallback: simple spiral
        return generateSpiralRoute(start, radius);
    }

    /** Get farming cycle prediction */
    public FarmingCyclePrediction predictFarmingCycle(String farmType) {
        FarmingPattern pattern = farmingPatterns.get(farmType);
        if (pattern == null) return null;
        
        return new FarmingCyclePrediction(
            pattern.avgCycleTime,
            pattern.avgYieldPerCycle,
            pattern.optimalReplantDelay
        );
    }

    // Sprint 3.24 — Ore vein memory wired to WorldUnderstanding/WorldScanner
    private final Map<String, List<OreRecord>> oreVeinMemory = new ConcurrentHashMap<>();

    public static class OreRecord {
        public final BlockPos pos;
        public final String blockId;
        public final long timestamp;
        public OreRecord(BlockPos pos, String blockId, long timestamp) { this.pos = pos; this.blockId = blockId; this.timestamp = timestamp; }
    }

    public void recordOreVein(BlockPos pos, String blockId) {
        oreVeinMemory.computeIfAbsent(blockId, k -> Collections.synchronizedList(new ArrayList<>()))
            .add(new OreRecord(pos.toImmutable(), blockId, System.currentTimeMillis()));
        // Age out entries older than 30 days worth of scans (keep last 500 per type)
        var list = oreVeinMemory.get(blockId);
        if (list.size() > 500) list.subList(0, list.size()-500).clear();
    }

    public List<BlockPos> getKnownOreVeins(String blockId, BlockPos center, int radius) {
        var list = oreVeinMemory.getOrDefault(blockId, List.of());
        long cutoff = System.currentTimeMillis() - 30L*24*60*60*1000;
        return list.stream().filter(r -> r.timestamp > cutoff && r.pos.isWithinDistance(center, radius))
            .map(r -> r.pos).toList();
    }

    /** Get action sequence prediction */
    public List<String> predictNextActions(String moduleName, int lookahead) {
        // Find recent sequences for this module
        List<String> recent = actionHistory.stream()
            .filter(e -> e.moduleName.equals(moduleName))
            .map(e -> e.action)
            .toList();
        
        if (recent.size() < 2) return Collections.emptyList();
        
        // Simple Markov prediction
        Map<String, Map<String, Integer>> transitions = new HashMap<>();
        for (int i = 0; i < recent.size() - 1; i++) {
            String from = recent.get(i);
            String to = recent.get(i + 1);
            transitions.computeIfAbsent(from, k -> new HashMap<>()).merge(to, 1, Integer::sum);
        }
        
        String last = recent.get(recent.size() - 1);
        Map<String, Integer> next = transitions.get(last);
        if (next == null) return Collections.emptyList();
        
        return next.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .limit(lookahead)
            .map(Map.Entry::getKey)
            .toList();
    }

    private List<BlockPos> generateSpiralRoute(BlockPos center, int radius) {
        List<BlockPos> route = new ArrayList<>();
        int x = 0, z = 0;
        int dx = 0, dz = -1;
        
        for (int i = 0; i < radius * radius * 4; i++) {
            if (Math.abs(x) <= radius && Math.abs(z) <= radius) {
                route.add(center.add(x, 0, z));
            }
            if (x == z || (x < 0 && x == -z) || (x > 0 && x == 1 - z)) {
                int temp = dx;
                dx = -dz;
                dz = temp;
            }
            x += dx;
            z += dz;
        }
        return route;
    }

    // --- Inner Classes ---

    public static class MiningPattern {
        public String moduleName;
        public int actionCount = 0;
        public int successCount = 0;
        public Map<String, List<BlockPos>> optimalRoutes = new HashMap<>();
        public Map<BlockPos, Integer> yieldMap = new HashMap<>();
        public long lastAction = 0;
        public double avgTimeBetweenActions = 0;
        
        // Track current mining path for route learning
        private final List<BlockPos> currentPath = new ArrayList<>();
        private BlockPos lastTarget = null;

        public void recordAction(Module module) {
            actionCount++;
            lastAction = System.currentTimeMillis();
        }
        
        /** Record a mining target attempt */
        public void recordMiningTarget(BlockPos target, boolean success) {
            if (success) {
                successCount++;
                yieldMap.merge(target, 1, Integer::sum);
                
                // Learn route: if we have a previous target, record the path between them
                if (lastTarget != null) {
                    String routeKey = lastTarget.toString() + "->" + target.toString();
                    List<BlockPos> route = optimalRoutes.computeIfAbsent(routeKey, k -> new ArrayList<>());
                    // Simple path: direct line between targets
                    route.clear();
                    route.add(lastTarget.toImmutable());
                    route.add(target.toImmutable());
                }
                lastTarget = target.toImmutable();
            } else {
                // Reset path on failure
                currentPath.clear();
            }
        }
    }

    public static class FarmingPattern {
        public String moduleName;
        public int cycleCount = 0;
        public long avgCycleTime = 20 * 60 * 5; // 5 minutes default
        public int avgYieldPerCycle = 0;
        public int optimalReplantDelay = 20 * 10; // 10 seconds
        public Map<String, Integer> cropYields = new HashMap<>();
        public long lastHarvest = 0;
        public long lastReplant = 0;

        public void recordAction(Module module) {
            cycleCount++;
        }
    }

    public static class ActionEvent {
        public final String moduleName;
        public final String action;
        public final BlockPos position;
        public final boolean success;
        public final long timestamp;

        public ActionEvent(String moduleName, String action, BlockPos position, boolean success, long timestamp) {
            this.moduleName = moduleName;
            this.action = action;
            this.position = position;
            this.success = success;
            this.timestamp = timestamp;
        }
    }

    public static class FarmingCyclePrediction {
        public final long avgCycleTime;
        public final int avgYieldPerCycle;
        public final int optimalReplantDelay;

        public FarmingCyclePrediction(long avgCycleTime, int avgYieldPerCycle, int optimalReplantDelay) {
            this.avgCycleTime = avgCycleTime;
            this.avgYieldPerCycle = avgYieldPerCycle;
            this.optimalReplantDelay = optimalReplantDelay;
        }
    }
}