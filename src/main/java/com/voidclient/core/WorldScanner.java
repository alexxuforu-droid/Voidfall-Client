package com.voidclient.core;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.*;

public class WorldScanner {
    
    private static WorldScanner instance;
    
    private MinecraftClient client;
    
    // Cache for scan results (reduces repeated scans)
    private Map<String, CacheEntry> scanCache = new HashMap<>();
    private static final long CACHE_DURATION_MS = 1000; // 1 second cache
    
    private static class CacheEntry {
        List<BlockPos> results;
        long timestamp;
        CacheEntry(List<BlockPos> results) {
            this.results = results;
            this.timestamp = System.currentTimeMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_DURATION_MS;
        }
    }
    
    private WorldScanner() {
        client = MinecraftClient.getInstance();
        // Client may be null in test environment
    }
    
    /** Get cached results or empty list if expired */
    private List<BlockPos> getCached(String key) {
        CacheEntry entry = scanCache.get(key);
        if (entry != null && !entry.isExpired()) {
            return entry.results;
        }
        scanCache.remove(key);
        return null;
    }
    
    /** Store results in cache */
    private void putCache(String key, List<BlockPos> results) {
        scanCache.put(key, new CacheEntry(results));
    }
    
    /** Clear all cached scan results */
    public void clearCache() {
        scanCache.clear();
        chunkCache.clear();
    }
    
    // --- Chunk-based caching (Phase 1.1) ---
    
    private static class ChunkCacheKey {
        final int chunkX, chunkZ;
        final String targetsKey;
        final int minY, maxY;
        
        ChunkCacheKey(int chunkX, int chunkZ, String targetsKey, int minY, int maxY) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.targetsKey = targetsKey;
            this.minY = minY;
            this.maxY = maxY;
        }
        
        @Override
        public boolean equals(Object o) {
            if (!(o instanceof ChunkCacheKey k)) return false;
            return chunkX == k.chunkX && chunkZ == k.chunkZ
                && minY == k.minY && maxY == k.maxY
                && targetsKey.equals(k.targetsKey);
        }
        
        @Override
        public int hashCode() {
            return Objects.hash(chunkX, chunkZ, targetsKey, minY, maxY);
        }
    }
    
    private static class ChunkCacheEntry {
        final List<BlockPos> results;
        final long timestamp;
        ChunkCacheEntry(List<BlockPos> results) {
            this.results = results;
            this.timestamp = System.currentTimeMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CHUNK_CACHE_TTL_MS;
        }
    }
    
    private static final long CHUNK_CACHE_TTL_MS = 5000; // 5 second TTL
    private final Map<ChunkCacheKey, ChunkCacheEntry> chunkCache = new HashMap<>();
    
    /**
     * Radius-aware block search backed by chunk-level caching.
     * Whole chunk regions are scanned once and reused across queries,
     * dramatically reducing redundant world reads.
     */
    public List<BlockPos> findBlocksCached(BlockPos center, int radius, net.minecraft.block.Block... targetBlocks) {
        if (client == null) return new ArrayList<>();
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        String targetsKey = buildTargetsKey(targetBlocks);
        int minX = center.getX() - radius, maxX = center.getX() + radius;
        int minZ = center.getZ() - radius, maxZ = center.getZ() + radius;
        int minY = Math.max(world.getBottomY(), center.getY() - radius);
        int maxY = Math.min(world.getTopY(), center.getY() + radius);
        
        List<BlockPos> found = new ArrayList<>();
        
        int minChunkX = minX >> 4, maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4, maxChunkZ = maxZ >> 4;
        
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                List<BlockPos> chunkResults = getOrScanChunk(cx, cz, minY, maxY, targetsKey, targetBlocks);
                
                // Filter chunk results to the actual query bounds/radius
                for (BlockPos pos : chunkResults) {
                    if (pos.getX() >= minX && pos.getX() <= maxX
                        && pos.getZ() >= minZ && pos.getZ() <= maxZ
                        && pos.getY() >= minY && pos.getY() <= maxY
                        && center.getSquaredDistance(pos) <= (long) radius * radius) {
                        found.add(pos);
                    }
                }
            }
        }
        
        return found;
    }
    
    private List<BlockPos> getOrScanChunk(int cx, int cz, int minY, int maxY, String targetsKey,
                                           net.minecraft.block.Block... targetBlocks) {
        if (client == null || client.world == null) return new ArrayList<>();
        
        ChunkCacheKey key = new ChunkCacheKey(cx, cz, targetsKey, minY, maxY);
        
        ChunkCacheEntry entry = chunkCache.get(key);
        if (entry != null && !entry.isExpired()) {
            return entry.results;
        }
        
        chunkCache.remove(key);
        
        Set<net.minecraft.block.Block> targetSet = new HashSet<>(Arrays.asList(targetBlocks));
        List<BlockPos> results = new ArrayList<>();
        
        int startX = cx << 4, startZ = cz << 4;
        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                for (int y = minY; y <= maxY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (targetSet.contains(client.world.getBlockState(pos).getBlock())) {
                        results.add(pos.toImmutable());
                    }
                }
            }
        }
        
        chunkCache.put(key, new ChunkCacheEntry(results));
        return results;
    }
    
    private static String buildTargetsKey(net.minecraft.block.Block[] blocks) {
        String[] names = new String[blocks.length];
        for (int i = 0; i < blocks.length; i++) names[i] = blocks[i].toString();
        Arrays.sort(names);
        return String.join(",", names);
    }
    
    /**
     * Invalidate all cached data for the chunk containing pos.
     * Call after breaking/placing blocks to keep caches accurate.
     */
    public void invalidateChunk(BlockPos pos) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        chunkCache.keySet().removeIf(k -> k.chunkX == cx && k.chunkZ == cz);
    }
    
    /**
     * Invalidate cached data for all chunks within radius of center.
     * Returns number of invalidated entries.
     */
    public int invalidateArea(BlockPos center, int radius) {
        int cCx = center.getX() >> 4, cCz = center.getZ() >> 4;
        int chunkRadius = (radius >> 4) + 1;
        
        int count = 0;
        Iterator<ChunkCacheKey> it = chunkCache.keySet().iterator();
        while (it.hasNext()) {
            ChunkCacheKey k = it.next();
            if (Math.abs(k.chunkX - cCx) <= chunkRadius && Math.abs(k.chunkZ - cCz) <= chunkRadius) {
                it.remove();
                count++;
            }
        }
        return count;
    }
    
    public static WorldScanner getInstance() {
        if (instance == null) {
            instance = new WorldScanner();
        }
        return instance;
    }
    
    // Block scanning
    public List<BlockPos> findBlocks(BlockPos center, int radius, net.minecraft.block.Block... targetBlocks) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        List<BlockPos> found = new ArrayList<>();
        Set<net.minecraft.block.Block> targetSet = new HashSet<>(Arrays.asList(targetBlocks));
        
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (targetSet.contains(state.getBlock())) {
                        found.add(pos);
                    }
                }
            }
        }
        
        return found;
    }
    
    public List<BlockPos> findBlocksInArea(BlockPos corner1, BlockPos corner2, net.minecraft.block.Block... targetBlocks) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        List<BlockPos> found = new ArrayList<>();
        Set<net.minecraft.block.Block> targetSet = new HashSet<>(Arrays.asList(targetBlocks));
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int maxY = Math.max(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (targetSet.contains(state.getBlock())) {
                        found.add(pos);
                    }
                }
            }
        }
        
        return found;
    }
    
    // Entity scanning - use getEntitiesByClass instead of getEntities
    public List<MobEntity> findHostileMobs(BlockPos center, int radius) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        Box box = new Box(
            center.getX() - radius, center.getY() - radius, center.getZ() - radius,
            center.getX() + radius, center.getY() + radius, center.getZ() + radius
        );
        
        List<MobEntity> hostiles = world.getEntitiesByClass(MobEntity.class, box, 
            mob -> mob.isAlive() && mob instanceof Monster);
        
        return hostiles;
    }
    
    @SuppressWarnings("unchecked")
    public <T extends MobEntity> List<T> findSpecificMob(BlockPos center, int radius, Class<T> mobClass) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        Box box = new Box(
            center.getX() - radius, center.getY() - radius, center.getZ() - radius,
            center.getX() + radius, center.getY() + radius, center.getZ() + radius
        );
        
        return (List<T>) world.getEntitiesByClass(mobClass, box, Entity::isAlive);
    }
    
    public List<PlayerEntity> findPlayers(BlockPos center, int radius) {
        World world = client.world;
        if (world == null) return new ArrayList<>();
        
        Box box = new Box(
            center.getX() - radius, center.getY() - radius, center.getZ() - radius,
            center.getX() + radius, center.getY() + radius, center.getZ() + radius
        );
        
        return world.getEntitiesByClass(PlayerEntity.class, box, Entity::isAlive);
    }
    
    // Nearest block
    public BlockPos findNearestBlock(BlockPos center, net.minecraft.block.Block targetBlock, int radius) {
        List<BlockPos> found = findBlocks(center, radius, targetBlock);
        
        if (found.isEmpty()) return null;
        
        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;
        
        for (BlockPos pos : found) {
            double dist = center.getSquaredDistance(pos);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = pos;
            }
        }
        
        return nearest;
    }
    
    // Nearest hostile
    public MobEntity findNearestHostile(BlockPos center, int radius) {
        List<MobEntity> hostiles = findHostileMobs(center, radius);
        
        if (hostiles.isEmpty()) return null;
        
        MobEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        
        for (MobEntity mob : hostiles) {
            double dist = center.getSquaredDistance(mob.getBlockPos());
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = mob;
            }
        }
        
        return nearest;
    }
    
    // Check if area is clear
    public boolean isAreaClear(BlockPos corner1, BlockPos corner2) {
        World world = client.world;
        if (world == null) return false;
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int maxY = Math.max(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.isSolidBlock(world, pos)) {
                        return false;
                    }
                }
            }
        }
        
        return true;
    }
    
    // Count blocks
    public int countBlocksInArea(BlockPos corner1, BlockPos corner2, net.minecraft.block.Block targetBlock) {
        World world = client.world;
        if (world == null) return 0;
        
        int count = 0;
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int maxY = Math.max(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.getBlock() == targetBlock) {
                        count++;
                    }
                }
            }
        }
        
        return count;
    }
    
    // Get block state
    public BlockState getBlockState(BlockPos pos) {
        World world = client.world;
        if (world == null) return null;
        
        return world.getBlockState(pos);
    }
    
    // Check if block exists
    public boolean blockExists(BlockPos pos) {
        World world = client.world;
        if (world == null) return false;
        
        return !world.getBlockState(pos).isAir();
    }
    
    // Get height at position
    public int getHeight(int x, int z) {
        World world = client.world;
        if (world == null) return 0;
        
        return world.getTopY();
    }
}
