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
 * Tower - Build a tower upward from the wand selection area.
 */
public class TowerModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private WandSelection selection;
    private List<BlockPos> blocksToPlace;
    private int currentIndex = 0;
    private int blocksPlaced = 0;
    private int placeCooldown = 0;

    public TowerModule() {
        super("Tower", "Build tower upward from selection", ModuleCategory.BUILDING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        selection = WandSelection.getInstance();
        blocksToPlace = new ArrayList<>();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("towerHeight", "Tower Height", "How tall to build", 5, 64, 20));
        addSetting(ModuleSetting.toggle("hollow", "Hollow Interior", "Leave inside hollow", true));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(net.minecraft.item.Items.COBBLESTONE, "Requires Cobblestone"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Tower Building enabled");
        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection!");
            disable();
            return;
        }
        generateTower();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Tower disabled. Placed: " + blocksPlaced);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null || blocksToPlace.isEmpty() || currentIndex >= blocksToPlace.size()) {
            if (currentIndex >= blocksToPlace.size() && !blocksToPlace.isEmpty()) {
                VoidClientMod.LOGGER.info("Tower complete! " + blocksPlaced + " blocks placed");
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

        inventory.swapToItem(net.minecraft.item.Items.COBBLESTONE);
        controller.lookAtBlock(target);
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactBlock(player, net.minecraft.util.Hand.MAIN_HAND,
                new net.minecraft.util.hit.BlockHitResult(
                    net.minecraft.util.math.Vec3d.ofCenter(target),
                    net.minecraft.util.math.Direction.UP, target, false));
        }
        blocksPlaced++;
        placeCooldown = 3;
        currentIndex++;
    }

    private void generateTower() {
        blocksToPlace.clear();
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;

        int height = getNumber("towerHeight");
        boolean hollow = getToggle("hollow");

        for (int y = min.getY(); y < min.getY() + height; y++) {
            for (int x = min.getX(); x <= max.getX(); x++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    boolean isPerimeter = (x == min.getX() || x == max.getX() || z == min.getZ() || z == max.getZ());
                    boolean isBottom = (y == min.getY());

                    if (isBottom || isPerimeter || !hollow) {
                        blocksToPlace.add(new BlockPos(x, y, z));
                    }
                }
            }
        }

        blocksToPlace.sort((a, b) -> {
            if (a.getY() != b.getY()) return a.getY() - b.getY();
            return 0;
        });

        currentIndex = 0;
        VoidClientMod.LOGGER.info("Tower blueprint: " + blocksToPlace.size() + " blocks");
    }
}
