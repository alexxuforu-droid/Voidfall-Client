package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.build.WandSelection;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Quarry - Mines entire wand selection area layer by layer, top to bottom.
 */
public class QuarryModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private WandSelection selection;
    private BlockPos currentTarget = null;
    private int blocksMined = 0;
    private int currentY = 0;
    private int minX, minZ, maxX, maxZ;

    public QuarryModule() {
        super("Quarry", "Auto-mine entire area layer by layer", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        selection = WandSelection.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Move = walk to each block. Stationary = mine from where you stand (extended reach)", new String[]{"Move", "Stationary"}, 0));
        addSetting(ModuleSetting.number("minY", "Min Y", "Stop at this Y level", -64, 320, 0));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.PICKAXE, "Requires a Pickaxe"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Quarry enabled");
        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection!");
            disable();
            return;
        }
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        minX = min.getX(); maxX = max.getX();
        minZ = min.getZ(); maxZ = max.getZ();
        currentY = max.getY();
        currentTarget = null;
        blocksMined = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Quarry disabled. Mined: " + blocksMined);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (inventory.isInventoryFull()) { disable(); return; }

        if (currentY < getNumber("minY")) {
            VoidClientMod.LOGGER.info("Quarry complete!");
            disable();
            return;
        }

        // Find next block to mine at current Y
        if (currentTarget == null || !isTargetValid()) {
            currentTarget = findNextBlock();
            if (currentTarget == null) {
                // Current Y layer done, go down
                currentY--;
                currentTarget = findNextBlock();
                if (currentTarget == null) {
                    disable();
                    return;
                }
            }
        }

        double dist = player.squaredDistanceTo(currentTarget.getX() + 0.5, currentTarget.getY(), currentTarget.getZ() + 0.5);
        double maxDist = getDropdown("mode").equals("Stationary") ? 64 : 25;
        if (dist > maxDist * maxDist) {
            currentTarget = null;
            return;
        }

        controller.lookAtBlock(currentTarget);
        boolean broke = controller.breakBlock(currentTarget);
        if (broke) {
            blocksMined++;
            controller.setActionDelay(3);
        }

        currentTarget = null;
    }

    private BlockPos findNextBlock() {
        World world = player.getWorld();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos pos = new BlockPos(x, currentY, z);
                BlockState state = world.getBlockState(pos);
                if (state.isSolidBlock(world, pos) && !state.isOf(net.minecraft.block.Blocks.BEDROCK)) {
                    return pos;
                }
            }
        }
        return null;
    }

    private boolean isTargetValid() {
        if (currentTarget == null) return false;
        World world = player.getWorld();
        return world.getBlockState(currentTarget).isSolidBlock(world, currentTarget);
    }
}
