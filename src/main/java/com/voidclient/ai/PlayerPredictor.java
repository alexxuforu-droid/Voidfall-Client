package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PlayerPredictor (Phase 4B-23): Predicts closest 8 players' positions using pooled Vec3d[20].
 * Tracks position history and velocity to predict future positions for bow aim / PvP accuracy.
 */
public class PlayerPredictor {

    private static PlayerPredictor instance;

    // Pooled prediction arrays to avoid allocation
    private static final int MAX_PREDICTION_TICKS = 20;
    private static final ThreadLocal<Vec3d[]> predictionPool = ThreadLocal.withInitial(() -> new Vec3d[MAX_PREDICTION_TICKS]);

    // Tracked player data
    private final Map<Integer, PlayerTrack> trackedPlayers = new ConcurrentHashMap<>();
    private final int maxTrackedPlayers = 8;

    private PlayerPredictor() {}

    public static PlayerPredictor getInstance() {
        if (instance == null) instance = new PlayerPredictor();
        return instance;
    }

    /** Called every tick to update player tracking */
    public void tick() {
        var mc = MinecraftClient.getInstance();
        if (mc == null) return;
        var player = mc.player;
        var world = mc.world;
        if (player == null || world == null) return;

        // Update existing tracks and remove dead/out-of-range
        trackedPlayers.entrySet().removeIf(entry -> {
            PlayerTrack track = entry.getValue();
            if (!track.isAlive() || track.age > 200) return true;
            track.age++;
            return false;
        });

        // Track closest 8 players within 100 blocks
        var nearby = world.getEntitiesByClass(AbstractClientPlayerEntity.class,
                player.getBoundingBox().expand(100), e -> e != player && e.isAlive());

        nearby.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(player)));
        if (nearby.size() > maxTrackedPlayers) nearby = nearby.subList(0, maxTrackedPlayers);

        for (AbstractClientPlayerEntity target : nearby) {
            int id = target.getId();
            PlayerTrack track = trackedPlayers.computeIfAbsent(id, k -> new PlayerTrack(target));
            track.update(target);
        }
    }

    /** Predict position after flightTime ticks (e.g., arrow flight time) */
    public Vec3d predictPosition(int entityId, int flightTimeTicks) {
        PlayerTrack track = trackedPlayers.get(entityId);
        if (track == null || track.positions.isEmpty()) return null;
        return predictPosition(track, flightTimeTicks);
    }

    /** Predict position for a specific track */
    public Vec3d predictPosition(PlayerTrack track, int flightTimeTicks) {
        if (track.positions.size() < 2) return track.getCurrentPos();

        Vec3d[] pool = predictionPool.get();
        Vec3d current = track.getCurrentPos();
        Vec3d velocity = track.getVelocity();

        // Simple physics: pos + vel * ticks + gravity for falling
        double predX = current.x + velocity.x * flightTimeTicks;
        double predY = current.y + velocity.y * flightTimeTicks;
        double predZ = current.z + velocity.z * flightTimeTicks;

        // Account for gravity if falling
        if (velocity.y < -0.01) {
            predY -= 0.04 * flightTimeTicks * flightTimeTicks / 2.0; // gravity approx
        }

        pool[0] = new Vec3d(predX, predY, predZ);
        return pool[0];
    }

    /** Get full prediction array (up to 20 ticks ahead) */
    public Vec3d[] getPredictionArray(int entityId, int maxTicks) {
        PlayerTrack track = trackedPlayers.get(entityId);
        if (track == null) return new Vec3d[0];

        int ticks = Math.min(maxTicks, MAX_PREDICTION_TICKS);
        Vec3d[] pool = predictionPool.get();
        Vec3d current = track.getCurrentPos();
        Vec3d velocity = track.getVelocity();

        for (int i = 0; i < ticks; i++) {
            int t = i + 1;
            double px = current.x + velocity.x * t;
            double py = current.y + velocity.y * t;
            double pz = current.z + velocity.z * t;
            if (velocity.y < -0.01) py -= 0.04 * t * t / 2.0;
            pool[i] = new Vec3d(px, py, pz);
        }

        return Arrays.copyOf(pool, ticks);
    }

    /** Get all currently tracked players */
    public List<PlayerTrack> getTrackedPlayers() {
        return new ArrayList<>(trackedPlayers.values());
    }

    /** Get best target for bow aim (closest, predictable) */
    public PlayerTrack getBestBowTarget() {
        return trackedPlayers.values().stream()
                .filter(t -> t.positions.size() >= 3) // need history for prediction
                .min(Comparator.comparingDouble(t -> t.getCurrentPos().squaredDistanceTo(
                        MinecraftClient.getInstance().player.getPos())))
                .orElse(null);
    }

    public void clear() { trackedPlayers.clear(); }

    // --- Data Classes ---

    public static class PlayerTrack {
        public final int entityId;
        public final String name;
        public final Deque<Vec3d> positions = new ArrayDeque<>(20);
        public final Deque<Long> timestamps = new ArrayDeque<>(20);
        public int age = 0;
        private Vec3d lastPos;
        private Vec3d velocity = Vec3d.ZERO;

        public PlayerTrack(AbstractClientPlayerEntity entity) {
            this.entityId = entity.getId();
            this.name = entity.getName().getString();
            this.lastPos = entity.getPos();
        }

        public void update(AbstractClientPlayerEntity entity) {
            Vec3d pos = entity.getPos();
            long now = System.currentTimeMillis();

            positions.addLast(pos);
            timestamps.addLast(now);
            if (positions.size() > 20) { positions.removeFirst(); timestamps.removeFirst(); }

            if (lastPos != null) {
                velocity = pos.subtract(lastPos);
            }
            lastPos = pos;
        }

        public Vec3d getCurrentPos() { return lastPos; }
        public Vec3d getVelocity() { return velocity; }
        public double getSpeed() { return velocity.length(); }
        public boolean isAlive() {
            var mc = MinecraftClient.getInstance();
            var world = mc.world;
            if (world == null) return false;
            return world.getEntityById(entityId) != null;
        }
        public int getHistorySize() { return positions.size(); }
    }
}