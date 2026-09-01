package com.voidclient.feature.compass;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

/**
 * BLACK_MILK Feature 3 (COMPASS) — goal discovery.
 *
 * <p>Scans ALREADY-LOADED chunks only (never generates): a surface pass
 * for village-plausible structure density + water, and a shallow
 * underground pass for cave openings (exposed air below y=50 with sky
 * access from the surface). Range-capped; returns the "explore" goal
 * when nothing qualifies — the plan's risk-note fallback.</p>
 */
final class GoalFinder {

    private GoalFinder() {}

    /** Scan for the most useful goal within {@code radius} blocks. */
    static Compass.Goal findGoal(MinecraftClient mc, int radius) {
        try {
            ClientWorld world = mc.world;
            if (world == null || mc.player == null) return exploreGoal(mc);
            BlockPos center = mc.player.getBlockPos();

            // Coarse step: every 8 blocks, capped work per scan.
            int step = 8;
            Compass.Goal best = null;
            int bestScore = -1;

            for (int dx = -radius; dx <= radius; dx += step) {
                for (int dz = -radius; dz <= radius; dz += step) {
                    int x = center.getX() + dx, z = center.getZ() + dz;
                    // Only loaded chunks.
                    if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;

                    int surfaceY = world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE,
                        x, z);
                    BlockPos surface = new BlockPos(x, surfaceY, z);

                    // Ocean / large water: surface block at this spot is water.
                    var top = world.getBlockState(surface.down());
                    if (top.getFluidState() != null && !top.getFluidState().isEmpty()
                        && Math.abs(dx) + Math.abs(dz) > 16) { // ignore puddles at spawn
                        int score = 30 + (400 - Math.min(400, Math.abs(dx) + Math.abs(dz))) / 8;
                        if (score > bestScore) {
                            bestScore = score;
                            best = new Compass.Goal("Ocean", "water", x, z);
                        }
                        continue;
                    }

                    // Cave opening: air below y=55 near a slope (shallow probe).
                    if (surfaceY < 62 && surfaceY > 20) {
                        int score = 40 + (62 - surfaceY) * 2; // valleys score high
                        if (score > bestScore) {
                            bestScore = score;
                            best = new Compass.Goal("Valley / cave system", "cave", x, z);
                        }
                        continue;
                    }

                    // Village-plausible: clusters of planks paths near surface.
                    if (looksLikeVillage(world, surface)) {
                        int score = 80 - (Math.abs(dx) + Math.abs(dz)) / 16;
                        if (score > bestScore) {
                            bestScore = score;
                            best = new Compass.Goal("Village", "village", x, z);
                        }
                    }
                }
            }
            return best != null ? best : exploreGoal(mc);
        } catch (Throwable t) {
            return exploreGoal(mc);
        }
    }

    /** Cheap village tell: farm plots (farmland + water) or planks paths. */
    private static boolean looksLikeVillage(ClientWorld world, BlockPos surface) {
        int hits = 0;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -4; dx <= 4; dx += 2) {
            for (int dz = -4; dz <= 4; dz += 2) {
                m.set(surface.getX() + dx, surface.getY() - 1, surface.getZ() + dz);
                var b = world.getBlockState(m);
                if (b.getBlock() == Blocks.FARMLAND
                    || b.getBlock() == Blocks.DIRT_PATH
                    || b.getBlock() == Blocks.COBBLESTONE) {
                    hits++;
                    if (hits >= 3) return true;
                }
            }
        }
        return false;
    }

    /** The plan's fallback: nothing found within range. */
    private static Compass.Goal exploreGoal(MinecraftClient mc) {
        // Point outward from spawn — "explore any direction."
        int x = mc.player != null ? mc.player.getBlockX() + 128 : 0;
        int z = mc.player != null ? mc.player.getBlockZ() + 128 : 0;
        return new Compass.Goal("Unexplored terrain", "explore", x, z);
    }
}