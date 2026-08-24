package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.GuardianEntity;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Guardian Farm - Farm guardians near ocean monuments.
 */
public class GuardianFarmModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;

    public GuardianFarmModule() {
        super("Guardian Farm", "Auto-farm guardians near ocean monuments", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Stationary = stay in place and attack nearby. Mobile = approach guardians", new String[]{"Stationary", "Mobile"}, 0));
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max distance to attack", 4, 10, 6));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Guardian Farm enabled"); killCount = 0; }
    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Guardian Farm disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        List<LivingEntity> guardians = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof GuardianEntity
        );

        if (guardians.isEmpty()) return;

        LivingEntity target = guardians.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity g : guardians) {
            double d = player.squaredDistanceTo(g);
            if (d < closest) { closest = d; target = g; }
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
