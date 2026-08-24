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
 * Melon/Pumpkin Farming - Harvest melons and pumpkins when mature.
 */
public class MelonPumpkinModule extends Module {

    private PlayerController controller;
    private List<BlockPos> targets = new ArrayList<>();
    private int currentIndex = 0;
    private int harvestCount = 0;

    public MelonPumpkinModule() {
        super("Melon/Pumpkin", "Auto-harvest melons and pumpkins", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 4, 16, 8));
        addSetting(ModuleSetting.toggle("harvestMelons", "Harvest Melons", "Break melon blocks", true));
        addSetting(ModuleSetting.toggle("harvestPumpkins", "Harvest Pumpkins", "Break pumpkin blocks", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Melon/Pumpkin Farm enabled");
        targets.clear();
        scanForCrops();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Melon/Pumpkin disabled. Harvested: " + harvestCount);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (targets.isEmpty() || currentIndex >= targets.size()) {
            scanForCrops();
            if (targets.isEmpty()) return;
        }

        BlockPos target = targets.get(currentIndex);
        World world = player.getWorld();
        boolean isMelon = world.getBlockState(target).isOf(Blocks.MELON);
        boolean isPumpkin = world.getBlockState(target).isOf(Blocks.PUMPKIN);

        if (!isMelon && !isPumpkin) { currentIndex++; return; }
        if (isMelon && !getToggle("harvestMelons")) { currentIndex++; return; }
        if (isPumpkin && !getToggle("harvestPumpkins")) { currentIndex++; return; }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) { currentIndex++; return; }

        controller.lookAtBlock(target);
        controller.breakBlock(target);
        harvestCount++;
        controller.setActionDelay(4);
        currentIndex++;
    }

    private void scanForCrops() {
        targets.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        World world = player.getWorld();
        BlockPos p = player.getBlockPos();

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 2; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    if (world.getBlockState(pos).isOf(Blocks.MELON) || world.getBlockState(pos).isOf(Blocks.PUMPKIN)) {
                        targets.add(pos);
                    }
                }
            }
        }
        currentIndex = 0;
    }
}
