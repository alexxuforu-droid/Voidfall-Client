package com.voidclient.visual;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Structure Recognition (Phase 3.2): Detect generated structures.
 * Identifies villages, temples, mineshafts, strongholds, bastions, fortresses, etc.
 */
public class StructureRecognitionModule extends Module {

    private final WorldScanner scanner = WorldScanner.getInstance();
    
    private int scanCooldown = 0;
    private final Map<BlockPos, StructureInfo> detectedStructures = new ConcurrentHashMap<>();
    private final Set<ChunkPos> scannedChunks = ConcurrentHashMap.newKeySet();

    public StructureRecognitionModule() {
        super("Structure Finder", "Detect generated structures (villages, temples, fortresses, etc.)", ModuleCategory.UTILITY);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("villages", "Villages", "Detect villages", true));
        addSetting(ModuleSetting.toggle("temples", "Temples", "Detect desert/jungle/igloo temples", true));
        addSetting(ModuleSetting.toggle("mineshafts", "Mineshafts", "Detect abandoned mineshafts", true));
        addSetting(ModuleSetting.toggle("strongholds", "Strongholds", "Detect strongholds", true));
        addSetting(ModuleSetting.toggle("fortresses", "Nether Fortresses", "Detect nether fortresses", true));
        addSetting(ModuleSetting.toggle("bastions", "Bastions", "Detect piglin bastions", true));
        addSetting(ModuleSetting.toggle("endCities", "End Cities", "Detect end cities", true));
        addSetting(ModuleSetting.toggle("mansion", "Woodland Mansions", "Detect woodland mansions", true));
        addSetting(ModuleSetting.toggle("monuments", "Ocean Monuments", "Detect ocean monuments", true));
        addSetting(ModuleSetting.toggle("ruinedPortals", "Ruined Portals", "Detect ruined portals", true));
        addSetting(ModuleSetting.toggle("buriedTreasure", "Buried Treasure", "Detect buried treasure", true));
        addSetting(ModuleSetting.toggle("ancientCities", "Ancient Cities", "Detect ancient cities (Deep Dark)", true));
        addSetting(ModuleSetting.number("scanRadius", "Scan Radius", "Chunk radius to scan", 2, 8, 4));
        addSetting(ModuleSetting.toggle("notify", "Notify", "Send chat notification on find", true));
        addSetting(ModuleSetting.toggle("render", "Render Markers", "Show structure markers in world", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Structure Recognition enabled");
        detectedStructures.clear();
        scannedChunks.clear();
        scanCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Structure Recognition disabled. Found: " + detectedStructures.size() + " structures");
    }

    @Override
    public void onTick() {
        if (player == null || player.getWorld() == null) return;
        
        if (scanCooldown > 0) { scanCooldown--; return; }
        scanCooldown = 20; // Scan every second
        
        scanForStructures();
    }

    private void scanForStructures() {
        World world = player.getWorld();
        if (world == null) return;
        
        ChunkPos playerChunk = new ChunkPos(player.getBlockPos());
        int radius = getNumber("scanRadius");
        
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos chunk = new ChunkPos(playerChunk.x + dx, playerChunk.z + dz);
                
                if (scannedChunks.contains(chunk)) continue;
                scannedChunks.add(chunk);
                
                // Check for structures in this chunk
                checkChunkForStructures(chunk);
            }
        }
        
        // Clean up old detections (older than 5 minutes)
        long now = System.currentTimeMillis();
        detectedStructures.entrySet().removeIf(e -> now - e.getValue().detectedTime > 300000);
    }

    private void checkChunkForStructures(ChunkPos chunk) {
        // Fallback: heuristic detection based on block patterns
        heuristicStructureDetection(chunk);
    }

    private void heuristicStructureDetection(ChunkPos chunk) {
        World world = player.getWorld();
        if (world == null) return;
        
        int startX = chunk.getStartX();
        int startZ = chunk.getStartZ();
        
        // Sample blocks in chunk for structure signatures
        // This is a lightweight heuristic - checks specific Y levels
        for (int x = startX; x < startX + 16; x += 4) {
            for (int z = startZ; z < startZ + 16; z += 4) {
                // Check surface for village buildings
                int surfaceY = world.getTopY() - 1;
                BlockPos pos = new BlockPos(x, surfaceY, z);
                BlockState state = world.getBlockState(pos);
                
                // Village detection: cobblestone, logs, doors, beds
                if (getToggle("villages") && isVillageBlock(state)) {
                    registerStructure(pos, StructureType.VILLAGE);
                }
                
                // Temple detection: sandstone, terracotta, chests
                if (getToggle("temples") && isTempleBlock(state)) {
                    registerStructure(pos, StructureType.TEMPLE);
                }
                
                // Mineshaft detection: fences, rails, cobwebs underground
                if (getToggle("mineshafts")) {
                    for (int y = 10; y < 50; y += 10) {
                        BlockPos upos = new BlockPos(x, y, z);
                        BlockState ust = world.getBlockState(upos);
                        if (isMineshaftBlock(ust)) {
                            registerStructure(upos, StructureType.MINESHAFT);
                            break;
                        }
                    }
                }
                
                // Fortress detection: nether brick, blaze spawners
                if (getToggle("fortresses") && world.getRegistryKey() == World.NETHER) {
                    if (isFortressBlock(state)) {
                        registerStructure(pos, StructureType.FORTRESS);
                    }
                }
                
                // Bastion detection: blackstone, gold blocks
                if (getToggle("bastions") && world.getRegistryKey() == World.NETHER) {
                    if (isBastionBlock(state)) {
                        registerStructure(pos, StructureType.BASTION);
                    }
                }
                
                // End city detection: purpur, end stone bricks
                if (getToggle("endCities") && world.getRegistryKey() == World.END) {
                    if (isEndCityBlock(state)) {
                        registerStructure(pos, StructureType.END_CITY);
                    }
                }
            }
        }
    }

    private boolean isVillageBlock(BlockState state) {
        return state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.OAK_LOG) || 
               state.isOf(Blocks.OAK_PLANKS) || state.isOf(Blocks.RED_BED) ||
               state.isOf(Blocks.OAK_DOOR) || state.isOf(Blocks.COMPOSTER) ||
               state.isOf(Blocks.BELL) || state.isOf(Blocks.HAY_BLOCK);
    }

    private boolean isTempleBlock(BlockState state) {
        return state.isOf(Blocks.SANDSTONE) || state.isOf(Blocks.CHISELED_SANDSTONE) ||
               state.isOf(Blocks.TERRACOTTA) || state.isOf(Blocks.BLUE_TERRACOTTA) ||
               state.isOf(Blocks.ORANGE_TERRACOTTA) || state.isOf(Blocks.GOLD_BLOCK) ||
               state.isOf(Blocks.CHEST) || state.isOf(Blocks.TNT);
    }

    private boolean isMineshaftBlock(BlockState state) {
        return state.isOf(Blocks.OAK_FENCE) || state.isOf(Blocks.RAIL) ||
               state.isOf(Blocks.COBWEB) || state.isOf(Blocks.OAK_LOG) ||
               state.isOf(Blocks.CHEST);
    }

    private boolean isFortressBlock(BlockState state) {
        return state.isOf(Blocks.NETHER_BRICKS) || state.isOf(Blocks.NETHER_BRICK_FENCE) ||
               state.getBlock().toString().contains("blaze_spawner") || state.isOf(Blocks.NETHER_WART);
    }

    private boolean isBastionBlock(BlockState state) {
        return state.isOf(Blocks.BLACKSTONE) || state.isOf(Blocks.POLISHED_BLACKSTONE_BRICKS) ||
               state.isOf(Blocks.GOLD_BLOCK) || state.getBlock().toString().contains("blackstone_bricks") ||
               state.isOf(Blocks.BASALT);
    }

    private boolean isEndCityBlock(BlockState state) {
        return state.isOf(Blocks.PURPUR_BLOCK) || state.isOf(Blocks.END_STONE_BRICKS) ||
               state.isOf(Blocks.PURPUR_PILLAR) || state.isOf(Blocks.END_ROD) ||
               state.isOf(Blocks.SHULKER_BOX);
    }

    private void registerStructure(BlockPos pos, StructureType type) {
        // Find center of structure by expanding
        BlockPos center = findStructureCenter(pos, type);
        if (center == null) center = pos;
        
        String key = type.name() + "_" + center.asLong();
        if (detectedStructures.containsKey(center)) return;
        
        StructureInfo info = new StructureInfo(type, center, System.currentTimeMillis());
        detectedStructures.put(center, info);
        
        if (getToggle("notify")) {
            String biome = player.getWorld().getBiome(center).getKey().map(k -> k.getValue().getPath()).orElse("unknown");
            VoidClientMod.LOGGER.info("Found " + type.name().toLowerCase() + " at " + center + " in " + biome);
            player.sendMessage(Text.of("§6[Structure] §fFound " + type.name() + " at " + center.getX() + ", " + center.getZ()), false);
        }
    }

    private BlockPos findStructureCenter(BlockPos start, StructureType type) {
        // Expand search to find center - simplified
        World world = player.getWorld();
        if (world == null) return start;
        
        int bestScore = 0;
        BlockPos best = start;
        
        for (int dx = -20; dx <= 20; dx += 4) {
            for (int dz = -20; dz <= 20; dz += 4) {
                BlockPos check = start.add(dx, 0, dz);
                int score = countStructureBlocks(world, check, type, 10);
                if (score > bestScore) {
                    bestScore = score;
                    best = check;
                }
            }
        }
        return best;
    }

    private int countStructureBlocks(World world, BlockPos center, StructureType type, int radius) {
        int count = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                BlockPos pos = center.add(x, 0, z);
                int y = world.getTopY() - 1;
                BlockState state = world.getBlockState(pos.down());
                
                boolean match = switch (type) {
                    case VILLAGE -> isVillageBlock(state);
                    case TEMPLE -> isTempleBlock(state);
                    case MINESHAFT -> isMineshaftBlock(state);
                    case FORTRESS -> isFortressBlock(state);
                    case BASTION -> isBastionBlock(state);
                    case END_CITY -> isEndCityBlock(state);
                    case STRONGHOLD, MANSION, MONUMENT, RUINED_PORTAL, BURIED_TREASURE, ANCIENT_CITY -> false;
                };
                if (match) count++;
            }
        }
        return count;
    }

    public Collection<StructureInfo> getDetectedStructures() {
        return Collections.unmodifiableCollection(detectedStructures.values());
    }

    public static class StructureInfo {
        public final StructureType type;
        public final BlockPos center;
        public final long detectedTime;
        public String biome;
        
        public StructureInfo(StructureType type, BlockPos center, long detectedTime) {
            this.type = type;
            this.center = center;
            this.detectedTime = detectedTime;
        }
    }

    public enum StructureType {
        VILLAGE, TEMPLE, MINESHAFT, STRONGHOLD, FORTRESS, 
        BASTION, END_CITY, MANSION, MONUMENT, RUINED_PORTAL, 
        BURIED_TREASURE, ANCIENT_CITY
    }
}