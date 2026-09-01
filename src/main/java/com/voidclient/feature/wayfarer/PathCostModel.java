package com.voidclient.feature.wayfarer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

/**
 * BLACK_MILK Feature 5 (WAYFARER) — the stamina-aware cost model.
 *
 * <p>»Computes a path AND estimates arrival time considering current
 * food level, sprint status, and per-biome cost.« The plan's risk
 * notes honored: sprint bias capped at the first 200 blocks for ETA
 * (recompute after), and READ-ONLY — this model never moves the
 * player.</p>
 */
public final class PathCostModel {

    private PathCostModel() {}

    // ---------------- travel speeds (blocks per second) ----------------

    /** Vanilla walk speed on flat ground (blocks/sec). */
    static final double WALK_BPS = 4.317;
    /** Sprint adds ~30%. */
    static final double SPRINT_MULT = 1.3;
    /** Blocks of sprint per food point (vanilla: 1 hunger per ~40m sprinted). */
    static final double BLOCKS_PER_FOOD_POINT = 40.0;

    /**
     * ETA in seconds for a path of {@code pathBlocks} at the player's
     * current food level, honoring the sprint-bias cap (first 200
     * blocks) from the plan's risk note.
     */
    public static double etaSeconds(int pathBlocks, int foodPoints) {
        if (pathBlocks <= 0) return 0;
        // Sprint budget from food: each food point funds ~40 blocks of sprint.
        double sprintBudget = foodPoints * BLOCKS_PER_FOOD_POINT;
        // Cap the sprint distance at 200 blocks (the plan's sprint-bias
        // fix: beyond that the ETA is unreliable without recompute).
        double sprintDist = Math.min(200.0, Math.min(sprintBudget, pathBlocks));
        double walkDist = pathBlocks - sprintDist;
        return sprintDist / (WALK_BPS * SPRINT_MULT) + walkDist / WALK_BPS;
    }

    // ---------------- per-biome cost multipliers ----------------

    /**
     * Time multiplier for a biome (1.0 = plains-normal). Values are
     * conservative (favor slower) — an ETA that over-delivers beats
     * one that under-delivers.
     */
    public static double biomeMultiplier(String biome) {
        if (biome == null) return 1.0;
        String b = biome.toLowerCase(java.util.Locale.ROOT);
        if (b.contains("swamp")) return 1.6;
        if (b.contains("jungle")) return 1.4;
        if (b.contains("snow") || b.contains("ice") || b.contains("frozen")) return 1.3;
        if (b.contains("desert")) return 1.2;
        if (b.contains("mountain") || b.contains("peak")) return 1.7;
        if (b.contains("ocean") || b.contains("river") || b.contains("beach")) return 1.5;
        if (b.contains("forest") || b.contains("birch") || b.contains("dark")) return 1.15;
        if (b.contains("nether")) return 1.5;
        return 1.0;
    }

    // ---------------- food-risk analysis ----------------

    /** The plan's example warning: 'You'll run out of food 30 seconds
     *  before arrival — eat first.' */
    public record EtaReport(double etaSeconds, String warning, boolean willRunDry) {}

    /**
     * Full ETA analysis: base path ETA, the player's sprint-fueled ETA,
     * and the run-dry warning if food funds less sprint than the path
     * needs.
     */
    public static EtaReport analyze(int pathBlocks, int foodPoints, String startBiome) {
        double base = etaSeconds(pathBlocks, foodPoints);
        double mult = biomeMultiplier(startBiome);
        double adjusted = base * mult;

        // Food run-dry check: does the sprint budget die before arrival?
        double foodFundedDistance = foodPoints * BLOCKS_PER_FOOD_POINT;
        boolean runDry = foodFundedDistance < pathBlocks;
        String warning = null;
        if (runDry && foodPoints < 20) {
            double distanceShort = pathBlocks - foodFundedDistance;
            // Time you'd be walking starved at the tail end.
            double starveSeconds = Math.max(0, distanceShort) / WALK_BPS;
            warning = "You'll run out of food ~" + (int) Math.ceil(starveSeconds)
                + "s before arrival — eat first.";
        }
        return new EtaReport(adjusted, warning, runDry);
    }

    /** Convenience: analyze from live player state. Read-only. */
    public static EtaReport analyzeLive(PlayerEntity player, int pathBlocks) {
        try {
            int food = player.getHungerManager().getFoodLevel();
            String biome = "plains";
            try {
                var key = player.getWorld().getBiome(player.getBlockPos()).getKey();
                biome = key.map(k -> k.getValue().getPath()).orElse("plains");
            } catch (Exception ignored) {}
            return analyze(pathBlocks, food, biome);
        } catch (Throwable headless) {
            return analyze(pathBlocks, 20, "plains");
        }
    }
}