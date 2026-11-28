package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;

/**
 * 5.1.0 VOIDFORGE — Auto Heal.
 *
 * <p>The survival gap CombatGuard exposed: the guard turns combat
 * modules ON when attacked, but nothing actually heals you. Auto Heal
 * is the answer — it drinks healing potions / eats golden apples the
 * moment health drops, before the fight goes bad.</p>
 *
 * <p>Priority: strong healing potion > regular potion > enchanted
 * gapple > golden apple. Combat-aware: pauses eating when a swing is
 * mid-flight ( eating while attacking cancels the attack). Power
 * scales the check cadence — P1 checks every second, P5 every 4
 * ticks.</p>
 */
public class AutoHealModule extends Module {

    private int checkCooldown = 0;
    private int healsUsed = 0;
    private int eatCooldown = 0;

    public AutoHealModule() {
        super("Auto Heal", "Automatically drinks healing potions and eats golden apples when health drops; combat-aware (waits for your swing), scales its reaction speed with power level", ModuleCategory.SAFETY);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("triggerHealth", "Trigger Health %", "Heal when health below this %", 5, 90, 60));
        addSetting(ModuleSetting.toggle("potions", "Healing Potions", "Drink splash/regular healing potions", true));
        addSetting(ModuleSetting.toggle("gapples", "Golden Apples", "Eat golden apples when no potions", true));
        addSetting(ModuleSetting.toggle("foodFallback", "Food Fallback", "Eat regular food when starving even at full-ish HP", true));
        addSetting(ModuleSetting.number("checkInterval", "Check Interval", "Ticks between heal checks (power scales this down)", 4, 40, 20));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Heal enabled");
        checkCooldown = 0;
        healsUsed = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Heal disabled. Heals used: " + healsUsed);
        // Never leave the player mid-use.
        try {
            var player = MinecraftClient.getInstance().player;
            if (player != null && player.isUsingItem()) {
                player.stopUsingItem();
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected boolean tickEveryTick() { return true; } // 7.0.0 P0.6: the use-key hold needs every tick

    @Override
    public void onTick() {
        if (player == null) return;

        if (eatCooldown > 0) {
            eatCooldown--;
            // Keep the use key held for the eat duration (32 ticks = 1.6s).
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

        float hpPct = player.getHealth() / player.getMaxHealth() * 100f;
        float trigger = getNumber("triggerHealth");

        // Starving: food fallback even above the heal trigger.
        if (getToggle("foodFallback") && player.getHungerManager().getFoodLevel() <= 6) {
            if (eatBestFood()) return;
        }

        if (hpPct > trigger) return;

        // Don't heal mid-swing (eating cancels the attack).
        if (player.handSwinging || player.getAttackCooldownProgress(0f) < 1f) {
            return;
        }

        if (getToggle("potions") && drinkHealingPotion()) return;
        if (getToggle("gapples") && eatGapple()) return;
        if (getToggle("foodFallback") && eatBestFood()) return;
    }

    /** Drink the best healing potion in the hotbar (instant, no eat time). */
    private boolean drinkHealingPotion() {
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            var stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            if (stack.getItem() != Items.POTION
                && stack.getItem() != Items.SPLASH_POTION) continue;
            // Healing potion detection: the potion has a healing effect string in its
            // components. Simplest reliable client check: minecraft:swiftness etc. are
            // wrong potions; match on the healing id.
            try {
                var name = stack.get(DataComponentTypes.POTION_CONTENTS);
                if (name == null) continue;
                String contents = name.toString();
                if (contents.contains("strong_healing") || contents.contains("healing")) {
                    // Swap to the slot and use it.
                    inv.selectedSlot = i;
                    MinecraftClient.getInstance().interactionManager.interactItem(
                        player, net.minecraft.util.Hand.MAIN_HAND);
                    player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                    healsUsed++;
                    VoidClientMod.LOGGER.info("[AutoHeal] drank healing potion (heals: " + healsUsed + ")");
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    /** Swap + eat a golden apple from anywhere in the inventory. */
    private boolean eatGapple() {
        var inv = player.getInventory();
        int slot = findSlot(Items.ENCHANTED_GOLDEN_APPLE);
        if (slot < 0) slot = findSlot(Items.GOLDEN_APPLE);
        if (slot < 0) return false;

        moveToHotbarAndUse(slot);
        healsUsed++;
        VoidClientMod.LOGGER.info("[AutoHeal] eating gapple (heals: " + healsUsed + ")");
        return true;
    }

    /** Eat the best regular food when starving. */
    private boolean eatBestFood() {
        var inv = player.getInventory();
        int best = -1;
        int bestNutrition = 0;
        for (int i = 0; i < inv.size(); i++) {
            var stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            var food = stack.get(DataComponentTypes.FOOD);
            if (food == null) continue;
            // Never "eat" rotten flesh / spider eyes / poisonous potato.
            String n = stack.getItem().toString();
            if (n.contains("rotten") || n.contains("spider_eye") || n.contains("poisonous")) continue;
            if (food.nutrition() > bestNutrition) {
                bestNutrition = food.nutrition();
                best = i;
            }
        }
        if (best < 0) return false;
        moveToHotbarAndUse(best);
        VoidClientMod.LOGGER.info("[AutoHeal] eating food (nutrition " + bestNutrition + ")");
        return true;
    }

    /** Move the slot to the hotbar, select, and start using (server-authoritative). */
    private void moveToHotbarAndUse(int slot) {
        var inv = player.getInventory();
        if (slot < 9) {
            // Already hotbar: select it via the server-visible path.
            com.voidclient.core.InvOps.selectHotbarSlot(player, slot);
        } else {
            // 7.0.0 S5 FIX: swap via clickSlot — the server sees the food
            // land in the active hotbar slot (the old direct setStack was
            // a client illusion on servers).
            if (!com.voidclient.core.InvOps.swapToHotbar(player, slot)) {
                // Fallback (singleplayer/closed handler): direct swap.
                var temp = inv.getStack(inv.selectedSlot);
                var food = inv.getStack(slot);
                inv.setStack(inv.selectedSlot, food);
                inv.setStack(slot, temp);
            }
        }
        MinecraftClient.getInstance().options.useKey.setPressed(true);
        eatCooldown = 32; // hold use for 1.6s (the eat duration)
    }

    private int findSlot(net.minecraft.item.Item item) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).getItem() == item) return i;
        }
        return -1;
    }
}
