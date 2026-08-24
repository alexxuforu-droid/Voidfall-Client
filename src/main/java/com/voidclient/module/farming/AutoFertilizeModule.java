package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto Fertilize - Use bone meal on immature crops to speed growth.
 */
public class AutoFertilizeModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private List<BlockPos> targets = new ArrayList<>();
    private int currentIndex = 0;
    private int fertilizedCount = 0;

    public AutoFertilizeModule() {
        super("Auto Fertilize", "Use bone meal on immature crops", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 2, 8, 4));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.BONE_MEAL, "Requires Bone Meal in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Fertilize enabled");
        targets.clear();
        scanForCrops();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Fertilize disabled. Fertilized: " + fertilizedCount);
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

        // Check if crop is not fully grown
        var state = world.getBlockState(target);
        if (state.isOf(Blocks.AIR) || !state.isOf(Blocks.WHEAT)) {
            // Could be other crops too
            currentIndex++;
            return;
        }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 9) { currentIndex++; return; }

        // Select bone meal
        inventory.swapToItem(Items.BONE_MEAL);

        // Right-click with bone meal
        controller.lookAtBlock(target);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                new net.minecraft.util.hit.BlockHitResult(
                    net.minecraft.util.math.Vec3d.ofCenter(target),
                    net.minecraft.util.math.Direction.UP,
                    target, false
                ));
        }
        player.swingHand(Hand.MAIN_HAND);
        fertilizedCount++;
        controller.setActionDelay(4);
        currentIndex++;
    }

    private void scanForCrops() {
        targets.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        World world = player.getWorld();
        BlockPos p = player.getBlockPos();

        // Scan for crop blocks
        for (int x = -sr; x <= sr; x++) {
            for (int z = -sr; z <= sr; z++) {
                for (int y = -1; y <= 1; y++) {
                    BlockPos pos = p.add(x, y, z);
                    var state = world.getBlockState(pos);
                    if (state.isOf(Blocks.WHEAT) || state.isOf(Blocks.CARROTS) ||
                        state.isOf(Blocks.POTATOES) || state.isOf(Blocks.BEETROOTS)) {
                        targets.add(pos);
                    }
                }
            }
        }
        currentIndex = 0;
    }
}
