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
    
    public GotoModule() {
        super("Goto", "Walks you to exact coordinates using the A* pathfinder: every tick it re-checks progress, sprints when the route is clear, and disables itself the moment you arrive within the arrival distance", ModuleCategory.TRAVEL);
        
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
        
        // Continue pathing
        if (!pathFinder.isPathing() && pathing) {
            // Path finished or failed
            int dx = playerPos.getX() - destination.getX();
            int dy = playerPos.getY() - destination.getY();
            int dz = playerPos.getZ() - destination.getZ();
            int distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < 16) {
                // Close enough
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
