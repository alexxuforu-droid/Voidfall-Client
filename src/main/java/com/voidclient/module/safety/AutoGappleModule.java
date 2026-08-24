package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Auto Golden Apple - Eats golden apple when health drops below threshold.
 */
public class AutoGappleModule extends Module {

    private InventoryManager inventory;
    private int eatCooldown = 0;
    private int applesEaten = 0;

    public AutoGappleModule() {
        super("Auto Gapple", "Emergency golden apple when low health", ModuleCategory.SAFETY);
        inventory = InventoryManager.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("healthThreshold", "Health Threshold", "Eat apple when health is at or below this (HP)", 1, 20, 6));
        addSetting(ModuleSetting.toggle("preferEnchanted", "Prefer Enchanted", "Use enchanted golden apples first", true));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.minHealth(1.0f, "Requires at least 1 HP (must be alive)"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Gapple enabled");
        eatCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Gapple disabled. Eaten: " + applesEaten);
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (eatCooldown > 0) { eatCooldown--; return; }

        float health = player.getHealth();
        if (health > getNumber("healthThreshold")) return;

        // Try enchanted golden apple first
        if (inventory.hasItem(Items.ENCHANTED_GOLDEN_APPLE)) {
            eatApple(Items.ENCHANTED_GOLDEN_APPLE);
        } else if (inventory.hasItem(Items.GOLDEN_APPLE)) {
            eatApple(Items.GOLDEN_APPLE);
        }
    }

    private void eatApple(net.minecraft.item.Item apple) {
        if (inventory.swapToItem(apple)) {
            player.swingHand(Hand.MAIN_HAND);
            net.minecraft.client.MinecraftClient.getInstance().interactionManager.interactItem(player, Hand.MAIN_HAND);
            applesEaten++;
            eatCooldown = 40;
            VoidClientMod.LOGGER.info("Eating golden apple");
        }
    }

    public int getApplesEaten() { return applesEaten; }
}
