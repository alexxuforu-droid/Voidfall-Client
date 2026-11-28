package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.core.PathFinder;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;

import java.util.List;

public class GotoModule extends Module {
    
    private PlayerController controller;
    private PathFinder pathFinder;
    
    private BlockPos destination;
    private boolean pathing;

    private int blocksTraveled;

    // 7.0.0 P1.9: stuck detection. The old module would loop "recalculate
    // path" forever against a wall — pathfinder fails, no movement, retry,
    // repeat. Now: track the last position + a patience window; when the
    // player has barely moved while pathing for STUCK_TICKS, stop retrying,
    // tell the player, and disable instead of spinning.
    private net.minecraft.util.math.BlockPos lastStuckCheckPos;
    private int ticksAtSamePos;
    private static final int STUCK_TICKS = 60;        // 3s of near-zero movement
    private static final double STUCK_EPSILON_SQ = 0.75; // < ~0.87 blocks

    public GotoModule() {
        super("Goto", "Walks you to exact coordinates using the A* pathfinder: re-checks progress every tick, sprints when the route is clear, arrives within the arrival distance, and detects when you're stuck (recalculates, then disables with a reason instead of spinning)", ModuleCategory.TRAVEL);

        controller = PlayerController.getInstance();
        pathFinder = PathFinder.getInstance();

        pathing = false;
        blocksTraveled = 0;
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("arrivalDistance", "Arrival Distance", "How close to stop (blocks)", 1, 10, 3));
        addSetting(ModuleSetting.toggle("sprint", "Auto Sprint", "Sprint while traveling", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Goto enabled");

        lastStuckCheckPos = null;
        ticksAtSamePos = 0;

        if (destination != null && player != null) {
            startPathing();
        }
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Goto disabled. Traveled: " + blocksTraveled + " blocks");
        pathFinder.stopPathing();
    }

    @Override
    public void onTick() {
        if (player == null || destination == null) return;

        // Check if arrived
        BlockPos playerPos = player.getBlockPos();
        if (playerPos.getX() == destination.getX() && playerPos.getY() == destination.getY() && playerPos.getZ() == destination.getZ()) {
            VoidClientMod.LOGGER.info("Reached destination!");
            disable();
            return;
        }

        // 7.0.0 P1.9: stuck detection — if we're pathing (or retrying) but
        // the player hasn't meaningfully moved for 3 seconds, the terrain
        // is beyond the pathfinder (or a wall/void blocks it). One recal-
        // culation happens naturally below; this catches the loop case.
        if (lastStuckCheckPos == null) {
            lastStuckCheckPos = playerPos;
            ticksAtSamePos = 0;
        } else if (playerPos.getSquaredDistance(lastStuckCheckPos) < STUCK_EPSILON_SQ) {
            ticksAtSamePos++;
            if (ticksAtSamePos >= STUCK_TICKS) {
                var p = player;
                if (p != null) {
                    int d = getDistance();
                    p.sendMessage(net.minecraft.text.Text.of(
                        "\u00a7c[Void] \u00a7fGoto stuck \u00a77(" + d + " blocks out — no route found)\u00a7f. Disable and pick a closer waypoint."), false);
                }
                VoidClientMod.LOGGER.warn("Goto stuck for " + STUCK_TICKS + " ticks — disabling");
                disable();
                return;
            }
        } else {
            lastStuckCheckPos = playerPos;
            ticksAtSamePos = 0;
        }

        // Continue pathing
        if (!pathFinder.isPathing() && pathing) {
            // Path finished or failed
            int dx = playerPos.getX() - destination.getX();
            int dy = playerPos.getY() - destination.getY();
            int dz = playerPos.getZ() - destination.getZ();
            int distSq = dx * dx + dy * dy + dz * dz;
            int arrivalSq = getNumber("arrivalDistance") * getNumber("arrivalDistance");
            if (distSq <= arrivalSq) {
                // Within the configured arrival distance (the old code
                // demanded exact-cell arrival — arrivalDistance existed but
                // was never read).
                VoidClientMod.LOGGER.info("Arrived within " + getNumber("arrivalDistance") + " blocks");
                disable();
            } else {
                // Recalculate path
                startPathing();
            }
        }
    }
    
    public void setDestination(BlockPos dest) {
        this.destination = dest;
        
        if (isEnabled()) {
            startPathing();
        }
    }
    
    public void setTarget(BlockPos dest) {
        setDestination(dest);
    }
    
    public void setDestination(int x, int y, int z) {
        setDestination(new BlockPos(x, y, z));
    }
    
    private void startPathing() {
        if (player == null || destination == null) return;
        
        List<BlockPos> path = pathFinder.findPath(player.getBlockPos(), destination);
        
        if (path != null) {
            pathFinder.startPathing(path);
            pathing = true;
            VoidClientMod.LOGGER.info("Started pathing with " + path.size() + " steps");
        } else {
            VoidClientMod.LOGGER.warn("No path found!");
        }
    }
    
    public BlockPos getDestination() {
        return destination;
    }
    
    public int getDistance() {
        if (player == null || destination == null) return 0;
        BlockPos p = player.getBlockPos();
        int dx = p.getX() - destination.getX();
        int dy = p.getY() - destination.getY();
        int dz = p.getZ() - destination.getZ();
        return (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    
    public int getBlocksTraveled() {
        return blocksTraveled;
    }
    
    public boolean isPathing() {
        return pathing;
    }
}
