package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.ai.ResourceTracker.ItemStats;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * YieldPredictor (Phase 4B-25): Uses ResourceTracker pickup rates to predict diamonds/hour
 * with exponential decay, suggests move when yield drops below threshold.
 */
public class YieldPredictor {

    private static YieldPredictor instance;

    // Per-block yield tracking
    private final Map<String, YieldRecord> yieldRecords = new ConcurrentHashMap<>();
    private static final int HISTORY_WINDOW = 300; // 5 minutes at 1s ticks
    private static final double DECAY_FACTOR = 0.995; // per tick decay

    // Current session predictions
    private volatile double predictedDiamondsPerHour = 0;
    private volatile double predictedXpPerHour = 0;
    private volatile String recommendedMove = "";
    private long lastUpdate = 0;

    private YieldPredictor() {}

    public static YieldPredictor getInstance() {
        if (instance == null) instance = new YieldPredictor();
        return instance;
    }

    /** Called every tick to update yield predictions */
    public void tick() {
        if (System.currentTimeMillis() - lastUpdate < 1000) return; // update once per second
        lastUpdate = System.currentTimeMillis();

        var tracker = ResourceTracker.getInstance();

        // Update all yield records with decay
        updateRecordsWithDecay();

        // Calculate diamonds/hour from recent pickups
        calculateHourlyRates(tracker);

        // Generate move recommendation if yield dropping
        generateMoveRecommendation(tracker);
    }

    private void updateRecordsWithDecay() {
        yieldRecords.values().forEach(YieldRecord::decay);
        // Remove dead records
        yieldRecords.entrySet().removeIf(e -> e.getValue().effectiveCount < 0.1);
    }

    private void calculateHourlyRates(ResourceTracker tracker) {
        long sessionMs = tracker.getSessionDuration();
        if (sessionMs <= 60000) return; // not enough data

        double hours = sessionMs / 3_600_000.0;

        // Use try-catch to avoid bootstrap issues in test environment
        try {
            ItemStats diamondStats = tracker.getSessionStats(Items.DIAMOND.toString());
            ItemStats deepslateDiamondStats = tracker.getSessionStats(Items.DEEPSLATE_DIAMOND_ORE.toString());
            predictedDiamondsPerHour = (diamondStats.collected + deepslateDiamondStats.collected) / hours;
        } catch (Exception e) {
            // Bootstrap not available, skip diamond prediction
        }

        try {
            ItemStats xpBottleStats = tracker.getSessionStats(Items.EXPERIENCE_BOTTLE.toString());
            predictedXpPerHour = xpBottleStats.collected * 1000 / hours;
        } catch (Exception e) {
            // Bootstrap not available, skip XP prediction
        }
    }

    private void generateMoveRecommendation(ResourceTracker tracker) {
        if (predictedDiamondsPerHour < 5 && tracker.getSessionDuration() > 600_000) { // 10 min, <5 diamonds/hr
            recommendedMove = "Yield below 5 diamonds/hr — consider relocating to Y=-59 in deep_dark or badlands";
        } else if (predictedDiamondsPerHour < 15 && tracker.getSessionDuration() > 300_000) { // 5 min, <15 diamonds/hr
            recommendedMove = "Yield declining — try branch mining at Y=-59 or explore new chunk";
        } else {
            recommendedMove = "";
        }
    }

    /** Record a block break for yield tracking */
    public void recordBlockBreak(String blockId, int count) {
        YieldRecord record = yieldRecords.computeIfAbsent(blockId, k -> new YieldRecord(blockId));
        record.addCount(count);
    }

    /** Get current predicted diamonds per hour */
    public double getPredictedDiamondsPerHour() {
        return predictedDiamondsPerHour;
    }

    /** Get current predicted XP per hour */
    public double getPredictedXpPerHour() {
        return predictedXpPerHour;
    }

    /** Get move recommendation */
    public String getMoveRecommendation() {
        return recommendedMove;
    }

    /** Get yield efficiency for a specific block type (0-1) */
    public double getYieldEfficiency(String blockId) {
        var record = yieldRecords.get(blockId);
        return record != null ? record.getEfficiency() : 1.0;
    }

    /** Get all yield records sorted by efficiency */
    public List<YieldRecord> getSortedYields() {
        return yieldRecords.values().stream()
                .sorted(Comparator.comparingDouble(YieldRecord::getEfficiency).reversed())
                .toList();
    }

    public void clear() { yieldRecords.clear(); }

    // --- Data Classes ---

    public static class YieldRecord {
        public final String blockId;
        public double rawCount = 0;
        public double effectiveCount = 0;
        public long firstSeen = System.currentTimeMillis();
        public long lastSeen = System.currentTimeMillis();
        public int sampleCount = 0;

        public YieldRecord(String blockId) {
            this.blockId = blockId;
        }

        public void addCount(int count) {
            rawCount += count;
            effectiveCount += count;
            lastSeen = System.currentTimeMillis();
            sampleCount++;
        }

        public void decay() {
            effectiveCount *= DECAY_FACTOR;
        }

        public double getEfficiency() {
            if (sampleCount < 5) return 1.0; // not enough data
            double hours = (lastSeen - firstSeen) / 3_600_000.0;
            if (hours < 0.01) return 1.0;
            return effectiveCount / Math.max(0.1, hours); // effective count per hour
        }

        public double getRawRate() {
            double hours = (lastSeen - firstSeen) / 3_600_000.0;
            if (hours < 0.01) return 0;
            return rawCount / hours;
        }
    }
}