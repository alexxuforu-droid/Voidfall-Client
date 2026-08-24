package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class AutoBuildModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    private InventoryManager inventory;
    
    private BlockPos corner1;
    private BlockPos corner2;
    private BlockState buildBlock;
    
    private List<BlockPos> positionsToFill;
    private int currentIndex;
    
    private int blocksPlaced;
    
    public AutoBuildModule() {
        super("Auto Build", "Build structures in selected area", ModuleCategory.BUILDING);
        
        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();
        inventory = InventoryManager.getInstance();
        
        positionsToFill = new ArrayList<>();
        currentIndex = 0;
        blocksPlaced = 0;
        
        buildBlock = Blocks.STONE.getDefaultState();
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Build enabled");
        
        if (player != null && corner1 != null && corner2 != null) {
            scanArea();
        }
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Build disabled. Placed: " + blocksPlaced + " blocks");
        controller.stop();
    }
    
    @Override
    public void onTick() {
        if (player == null) return;
        
        if (corner1 == null || corner2 == null) {
            return;
        }
        
        if (currentIndex >= positionsToFill.size()) {
            VoidClientMod.LOGGER.info("Build complete!");
            disable();
            return;
        }
        
        if (positionsToFill.isEmpty()) {
            return;
        }
        
        BlockPos pos = positionsToFill.get(currentIndex);
        
        if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > 9) {
            pathFinder.findPath(player.getBlockPos(), pos);
            return;
        }
        
        if (!inventory.hasItem(buildBlock.getBlock().asItem())) {
            VoidClientMod.LOGGER.warn("Out of blocks!");
            disable();
            return;
        }
        
        inventory.swapToItem(buildBlock.getBlock().asItem());
        
        controller.lookAtBlock(pos);
        controller.placeBlock(pos, net.minecraft.util.math.Direction.DOWN);
        
        blocksPlaced++;
        currentIndex++;
        
        controller.setActionDelay(3 + (int) (Math.random() * 3));
    }
    
    private void scanArea() {
        World world = player.getWorld();
        if (world == null) return;
        
        positionsToFill.clear();
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int maxY = Math.max(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.isAir()) {
                        positionsToFill.add(pos);
                    }
                }
            }
        }
        
        currentIndex = 0;
        VoidClientMod.LOGGER.info("Found " + positionsToFill.size() + " positions to fill");
    }
    
    public void setCorners(BlockPos c1, BlockPos c2) {
        this.corner1 = c1;
        this.corner2 = c2;
        
        if (isEnabled()) {
            scanArea();
        }
    }
    
    public void setBuildBlock(BlockState block) {
        this.buildBlock = block;
    }
    
    public BlockPos getCorner1() {
        return corner1;
    }
    
    public BlockPos getCorner2() {
        return corner2;
    }
    
    public int getBlocksPlaced() {
        return blocksPlaced;
    }
    
    public int getProgress() {
        if (positionsToFill.isEmpty()) return 0;
        return (int) ((currentIndex / (double) positionsToFill.size()) * 100);
    }
}
