package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * Water System - Create infinite water sources and hydrate farmland.
 */
public class WaterSystemModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int waterPlaced = 0;

    public WaterSystemModule() {
        super("Water System", "Place water for infinite sources and hydration", ModuleCategory.FARMING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan for dry farmland", 4, 16, 8));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.WATER_BUCKET, "Requires a Water Bucket"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Water System enabled");
        waterPlaced = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Water System disabled. Water placed: " + waterPlaced);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        // Find dry farmland nearby
        World world = player.getWorld();
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();

        for (int x = -sr; x <= sr; x++) {
            for (int z = -sr; z <= sr; z++) {
                BlockPos pos = p.add(x, 0, z);
                if (world.getBlockState(pos).isOf(net.minecraft.block.Blocks.FARMLAND)) {
                    // Check if hydrated
                    if (world.getFluidState(pos).isEmpty()) {
                        // Place water nearby
                        placeWaterNear(pos);
                        return;
                    }
                }
            }
        }
    }

    private void placeWaterNear(BlockPos farmland) {
        if (player == null) return;
        World world = player.getWorld();

        // Try to place water in adjacent air block
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos adjacent = farmland.offset(dir);
            if (world.getBlockState(adjacent).isAir()) {
                // Select water bucket
                inventory.swapToItem(Items.WATER_BUCKET);

                // Place water
                controller.lookAtBlock(adjacent);
                var client = net.minecraft.client.MinecraftClient.getInstance();
                if (client.interactionManager != null) {
                    client.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                        new net.minecraft.util.hit.BlockHitResult(
                            net.minecraft.util.math.Vec3d.ofCenter(adjacent),
                            Direction.UP, adjacent, false
                        ));
                }
                waterPlaced++;
                controller.setActionDelay(10);
                return;
            }
        }
    }
}
