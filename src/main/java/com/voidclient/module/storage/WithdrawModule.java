package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Withdraw - Extract specific items from chests.
 */
public class WithdrawModule extends Module {

    private PlayerController controller;
    private int withdrawCooldown = 0;
    private int itemsWithdrawn = 0;
    private int searchRadius = 4;

    public WithdrawModule() {
        super("Withdraw", "Withdraw specific items from chests", ModuleCategory.STORAGE);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find chests", 2, 8, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Withdraw enabled");
        itemsWithdrawn = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Withdraw disabled. Items: " + itemsWithdrawn);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (withdrawCooldown > 0) { withdrawCooldown--; return; }

        // Check if chest is open
        if (player.currentScreenHandler instanceof GenericContainerScreenHandler container) {
            int chestSize = container.getInventory().size() - 36;

            // Shift-click items from chest to inventory
            for (int i = 0; i < chestSize; i++) {
                var stack = container.getSlot(i).getStack();
                if (!stack.isEmpty()) {
                    player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                    itemsWithdrawn++;
                    withdrawCooldown = 2;
                    return;
                }
            }

            player.closeHandledScreen();
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        // Find and open chest
        var world = player.getWorld();
        var pos = player.getBlockPos();
        int sr = getNumber("searchRadius");

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -sr; z <= sr; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.ChestBlock) {
                        controller.interactBlock(checkPos);
                        withdrawCooldown = 10;
                        return;
                    }
                }
            }
        }
    }
}
