package com.voidclient.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class Statistics {
    
    private static Statistics instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    // Stats
    public int cropsHarvested = 0;
    public int treesChopped = 0;
    public int animalsBred = 0;
    public int itemsCollected = 0;
    public int mobsKilled = 0;
    public int xpGained = 0;
    public int blocksMined = 0;
    public int oresFound = 0;
    public int diamondsFound = 0;
    public int blocksPlaced = 0;
    public int structuresBuilt = 0;
    public int blocksTraveled = 0;
    public int itemsCrafted = 0;
    public int potionsBrewed = 0;
    public int itemsSmelted = 0;
    public int toolsBroken = 0;
    public int foodConsumed = 0;
    
    // Sprint 7 — Session tracking (LRU caps to prevent leak)
    public long sessionStart = System.currentTimeMillis();
    public long sessionUptime = 0;
    public double distanceTraveled = 0;
    private double lastX, lastZ;
    public Map<String, Integer> perModuleItems = new HashMap<>();
    public Map<Long, Integer> hourlyYield = new LinkedHashMap<Long, Integer>(24, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Integer> e) { return size() > 24; }
    };
    public List<SessionRecord> sessionHistory = new ArrayList<>();
    public Map<String, Long> milestones = new HashMap<>();
    public Map<String, Long> leaderboard = new HashMap<>();

    public static class SessionRecord {
        public long start, end;
        public int blocksMined, mobsKilled, diamondsFound, xpGained;
        public double distance;
        public SessionRecord(long start, long end, int blocksMined, int mobsKilled, int diamondsFound, int xpGained, double distance) {
            this.start=start; this.end=end; this.blocksMined=blocksMined; this.mobsKilled=mobsKilled; this.diamondsFound=diamondsFound; this.xpGained=xpGained; this.distance=distance;
        }
    }

    private Statistics() { lastX = 0; lastZ = 0; }
    
    public static Statistics getInstance() {
        if (instance == null) instance = load();
        return instance;
    }
    
    private static Path getStatsPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/statistics.json");
    }
    
    public void save() {
        try {
            Path path = getStatsPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this));
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to save statistics", e);
        }
    }
    
    private static Statistics load() {
        try {
            Path path = getStatsPath();
            if (Files.exists(path)) {
                String json = Files.readString(path);
                return GSON.fromJson(json, Statistics.class);
            }
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to load statistics", e);
        }
        return new Statistics();
    }

    public void tick() {
        sessionUptime = System.currentTimeMillis() - sessionStart;
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player != null) {
                double dx = mc.player.getX() - lastX;
                double dz = mc.player.getZ() - lastZ;
                double d = Math.sqrt(dx*dx+dz*dz);
                if (d < 10) distanceTraveled += d;
                lastX = mc.player.getX(); lastZ = mc.player.getZ();
            }
        } catch (Exception e) { VoidClientMod.LOGGER.debug("Statistics tick failed", e); }
        long hourKey = System.currentTimeMillis() / 3600000;
        hourlyYield.put(hourKey, hourlyYield.getOrDefault(hourKey, 0) + 1);
        checkMilestones();
    }

    private void checkMilestones() {
        checkMilestone("First Diamond", diamondsFound >= 1);
        checkMilestone("100 Blocks", blocksMined >= 100);
        checkMilestone("1000 Blocks", blocksMined >= 1000);
        checkMilestone("100 Mob Kills", mobsKilled >= 100);
    }

    private void checkMilestone(String name, boolean achieved) {
        if (achieved && !milestones.containsKey(name)) {
            milestones.put(name, System.currentTimeMillis());
            com.voidclient.notification.NotificationManager.getInstance().success("Milestone: " + name + "!");
            VoidClientMod.LOGGER.info("Milestone achieved: " + name);
            try { com.voidclient.integration.IntegrationManager.getInstance().screenshotMilestone(name); } catch (Exception e) { VoidClientMod.LOGGER.debug("Screenshot milestone failed", e); }
            save();
            updateLeaderboard();
        }
    }

    private void updateLeaderboard() {
        leaderboard.put("fastest_diamond", Math.min(leaderboard.getOrDefault("fastest_diamond", Long.MAX_VALUE), sessionUptime));
        leaderboard.put("most_blocks_hour", Math.max(leaderboard.getOrDefault("most_blocks_hour", 0L), (long)(blocksMined * 3600000.0 / Math.max(1, sessionUptime))));
        leaderboard.put("total_playtime", leaderboard.getOrDefault("total_playtime", 0L) + sessionUptime);
        save();
    }

    public void endSession() {
        sessionHistory.add(new SessionRecord(sessionStart, System.currentTimeMillis(), blocksMined, mobsKilled, diamondsFound, xpGained, distanceTraveled));
        if (sessionHistory.size() > 20) sessionHistory.remove(0);
        try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("voidfall/sessions");
            Files.createDirectories(dir);
            String name = "session-" + System.currentTimeMillis() + ".json";
            Files.writeString(dir.resolve(name), GSON.toJson(sessionHistory.get(sessionHistory.size()-1)));
        } catch (Exception e) { VoidClientMod.LOGGER.error("Failed to save session", e); }
        save();
    }

    public String getDashboardString() {
        double minutes = sessionUptime / 60000.0;
        double blocksPerMin = minutes > 0 ? blocksMined / minutes : 0;
        double itemsPerMin = minutes > 0 ? itemsCollected / minutes : 0;
        return String.format("Uptime: %02d:%02d | Blocks/min: %.1f | Mobs: %d | Diamonds: %d | XP: %d | Dist: %.0f | Items/min: %.1f",
            (int)(sessionUptime/60000), (int)(sessionUptime%60000/1000), blocksPerMin, mobsKilled, diamondsFound, xpGained, distanceTraveled, itemsPerMin);
    }

    public Map<String, Double> getEfficiencyReport() {
        Map<String, Double> report = new HashMap<>();
        double minutes = Math.max(1, sessionUptime / 60000.0);
        report.put("blocks_per_min", blocksMined / minutes);
        report.put("items_per_min", itemsCollected / minutes);
        report.put("xp_per_min", xpGained / minutes);
        for (var e : perModuleItems.entrySet()) report.put(e.getKey() + "_per_min", e.getValue() / minutes);
        return report;
    }

    public String exportCSV() {
        StringBuilder sb = new StringBuilder("timestamp,metric,value\n");
        sb.append(System.currentTimeMillis()).append(",blocksMined,").append(blocksMined).append("\n");
        sb.append(System.currentTimeMillis()).append(",mobsKilled,").append(mobsKilled).append("\n");
        sb.append(System.currentTimeMillis()).append(",diamondsFound,").append(diamondsFound).append("\n");
        sb.append(System.currentTimeMillis()).append(",xpGained,").append(xpGained).append("\n");
        return sb.toString();
    }

    public String exportJSON() { return GSON.toJson(this); }
    
    // Increment helpers
    public void addCropsHarvested(int n) { cropsHarvested += n; itemsCollected += n; }
    public void addTreesChopped(int n) { treesChopped += n; itemsCollected += n; }
    public void addMobsKilled(int n) { mobsKilled += n; }
    public void addXpGained(int n) { xpGained += n; }
    public void addBlocksMined(int n) { blocksMined += n; }
    public void addOresFound(int n) { oresFound += n; }
    public void addBlocksPlaced(int n) { blocksPlaced += n; }
    public void addItemsCrafted(int n) { itemsCrafted += n; }
    public void addItemsSmelted(int n) { itemsSmelted += n; }
    public void addFoodConsumed(int n) { foodConsumed += n; }
    public void addToolsBroken(int n) { toolsBroken += n; }
    
    public void reset() {
        cropsHarvested = 0; treesChopped = 0; animalsBred = 0; itemsCollected = 0;
        mobsKilled = 0; xpGained = 0; blocksMined = 0; oresFound = 0;
        diamondsFound = 0; blocksPlaced = 0; structuresBuilt = 0;
        blocksTraveled = 0; itemsCrafted = 0; potionsBrewed = 0;
        itemsSmelted = 0; toolsBroken = 0; foodConsumed = 0;
        save();
    }
}
