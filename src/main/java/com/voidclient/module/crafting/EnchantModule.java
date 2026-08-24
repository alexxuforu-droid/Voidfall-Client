package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Enchant - Find enchanting tables and enchant items.
 */
public class EnchantModule extends Module {

    private int enchantCooldown = 0;
    private int itemsEnchanted = 0;

    public EnchantModule() {
        super("Auto Enchant", "Auto-enchant items at enchanting tables", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find enchanting tables", 2, 8, 4));
        addSetting(ModuleSetting.number("enchantLevel", "Enchant Level", "Which enchantment slot (1=low, 2=mid, 3=high)", 1, 3, 3));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Enchant enabled");
        itemsEnchanted = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Enchant disabled. Enchanted: " + itemsEnchanted);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (enchantCooldown > 0) { enchantCooldown--; return; }

        if (player.currentScreenHandler instanceof GenericContainerScreenHandler) {
            // Enchanting table is open - click enchantment slot
            int slot = getNumber("enchantLevel"); // 1, 2, or 3
            player.currentScreenHandler.onSlotClick(slot - 1, 0, SlotActionType.PICKUP, player);
            itemsEnchanted++;
            player.closeHandledScreen();
            enchantCooldown = 20;
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        // Find and open enchanting table
        var world = player.getWorld();
        var pos = player.getBlockPos();
        int sr = getNumber("searchRadius");

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -sr; z <= sr; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.EnchantingTableBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        enchantCooldown = 15;
                        return;
                    }
                }
            }
        }
    }
}
