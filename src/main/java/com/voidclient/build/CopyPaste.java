package com.voidclient.build;

import com.voidclient.VoidClientMod;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Copy/Paste - Copy structures from wand selection and paste them at new locations.
 * Supports mirror and rotate operations.
 */
public class CopyPaste {

    private static CopyPaste instance;

    // Stored copy data
    private List<BlockData> copiedBlocks = new ArrayList<>();
    private int copyWidth, copyHeight, copyDepth;
    private boolean hasCopy = false;

    private static class BlockData {
        int relX, relY, relZ;
        BlockState state;

        BlockData(int x, int y, int z, BlockState state) {
            this.relX = x;
            this.relY = y;
            this.relZ = z;
            this.state = state;
        }
    }

    private CopyPaste() {}

    public static CopyPaste getInstance() {
        if (instance == null) instance = new CopyPaste();
        return instance;
    }

    /** Copy the wand selection area */
    public boolean copy(WandSelection selection) {
        if (!selection.hasSelection()) return false;

        BlockPos min = selection.getMinCorner();
        BlockPos max = selection.getMaxCorner();
        if (min == null || max == null) return false;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return false;

        copiedBlocks.clear();
        copyWidth = max.getX() - min.getX() + 1;
        copyHeight = max.getY() - min.getY() + 1;
        copyDepth = max.getZ() - min.getZ() + 1;

        for (int x = 0; x < copyWidth; x++) {
            for (int y = 0; y < copyHeight; y++) {
                for (int z = 0; z < copyDepth; z++) {
                    BlockPos pos = min.add(x, y, z);
                    BlockState state = client.world.getBlockState(pos);
                    if (!state.isAir()) {
                        copiedBlocks.add(new BlockData(x, y, z, state));
                    }
                }
            }
        }

        hasCopy = true;
        VoidClientMod.LOGGER.info("Copied " + copiedBlocks.size() + " blocks (" + copyWidth + "x" + copyHeight + "x" + copyDepth + ")");
        return true;
    }

    /** Generate paste positions at a target location */
    public List<BlockPos> getPastePositions(BlockPos target) {
        List<BlockPos> positions = new ArrayList<>();
        if (!hasCopy) return positions;

        for (BlockData block : copiedBlocks) {
            positions.add(target.add(block.relX, block.relY, block.relZ));
        }

        return positions;
    }

    /** Generate mirrored paste positions (horizontal flip) */
    public List<BlockPos> getMirrorPositions(BlockPos target) {
        List<BlockPos> positions = new ArrayList<>();
        if (!hasCopy) return positions;

        for (BlockData block : copiedBlocks) {
            // Mirror along X axis
            positions.add(target.add(copyWidth - 1 - block.relX, block.relY, block.relZ));
        }

        return positions;
    }

    /** Generate rotated paste positions (90 degrees clockwise) */
    public List<BlockPos> getRotatedPositions(BlockPos target) {
        List<BlockPos> positions = new ArrayList<>();
        if (!hasCopy) return positions;

        for (BlockData block : copiedBlocks) {
            // Rotate 90 degrees around Y axis
            int newX = block.relZ;
            int newZ = copyWidth - 1 - block.relX;
            positions.add(target.add(newX, block.relY, newZ));
        }

        return positions;
    }

    public boolean hasCopy() { return hasCopy; }
    public int getCopyWidth() { return copyWidth; }
    public int getCopyHeight() { return copyHeight; }
    public int getCopyDepth() { return copyDepth; }
    public int getCopyBlockCount() { return copiedBlocks.size(); }
}
