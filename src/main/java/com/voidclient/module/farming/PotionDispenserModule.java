package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Items;

public class PotionDispenserModule extends Module {
    private int checkCooldown = 0;

    public PotionDispenserModule() {
        super("Potion Dispenser", "Monitor status effects, auto-drink potions when expires or combat starts", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("combat", "Combat Potion", "Drink strength/swiftness on combat start", true));
        addSetting(ModuleSetting.toggle("heal", "Heal Potion", "Drink healing when low health", true));
        addSetting(ModuleSetting.number("healthThreshold", "Health Threshold", "HP to trigger heal", 6, 14, 10));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Potion Dispenser enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        if (checkCooldown > 0) { checkCooldown--; return; }
        checkCooldown = 20;
        // Check combat start: nearby hostiles
        boolean combat = false;
        if (client.world != null) {
            var hostiles = client.world.getEntitiesByClass(net.minecraft.entity.Entity.class, player.getBoundingBox().expand(8), e-> e instanceof net.minecraft.entity.mob.Monster && e.isAlive());
            combat = !hostiles.isEmpty();
        }
        if (getToggle("combat") && combat) {
            StatusEffectInstance str = player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.STRENGTH);
            if (str == null || str.getDuration() < 100) {
                if (hasPotion("strength")) drinkPotion("strength");
            }
        }
        if (getToggle("heal") && player.getHealth() < getNumber("healthThreshold")) {
            StatusEffectInstance regen = player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.REGENERATION);
            StatusEffectInstance heal = player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.INSTANT_HEALTH);
            if (regen == null && heal == null) {
                if (hasPotion("healing") || hasPotion("regeneration")) drinkPotion("healing");
            }
        }
        // Also check if any potion effect expired recently
        for (StatusEffectInstance effect : player.getStatusEffects()) {
            if (effect.getDuration() < 60 && effect.getDuration() > 0) {
                // Will expire soon, prepare next
            }
        }
    }

    private boolean hasPotion(String type) {
        for (int i=0;i<player.getInventory().size();i++) {
            var stack = player.getInventory().getStack(i);
            if (stack.isOf(Items.POTION)) {
                String n = stack.getName().getString().toLowerCase();
                if (n.contains(type)) return true;
            }
        }
        return false;
    }

    private void drinkPotion(String type) {
        for (int i=0;i<9;i++) {
            var stack = player.getInventory().getStack(i);
            if (stack.isOf(Items.POTION) && stack.getName().getString().toLowerCase().contains(type)) {
                player.getInventory().selectedSlot = i;
                client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                return;
            }
        }
        for (int i=0;i<player.getInventory().size();i++) {
            var stack = player.getInventory().getStack(i);
            if (stack.isOf(Items.POTION) && stack.getName().getString().toLowerCase().contains(type)) {
                // Swap to hotbar
                player.getInventory().selectedSlot = 0;
                var tmp = player.getInventory().getStack(0);
                player.getInventory().setStack(0, stack.copy());
                player.getInventory().setStack(i, tmp);
                client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                return;
            }
        }
    }
}
