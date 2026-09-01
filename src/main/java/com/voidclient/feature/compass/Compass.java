package com.voidclient.feature.compass;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * BLACK_MILK Feature 3 (COMPASS) — the first-spawn assistant.
 *
 * <p>»First 5 minutes after spawning in a new world, a subtle HUD marker
 * points toward useful things: nearest village, ocean, or cave entrance.
 * Marker fades after 5 minutes OR after the player visits 3 distinct
 * biomes.« JourneyMap's starting point is static; COMPASS is
 * goal-driven.</p>
 *
 * <p>Singleplayer/LAN only — enforced at the command handler per the
 * plan's single-player policy. Goal-finding uses only loaded chunks
 * (no chunk-generating scans); when nothing is found within range, the
 * marker falls back to "explore any direction" per the plan's risk
 * note.</p>
 */
public final class Compass {

    private Compass() {}

    // ---------------- session state ----------------

    private static boolean active;
    private static long activatedAt;
    private static final Set<String> distinctBiomes = new HashSet<>();
    private static Goal currentGoal;
    private static int recheckCooldownTicks;

    /** The current target the marker points at. */
    public record Goal(String label, String kind, int x, int z) {}

    // ---------------- lifecycle ----------------

    /** Activate (called on world join when the session is fresh). */
    public static void activate() {
        active = true;
        activatedAt = System.currentTimeMillis();
        distinctBiomes.clear();
        currentGoal = null;
        recheckCooldownTicks = 0;
    }

    public static void deactivate() {
        active = false;
        currentGoal = null;
    }

    public static boolean isActive() {
        return active;
    }

    public static Goal currentGoal() {
        return currentGoal;
    }

    /** SILK_LACQUER Wave 1 (WIRING): exposure for the HUD's 30s fade-out. */
    public static long activatedAt() {
        return activatedAt;
    }

    /** Whether the five-minute window has elapsed. */
    public static boolean timedOut() {
        return System.currentTimeMillis() - activatedAt >= 5 * 60_000L;
    }

    /** The plan's second exit: 3 distinct biomes visited. */
    public static boolean biomeQuotaMet() {
        return distinctBiomes.size() >= 3;
    }

    // ---------------- per-tick driver (called from the client tick) ----------------

    /**
     * Track the biome quota + refresh the goal. Cheap: the biome read is
     * one registry lookup per tick; the goal scan runs at most every
     * 100 ticks (5s) and only over already-loaded chunks.
     */
    public static void tick(MinecraftClient mc) {
        if (!active) return;
        try {
            if (mc.player == null || mc.world == null) return;

            // Biome quota tracking
            String biome = biomeAt(mc, mc.player.getBlockPos());
            if (biome != null) distinctBiomes.add(biome);
            if (biomeQuotaMet() || timedOut()) {
                deactivate();
                VoidClientMod.LOGGER.info("[Compass] deactivated ("
                    + (biomeQuotaMet() ? "3 biomes visited" : "5 minutes elapsed") + ")");
                return;
            }

            // Goal re-scan every 100 ticks
            if (--recheckCooldownTicks <= 0) {
                recheckCooldownTicks = 100;
                currentGoal = GoalFinder.findGoal(mc, 500);
            }
        } catch (Throwable ignored) {
            // Read-only assist: never disturb the game.
        }
    }

    static void noteBiomeVisited(String biome) {
        if (biome != null) distinctBiomes.add(biome);
    }

    // ---------------- helpers ----------------

    private static String biomeAt(MinecraftClient mc, BlockPos pos) {
        try {
            var key = mc.world.getBiome(pos).getKey();
            return key.map(k -> k.getValue().getPath()).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }
}