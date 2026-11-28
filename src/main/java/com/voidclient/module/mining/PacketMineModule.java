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

import java.util.HashMap;
import java.util.Map;

/**
 * Packet Mine — 7.0.0 EVENT HORIZON P1.6: rebuilt as the paced, crosshair-
 * targeted breaker.
 *
 * <p>Before: cube-scanned around the player, queued EVERY block in range,
 * fired START+STOP pairs in one tick (with a placebo "spoof progress" loop
 * that wrote the same client field ten times and sent nothing). Now:</p>
 * <ul>
 *   <li>targets the CROSSHAIR block, acquired on left-click-style hold</li>
 *   <li>sends START once, then waits the number of ticks an honest client
 *       would need (vanilla formula, {@link BreakMath}) before sending STOP</li>
 *   <li>ABORT is sent when the crosshair drifts off-target or the module
 *       is disabled — servers see a canceled swing, not a dropped one</li>
 *   <li>hardness &lt; 0 and bedrock-family blocks are refused outright</li>
 * </ul>
 */
public class PacketMineModule extends Module {

    /** One in-flight break. At most one — the honest client swings one pickaxe. */
    private BlockPos activePos;
    private Direction activeFace;
    private int ticksRemaining;
    private final Map<BlockPos, Long> recentlyMined = new HashMap<>();

    public PacketMineModule() {
        super("Packet Mine", "Mines the crosshair block at honest vanilla speed, sending the break packet only when the swing timer completes; aborts cleanly if you look away", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        // 7.0.0 P0.1: dead internal "enabled" toggle deleted (never read).
        addSetting(ModuleSetting.number("range", "Range", "Crosshair reach distance", 4, 10, 6));
        addSetting(ModuleSetting.toggle("requireHarvest", "Require Harvest", "Refuse blocks your tool tier can't harvest", true));
        addSetting(ModuleSetting.number("delay", "Delay", "Extra ticks of pause between completed breaks", 0, 5, 2));
        addSetting(ModuleSetting.toggle("noRepeat", "No Repeat", "Each block only once (no re-fire loop while held)", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Packet Mine enabled (crosshair, vanilla-paced)");
        reset();
    }

    @Override
    public void onDisable() {
        // 7.0.0 P1.6: ABORT the in-flight break — never leave a START
        // dangling when the module turns off mid-swing.
        abortActive();
        reset();
        VoidClientMod.LOGGER.info("Packet Mine disabled");
    }

    private void reset() {
        activePos = null;
        activeFace = null;
        ticksRemaining = 0;
        recentlyMined.clear();
    }

    private void abortActive() {
        if (activePos == null) return;
        PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, activePos, activeFace != null ? activeFace : Direction.DOWN));
        activePos = null;
        activeFace = null;
        ticksRemaining = 0;
    }

    @Override
    public void onTick() {
        if (player == null) return;
        World world = player.getWorld();
        if (world == null) return;

        // Progress the in-flight swing first.
        if (activePos != null) {
            // Target validity: still there, still the crosshair block.
            BlockHitResult hit = BreakMath.raycastBlock(player, getNumber("range"));
            boolean stillTargeted = hit != null && hit.getBlockPos().equals(activePos);
            BlockState state = world.getBlockState(activePos);
            if (state.isAir()) {
                // Server (or a lucky vanilla swing) finished it — clean slate.
                activePos = null;
                ticksRemaining = 0;
                return;
            }
            if (!stillTargeted) {
                abortActive();
                return;
            }

            ticksRemaining--;
            if (ticksRemaining > 0) return;

            // Swing timer complete — the honest STOP.
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, activePos, activeFace));
            player.swingHand(Hand.MAIN_HAND);
            com.voidclient.core.WorldScanner.getInstance().invalidateChunk(activePos);
            recentlyMined.put(activePos.toImmutable(), System.currentTimeMillis());
            activePos = null;
            ticksRemaining = -Math.max(0, getNumber("delay")); // pause window
            return;
        }

        // Pause window between breaks.
        if (ticksRemaining < 0) {
            ticksRemaining++;
            return;
        }

        // Acquire the crosshair block.
        BlockHitResult hit = BreakMath.raycastBlock(player, getNumber("range"));
        if (hit == null) return;
        BlockPos pos = hit.getBlockPos();
        if (!isMinable(world, pos)) return;
        if (getToggle("noRepeat") && wasRecentlyMined(pos)) return;

        BlockState state = world.getBlockState(pos);
        ItemStack tool = player.getMainHandStack();
        boolean canHarvest = !state.isToolRequired() || tool.isSuitableFor(state);

        // Instant-break blocks complete on the first tick (vanilla condition).
        if (BreakMath.instaBreak(state.getHardness(world, pos), tool.getMiningSpeedMultiplier(state), canHarvest)) {
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, hit.getSide()));
            PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, hit.getSide()));
            player.swingHand(Hand.MAIN_HAND);
            com.voidclient.core.WorldScanner.getInstance().invalidateChunk(pos);
            recentlyMined.put(pos.toImmutable(), System.currentTimeMillis());
            return;
        }

        // Paced break: START now, STOP after the honest tick count.
        int ticks = BreakMath.breakTicks(state.getHardness(world, pos), tool.getMiningSpeedMultiplier(state), canHarvest);
        if (ticks < 0) return; // unbreakable
        activePos = pos.toImmutable();
        activeFace = hit.getSide();
        ticksRemaining = Math.max(1, ticks);
        PacketInterceptor.getInstance().injectOutgoing(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, activePos, activeFace));
    }

    private boolean isMinable(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;
        if (state.getBlock() == Blocks.BEDROCK
            || state.getBlock() == Blocks.END_PORTAL_FRAME
            || state.getBlock() == Blocks.BARRIER) return false;
        if (state.getHardness(world, pos) < 0) return false;
        if (getToggle("requireHarvest")) {
            ItemStack tool = player.getMainHandStack();
            if (state.isToolRequired() && !tool.isSuitableFor(state)) return false;
        }
        return true;
    }

    private boolean wasRecentlyMined(BlockPos pos) {
        long now = System.currentTimeMillis();
        recentlyMined.entrySet().removeIf(e -> now - e.getValue() > 3000);
        return recentlyMined.containsKey(pos);
    }
}
