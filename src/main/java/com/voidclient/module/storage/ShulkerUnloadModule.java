package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;

import java.util.*;

/**
 * Shulker Unloader (Phase 2.1): Extract items from shulker boxes to inventory.
 * Supports filtering, auto-collect to ender chest, organized output.
 */
public class ShulkerUnloadModule extends Module {

    private int unloadCooldown = 0;
    private int itemsUnloaded = 0;
    private State state = State.FIND_SHULKER;
    
    enum State { FIND_SHULKER, OPEN_SHULKER, UNLOAD_ITEMS, CLOSE_SHULKER, DONE }

    public ShulkerUnloadModule() {
        super("Shulker Unload", "Extract items from shulker boxes to inventory (with filters)", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "What to unload",
            new String[]{"All Items", "Matching Items Only", "Valuable Only"}, 0));
        addSetting(ModuleSetting.toggle("autoCollect", "Auto Collect", "Move items to ender chest if inventory full", true));
        addSetting(ModuleSetting.toggle("keepOneStack", "Keep One Stack", "Leave one stack of each item in shulker", false));
        addSetting(ModuleSetting.number("minFreeSlots", "Min Free Slots", "Stop unloading if free slots below this", 0, 36, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Shulker Unload enabled");
        itemsUnloaded = 0;
        unloadCooldown = 0;
        state = State.FIND_SHULKER;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Shulker Unload disabled. Unloaded: " + itemsUnloaded);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (unloadCooldown > 0) { unloadCooldown--; return; }

        if (player.currentScreenHandler != null && player.currentScreenHandler.slots.size() == 63) {
            handleOpenShulker();
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        switch (state) {
            case FIND_SHULKER -> findShulker();
            case OPEN_SHULKER -> openShulker();
            case DONE -> disable();
        }
    }

    private void findShulker() {
        // First check inventory for shulker boxes
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isEmpty() && stack.getItem().toString().contains("shulker_box")) {
                // Select and open from inventory
                if (i >= 9) {
                    ItemStack temp = inv.getStack(inv.selectedSlot);
                    inv.setStack(inv.selectedSlot, stack.copy());
                    inv.setStack(i, temp);
                } else {
                    inv.selectedSlot = i;
                }
                state = State.OPEN_SHULKER;
                unloadCooldown = 5;
                return;
            }
        }
        
        // Then check placed shulkers nearby
        var world = player.getWorld();
        var pos = player.getBlockPos();
        
        for (int x = -4; x <= 4; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -4; z <= 4; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof ShulkerBoxBlock) {
                        state = State.OPEN_SHULKER;
                        unloadCooldown = 5;
                        return;
                    }
                }
            }
        }
        
        VoidClientMod.LOGGER.warn("No shulker boxes found");
        disable();
    }

    private void openShulker() {
        // Try opening from hand first
        if (player.getMainHandStack().getItem().toString().contains("shulker_box")) {
            PlayerController.getInstance().interactBlock(player.getBlockPos().up());
            unloadCooldown = 10;
            state = State.UNLOAD_ITEMS;
            return;
        }
        
        // Find placed shulker
        var world = player.getWorld();
        var pos = player.getBlockPos();
        
        for (int x = -4; x <= 4; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -4; z <= 4; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof ShulkerBoxBlock) {
                        PlayerController.getInstance().interactBlock(checkPos);
                        unloadCooldown = 10;
                        state = State.UNLOAD_ITEMS;
                        return;
                    }
                }
            }
        }
        
        unloadCooldown = 5;
    }

    private void handleOpenShulker() {
        var screenHandler = player.currentScreenHandler;
        
        // Shulker slots: 0-26, Player inventory: 27-53, Hotbar: 54-62
        int freeSlots = InventoryManager.getInstance().getFreeSlots();
        int minFree = getNumber("minFreeSlots");
        
        if (freeSlots <= minFree) {
            if (getToggle("autoCollect")) {
                // Try to deposit to ender chest
                if (tryDepositToEnderChest()) {
                    unloadCooldown = 20;
                    return;
                }
            }
            player.closeHandledScreen();
            state = State.DONE;
            return;
        }
        
        // Move items from shulker (0-26) to player inventory (27-62)
        for (int i = 0; i < 27; i++) {
            var slot = screenHandler.getSlot(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            
            if (!matchesFilter(stack)) continue;
            
            if (getToggle("keepOneStack")) {
                // Check if this is the last stack of this type
                boolean hasOther = false;
                for (int j = 0; j < 27; j++) {
                    if (j != i && screenHandler.getSlot(j).getStack().getItem() == stack.getItem()) {
                        hasOther = true; break;
                    }
                }
                if (!hasOther) continue; // Keep this one
            }
            
            screenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
            itemsUnloaded++;
            unloadCooldown = 2;
            return;
        }
        
        // Done unloading
        player.closeHandledScreen();
        unloadCooldown = 10;
        state = State.DONE;
    }

    private boolean tryDepositToEnderChest() {
        var world = player.getWorld();
        var pos = player.getBlockPos();
        
        // Find ender chest nearby
        for (int x = -4; x <= 4; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -4; z <= 4; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).isOf(Blocks.ENDER_CHEST)) {
                        player.closeHandledScreen();
                        PlayerController.getInstance().interactBlock(checkPos);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean matchesFilter(ItemStack stack) {
        String mode = getDropdown("mode");
        return switch (mode) {
            case "Matching Items Only" -> {
                // Only unload items that player already has in inventory
                var inv = player.getInventory();
                for (int i = 0; i < inv.size(); i++) {
                    if (inv.getStack(i).getItem() == stack.getItem()) yield true;
                }
                yield false;
            }
            case "Valuable Only" -> {
                String name = stack.getItem().toString().toLowerCase();
                yield name.contains("diamond") || name.contains("emerald") || name.contains("netherite") ||
                      name.contains("gold") || name.contains("iron") || name.contains("ancient_debris") ||
                      name.contains("shulker") || name.contains("elytra") || name.contains("totem");
            }
            default -> true;
        };
    }
}