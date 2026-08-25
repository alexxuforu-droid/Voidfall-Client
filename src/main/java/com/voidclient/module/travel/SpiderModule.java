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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public class SpiderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();

    private int spiderCooldown = 0;
    private int wallsClimbed = 0;

    private BlockPos targetPos;
    private boolean climbing = false;
    private int climbStage = 0; // 0=approach, 1=climb, 2=top
    private BlockPos climbStartPos;
    private int climbTicks = 0;

    public SpiderModule() {
        super("Spider", "Climb walls like a spider", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle spider climb", false));
        addSetting(ModuleSetting.number("maxHeight", "Max Height", "Maximum climb height", 10, 256, 64));
        addSetting(ModuleSetting.number("climbSpeed", "Climb Speed", "Ticks per block climbed", 2, 20, 5));
        addSetting(ModuleSetting.toggle("autoDetach", "Auto Detach", "Detach at top of wall", true));
        addSetting(ModuleSetting.toggle("sneakOnWall", "Sneak on Wall", "Hold sneak while climbing", true));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Climbing mode",
            new String[]{"Standard", "Silent", "Fast"}, 0));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Spider enabled");
        wallsClimbed = 0;
        climbing = false;
        climbStage = 0;
        climbStartPos = null;
        climbTicks = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Spider disabled. Walls climbed: " + wallsClimbed);
        controller.stop();
        pathFinder.stopPathing();
        var client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.input.movementForward = 0;
            client.player.input.movementSideways = 0;
            client.player.setSneaking(false);
        }
        climbing = false;
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (spiderCooldown > 0) { spiderCooldown--; return; }

        var p = client.player;

        if (!climbing) {
            // Check if we're against a wall and trying to move forward
            if (isAgainstWall(p) && p.input.movementForward > 0) {
                startClimbing(p);
            }
            return;
        }

        performClimb(p);
    }

    private boolean isAgainstWall(net.minecraft.client.network.ClientPlayerEntity p) {
        World world = p.getWorld();
        if (world == null) return false;

        // Check block in front at feet and head level
        float yaw = p.getYaw();
        double dx = -Math.sin(Math.toRadians(yaw));
        double dz = Math.cos(Math.toRadians(yaw));

        BlockPos feetPos = p.getBlockPos().add((int) Math.signum(dx), 0, (int) Math.signum(dz));
        BlockPos headPos = p.getBlockPos().add((int) Math.signum(dx), 1, (int) Math.signum(dz));

        BlockState feetState = world.getBlockState(feetPos);
        BlockState headState = world.getBlockState(headPos);

        return feetState.isSolidBlock(world, feetPos) || headState.isSolidBlock(world, headPos);
    }

    private void startClimbing(net.minecraft.client.network.ClientPlayerEntity p) {
        climbing = true;
        climbStage = 0;
        climbStartPos = p.getBlockPos();
        climbTicks = 0;
        wallsClimbed++;
        VoidClientMod.LOGGER.info("Started climbing at " + climbStartPos);
    }

    private void performClimb(net.minecraft.client.network.ClientPlayerEntity p) {
        World world = p.getWorld();
        if (world == null) return;

        int speed = getNumber("climbSpeed");
        int maxHeight = getNumber("maxHeight");

        if (climbStage == 0) {
            // Approach wall
            float yaw = p.getYaw();
            double dx = -Math.sin(Math.toRadians(yaw));
            double dz = Math.cos(Math.toRadians(yaw));

            BlockPos frontPos = p.getBlockPos().add((int) Math.signum(dx), 0, (int) Math.signum(dz));
            BlockState frontState = world.getBlockState(frontPos);

            if (!frontState.isSolidBlock(world, frontPos)) {
                // Gap found, move forward
                p.input.movementForward = 1.0f;
                return;
            }

            // Wall confirmed, start climbing
            climbStage = 1;
            climbTicks = 0;
        } else if (climbStage == 1) {
            // Climbing up
            if (climbTicks >= speed) {
                // Move up one block
                double targetY = p.getY() + 1;

                if (targetY - climbStartPos.getY() >= maxHeight) {
                    climbStage = 2;
                    return;
                }

                // Check if space above is free
                BlockPos abovePos = p.getBlockPos().up();
                BlockState aboveState = world.getBlockState(abovePos);
                if (aboveState.isSolidBlock(world, abovePos)) {
                    // Blocked
                    climbStage = 2;
                    return;
                }

                // Use jump to climb
                p.input.jumping = true;
                p.input.movementForward = 0.5f;
                climbTicks = 0;
            } else {
                p.input.movementForward = 0.2f;
                if (getToggle("sneakOnWall")) {
                    p.setSneaking(true);
                }
                climbTicks++;
            }
        } else if (climbStage == 2) {
            // At top - detach
            p.input.jumping = false;
            p.input.movementForward = 0;
            p.setSneaking(false);

            if (getToggle("autoDetach")) {
                climbing = false;
                climbStage = 0;
                spiderCooldown = 20;
            }
        }
    }

    public boolean isClimbing() { return climbing; }
    public int getWallsClimbed() { return wallsClimbed; }
    public int getClimbStage() { return climbStage; }
}