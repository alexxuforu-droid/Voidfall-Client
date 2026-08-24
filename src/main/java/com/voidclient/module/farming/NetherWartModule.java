package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Nether Wart Farming - Harvest and replant nether wart on soul sand.
 */
public class NetherWartModule extends Module {

    private PlayerController controller;
    private List<BlockPos> targets = new ArrayList<>();
    private int currentIndex = 0;
    private int harvestCount = 0;

    public NetherWartModule() {
        super("Nether Wart", "Auto-harvest and replant nether wart", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 4, 16, 8));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Nether Wart Farm enabled");
        targets.clear();
        scanForWart();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Nether Wart disabled. Harvested: " + harvestCount);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (targets.isEmpty() || currentIndex >= targets.size()) {
            scanForWart();
            if (targets.isEmpty()) return;
        }

        BlockPos target = targets.get(currentIndex);
        World world = player.getWorld();
        BlockState state = world.getBlockState(target);

        // Check if it's nether wart at stage 3 (mature)
        if (!state.isOf(Blocks.NETHER_WART)) {
            currentIndex++;
            return;
        }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) {
            currentIndex++;
            return;
        }

        // Harvest mature wart
        controller.lookAtBlock(target);
        controller.breakBlock(target);
        harvestCount++;
        controller.setActionDelay(4);
        currentIndex++;
    }

    private void scanForWart() {
        targets.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        World world = player.getWorld();
        BlockPos p = player.getBlockPos();

        for (int x = -sr; x <= sr; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    if (state.isOf(Blocks.NETHER_WART)) {
                        targets.add(pos);
                    }
                }
            }
        }
        currentIndex = 0;
    }
}
