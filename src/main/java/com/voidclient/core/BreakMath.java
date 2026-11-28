package com.voidclient.core;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * 7.0.0 EVENT HORIZON P1.6 — the honest break math shared by the two
 * targeted mining modules (Instant Mine, Packet Mine).
 *
 * <p>Before this: both modules cube-scanned around the player, queued every
 * block in range, and fired a START+STOP pair in the same tick — a burst
 * the server sees as teleporting pickaxe swings. The speed of an honest
 * client is decided by vanilla's own formula, so that formula lives here:</p>
 *
 * <ul>
 *   <li>progress per tick = toolSpeed / hardness / (canHarvest ? 30 : 100)</li>
 *   <li>insta-break when toolSpeed >= hardness * 30 (canHarvest)</li>
 *   <li>hardness &lt; 0 (bedrock &amp; friends) = unbreakable, forever</li>
 * </ul>
 *
 * <p>The tick math is pure and headless-testable; the raycast is the game's
 * own (eye → range along the look vector, collider shapes, no fluids).</p>
 */
public final class BreakMath {

    private BreakMath() {}

    /**
     * True when an honest client one-hits this block: the vanilla
     * insta-break condition (progress-per-tick >= 1 with a harvesting tool).
     */
    public static boolean instaBreak(float hardness, float toolSpeed, boolean canHarvest) {
        return hardness >= 0 && canHarvest && toolSpeed >= hardness * 30f;
    }

    /**
     * Total ticks an honest client needs to finish this block, or 0 for
     * insta-break, or -1 for unbreakable (hardness < 0).
     */
    public static int breakTicks(float hardness, float toolSpeed, boolean canHarvest) {
        if (hardness < 0) return -1;
        if (instaBreak(hardness, toolSpeed, canHarvest)) return 0;
        float divisor = canHarvest ? 30f : 100f;
        return (int) Math.ceil(hardness * divisor / Math.max(0.05f, toolSpeed));
    }

    /**
     * The crosshair block within an extended range: eye → look vector * range,
     * the game's own collider raycast. Null on miss (air/fluid to the max
     * distance). The hit side is the honest face for break packets.
     */
    public static BlockHitResult raycastBlock(ClientPlayerEntity player, double range) {
        if (player == null || player.getWorld() == null) return null;
        Vec3d eye = player.getEyePos();
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(range));
        RaycastContext ctx = new RaycastContext(eye, end,
            RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, player);
        BlockHitResult hit = player.getWorld().raycast(ctx);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return null;
        return hit;
    }

    /** The next block centers along the look ray past `from`, for piercing multi-breaks. */
    public static java.util.List<net.minecraft.util.math.BlockPos> rayPiercingPositions(
            ClientPlayerEntity player, Vec3d from, double range, int max) {
        java.util.List<net.minecraft.util.math.BlockPos> out = new java.util.ArrayList<>();
        if (player == null || max <= 0) return out;
        Vec3d dir = player.getRotationVec(1.0f);
        var seen = new java.util.HashSet<net.minecraft.util.math.BlockPos>();
        // step along the ray in 0.5-block increments, collecting distinct cells
        for (double d = 0.25; d <= range; d += 0.5) {
            Vec3d at = from.add(dir.multiply(d));
            net.minecraft.util.math.BlockPos pos = net.minecraft.util.math.BlockPos.ofFloored(at);
            if (seen.add(pos)) {
                out.add(pos);
                if (out.size() >= max) break;
            }
        }
        return out;
    }
}
