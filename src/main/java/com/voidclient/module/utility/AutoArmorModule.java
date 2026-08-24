package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.entity.EquipmentSlot;

/**
 * Auto Armor - Automatically equips the best armor found in inventory.
 * Checks each armor slot and upgrades if better armor is available.
 */
public class AutoArmorModule extends Module {

    // Armor tier values (higher = better)
    private static final int TIER_LEATHER = 1;
    private static final int TIER_GOLD = 2;
    private static final int TIER_CHAIN = 3;
    private static final int TIER_IRON = 4;
    private static final int TIER_DIAMOND = 5;
    private static final int TIER_NETHERITE = 6;

    private int checkCooldown = 0;

    public AutoArmorModule() {
        super("Auto Armor", "Auto-equip best armor from inventory", ModuleCategory.UTILITY);
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Armor enabled");
        checkCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Armor disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (checkCooldown > 0) { checkCooldown--; return; }
        checkCooldown = 20; // Check every second

        EquipmentSlot[] slots = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };

        for (EquipmentSlot slot : slots) {
            ItemStack currentArmor = player.getEquippedStack(slot);
            int currentTier = getArmorTier(currentArmor);

            // Search inventory for better armor
            var inv = player.getInventory();
            for (int i = 0; i < inv.size(); i++) {
                ItemStack stack = inv.getStack(i);
                if (stack.isEmpty()) continue;

                if (stack.getItem() instanceof ArmorItem armorItem) {
                    if (armorItem.getSlotType() == slot) {
                        int newTier = getArmorTier(stack);
                        if (newTier > currentTier) {
                            // Swap armor
                            inv.setStack(i, currentArmor.copy());
                            player.equipStack(slot, stack.copy());
                            VoidClientMod.LOGGER.info("Equipped " + stack.getName().getString() + " to " + slot.getName());
                            return; // One swap per tick
                        }
                    }
                }
            }
        }
    }

    private int getArmorTier(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem)) return 0;

        String name = stack.getItem().toString();
        if (name.contains("netherite")) return TIER_NETHERITE;
        if (name.contains("diamond")) return TIER_DIAMOND;
        if (name.contains("iron")) return TIER_IRON;
        if (name.contains("chain")) return TIER_CHAIN;
        if (name.contains("golden") || name.contains("gold")) return TIER_GOLD;
        if (name.contains("leather")) return TIER_LEATHER;

        // Check protection value as fallback
        var components = stack.getComponents();
        return 0;
    }
}
