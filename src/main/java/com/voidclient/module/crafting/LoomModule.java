package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Loom - Find looms and apply banner patterns.
 */
public class LoomModule extends Module {

    private int loomCooldown = 0;
    private int itemsLoomed = 0;

    public LoomModule() {
        super("Auto Loom", "Auto-apply banner patterns at loom", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to find looms", 2, 8, 4));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Loom enabled");
        itemsLoomed = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Loom disabled. Processed: " + itemsLoomed);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (loomCooldown > 0) { loomCooldown--; return; }

        if (player.currentScreenHandler != null && player.currentScreenHandler.toString().contains("Loom")) {
            int size = player.currentScreenHandler.slots.size();
            player.currentScreenHandler.onSlotClick(size - 1, 0, SlotActionType.PICKUP, player);
            itemsLoomed++;
            player.closeHandledScreen();
            loomCooldown = 20;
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
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.LoomBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        loomCooldown = 15;
                        return;
                    }
                }
            }
        }
    }
}
