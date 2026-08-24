package com.voidclient.build;

import com.voidclient.VoidClientMod;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Farm Planner - Given a crop type and area, plan optimal farm layout.
 * Calculates water placement, crop rows, and walking paths.
 */
public class FarmPlanner {

    private static FarmPlanner instance;

    public enum CropType { WHEAT, CARROT, POTATO, BEETROOT, NETHER_WART, SUGAR_CANE, CACTUS }

    private static class FarmLayout {
        List<BlockPos> cropPositions = new ArrayList<>();
        List<BlockPos> waterPositions = new ArrayList<>();
        List<BlockPos> pathPositions = new ArrayList<>();
        List<BlockPos> wallPositions = new ArrayList<>();

        int width, depth;
        int totalSlots;
        int waterCount;
    }

    private FarmPlanner() {}

    public static FarmPlanner getInstance() {
        if (instance == null) instance = new FarmPlanner();
        return instance;
    }

    /**
     * Generate a farm layout for the given area.
     * Water hydrates a 9x9 area (4 blocks in each direction).
     */
    public FarmLayout planFarm(BlockPos min, BlockPos max, CropType cropType) {
        FarmLayout layout = new FarmLayout();
        layout.width = max.getX() - min.getX() + 1;
        layout.depth = max.getZ() - min.getZ() + 1;

        int farmWidth = layout.width;
        int farmDepth = layout.depth;

        // Place water sources every 9 blocks (optimal hydration coverage)
        // Water at center of each 9x9 section
        for (int x = 4; x < farmWidth; x += 9) {
            for (int z = 4; z < farmDepth; z += 9) {
                layout.waterPositions.add(min.add(x, 0, z));
                layout.waterCount++;
            }
        }

        // Fill crop positions (skip water spots and paths)
        for (int x = 0; x < farmWidth; x++) {
            for (int z = 0; z < farmDepth; z++) {
                BlockPos pos = min.add(x, 0, z);

                // Check if this is a water position
                boolean isWater = false;
                for (BlockPos wp : layout.waterPositions) {
                    if (wp.getX() == pos.getX() && wp.getZ() == pos.getZ()) {
                        isWater = true;
                        break;
                    }
                }

                // Check if this is a path (every 4 blocks for walking)
                boolean isPath = (x % 4 == 0 || z % 4 == 0);

                if (isWater) {
                    // Water position - will be a water source
                    layout.waterPositions.set(layout.waterPositions.indexOf(pos), pos);
                } else if (isPath) {
                    layout.pathPositions.add(pos);
                } else {
                    layout.cropPositions.add(pos);
                }
            }
        }

        // Generate wall positions around perimeter
        for (int x = 0; x < farmWidth; x++) {
            layout.wallPositions.add(min.add(x, 1, 0));           // North wall
            layout.wallPositions.add(min.add(x, 1, farmDepth - 1)); // South wall
        }
        for (int z = 1; z < farmDepth - 1; z++) {
            layout.wallPositions.add(min.add(0, 1, z));            // West wall
            layout.wallPositions.add(min.add(farmWidth - 1, 1, z)); // East wall
        }

        layout.totalSlots = layout.cropPositions.size();
        VoidClientMod.LOGGER.info("Farm planned: " + layout.totalSlots + " crop slots, " +
            layout.waterCount + " water sources, " + layout.pathPositions.size() + " path blocks");

        return layout;
    }

    /** Check if a position is already hydrated by nearby water */
    public boolean isHydrated(World world, BlockPos pos) {
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                BlockPos check = pos.add(x, 0, z);
                if (!world.getFluidState(check).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }
}
