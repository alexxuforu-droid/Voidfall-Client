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

public class SafeWalkModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final PathFinder pathFinder = PathFinder.getInstance();

    private int safeWalkCooldown = 0;
    private int fallsPrevented = 0;
    private int edgesSneaked = 0;

    private boolean wasSneaking = false;

    public SafeWalkModule() {
        super("Safe Walk v2", "Prevent falling off edges by sneaking", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("enabled", "Enabled", "Toggle safe walk", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Safe walk mode",
            new String[]{"Sneak", "Stop", "Backtrack", "Pathfind"}, 0));
        addSetting(ModuleSetting.toggle("onlyWhenMoving", "Only When Moving", "Only prevent falls while moving", true));
        addSetting(ModuleSetting.toggle("sneakEdges", "Sneak at Edges", "Sneak when near block edges", true));
        addSetting(ModuleSetting.number("edgeDistance", "Edge Distance", "Blocks from edge to start sneaking", 0, 3, 1));
        addSetting(ModuleSetting.toggle("avoidLava", "Avoid Lava", "Prevent walking into lava", true));
        addSetting(ModuleSetting.toggle("avoidCactus", "Avoid Cactus", "Prevent walking into cactus", true));
        addSetting(ModuleSetting.toggle("avoidFire", "Avoid Fire", "Prevent walking into fire", true));
        addSetting(ModuleSetting.toggle("avoidSweetBerry", "Avoid Sweet Berry", "Prevent walking into sweet berry bushes", true));
        addSetting(ModuleSetting.toggle("multiplayer", "Multiplayer", "Work on servers (may cause desync)", false));
    }

    @Override
    protected void registerDependencies() {
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Safe Walk v2 enabled");
        fallsPrevented = 0;
        edgesSneaked = 0;
        wasSneaking = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Safe Walk v2 disabled. Falls prevented: " + fallsPrevented + ", Edges sneaked: " + edgesSneaked);
        var client = MinecraftClient.getInstance();
        if (client.player != null && wasSneaking) {
            client.player.setSneaking(false);
        }
    }

    @Override
    public void onTick() {
        var client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (!getToggle("enabled")) return;
        if (safeWalkCooldown > 0) { safeWalkCooldown--; return; }

        var p = client.player;

        if (getToggle("onlyWhenMoving") && p.input.movementForward == 0 && p.input.movementSideways == 0) {
            if (wasSneaking && !p.isSneaking()) {
                wasSneaking = false;
            }
            return;
        }

        boolean shouldSneak = false;
        boolean shouldStop = false;
        boolean shouldBacktrack = false;

        // Check for edges
        if (getToggle("sneakEdges")) {
            if (isNearEdge(p)) {
                shouldSneak = true;
                edgesSneaked++;
            }
        }

        // Check for dangerous blocks
        if (getToggle("avoidLava") && isInDanger(p, Blocks.LAVA)) {
            shouldSneak = true;
        }
        if (getToggle("avoidCactus") && isInDanger(p, Blocks.CACTUS)) {
            shouldSneak = true;
        }
        if (getToggle("avoidFire") && (isInDanger(p, Blocks.FIRE) || isInDanger(p, Blocks.SOUL_FIRE))) {
            shouldSneak = true;
        }
        if (getToggle("avoidSweetBerry") && isInDanger(p, Blocks.SWEET_BERRY_BUSH)) {
            shouldSneak = true;
        }

        String mode = getDropdown("mode");
        if (shouldSneak) {
            fallsPrevented++;
            switch (mode) {
                case "Sneak" -> {
                    if (!p.isSneaking()) {
                        p.setSneaking(true);
                        wasSneaking = true;
                    }
                }
                case "Stop" -> {
                    p.input.movementForward = 0;
                    p.input.movementSideways = 0;
                    if (!p.isSneaking()) {
                        p.setSneaking(true);
                        wasSneaking = true;
                    }
                }
                case "Backtrack" -> {
                    // Move backwards slightly
                    p.input.movementForward = -0.2f;
                    if (!p.isSneaking()) {
                        p.setSneaking(true);
                        wasSneaking = true;
                    }
                }
                case "Pathfind" -> {
                    // Request pathfind around
                    p.input.movementForward = 0;
                    p.input.movementSideways = 0;
                    // PathFinder would handle this
                }
            }
        } else if (wasSneaking && p.isSneaking()) {
            p.setSneaking(false);
            wasSneaking = false;
        }
    }

    private boolean isNearEdge(net.minecraft.client.network.ClientPlayerEntity p) {
        World world = p.getWorld();
        if (world == null) return false;

        BlockPos playerPos = p.getBlockPos();
        int edgeDist = getNumber("edgeDistance");

        // Check blocks around player at feet level
        for (int x = -edgeDist - 1; x <= edgeDist + 1; x++) {
            for (int z = -edgeDist - 1; z <= edgeDist + 1; z++) {
                BlockPos checkPos = playerPos.add(x, -1, z);
                BlockState state = world.getBlockState(checkPos);
                if (!state.isSolidBlock(world, checkPos) && !state.isOf(Blocks.WATER)) {
                    // Check if this is in the direction of movement
                    if (isInMovementDirection(p, x, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isInMovementDirection(net.minecraft.client.network.ClientPlayerEntity p, int x, int z) {
        if (p.input.movementForward == 0 && p.input.movementSideways == 0) return true;

        double moveYaw = Math.atan2(-p.input.movementSideways, p.input.movementForward);
        double blockYaw = Math.atan2(z, x);
        double diff = Math.abs(moveYaw - blockYaw);
        return diff < Math.PI / 2; // Within 90 degrees
    }

    private boolean isInDanger(net.minecraft.client.network.ClientPlayerEntity p, Block dangerousBlock) {
        World world = p.getWorld();
        if (world == null) return false;

        BlockPos playerPos = p.getBlockPos();

        // Check block at feet
        BlockState feetState = world.getBlockState(playerPos);
        if (feetState.isOf(dangerousBlock)) return true;

        // Check block in front
        float yaw = p.getYaw();
        double dx = -Math.sin(Math.toRadians(yaw));
        double dz = Math.cos(Math.toRadians(yaw));
        BlockPos frontPos = playerPos.add((int) Math.signum(dx), 0, (int) Math.signum(dz));
        BlockState frontState = world.getBlockState(frontPos);
        if (frontState.isOf(dangerousBlock)) return true;

        return false;
    }

    public int getFallsPrevented() { return fallsPrevented; }
    public int getEdgesSneaked() { return edgesSneaked; }
}