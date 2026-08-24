package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto Shield - Raises shield when hostile mobs are nearby.
 */
public class AutoShieldModule extends Module {

    private InventoryManager inventory;
    private boolean blocking = false;

    public AutoShieldModule() {
        super("Auto Shield", "Auto-block with shield when hostile mobs nearby", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("scanRadius", "Mob Scan Radius", "How far to scan for hostile mobs", 2, 24, 8));
        addSetting(ModuleSetting.toggle("autoEquip", "Auto Equip Shield", "Automatically equip shield in offhand", true));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.SHIELD, "Requires a Shield in inventory"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Shield enabled");
        blocking = false;
        equipShield();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Shield disabled");
        blocking = false;
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (player.getOffHandStack().getItem() != Items.SHIELD) {
            equipShield();
        }

        // Find nearby hostile mobs manually to avoid type inference issues
        boolean dangerNearby = false;
        List<MobEntity> mobs = player.getWorld().getEntitiesByClass(
            MobEntity.class,
            player.getBoundingBox().expand(getNumber("scanRadius")),
            mob -> !mob.isRemoved() && mob instanceof Monster
        );
        dangerNearby = !mobs.isEmpty();

        if (dangerNearby && !blocking) {
            MinecraftClient.getInstance().options.useKey.setPressed(true);
            blocking = true;
        } else if (!dangerNearby && blocking) {
            MinecraftClient.getInstance().options.useKey.setPressed(false);
            blocking = false;
        }
    }

    private void equipShield() {
        if (player == null) return;
        if (player.getOffHandStack().getItem() == Items.SHIELD) return;

        int shieldSlot = inventory.getSlotWithItem(Items.SHIELD);
        if (shieldSlot != -1 && player.getOffHandStack().isEmpty()) {
            player.equipStack(EquipmentSlot.OFFHAND, player.getInventory().getStack(shieldSlot).copy());
            player.getInventory().setStack(shieldSlot, net.minecraft.item.ItemStack.EMPTY);
        }
    }

    public boolean isBlocking() { return blocking; }
}
