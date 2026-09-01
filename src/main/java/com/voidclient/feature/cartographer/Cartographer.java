package com.voidclient.feature.cartographer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.WorldChunk;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BLACK_MILK Feature 7 (CARTOGRAPHER) — the auto-filling map.
 *
 * <p>»As the player walks, a chunk-grid map fills in. Each chunk is
 * colored by dominant biome with elevation tinting. Exportable as PNG.
 * No data leaves the client.«</p>
 *
 * <p>Sampling piggybacks the world tick: every 20 ticks, loaded chunks
 * near the player get one cheap sample (biome id at center + surface
 * height). The plan's risk note honored: explored area capped at 50k
 * chunk samples with a warn-toast above 80%.</p>
 */
public final class Cartographer {

    private Cartographer() {}

    /** Hard cap on stored chunk samples (the plan: 50k chunks). */
    static final int MAX_CHUNK_SAMPLES = 50_000;
    /** Warn at 80% of the cap. */
    static final int WARN_THRESHOLD = (int) (MAX_CHUNK_SAMPLES * 0.8);

    /** One chunk sample: dominant biome + surface height. */
    public record ChunkSample(String biome, int surfaceY) {}

    /** chunkKey "cx,cz" -> sample. Thread-safe: sampled on tick, read on render. */
    private static final Map<String, ChunkSample> samples = new ConcurrentHashMap<>();
    private static boolean warnFired;

    // ---------------- sampling ----------------

    private static int sampleTick;

    /** Called from the client tick. Cheap: bounded work per pass. */
    public static void tick(MinecraftClient mc) {
        try {
            if (++sampleTick < 20) return; // sample once per second
            sampleTick = 0;
            if (mc == null || mc.player == null || mc.world == null) return;
            ClientWorld world = mc.world;
            int pcx = mc.player.getBlockX() >> 4;
            int pcz = mc.player.getBlockZ() >> 4;

            // Sample a small spiral of loaded chunks around the player
            // (bounded: at most ~25 candidates, skips already-sampled).
            int budget = 25;
            for (int dx = -2; dx <= 2 && budget > 0; dx++) {
                for (int dz = -2; dz <= 2 && budget > 0; dz++) {
                    int cx = pcx + dx, cz = pcz + dz;
                    String key = key(cx, cz);
                    if (samples.containsKey(key)) continue;
                    if (!world.getChunkManager().isChunkLoaded(cx, cz)) continue;
                    if (samples.size() >= MAX_CHUNK_SAMPLES) return; // cap
                    budget--;

                    // Dominant biome at the chunk center (the plan's
                    // per-chunk color sampler).
                    BlockPos center = new BlockPos(cx * 16 + 8, 0, cz * 16 + 8);
                    String biome = "unknown";
                    try {
                        var k = world.getBiome(center).getKey();
                        biome = k.map(b -> b.getValue().getPath()).orElse("unknown");
                    } catch (Exception ignored) {}
                    int surfaceY = world.getTopY(
                        net.minecraft.world.Heightmap.Type.WORLD_SURFACE,
                        center.getX(), center.getZ());
                    samples.put(key, new ChunkSample(biome, surfaceY));

                    // The plan's cap warning (once).
                    if (!warnFired && samples.size() >= WARN_THRESHOLD) {
                        warnFired = true;
                        com.voidclient.notification.NotificationManager.getInstance().warning(
                            "Cartographer near its 50k-chunk cap — older regions may stop filling in");
                    }
                }
            }
        } catch (Throwable ignored) {
            // Read-only feature: never disturb the game.
        }
    }

    static String key(int cx, int cz) {
        return cx + "," + cz;
    }

    // ---------------- queries ----------------

    /** Live view of the sampled chunks (render + export read this). */
    public static Map<String, ChunkSample> all() {
        return samples;
    }

    public static int sampledCount() {
        return samples.size();
    }

    // ---------------- biome colors (the plan's elevation-tinted palette) ----------------

    /**
     * The base color for a biome path — a stable hand-tuned palette in
     * the brand's muted register (map legends must be readable, not
     * photographically accurate).
     */
    public static int biomeColor(String biome) {
        if (biome == null) return 0xFF20242C;
        String b = biome.toLowerCase(java.util.Locale.ROOT);
        if (b.contains("ocean")) return 0xFF1B3A5C;
        if (b.contains("river") || b.contains("beach")) return 0xFF2C5A78;
        if (b.contains("swamp")) return 0xFF3D5242;
        if (b.contains("jungle")) return 0xFF1F5230;
        if (b.contains("forest") || b.contains("birch") || b.contains("dark")) return 0xFF2E5233;
        if (b.contains("taiga")) return 0xFF2F4A3E;
        if (b.contains("plains") || b.contains("meadow")) return 0xFF5C7A3E;
        if (b.contains("savanna")) return 0xFF8A8A4C;
        if (b.contains("desert")) return 0xFFB8A05C;
        if (b.contains("snow") || b.contains("ice") || b.contains("frozen")) return 0xFFB9CFDD;
        if (b.contains("mountain") || b.contains("peak") || b.contains("stony")) return 0xFF6E6E6E;
        if (b.contains("nether") || b.contains("badlands")) return 0xFF7A3B2E;
        if (b.contains("the_end") || b.contains("end_")) return 0xFF4A4550;
        return 0xFF20242C;
    }

    /**
     * Elevation tint: brightens high chunks, darkens low ones — the
     * plan's elevation gradient. {@code surfaceY} typically 0..~320.
     */
    public static int elevationTint(int color, int surfaceY) {
        // Normalize around sea level 62, clamp to +-32.
        int d = Math.max(-32, Math.min(32, surfaceY - 62));
        int shift = d / 8; // up to +-4 per channel
        int r = ((color >> 16) & 0xFF) + shift;
        int g = ((color >> 8) & 0xFF) + shift;
        int b = (color & 0xFF) + shift;
        r = Math.max(0, Math.min(255, r));
        g = Math.max(0, Math.min(255, g));
        b = Math.max(0, Math.min(255, b));
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    /** Full chunk color: biome base + elevation tint. */
    public static int chunkColor(ChunkSample s) {
        return elevationTint(biomeColor(s.biome()), s.surfaceY());
    }
}