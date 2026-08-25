package com.voidclient.visual.render;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * roadmap_v4 5.5 — Waypoints: JSON persistence, death auto-create, world
 * pillars. Renders independently of the ESP toggle. Cyan, black-lock compliant.
 */
public class WaypointManager {

    public static class Waypoint {
        public String name;
        public double x, y, z;
        public long createdAt;
    }

    private static WaypointManager instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final List<Waypoint> points = new ArrayList<>();
    private boolean loaded;
    private boolean deathFired;

    private WaypointManager() {}

    public static WaypointManager getInstance() {
        if (instance == null) instance = new WaypointManager();
        return instance;
    }

    private Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidfall/waypoints.json");
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) {
                List<Waypoint> d = GSON.fromJson(Files.readString(file()),
                    new TypeToken<List<Waypoint>>() {}.getType());
                if (d != null) points.addAll(d);
            }
        } catch (Exception e) {
            com.voidclient.VoidClientMod.LOGGER.warn("[VOIDFALL] waypoint load failed", e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(points));
        } catch (IOException e) {
            com.voidclient.VoidClientMod.LOGGER.warn("[VOIDFALL] waypoint save failed", e);
        }
    }

    public void addHere(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        Waypoint w = new Waypoint();
        w.name = (name == null || name.isBlank())
            ? "wp-" + java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HHmm")) : name;
        w.x = mc.player.getX();
        w.y = mc.player.getY();
        w.z = mc.player.getZ();
        w.createdAt = System.currentTimeMillis();
        points.add(w);
        save();
    }

    public void addAt(String name, double x, double y, double z) {
        Waypoint w = new Waypoint();
        w.name = name;
        w.x = x;
        w.y = y;
        w.z = z;
        w.createdAt = System.currentTimeMillis();
        points.add(w);
        save();
    }

    public List<Waypoint> list() {
        load();
        return points;
    }

    public void clear() {
        points.clear();
        save();
    }

    /** Death auto-create — called once per client tick. */
    public void tick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            deathFired = false;
            return;
        }
        if (mc.player.isDead() && !deathFired) {
            deathFired = true;
            load();
            addHere("death");
            com.voidclient.notification.NotificationManager.getInstance()
                .warning("Death waypoint created");
        }
        if (!mc.player.isDead()) deathFired = false;
    }

    /** World-space pillars: 4 corner lines + base square, 256-block range. */
    public void renderWorld(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        load();
        if (points.isEmpty()) return;
        Vec3d cam = camera.getPos();
        VertexConsumer cons = vertexConsumers.getBuffer(RenderLayer.getLines());
        MatrixStack.Entry entry = matrices.peek();
        float r = 0f, g = 0.83f, b = 0.67f;

        for (Waypoint w : points) {
            if (mc.player.squaredDistanceTo(w.x, w.y, w.z) > 256 * 256) continue;
            float top = (float) (w.y + 6 - cam.y);
            float bx = (float) (w.x - cam.x);
            float bz = (float) (w.z - cam.z);
            float by = (float) (w.y - cam.y);
            float o = 0.35f;
            // pillar corners
            line(cons, entry, bx - o, by, bz - o, bx - o, top, bz - o, r, g, b);
            line(cons, entry, bx + o, by, bz - o, bx + o, top, bz - o, r, g, b);
            line(cons, entry, bx - o, by, bz + o, bx - o, top, bz + o, r, g, b);
            line(cons, entry, bx + o, by, bz + o, bx + o, top, bz + o, r, g, b);
            // base square
            line(cons, entry, bx - o, by, bz - o, bx + o, by, bz - o, r, g, b);
            line(cons, entry, bx + o, by, bz - o, bx + o, by, bz + o, r, g, b);
            line(cons, entry, bx + o, by, bz + o, bx - o, by, bz + o, r, g, b);
            line(cons, entry, bx - o, by, bz + o, bx - o, by, bz - o, r, g, b);
        }
    }

    private static void line(VertexConsumer cons, MatrixStack.Entry entry,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float r, float g, float b) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = 0f, ny = 1f, nz = 0f;
        if (len > 1e-5) { nx = dx / len; ny = dy / len; nz = dz / len; }
        cons.vertex(entry.getPositionMatrix(), x1, y1, z1).color(r, g, b, 0.9f).normal(entry, nx, ny, nz);
        cons.vertex(entry.getPositionMatrix(), x2, y2, z2).color(r, g, b, 0.9f).normal(entry, nx, ny, nz);
    }
}
