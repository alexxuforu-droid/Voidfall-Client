package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

/**
 * FollowService: keeps the player pathfinding toward a target player by name.
 * Repeatedly polls every tick and updates the path. Stops on cancel.
 */
public class FollowService {

    private static FollowService instance;
    private final Map<String, Vec3d> lastSeen = new HashMap<>();
    private String followingName = null;
    private long lastUpdate = 0L;
    private static final long UPDATE_INTERVAL_MS = 1000L;

    public static FollowService getInstance() {
        if (instance == null) instance = new FollowService();
        return instance;
    }

    public void startFollowing(String playerName) {
        followingName = playerName;
        lastUpdate = 0L;
    }

    public void stopFollowing() {
        followingName = null;
        lastSeen.clear();
    }

    public boolean isFollowing() {
        return followingName != null;
    }

    public void tick() {
        if (followingName == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null) return;
        PlayerEntity target = null;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p.getName().getString().equalsIgnoreCase(followingName)) {
                target = p; break;
            }
        }
        if (target == null) {
            // Player not online or out of render distance
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastUpdate < UPDATE_INTERVAL_MS) return;
        lastUpdate = now;
        Vec3d pos = target.getPos();
        if (lastSeen.get(followingName) != null && lastSeen.get(followingName).distanceTo(pos) < 4.0) return;
        lastSeen.put(followingName, pos);
        try {
            var pf = com.voidclient.core.PathFinder.getInstance();
            BlockPos targetBlock = new BlockPos((int)Math.floor(pos.x), (int)Math.floor(pos.y), (int)Math.floor(pos.z));
            var playerPos = MinecraftClient.getInstance().player != null
                ? MinecraftClient.getInstance().player.getBlockPos() : targetBlock;
            var path = pf.findPath(playerPos, targetBlock);
            if (path != null && !path.isEmpty()) pf.startPathing(path);
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[FollowService] tick failed: " + e.getMessage());
        }
    }
}