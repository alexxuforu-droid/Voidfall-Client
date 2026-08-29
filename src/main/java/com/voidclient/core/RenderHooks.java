package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 0.3 — Render Hook System
 * Hooks into VertexConsumerProvider, WorldRenderer, and EntityRenderer for ESP/Chams/X-Ray.
 * Shader-based outline rendering for Chams, frustum-culled ESP, X-Ray block filtering.
 */
public final class RenderHooks {

    private static RenderHooks instance;
    private boolean espEnabled = false;
    private boolean chamsEnabled = false;
    private boolean xrayEnabled = false;
    private final Map<Entity, ESPData> espEntities = new ConcurrentHashMap<>();
    private final Set<BlockPos> xrayBlocks = ConcurrentHashMap.newKeySet();
    private final Set<BlockPos> highlightedBlocks = ConcurrentHashMap.newKeySet();
    private final Map<String, Object> shaders = new HashMap<>();
    private int maxEspDistance = 200;
    private boolean frustumCulling = true;

    private RenderHooks() {
        loadShaders();
    }

    public static RenderHooks getInstance() {
        if (instance == null) instance = new RenderHooks();
        return instance;
    }

    private void loadShaders() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.getResourceManager() != null) {
                // Shaders loaded on demand
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("Failed to preload shaders", e);
        }
    }

    // === ESP ===

    public void setEspEnabled(boolean enabled) { this.espEnabled = enabled; if (!enabled) espEntities.clear(); }
    public boolean isEspEnabled() { return espEnabled; }
    public void setMaxEspDistance(int distance) { this.maxEspDistance = distance; }
    public void setFrustumCulling(boolean enabled) { this.frustumCulling = enabled; }

    public void registerEntity(Entity entity, float r, float g, float b, float a, boolean tracer, boolean box, boolean skeleton) {
        if (!espEnabled) return;
        Vec3d pos = entity.getPos();
        if (MinecraftClient.getInstance().player != null) {
            double distSq = MinecraftClient.getInstance().player.squaredDistanceTo(pos);
            if (distSq > maxEspDistance * maxEspDistance) return;
        }
        espEntities.put(entity, new ESPData(r, g, b, a, tracer, box, skeleton));
    }

    public void unregisterEntity(Entity entity) {
        espEntities.remove(entity);
    }

    public void clearEsp() { espEntities.clear(); }

    public Collection<ESPData> getEspEntities() { return Collections.unmodifiableCollection(espEntities.values()); }

    // === Chams ===

    public void setChamsEnabled(boolean enabled) { this.chamsEnabled = enabled; }
    public boolean isChamsEnabled() { return chamsEnabled; }

    /** Called from EntityRendererMixin to render chams outline */
    public void renderChamsOutline(EntityRenderer<?> renderer, Entity entity, net.minecraft.client.util.math.MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        if (!chamsEnabled) return;
        if (!(entity instanceof LivingEntity)) return;

        ESPData data = espEntities.get(entity);
        if (data == null || !data.chams) return;

        try {
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(519);
            RenderSystem.disableCull();
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("Chams render failed", e);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthFunc(515);
        }
    }

    // === X-Ray ===

    public void setXrayEnabled(boolean enabled) { this.xrayEnabled = enabled; if (!enabled) xrayBlocks.clear(); }
    public boolean isXrayEnabled() { return xrayEnabled; }

    public void addXrayBlock(BlockPos pos) { xrayBlocks.add(pos.toImmutable()); }
    public void removeXrayBlock(BlockPos pos) { xrayBlocks.remove(pos.toImmutable()); }
    public void clearXrayBlocks() { xrayBlocks.clear(); }
    public Set<BlockPos> getXrayBlocks() { return Collections.unmodifiableSet(xrayBlocks); }

    public boolean shouldRenderBlock(BlockPos pos) {
        if (!xrayEnabled) return true;
        return xrayBlocks.contains(pos.toImmutable());
    }

    // === Block Highlight ===

    public void addHighlight(BlockPos pos) { highlightedBlocks.add(pos.toImmutable()); }
    public void removeHighlight(BlockPos pos) { highlightedBlocks.remove(pos.toImmutable()); }
    public void clearHighlights() { highlightedBlocks.clear(); }
    public Set<BlockPos> getHighlights() { return Collections.unmodifiableSet(highlightedBlocks); }

    // === Shader Management ===

    public Object getShader(String name) {
        return shaders.computeIfAbsent(name, n -> {
            try {
                return RenderSystem.getShader();
            } catch (Exception e) {
                return null;
            }
        });
    }

    // === Data Classes ===

    public static class ESPData {
        public final float r, g, b, a;
        public final boolean tracer;
        public final boolean box;
        public final boolean skeleton;
        public final boolean chams;

        public ESPData(float r, float g, float b, float a, boolean tracer, boolean box, boolean skeleton) {
            this.r = r; this.g = g; this.b = b; this.a = a;
            this.tracer = tracer; this.box = box; this.skeleton = skeleton;
            this.chams = false;
        }

        public ESPData(float r, float g, float b, float a, boolean tracer, boolean box, boolean skeleton, boolean chams) {
            this.r = r; this.g = g; this.b = b; this.a = a;
            this.tracer = tracer; this.box = box; this.skeleton = skeleton;
            this.chams = chams;
        }
    }

    // === Frustum Culling Helper ===

    public boolean isInFrustum(Vec3d pos, double radius) {
        if (!frustumCulling) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.gameRenderer == null) return true;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) return true;
        // Simplified frustum check - just distance based for now
        Vec3d camPos = camera.getPos();
        return camPos.squaredDistanceTo(pos) < (radius + 50) * (radius + 50);
    }
}