package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Boat Travel - Place and enter a boat to travel on water.
 */
public class BoatModule extends Module {

    private InventoryManager inventory;
    private boolean inBoat = false;

    public BoatModule() {
        super("Boat Travel", "Auto-row boat on water", ModuleCategory.TRAVEL);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.OAK_BOAT, "Requires a Boat in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Boat Travel enabled");
        inBoat = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Boat Travel disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        var client = net.minecraft.client.MinecraftClient.getInstance();

        // Check if already in boat
        if (player.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity) {
            inBoat = true;
            // Row forward
            client.options.forwardKey.setPressed(true);
            return;
        }

        if (inBoat) {
            // Boat was exited
            inBoat = false;
            client.options.forwardKey.setPressed(false);
        }

        // Place boat
        if (inventory.hasItem(Items.OAK_BOAT)) {
            inventory.swapToItem(Items.OAK_BOAT);
            client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        }
    }
}
