package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

/**
 * Elytra Route Planner (Phase 2.5): Plan and fly routes with elytra.
 * - Waypoint-based routing
 * - Firework rocket management
 * - Auto-refuel from inventory/ender chest
 * - Height maintenance and terrain following
 */
public class ElytraRouteModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    
    private int state = 0; // 0=idle, 1=takeoff, 2=flying, 3=landing
    private int tickCooldown = 0;
    private int tickCounter = 0;
    private List<BlockPos> waypoints = new ArrayList<>();
    private int currentWaypoint = 0;
    private int rocketsUsed = 0;
    private int targetHeight = 100;

    public ElytraRouteModule() {
        super("Elytra Route", "Plan and fly routes with elytra + fireworks", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("targetHeight", "Target Height", "Flight height (Y level)", 60, 255, 120));
        addSetting(ModuleSetting.number("rocketInterval", "Rocket Interval", "Ticks between rockets", 20, 200, 60));
        addSetting(ModuleSetting.toggle("terrainFollow", "Terrain Follow", "Adjust height for mountains", true));
        addSetting(ModuleSetting.toggle("autoRefuel", "Auto Refuel", "Get rockets from ender chest when low", true));
        addSetting(ModuleSetting.number("minRockets", "Min Rockets", "Minimum rockets to keep", 8, 64, 16));
        addSetting(ModuleSetting.dropdown("rocketType", "Rocket Type", "Firework rocket type",
            new String[]{"Plain", "Flight Duration 1", "Flight Duration 2", "Flight Duration 3"}, 3));
    }

    @Override
    protected void registerDependencies() {
        // Needs elytra and firework rockets
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Elytra Route enabled");
        targetHeight = getNumber("targetHeight");
        
        // Use wand selection for waypoints
        var selection = com.voidclient.build.WandSelection.getInstance();
        if (selection.hasSelection()) {
            waypoints.add(selection.getMinCorner());
            waypoints.add(selection.getMaxCorner());
        } else {
            waypoints.add(player.getBlockPos());
        }
        
        state = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Elytra Route disabled. Rockets used: " + rocketsUsed);
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        if (!isWearingElytra()) {
            VoidClientMod.LOGGER.warn("Not wearing elytra!");
            disable();
            return;
        }
        
        tickCounter++;
        if (tickCooldown > 0) { tickCooldown--; return; }
        
        switch (state) {
            case 0 -> prepareTakeoff();
            case 1 -> takeoff();
            case 2 -> flyRoute();
            case 3 -> land();
        }
    }

    private boolean isWearingElytra() {
        return player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
    }

    private void prepareTakeoff() {
        if (waypoints.size() < 2) {
            VoidClientMod.LOGGER.warn("Need at least 2 waypoints!");
            disable();
            return;
        }
        
        // Check rockets
        if (!hasEnoughRockets()) {
            if (getToggle("autoRefuel")) {
                refuelRockets();
                return;
            } else {
                VoidClientMod.LOGGER.warn("Not enough rockets!");
                disable();
                return;
            }
        }
        
        state = 1; // Takeoff
    }

    private void takeoff() {
        // Jump and start gliding
        player.input.jumping = true;
        controller.setSprinting(true);
        
        // Gain altitude
        if (player.getY() < targetHeight - 10) {
            player.input.jumping = true;
        } else {
            state = 2; // Start flying
            currentWaypoint = 0;
            VoidClientMod.LOGGER.info("Elytra route started: " + waypoints.size() + " waypoints");
        }
    }

    private void flyRoute() {
        if (currentWaypoint >= waypoints.size()) {
            state = 3; // Land
            return;
        }
        
        BlockPos target = waypoints.get(currentWaypoint);
        Vec3d targetVec = Vec3d.ofCenter(target).add(0, targetHeight, 0);
        
        double dist = player.squaredDistanceTo(target.getX() + 0.5, targetHeight, target.getZ() + 0.5);
        
        if (dist < 100) { // Within 10 blocks
            currentWaypoint++;
            VoidClientMod.LOGGER.info("Waypoint " + currentWaypoint + "/" + waypoints.size() + " reached");
            return;
        }
        
        // Steer towards waypoint
        double dx = targetVec.x - player.getX();
        double dz = targetVec.z - player.getZ();
        double angle = Math.atan2(-dx, dz);
        
        player.setYaw((float) Math.toDegrees(angle));
        
        // Maintain height
        double dy = targetHeight - player.getY();
        if (Math.abs(dy) > 5) {
            player.setPitch((float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        }
        
        // Use rockets periodically
        if (tickCounter % getNumber("rocketInterval") == 0) {
            useRocket();
        }
        
        // Terrain following
        if (getToggle("terrainFollow")) {
            int groundY = player.getWorld().getTopY() - 1;
            if (player.getY() < groundY + 20) {
                targetHeight = groundY + 30;
            }
        }
        
        // Check rockets
        if (!hasEnoughRockets() && getToggle("autoRefuel")) {
            refuelRockets();
        }
    }

    private void land() {
        // Descend to ground
        if (player.isOnGround()) {
            controller.stop();
            disable();
            return;
        }
        
        // Aim down
        player.setPitch(90);
        player.input.jumping = false;
    }

    private boolean hasEnoughRockets() {
        return inventory.getItemCount(getRocketItem()) >= getNumber("minRockets");
    }

    private Item getRocketItem() {
        return switch (getDropdown("rocketType")) {
            case "Flight Duration 1" -> Items.FIREWORK_ROCKET;
            case "Flight Duration 2" -> Items.FIREWORK_ROCKET; // Same item, different NBT
            case "Flight Duration 3" -> Items.FIREWORK_ROCKET;
            default -> Items.FIREWORK_ROCKET;
        };
    }

    private void useRocket() {
        if (inventory.hasItem(Items.FIREWORK_ROCKET)) {
            inventory.swapToItem(Items.FIREWORK_ROCKET);
            var im = this.client.interactionManager;
            if (im != null) {
                im.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                rocketsUsed++;
            }
        }
    }

    private void refuelRockets() {
        // Enable storage modules to collect rockets
        var mgr = com.voidclient.module.ModuleManager.getInstance();
        mgr.enableModule("Withdraw");
        mgr.enableModule("Shulker Unload");
    }
}