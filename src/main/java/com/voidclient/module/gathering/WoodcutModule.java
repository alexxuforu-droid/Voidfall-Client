package com.voidclient.module.gathering;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;

/**
 * Woodcutting - Chop any type of wood log found nearby. Simpler than TreeFarm.
 */
public class WoodcutModule extends Module {

    private PlayerController controller;
    private int chopCount = 0;

    private static final Set<String> LOG_IDS = new HashSet<>();
    static {
        LOG_IDS.add("minecraft:oak_log"); LOG_IDS.add("minecraft:spruce_log");
        LOG_IDS.add("minecraft:birch_log"); LOG_IDS.add("minecraft:jungle_log");
        LOG_IDS.add("minecraft:acacia_log"); LOG_IDS.add("minecraft:dark_oak_log");
        LOG_IDS.add("minecraft:mangrove_log"); LOG_IDS.add("minecraft:cherry_log");
    }

    public WoodcutModule() {
        super("Woodcutting", "Auto-chop any wood logs nearby", ModuleCategory.GATHERING);
        controller = PlayerController.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to scan for logs", 4, 16, 8));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.AXE, "Requires an Axe"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Woodcutting enabled");
        chopCount = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Woodcutting disabled. Chopped: " + chopCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        World world = player.getWorld();
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();

        // Find nearest log
        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (int x = -sr; x <= sr; x++) {
            for (int y = -2; y <= 8; y++) {
                for (int z = -sr; z <= sr; z++) {
                    BlockPos pos = p.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    String id = Registries.BLOCK.getId(state.getBlock()).toString();
                    if (LOG_IDS.contains(id)) {
                        double dist = player.squaredDistanceTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                        if (dist < nearestDist) {
                            nearestDist = dist;
                            nearest = pos;
                        }
                    }
                }
            }
        }

        if (nearest == null) return;

        if (nearestDist > 9) return;

        controller.lookAtBlock(nearest);
        boolean broke = controller.breakBlock(nearest);
        if (broke) {
            chopCount++;
            controller.setActionDelay(4);
        }
    }
}
