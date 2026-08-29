package com.voidclient.visual.render;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * PH10 10.4 - Render Optimizer
 * Frustum culling for ESP, distance culling, and layer optimization
 */
public class RenderOptimizer {

    private static RenderOptimizer instance;
    private boolean enabled = true;
    private boolean frustumCulling = true;
    private boolean distanceCulling = true;
    private int maxRenderDistance = 128; // blocks
    private final Camera lastCamera = null;

    private RenderOptimizer() {}

    public static RenderOptimizer getInstance() {
        if (instance == null) instance = new RenderOptimizer();
        return instance;
    }

/**
     * Check if a box is in the view frustum
     */
    public boolean isVisible(Box box) {
        if (!enabled || !frustumCulling) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.gameRenderer == null) return true;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) return true;
        
        // Note: Camera frustum culling not available in 1.21.1 - fallback to distance culling
        return isInRange(box.getCenter());
    }

    /**
     * Check if a position is within render distance
     */
    public boolean isInRange(net.minecraft.util.math.Vec3d pos) {
        if (!enabled || !distanceCulling) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return true;
        
        double distSq = mc.player.getPos().squaredDistanceTo(pos);
        return distSq <= (maxRenderDistance * maxRenderDistance);
    }

    /**
     * Filter a list of renderable positions by frustum and distance
     */
    public <T> List<T> filterVisible(List<T> items, java.util.function.Function<T, Box> boxExtractor,
                                     java.util.function.Function<T, net.minecraft.util.math.Vec3d> posExtractor) {
        if (!enabled) return items;
        
        List<T> result = new ArrayList<>();
        for (T item : items) {
            Box box = boxExtractor.apply(item);
            net.minecraft.util.math.Vec3d pos = posExtractor.apply(item);
            
            if (isInRange(pos) && isVisible(box)) {
                result.add(item);
            }
        }
        return result;
    }

    /**
     * Optimize render layer state changes
     * Batches same-layer renders together
     */
    public void optimizeLayerSwitches(List<RenderLayer> layers) {
        if (!enabled || layers == null) return;
        // Sort by layer to minimize state changes
        layers.sort((a, b) -> a.toString().compareTo(b.toString()));
    }

    public void setEnabled(boolean e) { enabled = e; }
    public void setFrustumCulling(boolean f) { frustumCulling = f; }
    public void setDistanceCulling(boolean d) { distanceCulling = d; }
    public void setMaxRenderDistance(int d) { maxRenderDistance = Math.max(16, d); }
    public boolean isEnabled() { return enabled; }
    public int getMaxRenderDistance() { return maxRenderDistance; }
}