package com.voidclient.ai.actions;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ARTISAN F1 (HANDS) — the INSPECT_AREA sampler, shared with ORNAMENT.
 *
 * <p>»Look around and describe.« A radius-bounded census of loaded
 * chunks: per-block-type counts, dominant materials, bare regions (air
 * pockets ≥ 3×3×3 with nothing in them), and a lighting check. The
 * output feeds the LLM prompt as structured context (ORNAMENT consumes
 * the same census for its detail rules).</p>
 *
 * <p>Bounded work: the walk is capped at ~12k blocks per call (radius ≤
 * 10) and only inspects loaded chunks. Read-only — never places,
 * breaks, or mutates anything.</p>
 */
public final class AreaSampler {

    private AreaSampler() {}

    /** Cap: radius is clamped 1..10 (a 21×21×~10 walk ≈ 4k samples). */
    static final int MAX_RADIUS = 10;

    /** The census result. All fields are prompt-ready. */
    public record Census(
            int radius,
            int samples,
            Map<String, Integer> materials,   // block id -> count (sorted desc later)
            List<String> dominant,           // top 5 material ids
            int bareRegions,                  // 3x3x3+ air pockets with nothing
            int lightSources,                 // torch/lantern/glowstone family
            String summary,                    // one-line player-readable summary
            java.util.List<int[]> bareCenters  // P1: world coords [x,y,z] of each bare pocket floor
    ) {}

    /** Backward-compatible shape for existing fixtures/tests. */
    public static Census of(int radius, int samples, Map<String, Integer> materials,
                            List<String> dominant, int bareRegions, int lightSources, String summary) {
        return new Census(radius, samples, materials, dominant, bareRegions, lightSources,
            summary, java.util.List.of());
    }

    /** Run the census around the player's position. Headless-safe (null). */
    public static Census inspect(int radius) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) return null;
            int r = Math.max(1, Math.min(MAX_RADIUS, radius));
            BlockPos center = mc.player.getBlockPos();

            Map<String, Integer> materials = new LinkedHashMap<>();
            int lightSources = 0;
            int samples = 0;

            // Coarse 2-block steps (enough fidelity for a census; 8x less work).
            for (int dx = -r; dx <= r; dx += 2) {
                for (int dy = -4; dy <= 6; dy += 2) {
                    for (int dz = -r; dz <= r; dz += 2) {
                        int x = center.getX() + dx, y = center.getY() + dy, z = center.getZ() + dz;
                        if (!mc.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
                        samples++;
                        var state = mc.world.getBlockState(new BlockPos(x, y, z));
                        var id = state.getBlock().getRegistryEntry().getIdAsString();
                        materials.merge(id, 1, Integer::sum);
                        if (isLight(state.getBlock())) lightSources++;
                    }
                }
            }

            // Bare-region probe: cheap scan of the mid-height band for 3x3x3
            // air pockets with nothing in them (floor included in band below).
            int bare = 0;
            java.util.List<int[]> bareCenters = new ArrayList<>();
            for (int dx = -r; dx <= r - 2; dx += 3) {
                for (int dz = -r; dz <= r - 2; dz += 3) {
                    if (isBare(mc, center.getX() + dx, center.getY(), center.getZ() + dz)) {
                        bare++;
                        // P1: record the floor-center of this pocket so
                        // DETAIL_BUILD places at real world coordinates.
                        bareCenters.add(new int[]{center.getX() + dx + 1, center.getY(), center.getZ() + dz + 1});
                    }
                }
            }

            List<String> dominant = new ArrayList<>(materials.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(Map.Entry::getKey)
                .toList());

            String summary = "In a " + (r * 2) + "-block area: mainly "
                + (dominant.isEmpty() ? "air" : dominant.get(0))
                + (dominant.size() > 1 ? " with " + dominant.get(1) : "")
                + ", " + lightSources + " light source(s)"
                + (bare > 0 ? ", " + bare + " bare region(s) to furnish" : "")
                + ".";

            return new Census(r, samples, materials, dominant, bare, lightSources, summary, bareCenters);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isLight(net.minecraft.block.Block block) {
        String id = block.getTranslationKey();
        return id.contains("torch") || id.contains("lantern")
            || id.contains("glowstone") || id.contains("lamp")
            || id.contains("shroomlight") || id.contains("campfire");
    }

    /** A 3x3x3 air pocket with a solid-ish floor below it = "furnishable". */
    private static boolean isBare(MinecraftClient mc, int x, int y, int z) {
        try {
            // Floor: something standable.
            var floor = mc.world.getBlockState(new BlockPos(x, y - 1, z));
            if (!floor.isSolid()) return false;
            // The pocket: all air.
            for (int dx = 0; dx < 3; dx++) {
                for (int dy = 0; dy < 3; dy++) {
                    for (int dz = 0; dz < 3; dz++) {
                        if (!mc.world.getBlockState(new BlockPos(x + dx, y + dy, z + dz)).isAir()) {
                            return false;
                        }
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The prompt block for INSPECT_AREA output (fact lines only). */
    public static String toPromptBlock(Census c) {
        if (c == null) return "(area inspection unavailable)";
        StringBuilder sb = new StringBuilder();
        sb.append("- Area (r").append(c.radius()).append("): ").append(c.summary()).append('\n');
        sb.append("- Materials: ");
        var top = c.dominant();
        for (int i = 0; i < top.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(top.get(i)).append(" x").append(c.materials().get(top.get(i)));
        }
        sb.append('\n');
        if (c.bareRegions() > 0) {
            sb.append("- ").append(c.bareRegions())
              .append(" bare region(s): empty 3x3x3+ air pockets — candidates for detailing.\n");
        }
        return sb.toString();
    }
}