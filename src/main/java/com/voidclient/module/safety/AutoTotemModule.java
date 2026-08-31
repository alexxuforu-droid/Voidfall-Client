package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;

/**
 * Auto Totem - Keeps totem of undying in offhand automatically.
 */
public class AutoTotemModule extends Module {

    private int totemCheckCooldown = 0;

    public AutoTotemModule() {
        super("Auto Totem", "Checks once per second whether your offhand holds a Totem of Undying, and swaps one from your inventory the moment the slot is empty so you always survive a lethal hit; falls back to a golden apple if no totem remains", ModuleCategory.SAFETY);
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.TOTEM_OF_UNDYING, "Requires a Totem of Undying in inventory"));
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("gappleFallback", "Gapple Fallback", "Use gapple if no totem", true));
        addSetting(ModuleSetting.toggle("offhandCrystal", "Offhand Crystal", "Place crystal then totem", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Totem enabled");
        totemCheckCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Totem disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (totemCheckCooldown > 0) { totemCheckCooldown--; return; }
        totemCheckCooldown = 20;

        // Already have totem in offhand
        if (player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING) return;

        // Search inventory for totem
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).getItem() == Items.TOTEM_OF_UNDYING) {
                // Use equipStack to put it in offhand
                player.equipStack(EquipmentSlot.OFFHAND, inv.getStack(i).copy());
                inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
                VoidClientMod.LOGGER.info("Equipped Totem to offhand");
                return;
            }
        }

        // Gapple fallback
        if (getToggle("gappleFallback")) {
            for (int i = 0; i < inv.size(); i++) {
                var stack = inv.getStack(i);
                if (stack.isOf(Items.ENCHANTED_GOLDEN_APPLE) || stack.isOf(Items.GOLDEN_APPLE)) {
                    player.equipStack(EquipmentSlot.OFFHAND, stack.copy());
                    inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
                    VoidClientMod.LOGGER.info("Equipped Gapple to offhand (fallback)");
                    return;
                }
            }
        }

        // Offhand Crystal
        if (getToggle("offhandCrystal")) {
            for (int i = 0; i < inv.size(); i++) {
                if (inv.getStack(i).isOf(Items.END_CRYSTAL)) {
                    player.equipStack(EquipmentSlot.OFFHAND, inv.getStack(i).copy());
                    inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
                    VoidClientMod.LOGGER.info("Equipped Crystal to offhand");
                    return;
                }
            }
        }
    }
}
