package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.InventoryManager;
import com.voidclient.build.WandSelection;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Wall Building - Builds walls on the perimeter of the wand selection area.
 * Uses the selected block type. Auto-selects building blocks from inventory.
 */
public class WallModule extends Module {

    private PlayerController controller;
    private InventoryManager inventory;
    private WandSelection selection;

    private List<BlockPos> blocksToPlace;
    private int currentIndex = 0;
    private int blocksPlaced = 0;
    private int placeCooldown = 0;

    public WallModule() {
        super("Wall", "Build walls around selected area", ModuleCategory.BUILDING);
        controller = PlayerController.getInstance();
        inventory = InventoryManager.getInstance();
        selection = WandSelection.getInstance();
        blocksToPlace = new ArrayList<>();
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Wall Building enabled");

        if (!selection.hasSelection()) {
            VoidClientMod.LOGGER.warn("No wand selection! Use /void wand first");
            disable();
            return;
        }

        // Generate wall positions on perimeter
        generateWallPositions();

        if (blocksToPlace.isEmpty()) {
            VoidClientMod.LOGGER.warn("No blocks to place");
            disable();
            return;
        }

        // Select a building block
        selectBuildingBlock();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Wall Building disabled. Placed: " + blocksPlaced + " blocks");
        controller.stop();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (blocksToPlace.isEmpty() || currentIndex >= blocksToPlace.size()) {
            VoidClientMod.LOGGER.info("Wall complete! Placed " + blocksPlaced + " blocks");
            disable();
            return;
        }

        if (placeCooldown > 0) { placeCooldown--; return; }

        // Check inventory
        if (!hasBuildingBlock()) {
            VoidClientMod.LOGGER.warn("No more building blocks!");
            disable();
            return;
        }

        BlockPos target = blocksToPlace.get(currentIndex);

        // Check if block already exists there
        if (!player.getWorld().getBlockState(target).isAir()) {
            currentIndex++;
            return;
        }

        // Move to position if too far
        double dist = player.squaredDistanceTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (dist > 25) {
            // Find a closer position to place from
            // For now, skip if too far
            currentIndex++;
            return;
        }

        // Look at target and place
        controller.lookAtBlock(target);

        // Find adjacent block to place against
        Direction face = findPlacementFace(target);
        if (face != null) {
            BlockPos adjacent = target.offset(face.getOpposite());
            boolean placed = controller.placeBlock(adjacent, face);
            if (placed) {
                blocksPlaced++;
                placeCooldown = 3; // Small delay
            }
        }

        currentIndex++;
    }

    private void generateWallPositions() {
        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return;

        blocksToPlace.clear();

        // Generate positions on the XZ perimeter at each Y level
        for (int y = min.getY(); y <= max.getY(); y++) {
            // Bottom edge (z = min)
            for (int x = min.getX(); x <= max.getX(); x++) {
                blocksToPlace.add(new BlockPos(x, y, min.getZ()));
            }
            // Top edge (z = max)
            for (int x = min.getX(); x <= max.getX(); x++) {
                blocksToPlace.add(new BlockPos(x, y, max.getZ()));
            }
            // Left edge (x = min)
            for (int z = min.getZ() + 1; z < max.getZ(); z++) {
                blocksToPlace.add(new BlockPos(min.getX(), y, z));
            }
            // Right edge (x = max)
            for (int z = min.getZ() + 1; z < max.getZ(); z++) {
                blocksToPlace.add(new BlockPos(max.getX(), y, z));
            }
        }
    }

    private Direction findPlacementFace(BlockPos pos) {
        // Check each face for an adjacent solid block
        for (Direction dir : Direction.values()) {
            BlockPos adjacent = pos.offset(dir);
            if (!player.getWorld().getBlockState(adjacent).isAir()) {
                return dir;
            }
        }
        return Direction.UP; // Default
    }

    private void selectBuildingBlock() {
        // Try common building blocks
        net.minecraft.item.Item[] blocks = {
            Items.COBBLESTONE, Items.STONE, Items.OAK_PLANKS,
            Items.BRICK, Items.SMOOTH_STONE, Items.DEEPSLATE
        };
        for (net.minecraft.item.Item block : blocks) {
            if (inventory.hasItem(block)) {
                inventory.swapToItem(block);
                return;
            }
        }
    }

    private boolean hasBuildingBlock() {
        return inventory.hasItem(Items.COBBLESTONE) || inventory.hasItem(Items.STONE) ||
               inventory.hasItem(Items.OAK_PLANKS) || inventory.hasItem(Items.BRICK);
    }

    public int getBlocksPlaced() { return blocksPlaced; }
    public int getProgress() {
        if (blocksToPlace.isEmpty()) return 0;
        return (int) ((currentIndex / (double) blocksToPlace.size()) * 100);
    }
}
