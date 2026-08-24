package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleDependency;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Auto Bridge - Places blocks under you as you walk, preventing falls.
 * Modes:
 * - Speed: Walk forward and auto-places ahead (fastest, riskiest)
 * - Safe: Crouch-bridge style, auto-shifts while placing
 * - Scaffold: Places blocks on all sides for maximum safety
 */
public class AutoBridgeModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private int placeDelay = 0;
    private int blocksPlaced = 0;
    private boolean wasSneaking = false;

    public AutoBridgeModule() {
        super("Auto Bridge", "Place blocks under you while walking to prevent falling", ModuleCategory.UTILITY);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Speed = fast forward bridge. Safe = auto-shift. Scaffold = place all sides", new String[]{"Speed", "Safe", "Scaffold"}, 0));
        addSetting(ModuleSetting.number("placeDelay", "Place Delay", "Ticks between block placements (lower = faster)", 0, 5, 1));
        addSetting(ModuleSetting.toggle("swapToBlocks", "Auto Swap to Blocks", "Auto-switch to building blocks when running low", true));
        addSetting(ModuleSetting.toggle("towerMode", "Tower", "Auto-tower when holding jump", false));
    }

    @Override
    protected void registerDependencies() {
        addDependency(ModuleDependency.item(Items.COBBLESTONE, "Requires Cobblestone or similar blocks in hotbar"));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Bridge enabled");
        wasSneaking = false;
        blocksPlaced = 0;
        placeDelay = 0;
    }

    @Override
    public void onDisable() {
        if (blocksPlaced > 0) {
            com.voidclient.stats.Statistics.getInstance().addBlocksPlaced(blocksPlaced);
        }
        VoidClientMod.LOGGER.info("Auto Bridge disabled. Blocks placed: " + blocksPlaced);
        if (wasSneaking && player != null) {
            player.setSneaking(false);
        }
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (placeDelay > 0) {
            placeDelay--;
            return;
        }

        String mode = getDropdown("mode");

        // Ensure we have bridge blocks
        if (getToggle("swapToBlocks") && !hasBlocks()) {
            swapToBlocks();
        }

        if (!hasBlocks()) return;

        // Safe mode: auto-crouch
        if (mode.equals("Safe")) {
            wasSneaking = true;
            player.setSneaking(true);
        }

        // Tower mode: place block below when holding jump
        if (getToggle("towerMode") && player.input.jumping) {
            placeBlockBelow();
            placeDelay = getNumber("placeDelay");
            return;
        }

        // Calculate forward direction based on player yaw
        Direction facing = player.getHorizontalFacing();

        // Place block below player if air
        BlockPos belowPlayer = player.getBlockPos().down();
        if (isAir(belowPlayer) || isReplaceable(belowPlayer)) {
            placeAt(belowPlayer);
            placeDelay = getNumber("placeDelay");
            return;
        }

        // Place block ahead in bridge direction
        BlockPos ahead = player.getBlockPos().offset(facing);
        BlockPos belowAhead = ahead.down();

        if (isAir(belowAhead) || isReplaceable(belowAhead)) {
            placeAt(belowAhead);
            placeDelay = getNumber("placeDelay");

            // Scaffold mode: also place on sides
            if (mode.equals("Scaffold")) {
                placeSideBlocks(ahead);
            }
        }

        // Speed mode: also place 2 blocks ahead for faster bridging
        if (mode.equals("Speed")) {
            BlockPos twoAhead = ahead.offset(facing);
            BlockPos belowTwoAhead = twoAhead.down();
            if (isAir(belowTwoAhead) || isReplaceable(belowTwoAhead)) {
                placeAt(belowTwoAhead);
            }
        }
    }

    private void placeSideBlocks(BlockPos center) {
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos side = center.offset(dir);
            BlockPos belowSide = side.down();
            if (isAir(belowSide) || isReplaceable(belowSide)) {
                placeAt(belowSide);
            }
        }
    }

    private void placeBlockBelow() {
        BlockPos below = player.getBlockPos().down();
        if (isAir(below) || isReplaceable(below)) {
            placeAt(below);
        }
    }

    private boolean isAir(BlockPos pos) {
        BlockState state = player.getWorld().getBlockState(pos);
        return state.isAir();
    }

    private boolean isReplaceable(BlockPos pos) {
        BlockState state = player.getWorld().getBlockState(pos);
        return state.isReplaceable();
    }

    private boolean hasBlocks() {
        for (int i = 0; i < 9; i++) {
            if (!player.getInventory().getStack(i).isEmpty()) {
                net.minecraft.item.Item item = player.getInventory().getStack(i).getItem();
                if (item == Items.COBBLESTONE || item == Items.STONE || item == Items.OAK_PLANKS
                    || item == Items.DIRT || item == Items.SANDSTONE || item == Items.NETHERITE_BLOCK
                    || item == Items.DEEPSLATE || item == Items.ANDESITE || item == Items.GRANITE
                    || item == Items.DIORITE || item == Items.OBSIDIAN || item == Items.END_STONE
                    || item == Items.BRICKS || item == Items.STONE_BRICKS || item == Items.SMOOTH_STONE) {
                    return true;
                }
            }
        }
        return false;
    }

    private void swapToBlocks() {
        for (int i = 0; i < 9; i++) {
            if (!player.getInventory().getStack(i).isEmpty()) {
                net.minecraft.item.Item item = player.getInventory().getStack(i).getItem();
                if (item == Items.COBBLESTONE || item == Items.STONE || item == Items.OAK_PLANKS
                    || item == Items.DIRT || item == Items.SANDSTONE || item == Items.NETHERITE_BLOCK
                    || item == Items.DEEPSLATE || item == Items.ANDESITE || item == Items.GRANITE
                    || item == Items.DIORITE || item == Items.OBSIDIAN || item == Items.END_STONE
                    || item == Items.BRICKS || item == Items.STONE_BRICKS || item == Items.SMOOTH_STONE) {
                    player.getInventory().selectedSlot = i;
                    return;
                }
            }
        }
    }

    private void placeAt(BlockPos pos) {
        if (player == null || player.getWorld() == null) return;

        // Look at the position
        controller.lookAtBlock(pos);

        // Find the closest face to place on
        Vec3d eyePos = player.getEyePos();
        Direction face = getClosestFace(pos, eyePos);

        Vec3d target = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        BlockHitResult hitResult = new BlockHitResult(target, face, pos, false);

        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            client.interactionManager.interactBlock(player, Hand.MAIN_HAND, hitResult);
            player.swingHand(Hand.MAIN_HAND);
            blocksPlaced++;
        }
    }

    private Direction getClosestFace(BlockPos pos, Vec3d eyePos) {
        Direction closest = Direction.DOWN;
        double minDist = Double.MAX_VALUE;

        for (Direction dir : Direction.values()) {
            Vec3d faceCenter = new Vec3d(
                pos.getX() + 0.5 + dir.getOffsetX() * 0.5,
                pos.getY() + 0.5 + dir.getOffsetY() * 0.5,
                pos.getZ() + 0.5 + dir.getOffsetZ() * 0.5
            );
            double dist = eyePos.distanceTo(faceCenter);
            if (dist < minDist) {
                minDist = dist;
                closest = dir;
            }
        }
        return closest;
    }

    public int getBlocksPlaced() { return blocksPlaced; }
}
