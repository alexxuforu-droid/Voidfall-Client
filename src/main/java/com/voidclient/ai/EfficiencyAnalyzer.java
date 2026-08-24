package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.concurrent.*;

/**
 * Efficiency Analyzer (Phase 3.1): Measures module performance and suggests optimizations.
 */
public class EfficiencyAnalyzer {

    private static EfficiencyAnalyzer instance;

    private final Map<String, ModuleMetrics> moduleMetrics = new ConcurrentHashMap<>();
    private final Map<String, List<Double>> hourlyRates = new ConcurrentHashMap<>();
    private long lastAnalysis = 0;

    private EfficiencyAnalyzer() {}

    public static EfficiencyAnalyzer getInstance() {
        if (instance == null) {
            instance = new EfficiencyAnalyzer();
        }
        return instance;
    }

    public void analyze() {
        long now = System.currentTimeMillis();
        if (now - lastAnalysis < 60000) return; // Analyze every minute
        lastAnalysis = now;

        ModuleManager manager = ModuleManager.getInstance();
        for (Module module : manager.getModules()) {
            if (module.isEnabled()) {
                analyzeModule(module);
            }
        }

        // Generate recommendations
        generateRecommendations();
    }

    private void analyzeModule(Module module) {
        String name = module.getName();
        ModuleMetrics metrics = moduleMetrics.computeIfAbsent(name, k -> new ModuleMetrics());

        // Record uptime
        metrics.totalUptime += 1; // 1 minute increments

        // Get module-specific stats — direct getters, no reflection (genocide)
        try {
            switch (module.getName()) {
                case "Mob Grinder" -> {
                    var m = (com.voidclient.module.combat.MobGrinderModule) module;
                    metrics.itemsPerHour = m.getKillCount() * 60.0;
                }
                case "Auto Brew", "Auto Brewer" -> {
                    var m = (com.voidclient.module.crafting.AutoBrewerModule) module;
                    try { metrics.itemsPerHour = m.getPotionsBrewed() * 60.0; } catch (NoSuchMethodError e) { metrics.itemsPerHour = 0; VoidClientMod.LOGGER.debug("AutoBrewer no getter", e); }
                }
                case "Auto Smelt" -> {
                    var m = (com.voidclient.module.mining.AutoSmeltModule) module;
                    try { metrics.itemsPerHour = m.getItemsSmelted() * 60.0; } catch (NoSuchMethodError e) { metrics.itemsPerHour = 0; }
                }
                case "Vein Miner" -> {
                    var m = (com.voidclient.module.mining.VeinMinerModule) module;
                    try { metrics.itemsPerHour = m.getBlocksMined() * 60.0; } catch (NoSuchMethodError e) { metrics.itemsPerHour = 0; }
                }
                case "TNT Quarry" -> {
                    var m = (com.voidclient.module.mining.TNTQuarryModule) module;
                    try { metrics.itemsPerHour = m.getBlocksMined() * 60.0; } catch (NoSuchMethodError e) { metrics.itemsPerHour = 0; }
                }
                default -> {
                    // Generic: no specific getter available
                    metrics.itemsPerHour = 0; // TODO: add getProgress() to Module base or per-module getters
                }
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("Efficiency analyze failed for " + module.getName(), e);
            metrics.itemsPerHour = 0;
        }

        // Record hourly rate
        hourlyRates.computeIfAbsent(module.getName(), k -> new ArrayList<>()).add(metrics.itemsPerHour);
        if (hourlyRates.get(module.getName()).size() > 60) {
            hourlyRates.get(module.getName()).remove(0); // Keep last hour
        }

        // Calculate trends
        metrics.trend = calculateTrend(hourlyRates.get(module.getName()));
        metrics.avgItemsPerHour = hourlyRates.get(module.getName()).stream()
            .mapToDouble(Double::doubleValue).average().orElse(0);

        // Check for issues
        if (metrics.itemsPerHour < metrics.avgItemsPerHour * 0.5 && metrics.totalUptime > 10) {
            metrics.issues.add("Performance dropped below 50% of average");
        }
    }

    private double calculateTrend(List<Double> rates) {
        if (rates.size() < 2) return 0;
        double first = rates.get(0);
        double last = rates.get(rates.size() - 1);
        return (last - first) / first;
    }

    private void generateRecommendations() {
        List<Recommendation> recommendations = new ArrayList<>();

        for (var entry : moduleMetrics.entrySet()) {
            ModuleMetrics m = entry.getValue();
            
            if (m.totalUptime > 5) { // Only after 5 minutes
                if (m.itemsPerHour < 10 && m.totalUptime > 30) {
                    recommendations.add(new Recommendation(
                        Recommendation.Type.LOW_EFFICIENCY,
                        entry.getKey(),
                        "Module producing <10 items/hour after 30 min. Check configuration or resource availability.",
                        Recommendation.Priority.HIGH
                    ));
                }
                
                if (m.trend < -0.3) {
                    recommendations.add(new Recommendation(
                        Recommendation.Type.DECLINING_PERFORMANCE,
                        entry.getKey(),
                        "Performance declining (" + String.format("%.0f", m.trend * 100) + "%). Check for resource depletion or blockages.",
                        Recommendation.Priority.MEDIUM
                    ));
                }

                if (m.avgItemsPerHour > 1000) {
                    recommendations.add(new Recommendation(
                        Recommendation.Type.HIGH_EFFICIENCY,
                        entry.getKey(),
                        "Excellent performance (" + String.format("%.0f", m.avgItemsPerHour) + "/hr). Consider scaling up.",
                        Recommendation.Priority.LOW
                    ));
                }
            }
        }

        // Output top recommendations
        for (Recommendation r : recommendations) {
            if (r.priority == Recommendation.Priority.HIGH) {
                VoidClientMod.LOGGER.warn("AI Recommendation: " + r.module + " - " + r.message);
            }
        }
    }

    public Map<String, ModuleMetrics> getAllMetrics() {
        return Collections.unmodifiableMap(moduleMetrics);
    }

    public ModuleMetrics getMetrics(String moduleName) {
        return moduleMetrics.get(moduleName);
    }

    public static class ModuleMetrics {
        public double itemsPerHour = 0;
        public double avgItemsPerHour = 0;
        public double trend = 0; // -1 to 1
        public long totalUptime = 0; // minutes
        public List<String> issues = new ArrayList<>();
        public Map<String, Object> configSnapshot = new HashMap<>();
    }

    public static class Recommendation {
        public enum Type { LOW_EFFICIENCY, DECLINING_PERFORMANCE, HIGH_EFFICIENCY, CONFIG_SUGGESTION, RESOURCE_DEPLETION }
        public enum Priority { LOW, MEDIUM, HIGH, CRITICAL }

        public final Type type;
        public final String module;
        public final String message;
        public final Priority priority;
        public final long timestamp = System.currentTimeMillis();

        public Recommendation(Type type, String module, String message, Priority priority) {
            this.type = type;
            this.module = module;
            this.message = message;
            this.priority = priority;
        }
    }

    private static Object getFieldValue(Object obj, String fieldName, Object defaultValue) {
        try {
            java.lang.reflect.Field field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(obj);
        } catch (Exception e) {
            return defaultValue;
        }
    }
}