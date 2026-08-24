package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Brew - Find brewing stands and brew potions automatically.
 */
public class BrewModule extends Module {

    private int brewCooldown = 0;
    private int potionsBrewed = 0;

    public BrewModule() {
        super("Auto Brew", "Auto-brew potions in brewing stands", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find brewing stands", 2, 8, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Brew enabled");
        potionsBrewed = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Brew disabled. Brewed: " + potionsBrewed);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (brewCooldown > 0) { brewCooldown--; return; }

        // Check if brewing stand screen is open
        if (player.currentScreenHandler instanceof GenericContainerScreenHandler container) {
            int size = container.getInventory().size();
            // Brewing stand has slots for input, ingredient, fuel, and 3 bottles
            // Try to move water bottles from inventory to brewing stand
            for (int i = size - 36; i < size; i++) {
                var stack = container.getSlot(i).getStack();
                if (!stack.isEmpty() && stack.getItem().toString().contains("potion")) {
                    player.currentScreenHandler.onSlotClick(i, 0, SlotActionType.QUICK_MOVE, player);
                    potionsBrewed++;
                    brewCooldown = 5;
                    return;
                }
            }

            player.closeHandledScreen();
            brewCooldown = 20;
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        // Find and open brewing stand
        var world = player.getWorld();
        var pos = player.getBlockPos();
        int sr = getNumber("searchRadius");

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -sr; z <= sr; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.BrewingStandBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        brewCooldown = 15;
                        return;
                    }
                }
            }
        }
    }
}
