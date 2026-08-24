package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Spawner Farm - Finds mob spawners and camps near them, attacking mobs as they spawn.
 */
public class SpawnerFarmModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private BlockPos spawnerPos = null;
    private int killCount = 0;
    private int attackCooldown = 0;
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Stationary = stay in place and attack. Mobile = move to spawner and attack", new String[]{"Stationary", "Mobile"}, 0));
        addSetting(ModuleSetting.number("searchRadius", "Spawner Search Radius", "How far to search for spawners", 8, 64, 32));
        addSetting(ModuleSetting.number("attackRange", "Attack Range", "Max distance to attack mobs", 3, 12, 8));
        addSetting(ModuleSetting.toggle("autoWeapon", "Auto Weapon Swap", "Automatically equip best weapon", true));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.SWORD, "Requires a Sword in hotbar"));
    }

    public SpawnerFarmModule() {
        super("Spawner Farm", "Auto-kill mobs from spawners", ModuleCategory.COMBAT);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Spawner Farm enabled");
        spawnerPos = null;
        killCount = 0;
        searchForSpawner();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Spawner Farm disabled. Killed: " + killCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (attackCooldown > 0) { attackCooldown--; return; }

        String mode = getDropdown("mode");
        boolean stationary = mode.equals("Stationary");

        if (!stationary) {
            if (spawnerPos == null) {
                searchForSpawner();
                return;
            }

            if (!player.getWorld().getBlockState(spawnerPos).isOf(net.minecraft.block.Blocks.SPAWNER)) {
                spawnerPos = null;
                searchForSpawner();
                return;
            }

            double dist = player.squaredDistanceTo(spawnerPos.getX() + 0.5, spawnerPos.getY(), spawnerPos.getZ() + 0.5);
            if (dist > 25) {
                controller.moveTo(new net.minecraft.util.math.Vec3d(
                    spawnerPos.getX() + 0.5, spawnerPos.getY(), spawnerPos.getZ() + 0.5
                ));
                return;
            }
        }

        List<LivingEntity> mobs = player.getWorld().getEntitiesByClass(
            LivingEntity.class,
            player.getBoundingBox().expand(getNumber("attackRange")),
            e -> e.isAlive() && e instanceof Monster
        );

        if (mobs.isEmpty()) return;

        LivingEntity target = mobs.get(0);
        double closestDist = player.squaredDistanceTo(target);

        for (LivingEntity mob : mobs) {
            double d = player.squaredDistanceTo(mob);
            if (d < closestDist) {
                closestDist = d;
                target = mob;
            }
        }

        controller.attackEntity(target);
        attackCooldown = 5;

        // Auto-equip best weapon
        if (getToggle("autoWeapon") && (player.getMainHandStack().isEmpty() || player.getMainHandStack().getDamage() < 4)) {
            selectBestWeapon();
        }
    }

    private void searchForSpawner() {
        if (player == null) return;

        int sr = getNumber("searchRadius");
        BlockPos playerPos = player.getBlockPos();
        for (int x = -sr; x <= sr; x++) {
            for (int y = -sr; y <= sr; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (player.getWorld().getBlockState(pos).isOf(net.minecraft.block.Blocks.SPAWNER)) {
                        spawnerPos = pos;
                        VoidClientMod.LOGGER.info("Found spawner at " + pos);
                        return;
                    }
                }
            }
        }
    }

    private void selectBestWeapon() {
        if (inventory.hasItem(Items.NETHERITE_SWORD)) inventory.swapToItem(Items.NETHERITE_SWORD);
        else if (inventory.hasItem(Items.DIAMOND_SWORD)) inventory.swapToItem(Items.DIAMOND_SWORD);
        else if (inventory.hasItem(Items.IRON_SWORD)) inventory.swapToItem(Items.IRON_SWORD);
        else if (inventory.hasItem(Items.NETHERITE_AXE)) inventory.swapToItem(Items.NETHERITE_AXE);
        else if (inventory.hasItem(Items.DIAMOND_AXE)) inventory.swapToItem(Items.DIAMOND_AXE);
        else if (inventory.hasItem(Items.IRON_AXE)) inventory.swapToItem(Items.IRON_AXE);
    }

    public int getKillCount() { return killCount; }
}
