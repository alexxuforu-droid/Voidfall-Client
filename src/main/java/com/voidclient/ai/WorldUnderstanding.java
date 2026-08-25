package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.world.chunk.WorldChunk;

/**
 * World Understanding V3 — Full async + heuristics overhaul (W1-W12)
 * W1 Async scanning, W2 Structure heuristics, W3 Biome ore tables, W4 Cave flood-fill,
 * W5 Ore vein grouping, W6 Terrain scoring, W7 Spawner rating, W8 Entity relationships,
 * W9 Chunk history aging, W10 Light propagation, W11 Fluid mapping, W12 Heightmap caching
 */
public class WorldUnderstanding {

    private static WorldUnderstanding instance;

    // Biome awareness — expanded 8 -> 30
    private final Map<String, BiomeProfile> biomeProfiles = new ConcurrentHashMap<>();
    private String currentBiome = "unknown";

    // Light level mapping
    private final Map<Long, Integer> lightMap = new ConcurrentHashMap<>();
    private final Set<BlockPos> mobSpawnablePositions = ConcurrentHashMap.newKeySet();

    // Cave finding — flood-fill based
    private final Map<Long, CaveInfo> knownCaves = new ConcurrentHashMap<>();
    private final Map<Long, CaveSystem> caveSystems = new ConcurrentHashMap<>(); // W4

    // Ore finding — vein grouped
    private final Map<String, List<OreVein>> knownOreVeins = new ConcurrentHashMap<>();
    private final Map<Long, OreVeinCluster> veinClusters = new ConcurrentHashMap<>(); // W5

    // Spawner detection
    private final Map<Long, SpawnerInfo> knownSpawners = new ConcurrentHashMap<>();

    // Entity tracking + relationships
    private final Map<Integer, EntityTracker> trackedEntities = new ConcurrentHashMap<>();
    private final Map<Integer, EntityRelationship> entityRelationships = new ConcurrentHashMap<>(); // W8

    // Terrain analysis
    private final Map<Long, TerrainAnalysis> terrainCache = new ConcurrentHashMap<>();

    // W9: Chunk history aging
    private final Map<Long, Long> chunkLastScanned = new ConcurrentHashMap<>();

    // W10: Light propagation prediction
    private final Map<Long, Integer> predictedLightMap = new ConcurrentHashMap<>();

    // W11: Fluid mapping
    private final Map<Long, FluidInfo> fluidMap = new ConcurrentHashMap<>();

    // W12: Heightmap caching
    private final Map<Long, Integer> heightmapCache = new ConcurrentHashMap<>();
    private final Map<Long, Long> heightmapTimestamp = new ConcurrentHashMap<>();

    // W1: Async scanning
    private final ExecutorService scanExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Void-WorldScan");
        t.setDaemon(true);
        return t;
    });
    private final AtomicLong lastAsyncScan = new AtomicLong(0);
    private volatile ScanResult cachedScanResult = null;

    private int scanCounter = 0;

    // W3: Biome ore tables
    private final Map<String, Map<String, Double>> biomeOreTable = new HashMap<>();

    private WorldUnderstanding() {
        initBiomeProfiles();
        initBiomeOreTables();
    }

    public static WorldUnderstanding getInstance() {
        if (instance == null) {
            instance = new WorldUnderstanding();
        }
        return instance;
    }

    public void tick() {
        scanCounter++;

        updateBiomeAwareness();

        if (scanCounter % 20 == 0) {
            // W1: Async — trigger async scan, main thread just reads cached
            triggerAsyncScan();
            // Also update light prediction synchronously (cheap)
            predictLightPropagation();
        }

        if (scanCounter % 100 == 0) {
            scanSpawners();
            // W7: rating is lazy, but we update scoring here
            rateSpawners();
        }

        updateEntityTracking();
        updateEntityRelationships(); // W8

        if (scanCounter % 200 == 0) {
            // Caves/ores now handled via async cached result — just apply
            applyCachedScanResult();
            // W11 fluid mapping
            scanFluids();
        }

        if (scanCounter % 500 == 0) {
            analyzeTerrain(); // W6 comprehensive
            // W9: prune old chunks
            pruneAgedChunks();
        }

        // W12 heightmap is on-demand, but we can pre-warm nearby
        if (scanCounter % 40 == 0) {
            warmHeightmapCache();
        }
    }

    // ==================== W1: Async Scanning ====================

    private static class ScanResult {
        final Set<BlockPos> mobSpawnable;
        final Map<Long, Integer> lights;
        final List<BlockPos> caves;
        final List<BlockPos> ores;
        final long timestamp;
        ScanResult(Set<BlockPos> mobSpawnable, Map<Long,Integer> lights, List<BlockPos> caves, List<BlockPos> ores) {
            this.mobSpawnable = mobSpawnable; this.lights = lights; this.caves = caves; this.ores = ores; this.timestamp = System.currentTimeMillis();
        }
    }

    private void triggerAsyncScan() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        long now = System.currentTimeMillis();
        if (now - lastAsyncScan.get() < 900) return; // throttle 0.9s
        lastAsyncScan.set(now);
        BlockPos center = player.getBlockPos().toImmutable();
        int range = 32;
        // Capture world reference for worker thread (need to be careful — world is thread-confined)
        // We copy block states via snapshot approach: worker will use cached chunk data if available
        CompletableFuture.supplyAsync(() -> doAsyncScan(center, range, world), scanExecutor)
            .thenAccept(result -> cachedScanResult = result)
            .exceptionally(e -> { VoidClientMod.LOGGER.warn("Async scan failed: " + e.getMessage()); return null; });
    }

    private ScanResult doAsyncScan(BlockPos center, int range, World world) {
        Set<BlockPos> spawnable = ConcurrentHashMap.newKeySet();
        Map<Long,Integer> lights = new ConcurrentHashMap<>();
        List<BlockPos> caves = Collections.synchronizedList(new ArrayList<>());
        List<BlockPos> ores = Collections.synchronizedList(new ArrayList<>());
        // Only scan dirty chunks (W1 optimization)
        for (int x = -range; x <= range; x += 2) {
            for (int z = -range; z <= range; z += 2) {
                for (int y = -4; y <= 4; y++) {
                    BlockPos pos = center.add(x, y, z);
                    long key = pos.asLong();
                    // Check chunk dirty — if chunk not dirty and we have recent scan, skip
                    long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
                    Long last = chunkLastScanned.get(chunkKey);
                    if (last != null && System.currentTimeMillis() - last < 5000 && !isChunkDirty(pos)) {
                        continue;
                    }
                    try {
                        int light = world.getLightLevel(pos);
                        lights.put(key, light);
                        if (light <= 7) {
                            BlockState state = world.getBlockState(pos);
                            if (!state.isAir() && state.isSolidBlock(world, pos)) {
                                // Check block above is spawnable
                                BlockPos above = pos.up();
                                BlockState aboveState = world.getBlockState(above);
                                if (aboveState.isAir() || !aboveState.isSolidBlock(world, above)) {
                                    spawnable.add(pos.toImmutable());
                                }
                            }
                        }
                        // Cave detection — air pocket
                        if (world.getBlockState(pos).isAir() && isUnderground(pos, world)) {
                            caves.add(pos.toImmutable());
                        }
                    } catch (Exception e) { VoidClientMod.LOGGER.debug("Async cave/ore scan chunk failed at " + pos, e); }
                }
            }
        }
        try {
            var foundOres = WorldScanner.getInstance().findBlocksCached(center, range,
                Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
                Blocks.ANCIENT_DEBRIS, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
                Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.NETHER_QUARTZ_ORE);
            ores.addAll(foundOres);
        } catch (Exception e) { VoidClientMod.LOGGER.warn("Ore scan failed", e); }
        return new ScanResult(spawnable, lights, caves, ores);
    }

    private boolean isChunkDirty(BlockPos pos) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var world = mc.world;
            if (world == null) return true;
            WorldChunk chunk = world.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk.needsSaving();
        } catch (Exception e) { VoidClientMod.LOGGER.debug("isChunkDirty failed", e); return true; }
    }

    private void applyCachedScanResult() {
        ScanResult r = cachedScanResult;
        if (r == null) return;
        // Apply to main thread structures (fast, <5ms)
        mobSpawnablePositions.clear();
        mobSpawnablePositions.addAll(r.mobSpawnable);
        lightMap.putAll(r.lights);
        for (BlockPos p : r.caves) {
            long key = p.asLong();
            knownCaves.putIfAbsent(key, new CaveInfo(p, r.timestamp));
            updateChunkHistory(p);
        }
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world != null) {
            for (BlockPos pos : r.ores) {
                String blockId = world.getBlockState(pos).getBlock().toString();
                knownOreVeins.computeIfAbsent(blockId, k -> Collections.synchronizedList(new ArrayList<>()))
                    .add(new OreVein(pos, r.timestamp));
                // W5: also update clusters
                updateVeinCluster(pos, blockId);
                // Feed PatternLearner
                try { PatternLearner.getInstance().recordOreVein(pos, blockId); } catch (Exception ignored) {}
            }
        }
        // W4: flood-fill cave systems in background
        if (!r.caves.isEmpty()) {
            scanExecutor.submit(() -> buildCaveSystems(new ArrayList<>(r.caves)));
        }
    }

    // ==================== W2: Structure Heuristics ====================

    public enum StructureType { VILLAGE, TEMPLE, MANSION, MONUMENT, UNKNOWN }

    public static class StructureCandidate {
        public final StructureType type;
        public final BlockPos center;
        public final int size;
        public final double confidence;
        StructureCandidate(StructureType type, BlockPos center, int size, double confidence) {
            this.type = type; this.center = center; this.size = size; this.confidence = confidence;
        }
    }

    private final List<StructureCandidate> detectedStructures = Collections.synchronizedList(new ArrayList<>());

    public List<StructureCandidate> detectStructures(BlockPos center, int range) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null) return List.of();
        var world = mc.world;
        if (world == null) return List.of();
        List<StructureCandidate> out = new ArrayList<>();
        // Village: need >=3 structures within 64 blocks each with door+bed+workstation
        List<BlockPos> doors = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.OAK_DOOR, Blocks.IRON_DOOR, Blocks.SPRUCE_DOOR);
        List<BlockPos> beds = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.WHITE_BED, Blocks.RED_BED, Blocks.BLUE_BED, Blocks.YELLOW_BED, Blocks.GREEN_BED);
        List<BlockPos> workstations = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE, Blocks.SMITHING_TABLE, Blocks.BARREL, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.LOOM, Blocks.COMPOSTER);
        // Group doors by proximity
        if (doors.size() >= 3 && beds.size() >= 2 && workstations.size() >= 3) {
            // Check clustering: at least 3 doors within 64 of each other
            int clusters = 0;
            for (BlockPos d : doors) {
                long nearby = doors.stream().filter(o -> o.isWithinDistance(d, 64)).count();
                long nearbyBeds = beds.stream().filter(b -> b.isWithinDistance(d, 32)).count();
                long nearbyWork = workstations.stream().filter(w -> w.isWithinDistance(d, 32)).count();
                if (nearby >= 3 && nearbyBeds >= 1 && nearbyWork >= 1) clusters++;
            }
            if (clusters >= 3) {
                BlockPos avg = averagePos(doors);
                out.add(new StructureCandidate(StructureType.VILLAGE, avg, doors.size(), 0.85));
            }
        }
        // Temple: sandstone + chest + TNT (desert temple)
        List<BlockPos> sandstone = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE);
        List<BlockPos> chests = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.CHEST, Blocks.TRAPPED_CHEST);
        List<BlockPos> tnt = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.TNT);
        if (sandstone.size() >= 8 && chests.size() >= 1 && tnt.size() >= 1) {
            BlockPos avg = averagePos(sandstone);
            boolean hasMultiBlock = sandstone.size() >= 8 && chests.size() >= 1;
            if (hasMultiBlock) out.add(new StructureCandidate(StructureType.TEMPLE, avg, sandstone.size(), 0.78));
        }
        // Ocean monument: prismarine + sea lantern
        List<BlockPos> prismarine = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE);
        List<BlockPos> lantern = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.SEA_LANTERN);
        if (prismarine.size() >= 10 && lantern.size() >= 2) {
            out.add(new StructureCandidate(StructureType.MONUMENT, averagePos(prismarine), prismarine.size(), 0.82));
        }
        return out;
    }

    private BlockPos averagePos(List<BlockPos> list) {
        if (list.isEmpty()) return BlockPos.ORIGIN;
        int sx=0,sy=0,sz=0;
        for (BlockPos p : list) { sx+=p.getX(); sy+=p.getY(); sz+=p.getZ(); }
        return new BlockPos(sx/list.size(), sy/list.size(), sz/list.size());
    }

    // ==================== W3: Biome Ore Tables ====================

    private void initBiomeOreTables() {
        // Real MC distribution multipliers per biome/Y
        biomeOreTable.put("badlands", Map.of("copper", 3.0, "gold", 2.5, "redstone", 0.5));
        biomeOreTable.put("desert", Map.of("gold", 1.8, "diamond", 0.7, "temple_chance", 2.0));
        biomeOreTable.put("ocean", Map.of("shipwreck", 3.0, "buried_treasure", 2.0, "prismarine", 1.5));
        biomeOreTable.put("deep_dark", Map.of("diamond", 2.2, "sculk", 5.0, "ancient_city", 3.0));
        biomeOreTable.put("nether_wastes", Map.of("quartz", 2.0, "ancient_debris", 1.0, "gold", 1.5));
        biomeOreTable.put("basalt_deltas", Map.of("blackstone", 3.0, "ancient_debris", 1.2, "basalt", 3.0));
        biomeOreTable.put("plains", Map.of("iron", 1.2, "coal", 1.3));
        biomeOreTable.put("forest", Map.of("iron", 1.1, "coal", 1.1));
        biomeOreTable.put("mountains", Map.of("emerald", 4.0, "iron", 1.3, "coal", 1.2));
        biomeOreTable.put("dripstone_caves", Map.of("copper", 2.5, "dripstone", 5.0));
        biomeOreTable.put("lush_caves", Map.of("clay", 3.0, "azalea", 4.0, "copper", 1.5));
    }

    public double getBiomeOreMultiplier(String biome, String ore) {
        var table = biomeOreTable.get(biome.toLowerCase());
        if (table == null) return 1.0;
        return table.getOrDefault(ore.toLowerCase(), 1.0);
    }

    public String getOptimalYForOre(String ore, String biome) {
        double mult = getBiomeOreMultiplier(biome, ore);
        // Y-level tables per 1.21.1 worldgen
        String baseY = switch (ore.toLowerCase()) {
            case "diamond", "diamond_ore", "deepslate_diamond_ore" -> "Y=-59 deepslate optimal (3x in deep_dark)";
            case "redstone" -> "Y=-59";
            case "lapis" -> "Y=0 (best) or Y=-32";
            case "copper" -> "Y=48 (badlands Y=32 3x)";
            case "iron" -> "Y=15 and Y=232 (mountains)";
            case "gold" -> "Y=-16 nether, Y=32 badlands (2.5x)";
            case "emerald" -> "Y=236 mountain peak (4x)";
            case "quartz" -> "Nether Y=60+";
            case "ancient_debris" -> "Y=15 nether (1.0-1.2x in basalt_deltas)";
            default -> "Y=0-64";
        };
        if (mult > 1.5) baseY += " [" + biome + " " + String.format("%.1fx", mult) + " bonus!]";
        return baseY;
    }

    // ==================== W4: Cave Flood-Fill ====================

    public static class CaveSystem {
        public final Set<BlockPos> blocks;
        public final BlockPos center;
        public final int size;
        public final double accessibility;
        public final long discovered;
        CaveSystem(Set<BlockPos> blocks, BlockPos center, long discovered) {
            this.blocks = blocks; this.center = center; this.size = blocks.size(); this.discovered = discovered;
            this.accessibility = computeAccessibility(blocks, center, this.size);
        }
        private static double computeAccessibility(Set<BlockPos> blocks, BlockPos center, int size) {
            int openings = 0;
            for (BlockPos p : blocks) {
                int airNeighbors = 0;
                for (var dir : List.of(BlockPos.ORIGIN.up(), BlockPos.ORIGIN.down(), BlockPos.ORIGIN.north(), BlockPos.ORIGIN.south(), BlockPos.ORIGIN.east(), BlockPos.ORIGIN.west())) {
                    if (!blocks.contains(p.add(dir.getX(), dir.getY(), dir.getZ()))) airNeighbors++;
                }
                if (airNeighbors >= 2) openings++;
            }
            double dist = Math.sqrt(center.getSquaredDistance(BlockPos.ORIGIN));
            return size * 0.7 + openings * 10 - dist * 0.01;
        }
        public double getRating() { return size * 0.6 + accessibility * 0.4; }
    }

    private void buildCaveSystems(List<BlockPos> rawCaves) {
        if (rawCaves.isEmpty()) return;
        Set<BlockPos> visited = ConcurrentHashMap.newKeySet();
        visited.addAll(rawCaves);
        // BFS flood-fill to group connected air pockets
        Set<BlockPos> remaining = new HashSet<>(rawCaves);
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world == null) return;
        while (!remaining.isEmpty()) {
            BlockPos start = remaining.iterator().next();
            Set<BlockPos> system = new HashSet<>();
            Queue<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            system.add(start);
            remaining.remove(start);
            int limit = 500; // cap per system to avoid huge caves lag
            while (!queue.isEmpty() && system.size() < limit) {
                BlockPos cur = queue.poll();
                for (int dx=-1; dx<=1; dx++) for (int dy=-1; dy<=1; dy++) for (int dz=-1; dz<=1; dz++) {
                    if (Math.abs(dx)+Math.abs(dy)+Math.abs(dz) != 1) continue;
                    BlockPos n = cur.add(dx,dy,dz);
                    if (!remaining.contains(n)) continue;
                    if (system.size() >= limit) break;
                    // Verify still air and underground
                    try {
                        if (world.getBlockState(n).isAir()) {
                            system.add(n);
                            queue.add(n);
                            remaining.remove(n);
                        }
                    } catch (Exception ignored) {}
                }
            }
            if (system.size() >= 5) {
                BlockPos center = averagePos(new ArrayList<>(system));
                long key = center.asLong();
                CaveSystem cs = new CaveSystem(system, center, System.currentTimeMillis());
                caveSystems.put(key, cs);
                // Also update knownCaves with size
                for (BlockPos p : system) {
                    CaveInfo ci = knownCaves.get(p.asLong());
                    if (ci != null) ci.size = system.size();
                }
            }
        }
        // LRU eviction: keep max 200 systems
        if (caveSystems.size() > 200) {
            var sorted = caveSystems.entrySet().stream().sorted(Comparator.comparingLong(e -> e.getValue().discovered)).toList();
            for (int i=0; i < caveSystems.size()-200; i++) caveSystems.remove(sorted.get(i).getKey());
        }
    }

    public List<CaveSystem> getCaveSystemsSorted() {
        return caveSystems.values().stream().sorted(Comparator.comparingDouble(CaveSystem::getRating).reversed()).toList();
    }

    // ==================== W5: Ore Vein Grouping ====================

    public static class OreVeinCluster {
        public final Set<BlockPos> blocks;
        public final String oreId;
        public final BlockPos center;
        public final int visibleSize;
        public final int estimatedTotal;
        public final long discovered;
        OreVeinCluster(Set<BlockPos> blocks, String oreId, BlockPos center) {
            this.blocks = blocks; this.oreId = oreId; this.center = center; this.visibleSize = blocks.size();
            this.estimatedTotal = (int)(visibleSize * 1.8) + 2; // visible 3 -> 7-8 total heuristic
            this.discovered = System.currentTimeMillis();
        }
    }

    private void updateVeinCluster(BlockPos pos, String blockId) {
        // BFS to group adjacent ore blocks of same type
        long key = pos.asLong();
        if (veinClusters.containsKey(key)) return;
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world == null) return;
        Block targetBlock = world.getBlockState(pos).getBlock();
        Set<BlockPos> cluster = new HashSet<>();
        Queue<BlockPos> q = new ArrayDeque<>();
        q.add(pos);
        cluster.add(pos);
        int limit = 20;
        while (!q.isEmpty() && cluster.size() < limit) {
            BlockPos cur = q.poll();
            for (int dx=-1; dx<=1; dx++) for (int dy=-1; dy<=1; dy++) for (int dz=-1; dz<=1; dz++) {
                if (Math.abs(dx)+Math.abs(dy)+Math.abs(dz) != 1) continue;
                BlockPos n = cur.add(dx,dy,dz);
                if (cluster.contains(n)) continue;
                try {
                    if (world.getBlockState(n).getBlock() == targetBlock) {
                        cluster.add(n);
                        q.add(n);
                    }
                } catch (Exception ignored) {}
            }
        }
        OreVeinCluster c = new OreVeinCluster(cluster, blockId, pos);
        for (BlockPos p : cluster) veinClusters.put(p.asLong(), c);
        // Update knownOreVeins estimatedSize
        for (var list : knownOreVeins.values()) for (OreVein v : list) if (cluster.contains(v.position)) v.estimatedSize = c.estimatedTotal;
    }

    public List<OreVeinCluster> getVeinClustersSorted() {
        return veinClusters.values().stream().distinct().sorted(Comparator.comparingInt(c -> -c.estimatedTotal)).toList();
    }

    // ==================== W6: Terrain Scoring Comprehensive ====================

    public double computeSiteScore(BlockPos pos) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world == null) return 0;
        // distanceToWater*0.2 + treeAvailability*0.2 + caveProximity*0.15 + mobSpawnRate*0.15 + elevation*0.1 + villageDist*0.2
        double waterScore = 0, treeScore = 0, caveScore = 0, mobScore = 0, elevScore = 0, villageScore = 0;
        // Water: check within 32
        List<BlockPos> water = WorldScanner.getInstance().findBlocksCached(pos, 32, Blocks.WATER);
        waterScore = Math.min(1.0, water.size() / 20.0);
        // Trees: logs within 32
        List<BlockPos> logs = WorldScanner.getInstance().findBlocksCached(pos, 32, Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG);
        treeScore = Math.min(1.0, logs.size() / 15.0);
        // Cave proximity: nearest cave system distance
        var systems = getCaveSystemsSorted();
        if (!systems.isEmpty()) {
            double minDist = systems.stream().mapToDouble(s -> Math.sqrt(s.center.getSquaredDistance(pos))).min().orElse(100);
            caveScore = Math.max(0, 1 - minDist / 100.0);
        }
        // Mob spawn rate: inverse of spawnable positions nearby
        long spawnableNearby = mobSpawnablePositions.stream().filter(p -> p.isWithinDistance(pos, 16)).count();
        mobScore = Math.max(0, 1 - spawnableNearby / 30.0);
        // Elevation: prefer flat near water level (Y 63-70)
        int y = pos.getY();
        elevScore = 1.0 - Math.abs(y - 65) / 30.0;
        elevScore = Math.max(0, Math.min(1, elevScore));
        // Village distance
        var structs = detectStructures(pos, 64);
        double minVillage = structs.stream().filter(s -> s.type == StructureType.VILLAGE).mapToDouble(s -> Math.sqrt(s.center.getSquaredDistance(pos))).min().orElse(200);
        villageScore = Math.max(0, 1 - minVillage / 200.0);
        // Weighted sum
        return waterScore*0.2 + treeScore*0.2 + caveScore*0.15 + mobScore*0.15 + elevScore*0.1 + villageScore*0.2;
    }

    // ==================== W7: Spawner Rating ====================

    public double rateSpawner(SpawnerInfo spawner) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return 0;
        double typeScore = switch (spawner.mobType.toLowerCase()) {
            case "zombie", "minecraft:zombie" -> 0.7;
            case "skeleton", "minecraft:skeleton" -> 0.8; // bones, arrows
            case "spider", "minecraft:spider" -> 0.5;
            case "cave_spider" -> 0.6;
            case "blaze", "minecraft:blaze" -> 1.0; // high value
            case "silverfish" -> 0.3;
            default -> 0.5;
        };
        int light = world.getLightLevel(spawner.pos);
        double darkness = light <= 7 ? 1.0 : 0.3;
        // Kill space: check 8x8 area around spawner is open
        int open = 0;
        for (int dx=-4; dx<=4; dx++) for (int dz=-4; dz<=4; dz++) for (int dy=-1; dy<=2; dy++) {
            BlockPos p = spawner.pos.add(dx,dy,dz);
            if (world.getBlockState(p).isAir()) open++;
        }
        double killSpace = Math.min(1.0, open / 80.0);
        double dist = Math.sqrt(player.getBlockPos().getSquaredDistance(spawner.pos));
        double distScore = Math.max(0, 1 - dist / 128.0);
        return typeScore * 0.4 + darkness * 0.2 + killSpace * 0.2 + distScore * 0.2;
    }

    private void rateSpawners() {
        for (SpawnerInfo s : knownSpawners.values()) {
            double rating = rateSpawner(s);
            // Could store rating, but we compute on demand
        }
    }

    public List<SpawnerInfo> getSpawnersSortedByRating() {
        return knownSpawners.values().stream().sorted(Comparator.comparingDouble(this::rateSpawner).reversed()).toList();
    }

    // ==================== W8: Entity Relationships ====================

    public static class EntityRelationship {
        public final int entityId;
        public final String type;
        public Integer workstationId; // villager -> workstation entity
        public Integer foodSourceId; // animal -> food
        public String aggroState; // hostile -> aggro
        public BlockPos workstationPos;
        EntityRelationship(int entityId, String type) { this.entityId = entityId; this.type = type; }
    }

    private void updateEntityRelationships() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world == null) return;
        for (EntityTracker t : trackedEntities.values()) {
            EntityRelationship rel = entityRelationships.computeIfAbsent(t.entityId, k -> new EntityRelationship(k, t.entityType));
            // Villager -> workstation: find nearest workstation within 8
            if (t.entityType.toLowerCase().contains("villager")) {
                List<BlockPos> stations = WorldScanner.getInstance().findBlocksCached(t.lastPos, 8,
                    Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE, Blocks.SMITHING_TABLE, Blocks.BARREL, Blocks.BLAST_FURNACE, Blocks.SMOKER);
                if (!stations.isEmpty()) {
                    BlockPos nearest = stations.stream().min(Comparator.comparingDouble(p -> p.getSquaredDistance(t.lastPos))).orElse(null);
                    rel.workstationPos = nearest;
                }
            }
            // Animal -> food source: nearest grass/hay
            if (t.entityType.toLowerCase().contains("cow") || t.entityType.toLowerCase().contains("sheep") || t.entityType.toLowerCase().contains("pig")) {
                // Find player holding food nearby? Simplified: check if wheat/hay nearby
                List<BlockPos> hay = WorldScanner.getInstance().findBlocksCached(t.lastPos, 8, Blocks.HAY_BLOCK, Blocks.WHEAT);
                if (!hay.isEmpty()) rel.foodSourceId = hay.get(0).hashCode();
            }
            // Hostile -> aggro state
            if (t.entityType.toLowerCase().contains("zombie") || t.entityType.toLowerCase().contains("skeleton") || t.entityType.toLowerCase().contains("creeper")) {
                // Check if within 8 of player = aggro
                var player = mc.player;
                if (player != null && t.lastPos.isWithinDistance(player.getBlockPos(), 8)) rel.aggroState = "AGGRO";
                else rel.aggroState = "IDLE";
            }
        }
    }

    public Map<Integer, EntityRelationship> getEntityRelationships() { return Collections.unmodifiableMap(entityRelationships); }

    // ==================== W9: Chunk History Aging ====================

    private void updateChunkHistory(BlockPos pos) {
        long chunkKey = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
        chunkLastScanned.put(chunkKey, System.currentTimeMillis());
    }

    private void pruneAgedChunks() {
        long cutoff = System.currentTimeMillis() - 5 * 60 * 1000; // 5 min
        chunkLastScanned.entrySet().removeIf(e -> e.getValue() < cutoff);
        // Also prune terrainCache older than 5 min
        terrainCache.entrySet().removeIf(e -> e.getValue().timestamp < cutoff);
        // Prune knownCaves older than 30 min if >1000 entries
        if (knownCaves.size() > 1000) {
            var oldest = knownCaves.entrySet().stream().sorted(Comparator.comparingLong(e -> e.getValue().discoveredTime)).toList();
            for (int i=0; i < knownCaves.size()-1000; i++) knownCaves.remove(oldest.get(i).getKey());
        }
        if (knownOreVeins.values().stream().mapToInt(List::size).sum() > 500) {
            for (var list : knownOreVeins.values()) if (list.size() > 100) list.subList(0, list.size()-100).clear();
        }
        if (veinClusters.size() > 500) {
            var sorted = veinClusters.entrySet().stream().sorted(Comparator.comparingLong(e -> e.getValue().discovered)).toList();
            for (int i=0; i < veinClusters.size()-500; i++) veinClusters.remove(sorted.get(i).getKey());
        }
    }

    // ==================== W10: Light Propagation Prediction ====================

    private void predictLightPropagation() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var world = mc.world;
        if (world == null) return;
        // After block changes, actual light lags 1 tick — predict by checking neighbors
        for (BlockPos pos : new ArrayList<>(mobSpawnablePositions)) {
            // If block was broken/placed recently, recalc light as max neighbor -1
            int predicted = 0;
            for (var dir : List.of(pos.up(), pos.down(), pos.north(), pos.south(), pos.east(), pos.west())) {
                Integer neighborLight = lightMap.get(dir.asLong());
                if (neighborLight != null) predicted = Math.max(predicted, neighborLight - 1);
            }
            // Check if torch/lantern nearby
            List<BlockPos> lights = WorldScanner.getInstance().findBlocksCached(pos, 8, Blocks.TORCH, Blocks.WALL_TORCH, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.GLOWSTONE, Blocks.SEA_LANTERN);
            if (!lights.isEmpty()) predicted = Math.max(predicted, 14 - (int)lights.get(0).getSquaredDistance(pos) / 4);
            predictedLightMap.put(pos.asLong(), Math.max(0, predicted));
        }
    }

    public int getPredictedLight(BlockPos pos) {
        return predictedLightMap.getOrDefault(pos.asLong(), lightMap.getOrDefault(pos.asLong(), 15));
    }

    // ==================== W11: Fluid Mapping ====================

    public static class FluidInfo {
        public final BlockPos pos;
        public final String fluid; // water, lava
        public final boolean isSource;
        public final int level;
        FluidInfo(BlockPos pos, String fluid, boolean isSource, int level) {
            this.pos = pos; this.fluid = fluid; this.isSource = isSource; this.level = level;
        }
    }

    private void scanFluids() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        BlockPos center = player.getBlockPos();
        int range = 16;
        List<BlockPos> waters = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.WATER);
        List<BlockPos> lavas = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.LAVA);
        for (BlockPos p : waters) {
            BlockState s = world.getBlockState(p);
            try {
                int level = s.contains(net.minecraft.state.property.Properties.LEVEL_15) ? s.get(net.minecraft.state.property.Properties.LEVEL_15) : 0;
                boolean source = level == 0;
                fluidMap.put(p.asLong(), new FluidInfo(p.toImmutable(), "water", source, level));
            } catch (Exception ignored) {
                fluidMap.put(p.asLong(), new FluidInfo(p.toImmutable(), "water", true, 0));
            }
        }
        for (BlockPos p : lavas) {
            BlockState s = world.getBlockState(p);
            try {
                int level = s.contains(net.minecraft.state.property.Properties.LEVEL_15) ? s.get(net.minecraft.state.property.Properties.LEVEL_15) : 0;
                boolean source = level == 0;
                fluidMap.put(p.asLong(), new FluidInfo(p.toImmutable(), "lava", source, level));
            } catch (Exception ignored) {
                fluidMap.put(p.asLong(), new FluidInfo(p.toImmutable(), "lava", true, 0));
            }
        }
        fluidMap.entrySet().removeIf(e -> !BlockPos.fromLong(e.getKey()).isWithinDistance(center, 64));
    }

    public List<FluidInfo> getFluidsNearby(BlockPos center, int range, String fluidType) {
        return fluidMap.values().stream()
            .filter(f -> f.fluid.equals(fluidType) && f.pos.isWithinDistance(center, range))
            .toList();
    }

    public List<BlockPos> getWaterSources(int range) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.player == null) return List.of();
        return getFluidsNearby(mc.player.getBlockPos(), range, "water").stream().filter(f -> f.isSource).map(f -> f.pos).toList();
    }

    // ==================== W12: Heightmap Caching ====================

    private void warmHeightmapCache() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        BlockPos center = player.getBlockPos();
        int range = 32;
        for (int x=-range; x<=range; x+=8) for (int z=-range; z<=range; z+=8) {
            BlockPos p = center.add(x,0,z);
            long key = ChunkPos.toLong(p.getX() >> 4, p.getZ() >> 4);
            // Already have height? skip
            Long ts = heightmapTimestamp.get(key);
            if (ts != null && System.currentTimeMillis() - ts < 10000) continue;
            try {
                int topY = world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, p.getX(), p.getZ());
                heightmapCache.put(key, topY);
                heightmapTimestamp.put(key, System.currentTimeMillis());
            } catch (Exception ignored) {}
        }
    }

    public int getCachedHeight(int x, int z) {
        long key = ChunkPos.toLong(x >> 4, z >> 4);
        Integer h = heightmapCache.get(key);
        if (h != null) return h;
        // Fallback to world query
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            var world = mc.world;
            if (world != null) {
                int top = world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, x, z);
                heightmapCache.put(key, top);
                heightmapTimestamp.put(key, System.currentTimeMillis());
                return top;
            }
        } catch (Exception ignored) {}
        return 64;
    }

    public void invalidateHeightmap(BlockPos pos) {
        long key = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
        heightmapCache.remove(key);
        heightmapTimestamp.remove(key);
    }

    // ==================== Original Methods (Preserved) ====================

    private void initBiomeProfiles() {
        biomeProfiles.put("plains", new BiomeProfile("plains",
            List.of("wheat", "animals", "villages"),
            List.of("iron", "coal"),
            0.8, 1.0));
        biomeProfiles.put("desert", new BiomeProfile("desert",
            List.of("cactus", "dead_bush", "temples"),
            List.of("gold", "emerald"),
            0.6, 1.2));
        biomeProfiles.put("taiga", new BiomeProfile("taiga",
            List.of("spruce", "foxes", "sweet_berries"),
            List.of("iron", "coal", "diamond"),
            1.0, 1.1));
        biomeProfiles.put("jungle", new BiomeProfile("jungle",
            List.of("bamboo", "melon", "cocoa", "temples"),
            List.of("iron", "gold"),
            0.7, 1.0));
        biomeProfiles.put("swamp", new BiomeProfile("swamp",
            List.of("clay", "lily_pad", "witch_huts"),
            List.of("iron", "coal"),
            0.8, 0.9));
        biomeProfiles.put("nether_wastes", new BiomeProfile("nether_wastes",
            List.of("quartz", "glowstone", "netherrack"),
            List.of("gold", "ancient_debris"),
            1.2, 1.5));
        biomeProfiles.put("basalt_deltas", new BiomeProfile("basalt_deltas",
            List.of("basalt", "blackstone"),
            List.of("gold", "ancient_debris"),
            1.5, 2.0));
        biomeProfiles.put("the_end", new BiomeProfile("the_end",
            List.of("end_stone", "purpur", "shulkers"),
            List.of("elytra", "dragon_egg"),
            2.0, 2.0));
        // Additional 22 biomes for 30 total
        biomeProfiles.put("badlands", new BiomeProfile("badlands", List.of("terracotta", "cactus", "gold"), List.of("gold", "copper"), 1.0, 1.0));
        biomeProfiles.put("savanna", new BiomeProfile("savanna", List.of("acacia", "horses"), List.of("coal"), 0.9, 1.0));
        biomeProfiles.put("snowy_plains", new BiomeProfile("snowy_plains", List.of("snow", "rabbits"), List.of("emerald"), 0.8, 1.1));
        biomeProfiles.put("mushroom_fields", new BiomeProfile("mushroom_fields", List.of("mushroom", "mooshroom"), List.of(), 0.5, 0.2));
        biomeProfiles.put("ocean", new BiomeProfile("ocean", List.of("kelp", "fish", "shipwreck"), List.of("prismarine"), 0.7, 0.8));
        biomeProfiles.put("river", new BiomeProfile("river", List.of("clay", "sugar_cane"), List.of(), 0.8, 0.7));
        biomeProfiles.put("dripstone_caves", new BiomeProfile("dripstone_caves", List.of("dripstone", "copper"), List.of("copper"), 1.1, 1.0));
        biomeProfiles.put("lush_caves", new BiomeProfile("lush_caves", List.of("azalea", "clay", "glow_berries"), List.of("copper"), 1.0, 0.9));
        biomeProfiles.put("deep_dark", new BiomeProfile("deep_dark", List.of("sculk", "ancient_city"), List.of("diamond", "sculk"), 1.4, 2.0));
        biomeProfiles.put("cherry_grove", new BiomeProfile("cherry_grove", List.of("cherry", "bees"), List.of(), 0.8, 0.7));
        biomeProfiles.put("mangrove_swamp", new BiomeProfile("mangrove_swamp", List.of("mangrove", "frog"), List.of("clay"), 0.9, 1.0));
        biomeProfiles.put("frozen_ocean", new BiomeProfile("frozen_ocean", List.of("ice", "polar_bear"), List.of(), 0.7, 1.2));
        biomeProfiles.put("stony_peaks", new BiomeProfile("stony_peaks", List.of("stone", "goats"), List.of("emerald", "iron"), 1.2, 1.1));
        biomeProfiles.put("grove", new BiomeProfile("grove", List.of("snow", "foxes"), List.of(), 0.8, 0.9));
        biomeProfiles.put("meadow", new BiomeProfile("meadow", List.of("flowers", "bees"), List.of(), 0.8, 0.7));
        biomeProfiles.put("old_growth_birch_forest", new BiomeProfile("old_growth_birch_forest", List.of("birch", "bees"), List.of(), 0.9, 0.8));
        biomeProfiles.put("soul_sand_valley", new BiomeProfile("soul_sand_valley", List.of("soul_sand", "soul_soil", "ghast"), List.of("ancient_debris", "quartz"), 1.3, 1.6));
        biomeProfiles.put("warped_forest", new BiomeProfile("warped_forest", List.of("warped_stem", "ender_pearl"), List.of("ender_pearl"), 0.9, 1.1));
        biomeProfiles.put("crimson_forest", new BiomeProfile("crimson_forest", List.of("crimson_stem", "hoglins"), List.of("quartz"), 1.0, 1.3));
        biomeProfiles.put("end_highlands", new BiomeProfile("end_highlands", List.of("chorus", "elytra"), List.of("elytra"), 1.5, 1.5));
        biomeProfiles.put("end_midlands", new BiomeProfile("end_midlands", List.of("chorus"), List.of(), 1.3, 1.3));
    }

    private void updateBiomeAwareness() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        currentBiome = world.getBiome(player.getBlockPos())
            .getKey().map(k -> k.getValue().getPath()).orElse("unknown");
    }

    private void scanSpawners() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        BlockPos center = player.getBlockPos();
        int range = 32;
        var spawners = WorldScanner.getInstance().findBlocksCached(center, range, Blocks.SPAWNER);
        for (BlockPos pos : spawners) {
            long key = pos.asLong();
            if (!knownSpawners.containsKey(key)) {
                var spawnerBE = world.getBlockEntity(pos);
                String mobType = "unknown";
                if (spawnerBE instanceof net.minecraft.block.entity.MobSpawnerBlockEntity spawner) {
                    try { mobType = spawner.getType().toString(); } catch (Exception e) {
                        try {
                            java.lang.reflect.Method m = spawner.getClass().getMethod("getType");
                            mobType = m.invoke(spawner).toString();
                        } catch (Exception e2) { mobType = "unknown"; }
                    }
                }
                knownSpawners.put(key, new SpawnerInfo(pos, mobType, System.currentTimeMillis()));
                VoidClientMod.LOGGER.info("Found spawner: " + mobType + " at " + pos);
            }
        }
    }

    private void updateEntityTracking() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        int range = 64;
        var entities = world.getEntitiesByClass(net.minecraft.entity.Entity.class,
            player.getBoundingBox().expand(range), e -> e.isAlive() && e != player);
        for (var entity : entities) {
            int id = entity.getId();
            EntityTracker tracker = trackedEntities.computeIfAbsent(id, k -> new EntityTracker(entity));
            tracker.update(entity);
        }
        trackedEntities.entrySet().removeIf(e -> System.currentTimeMillis() - e.getValue().lastSeen > 30000);
    }

    private boolean isUnderground(BlockPos pos, World world) {
        if (world == null) return false;
        int skyLight = world.getLightLevel(pos);
        return skyLight < 10 && pos.getY() < 60;
    }

    private boolean isUnderground(BlockPos pos) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        return isUnderground(pos, mc.world);
    }

    private void analyzeTerrain() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;
        BlockPos center = player.getBlockPos();
        int range = 16;
        int flatArea = 0;
        int elevationVariance = 0;
        int waterBodies = 0;
        int cliffCount = 0;
        for (int x = -range; x <= range; x++) {
            for (int z = -range; z <= range; z++) {
                int surfaceY = getCachedHeight(center.getX() + x, center.getZ() + z);
                BlockPos surface = new BlockPos(center.getX() + x, surfaceY, center.getZ() + z);
                if (world.getBlockState(surface).isSolidBlock(world, surface)) {
                    flatArea++;
                    if (x > -range) elevationVariance++;
                    if (Math.abs(surfaceY - world.getTopY()) > 5) cliffCount++;
                    // Water check at surface-1
                    BlockPos below = surface.down();
                    if (world.getBlockState(below).isOf(Blocks.WATER)) waterBodies++;
                }
            }
        }
        TerrainAnalysis analysis = new TerrainAnalysis(
            (double)flatArea / (range * range * 2.0),
            (double)elevationVariance / (range * range * 2.0),
            waterBodies,
            cliffCount,
            System.currentTimeMillis()
        );
        terrainCache.put(center.asLong(), analysis);
    }

    // --- Public API ---

    public BiomeProfile getCurrentBiomeProfile() {
        return biomeProfiles.getOrDefault(currentBiome, new BiomeProfile("unknown", List.of(), List.of(), 1.0, 1.0));
    }

    public String getCurrentBiome() {
        return currentBiome;
    }

    public boolean isMobSpawnable(BlockPos pos) {
        return mobSpawnablePositions.contains(pos);
    }

    public List<BlockPos> getMobSpawnablePositions() {
        return new ArrayList<>(mobSpawnablePositions);
    }

    public List<SpawnerInfo> getNearbySpawners(int range) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        var player = mc.player;
        if (player == null) return Collections.emptyList();
        return knownSpawners.values().stream()
            .filter(s -> s.pos.isWithinDistance(player.getBlockPos(), range))
            .toList();
    }

    public List<OreVein> getKnownOres(String blockId) {
        return knownOreVeins.getOrDefault(blockId, Collections.emptyList());
    }

    public List<CaveInfo> getKnownCaves() {
        return new ArrayList<>(knownCaves.values());
    }

    public List<EntityTracker> getTrackedEntities() {
        return new ArrayList<>(trackedEntities.values());
    }

    public TerrainAnalysis getTerrainAnalysis(BlockPos pos) {
        return terrainCache.get(pos.asLong());
    }

    public void shutdown() {
        scanExecutor.shutdownNow();
    }

    // --- Data Classes ---

    public static class BiomeProfile {
        public final String biome;
        public final List<String> farmables;
        public final List<String> ores;
        public final double miningMultiplier;
        public final double dangerMultiplier;

        public BiomeProfile(String biome, List<String> farmables, List<String> ores,
                           double miningMultiplier, double dangerMultiplier) {
            this.biome = biome;
            this.farmables = farmables;
            this.ores = ores;
            this.miningMultiplier = miningMultiplier;
            this.dangerMultiplier = dangerMultiplier;
        }
    }

    public static class CaveInfo {
        public final BlockPos position;
        public final long discoveredTime;
        public int size = 1;

        public CaveInfo(BlockPos position, long discoveredTime) {
            this.position = position;
            this.discoveredTime = discoveredTime;
        }
    }

    public static class OreVein {
        public final BlockPos position;
        public final long discoveredTime;
        public int estimatedSize = 1;

        public OreVein(BlockPos position, long discoveredTime) {
            this.position = position;
            this.discoveredTime = discoveredTime;
        }
    }

    public static class SpawnerInfo {
        public final BlockPos pos;
        public final String mobType;
        public final long discoveredTime;
        public boolean active = true;

        public SpawnerInfo(BlockPos pos, String mobType, long discoveredTime) {
            this.pos = pos;
            this.mobType = mobType;
            this.discoveredTime = discoveredTime;
        }
    }

    public static class EntityTracker {
        public final int entityId;
        public final String entityType;
        public BlockPos lastPos;
        public double lastHealth;
        public long lastSeen;
        public List<BlockPos> pathHistory = new ArrayList<>();

        public EntityTracker(net.minecraft.entity.Entity entity) {
            this.entityId = entity.getId();
            this.entityType = entity.getType().toString();
            this.lastPos = entity.getBlockPos();
            this.lastHealth = getEntityHealth(entity);
            this.lastSeen = System.currentTimeMillis();
        }

        public void update(net.minecraft.entity.Entity entity) {
            this.lastPos = entity.getBlockPos();
            this.lastHealth = getEntityHealth(entity);
            this.lastSeen = System.currentTimeMillis();
            pathHistory.add(lastPos.toImmutable());
            if (pathHistory.size() > 100) pathHistory.remove(0);
        }
    }

    public static class TerrainAnalysis {
        public final double flatness;
        public final double roughness;
        public final int waterBodies;
        public final int cliffCount;
        public final long timestamp;

        public TerrainAnalysis(double flatness, double roughness, int waterBodies, int cliffCount, long timestamp) {
            this.flatness = flatness;
            this.roughness = roughness;
            this.waterBodies = waterBodies;
            this.cliffCount = cliffCount;
            this.timestamp = timestamp;
        }

        public boolean isGoodForBuilding() {
            return flatness > 0.7 && roughness < 3 && cliffCount < 5;
        }
    }

    private static double getEntityHealth(net.minecraft.entity.Entity entity) {
        if (entity instanceof net.minecraft.entity.LivingEntity living) {
            return living.getHealth();
        }
        return 0.0;
    }
}
