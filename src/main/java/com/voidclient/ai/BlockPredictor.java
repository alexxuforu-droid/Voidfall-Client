package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.PistonBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.PistonBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * BlockPredictor (Phase 4B-24): Predicts block changes in active path radius 8.
 * Caches 20 ticks, tracks falling sand/gravel, pistons, doors for PathFinder hazard avoidance.
 */
public class BlockPredictor {

    private static BlockPredictor instance;

    private static final int CACHE_TICKS = 20;
    private static final int SCAN_RADIUS = 8;
    private static final int MAX_CACHED_BLOCKS = 500;

    // Predicted block states: chunk -> (pos -> predicted state after N ticks)
    private final Map<Long, Map<BlockPos, PredictedBlock>> predictionCache = new ConcurrentHashMap<>();
    private final AtomicInteger cacheCounter = new AtomicInteger(0);

    private BlockPredictor() {}

    public static BlockPredictor getInstance() {
        if (instance == null) instance = new BlockPredictor();
        return instance;
    }

    /** Called every tick to update predictions */
    public void tick() {
        var mc = MinecraftClient.getInstance();
        if (mc == null) return;
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;

        BlockPos center = player.getBlockPos();

        // Age and prune cache
        ageCache();

        // Scan for predictable blocks in radius
        scanFallingBlocks(center, world);
        scanPistons(center, world);
        scanDoors(center, world);
    }

    private void ageCache() {
        // Remove entries older than CACHE_TICKS
        predictionCache.values().forEach(map -> map.values().removeIf(pb -> pb.age >= CACHE_TICKS));
        predictionCache.entrySet().removeIf(e -> e.getValue().isEmpty());

        // Hard cap
        if (cacheCounter.get() > MAX_CACHED_BLOCKS) {
            // Remove oldest entries
            List<Map.Entry<Long, Map<BlockPos, PredictedBlock>>> entries = new ArrayList<>(predictionCache.entrySet());
            entries.sort(Comparator.comparingLong(e -> e.getValue().values().stream()
                    .mapToLong(pb -> pb.timestamp).min().orElse(Long.MAX_VALUE)));
            int toRemove = entries.size() - MAX_CACHED_BLOCKS;
            for (int i = 0; i < toRemove && i < entries.size(); i++) {
                predictionCache.remove(entries.get(i).getKey());
            }
            cacheCounter.set(predictionCache.values().stream().mapToInt(Map::size).sum());
        }
    }

    private void scanFallingBlocks(BlockPos center, World world) {
        // Sand, gravel, concrete powder (all colors), anvils
        var falling = WorldScanner.getInstance().findBlocksCached(center, SCAN_RADIUS,
                Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL,
                Blocks.WHITE_CONCRETE_POWDER, Blocks.ORANGE_CONCRETE_POWDER, Blocks.MAGENTA_CONCRETE_POWDER,
                Blocks.LIGHT_BLUE_CONCRETE_POWDER, Blocks.YELLOW_CONCRETE_POWDER, Blocks.LIME_CONCRETE_POWDER,
                Blocks.PINK_CONCRETE_POWDER, Blocks.GRAY_CONCRETE_POWDER, Blocks.LIGHT_GRAY_CONCRETE_POWDER,
                Blocks.CYAN_CONCRETE_POWDER, Blocks.PURPLE_CONCRETE_POWDER, Blocks.BLUE_CONCRETE_POWDER,
                Blocks.BROWN_CONCRETE_POWDER, Blocks.GREEN_CONCRETE_POWDER, Blocks.RED_CONCRETE_POWDER,
                Blocks.BLACK_CONCRETE_POWDER,
                Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL,
                Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL);

        for (BlockPos pos : falling) {
            if (isFalling(world, pos)) {
                long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
                predictionCache.computeIfAbsent(chunkKey, k -> new ConcurrentHashMap<>())
                        .computeIfAbsent(pos.toImmutable(), k -> new PredictedBlock(pos, world.getBlockState(pos), PredictedBlock.Type.FALLING));
            }
        }
    }

    private void scanPistons(BlockPos center, World world) {
        var pistons = WorldScanner.getInstance().findBlocksCached(center, SCAN_RADIUS,
                Blocks.PISTON, Blocks.STICKY_PISTON);

        for (BlockPos pos : pistons) {
            var be = world.getBlockEntity(pos);
            if (be instanceof PistonBlockEntity pbe) {
                // Check if piston is moving (progress > 0 and < 1)
                try {
                    float progress = pbe.getProgress(0.0f); // partial ticks = 0
                    if (progress > 0.0f && progress < 1.0f) {
                        net.minecraft.util.math.Direction facing = getFacingDirection(world.getBlockState(pos));
                        BlockPos facingPos = pos.offset(facing);
                        long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
                        predictionCache.computeIfAbsent(chunkKey, k -> new ConcurrentHashMap<>())
                                .computeIfAbsent(facingPos.toImmutable(), k -> new PredictedBlock(facingPos, world.getBlockState(facingPos), PredictedBlock.Type.PISTON));
                        // Also track the piston block itself
                        predictionCache.get(chunkKey).computeIfAbsent(pos.toImmutable(), k -> new PredictedBlock(pos, world.getBlockState(pos), PredictedBlock.Type.PISTON));
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    private void scanDoors(BlockPos center, World world) {
        var doors = WorldScanner.getInstance().findBlocksCached(center, SCAN_RADIUS,
                Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.JUNGLE_DOOR,
                Blocks.ACACIA_DOOR, Blocks.CHERRY_DOOR, Blocks.BAMBOO_DOOR,
                Blocks.DARK_OAK_DOOR, Blocks.MANGROVE_DOOR, Blocks.WARPED_DOOR, Blocks.CRIMSON_DOOR,
                Blocks.IRON_DOOR, Blocks.COPPER_DOOR, Blocks.EXPOSED_COPPER_DOOR, Blocks.WEATHERED_COPPER_DOOR, Blocks.OXIDIZED_COPPER_DOOR);

        for (BlockPos pos : doors) {
            long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
            predictionCache.computeIfAbsent(chunkKey, k -> new ConcurrentHashMap<>())
                    .computeIfAbsent(pos.toImmutable(), k -> new PredictedBlock(pos, world.getBlockState(pos), PredictedBlock.Type.DOOR));
        }
    }

    private boolean isFalling(World world, BlockPos pos) {
        BlockPos below = pos.down();
        return world.getBlockState(below).isAir();
    }

    private net.minecraft.util.math.Direction getFacingDirection(net.minecraft.block.BlockState state) {
        var facing = state.get(net.minecraft.state.property.Properties.HORIZONTAL_FACING);
        if (facing == null) return net.minecraft.util.math.Direction.NORTH;
        return facing;
    }

    /** Get predicted block at position after N ticks */
    public PredictedBlock getPrediction(BlockPos pos, int ticksAhead) {
        long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
        var chunkMap = predictionCache.get(chunkKey);
        if (chunkMap == null) return null;
        var pb = chunkMap.get(pos.toImmutable());
        if (pb == null) return null;
        if (pb.age > ticksAhead) return null; // prediction expired
        return pb;
    }

    /** Check if position will be hazardous (falling block, piston, door) within ticks */
    public boolean isHazardous(BlockPos pos, int ticksAhead) {
        var pb = getPrediction(pos, ticksAhead);
        if (pb == null) return false;
        return pb.type == PredictedBlock.Type.FALLING || pb.type == PredictedBlock.Type.PISTON;
    }

    /** Get all predicted hazards near a path */
    public List<PredictedBlock> getHazardsNearPath(List<BlockPos> path, int ticksAhead) {
        List<PredictedBlock> hazards = new ArrayList<>();
        for (BlockPos pos : path) {
            var pb = getPrediction(pos, ticksAhead);
            if (pb != null && (pb.type == PredictedBlock.Type.FALLING || pb.type == PredictedBlock.Type.PISTON)) {
                hazards.add(pb);
            }
        }
        return hazards;
    }

    /** Predict if a door will be open/closed at future tick */
    public boolean predictDoorState(BlockPos pos, int ticksAhead) {
        var pb = getPrediction(pos, ticksAhead);
        if (pb == null || pb.type != PredictedBlock.Type.DOOR) return false;
        // Doors toggle every ~2 seconds (40 ticks) when activated
        // Simple heuristic: if recently toggled, assume it might toggle again
        return pb.age % 40 < 20; // assume open for first 20 ticks after activation
    }

    public void clear() { predictionCache.clear(); cacheCounter.set(0); }

    // --- Data Classes ---

    public static class PredictedBlock {
        public enum Type { FALLING, PISTON, DOOR, UNKNOWN }

        public final BlockPos pos;
        public final net.minecraft.block.BlockState state;
        public final Type type;
        public int age = 0;
        public final long timestamp = System.currentTimeMillis();

        public PredictedBlock(BlockPos pos, net.minecraft.block.BlockState state, Type type) {
            this.pos = pos.toImmutable();
            this.state = state;
            this.type = type;
        }

        public void tick() { age++; }
    }
}