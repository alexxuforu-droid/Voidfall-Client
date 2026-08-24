package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Anvil - Find anvils and combine items.
 */
public class AnvilModule extends Module {

    private int anvilCooldown = 0;
    private int itemsCombined = 0;

    public AnvilModule() {
        super("Auto Anvil", "Auto-combine items at anvil", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find anvils", 2, 8, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Anvil enabled");
        itemsCombined = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Anvil disabled. Combined: " + itemsCombined);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (anvilCooldown > 0) { anvilCooldown--; return; }

        if (player.currentScreenHandler != null && player.currentScreenHandler.toString().contains("Anvil")) {
            int size = player.currentScreenHandler.slots.size();
            player.currentScreenHandler.onSlotClick(size - 1, 0, SlotActionType.PICKUP, player);
            itemsCombined++;
            player.closeHandledScreen();
            anvilCooldown = 20;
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
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.AnvilBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        anvilCooldown = 15;
                        return;
                    }
                }
            }
        }
    }
}
