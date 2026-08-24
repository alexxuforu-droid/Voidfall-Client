package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class AreaMineModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    
    private BlockPos corner1;
    private BlockPos corner2;
    private List<BlockPos> mineableBlocks;
    private int currentIndex;
    private int mineCount;
    private int oresFound;
    
    // Break timing
    private boolean breaking;
    private int breakTicks;
    private int breakTime = 20; // 1 second default
    
    public AreaMineModule() {
        super("Area Mining", "Mine all blocks in selected area", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();
        mineableBlocks = new ArrayList<>();
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Area Mining enabled");
        if (player != null && corner1 != null && corner2 != null) scanArea();
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Area Mining disabled. Mined: " + mineCount + ", Ores: " + oresFound);
        controller.stop();
    }
    
    @Override
    public void onTick() {
        if (player == null || corner1 == null || corner2 == null) return;
        
        if (currentIndex >= mineableBlocks.size()) scanArea();
        if (mineableBlocks.isEmpty()) return;
        
        BlockPos blockPos = mineableBlocks.get(currentIndex);
        
        // Move closer if needed
        if (player.squaredDistanceTo(Vec3d.ofCenter(blockPos)) > 5) {
            pathFinder.findPath(player.getBlockPos(), blockPos);
            return;
        }
        
        // Handle break timing
        if (breaking) {
            breakTicks++;
            controller.breakBlock(blockPos);
            
            if (breakTicks >= breakTime) {
                // Block should be broken now
                World world = player.getWorld();
                if (world != null) {
                    BlockState state = world.getBlockState(blockPos);
                    if (isOre(state)) oresFound++;
                }
                
                mineCount++;
                currentIndex++;
                breaking = false;
                breakTicks = 0;
            }
            return;
        }
        
        // Start breaking new block
        controller.lookAtBlock(blockPos);
        breaking = true;
        breakTicks = 0;
        
        // Set break time based on block hardness
        World world = player.getWorld();
        if (world != null) {
            BlockState state = world.getBlockState(blockPos);
            // Rough estimate: harder blocks take longer
            if (state.isOf(Blocks.OBSIDIAN)) breakTime = 100;
            else if (state.isOf(Blocks.DEEPSLATE) || state.isOf(Blocks.BLACKSTONE)) breakTime = 40;
            else if (state.isOf(Blocks.STONE) || state.isOf(Blocks.DEEPSLATE)) breakTime = 25;
            else breakTime = 15;
        }
    }
    
    private void scanArea() {
        World world = player.getWorld();
        if (world == null) return;
        
        mineableBlocks.clear();
        
        int minX = Math.min(corner1.getX(), corner2.getX());
        int maxX = Math.max(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int maxY = Math.max(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxZ = Math.max(corner1.getZ(), corner2.getZ());
        
        for (int y = minY; y <= maxY; y++) {
            for (int z = maxZ; z >= minZ; z--) {
                for (int x = minX; x <= maxX; x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (!state.isAir() && state.isFullCube(world, pos) && 
                        !state.isOf(Blocks.BEDROCK) && !state.isOf(Blocks.BARRIER)) {
                        mineableBlocks.add(pos);
                    }
                }
            }
        }
        
        currentIndex = 0;
        VoidClientMod.LOGGER.info("Found " + mineableBlocks.size() + " blocks to mine");
    }
    
    private boolean isOre(BlockState state) {
        String name = state.getBlock().toString().toLowerCase();
        return name.contains("ore");
    }
    
    public void setCorners(BlockPos c1, BlockPos c2) {
        this.corner1 = c1;
        this.corner2 = c2;
        if (isEnabled()) scanArea();
    }
    
    public int getMineCount() { return mineCount; }
    public int getOresFound() { return oresFound; }
    public int getProgress() {
        return mineableBlocks.isEmpty() ? 0 : (int) ((currentIndex / (double) mineableBlocks.size()) * 100);
    }
    public int getTotalBlocks() { return mineableBlocks.size(); }
}
