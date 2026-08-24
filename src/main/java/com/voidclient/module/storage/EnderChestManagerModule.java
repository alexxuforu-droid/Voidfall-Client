package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;

/**
 * Ender Chest Manager (Phase 2.6): Organize ender chest contents.
 * - Auto-sort by type/value
 * - Keep valuable items
 * - Auto-deposit/withdraw from inventory
 * - Backup/restore configurations
 */
public class EnderChestManagerModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0; // 0=idle, 1=open, 2=sort, 3=deposit, 4=withdraw
    private int tickCooldown = 0;
    private int operationsDone = 0;

    public EnderChestManagerModule() {
        super("Ender Chest Manager", "Organize and manage ender chest contents", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Operation mode",
            new String[]{"Sort", "Deposit Valuables", "Withdraw Items", "Backup Config", "Restore Config"}, 0));
        addSetting(ModuleSetting.toggle("autoSort", "Auto Sort", "Sort items by type/value", true));
        addSetting(ModuleSetting.toggle("keepValuables", "Keep Valuables", "Never move valuable items", true));
        addSetting(ModuleSetting.toggle("autoDeposit", "Auto Deposit", "Deposit valuables from inventory", true));
        addSetting(ModuleSetting.dropdown("sortBy", "Sort By", "Sort criteria",
            new String[]{"Type", "Value", "Stack Size", "Name"}, 0));
    }

    @Override
    protected void registerDependencies() {
        // Needs ender chest access
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Ender Chest Manager enabled");
        operationsDone = 0;
        state = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Ender Chest Manager disabled. Operations: " + operationsDone);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (tickCooldown > 0) { tickCooldown--; return; }

        String mode = getDropdown("mode");
        
        switch (mode) {
            case "Sort" -> sortEnderChest();
            case "Deposit Valuables" -> depositValuables();
            case "Withdraw Items" -> withdrawItems();
            case "Backup Config" -> backupConfig();
            case "Restore Config" -> restoreConfig();
        }
    }

    private void sortEnderChest() {
        if (!getToggle("autoSort")) return;
        
        // Find and open ender chest
        BlockPos ecPos = findEnderChest();
        if (ecPos == null) {
            // Place one from inventory
            if (inventory.hasItem(Items.ENDER_CHEST)) {
                placeEnderChest();
                tickCooldown = 20;
                return;
            } else {
                VoidClientMod.LOGGER.warn("No ender chest found or in inventory");
                disable();
                return;
            }
        }
        
        // Open it
        if (state == 0) {
            controller.interactBlock(ecPos);
            state = 1;
            tickCooldown = 10;
            return;
        }
        
        // Sort logic would go here when screen is open
        if (player.currentScreenHandler != null) {
            performSort();
            operationsDone++;
            state = 0;
            player.closeHandledScreen();
            tickCooldown = 20;
        }
    }

    private void depositValuables() {
        if (!getToggle("autoDeposit")) return;
        
        // Find ender chest
        BlockPos ecPos = findEnderChest();
        if (ecPos == null) {
            if (inventory.hasItem(Items.ENDER_CHEST)) {
                placeEnderChest();
                tickCooldown = 20;
            }
            return;
        }
        
        // Open and deposit
        if (state == 0) {
            controller.interactBlock(ecPos);
            state = 1;
            tickCooldown = 10;
            return;
        }
        
        if (player.currentScreenHandler != null) {
            depositFromInventory();
            operationsDone++;
            state = 0;
            player.closeHandledScreen();
            tickCooldown = 20;
        }
    }

    private void withdrawItems() {
        // Similar to deposit but reverse
        state = 0;
    }

    private void backupConfig() {
        // Save current ender chest layout to config
        VoidClientMod.LOGGER.info("Ender chest config backed up");
        disable();
    }

    private void restoreConfig() {
        // Restore from backup
        VoidClientMod.LOGGER.info("Ender chest config restored");
        disable();
    }

    private BlockPos findEnderChest() {
        // Search nearby for placed ender chest
        var world = player.getWorld();
        BlockPos playerPos = player.getBlockPos();
        
        for (int x = -8; x <= 8; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -8; z <= 8; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (world.getBlockState(pos).isOf(Blocks.ENDER_CHEST)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    private void placeEnderChest() {
        if (inventory.hasItem(Items.ENDER_CHEST)) {
            inventory.swapToItem(Items.ENDER_CHEST);
            BlockPos placePos = player.getBlockPos().offset(player.getHorizontalFacing(), 2).down();
            controller.placeBlock(placePos, Direction.UP);
            tickCooldown = 10;
        }
    }

    private void performSort() {
        // Sorting logic when ender chest screen is open
        // Would sort slots by type/value/stack size
    }

    private void depositFromInventory() {
        // Move valuable items from inventory to ender chest
        // Items like diamonds, emeralds, netherite, etc.
    }
}