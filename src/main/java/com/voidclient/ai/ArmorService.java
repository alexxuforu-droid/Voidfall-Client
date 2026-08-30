package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * ArmorService: scans the player's inventory for armor pieces (anything
 * that extends {@link ArmorItem}) and equips the best one per slot.
 * Uses the vanilla item type hierarchy — no data-component inspection needed.
 * Returns the number of slots actually swapped (0-4).
 */
public class ArmorService {

    /** Returns the number of armor pieces actually swapped (0-4). */
    public static int equipBestArmor() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return 0;
        PlayerEntity player = mc.player;
        int swapped = 0;
        for (var slot : new net.minecraft.entity.EquipmentSlot[]{
                net.minecraft.entity.EquipmentSlot.HEAD,
                net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS,
                net.minecraft.entity.EquipmentSlot.FEET}) {
            if (trySwapSlot(player, slot)) swapped++;
        }
        return swapped;
    }

    /** Equip the best armor item for this slot if it beats the current. */
    private static boolean trySwapSlot(PlayerEntity player, net.minecraft.entity.EquipmentSlot slot) {
        ItemStack current = player.getEquippedStack(slot);
        ItemStack best = current;
        int bestScore = score(current);
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            if (!(stack.getItem() instanceof ArmorItem)) continue;
            if (((ArmorItem) stack.getItem()).getSlotType() != slot) continue;
            int s = score(stack);
            if (s > bestScore) {
                bestScore = s;
                best = stack;
            }
        }
        if (best == current || best.isEmpty()) return false;
        try {
            player.equipStack(slot, best.copy());
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[ArmorService] swap failed for " + slot + ": " + e.getMessage());
            return false;
        }
    }

    /** Score armor by its material tier (lower materials are weaker). */
    private static int score(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        if (!(stack.getItem() instanceof ArmorItem armor)) return 0;
        // Tier materials (rough ordering): leather(1), chainmail(2), iron(3),
        // gold(1, worse than leather), diamond(4), netherite(5).
        String name = armor.toString();
        if (name.contains("netherite")) return 50;
        if (name.contains("diamond"))   return 40;
        if (name.contains("iron"))      return 30;
        if (name.contains("chainmail")) return 20;
        if (name.contains("leather"))   return 10;
        return 1;
    }
}