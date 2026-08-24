package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Slime Farm - Farm slimes in slime chunks. Works best at Y=40 or below.
 */
public class SlimeFarmModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;

    public SlimeFarmModule() {
        super("Slime Farm", "Auto-farm slimes in slime chunks", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max attack distance", 2, 8, 5));
        addSetting(ModuleSetting.toggle("killSmall", "Kill Small Slimes", "Attack small slimes too", false));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Slime Farm enabled"); killCount = 0; }
    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Slime Farm disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        List<LivingEntity> slimes = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof SlimeEntity slime && (getToggle("killSmall") || slime.getSize() > 1)
        );

        if (slimes.isEmpty()) return;

        LivingEntity target = slimes.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity s : slimes) {
            double d = player.squaredDistanceTo(s);
            if (d < closest) { closest = d; target = s; }
        }

        if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
        else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.attackEntity(player, target);
        }
        player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        killCount++;
        attackCooldown = 10;
    }
}
