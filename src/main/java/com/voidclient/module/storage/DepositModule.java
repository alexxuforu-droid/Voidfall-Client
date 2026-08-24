package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Deposit All - One-click deposit all items from inventory to nearby chest.
 */
public class DepositModule extends Module {

    private PlayerController controller;
    private int searchRadius = 4;
    private int depositCooldown = 0;
    private int itemsDeposited = 0;

    public DepositModule() {
        super("Deposit All", "One-click deposit to chests", ModuleCategory.STORAGE);
        controller = PlayerController.getInstance();
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Deposit All enabled");
        itemsDeposited = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Deposit All disabled. Deposited: " + itemsDeposited);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (depositCooldown > 0) { depositCooldown--; return; }

        if (player.currentScreenHandler instanceof GenericContainerScreenHandler container) {
            // Player inventory starts at totalSize - 36 (27 storage + 9 hotbar)
            int startSlot = container.getInventory().size() - 36;

            for (int i = startSlot; i < container.getInventory().size(); i++) {
                var stack = container.getSlot(i).getStack();
                if (!stack.isEmpty()) {
                    player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                    itemsDeposited++;
                    depositCooldown = 1;
                    return;
                }
            }

            player.closeHandledScreen();
            VoidClientMod.LOGGER.info("All items deposited: " + itemsDeposited);
            disable();
            return;
        }

        if (net.minecraft.client.MinecraftClient.getInstance().currentScreen != null) return;

        var world = player.getWorld();
        var pos = player.getBlockPos();

        for (int x = -searchRadius; x <= searchRadius; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -searchRadius; z <= searchRadius; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.ChestBlock) {
                        controller.interactBlock(checkPos);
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
