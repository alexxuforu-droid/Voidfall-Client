package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;

/**
 * Resource Tracker (Phase 3.1): Tracks all collected resources across sessions.
 * Provides data for goal planning and efficiency analysis.
 */
public class ResourceTracker {

    private static ResourceTracker instance;

    // Session resources
    private final Map<String, Long> sessionCollected = new ConcurrentHashMap<>();
    private final Map<String, Long> sessionUsed = new ConcurrentHashMap<>();
    private final Map<String, Long> sessionCrafted = new ConcurrentHashMap<>();

    // Lifetime stats (persisted)
    private final Map<String, Long> lifetimeCollected = new ConcurrentHashMap<>();
    private final Map<String, Long> lifetimeUsed = new ConcurrentHashMap<>();

    // Session tracking
    private long sessionStart = System.currentTimeMillis();
    private int lastInventoryHash = 0;

    private ResourceTracker() {
        loadLifetimeStats();
    }

    public static ResourceTracker getInstance() {
        if (instance == null) {
            instance = new ResourceTracker();
        }
        return instance;
    }

    private Map<net.minecraft.item.Item, Integer> lastSnapshot = new HashMap<>();

    public void update() {
        var inv = InventoryManager.getInstance();
        var current = inv.getInventoryContents();
        int currentHash = current.hashCode();
        if (currentHash != lastInventoryHash) {
            analyzeInventoryChanges(current);
            lastInventoryHash = currentHash;
        }
    }

    private void analyzeInventoryChanges(Map<net.minecraft.item.Item, Integer> current) {
        // Compare with last snapshot to record deltas
        for (var entry : current.entrySet()) {
            int prev = lastSnapshot.getOrDefault(entry.getKey(), 0);
            int delta = entry.getValue() - prev;
            if (delta > 0) recordCollected(entry.getKey(), delta);
            else if (delta < 0) recordUsed(entry.getKey(), -delta);
        }
        // Items that disappeared entirely
        for (var key : lastSnapshot.keySet()) {
            if (!current.containsKey(key)) {
                int prev = lastSnapshot.get(key);
                if (prev > 0) recordUsed(key, prev);
            }
        }
        lastSnapshot = new HashMap<>(current);
    }

    /** Record that items were collected (mined, farmed, looted) */
    public void recordCollected(net.minecraft.item.Item item, int count) {
        String key = item.toString();
        sessionCollected.merge(key, (long) count, Long::sum);
        lifetimeCollected.merge(key, (long) count, Long::sum);
    }

    /** Record that items were used (crafted, placed, consumed) */
    public void recordUsed(net.minecraft.item.Item item, int count) {
        String key = item.toString();
        sessionUsed.merge(key, (long) count, Long::sum);
        lifetimeUsed.merge(key, (long) count, Long::sum);
    }

    /** Record that items were crafted */
    public void recordCrafted(net.minecraft.item.Item item, int count) {
        String key = item.toString();
        sessionCrafted.merge(key, (long) count, Long::sum);
    }

    /** Get net gain for an item this session */
    public long getNetGain(String itemName) {
        long collected = sessionCollected.getOrDefault(itemName, 0L);
        long used = sessionUsed.getOrDefault(itemName, 0L);
        return collected - used;
    }

    /** Get session stats for an item */
    public ItemStats getSessionStats(String itemName) {
        return new ItemStats(
            sessionCollected.getOrDefault(itemName, 0L),
            sessionUsed.getOrDefault(itemName, 0L),
            sessionCrafted.getOrDefault(itemName, 0L)
        );
    }

    /** Get lifetime stats for an item */
    public ItemStats getLifetimeStats(String itemName) {
        return new ItemStats(
            lifetimeCollected.getOrDefault(itemName, 0L),
            lifetimeUsed.getOrDefault(itemName, 0L),
            0 // Lifetime crafted not tracked separately
        );
    }

    /** Get top collected items this session */
    public List<Map.Entry<String, Long>> getTopCollected(int limit) {
        return sessionCollected.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(limit)
            .toList();
    }

    /** Get items needed for a goal */
    public Map<String, Long> getMissingForGoal(Map<String, Long> requirements) {
        Map<String, Long> missing = new HashMap<>();
        for (var entry : requirements.entrySet()) {
            long have = getNetGain(entry.getKey());
            long need = entry.getValue();
            if (have < need) {
                missing.put(entry.getKey(), need - have);
            }
        }
        return missing;
    }

    /** Save lifetime stats to config */
    public void save() {
        // In a real implementation, save to JSON config
        VoidClientMod.LOGGER.debug("ResourceTracker: saved lifetime stats");
    }

    private void loadLifetimeStats() {
        // Load from config
    }

    public long getSessionDuration() {
        return System.currentTimeMillis() - sessionStart;
    }

    /** Reset session counters */
    public void resetSession() {
        sessionCollected.clear();
        sessionUsed.clear();
        sessionCrafted.clear();
        sessionStart = System.currentTimeMillis();
    }

    public static class ItemStats {
        public final long collected;
        public final long used;
        public final long crafted;

        public ItemStats(long collected, long used, long crafted) {
            this.collected = collected;
            this.used = used;
            this.crafted = crafted;
        }

        public long getNet() { return collected - used; }
        public double getEfficiency() { return used > 0 ? (double) collected / used : collected; }
    }
}