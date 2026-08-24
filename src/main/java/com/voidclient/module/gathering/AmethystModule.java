package com.voidclient.module.gathering;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Amethyst Gathering - Mine amethyst clusters and blocks from geodes.
 */
public class AmethystModule extends Module {

    private PlayerController controller;
    private int mineCount = 0;

    public AmethystModule() {
        super("Amethyst Gathering", "Auto-mine amethyst clusters from geodes", ModuleCategory.GATHERING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan", 4, 16, 8));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Amethyst Gathering enabled");
        mineCount = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Amethyst Gathering disabled. Mined: " + mineCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        World world = player.getWorld();
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();

        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (int x = -sr; x <= sr; x++) {
            for (int y = -sr; y <= sr; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    var state = world.getBlockState(pos);
                    if (state.isOf(Blocks.AMETHYST_CLUSTER) || state.isOf(Blocks.LARGE_AMETHYST_BUD) ||
                        state.isOf(Blocks.MEDIUM_AMETHYST_BUD) || state.isOf(Blocks.SMALL_AMETHYST_BUD)) {
                        double dist = player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                        if (dist < nearestDist) { nearestDist = dist; nearest = pos; }
                    }
                }
            }
        }

        if (nearest == null || nearestDist > 9) return;

        controller.lookAtBlock(nearest);
        boolean broke = controller.breakBlock(nearest);
        if (broke) { mineCount++; controller.setActionDelay(4); }
    }
}
