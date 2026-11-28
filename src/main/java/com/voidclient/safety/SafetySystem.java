package com.voidclient.safety;

import com.voidclient.VoidClientMod;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import java.util.List;

public class SafetySystem {
    
    private static final int SCAN_RADIUS = 5;
    private static final int MOB_SCAN_RADIUS = 16;
    private static final float DANGER_HEALTH_THRESHOLD = 0.2f;
    
    private HazardLevel currentHazardLevel = HazardLevel.SAFE;
    private BlockPos lastSafePosition;
    private int tickCounter = 0;
    
    public enum HazardLevel {
        SAFE, LOW, MEDIUM, HIGH, CRITICAL
    }
    
    public enum HazardType {
        NONE, LAVA, FIRE, CACTUS, BERRY_BUSH, MAGMA_BLOCK, FALL, WATER,
        HOSTILE_MOB, WARDEN, CREEPER, LOW_HEALTH, POISON, DROWNING, WITHER
    }
    
    public void tick() {
        tickCounter++;
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return;
        PlayerEntity player = mc.player;
        if (player.getWorld() == null) return;
        if (tickCounter % 2 != 0) return;
        
        HazardType hazard = detectHazards(player);
        
        if (hazard != HazardType.NONE) {
            handleHazard(player, hazard);
        }
        
        if (currentHazardLevel == HazardLevel.SAFE) {
            lastSafePosition = player.getBlockPos();
        }
    }
    
    private HazardType detectHazards(PlayerEntity player) {
        if (player == null) return HazardType.NONE;
        World world = player.getWorld();
        if (world == null) return HazardType.NONE;
        BlockPos playerPos = player.getBlockPos();
        if (playerPos == null) return HazardType.NONE;
        
        if (player.getHealth() / player.getMaxHealth() < DANGER_HEALTH_THRESHOLD) {
            return HazardType.LOW_HEALTH;
        }
        
        // Check for dangerous potion effects
        for (var effect : player.getStatusEffects()) {
            var statusEffect = effect.getEffectType();
            if (statusEffect == net.minecraft.registry.Registries.STATUS_EFFECT.get(
                net.minecraft.util.Identifier.of("minecraft:poison"))) {
                currentHazardLevel = HazardLevel.MEDIUM;
                return HazardType.POISON;
            }
            if (statusEffect == net.minecraft.registry.Registries.STATUS_EFFECT.get(
                net.minecraft.util.Identifier.of("minecraft:wither"))) {
                currentHazardLevel = HazardLevel.HIGH;
                return HazardType.WITHER;
            }
        }
        
        // Check for drowning (submerged and low air)
        if (player.isSubmergedIn(net.minecraft.registry.tag.FluidTags.WATER) && player.getAir() < 5) {
            currentHazardLevel = HazardLevel.HIGH;
            return HazardType.DROWNING;
        }
        
        for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++) {
                    BlockPos checkPos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(checkPos);
                    
                    if (state.isOf(Blocks.LAVA)) {
                        currentHazardLevel = HazardLevel.CRITICAL;
                        return HazardType.LAVA;
                    }
                    if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)) {
                        currentHazardLevel = HazardLevel.HIGH;
                        return HazardType.FIRE;
                    }
                    if (state.isOf(Blocks.CACTUS)) {
                        currentHazardLevel = HazardLevel.MEDIUM;
                        return HazardType.CACTUS;
                    }
                    if (state.isOf(Blocks.SWEET_BERRY_BUSH)) {
                        currentHazardLevel = HazardLevel.MEDIUM;
                        return HazardType.BERRY_BUSH;
                    }
                    if (state.isOf(Blocks.MAGMA_BLOCK)) {
                        currentHazardLevel = HazardLevel.LOW;
                        return HazardType.MAGMA_BLOCK;
                    }
                }
            }
        }
        
        if (hasFallRisk(player, world, playerPos)) {
            currentHazardLevel = HazardLevel.HIGH;
            return HazardType.FALL;
        }
        
        HazardType mobHazard = detectHostileMobs(player);
        if (mobHazard != HazardType.NONE) {
            return mobHazard;
        }
        
        currentHazardLevel = HazardLevel.SAFE;
        return HazardType.NONE;
    }
    
    private boolean hasFallRisk(PlayerEntity player, World world, BlockPos pos) {
        for (int y = 1; y <= 4; y++) {
            BlockPos below = pos.down(y);
            if (!world.getBlockState(below).isSolidBlock(world, below)) {
                for (int wy = y + 1; wy <= y + 10; wy++) {
                    BlockPos waterCheck = pos.down(wy);
                    if (world.getBlockState(waterCheck).isOf(Blocks.WATER)) {
                        return false;
                    }
                }
                return true;
            }
        }
        return false;
    }
    
    private HazardType detectHostileMobs(PlayerEntity player) {
        World world = player.getWorld();
        
        // Use getEntitiesByClass instead of getEntities
        List<MobEntity> mobs = world.getEntitiesByClass(
            MobEntity.class,
            player.getBoundingBox().expand(MOB_SCAN_RADIUS),
            mob -> mob.isAlive() && mob instanceof Monster
        );
        
        for (MobEntity mob : mobs) {
            double distance = player.squaredDistanceTo(mob);
            
            if (mob instanceof WardenEntity && distance < 30 * 30) {
                currentHazardLevel = HazardLevel.CRITICAL;
                return HazardType.WARDEN;
            }
            
            if (mob instanceof CreeperEntity && distance < 8 * 8) {
                currentHazardLevel = HazardLevel.HIGH;
                return HazardType.CREEPER;
            }
            
            if (mob instanceof Monster && distance < 10 * 10) {
                currentHazardLevel = HazardLevel.MEDIUM;
                return HazardType.HOSTILE_MOB;
            }
        }
        
        return HazardType.NONE;
    }
    
    private void handleHazard(PlayerEntity player, HazardType hazard) {
        switch (hazard) {
            case LAVA -> handleLava(player);
            case FIRE -> moveAwayFromDanger(player);
            case CACTUS, BERRY_BUSH, MAGMA_BLOCK -> moveAwayFromDanger(player);
            case FALL -> {
            if (currentHazardLevel == HazardLevel.SAFE) {
                VoidClientMod.LOGGER.warn("Fall detected!");
            }
        }
            case HOSTILE_MOB, CREEPER, WARDEN -> moveAwayFromDanger(player);
            case POISON -> VoidClientMod.LOGGER.warn("Poison detected!");
            case DROWNING -> {
                VoidClientMod.LOGGER.warn("DROWNING! Surfacing...");
                if (player instanceof net.minecraft.client.network.ClientPlayerEntity cpe) {
                    cpe.input.jumping = true;
                }
            }
            case WITHER -> VoidClientMod.LOGGER.warn("Wither effect detected!");
            case LOW_HEALTH -> {
                // 5.1.0 VOIDFORGE: the stopAll() path is DEAD — it fired
                // exactly when the player needed modules most (see the
                // audit). CombatGuard handles low HP by ENGAGING the combat
                // set; this handler only reports.
                VoidClientMod.LOGGER.warn("LOW HEALTH — CombatGuard owns this now (nothing is disabled).");
            }
            default -> {}
        }
    }
    
    private void handleLava(PlayerEntity player) {
        VoidClientMod.LOGGER.warn("LAVA DETECTED!");
        moveAwayFromDanger(player);
    }
    
    private void moveAwayFromDanger(PlayerEntity player) {
        player.setSprinting(false);
        
        // Find the direction away from the nearest hazard
        double hx = 0, hz = 0;
        net.minecraft.util.math.BlockPos playerPos = player.getBlockPos();
        World world = player.getWorld();
        
        for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++) {
                    BlockPos checkPos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(checkPos);
                    
                    if (state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || 
                        state.isOf(Blocks.SOUL_FIRE) || state.isOf(Blocks.CACTUS) ||
                        state.isOf(Blocks.SWEET_BERRY_BUSH) || state.isOf(Blocks.MAGMA_BLOCK)) {
                        double dist = player.squaredDistanceTo(checkPos.getX() + 0.5, checkPos.getY(), checkPos.getZ() + 0.5);
                        if (dist > 0.1 && dist < SCAN_RADIUS * SCAN_RADIUS) {
                            hx += (player.getX() - (checkPos.getX() + 0.5)) / dist;
                            hz += (player.getZ() - (checkPos.getZ() + 0.5)) / dist;
                        }
                    }
                }
            }
        }
        
        double len = Math.sqrt(hx * hx + hz * hz);
        if (len > 0.01 && player instanceof net.minecraft.client.network.ClientPlayerEntity cpe) {
            cpe.input.movementForward = (float) (hz / len);
            cpe.input.movementSideways = (float) -(hx / len);
            cpe.input.jumping = true;
        }
    }
    
    public boolean isSafe(BlockPos pos) {
        PlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (player == null) return false;
        
        World world = player.getWorld();
        BlockState state = world.getBlockState(pos);
        
        if (state.isOf(Blocks.LAVA)) return false;
        if (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)) return false;
        if (state.isOf(Blocks.CACTUS)) return false;
        if (state.isOf(Blocks.SWEET_BERRY_BUSH)) return false;
        
        if (!state.isSolidBlock(world, pos)) {
            BlockPos below = pos.down();
            if (!world.getBlockState(below).isSolidBlock(world, below)) {
                return false;
            }
        }
        
        return true;
    }
    
    public HazardLevel getCurrentHazardLevel() {
        return currentHazardLevel;
    }
    
    public BlockPos getLastSafePosition() {
        return lastSafePosition;
    }
}
