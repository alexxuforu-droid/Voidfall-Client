package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Auto Place - Auto-place blocks under feet to prevent falls.
 */
public class AutoPlaceModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int placeCooldown = 0;
    private int blocksPlaced = 0;

    public AutoPlaceModule() {
        super("Auto Place", "Auto-place blocks under feet to prevent falls", ModuleCategory.UTILITY);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("scaffold", "Scaffold Walk", "Place blocks ahead while walking", true));
        addSetting(ModuleSetting.toggle("antiFall", "Anti-Fall", "Place block below when falling", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Place enabled");
        blocksPlaced = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Place disabled. Placed: " + blocksPlaced);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (placeCooldown > 0) { placeCooldown--; return; }

        // Anti-fall - place block below when falling
        if (getToggle("antiFall") && player.getVelocity().y < -0.3 && player.fallDistance > 2) {
            BlockPos below = player.getBlockPos().down();
            if (player.getWorld().getBlockState(below).isAir()) {
                placeBlockAt(below);
            }
        }

        // Scaffold walk - place block ahead when walking
        if (getToggle("scaffold") && player.input.movementForward > 0) {
            var facing = player.getHorizontalFacing();
            BlockPos ahead = player.getBlockPos().offset(facing).down();
            if (player.getWorld().getBlockState(ahead).isAir()) {
                placeBlockAt(ahead);
            }
        }
    }

    private void placeBlockAt(BlockPos pos) {
        // Find a building block
        net.minecraft.item.Item[] blocks = {
            net.minecraft.item.Items.COBBLESTONE, net.minecraft.item.Items.STONE,
            net.minecraft.item.Items.OAK_PLANKS, net.minecraft.item.Items.DIRT
        };

        for (net.minecraft.item.Item block : blocks) {
            if (inventory.hasItem(block)) {
                inventory.swapToItem(block);
                controller.placeBlock(pos, Direction.UP);
                blocksPlaced++;
                placeCooldown = 3;
                return;
            }
        }
    }
}
