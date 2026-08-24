package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Wither Skeleton Farm - Farm wither skeletons in nether fortresses.
 */
public class WitherSkelModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;

    public WitherSkelModule() {
        super("Wither Skeleton", "Auto-farm wither skeletons in nether fortresses", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max attack distance", 2, 6, 4));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword with Looting"));
        addDependency(ModuleDependency.dimension("the_nether", "Requires Nether dimension"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Wither Skeleton Farm enabled"); killCount = 0; }
    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Wither Skeleton Farm disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        List<LivingEntity> skeletons = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof WitherSkeletonEntity
        );

        if (skeletons.isEmpty()) return;

        LivingEntity target = skeletons.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity s : skeletons) {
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
        attackCooldown = 15;
    }
}
