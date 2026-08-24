package com.voidclient.module.crafting;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

/**
 * Auto Craft - Opens crafting table and crafts items from predefined recipes.
 */
public class CraftModule extends Module {

    private int craftCooldown = 0;
    private int itemsCrafted = 0;

    public CraftModule() {
        super("Auto Craft", "Auto-craft items from recipes", ModuleCategory.CRAFTING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("craftPlanks", "Craft Planks", "Auto-craft planks from logs", true));
        addSetting(ModuleSetting.toggle("craftSticks", "Craft Sticks", "Auto-craft sticks from planks", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Craft enabled");
        itemsCrafted = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Craft disabled. Crafted: " + itemsCrafted);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (craftCooldown > 0) { craftCooldown--; return; }

        // Find nearby crafting table
        var world = player.getWorld();
        var pos = player.getBlockPos();
        boolean foundTable = false;

        for (int x = -3; x <= 3; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -3; z <= 3; z++) {
                    var checkPos = pos.add(x, y, z);
                    if (world.getBlockState(checkPos).getBlock() instanceof net.minecraft.block.CraftingTableBlock) {
                        com.voidclient.core.PlayerController.getInstance().interactBlock(checkPos);
                        foundTable = true;
                        craftCooldown = 30;
                        break;
                    }
                }
                if (foundTable) break;
            }
            if (foundTable) break;
        }

        if (!foundTable) {
            // No crafting table nearby, we can only craft 2x2 recipes in inventory
            // Skip for now
        }
    }
}
