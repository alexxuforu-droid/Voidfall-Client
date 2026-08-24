package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Crop Rotation - Harvest only mature crops in a rotation pattern for optimal soil health.
 */
public class CropRotationModule extends Module {

    private PlayerController controller;
    private List<BlockPos> matureCrops = new ArrayList<>();
    private int currentIndex = 0;
    private int harvestCount = 0;

    public CropRotationModule() {
        super("Crop Rotation", "Harvest mature crops in rotation pattern", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 4, 16, 8));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Crop Rotation enabled");
        matureCrops.clear();
        scanForMatureCrops();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Crop Rotation disabled. Harvested: " + harvestCount);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (matureCrops.isEmpty() || currentIndex >= matureCrops.size()) {
            scanForMatureCrops();
            if (matureCrops.isEmpty()) return;
        }

        BlockPos target = matureCrops.get(currentIndex);
        World world = player.getWorld();
        var state = world.getBlockState(target);

        // Check if crop is mature (wheat age 7, carrot/potato age 7, beetroot age 3)
        boolean mature = false;
        if (state.isOf(Blocks.WHEAT)) {
            Integer age = state.get(Properties.AGE_7);
            mature = age != null && age >= 7;
        } else if (state.isOf(Blocks.CARROTS) || state.isOf(Blocks.POTATOES)) {
            Integer age = state.get(Properties.AGE_7);
            mature = age != null && age >= 7;
        } else if (state.isOf(Blocks.BEETROOTS)) {
            Integer age = state.get(Properties.AGE_3);
            mature = age != null && age >= 3;
        }

        if (!mature) { currentIndex++; return; }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) { currentIndex++; return; }

        controller.lookAtBlock(target);
        controller.breakBlock(target);
        harvestCount++;
        controller.setActionDelay(4);
        currentIndex++;
    }

    private void scanForMatureCrops() {
        matureCrops.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        World world = player.getWorld();
        BlockPos p = player.getBlockPos();

        for (int x = -sr; x <= sr; x++) {
            for (int z = -sr; z <= sr; z++) {
                BlockPos pos = p.add(x, 0, z);
                var state = world.getBlockState(pos);
                if (state.isOf(Blocks.WHEAT) || state.isOf(Blocks.CARROTS) ||
                    state.isOf(Blocks.POTATOES) || state.isOf(Blocks.BEETROOTS)) {
                    matureCrops.add(pos);
                }
            }
        }
        currentIndex = 0;
    }
}
