package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.core.BreakMath;
import com.voidclient.core.PacketInterceptor;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

/**
 * Instant Mine — 7.0.0 EVENT HORIZON P1.6: rebuilt as the honest one-hit
 * module.
 *
 * <p>Before: cube-scanned around the player, queued every block in range,
 * fired START+STOP in one tick regardless of hardness — a burst no honest
 * client can produce. Now it targets the CROSSHAIR, checks the vanilla
 * insta-break condition ({@link BreakMath}: tool speed &gt;= hardness × 30
 * with a harvesting tool), and only then sends the one-hit packet pair.
 * Blocks that need real breaking time are honestly refused (Packet Mine's
 * paced path handles those). Multi mode pierces along the look ray up to
 * maxBlocks — the cells the pickaxe would actually sweep — not a cube.</p>
 */
public class InstantMineModule extends Module {

    private int mineCooldown = 0;
    private final Queue<BlockPos> breakQueue = new ArrayDeque<>();

    public InstantMineModule() {
        // 7.0.0 P0.4: honest description — the old one claimed injector
        // backing that never existed (the fast-break gates were dead code
        // on an unregistered module).
        super("Instant Mine", "One-hits the block you're looking at when your tool could honestly one-hit it (vanilla insta-break math); Multi pierces along the look ray", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: the internal "enabled" toggle is DELETED — the UI
        // toggle is the one true toggle (the old duplicate defaulted OFF).
        addSetting(ModuleSetting.number("range", "Range", "Crosshair reach distance", 4, 10, 6));
        addSetting(ModuleSetting.toggle("multi", "Multi-Block", "Pierce along the look ray (up to Max Blocks)", false));
        addSetting(ModuleSetting.number("maxBlocks", "Max Blocks", "Max cells pierced per activation", 1, 6, 2));
        addSetting(ModuleSetting.number("delay", "Delay", "Ticks between one-hits", 0, 5, 2));
        addSetting(ModuleSetting.toggle("requireHarvest", "Require Harvest", "Refuse drops you couldn't get honestly (tool tier check)", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Instant Mine enabled (crosshair, vanilla insta-break math)");
        mineCooldown = 0;
        breakQueue.clear();
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Instant Mine disabled");
        breakQueue.clear();
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (mineCooldown > 0) { mineCooldown--; return; }

        // Pace the queue one cell per delay window.
        if (!breakQueue.isEmpty()) {
            BlockPos pos = breakQueue.poll();
            if (instantBreak(pos)) {
                mineCooldown = Math.max(1, getNumber("delay"));
            }
            return;
        }

        // Re-acquire from the crosshair each window.
        acquireFromCrosshair();
    }

    private void acquireFromCrosshair() {
        BlockHitResult hit = BreakMath.raycastBlock(player, getNumber("range"));
        if (hit == null) return;

        World world = player.getWorld();
        BlockPos first = hit.getBlockPos();
        if (!isOneHittable(world, first)) return;

        breakQueue.add(first);

        if (getToggle("multi")) {
            List<BlockPos> pierce = BreakMath.rayPiercingPositions(
                player, player.getEyePos(), getNumber("range"), getNumber("maxBlocks"));
            for (BlockPos pos : pierce) {
                if (pos.equals(first)) continue;
                if (isOneHittable(world, pos)) breakQueue.add(pos);
            }
        }
    }

    /** The vanilla insta-break gate: hardness, tool speed, and harvest tier. */
    private boolean isOneHittable(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;
        if (state.getBlock() == Blocks.BEDROCK) return false;

        ItemStack tool = player.getMainHandStack();
        boolean canHarvest = state.isToolRequired() ? tool.isSuitableFor(state) : true;
        if (getToggle("requireHarvest") && !canHarvest) return false;

        float toolSpeed = tool.getMiningSpeedMultiplier(state);
        return BreakMath.instaBreak(state.getHardness(world, pos), toolSpeed, canHarvest);
    }

    private boolean instantBreak(BlockPos pos) {
        World world = player.getWorld();
        if (world == null) return false;

        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;

        // Re-check at fire time — the window may have moved the target.
        if (!isOneHittable(world, pos)) return false;

        Direction dir = faceFromEye(pos);
        PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir));
        PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir));

        player.swingHand(Hand.MAIN_HAND);
        com.voidclient.core.WorldScanner.getInstance().invalidateChunk(pos);
        return true;
    }

    /** The honest hit face: the side of the block the eyes are on. */
    private Direction faceFromEye(BlockPos pos) {
        var eye = player.getEyePos();
        var center = net.minecraft.util.math.Vec3d.ofCenter(pos);
        var d = center.subtract(eye);
        double ax = Math.abs(d.x), ay = Math.abs(d.y), az = Math.abs(d.z);
        if (ay >= ax && ay >= az) return d.y > 0 ? Direction.UP : Direction.DOWN;
        if (ax >= az) return d.x > 0 ? Direction.EAST : Direction.WEST;
        return d.z > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}
