package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.*;

public class TreeFarmModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    private InventoryManager inventory;
    private WorldScanner scanner;
    
    private BlockPos farmCenter;
    private int farmRadius = 10;
    
    private List<BlockPos> logPositions;
    private int currentLogIndex;
    
    // Track dirt/grass blocks under trees for replanting
    private Map<BlockPos, BlockPos> logToDirtMap;
    
    private int chopCount;
    private int replantCount;
    
    private static final Set<String> LOG_IDS = new HashSet<>();
    static {
        LOG_IDS.add("minecraft:oak_log"); LOG_IDS.add("minecraft:spruce_log");
        LOG_IDS.add("minecraft:birch_log"); LOG_IDS.add("minecraft:jungle_log");
        LOG_IDS.add("minecraft:acacia_log"); LOG_IDS.add("minecraft:dark_oak_log");
        LOG_IDS.add("minecraft:mangrove_log"); LOG_IDS.add("minecraft:cherry_log");
    }
    
    private static final Set<String> LEAF_IDS = new HashSet<>();
    static {
        LEAF_IDS.add("minecraft:oak_leaves"); LEAF_IDS.add("minecraft:spruce_leaves");
        LEAF_IDS.add("minecraft:birch_leaves"); LEAF_IDS.add("minecraft:jungle_leaves");
        LEAF_IDS.add("minecraft:acacia_leaves"); LEAF_IDS.add("minecraft:dark_oak_leaves");
        LEAF_IDS.add("minecraft:mangrove_leaves"); LEAF_IDS.add("minecraft:cherry_leaves");
    }
    
    // State machine for tree processing
    private enum TreeState { MOVING_TO_LOG, CHOPPING, REPLANTING, IDLE }
    private TreeState currentState = TreeState.IDLE;
    private int breakProgress = 0;
    private int replantCooldown = 0;
    
    public TreeFarmModule() {
        super("Tree Farming", "Auto-chop trees, collect logs, replant saplings", ModuleCategory.FARMING);
        
        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();
        inventory = InventoryManager.getInstance();
        scanner = WorldScanner.getInstance();
        
        logPositions = new ArrayList<>();
        logToDirtMap = new HashMap<>();
        currentLogIndex = 0;
        chopCount = 0;
        replantCount = 0;
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("farmRadius", "Farm Radius", "Radius to scan for trees", 4, 32, 10));
        addSetting(ModuleSetting.toggle("replant", "Replant Saplings", "Automatically replant after chopping", true));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.AXE, "Requires an Axe in hotbar"));
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Tree Farming enabled");
        farmRadius = getNumber("farmRadius");
        if (player != null) {
            farmCenter = player.getBlockPos();
        }
        currentState = TreeState.IDLE;
        scanForTrees();
    }
    
    @Override
    public void onDisable() {
        if (chopCount > 0) {
            com.voidclient.stats.Statistics.getInstance().addTreesChopped(chopCount);
        }
        VoidClientMod.LOGGER.info("Tree Farming disabled. Chopped: " + chopCount + ", Replanted: " + replantCount);
        controller.stop();
    }
    
    @Override
    public void onTick() {
        if (player == null || farmCenter == null) return;
        
        switch (currentState) {
            case IDLE -> {
                if (currentLogIndex >= logPositions.size()) {
                    scanForTrees();
                    if (logPositions.isEmpty()) {
                        return; // No trees found
                    }
                }
                currentState = TreeState.MOVING_TO_LOG;
            }
            case MOVING_TO_LOG -> {
                if (currentLogIndex >= logPositions.size()) {
                    currentState = TreeState.IDLE;
                    return;
                }
                
                BlockPos logPos = logPositions.get(currentLogIndex);
                double dist = player.squaredDistanceTo(logPos.getX() + 0.5, logPos.getY(), logPos.getZ() + 0.5);
                
                if (dist <= 9) { // Within 3 blocks
                    currentState = TreeState.CHOPPING;
                    breakProgress = 0;
                } else {
                    // Move toward tree
                    pathFinder.findPath(player.getBlockPos(), logPos);
                }
            }
            case CHOPPING -> {
                if (currentLogIndex >= logPositions.size()) {
                    currentState = TreeState.IDLE;
                    return;
                }
                
                BlockPos logPos = logPositions.get(currentLogIndex);
                
                // Check if block still exists
                World world = player.getWorld();
                BlockState state = world.getBlockState(logPos);
                String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
                
                if (!LOG_IDS.contains(blockId)) {
                    // Log already gone, move to replanting
                    BlockPos dirtPos = logToDirtMap.get(logPos);
                    if (dirtPos != null) {
                        currentState = TreeState.REPLANTING;
                        replantCooldown = 0;
                    } else {
                        currentLogIndex++;
                        currentState = TreeState.MOVING_TO_LOG;
                    }
                    return;
                }
                
                // Break the log
                controller.lookAtBlock(logPos);
                boolean breaking = controller.breakBlock(logPos);
                
                if (breaking) {
                    breakProgress++;
                    if (breakProgress >= 10) { // After enough ticks, block should break
                        chopCount++;
                        // Find the dirt block for replanting (block below the lowest log of this tree)
                        BlockPos dirtPos = findDirtUnderTree(logPos);
                        if (dirtPos != null) {
                            logToDirtMap.put(logPos, dirtPos);
                        }
                        
                        currentLogIndex++;
                        breakProgress = 0;
                        
                        // Go to replant phase
                        BlockPos dPos = logToDirtMap.get(logPos);
                        if (dPos != null && hasSapling()) {
                            currentState = TreeState.REPLANTING;
                            replantCooldown = 0;
                        } else {
                            currentState = TreeState.MOVING_TO_LOG;
                        }
                    }
                }
            }
            case REPLANTING -> {
                replantCooldown++;
                if (replantCooldown < 5) return; // Wait a bit before replanting
                
                // Find a suitable sapling to plant
                if (hasSapling()) {
                    // Find a dirt block to plant on
                    BlockPos dirtToPlant = null;
                    for (Map.Entry<BlockPos, BlockPos> entry : logToDirtMap.entrySet()) {
                        BlockPos dirt = entry.getValue();
                        BlockState above = player.getWorld().getBlockState(dirt.up());
                        if (above.isAir()) {
                            dirtToPlant = dirt;
                            break;
                        }
                    }
                    
                    if (dirtToPlant != null) {
                        double dist = player.squaredDistanceTo(dirtToPlant.getX() + 0.5, dirtToPlant.getY(), dirtToPlant.getZ() + 0.5);
                        
                        if (dist <= 9) {
                            // Plant sapling
                            selectSapling();
                            boolean placed = controller.placeBlock(dirtToPlant.up(), Direction.UP);
                            if (placed) {
                                replantCount++;
                                // Remove from map
                                logToDirtMap.values().remove(dirtToPlant);
                            }
                        } else {
                            pathFinder.findPath(player.getBlockPos(), dirtToPlant);
                        }
                    } else {
                        // No more spots to replant
                        currentState = TreeState.MOVING_TO_LOG;
                    }
                } else {
                    // No saplings, continue chopping
                    currentState = TreeState.MOVING_TO_LOG;
                }
            }
        }
    }
    
    private boolean hasSapling() {
        return inventory.hasItem(Items.OAK_SAPLING) || inventory.hasItem(Items.SPRUCE_SAPLING) ||
               inventory.hasItem(Items.BIRCH_SAPLING) || inventory.hasItem(Items.JUNGLE_SAPLING) ||
               inventory.hasItem(Items.ACACIA_SAPLING) || inventory.hasItem(Items.DARK_OAK_SAPLING) ||
               inventory.hasItem(Items.CHERRY_SAPLING);
    }
    
    private void selectSapling() {
        if (inventory.hasItem(Items.OAK_SAPLING)) inventory.swapToItem(Items.OAK_SAPLING);
        else if (inventory.hasItem(Items.SPRUCE_SAPLING)) inventory.swapToItem(Items.SPRUCE_SAPLING);
        else if (inventory.hasItem(Items.BIRCH_SAPLING)) inventory.swapToItem(Items.BIRCH_SAPLING);
        else if (inventory.hasItem(Items.JUNGLE_SAPLING)) inventory.swapToItem(Items.JUNGLE_SAPLING);
        else if (inventory.hasItem(Items.ACACIA_SAPLING)) inventory.swapToItem(Items.ACACIA_SAPLING);
        else if (inventory.hasItem(Items.DARK_OAK_SAPLING)) inventory.swapToItem(Items.DARK_OAK_SAPLING);
        else if (inventory.hasItem(Items.CHERRY_SAPLING)) inventory.swapToItem(Items.CHERRY_SAPLING);
    }
    
    private BlockPos findDirtUnderTree(BlockPos logPos) {
        World world = player.getWorld();
        // Go straight down from the log to find dirt/grass
        for (int y = logPos.getY(); y > logPos.getY() - 20; y--) {
            BlockPos checkPos = new BlockPos(logPos.getX(), y, logPos.getZ());
            BlockState state = world.getBlockState(checkPos);
            if (state.isOf(Blocks.DIRT) || state.isOf(Blocks.GRASS_BLOCK) || state.isOf(Blocks.FARMLAND)) {
                BlockState above = world.getBlockState(checkPos.up());
                if (above.isAir()) {
                    return checkPos;
                }
            }
            if (state.isSolidBlock(world, checkPos) && !LOG_IDS.contains(Registries.BLOCK.getId(state.getBlock()).toString())) {
                break; // Hit a non-log solid block
            }
        }
        return null;
    }
    
    private void scanForTrees() {
        World world = player.getWorld();
        if (world == null) return;
        
        logPositions.clear();
        logToDirtMap.clear();
        
        for (int x = -farmRadius; x <= farmRadius; x++) {
            for (int y = 0; y <= 12; y++) {
                for (int z = -farmRadius; z <= farmRadius; z++) {
                    BlockPos pos = farmCenter.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
                    
                    if (LOG_IDS.contains(blockId) && hasLeavesNearby(world, pos)) {
                        logPositions.add(pos);
                    }
                }
            }
        }
        
        // Sort by Y (bottom logs first) then distance
        logPositions.sort((a, b) -> {
            if (a.getY() != b.getY()) return a.getY() - b.getY();
            return Double.compare(
                a.getSquaredDistance(farmCenter),
                b.getSquaredDistance(farmCenter)
            );
        });
        
        currentLogIndex = 0;
        VoidClientMod.LOGGER.info("Found " + logPositions.size() + " logs to chop");
    }
    
    private boolean hasLeavesNearby(World world, BlockPos pos) {
        for (int x = -2; x <= 2; x++) {
            for (int y = -1; y <= 3; y++) {
                for (int z = -2; z <= 2; z++) {
                    BlockState state = world.getBlockState(pos.add(x, y, z));
                    String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
                    if (LEAF_IDS.contains(blockId)) return true;
                }
            }
        }
        return false;
    }
    
    public int getChopCount() { return chopCount; }
    public int getReplantCount() { return replantCount; }
    public int getProgress() {
        if (logPositions.isEmpty()) return 0;
        return (int) ((currentLogIndex / (double) logPositions.size()) * 100);
    }
}
