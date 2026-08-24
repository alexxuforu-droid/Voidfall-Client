package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Smithing - Find smithing tables and apply upgrades.
 */
public class SmithingModule extends Module {

    private int smithCooldown = 0;
    private int itemsSmithed = 0;

    public SmithingModule() {
        super("Auto Smithing", "Auto-upgrade items at smithing table", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find smithing tables", 2, 8, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Smithing enabled");
        itemsSmithed = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Smithing disabled. Smithed: " + itemsSmithed);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (smithCooldown > 0) { smithCooldown--; return; }

        if (player.currentScreenHandler != null && player.currentScreenHandler.toString().contains("Smithing")) {
            int size = player.currentScreenHandler.slots.size();
            player.currentScreenHandler.onSlotClick(size - 1, 0, SlotActionType.PICKUP, player);
            itemsSmithed++;
            player.closeHandledScreen();
            smithCooldown = 20;
            return;
        }

        if (MinecraftClient.getInstance().currentScreen != null) return;

        var world = player.getWorld();
        var pos = player.getBlockPos();
        int sr = getNumber("searchRadius");

        for (int x = -sr; x <= sr; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -sr; z <= sr; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.SmithingTableBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        smithCooldown = 15;
                        return;
                    }
                }
            }
        }
    }
}
