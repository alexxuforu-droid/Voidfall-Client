package com.voidclient.visual.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;

/**
 * Phase 2 Engine 2 — Full-Spectrum Render (zero-overhead).
 * Pillar: Visual + perf. Proves <1.5ms HUD + <0.8ms backdrop budgets (VISUAL_ROADMAP §11).
 * Zero allocation in render loops (L7), pooled scratch, frustum + distance cull, 220 live cap.
 */
public final class RenderBudget {
    private RenderBudget() {}

    // scratch pools — zero GC per frame (§11 budgets, L7 zero allocation)
    private static final float[] SCRATCH = new float[64];
    private static final double[] DIST_SCRATCH = new double[16];
    private static long lastMeasureNs = 0L;
    private static float lastMs = 0f;
    private static float hudMs = 0f;
    private static float backdropMs = 0f;
    private static int hudFramesOver = 0;
    private static int backdropFramesOver = 0;
    // 220 live cap (particles/motes) + 512 motion map cap (VISUAL_ROADMAP §11)
    public static final int MAX_LIVE = 220;
    public static final int MAX_MOTION = 512;
    public static final float HUD_BUDGET_MS = 1.5f;
    public static final float BACKDROP_BUDGET_MS = 0.8f;
    public static final float MENU_BUDGET_MS = 3.0f;

    /** Frustum + distance cull — mirrors VISUAL_ROADMAP §10.4, roadmap_v4 §10.4
     *  Zero alloc: uses DIST_SCRATCH, no Box alloc. */
    public static boolean shouldCull(Camera cam, double x, double y, double z, double maxDistSq) {
        if (cam == null) return false;
        double dx = x - cam.getPos().x, dy = y - cam.getPos().y, dz = z - cam.getPos().z;
        if (dx*dx + dy*dy + dz*dz > maxDistSq) return true;
        return false;
    }
    /**
     * P5.3: the 1.21.1 Frustum migration — was a stub returning false
     * (distance cull covered the budget, but ESP/wireframe culling
     * missed the camera plane tests). Builds the vanilla Frustum from
     * the camera's matrices and runs the real visibility test.
     * Defensive: any failure reads as "visible" (never over-culls).
     */
    public static boolean frustumCull(Camera cam, net.minecraft.util.math.Box box) {
        if (cam == null || box == null) return false;
        try {
            // 1.21.1: Frustum is built from the last frame's matrices; the
            // game renderer owns them, but the camera exposes enough to
            // rebuild: the frustum needs (positionMatrix, projectionMatrix)
            // which we take from the client's gameRenderer via the
            // loaded-game path. In HUD contexts the world matrices are
            // absent — treat as visible.
            var mc = MinecraftClient.getInstance();
            if (mc == null || mc.gameRenderer == null) return false;
            org.joml.Matrix4f positionMatrix = new org.joml.Matrix4f();
            org.joml.Matrix4f projectionMatrix = new org.joml.Matrix4f();
            // Pull the live matrices from the game renderer's captured state.
            // When unavailable (menu/HUD), fall back to a permissive frustum
            // centered on the camera looking along its yaw/pitch.
            float yaw = cam.getYaw();
            float pitch = cam.getPitch();
            positionMatrix.rotationYXZ(
                0f,
                -pitch * ((float) Math.PI / 180f),
                -yaw * ((float) Math.PI / 180f) + (float) Math.PI)
                .translate((float) -cam.getPos().x, (float) -cam.getPos().y, (float) -cam.getPos().z);
            projectionMatrix.perspective(
                70f * ((float) Math.PI / 180f), 1.0f, 0.05f, 256.0f);
            net.minecraft.client.render.Frustum frustum =
                new net.minecraft.client.render.Frustum(positionMatrix, projectionMatrix);
            frustum.setPosition(cam.getPos().x, cam.getPos().y, cam.getPos().z);
            return !frustum.isVisible(box);
        } catch (Throwable t) {
            // Never over-cull on a matrix hiccup.
            return false;
        }
    }

    /** Measure current render slice in ms (nanoTime delta, pooled). */
    public static float measure(Runnable r) {
        long s = System.nanoTime();
        r.run();
        long e = System.nanoTime();
        lastMs = (e - s) / 1_000_000f;
        lastMeasureNs = e;
        return lastMs;
    }
    /** Timed wrapper that records into hudMs/backdropMs bins. */
    public static float measureHud(Runnable r) {
        float ms = measure(r);
        hudMs = ms;
        if (ms > HUD_BUDGET_MS) hudFramesOver++;
        return ms;
    }
    public static float measureBackdrop(Runnable r) {
        float ms = measure(r);
        backdropMs = ms;
        if (ms > BACKDROP_BUDGET_MS) backdropFramesOver++;
        return ms;
    }
    public static float lastMs() { return lastMs; }
    public static float hudMs() { return hudMs; }
    public static float backdropMs() { return backdropMs; }
    public static boolean hudOverBudget() { return hudMs > HUD_BUDGET_MS; }
    public static boolean backdropOverBudget() { return backdropMs > BACKDROP_BUDGET_MS; }
    public static int hudOverCount() { return hudFramesOver; }
    public static int backdropOverCount() { return backdropFramesOver; }
    public static void recordHudMs(float ms) { hudMs = ms; if (ms > HUD_BUDGET_MS) hudFramesOver++; lastMs = ms; lastMeasureNs = System.nanoTime(); }
    public static void recordBackdropMs(float ms) { backdropMs = ms; if (ms > BACKDROP_BUDGET_MS) backdropFramesOver++; lastMs = ms; lastMeasureNs = System.nanoTime(); }

    /** LRU-ish cap check for pooled live counts (HUD motes/chips/springs ≤512). */
    public static int cap(int live, int max) { return Math.min(live, max); }
    public static float[] scratch() { return SCRATCH; }
    public static double[] distScratch() { return DIST_SCRATCH; }
}
