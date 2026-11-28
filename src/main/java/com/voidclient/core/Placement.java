package com.voidclient.core;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * 7.0.0 EVENT HORIZON — the placement-math family fix (S4).
 *
 * <p>The audit found five sites fabricating {@code BlockHitResult(pos =
 * <air gap>, side, ...)}: the game resolves a placement at
 * {@code pos.offset(side)} — the cell ADJACENT to the gap — so Scaffold,
 * AutoBridge, NoFall's clutch, PlayerController.placeBlock, and Freecam
 * were placing blocks into the wrong cells (or into the player, which
 * the server then rejects).</p>
 *
 * <p>The one correct shape: raycast from the player's eyes toward the
 * air cell, let the world report the SUPPORT block's hit face, and
 * build the hit result from that. Blocks land where they're drawn.</p>
 */
public final class Placement {

    private Placement() {}

    /** A raycast-resolved placement: where to click, or null if unreachable. */
    public record Resolved(BlockHitResult hit, Vec3d clickPoint) {}

    /**
     * Resolve a placement for the AIR cell {@code target}: raycast from
     * the player's eyes toward the cell's center; the ray must strike
     * one of its support faces. Returns null when no support face is
     * reachable (nothing to click against).
     */
    public static Resolved resolve(ClientPlayerEntity player, BlockPos target) {
        if (player == null || player.getWorld() == null) return null;
        Vec3d eyes = player.getEyePos();
        Vec3d center = Vec3d.ofCenter(target);

        // Try the six faces of the target cell: find one whose support
        // block the eyes can actually see.
        for (Direction face : Direction.values()) {
            // The support block behind this face:
            BlockPos support = target.offset(face);
            BlockState supportState = player.getWorld().getBlockState(support);
            if (supportState.isAir()) continue;

            // A point just inside the target cell at this face.
            Vec3d clickPoint = Vec3d.ofCenter(target)
                .add(Vec3d.of(face.getVector()).multiply(0.5 - 0.01));

            // Raycast eyes -> click point; must hit the support block's
            // OPPOSITE face (the face shared with the target cell).
            var ctx = new RaycastContext(eyes, clickPoint,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player);
            HitResult hit = player.getWorld().raycast(ctx);
            if (hit instanceof BlockHitResult bhr
                && hit.getType() == HitResult.Type.BLOCK
                && bhr.getBlockPos().equals(support)
                && bhr.getSide() == face.getOpposite()) {
                return new Resolved(bhr, clickPoint);
            }
            // Ray may clip the support block's own face (corner hits):
            // accept any hit on the support block itself.
            if (hit instanceof BlockHitResult bhr2
                && hit.getType() == HitResult.Type.BLOCK
                && bhr2.getBlockPos().equals(support)) {
                return new Resolved(bhr2, clickPoint);
            }
        }
        return null;
    }

    /**
     * True when the player holds a block that can be placed (a real
     * full-cube-capable BlockItem — no torches, no flowers).
     */
    public static boolean holdingPlaceable(ClientPlayerEntity player) {
        return placeableSlot(player) >= 0;
    }

    /** The hotbar slot holding a placeable block, or -1. */
    public static int placeableSlot(ClientPlayerEntity player) {
        if (player == null) return -1;
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            if (isPlaceableBlock(stack)) return i;
        }
        return -1;
    }

    /** A BlockItem that actually places a solid block (no torches/flowers/rails). */
    public static boolean isPlaceableBlock(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof BlockItem bi)) return false;
        // Honesty filter on the default state: has collision or is solid.
        try {
            var state = bi.getBlock().getDefaultState();
            var world = MinecraftClient.getInstance().world;
            if (world == null) return true; // can't verify headless — let vanilla decide
            return state.isSolidBlock(world, BlockPos.ORIGIN)
                || !state.getCollisionShape(world, BlockPos.ORIGIN).isEmpty();
        } catch (Throwable t) {
            return true; // exotic blocks: let vanilla decide at use time
        }
    }

    /**
     * Find + select a placeable block in the hotbar. Returns the slot
     * now selected (the caller then interacts), or -1 when none held.
     */
    public static int selectPlaceable(ClientPlayerEntity player) {
        int slot = placeableSlot(player);
        if (slot >= 0 && player.getInventory().selectedSlot != slot) {
            player.getInventory().selectedSlot = slot;
        }
        return slot;
    }

    /** The best placeable slot for a gap 1-2 blocks ahead-below the player (bridging). */
    public static BlockPos bridgingGap(MinecraftClient mc) {
        if (mc == null || mc.player == null) return null;
        var player = mc.player;
        var look = player.getRotationVec(1.0f);
        // One-ish block ahead, at foot level.
        BlockPos ahead = BlockPos.ofFloored(
            player.getX() + look.x * 1.2,
            player.getY() - 0.6,
            player.getZ() + look.z * 1.2);
        return player.getWorld().getBlockState(ahead).isAir() ? ahead : null;
    }
}
