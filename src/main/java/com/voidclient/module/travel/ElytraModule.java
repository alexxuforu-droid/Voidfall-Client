package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Elytra Flight - Auto-elytra travel with firework rockets.
 */
public class ElytraModule extends Module {

    private InventoryManager inventory;
    private boolean flying = false;
    private int rocketCooldown = 0;
    private int fireworkCount = 0;

    public ElytraModule() {
        super("Elytra Flight", "Keeps you airborne on an elytra: auto-equips the elytra if it's in your inventory, jumps to take off, then fires a firework rocket on a configurable tick interval to maintain speed; requires both an elytra and rockets to enable", ModuleCategory.TRAVEL);
        inventory = InventoryManager.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("rocketInterval", "Rocket Interval (ticks)", "Delay between rocket uses", 5, 40, 10));
        addSetting(ModuleSetting.toggle("autoTakeoff", "Auto Takeoff", "Automatically jump to start flying", true));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.ELYTRA, "Requires an Elytra in inventory or chestplate slot"));
        addDependency(ModuleDependency.item(Items.FIREWORK_ROCKET, "Requires Firework Rockets in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Elytra Flight enabled");
        flying = false;
        rocketCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Elytra Flight disabled. Rockets used: " + fireworkCount);
        flying = false;
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        var p = client.player;

        // Check if wearing elytra
        if (p.getEquippedStack(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) {
            if (inventory.hasItem(Items.ELYTRA)) {
                inventory.swapToItem(Items.ELYTRA);
            }
            return;
        }

        if (rocketCooldown > 0) { rocketCooldown--; }

        // Start flying
        if (!p.isFallFlying()) {
            // Jump to activate elytra
            if (p.isOnGround()) {
                client.options.jumpKey.setPressed(true);
            }
            return;
        }

        // We're flying
        flying = true;
        client.options.jumpKey.setPressed(false);

        // Use rockets to maintain altitude when falling
        if (rocketCooldown <= 0 && inventory.hasItem(Items.FIREWORK_ROCKET)) {
            if (p.getVelocity().y < -0.1 || p.getPitch() > 0) {
                // Falling - use rocket
                if (inventory.swapToItem(Items.FIREWORK_ROCKET)) {
                    client.interactionManager.interactItem(p, Hand.MAIN_HAND);
                    rocketCooldown = getNumber("rocketInterval");
                    fireworkCount++;
                }
            }
        }
    }

    public boolean isFlying() { return flying; }
    public int getRocketCount() { return fireworkCount; }
}
