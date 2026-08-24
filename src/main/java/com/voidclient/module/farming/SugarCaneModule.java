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
 * Sugar Cane Farming - Breaks sugar cane when it reaches a configurable height (default 3).
 * Leaves bottom 2 blocks so it regrows automatically.
 */
public class SugarCaneModule extends Module {

    private PlayerController controller;
    private List<BlockPos> targets;
    private int currentTargetIndex = 0;
    private int breakCount = 0;

    public SugarCaneModule() {
        super("Sugar Cane", "Auto-break sugar cane when tall enough", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
        targets = new ArrayList<>();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("maxHeight", "Target Height", "Break when cane reaches this height", 1, 4, 3));
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan for sugar cane", 4, 32, 12));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Sugar Cane farming enabled");
        targets.clear();
        currentTargetIndex = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Sugar Cane farming disabled. Broke: " + breakCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        // Rescan periodically
        if (targets.isEmpty() || currentTargetIndex >= targets.size()) {
            scanForSugarCane();
            if (targets.isEmpty()) return;
        }

        if (currentTargetIndex >= targets.size()) return;

        BlockPos target = targets.get(currentTargetIndex);

        // Check if still exists and tall enough
        World world = player.getWorld();
        if (!world.getBlockState(target).isOf(Blocks.SUGAR_CANE)) {
            currentTargetIndex++;
            return;
        }

        // Check height
        int height = getCaneHeight(world, target);
        if (height < getNumber("maxHeight")) {
            currentTargetIndex++;
            return;
        }

        // Break at the top (leave bottom 2)
        BlockPos breakPos = target.up(getNumber("maxHeight") - 1);
        double dist = player.squaredDistanceTo(breakPos.getX() + 0.5, breakPos.getY(), breakPos.getZ() + 0.5);

        if (dist > 9) {
            // Too far, skip or move
            currentTargetIndex++;
            return;
        }

        controller.lookAtBlock(breakPos);
        boolean broke = controller.breakBlock(breakPos);
        if (broke) {
            breakCount++;
            controller.setActionDelay(5);
        }

        currentTargetIndex++;
    }

    private void scanForSugarCane() {
        World world = player.getWorld();
        if (world == null) return;

        targets.clear();
        BlockPos playerPos = player.getBlockPos();

        int sr = getNumber("searchRadius");
        for (int x = -sr; x <= sr; x++) {
            for (int z = -sr; z <= sr; z++) {
                BlockPos pos = playerPos.add(x, 0, z);
                if (world.getBlockState(pos).isOf(Blocks.SUGAR_CANE)) {
                    int height = getCaneHeight(world, pos);
                    if (height >= getNumber("maxHeight")) {
                        targets.add(pos);
                    }
                }
            }
        }
    }

    private int getCaneHeight(World world, BlockPos base) {
        int height = 0;
        for (int y = 0; y < 4; y++) {
            if (world.getBlockState(base.up(y)).isOf(Blocks.SUGAR_CANE)) {
                height++;
            } else break;
        }
        return height;
    }

    public int getBreakCount() { return breakCount; }
}
