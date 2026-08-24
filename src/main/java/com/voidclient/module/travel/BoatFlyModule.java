package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Boat Fly - Lets you fly while riding a boat.
 * Hold space to ascend, sneak to descend. WASD to move.
 * The boat glides through the air at configurable speed.
 */
public class BoatFlyModule extends Module {

    private double flySpeed = 1.0;
    private double ascendSpeed = 0.5;
    private double descendSpeed = 0.5;
    private boolean wasInBoat = false;

    public BoatFlyModule() {
        super("Boat Fly", "Fly while riding a boat", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("flySpeed", "Fly Speed", "Horizontal speed (blocks/tick)", 1, 10, 3));
        addSetting(ModuleSetting.number("ascendSpeed", "Ascend Speed", "Speed going up", 1, 10, 3));
        addSetting(ModuleSetting.number("descendSpeed", "Descend Speed", "Speed going down", 1, 10, 3));
        addSetting(ModuleSetting.toggle("noGravity", "No Gravity", "Remove boat gravity while flying", true));
        addSetting(ModuleSetting.toggle("noFall", "No Fall Damage", "Cancel fall damage on boat", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Boat Fly enabled");
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Boat Fly disabled");
        // Reset boat velocity when disabling
        if (player != null && player.getVehicle() instanceof BoatEntity boat) {
            boat.setVelocity(Vec3d.ZERO);
        }
    }

    @Override
    public void onTick() {
        if (player == null) return;

        Entity vehicle = player.getVehicle();
        if (!(vehicle instanceof BoatEntity boat)) {
            wasInBoat = false;
            return;
        }

        wasInBoat = true;
        flySpeed = getNumber("flySpeed") * 0.2;
        ascendSpeed = getNumber("ascendSpeed") * 0.2;
        descendSpeed = getNumber("descendSpeed") * 0.2;

        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();

        // Calculate movement direction
        double motionX = 0;
        double motionY = 0;
        double motionZ = 0;

        // Get player's look direction for movement
        float yaw = player.getYaw();
        double cos = Math.cos(Math.toRadians(yaw + 90));
        double sin = Math.sin(Math.toRadians(yaw + 90));

        // Forward/Back
        if (mc.options.forwardKey.isPressed()) {
            motionX += sin * flySpeed;
            motionZ -= cos * flySpeed;
        }
        if (mc.options.backKey.isPressed()) {
            motionX -= sin * flySpeed;
            motionZ += cos * flySpeed;
        }

        // Left/Right (strafe)
        double cos90 = Math.cos(Math.toRadians(yaw));
        double sin90 = Math.sin(Math.toRadians(yaw));

        if (mc.options.leftKey.isPressed()) {
            motionX -= cos90 * flySpeed;
            motionZ -= sin90 * flySpeed;
        }
        if (mc.options.rightKey.isPressed()) {
            motionX += cos90 * flySpeed;
            motionZ += sin90 * flySpeed;
        }

        // Ascend (space)
        if (mc.options.jumpKey.isPressed()) {
            motionY += ascendSpeed;
        }

        // Descend (shift)
        if (mc.options.sneakKey.isPressed()) {
            motionY -= descendSpeed;
        }

        // Apply velocity to boat
        if (getToggle("noGravity")) {
            boat.setNoGravity(true);
        } else {
            boat.setNoGravity(false);
        }

        // Override boat velocity with our fly velocity
        if (motionX != 0 || motionY != 0 || motionZ != 0) {
            boat.setVelocity(motionX, motionY, motionZ);
            boat.velocityModified = true;
        } else {
            // Hover when no keys pressed
            if (getToggle("noGravity")) {
                boat.setVelocity(0, 0, 0);
                boat.velocityModified = true;
            }
        }
    }
}
