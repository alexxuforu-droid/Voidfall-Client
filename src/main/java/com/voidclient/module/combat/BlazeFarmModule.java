package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Blaze Farm - Finds blaze spawner, positions at safe distance, attacks blazes.
 */
public class BlazeFarmModule extends Module {

    private InventoryManager inventory;
    private PathFinder pathFinder;
    private BlockPos spawnerPos = null;
    private int killCount = 0;
    private int attackCooldown = 0;

    public BlazeFarmModule() {
        super("Blaze Farm", "Auto-farm blazes from spawner", ModuleCategory.COMBAT);
        inventory = InventoryManager.getInstance();
        pathFinder = PathFinder.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("stationary", "Stationary Mode", "Don't move, just attack from position (for blaze farms)", false));
        addSetting(ModuleSetting.number("searchRadius", "Spawner Search Radius", "How far to search", 8, 64, 32));
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max attack distance", 2, 8, 4));
        addSetting(ModuleSetting.toggle("collectRods", "Collect Rods", "Pick up blaze rods automatically", true));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
        addDependency(ModuleDependency.dimension("the_nether", "Requires Nether dimension"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Blaze Farm enabled");
        spawnerPos = null;
        searchForSpawner();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Blaze Farm disabled. Kills: " + killCount);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (attackCooldown > 0) { attackCooldown--; return; }

        if (spawnerPos == null) { searchForSpawner(); return; }

        // Check if spawner still exists
        if (!player.getWorld().getBlockState(spawnerPos).isOf(net.minecraft.block.Blocks.SPAWNER)) {
            spawnerPos = null;
            searchForSpawner();
            return;
        }

        // Position near spawner (skip if stationary)
        if (!getToggle("stationary")) {
            double dist = player.squaredDistanceTo(spawnerPos.getX() + 0.5, spawnerPos.getY(), spawnerPos.getZ() + 0.5);
            if (dist > getNumber("attackRange") * getNumber("attackRange")) {
                pathFinder.findPath(player.getBlockPos(), spawnerPos);
                return;
            }
        }

        // Find blazes and attack
        List<LivingEntity> blazes = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange") + 2),
            e -> e.isAlive() && e instanceof BlazeEntity
        );

        if (blazes.isEmpty()) return;

        LivingEntity target = blazes.get(0);
        double closest = player.squaredDistanceTo(target);
        for (LivingEntity b : blazes) {
            double d = player.squaredDistanceTo(b);
            if (d < closest) { closest = d; target = b; }
        }

        inventory.swapToItem(Items.NETHERITE_SWORD);
        if (!inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);
        if (!inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.IRON_SWORD);

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.attackEntity(player, target);
        }
        player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        killCount++;
        attackCooldown = 15;
    }

    private void searchForSpawner() {
        if (player == null) return;
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();
        for (int x = -sr; x <= sr; x++) {
            for (int y = -sr; y <= sr; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    if (player.getWorld().getBlockState(pos).isOf(net.minecraft.block.Blocks.SPAWNER)) {
                        spawnerPos = pos;
                        VoidClientMod.LOGGER.info("Found blaze spawner at " + pos);
                        return;
                    }
                }
            }
        }
    }
}
