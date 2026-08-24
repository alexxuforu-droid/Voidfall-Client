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
 * Bridge - Build a bridge between two wand points.
 */
public class BridgeModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private WandSelection selection;
    private List<BlockPos> blocksToPlace;
    private int currentIndex = 0;
    private int blocksPlaced = 0;
    private int placeCooldown = 0;

    public BridgeModule() {
        super("Bridge", "Build bridge between selection points", ModuleCategory.BUILDING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        selection = WandSelection.getInstance();
        blocksToPlace = new ArrayList<>();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("width", "Bridge Width", "Width of the bridge", 1, 5, 3));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(net.minecraft.item.Items.COBBLESTONE, "Requires Cobblestone"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Bridge Building enabled");
        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection!");
            disable();
            return;
        }
        generateBridge();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Bridge disabled. Placed: " + blocksPlaced);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null || blocksToPlace.isEmpty() || currentIndex >= blocksToPlace.size()) {
            if (currentIndex >= blocksToPlace.size() && !blocksToPlace.isEmpty()) {
                VoidClientMod.LOGGER.info("Bridge complete! " + blocksPlaced + " blocks placed");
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

    private void generateBridge() {
        blocksToPlace.clear();
        BlockPos p1 = selection.getPosition1();
        BlockPos p2 = selection.getPosition2();
        if (p1 == null || p2 == null) return;

        int width = getNumber("width");
        int y = Math.min(p1.getY(), p2.getY());

        // Line from p1 to p2 at y level
        int dx = p2.getX() - p1.getX();
        int dz = p2.getZ() - p1.getZ();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));

        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : (float) i / steps;
            int x = (int) (p1.getX() + dx * t);
            int z = (int) (p1.getZ() + dz * t);

            // Place width blocks perpendicular
            for (int w = -(width / 2); w <= width / 2; w++) {
                blocksToPlace.add(new BlockPos(x + w, y, z));
            }
        }

        currentIndex = 0;
        VoidClientMod.LOGGER.info("Bridge blueprint: " + blocksToPlace.size() + " blocks");
    }
}
