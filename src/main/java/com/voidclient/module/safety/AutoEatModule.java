package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;

/**
 * 6.0.0 SUPERNOVA — Auto Eat: the real survival module.
 *
 * <p>AutoHeal handles health; AutoEat handles HUNGER — the other bar
 * that kills you slowly. Before this, "Auto Eat" existed only as an AI
 * service-action alias (the preset phantom from the P1 audit).</p>
 *
 * <p>Eats the best food from the hotbar the moment hunger drops below
 * the threshold. Combat-aware: waits for your swing (eating cancels
 * attacks). Never eats harmful food. Power scales the check cadence
 * like AutoHeal.</p>
 */
public class AutoEatModule extends Module {

    private int checkCooldown = 0;
    private int eatCooldown = 0;
    private int mealsEaten = 0;

    public AutoEatModule() {
        super("Auto Eat", "Automatically eats the best food from your hotbar the moment hunger drops below the threshold; waits for your swing (eating cancels attacks), skips rotten flesh and other harmful food, and scales its reaction speed with power level", ModuleCategory.SAFETY);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("triggerHunger", "Trigger Hunger", "Eat when the hunger bar drops below this (0-19)", 1, 19, 14));
        addSetting(ModuleSetting.toggle("skipHarmful", "Skip Harmful Food", "Never eat rotten flesh, spider eyes, poisonous potatoes, pufferfish", true));
        addSetting(ModuleSetting.toggle("combatAware", "Combat Aware", "Wait for your attack swing to finish before eating", true));
        addSetting(ModuleSetting.number("checkInterval", "Check Interval", "Ticks between hunger checks (power scales this down)", 4, 40, 10));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Eat enabled");
        checkCooldown = 0;
        eatCooldown = 0;
    }

    @Override
    public void onDisable() {
        try {
            var player = MinecraftClient.getInstance().player;
            if (player != null && player.isUsingItem()) {
                player.stopUsingItem();
            }
        } catch (Exception ignored) {}
        VoidClientMod.LOGGER.info("Auto Eat disabled. Meals: " + mealsEaten);
    }

    @Override
    protected boolean tickEveryTick() { return true; } // 7.0.0 P0.6: the use-key hold needs every tick

    @Override
    public void onTick() {
        if (player == null) return;

        // Hold the use key through the eat duration (32 ticks = 1.6s).
        if (eatCooldown > 0) {
            eatCooldown--;
            MinecraftClient.getInstance().options.useKey.setPressed(true);
            if (eatCooldown == 0) {
                MinecraftClient.getInstance().options.useKey.setPressed(false);
            }
            return;
        }

        if (checkCooldown > 0) {
            checkCooldown--;
            return;
        }
        // 7.0.0: power ladder FIXED (it was inverted — P5 reacted 5x
        // SLOWER). The interval now DIVIDES by the power multiplier via the
        // shared ladder: P1 = the setting as configured, P5 = 5x faster.
        checkCooldown = powerInterval(getNumber("checkInterval"));

        int hunger = player.getHungerManager().getFoodLevel();
        if (hunger > getNumber("triggerHunger")) return;

        // Combat-aware: don't eat mid-swing (eating cancels the attack).
        if (getToggle("combatAware") && player.handSwinging) return;

        int slot = bestFoodSlot();
        if (slot < 0) return;

        var inv = player.getInventory();
        if (slot < 9) {
            // 7.0.0 S5 FIX: server-visible hotbar selection.
            com.voidclient.core.InvOps.selectHotbarSlot(player, slot);
        } else {
            // Server-authoritative swap into the active hotbar slot
            // (the old direct setStack was a client illusion on servers).
            if (!com.voidclient.core.InvOps.swapToHotbar(player, slot)) {
                var temp = inv.getStack(inv.selectedSlot);
                var food = inv.getStack(slot);
                inv.setStack(inv.selectedSlot, food);
                inv.setStack(slot, temp);
            }
        }
        MinecraftClient.getInstance().options.useKey.setPressed(true);
        eatCooldown = 32;
        mealsEaten++;
    }

    /** The highest-nutrition safe food slot (-1 if none). */
    private int bestFoodSlot() {
        var inv = player.getInventory();
        int best = -1;
        int bestScore = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack == null || stack.isEmpty()) continue;
            var food = stack.get(DataComponentTypes.FOOD);
            if (food == null) continue;
            String n = stack.getItem().toString();
            if (getToggle("skipHarmful") && (n.contains("rotten") || n.contains("spider_eye")
                    || n.contains("poisonous") || n.contains("pufferfish"))) continue;
            int score = food.nutrition() * 10 + (int) food.saturation();
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }
}
