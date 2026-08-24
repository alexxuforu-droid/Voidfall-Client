package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Mob Sweep - Optimized sword sweep attack for hitting multiple mobs at once.
 * Times attacks to maximize sweep damage.
 */
public class MobSweepModule extends Module {

    private InventoryManager inventory;
    private int killCount = 0;
    private int attackCooldown = 0;
    private int sweepCooldown = 0;

    public MobSweepModule() {
        super("Mob Sweep", "Time sword sweeps for maximum AOE damage", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("sweepRange", "Sweep Range", "Max distance to detect mobs", 3, 8, 5));
        addSetting(ModuleSetting.number("minMobs", "Min Mobs for Sweep", "Minimum mobs to trigger sweep attack", 2, 10, 3));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Mob Sweep enabled"); killCount = 0; }
    @Override
    public void onDisable() { VoidClientMod.LOGGER.info("Mob Sweep disabled. Kills: " + killCount); }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }
        if (sweepCooldown > 0) { sweepCooldown--; return; }

        // Find nearby hostiles
        List<LivingEntity> mobs = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("sweepRange")),
            e -> e.isAlive() && e instanceof Monster
        );

        if (mobs.isEmpty()) return;

        // Ensure sword is equipped
        if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
        else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);

        // Attack nearest mob
        LivingEntity target = mobs.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity m : mobs) {
            double d = player.squaredDistanceTo(m);
            if (d < closest) { closest = d; target = m; }
        }

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.attackEntity(player, target);
        }
        player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        killCount++;
        attackCooldown = 6; // ~0.3 seconds between attacks for sweep cooldown
        sweepCooldown = 6;
    }
}
