package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * Strip Mining - Auto-mines a 2x1 tunnel forward, placing torches.
 * Stops when inventory is full or configured block count reached.
 */
public class StripMineModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private PathFinder pathFinder;

    private int tunnelLength = 0;
    private int maxTunnelLength = 100;
    private int blocksMined = 0;
    private int blocksPerStep = 2; // Mine 2 blocks forward (2x1 tunnel)
    private int torchSpacing = 8;
    private int blocksSinceTorch = 0;

    // State machine
    private enum MineState { MINING_FORWARD, TURNING, PLACING_TORCH, IDLE }
    private MineState state = MineState.MINING_FORWARD;
    private int mineProgress = 0;

    // Target Y level for mining (Y=12 for diamonds in 1.21, or configurable)
    public StripMineModule() {
        super("Strip Mining", "Auto-strip mine 2x1 tunnels at optimal level", ModuleCategory.MINING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        pathFinder = PathFinder.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Move = auto strip mine forward. Stationary = mine blocks in front from where you stand", new String[]{"Move", "Stationary"}, 0));
        addSetting(ModuleSetting.number("targetY", "Target Y Level", "Y level to mine at", -64, 320, 12));
        addSetting(ModuleSetting.number("maxLength", "Max Tunnel Length", "Maximum tunnel length in blocks", 10, 1000, 100));
        addSetting(ModuleSetting.number("torchSpacing", "Torch Spacing", "Place torch every N blocks", 2, 20, 8));
    }
    
    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.tool(ModuleDependency.ToolType.PICKAXE, "Requires a Pickaxe in hotbar"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Strip Mining enabled (target Y=" + getNumber("targetY") + ")");
        state = MineState.MINING_FORWARD;
        mineProgress = 0;
        tunnelLength = 0;
    }

    @Override
    public void onDisable() {
        if (blocksMined > 0) {
            com.voidclient.stats.Statistics.getInstance().addBlocksMined(blocksMined);
        }
        VoidClientMod.LOGGER.info("Strip Mining disabled. Mined: " + blocksMined + " blocks, length: " + tunnelLength);
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;

        // Check inventory fullness
        if (inventory.isInventoryFull()) {
            VoidClientMod.LOGGER.info("Inventory full, stopping strip mine");
            disable();
            return;
        }

        // Check max length
        if (!getDropdown("mode").equals("Stationary") && tunnelLength >= getNumber("maxLength")) {
            VoidClientMod.LOGGER.info("Max tunnel length reached");
            disable();
            return;
        }

        String mode = getDropdown("mode");
        boolean stationary = mode.equals("Stationary");

        if (stationary) {
            // Stationary mode: just mine blocks in front repeatedly
            Direction facing = player.getHorizontalFacing();
            BlockPos basePos = player.getBlockPos().offset(facing);
            BlockPos headPos = basePos.up();
            BlockPos aboveHead = headPos.up();
            World world = player.getWorld();

            boolean mined = false;
            if (world.getBlockState(basePos).isSolidBlock(world, basePos)) {
                mineBlock(basePos);
                mined = true;
            }
            if (world.getBlockState(headPos).isSolidBlock(world, headPos)) {
                mineBlock(headPos);
                mined = true;
            }
            if (world.getBlockState(aboveHead).isSolidBlock(world, aboveHead)) {
                mineBlock(aboveHead);
                mined = true;
            }

            // Place torch periodically
            if (mined) {
                blocksSinceTorch++;
                if (blocksSinceTorch >= getNumber("torchSpacing")) {
                    placeTorch();
                    blocksSinceTorch = 0;
                }
            }
            return;
        }

        switch (state) {
            case MINING_FORWARD -> {
                // Get the block positions to mine (2 blocks forward at foot and head level)
                Direction facing = player.getHorizontalFacing();
                BlockPos basePos = player.getBlockPos().offset(facing);
                BlockPos headPos = basePos.up();

                World world = player.getWorld();

                // Check if forward is clear
                boolean baseSolid = world.getBlockState(basePos).isSolidBlock(world, basePos);
                boolean headSolid = world.getBlockState(headPos).isSolidBlock(world, headPos);

                if (!baseSolid && !headSolid) {
                    // Forward is clear, move forward
                    player.input.movementForward = 1.0f;
                    player.input.jumping = false;
                    mineProgress = 0;
                    tunnelLength++;
                    blocksSinceTorch++;

                    // Place torch periodically
                    if (blocksSinceTorch >= getNumber("torchSpacing")) {
                        placeTorch();
                        blocksSinceTorch = 0;
                    }
                    return;
                }

                // Mine base block
                if (baseSolid) {
                    mineBlock(basePos);
                }

                // Mine head block
                if (headSolid) {
                    mineBlock(headPos);
                }

                // Also mine above head for safety
                BlockPos aboveHead = headPos.up();
                if (world.getBlockState(aboveHead).isSolidBlock(world, aboveHead)) {
                    mineBlock(aboveHead);
                }
            }
            case PLACING_TORCH -> {
                placeTorch();
                blocksSinceTorch = 0;
                state = MineState.MINING_FORWARD;
            }
            case TURNING, IDLE -> state = MineState.MINING_FORWARD;
        }
    }

    private void mineBlock(BlockPos pos) {
        World world = player.getWorld();
        BlockState state = world.getBlockState(pos);

        // Skip air and valuable ores (let them drop naturally)
        if (state.isAir() || state.isOf(Blocks.WATER) || state.isOf(Blocks.LAVA)) return;

        controller.lookAtBlock(pos);
        boolean mined = controller.breakBlock(pos);
        if (mined) {
            blocksMined++;
        }
    }

    private void placeTorch() {
        if (player == null) return;

        int torchSlot = inventory.getSlotWithItem(Items.TORCH);
        if (torchSlot == -1) return;

        // Select torch
        int prevSlot = player.getInventory().selectedSlot;
        player.getInventory().selectedSlot = torchSlot < 9 ? torchSlot : prevSlot;

        // Place on wall behind
        Direction facing = player.getHorizontalFacing();
        BlockPos wallPos = player.getBlockPos().offset(facing.getOpposite());

        controller.placeBlock(wallPos, facing);

        // Switch back to tool
        player.getInventory().selectedSlot = prevSlot;
    }

    public int getBlocksMined() { return blocksMined; }
    public int getTunnelLength() { return tunnelLength; }
}
