package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PathFinder;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import com.voidclient.safety.SafetySystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Safe Spot - When danger is detected, finds the nearest safe location and navigates there.
 * Safe = solid block to stand on, no hazards nearby, enclosed from mobs.
 */
public class SafeSpotModule extends Module {

    private PathFinder pathFinder;
    private PlayerController controller;
    private boolean seekingSafety = false;
    private int seekCooldown = 0;

    public SafeSpotModule() {
        super("Safe Spot", "Find safe location when in danger", ModuleCategory.SAFETY);
        pathFinder = PathFinder.getInstance();
        controller = PlayerController.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to search for safe spots", 4, 32, 16));
        addSetting(ModuleSetting.number("enclosedBlocks", "Min Enclosed Blocks", "Minimum solid blocks around for a spot to be safe", 1, 6, 3));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Safe Spot enabled");
        seekingSafety = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Safe Spot disabled");
        pathFinder.stopPathing();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (seekCooldown > 0) { seekCooldown--; return; }

        SafetySystem safety = VoidClientMod.getInstance().getSafetySystem();
        SafetySystem.HazardLevel level = safety.getCurrentHazardLevel();

        if (level == SafetySystem.HazardLevel.SAFE || level == SafetySystem.HazardLevel.LOW) {
            seekingSafety = false;
            return;
        }

        if (!seekingSafety) {
            BlockPos safeSpot = findNearestSafeSpot();
            if (safeSpot != null) {
                pathFinder.findPath(player.getBlockPos(), safeSpot);
                seekingSafety = true;
                VoidClientMod.LOGGER.info("Moving to safe spot at " + safeSpot.getX() + "," + safeSpot.getY() + "," + safeSpot.getZ());
            }
        }

        if (seekingSafety && !pathFinder.isPathing()) {
            seekCooldown = 40;
            seekingSafety = false;
        }
    }

    private BlockPos findNearestSafeSpot() {
        if (player == null) return null;

        World world = player.getWorld();
        BlockPos playerPos = player.getBlockPos();
        BlockPos bestSpot = null;
        double bestDist = Double.MAX_VALUE;

        int sr = getNumber("searchRadius");
        for (int x = -sr; x <= sr; x++) {
            for (int y = -sr; y <= sr; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (isSafeSpot(world, pos)) {
                        double dist = player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                        if (dist < bestDist) {
                            bestDist = dist;
                            bestSpot = pos;
                        }
                    }
                }
            }
        }
        return bestSpot;
    }

    private boolean isSafeSpot(World world, BlockPos pos) {
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);
        if (!belowState.isSolidBlock(world, below)) return false;
        if (!world.getBlockState(pos).isAir()) return false;
        if (!world.getBlockState(pos.up()).isAir()) return false;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockState state = world.getBlockState(pos.add(dx, dy, dz));
                    if (state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE) ||
                        state.isOf(Blocks.CACTUS) || state.isOf(Blocks.MAGMA_BLOCK)) {
                        return false;
                    }
                }
            }
        }

        int solidCount = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (world.getBlockState(pos.add(dx, 0, dz)).isSolidBlock(world, pos.add(dx, 0, dz))) solidCount++;
            }
        }
        return solidCount >= 3;
    }
}
