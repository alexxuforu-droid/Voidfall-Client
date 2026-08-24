package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Enderman Farm - Farm endermen at the end. Uses a 1x2 hole strategy.
 */
public class EndermanFarmModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;

    public EndermanFarmModule() {
        super("Enderman Farm", "Auto-farm endermen in The End", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Stationary = stay in place, attack nearby. Mobile = approach endermen", new String[]{"Stationary", "Mobile"}, 0));
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Distance to attack endermen", 3, 8, 4));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
        addDependency(ModuleDependency.dimension("the_end", "Requires The End dimension"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Enderman Farm enabled"); killCount = 0; }

    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Enderman Farm disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        List<LivingEntity> endermen = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof EndermanEntity
        );

        if (endermen.isEmpty()) return;

        LivingEntity target = endermen.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity e : endermen) {
            double d = player.squaredDistanceTo(e);
            if (d < closest) { closest = d; target = e; }
        }

        if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
        else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);
        else if (inventory.hasItem(Items.IRON_SWORD)) inventory.swapToItem(Items.IRON_SWORD);

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.attackEntity(player, target);
        }
        player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        killCount++;
        attackCooldown = 12;
    }
}
