package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;

/**
 * Auto Totem - Keeps totem of undying in offhand automatically.
 */
public class AutoTotemModule extends Module {

    private int totemCheckCooldown = 0;

    public AutoTotemModule() {
        super("Auto Totem", "Keep totem of undying in offhand", ModuleCategory.SAFETY);
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.TOTEM_OF_UNDYING, "Requires a Totem of Undying in inventory"));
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
    }
}
