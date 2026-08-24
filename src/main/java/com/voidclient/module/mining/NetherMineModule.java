package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * Nether Mine - Strip mine at Y=15 for ancient debris. Uses bed explosions if configured.
 */
public class NetherMineModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int blocksMined = 0;
    private int tunnelLength = 0;
    private int branchSpacing = 3;

    public NetherMineModule() {
        super("Nether Mining", "Strip mine in nether for ancient debris", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("targetY", "Target Y", "Y level to mine at", 1, 120, 15));
        addSetting(ModuleSetting.number("tunnelLength", "Tunnel Length", "Length of each tunnel", 10, 200, 50));
        addSetting(ModuleSetting.number("branchSpacing", "Branch Spacing", "Blocks between branches", 2, 6, 3));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.PICKAXE, "Requires a Pickaxe"));
        addDependency(ModuleDependency.dimension("the_nether", "Requires Nether dimension"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Nether Mining enabled");
        blocksMined = 0;
        tunnelLength = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Nether Mining disabled. Mined: " + blocksMined);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (inventory.isInventoryFull()) { disable(); return; }

        int maxLen = getNumber("tunnelLength");

        // Move to target Y if not there
        if (Math.abs(player.getY() - getNumber("targetY")) > 2) {
            // Simple: just mine downward or upward
            return;
        }

        if (tunnelLength >= maxLen) {
            // Reached max length, we're done for this tunnel
            tunnelLength = 0;
            return;
        }

        World world = player.getWorld();
        Direction facing = player.getHorizontalFacing();
        BlockPos ahead = player.getBlockPos().offset(facing);
        BlockPos above = ahead.up();

        // Mine 2-block tunnel (feet + head)
        if (world.getBlockState(ahead).isSolidBlock(world, ahead)) {
            controller.lookAtBlock(ahead);
            controller.breakBlock(ahead);
            blocksMined++;
        }
        if (world.getBlockState(above).isSolidBlock(world, above)) {
            controller.lookAtBlock(above);
            controller.breakBlock(above);
            blocksMined++;
        }

        tunnelLength++;
    }
}
