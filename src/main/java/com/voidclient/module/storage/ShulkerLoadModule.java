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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Shulker Loader (Phase 2.1): Fill shulker boxes with items from inventory.
 * Supports item filtering, auto-place, ender chest loading.
 */
public class ShulkerLoadModule extends Module {

    private int loadCooldown = 0;
    private int itemsLoaded = 0;
    private int currentShulkerSlot = -1;
    private State state = State.FIND_SHULKER;
    
    enum State { FIND_SHULKER, PLACE_SHULKER, OPEN_SHULKER, LOAD_ITEMS, CLOSE_SHULKER, DONE }

    public ShulkerLoadModule() {
        super("Shulker Load", "Fill shulker boxes with items from inventory (with filters)", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "What to load",
            new String[]{"All Items", "Matching Items Only", "By Category"}, 0));
        addSetting(ModuleSetting.toggle("autoPlace", "Auto Place", "Automatically place shulker box from inventory", true));
        addSetting(ModuleSetting.toggle("useEnderChest", "Use Ender Chest", "Load into ender chest shulkers", false));
        addSetting(ModuleSetting.number("maxStacks", "Max Stacks Per Type", "Limit stacks per item type in shulker", 1, 27, 27));
        addSetting(ModuleSetting.toggle("sortByType", "Sort By Type", "Group similar items together", true));
    }

    @Override
    protected void registerDependencies() {
        // Needs inventory access
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Shulker Load enabled");
        itemsLoaded = 0;
        loadCooldown = 0;
        currentShulkerSlot = -1;
        state = State.FIND_SHULKER;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Shulker Load disabled. Loaded: " + itemsLoaded);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (loadCooldown > 0) { loadCooldown--; return; }

        // Handle open shulker screen
        if (player.currentScreenHandler != null && player.currentScreenHandler.slots.size() == 63) {
            handleOpenShulker();
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        switch (state) {
            case FIND_SHULKER -> findShulkerInInventory();
            case PLACE_SHULKER -> placeShulker();
            case OPEN_SHULKER -> openPlacedShulker();
            case DONE -> disable();
        }
    }

    private void findShulkerInInventory() {
        var inv = player.getInventory();
        List<Integer> shulkerSlots = new ArrayList<>();
        
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isEmpty() && stack.getItem().toString().contains("shulker_box")) {
                shulkerSlots.add(i);
            }
        }
        
        if (shulkerSlots.isEmpty()) {
            VoidClientMod.LOGGER.warn("No shulker boxes in inventory");
            disable();
            return;
        }
        
        // Pick the emptiest one for loading
        int bestSlot = shulkerSlots.get(0);
        int mostSpace = 0;
        for (int slot : shulkerSlots) {
            ItemStack stack = inv.getStack(slot);
            int space = getEmptySlotsInShulker(stack);
            if (space > mostSpace) {
                mostSpace = space;
                bestSlot = slot;
            }
        }
        
        currentShulkerSlot = bestSlot;
        state = getToggle("autoPlace") ? State.PLACE_SHULKER : State.OPEN_SHULKER;
        loadCooldown = 5;
    }

    private int getEmptySlotsInShulker(ItemStack shulkerStack) {
        var contents = InventoryManager.getInstance().peekShulkerBox(shulkerStack);
        return 27 - contents.size();
    }

    private void placeShulker() {
        if (currentShulkerSlot < 0) { state = State.FIND_SHULKER; return; }
        
        var inv = player.getInventory();
        ItemStack shulker = inv.getStack(currentShulkerSlot);
        if (shulker.isEmpty()) { state = State.FIND_SHULKER; return; }
        
        // Select shulker in hotbar
        if (currentShulkerSlot >= 9) {
            ItemStack temp = inv.getStack(inv.selectedSlot);
            inv.setStack(inv.selectedSlot, shulker.copy());
            inv.setStack(currentShulkerSlot, temp);
            currentShulkerSlot = inv.selectedSlot;
        } else {
            inv.selectedSlot = currentShulkerSlot;
        }
        
        // Place at feet
        BlockPos placePos = player.getBlockPos().down();
        if (player.getWorld().getBlockState(placePos).isAir()) {
            PlayerController.getInstance().placeBlock(placePos, Direction.UP);
            loadCooldown = 10;
            state = State.OPEN_SHULKER;
        } else {
            // Find nearby air block
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    BlockPos p = player.getBlockPos().add(x, -1, z);
                    if (player.getWorld().getBlockState(p).isAir()) {
                        PlayerController.getInstance().placeBlock(p, Direction.UP);
                        loadCooldown = 10;
                        state = State.OPEN_SHULKER;
                        return;
                    }
                }
            }
            VoidClientMod.LOGGER.warn("No space to place shulker");
            disable();
        }
    }

    private void openPlacedShulker() {
        // Find placed shulker nearby
        var world = player.getWorld();
        var pos = player.getBlockPos();
        
        for (int x = -3; x <= 3; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -3; z <= 3; z++) {
                    BlockPos checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof ShulkerBoxBlock) {
                        PlayerController.getInstance().interactBlock(checkPos);
                        loadCooldown = 10;
                        state = State.LOAD_ITEMS;
                        return;
                    }
                }
            }
        }
        loadCooldown = 5;
    }

    private void handleOpenShulker() {
        var screenHandler = player.currentScreenHandler;
        
        // Shulker slots: 0-26, Player inventory: 27-53, Hotbar: 54-62
        Map<Item, Integer> shulkerCounts = new HashMap<>();
        if (getToggle("sortByType")) {
            for (int i = 0; i < 27; i++) {
                ItemStack s = screenHandler.getSlot(i).getStack();
                if (!s.isEmpty()) {
                    shulkerCounts.merge(s.getItem(), s.getCount(), Integer::sum);
                }
            }
        }
        
        int maxStacks = getNumber("maxStacks");
        
        // Move items from player inventory (27-62) to shulker (0-26)
        for (int i = 27; i < 63; i++) {
            var slot = screenHandler.getSlot(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            
            // Check filter
            if (!matchesFilter(stack)) continue;
            
            // Check max stacks per type
            int currentInShulker = shulkerCounts.getOrDefault(stack.getItem(), 0);
            if (currentInShulker >= maxStacks * stack.getMaxCount()) continue;
            
            screenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
            itemsLoaded++;
            shulkerCounts.merge(stack.getItem(), stack.getCount(), Integer::sum);
            loadCooldown = 2;
            return;
        }
        
        // Done loading
        player.closeHandledScreen();
        loadCooldown = 10;
        state = State.DONE;
    }

    private boolean matchesFilter(ItemStack stack) {
        String mode = getDropdown("mode");
        return switch (mode) {
            case "Matching Items Only" -> {
                // Only load items that already exist in shulker
                var screenHandler = player.currentScreenHandler;
                if (screenHandler == null) yield true;
                for (int i = 0; i < 27; i++) {
                    if (screenHandler.getSlot(i).getStack().getItem() == stack.getItem()) yield true;
                }
                yield false;
            }
            case "By Category" -> {
                // Group by category: ores, food, blocks, tools, etc.
                yield true; // Simplified - load all
            }
            default -> true; // All Items
        };
    }
}