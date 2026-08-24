package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.build.WandSelection;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * House - Build a house template within the wand selection area.
 */
public class HouseModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private WandSelection selection;
    private List<BlockPos> blocksToPlace;
    private int currentIndex = 0;
    private int blocksPlaced = 0;
    private int placeCooldown = 0;

    public HouseModule() {
        super("House", "Build house template in selection", ModuleCategory.BUILDING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        selection = WandSelection.getInstance();
        blocksToPlace = new ArrayList<>();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("addRoof", "Add Roof", "Generate a flat roof", true));
        addSetting(ModuleSetting.toggle("addDoor", "Add Door", "Leave space for a door", true));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(net.minecraft.item.Items.COBBLESTONE, "Requires Cobblestone"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("House Building enabled");
        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection!");
            disable();
            return;
        }
        generateHouse();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("House disabled. Placed: " + blocksPlaced);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null || blocksToPlace.isEmpty() || currentIndex >= blocksToPlace.size()) {
            if (currentIndex >= blocksToPlace.size() && !blocksToPlace.isEmpty()) {
                VoidClientMod.LOGGER.info("House complete! " + blocksPlaced + " blocks placed");
                disable();
            }
            return;
        }

        if (placeCooldown > 0) { placeCooldown--; return; }

        BlockPos target = blocksToPlace.get(currentIndex);
        World world = player.getWorld();

        if (!world.getBlockState(target).isAir()) { currentIndex++; return; }

        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 25) { currentIndex++; return; }

        if (!inventory.hasItem(net.minecraft.item.Items.COBBLESTONE)) {
            VoidClientMod.LOGGER.warn("Out of cobblestone!");
            disable();
            return;
        }

        inventory.swapToItem(net.minecraft.item.Items.COBBLESTONE);
        controller.lookAtBlock(target);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            var hitResult = new net.minecraft.util.hit.BlockHitResult(
                net.minecraft.util.math.Vec3d.ofCenter(target),
                net.minecraft.util.math.Direction.UP, target, false
            );
            client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND, hitResult);
        }
        blocksPlaced++;
        placeCooldown = 3;
        currentIndex++;
    }

    private void generateHouse() {
        blocksToPlace.clear();
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;

        // Build walls on perimeter
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int x = min.getX(); x <= max.getX(); x++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    boolean isPerimeter = (x == min.getX() || x == max.getX() || z == min.getZ() || z == max.getZ());
                    boolean isTop = (y == max.getY());
                    boolean isBottom = (y == min.getY());
                    boolean isDoor = getToggle("addDoor") && x == (min.getX() + max.getX()) / 2 && y == min.getY() + 1 && z == min.getZ();

                    if (isPerimeter || (isTop && getToggle("addRoof"))) {
                        if (!isDoor) {
                            blocksToPlace.add(new BlockPos(x, y, z));
                        }
                    }
                }
            }
        }

        // Sort by Y (build bottom up)
        blocksToPlace.sort((a, b) -> {
            if (a.getY() != b.getY()) return a.getY() - b.getY();
            return a.getX() + a.getZ() - b.getX() - b.getZ();
        });

        currentIndex = 0;
        VoidClientMod.LOGGER.info("House blueprint: " + blocksToPlace.size() + " blocks");
    }
}
