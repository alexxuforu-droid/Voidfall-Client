package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class BoatFlyModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();

    private int flyCooldown = 0;
    private int distanceTraveled = 0;

    private BlockPos targetPos;
    private boolean flying = false;
    private boolean inBoat = false;
    private Vec3d lastPos;
    private int mountCooldown = 0;

    public BoatFlyModule() {
        super("Boat Fly", "Fly using boat glitch/exploit", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle boat fly", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Boat fly method",
            new String[]{"Standard", "Elytra+Boat", "Ice Boat"}, 0));
        addSetting(ModuleSetting.number("speed", "Speed", "Flight speed multiplier", 1, 10, 3));
        addSetting(ModuleSetting.number("altitude", "Altitude", "Target Y level", 60, 255, 100));
        addSetting(ModuleSetting.toggle("autoMount", "Auto Mount", "Automatically enter boat", true));
        addSetting(ModuleSetting.toggle("avoidObstacles", "Avoid Obstacles", "Pathfind around obstacles", true));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Boat Fly enabled");
        distanceTraveled = 0;
        flying = false;
        inBoat = false;
        lastPos = null;
        mountCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Boat Fly disabled. Distance: " + distanceTraveled);
        controller.stop();
        pathFinder.stopPathing();
        exitBoat();
        flying = false;
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (flyCooldown > 0) { flyCooldown--; return; }

        var p = client.player;

        // Track distance
        if (lastPos != null) {
            distanceTraveled += (int) p.getPos().distanceTo(lastPos);
        }
        lastPos = p.getPos();

        // Check if in boat
        inBoat = p.getVehicle() instanceof BoatEntity;

        if (!inBoat) {
            if (getToggle("autoMount") && mountCooldown <= 0) {
                findAndMountBoat(p);
            }
            if (mountCooldown > 0) mountCooldown--;
            return;
        }

        BoatEntity boat = (BoatEntity) p.getVehicle();

        if (targetPos != null) {
            flyToTarget(boat, p);
        }
    }

    private void findAndMountBoat(net.minecraft.client.network.ClientPlayerEntity p) {
        // Look for nearby boat
        var world = p.getWorld();
        if (world == null) return;
        
        // Use getEntitiesByType to find boats
        for (Entity entity : world.getEntitiesByType(EntityType.BOAT, p.getBoundingBox().expand(10), e -> true)) {
            if (entity instanceof BoatEntity boat) {
                double dist = p.squaredDistanceTo(boat);
                if (dist < 25) { // Within 5 blocks
                    controller.lookAtBlock(boat.getBlockPos());
                    controller.interactEntity(boat);
                    mountCooldown = 20;
                    return;
                }
            }
        }
    }

    private void flyToTarget(BoatEntity boat, net.minecraft.client.network.ClientPlayerEntity p) {
        Vec3d targetVec = Vec3d.ofCenter(targetPos);
        Vec3d currentPos = boat.getPos();
        double dx = targetVec.x - currentPos.x;
        double dy = targetVec.y - currentPos.y;
        double dz = targetVec.z - currentPos.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (distance < 3) {
            // Reached target
            flying = false;
            targetPos = null;
            exitBoat();
            flyCooldown = 100;
            return;
        }

        flying = true;

        // Look at target
        controller.lookAtBlock(targetPos);

        // Boat fly logic - exploit boat physics for flight
        String mode = getDropdown("mode");
        double speed = getNumber("speed");
        double targetY = getNumber("altitude");

        switch (mode) {
            case "Standard" -> {
                // Standard boat fly - use momentum
                double currentY = boat.getY();
                if (currentY < targetY) {
                    // Ascend
                    boat.setVelocity(boat.getVelocity().add(0, 0.1 * speed, 0));
                } else if (currentY > targetY + 2) {
                    // Descend
                    boat.setVelocity(boat.getVelocity().add(0, -0.05 * speed, 0));
                }

                // Forward momentum
                float yaw = boat.getYaw();
                double vx = -Math.sin(Math.toRadians(yaw)) * 0.2 * speed;
                double vz = Math.cos(Math.toRadians(yaw)) * 0.2 * speed;
                boat.setVelocity(boat.getVelocity().add(vx, 0, vz));
            }
            case "Elytra+Boat" -> {
                // Combine with elytra if available
                // Similar to standard but with elytra boost
            }
            case "Ice Boat" -> {
                // Ice boat - faster on ice
                boat.setVelocity(boat.getVelocity().multiply(1.05));
            }
        }
    }

    private void exitBoat() {
        var client = MinecraftClient.getInstance();
        if (client.player != null && client.player.getVehicle() != null) {
            client.player.stopRiding();
        }
    }

    public void setTarget(BlockPos pos) {
        this.targetPos = pos;
        this.flying = true;
    }

    public boolean isFlying() { return flying; }
    public boolean isInBoat() { return inBoat; }
    public int getDistanceTraveled() { return distanceTraveled; }
    public BlockPos getTarget() { return targetPos; }
}