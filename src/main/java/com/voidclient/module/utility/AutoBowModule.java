package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;

/**
 * Auto Bow - Draw bow to optimal power and release automatically.
 */
public class AutoBowModule extends Module {

    private InventoryManager inventory;
    private int drawTicks = 0;
    private boolean drawing = false;
    private int shotsFired = 0;

    public AutoBowModule() {
        super("Auto Bow", "Auto-draw and fire bow at optimal power", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("drawTime", "Draw Time (ticks)", "How long to hold the bow", 5, 20, 15));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.BOW, "Requires a Bow in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Bow enabled");
        drawing = false;
        drawTicks = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Bow disabled. Shots: " + shotsFired);
        drawing = false;
        drawTicks = 0;
    }

    @Override
    public void onTick() {
        if (player == null) return;

        // Ensure bow is in hand
        if (player.getMainHandStack().getItem() != Items.BOW) {
            if (!inventory.swapToItem(Items.BOW)) return;
        }

        var client = net.minecraft.client.MinecraftClient.getInstance();

        if (!drawing) {
            // Start drawing
            client.options.useKey.setPressed(true);
            drawing = true;
            drawTicks = 0;
        } else {
            drawTicks++;
            if (drawTicks >= getNumber("drawTime")) {
                // Release
                client.options.useKey.setPressed(false);
                player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                shotsFired++;
                drawing = false;
                drawTicks = 0;
            }
        }
    }
}
