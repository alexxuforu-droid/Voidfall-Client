package com.voidclient.build;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/**
 * P3.4 (HANDS) — the selection wand, implemented for real.
 *
 * <p>Locked decision (user-ratified 2026-09-02): a bound item (default
 * the wooden hoe — vanilla's classic region-tool, never a weapon) selects
 * two world corners via left/right click; the ghost box renders through
 * WorldRendererMixin; CopyPaste exports the region to SchematicLibrary.</p>
 *
 * <p>Before P1 this class was a hardcoded stub ({@code hasSelection() ==
 * false} always) which made the 98-LOC CopyPaste and the ghost-box
 * renderer 100% dead code.</p>
 */
public final class WandSelection {
    private static final WandSelection I = new WandSelection();

    public static WandSelection getInstance() { return I; }

    private WandSelection() {}

    /** The bound wand item. Wooden hoe: vanilla's region-tool convention. */
    private static final net.minecraft.item.Item WAND_ITEM = Items.WOODEN_HOE;

    private BlockPos cornerA;
    private BlockPos cornerB;
    private boolean active;

    /** Is the player holding the wand item? */
    public static boolean isHoldingWand() {
        try {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return false;
            ItemStack main = player.getMainHandStack();
            return main != null && !main.isEmpty() && main.getItem() == WAND_ITEM;
        } catch (Throwable headless) {
            return false;
        }
    }

    /** The block under the crosshair (or null). */
    private static BlockPos targetedBlock() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) return null;
            HitResult hit = mc.crosshairTarget;
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                return bhr.getBlockPos();
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Left-click (attack) with the wand: set/replace corner A. Returns a
     * player-readable status line, or null when the wand isn't held.
     */
    public String onWandLeftClick() {
        if (!isHoldingWand()) return null;
        BlockPos target = targetedBlock();
        if (target == null) return "Look at a block to select corner A.";
        cornerA = target.toImmutable();
        if (cornerB == null) active = true;
        return "Corner A: " + target.toShortString();
    }

    /**
     * Right-click (use) with the wand: set/replace corner B. Returns a
     * player-readable status line, or null when the wand isn't held.
     */
    public String onWandRightClick() {
        if (!isHoldingWand()) return null;
        BlockPos target = targetedBlock();
        if (target == null) return "Look at a block to select corner B.";
        cornerB = target.toImmutable();
        if (cornerA == null) active = true;
        return "Corner B: " + target.toShortString();
    }

    /** True when both corners are set. */
    public boolean hasSelection() {
        return cornerA != null && cornerB != null;
    }

    public BlockPos getMinCorner() {
        if (!hasSelection()) return BlockPos.ORIGIN;
        return new BlockPos(
            Math.min(cornerA.getX(), cornerB.getX()),
            Math.min(cornerA.getY(), cornerB.getY()),
            Math.min(cornerA.getZ(), cornerB.getZ()));
    }

    public BlockPos getMaxCorner() {
        if (!hasSelection()) return BlockPos.ORIGIN;
        return new BlockPos(
            Math.max(cornerA.getX(), cornerB.getX()),
            Math.max(cornerA.getY(), cornerB.getY()),
            Math.max(cornerA.getZ(), cornerB.getZ()));
    }

    /** Selection volume in blocks (0 when incomplete). */
    public int volume() {
        if (!hasSelection()) return 0;
        BlockPos min = getMinCorner(), max = getMaxCorner();
        return (max.getX() - min.getX() + 1)
             * (max.getY() - min.getY() + 1)
             * (max.getZ() - min.getZ() + 1);
    }

    /** Clear the selection. */
    public void clear() {
        cornerA = null;
        cornerB = null;
        active = false;
    }

    /** The wand's status line for HUD/command display. */
    public String describe() {
        if (!hasSelection()) {
            String part = cornerA != null ? "A set (" + cornerA.toShortString() + ")"
                : cornerB != null ? "B set (" + cornerB.toShortString() + ")" : "no corners";
            return "Wand: " + part + " — hold a wooden hoe and click blocks.";
        }
        return "Wand: " + getMinCorner().toShortString() + " … " + getMaxCorner().toShortString()
            + " (" + volume() + " blocks)";
    }
}
