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
        // 5.1.0 VOIDFORGE: the hard totem dependency is REMOVED. It
        // auto-disabled this module the instant a totem popped — i.e.
        // exactly when the player took a lethal hit and needed it most.
        // The tick body below no-ops gracefully when no totem exists;
        // CombatGuard keeps this module ON through the fight.
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("gappleFallback", "Gapple Fallback", "Use gapple if no totem", true));
        addSetting(ModuleSetting.toggle("offhandCrystal", "Offhand Crystal", "Place crystal then totem", false));
        addSetting(ModuleSetting.number("checkInterval", "Check Interval", "Ticks between totem checks (lower = faster reaction, 5.1.0 power scales this)", 1, 40, 20));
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
    protected boolean tickEveryTick() { return true; } // 7.0.0 P0.6: the lethal tick is not throttlable

    @Override
    public void onTick() {
        if (player == null) return;

        if (totemCheckCooldown > 0) { totemCheckCooldown--; return; }
        // 5.1.0: power scaling — higher power = faster totem reaction.
        int baseInterval = getNumber("checkInterval");
        totemCheckCooldown = Math.max(1, scaleByPower(baseInterval, 20));

        // Already have totem in offhand
        if (player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING) return;

        // Search inventory for totem
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).getItem() == Items.TOTEM_OF_UNDYING) {
                // 7.0.0 S5 FIX: the old path was client-only equipStack —
                // the SERVER never saw the totem, so on multiplayer it
                // never actually protected you. clickSlot is the real
                // swap; singleplayer behavior is identical.
                int slot = i < 9 ? i : -1;
                boolean swapped;
                if (slot >= 0) {
                    swapped = com.voidclient.core.InvOps.hotbarToOffhand(player, slot);
                } else {
                    // Main-inventory totem: swap to hotbar first, then offhand.
                    swapped = com.voidclient.core.InvOps.swapToHotbar(player, i);
                    if (swapped) {
                        swapped = com.voidclient.core.InvOps.hotbarToOffhand(player, player.getInventory().selectedSlot);
                    }
                }
                if (swapped) {
                    VoidClientMod.LOGGER.info("Equipped Totem to offhand (server-authoritative)");
                } else {
                    // Fallback: the legacy direct path (singleplayer always
                    // works; a closed screen handler elsewhere).
                    player.equipStack(EquipmentSlot.OFFHAND, inv.getStack(i).copy());
                    inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
                }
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
        // 5.1.0: out of totems + fallbacks = quiet no-op (NOT a disable —
        // the old dependency kill died with the pop).
    }

    /**
     * 5.1.0 power scaling: P1 = base interval (gentle), P5 = 5x faster
     * reaction (interval / 5). Pure helper, no world access.
     */
    private int scaleByPower(int base, int _unused) {
        int p = Math.max(0, Math.min(5, getEffectivePowerLevel()));
        // P0: 2x slower (dormant), P1: base, P3: 2x faster, P5: 5x faster.
        int scaled = switch (p) {
            case 0 -> base * 2;
            case 1 -> base;
            case 2 -> (int) (base * 0.75);
            case 3 -> base / 2;
            case 4 -> base / 3;
            default -> Math.max(1, base / 5);
        };
        return Math.max(1, scaled);
    }
}
