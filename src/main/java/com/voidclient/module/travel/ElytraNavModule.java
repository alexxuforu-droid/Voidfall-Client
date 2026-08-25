package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class ElytraNavModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();

    private int navCooldown = 0;
    private int rocketsUsed = 0;
    private int distanceTraveled = 0;

    private BlockPos targetPos;
    private boolean navigating = false;
    private boolean flying = false;
    private int rocketCooldown = 0;
    private int takeoffTicks = 0;
    private Vec3d lastPos;

    public ElytraNavModule() {
        super("Elytra Nav v2", "Automated elytra navigation to waypoints", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle elytra nav", false));
        addSetting(ModuleSetting.number("rocketInterval", "Rocket Interval", "Ticks between rocket uses", 5, 40, 10));
        addSetting(ModuleSetting.toggle("autoTakeoff", "Auto Takeoff", "Automatically start flying", true));
        addSetting(ModuleSetting.toggle("autoEquip", "Auto Equip", "Automatically equip elytra/rockets", true));
        addSetting(ModuleSetting.number("minAltitude", "Min Altitude", "Minimum Y level to maintain", 60, 255, 100));
        addSetting(ModuleSetting.number("maxAltitude", "Max Altitude", "Maximum Y level", 100, 320, 200));
        addSetting(ModuleSetting.toggle("avoidObstacles", "Avoid Obstacles", "Pathfind around obstacles", true));
        addSetting(ModuleSetting.toggle("landAtTarget", "Land at Target", "Land when reaching target", true));
        addSetting(ModuleSetting.dropdown("targetMode", "Target Mode", "How to set target",
            new String[]{"Waypoint", "BlockPos", "Player"}, 0));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Elytra Nav v2 enabled");
        rocketsUsed = 0;
        distanceTraveled = 0;
        navigating = false;
        flying = false;
        rocketCooldown = 0;
        takeoffTicks = 0;
        lastPos = null;

        if (player != null) {
            lastPos = player.getPos();
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Elytra Nav v2 disabled. Rockets: " + rocketsUsed + ", Distance: " + distanceTraveled);
        controller.stop();
        pathFinder.stopPathing();
        if (player != null) {
            player.input.jumping = false;
            player.input.movementForward = 0;
            player.input.movementSideways = 0;
        }
        navigating = false;
        flying = false;
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (navCooldown > 0) { navCooldown--; return; }

        var p = client.player;

        // Track distance
        if (lastPos != null) {
            distanceTraveled += (int) p.getPos().distanceTo(lastPos);
        }
        lastPos = p.getPos();

        // Check elytra
        if (p.getEquippedStack(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) {
            if (getToggle("autoEquip") && inventory.hasItem(Items.ELYTRA)) {
                inventory.swapToItem(Items.ELYTRA);
            }
            return;
        }

        if (rocketCooldown > 0) { rocketCooldown--; }

        // If we have a target, navigate to it
        if (targetPos != null && navigating) {
            navigateToTarget(p);
        } else if (!navigating && getToggle("autoTakeoff") && p.isOnGround()) {
            // Auto takeoff
            attemptTakeoff(p);
        }
    }

    private void navigateToTarget(net.minecraft.client.network.ClientPlayerEntity p) {
        if (!p.isFallFlying()) {
            if (p.isOnGround()) {
                // Need to take off
                attemptTakeoff(p);
            }
            return;
        }

        flying = true;
        p.input.jumping = false;

        // Calculate direction to target
        Vec3d targetVec = Vec3d.ofCenter(targetPos);
        Vec3d currentPos = p.getPos();
        double dx = targetVec.x - currentPos.x;
        double dy = targetVec.y - currentPos.y;
        double dz = targetVec.z - currentPos.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (distance < 5 && getToggle("landAtTarget")) {
            // Reached target - land
            land(p);
            return;
        }

        // Look at target
        controller.lookAtBlock(targetPos);

        // Adjust altitude
        double currentY = p.getY();
        double minY = getNumber("minAltitude");
        double maxY = getNumber("maxAltitude");

        if (currentY < minY) {
            // Ascend - use rocket
            useRocketIfNeeded(p);
            p.input.movementForward = 0.5f;
        } else if (currentY > maxY) {
            // Descend
            p.input.movementForward = 0.5f;
            p.setPitch(30); // Look down slightly
        } else {
            // Level flight
            p.input.movementForward = 1.0f;
        }

        // Use rocket for speed
        if (rocketCooldown <= 0 && inventory.hasItem(Items.FIREWORK_ROCKET)) {
            if (p.getVelocity().y < 0 || p.getPitch() > 0) {
                useRocket(p);
            }
        }
    }

    private void attemptTakeoff(net.minecraft.client.network.ClientPlayerEntity p) {
        if (takeoffTicks < 20) {
            p.input.jumping = true;
            takeoffTicks++;
        } else {
            p.input.jumping = false;
            takeoffTicks = 0;
            if (p.isFallFlying()) {
                navigating = true;
            }
        }
    }

    private void useRocketIfNeeded(net.minecraft.client.network.ClientPlayerEntity p) {
        if (rocketCooldown <= 0 && inventory.hasItem(Items.FIREWORK_ROCKET)) {
            useRocket(p);
        }
    }

    private void useRocket(net.minecraft.client.network.ClientPlayerEntity p) {
        if (inventory.swapToItem(Items.FIREWORK_ROCKET)) {
            client.interactionManager.interactItem(p, Hand.MAIN_HAND);
            rocketCooldown = getNumber("rocketInterval");
            rocketsUsed++;
        }
    }

    private void land(net.minecraft.client.network.ClientPlayerEntity p) {
        p.input.movementForward = 0;
        p.input.movementSideways = 0;
        p.setPitch(-10); // Look slightly up for landing

        if (p.isOnGround()) {
            navigating = false;
            flying = false;
            targetPos = null;
            navCooldown = 100;
        }
    }

    public void setTarget(BlockPos pos) {
        this.targetPos = pos;
        this.navigating = true;
    }

    public boolean isNavigating() { return navigating; }
    public boolean isFlying() { return flying; }
    public int getRocketsUsed() { return rocketsUsed; }
    public int getDistanceTraveled() { return distanceTraveled; }
    public BlockPos getTarget() { return targetPos; }
}