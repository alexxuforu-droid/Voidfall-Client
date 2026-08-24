package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Mushroom Farming - Finds and harvests mushrooms (red and brown).
 * Useful for farming mushrooms in dark areas or mushroom fields.
 */
public class MushroomModule extends Module {

    private PlayerController controller;
    private WorldScanner scanner;
    private List<BlockPos> mushrooms;
    private int currentIndex = 0;
    private int harvestCount = 0;
    private int searchRadius = 12;

    public MushroomModule() {
        super("Mushroom Farming", "Auto-harvest mushrooms in dark areas", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
        scanner = WorldScanner.getInstance();
        mushrooms = new ArrayList<>();
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Mushroom Farming enabled");
        mushrooms.clear();
        scanForMushrooms();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Mushroom Farming disabled. Harvested: " + harvestCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (mushrooms.isEmpty() || currentIndex >= mushrooms.size()) {
            scanForMushrooms();
            if (mushrooms.isEmpty()) return;
        }

        if (currentIndex >= mushrooms.size()) return;

        BlockPos target = mushrooms.get(currentIndex);

        // Check if still exists
        World world = player.getWorld();
        BlockState state = world.getBlockState(target);
        if (!state.isOf(Blocks.RED_MUSHROOM) && !state.isOf(Blocks.BROWN_MUSHROOM)) {
            currentIndex++;
            return;
        }

        // Move to and break
        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) {
            currentIndex++;
            return;
        }

        controller.lookAtBlock(target);
        boolean broke = controller.breakBlock(target);
        if (broke) {
            harvestCount++;
            controller.setActionDelay(4);
        }

        currentIndex++;
    }

    private void scanForMushrooms() {
        World world = player.getWorld();
        if (world == null) return;

        mushrooms.clear();
        BlockPos playerPos = player.getBlockPos();

        for (int x = -searchRadius; x <= searchRadius; x++) {
            for (int y = -2; y <= 4; y++) {
                for (int z = -searchRadius; z <= searchRadius; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (state.isOf(Blocks.RED_MUSHROOM) || state.isOf(Blocks.BROWN_MUSHROOM)) {
                        mushrooms.add(pos);
                    }
                }
            }
        }

        currentIndex = 0;
    }

    public int getHarvestCount() { return harvestCount; }
}
