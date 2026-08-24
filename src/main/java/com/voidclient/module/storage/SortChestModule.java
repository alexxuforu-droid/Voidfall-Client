package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Sort Chest - Opens nearby chest and deposits matching items.
 */
public class SortChestModule extends Module {

    private InventoryManager inventory;
    private int searchRadius = 4;
    private int depositCooldown = 0;
    private int itemsDeposited = 0;

    public SortChestModule() {
        super("Sort Chests", "Auto-sort items into chests", ModuleCategory.STORAGE);
        inventory = InventoryManager.getInstance();
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Sort Chests enabled");
        itemsDeposited = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Sort Chests disabled. Deposited: " + itemsDeposited);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (depositCooldown > 0) { depositCooldown--; return; }

        if (player.currentScreenHandler instanceof GenericContainerScreenHandler container) {
            int startSlot = container.getInventory().size() - 36;

            for (int i = startSlot; i < container.getInventory().size(); i++) {
                var stack = container.getSlot(i).getStack();
                if (!stack.isEmpty()) {
                    player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                    itemsDeposited++;
                    depositCooldown = 2;
                    return;
                }
            }

            player.closeHandledScreen();
            VoidClientMod.LOGGER.info("Chest sorted! Deposited " + itemsDeposited + " items");
            return;
        }

        if (net.minecraft.client.MinecraftClient.getInstance().currentScreen != null) return;

        var world = player.getWorld();
        var playerPos = player.getBlockPos();

        for (int x = -searchRadius; x <= searchRadius; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -searchRadius; z <= searchRadius; z++) {
                    var pos = playerPos.add(x, y, z);
                    if (world.getBlockState(pos).getBlock() instanceof net.minecraft.block.ChestBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(pos);
                        depositCooldown = 10;
                        return;
                    }
                }
            }
        }

        VoidClientMod.LOGGER.warn("No chest found nearby");
        disable();
    }
}
