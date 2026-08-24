package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Portal Travel - Find and use nether/end portals automatically.
 */
public class PortalModule extends Module {

    private PathFinder pathFinder;
    private boolean entering = false;
    private int searchCooldown = 0;

    public PortalModule() {
        super("Portal Travel", "Auto-find and enter portals", ModuleCategory.TRAVEL);
        pathFinder = PathFinder.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("searchRadius", "Search Radius", "How far to search for portals", 8, 64, 32));
        addSetting(ModuleSetting.toggle("netherPortal", "Nether Portal", "Find nether portals", true));
        addSetting(ModuleSetting.toggle("endPortal", "End Portal", "Find end portals", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Portal Travel enabled");
        entering = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Portal Travel disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (searchCooldown > 0) { searchCooldown--; return; }

        // Check if we're in a portal
        if (player.getWorld().getBlockState(player.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) {
            entering = true;
            return;
        }

        World world = player.getWorld();
        int sr = getNumber("searchRadius");
        BlockPos p = player.getBlockPos();

        // Find nether portal
        if (getToggle("netherPortal")) {
            for (int x = -sr; x <= sr; x++) {
                for (int y = -sr; y <= sr; y++) {
                    for (int z = -sr; z <= sr; z++) {
                        BlockPos pos = p.add(x, y, z);
                        if (world.getBlockState(pos).isOf(Blocks.NETHER_PORTAL)) {
                            // Walk into the portal
                            pathFinder.findPath(p, pos);
                            searchCooldown = 40;
                            return;
                        }
                    }
                }
            }
        }
    }
}
