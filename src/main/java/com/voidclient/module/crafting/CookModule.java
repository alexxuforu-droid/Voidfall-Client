package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto Cook - Find furnaces and smelt food items automatically.
 */
public class CookModule extends Module {

    private InventoryManager inventory;
    private int searchRadius = 4;
    private int smeltCooldown = 0;
    private int itemsSmelted = 0;
    private List<BlockPos> furnaces = new ArrayList<>();
    private int furnaceIndex = 0;

    public CookModule() {
        super("Auto Cook", "Auto-cook food in furnaces", ModuleCategory.CRAFTING);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find furnaces", 2, 12, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Cook enabled");
        itemsSmelted = 0;
        furnaces.clear();
        scanForFurnaces();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Cook disabled. Smelted: " + itemsSmelted);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (smeltCooldown > 0) { smeltCooldown--; return; }

        // Check if furnace screen is open
        if (player.currentScreenHandler instanceof GenericContainerScreenHandler container) {
            // If furnace screen (3x3 = 36 slots with 3 furnace slots)
            // Slot 0 = input, Slot 1 = fuel, Slot 2 = result
            int size = container.getInventory().size();
            if (size >= 39) { // Crafting table + inventory, or furnace + inventory
                // Try to find food in player inventory and place in input
                for (int i = size - 36; i < size; i++) {
                    var stack = container.getSlot(i).getStack();
                    if (!stack.isEmpty() && isFoodItem(stack.getItem())) {
                        // Click to move to furnace input
                        player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                        itemsSmelted++;
                        smeltCooldown = 5;
                        return;
                    }
                }
            }

            // Done with this furnace
            player.closeHandledScreen();
            smeltCooldown = 20;
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        // Find and open furnace
        if (furnaces.isEmpty() || furnaceIndex >= furnaces.size()) {
            scanForFurnaces();
            if (furnaces.isEmpty()) return;
        }

        BlockPos furnace = furnaces.get(furnaceIndex);
        if (!(player.getWorld().getBlockState(furnace).getBlock() instanceof net.minecraft.block.FurnaceBlock)) {
            furnaceIndex++;
            return;
        }

        // Open furnace
        com.voidclient.core.PlayerController.getInstance().interactBlock(furnace);
        furnaceIndex++;
        smeltCooldown = 15;
    }

    private void scanForFurnaces() {
        furnaces.clear();
        if (player == null) return;
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();
        var world = player.getWorld();

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    if (world.getBlockState(pos).getBlock() instanceof net.minecraft.block.FurnaceBlock) {
                        furnaces.add(pos);
                    }
                }
            }
        }
        furnaceIndex = 0;
    }

    private boolean isFoodItem(net.minecraft.item.Item item) {
        return item.getComponents().get(net.minecraft.component.DataComponentTypes.FOOD) != null;
    }
}
