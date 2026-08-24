package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import net.minecraft.item.Items;

/**
 * Auto Trident - Throw trident with loyalty, auto-recall and re-throw.
 */
public class AutoTridentModule extends Module {

    private InventoryManager inventory;
    private boolean throwing = false;
    private int throwCooldown = 0;
    private int tridentsThrown = 0;

    public AutoTridentModule() {
        super("Auto Trident", "Auto-throw trident with loyalty recall", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.TRIDENT, "Requires a Trident with Loyalty"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Trident enabled");
        throwing = false;
        throwCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Trident disabled. Throws: " + tridentsThrown);
        throwing = false;
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (throwCooldown > 0) { throwCooldown--; return; }

        // Ensure trident is in hand
        if (!inventory.swapToItem(Items.TRIDENT)) return;

        var client = net.minecraft.client.MinecraftClient.getInstance();

        if (!throwing) {
            // Start using trident
            client.options.useKey.setPressed(true);
            throwing = true;
        } else {
            // Check if trident is being held (use duration)
            // After enough time, release to throw
            if (player.getItemUseTime() > 10) {
                client.options.useKey.setPressed(false);
                player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                tridentsThrown++;
                throwing = false;
                throwCooldown = 30; // Wait for loyalty return
            }
        }
    }
}
