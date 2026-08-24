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
 * Branch Mining - Dig a main corridor with branch tunnels every N blocks.
 */
public class BranchMineModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int blocksMined = 0;
    private int branchCount = 0;
    private int branchLength = 0;
    private int currentBranchLength = 0;
    private boolean inBranch = false;

    public BranchMineModule() {
        super("Branch Mining", "Auto branch mine with main corridor", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Move = auto branch mine. Stationary = mine in place around you", new String[]{"Move", "Stationary"}, 0));
        addSetting(ModuleSetting.number("branchSpacing", "Branch Spacing", "Blocks between branches", 2, 8, 2));
        addSetting(ModuleSetting.number("branchLength", "Branch Length", "How far each branch goes", 5, 50, 20));
        addSetting(ModuleSetting.number("tunnelHeight", "Tunnel Height", "Height of tunnel (2 or 3)", 1, 2, 1));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.PICKAXE, "Requires a Pickaxe"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Branch Mining enabled");
        blocksMined = 0;
        branchCount = 0;
        currentBranchLength = 0;
    }

    @Override
    public void onDisable() {
        if (blocksMined > 0) {
            com.voidclient.stats.Statistics.getInstance().addBlocksMined(blocksMined);
        }
        VoidClientMod.LOGGER.info("Branch Mining disabled. Mined: " + blocksMined + ", Branches: " + branchCount);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (inventory.isInventoryFull()) { disable(); return; }

        String mode = getDropdown("mode");
        boolean stationary = mode.equals("Stationary");

        if (stationary) {
            // Stationary mode: mine all solid blocks in front, sides, up
            World world = player.getWorld();
            Direction facing = player.getHorizontalFacing();
            int height = getNumber("tunnelHeight");

            for (Direction dir : new Direction[]{facing, facing.rotateYClockwise(), facing.rotateYCounterclockwise(), facing.getOpposite()}) {
                BlockPos base = player.getBlockPos().offset(dir);
                if (world.getBlockState(base).isSolidBlock(world, base)) {
                    mineBlock(base);
                }
                if (height > 1) {
                    BlockPos head = base.up();
                    if (world.getBlockState(head).isSolidBlock(world, head)) {
                        mineBlock(head);
                    }
                }
            }
            // Also mine above
            BlockPos above = player.getBlockPos().up(2);
            if (world.getBlockState(above).isSolidBlock(world, above)) {
                mineBlock(above);
            }
            return;
        }

        int branchLen = getNumber("branchLength");
        int spacing = getNumber("branchSpacing");
        int height = getNumber("tunnelHeight");

        World world = player.getWorld();
        Direction facing = player.getHorizontalFacing();
        BlockPos ahead = player.getBlockPos().offset(facing);

        if (inBranch) {
            // Continue branch
            if (currentBranchLength >= branchLen) {
                // Turn around, go back to main corridor
                inBranch = false;
                currentBranchLength = 0;
                branchCount++;
                return;
            }

            // Mine forward in branch
            mineAhead(world, facing, height);
            currentBranchLength++;
            blocksMined++;
        } else {
            // Main corridor - walk forward, periodically branch
            if (branchCount > 0 && branchCount % spacing == 0) {
                // Start new branch (turn right)
                inBranch = true;
                currentBranchLength = 0;
                return;
            }

            // Mine main corridor forward
            mineAhead(world, facing, height);
            blocksMined++;
        }
    }

    private void mineBlock(BlockPos pos) {
        controller.lookAtBlock(pos);
        controller.breakBlock(pos);
        blocksMined++;
    }

    private void mineAhead(World world, Direction facing, int height) {
        BlockPos base = player.getBlockPos().offset(facing);

        // Mine at foot level
        if (world.getBlockState(base).isSolidBlock(world, base)) {
            controller.lookAtBlock(base);
            controller.breakBlock(base);
        }

        // Mine at head level if height > 1
        if (height > 1) {
            BlockPos head = base.up();
            if (world.getBlockState(head).isSolidBlock(world, head)) {
                controller.lookAtBlock(head);
                controller.breakBlock(head);
            }
        }
    }
}
