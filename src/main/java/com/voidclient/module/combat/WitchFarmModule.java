package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Witch Farm - Farm witches from witch huts.
 */
public class WitchFarmModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;

    public WitchFarmModule() {
        super("Witch Farm", "Auto-farm witches from witch huts", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max distance", 3, 8, 5));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Witch Farm enabled"); killCount = 0; }
    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Witch Farm disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        List<LivingEntity> witches = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof WitchEntity
        );

        if (witches.isEmpty()) return;

        LivingEntity target = witches.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity w : witches) {
            double d = player.squaredDistanceTo(w);
            if (d < closest) { closest = d; target = w; }
        }

        if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
        else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.attackEntity(player, target);
        }
        player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        killCount++;
        attackCooldown = 15;
    }
}
