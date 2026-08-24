package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.util.math.Vec3d;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

import java.util.List;

public class MobGrinderModule extends Module {

    private PlayerController controller;
    private WorldScanner scanner;
    private InventoryManager inventory;

    private int killCount;
    private int xpGained;
    private int attackDelay;

    public MobGrinderModule() {
        super("Mob Grinder", "Auto-kill mobs in range and collect drops", ModuleCategory.COMBAT);
        controller = PlayerController.getInstance();
        scanner = WorldScanner.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        // Mode: Stationary = attack from where you stand (for mob farms), Moving = chase mobs
        addSetting(ModuleSetting.toggle("stationary", "Stationary Mode", "Don't move, just attack nearby mobs (for mob farms)", false));
        addSetting(ModuleSetting.number("killRange", "Attack Range", "Max distance to attack", 2, 8, 4));
        addSetting(ModuleSetting.number("scanRange", "Scan Range", "How far to scan for mobs", 4, 32, 16));
        addSetting(ModuleSetting.toggle("autoWeapon", "Auto Weapon", "Auto-equip best weapon", true));
        // Target priority (Phase 1.1)
        addSetting(ModuleSetting.dropdown("targetPriority", "Target Priority", "Which mob to attack first",
            new String[]{"Closest", "Strongest", "Weakest", "Lowest HP"}, 0));
        // Mob sorting (Phase 1.1): only kill specific mob types
        addSetting(ModuleSetting.dropdown("mobSort", "Mob Sorting", "Only kill certain mob types",
            new String[]{"All Hostile", "Monsters Only", "Passive Only"}, 0));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Mob Grinder enabled");
    }

    @Override
    public void onDisable() {
        if (killCount > 0) {
            com.voidclient.stats.Statistics.getInstance().addMobsKilled(killCount);
        }
        VoidClientMod.LOGGER.info("Mob Grinder disabled. Killed: " + killCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (attackDelay > 0) {
            attackDelay--;
            return;
        }

        int killRange = getNumber("killRange");
        int scanRange = getNumber("scanRange");
        boolean stationary = getToggle("stationary");

        // Auto-equip weapon
        if (getToggle("autoWeapon")) {
            if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
            else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);
        }

        // Find nearby hostiles
        List<MobEntity> mobs = player.getWorld().getEntitiesByClass(
            MobEntity.class,
            player.getBoundingBox().expand(scanRange),
            mob -> !mob.isRemoved() && matchesSortFilter(mob)
        );

        if (mobs.isEmpty()) return;

        // Select target using configured priority (Phase 1.1)
        TargetPriority.Mode priority = TargetPriority.Mode.fromLabel(getDropdown("targetPriority"));
        MobEntity closest = TargetPriority.select(mobs, player, priority);
        if (closest == null) return;
        double closestDist = player.squaredDistanceTo(closest);

        double killRangeSq = killRange * killRange;

        if (stationary) {
            // Stationary mode: only attack if mob is in range, don't move
            if (closestDist <= killRangeSq) {
                var client = net.minecraft.client.MinecraftClient.getInstance();
                if (client.interactionManager != null) {
                    client.interactionManager.attackEntity(player, closest);
                }
                player.swingHand(Hand.MAIN_HAND);
                killCount++;
                xpGained += 5;
                attackDelay = 8;
            }
        } else {
            // Moving mode: chase and attack
            if (closestDist > killRangeSq) {
                Vec3d mobPos = closest.getPos();
                controller.moveTo(new net.minecraft.util.math.Vec3d(mobPos.x, mobPos.y, mobPos.z));
            } else {
                controller.stop();
                var client = net.minecraft.client.MinecraftClient.getInstance();
                if (client.interactionManager != null) {
                    client.interactionManager.attackEntity(player, closest);
                }
                player.swingHand(Hand.MAIN_HAND);
                killCount++;
                xpGained += 5;
                attackDelay = 8;
            }
        }
    }

    public int getKillCount() { return killCount; }
    public int getXpGained() { return xpGained; }
    
    /** Mob sorting filter (Phase 1.1) */
    private boolean matchesSortFilter(MobEntity mob) {
        String mode = getDropdown("mobSort");
        return switch (mode) {
            case "Monsters Only" -> mob instanceof Monster;
            case "Passive Only" -> !(mob instanceof Monster);
            default -> true; // All
        };
    }
}
