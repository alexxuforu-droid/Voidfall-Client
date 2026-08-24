package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Cactus Farming - Harvest cactus blocks. Auto-designed farms use block above to break.
 */
public class CactusModule extends Module {

    private PlayerController controller;
    private List<BlockPos> targets = new ArrayList<>();
    private int currentIndex = 0;
    private int harvestCount = 0;

    public CactusModule() {
        super("Cactus Farming", "Auto-harvest cactus blocks", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 4, 16, 8));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Cactus Farming enabled");
        targets.clear();
        scanForCactus();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Cactus Farming disabled. Harvested: " + harvestCount);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (targets.isEmpty() || currentIndex >= targets.size()) {
            scanForCactus();
            if (targets.isEmpty()) return;
        }

        BlockPos target = targets.get(currentIndex);
        World world = player.getWorld();
        if (!world.getBlockState(target).isOf(Blocks.CACTUS)) { currentIndex++; return; }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) { currentIndex++; return; }

        controller.lookAtBlock(target);
        controller.breakBlock(target);
        harvestCount++;
        controller.setActionDelay(4);
        currentIndex++;
    }

    private void scanForCactus() {
        targets.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        World world = player.getWorld();
        BlockPos p = player.getBlockPos();

        for (int x = -sr; x <= sr; x++) {
            for (int y = -2; y <= 4; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    if (world.getBlockState(pos).isOf(Blocks.CACTUS)) {
                        // Only harvest if there's a block above (auto-farm design)
                        if (world.getBlockState(pos.up()).isSolidBlock(world, pos.up())) {
                            targets.add(pos);
                        }
                    }
                }
            }
        }
        currentIndex = 0;
    }
}
