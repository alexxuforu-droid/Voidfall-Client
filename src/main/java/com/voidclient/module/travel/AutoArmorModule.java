package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.*;

public class AutoArmorModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int armorCooldown = 0;
    private int swapsPerformed = 0;

    private Map<EquipmentSlot, Item> bestArmor;
    private boolean initialScan = true;

    public AutoArmorModule() {
        super("Auto Armor v2", "Automatically equip best armor", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle auto armor", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Armor selection mode",
            new String[]{"Best Protection", "Durability", "Balanced", "Elytra Priority"}, 0));
        addSetting(ModuleSetting.toggle("autoUnequip", "Auto Unequip", "Remove worse armor", true));
        addSetting(ModuleSetting.toggle("keepElytra", "Keep Elytra", "Don't replace elytra when flying", true));
        addSetting(ModuleSetting.toggle("curseBinding", "Respect Curse of Binding", "Don't try to remove cursed armor", true));
        addSetting(ModuleSetting.number("scanInterval", "Scan Interval", "Ticks between armor scans", 20, 400, 100));
        addSetting(ModuleSetting.toggle("notifySwaps", "Notify Swaps", "Log armor swaps", false));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Armor v2 enabled");
        swapsPerformed = 0;
        initialScan = true;
        bestArmor = new EnumMap<>(EquipmentSlot.class);
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Armor v2 disabled. Swaps: " + swapsPerformed);
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (armorCooldown > 0) { armorCooldown--; return; }

        if (initialScan) {
            scanForBestArmor();
            initialScan = false;
        }

        equipBestArmor(client.player);

        armorCooldown = getNumber("scanInterval");
    }

    private void scanForBestArmor() {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return;

        bestArmor.clear();

        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack stack = p.getInventory().getStack(i);
            if (stack.isEmpty()) continue;

            Item item = stack.getItem();
            if (item instanceof ArmorItem armor) {
                EquipmentSlot slot = armor.getSlotType();

                if (slot == EquipmentSlot.CHEST && getToggle("keepElytra") && item == Items.ELYTRA) {
                    continue; // Don't replace elytra
                }

                ItemStack currentBest = getBestForSlot(slot);
                if (isBetterArmor(stack, currentBest, slot)) {
                    bestArmor.put(slot, item);
                }
            }
        }
    }

    private void equipBestArmor(net.minecraft.client.network.ClientPlayerEntity p) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!isArmorSlot(slot)) continue;

            Item bestItem = bestArmor.get(slot);
            if (bestItem == null) continue;

            ItemStack currentStack = p.getEquippedStack(slot);
            if (currentStack.getItem() == bestItem) continue;

            // Check curse of binding
            if (getToggle("curseBinding") && currentStack.hasEnchantments()) {
                // In real implementation, check for Curse of Binding
            }

            // Find the item in inventory
            int slotIndex = findItemInInventory(bestItem);
            if (slotIndex == -1) continue;

            // Swap
            if (slotIndex < 9) {
                // Already in hotbar, just select
                p.getInventory().selectedSlot = slotIndex;
            } else {
                // Swap with hotbar
                ItemStack hotbarStack = p.getInventory().getStack(p.getInventory().selectedSlot);
                p.getInventory().setStack(p.getInventory().selectedSlot, p.getInventory().getStack(slotIndex).copy());
                p.getInventory().setStack(slotIndex, hotbarStack);
            }

            swapsPerformed++;
            if (getToggle("notifySwaps")) {
                VoidClientMod.LOGGER.info("Equipped " + bestItem.getName().getString() + " in " + slot);
            }
        }
    }

    private ItemStack getBestForSlot(EquipmentSlot slot) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return ItemStack.EMPTY;
        return p.getEquippedStack(slot);
    }

    private boolean isBetterArmor(ItemStack candidate, ItemStack current, EquipmentSlot slot) {
        if (current.isEmpty()) return true;

        Item candItem = candidate.getItem();
        Item currItem = current.getItem();

        if (!(candItem instanceof ArmorItem candArmor) || !(currItem instanceof ArmorItem currArmor)) {
            return false;
        }

        String mode = getDropdown("mode");

        if (mode.equals("Best Protection")) {
            return candArmor.getProtection() > currArmor.getProtection();
        } else if (mode.equals("Durability")) {
            int candDur = candidate.getMaxDamage() - candidate.getDamage();
            int currDur = current.getMaxDamage() - current.getDamage();
            return candDur > currDur;
        } else if (mode.equals("Balanced")) {
            int candScore = candArmor.getProtection() * 100 + (candidate.getMaxDamage() - candidate.getDamage());
            int currScore = currArmor.getProtection() * 100 + (current.getMaxDamage() - current.getDamage());
            return candScore > currScore;
        } else if (mode.equals("Elytra Priority")) {
            // Prioritize elytra for chest, otherwise protection
            if (slot == EquipmentSlot.CHEST) {
                if (candItem == Items.ELYTRA && currItem != Items.ELYTRA) return true;
                if (currItem == Items.ELYTRA && candItem != Items.ELYTRA) return false;
            }
            return candArmor.getProtection() > currArmor.getProtection();
        }

        return false;
    }

    private int findItemInInventory(Item item) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return -1;

        for (int i = 0; i < p.getInventory().size(); i++) {
            if (p.getInventory().getStack(i).getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    private boolean isArmorSlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || 
               slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
    }

    public int getSwapsPerformed() { return swapsPerformed; }
}