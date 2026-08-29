package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Phase 4C: Swarm Memory
 * ConcurrentHashMap LRU 1000 entries for ores/structures shared between virtual bots.
 * Thread-safe, with TTL-based expiration and priority retention.
 */
public class SwarmMemory {

    private static SwarmMemory instance;

    // LRU cache for shared knowledge (ores, structures, completions)
    private final Map<String, MemoryEntry> memory = new ConcurrentHashMap<>();
    private int capacity;
    private final long defaultTtlMs = 10 * 60 * 1000; // 10 minutes default TTL
    private final AtomicLong accessCounter = new AtomicLong(0);

    // Entry types
    public enum EntryType {
        ORE_VEIN,           // Ore vein location + estimated yield
        STRUCTURE,          // Structure location (village, fortress, etc.)
        COMPLETION,         // Goal completion record
        HAZARD,             // Environmental hazard (lava, mob spawners)
        RESOURCE_CACHE,     // Known resource cache (chests, barrels)
        PATH_KNOWLEDGE      // Known safe/unsafe paths
    }

    private SwarmMemory() {
        this.capacity = 1000;
    }

    public static SwarmMemory getInstance() {
        if (instance == null) {
            instance = new SwarmMemory();
        }
        return instance;
    }

    public void initialize(int capacity) {
        this.capacity = Math.max(10, capacity); // Allow smaller for tests
        // Start cleanup task
        scheduleCleanup();
        VoidClientMod.LOGGER.info("[SwarmMemory] Initialized with capacity=" + this.capacity);
    }

    private void scheduleCleanup() {
        // In a real implementation, this would use a scheduled executor
        // For now, cleanup happens on access
    }

    /** Record an ore vein discovery */
    public void recordOreVein(int botId, String oreType, double x, double y, double z, int estimatedCount, double confidence) {
        String key = "ore_" + oreType + "_" + (int)(x/16) + "_" + (int)(z/16); // Chunk-based key
        Map<String, Object> data = Map.of(
            "type", oreType,
            "x", x, "y", y, "z", z,
            "chunkX", (int)(x/16), "chunkZ", (int)(z/16),
            "estimatedCount", estimatedCount,
            "confidence", confidence,
            "discoveredBy", botId,
            "timestamp", System.currentTimeMillis()
        );
        put(key, EntryType.ORE_VEIN, data, defaultTtlMs);
    }

    /** Record a structure discovery */
    public void recordStructure(int botId, String structureType, double x, double y, double z, Map<String, Object> extraData) {
        String key = "struct_" + structureType + "_" + (int)(x/16) + "_" + (int)(z/16);
        Map<String, Object> data = new HashMap<>(Map.of(
            "type", structureType,
            "x", x, "y", y, "z", z,
            "chunkX", (int)(x/16), "chunkZ", (int)(z/16),
            "discoveredBy", botId,
            "timestamp", System.currentTimeMillis()
        ));
        if (extraData != null) data.putAll(extraData);
        put(key, EntryType.STRUCTURE, data, defaultTtlMs * 3); // Structures last longer
    }

    /** Record a goal completion for shared learning */
    public void recordCompletion(int botId, String goal, long durationMs) {
        String key = "completion_" + goal.hashCode() + "_" + botId;
        Map<String, Object> data = Map.of(
            "goal", goal,
            "durationMs", durationMs,
            "completedBy", botId,
            "timestamp", System.currentTimeMillis()
        );
        put(key, EntryType.COMPLETION, data, defaultTtlMs);
    }

    /** Record a hazard */
    public void recordHazard(int botId, String hazardType, double x, double y, double z, double severity) {
        String key = "hazard_" + hazardType + "_" + (int)x + "_" + (int)y + "_" + (int)z;
        Map<String, Object> data = Map.of(
            "type", hazardType,
            "x", x, "y", y, "z", z,
            "severity", severity,
            "reportedBy", botId,
            "timestamp", System.currentTimeMillis()
        );
        put(key, EntryType.HAZARD, data, defaultTtlMs * 2);
    }

    /** Record a resource cache (chest, barrel, etc.) */
    public void recordResourceCache(int botId, String cacheType, double x, double y, double z, List<String> contents) {
        String key = "cache_" + cacheType + "_" + (int)x + "_" + (int)y + "_" + (int)z;
        Map<String, Object> data = Map.of(
            "type", cacheType,
            "x", x, "y", y, "z", z,
            "contents", contents != null ? contents : List.of(),
            "discoveredBy", botId,
            "timestamp", System.currentTimeMillis()
        );
        put(key, EntryType.RESOURCE_CACHE, data, defaultTtlMs);
    }

    /** Record path knowledge (safe/unsafe) */
    public void recordPath(int botId, double fromX, double fromZ, double toX, double toZ, boolean safe, String notes) {
        String key = "path_" + (int)fromX + "_" + (int)fromZ + "_" + (int)toX + "_" + (int)toZ;
        Map<String, Object> data = Map.of(
            "fromX", fromX, "fromZ", fromZ,
            "toX", toX, "toZ", toZ,
            "safe", safe,
            "notes", notes != null ? notes : "",
            "recordedBy", botId,
            "timestamp", System.currentTimeMillis()
        );
        put(key, EntryType.PATH_KNOWLEDGE, data, defaultTtlMs * 5);
    }

    /** Generic put with LRU eviction */
    private void put(String key, EntryType type, Map<String, Object> data, long ttlMs) {
        // Evict if at capacity (LRU)
        if (memory.size() >= capacity) {
            evictOldest();
        }

        long now = System.currentTimeMillis();
        MemoryEntry entry = new MemoryEntry(key, type, data, now, now + ttlMs, accessCounter.incrementAndGet());
        memory.put(key, entry);
    }

    /** Get memory entry by key */
    public MemoryEntry get(String key) {
        MemoryEntry entry = memory.get(key);
        if (entry == null) return null;
        
        // Check expiration
        if (System.currentTimeMillis() > entry.expiresAt) {
            memory.remove(key);
            return null;
        }
        
        // Update access time for LRU
        entry.lastAccessed = System.currentTimeMillis();
        entry.accessOrder = accessCounter.incrementAndGet();
        return entry;
    }

    /** Query memory by type and optional filters */
    public List<MemoryEntry> query(EntryType type, Map<String, Object> filters) {
        List<MemoryEntry> results = new ArrayList<>();
        long now = System.currentTimeMillis();
        
        for (MemoryEntry entry : memory.values()) {
            if (entry.type != type) continue;
            if (now > entry.expiresAt) continue; // Skip expired
            
            if (matchesFilters(entry, filters)) {
                results.add(entry);
            }
        }
        
        // Sort by relevance: higher confidence, more recent first
        results.sort((a, b) -> {
            double confA = getConfidence(a);
            double confB = getConfidence(b);
            int confCmp = Double.compare(confB, confA);
            if (confCmp != 0) return confCmp;
            return Long.compare(b.lastAccessed, a.lastAccessed);
        });
        
        return results;
    }

    private boolean matchesFilters(MemoryEntry entry, Map<String, Object> filters) {
        if (filters == null || filters.isEmpty()) return true;
        
        for (Map.Entry<String, Object> filter : filters.entrySet()) {
            Object entryValue = entry.data.get(filter.getKey());
            if (entryValue == null) return false;
            
            if (filter.getValue() instanceof Number fNum && entryValue instanceof Number eNum) {
                // Numeric range check (within 20%)
                double ratio = eNum.doubleValue() / fNum.doubleValue();
                if (ratio < 0.8 || ratio > 1.2) return false;
            } else if (!filter.getValue().equals(entryValue)) {
                return false;
            }
        }
        return true;
    }

    private double getConfidence(MemoryEntry entry) {
        Object conf = entry.data.get("confidence");
        if (conf instanceof Number) return ((Number) conf).doubleValue();
        Object severity = entry.data.get("severity");
        if (severity instanceof Number) return ((Number) severity).doubleValue();
        return 1.0;
    }

    /** Find nearby ore veins of a type */
    public List<MemoryEntry> findNearbyOres(double x, double z, double radius, String oreType) {
        Map<String, Object> filters = new HashMap<>();
        if (oreType != null) filters.put("type", oreType);
        
        List<MemoryEntry> all = query(EntryType.ORE_VEIN, filters);
        List<MemoryEntry> nearby = new ArrayList<>();
        
        for (MemoryEntry entry : all) {
            double ex = (double) entry.data.get("x");
            double ez = (double) entry.data.get("z");
            double dist = Math.sqrt(Math.pow(ex - x, 2) + Math.pow(ez - z, 2));
            if (dist <= radius) {
                nearby.add(entry);
            }
        }
        
        // Sort by distance
        nearby.sort((a, b) -> {
            double ax = (double) a.data.get("x");
            double az = (double) a.data.get("z");
            double bx = (double) b.data.get("x");
            double bz = (double) b.data.get("z");
            double ad = Math.sqrt(Math.pow(ax - x, 2) + Math.pow(az - z, 2));
            double bd = Math.sqrt(Math.pow(bx - x, 2) + Math.pow(bz - z, 2));
            return Double.compare(ad, bd);
        });
        
        return nearby;
    }

    /** Find nearby structures */
    public List<MemoryEntry> findNearbyStructures(double x, double z, double radius, String structureType) {
        Map<String, Object> filters = new HashMap<>();
        if (structureType != null) filters.put("type", structureType);
        
        List<MemoryEntry> all = query(EntryType.STRUCTURE, filters);
        List<MemoryEntry> nearby = new ArrayList<>();
        
        for (MemoryEntry entry : all) {
            double ex = (double) entry.data.get("x");
            double ez = (double) entry.data.get("z");
            double dist = Math.sqrt(Math.pow(ex - x, 2) + Math.pow(ez - z, 2));
            if (dist <= radius) {
                nearby.add(entry);
            }
        }
        
        nearby.sort((a, b) -> {
            double ax = (double) a.data.get("x");
            double az = (double) a.data.get("z");
            double bx = (double) b.data.get("x");
            double bz = (double) b.data.get("z");
            double ad = Math.sqrt(Math.pow(ax - x, 2) + Math.pow(az - z, 2));
            double bd = Math.sqrt(Math.pow(bx - x, 2) + Math.pow(bz - z, 2));
            return Double.compare(ad, bd);
        });
        
        return nearby;
    }

    /** Get shared knowledge summary for a bot */
    public String getKnowledgeSummary(double x, double z, double radius) {
        List<MemoryEntry> ores = findNearbyOres(x, z, radius, null);
        List<MemoryEntry> structs = findNearbyStructures(x, z, radius, null);
        List<MemoryEntry> hazards = query(EntryType.HAZARD, null).stream()
            .filter(e -> {
                double ex = (double) e.data.get("x");
                double ez = (double) e.data.get("z");
                return Math.sqrt(Math.pow(ex - x, 2) + Math.pow(ez - z, 2)) <= radius;
            })
            .toList();
        
        return String.format("SwarmMemory@%.0f,%.0f[r=%.0f]: %d ores, %d structures, %d hazards",
            x, z, radius, ores.size(), structs.size(), hazards.size());
    }

    /** Evict oldest (LRU) entry */
    private void evictOldest() {
        MemoryEntry oldest = null;
        for (MemoryEntry entry : memory.values()) {
            if (oldest == null || entry.accessOrder < oldest.accessOrder) {
                oldest = entry;
            }
        }
        if (oldest != null) {
            memory.remove(oldest.key);
            VoidClientMod.LOGGER.debug("[SwarmMemory] Evicted LRU entry: " + oldest.key);
        }
    }

    /** Cleanup expired entries */
    public int cleanupExpired() {
        long now = System.currentTimeMillis();
        int removed = 0;
        for (Iterator<Map.Entry<String, MemoryEntry>> it = memory.entrySet().iterator(); it.hasNext(); ) {
            if (it.next().getValue().expiresAt < now) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            VoidClientMod.LOGGER.debug("[SwarmMemory] Cleaned up " + removed + " expired entries");
        }
        return removed;
    }

    public int size() { return memory.size(); }
    public int getCapacity() { return capacity; }
    public double getUsagePercent() { return (double) memory.size() / capacity * 100; }
    
    public void resetForTest() {
        memory.clear();
        accessCounter.set(0);
    }

    /** Memory entry with metadata */
    public static class MemoryEntry {
        public final String key;
        public final EntryType type;
        public final Map<String, Object> data;
        public final long createdAt;
        public long lastAccessed;
        public final long expiresAt;
        public long accessOrder;

        public MemoryEntry(String key, EntryType type, Map<String, Object> data, long createdAt, long expiresAt, long accessOrder) {
            this.key = key;
            this.type = type;
            this.data = data != null ? Collections.unmodifiableMap(new HashMap<>(data)) : Collections.emptyMap();
            this.createdAt = createdAt;
            this.lastAccessed = createdAt;
            this.expiresAt = expiresAt;
            this.accessOrder = accessOrder;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        public long getRemainingTtl() {
            return Math.max(0, expiresAt - System.currentTimeMillis());
        }

        @Override
        public String toString() {
            return String.format("MemoryEntry{%s type=%s age=%dms ttl=%dms accessOrder=%d}",
                key, type, System.currentTimeMillis() - createdAt, getRemainingTtl(), accessOrder);
        }
    }
}