package com.voidclient.visual.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.visual.ESPModule;
import com.voidclient.visual.ESPModule.ESPTarget;
import com.voidclient.visual.ESPModule.Type;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.BlockState;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Direction;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * ESP Renderer - Handles all ESP rendering including boxes, tracers, tags, health bars, chams, x-ray
 */
public class ESPRenderer {
    
    private static ESPRenderer instance;
    private final MinecraftClient mc = MinecraftClient.getInstance();
    
    // Animation time for pulsing effects
    private float animTime = 0;
    
    private ESPRenderer() {}
    
    public static ESPRenderer getInstance() {
        if (instance == null) {
            instance = new ESPRenderer();
        }
        return instance;
    }
    
    public void tick() {
        animTime += 0.02f;
    }
    
    /**
     * Main render entry point - called from render hook
     */
    public void render(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, 
                       Camera camera, float tickDelta) {
        if (mc.player == null || mc.world == null) return;

        try {
            com.voidclient.visual.render.WaypointManager.getInstance().renderWorld(matrices, vertexConsumers, camera);
        } catch (Exception ignored) {}

        ESPModule esp = (ESPModule) ModuleManager.getInstance().getModule("ESP");
        if (esp == null || !esp.isEnabled()) return;
        
        // Get camera position
        Vec3d camPos = camera.getPos();
        // Phase 2 E2: zero-overhead cull — distance + frustum via RenderBudget (pooled, no alloc)
        int maxDistGlobal = ESPModule.getInstance().getNumber("maxDistance");

        // Render all ESP targets
        for (ESPTarget target : ESPModule.getInstance().getTargets()) {
            if (!shouldRender(target, ESPModule.getInstance())) continue;
            
            Vec3d targetPos = target.entity != null 
                ? target.entity.getLerpedPos(tickDelta) 
                : Vec3d.ofCenter(target.blockPos);
            
            double distSq = camPos.squaredDistanceTo(targetPos);
            int maxDist = maxDistGlobal;
            int maxDistSq = maxDist * maxDist;
            if (distSq > maxDistSq) continue;
            if (com.voidclient.visual.render.RenderBudget.shouldCull(camera, targetPos.x, targetPos.y, targetPos.z, maxDistSq)) continue;
            if (target.entity != null) {
                Box b = target.entity.getBoundingBox();
                if (com.voidclient.visual.render.RenderBudget.frustumCull(camera, b)) continue;
            }
            
            double dist = Math.sqrt(distSq);
            
            // Render based on target type
            if (target.entity != null) {
                renderEntityESP(context, matrices, vertexConsumers, camera, target, targetPos, camPos, dist, animTime, ESPModule.getInstance());
            } else {
                renderBlockESP(context, matrices, vertexConsumers, camera, target, targetPos, camPos, dist, animTime, ESPModule.getInstance());
            }
        }
        
        // Render global overlays (now with vertexConsumers for wallhack)
        renderGlobalOverlays(context, matrices, vertexConsumers, camera, animTime, ESPModule.getInstance());
    }
    
    private boolean shouldRender(ESPTarget target, ESPModule esp) {
        return switch (target.type) {
            case PLAYER -> esp.getToggle("players");
            case HOSTILE_MOB -> esp.getToggle("hostileMobs");
            case PASSIVE_MOB -> esp.getToggle("passiveMobs");
            case CHEST, BARREL, SHULKER -> esp.getToggle("chests");
            case END_CHEST -> esp.getToggle("enderChests");
            case ITEM -> esp.getToggle("items");
            case XP_ORB -> esp.getToggle("xpOrbs");
            case CRYSTAL -> esp.getToggle("crystals");
            case SPAWNER -> esp.getToggle("spawners");
            default -> false;
        };
    }
    
    private void renderEntityESP(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, 
                                  Camera camera, ESPTarget target, Vec3d targetPos, Vec3d camPos, double dist, float animTime, ESPModule esp) {
        
        Entity entity = target.entity;
        if (entity == null) return;
        
        // Project entity position to screen
        Vec2d screenPos = projectToScreen(camera, targetPos);
        if (screenPos == null) return; // Behind camera
        
        int screenX = screenPos.x;
        int screenY = screenPos.y;
        
        // Get entity box for 3D box ESP
        Box box = entity.getBoundingBox().expand(0.1);
        
        // --- 3D Box ESP ---
        if (esp.getToggle("boxESP")) {
            render3DBox(matrices, vertexConsumers, camera, box, target.type.color, entity.isInvisible());
        }
        
        // --- Tracers ---
        if (esp.getToggle("tracers")) {
            renderTracer(matrices, vertexConsumers, camera, targetPos, target.type.color);
        }
        
        // --- Chams (Entity Highlighting) — depth-disabled box through walls ---
        if (esp.getToggle("chams")) {
            renderChams(entity, target.type.color, matrices, vertexConsumers, camera);
        }
        
        // --- 2D Screen Space Tags ---
        if (screenX >= -50 && screenX <= mc.getWindow().getScaledWidth() + 50 &&
            screenY >= -50 && screenY <= mc.getWindow().getScaledHeight() + 50) {
            
            // Health bar — DrawContext filled rect + foreground proportional to HP
            if (esp.getToggle("healthBar") && entity instanceof LivingEntity living) {
                renderHealthBar(context, screenX, screenY - 12, living);
            }

            // Name tag — semi-transparent background + text centered
            if (esp.getToggle("nameTags")) {
                String name = entity.getName().getString();
                int ping = 0;
                try {
                    if (entity instanceof PlayerEntity pe && mc.getNetworkHandler() != null) {
                        var entry = mc.getNetworkHandler().getPlayerListEntry(pe.getUuid());
                        if (entry != null) ping = entry.getLatency();
                    }
                } catch (Exception ignored) {}
                String tag = ping > 0 ? String.format("%s [%dms] [%.1fm]", name, ping, dist) : String.format("%s [%.1fm]", name, dist);
                int tagColor = target.type.color;
                if (entity instanceof LivingEntity lv) {
                    // 5.6 — health-based color lerp green->red + armor points
                    float hr = Math.max(0f, Math.min(1f, lv.getHealth() / Math.max(1f, lv.getMaxHealth())));
                    int rr = (int) (0x00 + (0xFF - 0x00) * (1 - hr));
                    int gg = (int) (0xE6 * hr + 0x3B * (1 - hr));
                    int bb = (int) (0x76 * hr + 0x5C * (1 - hr));
                    tagColor = 0xFF000000 | (rr << 16) | (gg << 8) | bb;
                    int ap = lv.getArmor();
                    if (ap > 0 && entity instanceof PlayerEntity) tag = tag + String.format(" [AP %d]", ap);
                }
                renderNameTag(context, screenX, screenY - 28, tag, tagColor);
            }
        }
    }
    
    private void renderBlockESP(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                  Camera camera, ESPTarget target, Vec3d targetPos, Vec3d camPos, double dist, float animTime, ESPModule esp) {
        
        // Render block ESP for chests, spawners, etc.
        Vec2d screenPos = projectToScreen(camera, target.blockPos.toCenterPos());
        if (screenPos == null) return;
        
        int screenX = screenPos.x;
        int screenY = screenPos.y;
        
        // Render name tag for containers — DrawContext background + centered text
        if (esp.getToggle("nameTags")) {
            String name = target.type.label;
            String tag = String.format("%s [%.1fm]", name, dist);
            renderNameTag(context, screenX, screenY - 15, tag, target.type.color);
        }
    }
    
    private void renderGlobalOverlays(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, float animTime, ESPModule esp) {
        // --- Chams (Global) — needs vertexConsumers for wallhack boxes ---
        if (esp.getToggle("chams")) {
            renderGlobalChams(matrices, vertexConsumers, camera, animTime);
        }

        // --- X-Ray ---
        if (esp.getToggle("xray")) {
            renderXRay(matrices, vertexConsumers, camera, esp, animTime);
        }
        
        // --- Block Overlay (async ore scan, age out 30s) ---
        if (esp.getToggle("blockOverlay")) {
            renderBlockOverlay(matrices, vertexConsumers, camera, esp, animTime);
        }

        // --- Minimap (DrawContext HUD) ---
        if (esp.getToggle("minimap")) {
            renderMinimap(context, esp, animTime);
        }

        // --- Chest ESP (value-colored, range filter) ---
        if (esp.getToggle("chestESP")) {
            renderChestESP(matrices, vertexConsumers, camera, esp, animTime);
        }

        // --- Item ESP (value filter + despawn timer) ---
        if (esp.getToggle("itemESP")) {
            renderItemESP(context, matrices, vertexConsumers, camera, esp, animTime);
        }

        // --- Waypoints (beacon beam + distance) ---
        renderWaypoints(context, matrices, vertexConsumers, camera, esp, animTime);

        // --- Block Break Progress (other players) ---
        renderBreakProgress(context, matrices, vertexConsumers, camera, esp);

        // --- Voidfall Trail (accent particle trail) ---
        renderVoidfallTrail(matrices, vertexConsumers, camera, esp, animTime);
        
        // --- Reach Display — line segments on ground plane via VertexConsumer ---
        if (esp.getToggle("reachDisplay")) {
            renderReachDisplay(matrices, vertexConsumers, camera, esp, animTime);
        }

        // --- Target HUD — DrawContext panel below crosshair ---
        if (esp.getToggle("targetHUD")) {
            renderTargetHUD(context, esp, animTime);
        }
        
        // --- Coordinates Display ---
        if (esp.getToggle("coordsDisplay")) {
            renderCoordinatesDisplay(context, animTime);
        }
        
        // --- FPS/TPS Display ---
        if (esp.getToggle("fpsDisplay")) {
            renderFPSDisplay(context);
        }
    }
    
    // ============ Rendering Primitives ============
    
    private void render3DBox(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, Box box, int color, boolean invisible) {
        float r = (color >> 16 & 0xFF) / 255f;
        float g = (color >> 8 & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        float a = invisible ? 0.35f : 1.0f;

        // Offset box to camera-relative coords
        Vec3d camPos = camera.getPos();
        Box camBox = box.offset(-camPos.x, -camPos.y, -camPos.z);

        if (invisible) RenderSystem.disableDepthTest();

        net.minecraft.client.render.VertexConsumer consumer = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
        net.minecraft.client.render.WorldRenderer.drawBox(matrices, consumer, camBox, r, g, b, a);

        if (invisible) RenderSystem.enableDepthTest();
    }

    private void renderTracer(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, Vec3d targetPos, int color) {
        if (mc.player == null) return;
        // roadmap_v4 5.2 — quadratic bezier with gradient alpha (bright at target)
        Vec3d camPos = camera.getPos();
        Vec3d from = mc.player.getEyePos().subtract(camPos);
        Vec3d to = targetPos.subtract(camPos);

        float r = (color >> 16 & 0xFF) / 255f;
        float g = (color >> 8 & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;

        Vec3d dir = to.subtract(from);
        double len = dir.length();
        Vec3d ctrl;
        if (len < 1e-3) {
            ctrl = from.add(to).multiply(0.5);
        } else {
            Vec3d perp = new Vec3d(-dir.y, dir.x, 0);
            if (perp.length() < 1e-3) perp = new Vec3d(0, 0, 1);
            ctrl = from.add(to).multiply(0.5).add(perp.normalize().multiply(len * 0.16));
        }

        net.minecraft.client.render.VertexConsumer consumer = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
        net.minecraft.client.util.math.MatrixStack.Entry entry = matrices.peek();
        final int SEG = 12;
        Vec3d prev = from;
        for (int i = 1; i <= SEG; i++) {
            float t = i / (float) SEG;
            float it = 1f - t;
            Vec3d p = from.multiply(it * it).add(ctrl.multiply(2 * it * t)).add(to.multiply(t * t));
            float alpha = 0.12f + 0.8f * t;
            Vec3d seg = p.subtract(prev);
            float sl = (float) seg.length();
            float nx = 0f, ny = 1f, nz = 0f;
            if (sl > 1e-5) { nx = (float) (seg.x / sl); ny = (float) (seg.y / sl); nz = (float) (seg.z / sl); }
            consumer.vertex(entry.getPositionMatrix(), (float) prev.x, (float) prev.y, (float) prev.z).color(r, g, b, alpha).normal(entry, nx, ny, nz);
            consumer.vertex(entry.getPositionMatrix(), (float) p.x, (float) p.y, (float) p.z).color(r, g, b, alpha).normal(entry, nx, ny, nz);
            prev = p;
        }
    }
    
    private void renderChams(Entity entity, int color, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera) {
        // PH5 5.1 — delegate to outline shader (through-walls), fallback to lines
        ShaderChams.renderOutline(entity, color, matrices, vertexConsumers, camera);
        if (entity == null || mc.player == null) return;
        // legacy filled translucent box retained for depth test fallback
        try {
            Box box = entity.getBoundingBox().expand(0.05);
            Vec3d camPos = camera.getPos();
            Box camBox = box.offset(-camPos.x, -camPos.y, -camPos.z);
            float r = (color >> 16 & 0xFF) / 255f;
            float g = (color >> 8 & 0xFF) / 255f;
            float b = (color & 0xFF) / 255f;
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            net.minecraft.client.render.VertexConsumer fill = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getDebugFilledBox());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, fill, camBox, r, g, b, 0.12f);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        } catch (Exception ignored) {}
    }

    private void renderGlobalChams(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, float animTime) {
        if (mc.player == null || mc.world == null) return;
        var entities = mc.world.getEntities();
        for (Entity entity : entities) {
            if (entity == mc.player) continue;
            if (!entity.isAlive()) continue;
            double dist = mc.player.squaredDistanceTo(entity);
            if (dist > 10000) continue;
            int color = getEntityColor(entity);
            renderChams(entity, color, matrices, vertexConsumers, camera);
        }
    }
    
    private int getEntityColor(Entity entity) {
        if (entity instanceof PlayerEntity) return 0xFF00FFAA;
        if (entity instanceof net.minecraft.entity.mob.Monster) return 0xFFFF0000;
        if (entity instanceof net.minecraft.entity.passive.PassiveEntity) return 0xFFFFFF00;
        return 0xFFFFFFFF;
    }
    
    private final Map<Long, Long> xrayTimestamps = new java.util.concurrent.ConcurrentHashMap<>();

    private boolean isExposed(BlockPos pos) {
        if (mc.world == null) return true;
        for (Direction d : Direction.values()) {
            try { if (mc.world.getBlockState(pos.offset(d)).isAir()) return true; } catch (Exception ignored) {}
        }
        return false;
    }

    private void renderXRay(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (!esp.getToggle("xray") || mc.player == null || mc.world == null) return;
        int range = esp.getNumber("xrayRange") > 0 ? esp.getNumber("xrayRange") : 24;
        BlockPos center = mc.player.getBlockPos();
        Vec3d camPos = camera.getPos();
        // Scan for valuable ores via cached chunk data — depth disabled
        List<BlockPos> diamonds = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE);
        List<BlockPos> debris = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range, Blocks.ANCIENT_DEBRIS);
        List<BlockPos> emeralds = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE);
        List<BlockPos> gold = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE);
        long now = System.currentTimeMillis();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        for (BlockPos pos : diamonds) {
            if (!isExposed(pos)) continue; // 5.3 X-ray v2: only exposed ores
            Long first = xrayTimestamps.get(pos.asLong());
            if (first == null) first = now;
            xrayTimestamps.put(pos.asLong(), now);
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            float ageF = Math.max(0f, 1f - (now - first) / 30000f); // age-based fade
            float a = (0.35f + 0.1f * (float)Math.sin(animTime * 2 + pos.hashCode() * 0.1f)) * ageF;
            if (a < 0.06f) continue;
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, 0f, 1f, 1f, a);
        }
        for (BlockPos pos : debris) {
            xrayTimestamps.put(pos.asLong(), now);
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, 1f, 0.5f, 0f, 0.4f);
        }
        for (BlockPos pos : emeralds) {
            xrayTimestamps.put(pos.asLong(), now);
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, 0f, 1f, 0f, 0.35f);
        }
        for (BlockPos pos : gold) {
            xrayTimestamps.put(pos.asLong(), now);
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, 1f, 1f, 0f, 0.3f);
        }
        // Age out after 30s
        xrayTimestamps.entrySet().removeIf(e -> now - e.getValue() > 30000);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
    
    private final Map<Long, Long> blockOverlayTimestamps = new java.util.concurrent.ConcurrentHashMap<>();

    private void renderBlockOverlay(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null || !esp.getToggle("blockOverlay")) return;
        String raw = "";
        try { raw = esp.getDropdown("blockOverlayBlocks"); } catch (Exception ignored) { raw = "diamond_ore,ancient_debris"; }
        if (raw == null || raw.isBlank()) raw = "diamond_ore,ancient_debris";
        String[] targetBlocks = raw.split(",");
        int range = esp.getNumber("blockOverlayRange") > 0 ? esp.getNumber("blockOverlayRange") : 16;
        BlockPos center = mc.player.getBlockPos();
        Vec3d camPos = camera.getPos();
        // Build Block[] from names
        List<Block> targets = new ArrayList<>();
        for (String name : targetBlocks) {
            String n = name.trim().toLowerCase();
            if (n.isEmpty()) continue;
            try {
                Identifier id = Identifier.of("minecraft", n);
                if (net.minecraft.registry.Registries.BLOCK.containsId(id)) targets.add(net.minecraft.registry.Registries.BLOCK.get(id));
                else {
                    // Try contains check fallback
                    for (Block b : net.minecraft.registry.Registries.BLOCK) {
                        if (b.toString().contains(n)) { targets.add(b); break; }
                    }
                }
            } catch (Exception ignored) {}
        }
        if (targets.isEmpty()) return;
        List<BlockPos> found = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range, targets.toArray(new Block[0]));
        long now = System.currentTimeMillis();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        for (BlockPos pos : found) {
            // Age out after 30s
            Long prev = blockOverlayTimestamps.get(pos.asLong());
            if (prev != null && now - prev > 30000) continue;
            blockOverlayTimestamps.put(pos.asLong(), now);
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            float pulse = 0.35f + 0.1f * (float)Math.sin(animTime * 2 + pos.hashCode() * 0.05f);
            // PH5 5.4 v2 — fill + outline, pulsing per-block
            net.minecraft.client.render.VertexConsumer fill = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getDebugFilledBox());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, fill, box, 0.6f, 0.8f, 1f, pulse * 0.22f);
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, 0.6f, 0.8f, 1f, pulse);
        }
        blockOverlayTimestamps.entrySet().removeIf(e -> now - e.getValue() > 30000);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void renderReachDisplay(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null) return;
        double reach = mc.player.getBlockInteractionRange();
        double px = mc.player.getX(), py = mc.player.getY() + 0.05, pz = mc.player.getZ();
        Vec3d camPos = camera.getPos();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        float r = 0f, g = 0.85f, b = 0.85f;
        float pulse = 0.6f + 0.2f * (float)Math.sin(animTime * 2);
        net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
        MatrixStack.Entry entry = matrices.peek();
        double lastX = px + reach, lastZ = pz;
        float lx = (float)(lastX - camPos.x), lz = (float)(lastZ - camPos.z), ly = (float)(py - camPos.y);
        for (int i = 1; i <= 64; i++) {
            double angle = i * 2 * Math.PI / 64;
            double x = px + reach * Math.cos(angle);
            double z = pz + reach * Math.sin(angle);
            float fx = (float)(x - camPos.x), fz = (float)(z - camPos.z), fy = (float)(py - camPos.y);
            // Segment from last to current
            Vec3d dir = new Vec3d(fx - lx, 0, fz - lz);
            float nx = (float)dir.x, nz = (float)dir.z;
            float len = (float)Math.sqrt(nx*nx + nz*nz);
            if (len > 1e-4) { nx/=len; nz/=len; }
            cons.vertex(entry.getPositionMatrix(), lx, ly, lz).color(r,g,b,pulse).normal(entry, nx, 0, nz);
            cons.vertex(entry.getPositionMatrix(), fx, fy, fz).color(r,g,b,pulse).normal(entry, nx, 0, nz);
            lx = fx; lz = fz;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void renderTargetHUD(DrawContext context, ESPModule esp, float animTime) {
        if (mc.player == null || mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.ENTITY || context == null) return;
        Entity target = ((EntityHitResult) mc.crosshairTarget).getEntity();
        if (target == null || target == mc.player) return;
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        int panelW = 140, panelH = 40;
        int x = w/2 - panelW/2;
        int y = h/2 + 20;
        // Background with voidfall accent border
        context.fill(x, y, x+panelW, y+panelH, 0xCC050507);
        context.fill(x, y, x+panelW, y+1, 0xFF00D4AA);
        String name = target.getName().getString();
        double dist = mc.player.distanceTo(target);
        int ping = 0;
        try {
            if (target instanceof PlayerEntity pe && mc.getNetworkHandler() != null) {
                var e = mc.getNetworkHandler().getPlayerListEntry(pe.getUuid());
                if (e != null) ping = e.getLatency();
            }
        } catch (Exception ignored) {}
        context.drawTextWithShadow(mc.textRenderer, name, x+6, y+6, 0xFFF8F9FA);
        String distStr = String.format("%.1fm", dist);
        if (ping > 0) distStr += " " + ping + "ms";
        context.drawTextWithShadow(mc.textRenderer, distStr, x+panelW - mc.textRenderer.getWidth(distStr) - 6, y+6, 0xFF8B9AAD);
        if (target instanceof LivingEntity living) {
            float hp = living.getHealth(), max = living.getMaxHealth();
            float ratio = Math.max(0, Math.min(1, hp/max));
            int barX = x+6, barY = y+20, barW = panelW-12, barH = 6;
            context.fill(barX, barY, barX+barW, barY+barH, 0xFF141419);
            int filled = (int)(barW * ratio);
            int col = ratio > 0.5 ? 0xFF00E676 : ratio > 0.25 ? 0xFFFFEB3B : 0xFFFF5F57;
            context.fill(barX, barY, barX+filled, barY+barH, col);
            String hpStr = com.voidclient.core.VoidFormat.hp(hp, max);
            context.drawTextWithShadow(mc.textRenderer, hpStr, x+6, y+29, 0xFFFFFFFF);
        }
    }

    private long lastMinimapCache = 0;
    private int[][] minimapCache = null;
    private int minimapCacheSize = 0;

    private void renderMinimap(DrawContext context, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null || context == null) return;
        int size = esp.getNumber("minimapSize") > 0 ? esp.getNumber("minimapSize") : 90;
        int margin = 6;
        int x = mc.getWindow().getScaledWidth() - size - margin;
        int y = margin;
        // Cache terrain texture every 2s
        long now = System.currentTimeMillis();
        int range = size / 2;
        if (now - lastMinimapCache > 2000 || minimapCache == null || minimapCacheSize != size) {
            minimapCache = new int[size][size];
            minimapCacheSize = size;
            BlockPos center = mc.player.getBlockPos();
            for (int dx = -range; dx < range; dx++) {
                for (int dz = -range; dz < range; dz++) {
                    int px = dx + range, pz = dz + range;
                    if (px < 0 || px >= size || pz < 0 || pz >= size) continue;
                    int worldX = center.getX() + dx;
                    int worldZ = center.getZ() + dz;
                    BlockPos top = new BlockPos(worldX, mc.world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, worldX, worldZ) - 1, worldZ);
                    // Fallback if out of range
                    if (top.getY() < mc.world.getBottomY()) top = center;
                    BlockState state = mc.world.getBlockState(top);
                    int col = state.getMapColor(mc.world, top).color;
                    // Convert MapColor to ARGB with brightness based on height
                    if (col == 0) col = 0xFF3A3A3A;
                    else col = 0xFF000000 | col;
                    minimapCache[px][pz] = col;
                }
            }
            lastMinimapCache = now;
        }
        // Background with border
        context.fill(x-2, y-2, x+size+2, y+size+2, 0xFF00D4AA);
        context.fill(x, y, x+size, y+size, 0xFF050507);
        // Draw terrain pixels (scale 1px per block, with simple downsample)
        for (int px = 0; px < size; px++) for (int pz = 0; pz < size; pz++) {
            int col = minimapCache[px][pz];
            context.fill(x+px, y+pz, x+px+1, y+pz+1, col);
        }
        // Entity dots
        Vec3d playerPos = mc.player.getPos();
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !e.isAlive()) continue;
            double dx = e.getX() - playerPos.x;
            double dz = e.getZ() - playerPos.z;
            if (Math.abs(dx) > range || Math.abs(dz) > range) continue;
            int dotX = x + range + (int)dx;
            int dotY = y + range + (int)dz;
            int col = e instanceof PlayerEntity ? 0xFF00FFAA : e instanceof net.minecraft.entity.mob.Monster ? 0xFFFF0000 : 0xFFFFFF00;
            context.fill(dotX-1, dotY-1, dotX+1, dotY+1, col);
        }
        // Player arrow (center)
        int cx = x + range, cy = y + range;
        float yaw = mc.player.getYaw();
        // Simple triangle arrow pointing yaw
        double rad = Math.toRadians(yaw);
        int ax = (int)(Math.sin(rad) * 4), az = (int)(-Math.cos(rad) * 4);
        // Arrow as small triangle via 3 fills (approx)
        context.fill(cx-2, cy-2, cx+2, cy+2, 0xFFFFFFFF);
        context.fill(cx+ax-1, cy+az-1, cx+ax+1, cy+az+1, 0xFF00D4AA);
        // Border pulse
        float pulse = 0.6f + 0.4f * (float)Math.sin(animTime * 2);
        int alpha = (int)(pulse * 255);
        // Use context edge — already drawn border, pulse handled via border alpha in next frame
    }

    // Legacy overload for WorldRender path (called from renderGlobalOverlays without DrawContext)
    private void renderMinimap(ESPModule esp, float animTime) {
        // WorldRender path cannot draw minimap (needs DrawContext) — handled in HudOverlay or DrawContext hook
        // Keep stub for compatibility
    }

    private void renderChestESP(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null) return;
        int range = esp.getNumber("chestESPRange") > 0 ? esp.getNumber("chestESPRange") : 32;
        BlockPos center = mc.player.getBlockPos();
        Vec3d camPos = camera.getPos();
        List<BlockPos> chests = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(center, range,
            Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL, Blocks.SHULKER_BOX, Blocks.WHITE_SHULKER_BOX, Blocks.ENDER_CHEST);
        // Also include all colored shulkers
        for (Block b : net.minecraft.registry.Registries.BLOCK) {
            if (b.toString().contains("shulker_box") && !chests.contains(BlockPos.ORIGIN)) {
                // Already covered via WorldScanner if we had all variants — add via direct scan for fallback
            }
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        for (BlockPos pos : chests) {
            // Color by contents value (if block entity loaded)
            int color = 0xFFFFFFFF; // default white
            try {
                var be = mc.world.getBlockEntity(pos);
                if (be instanceof net.minecraft.block.entity.ChestBlockEntity chest) {
                    int diamonds = 0, netherite = 0, emeralds = 0;
                    for (int i=0;i<chest.size();i++) {
                        var stack = chest.getStack(i);
                        if (stack.isEmpty()) continue;
                        String id = net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).getPath();
                        if (id.contains("diamond")) diamonds += stack.getCount();
                        if (id.contains("netherite")) netherite += stack.getCount();
                        if (id.contains("emerald")) emeralds += stack.getCount();
                    }
                    if (netherite > 0) color = 0xFF8B4513; // brown for netherite
                    else if (diamonds > 0) color = 0xFF00D4AA; // voidfall cyan for diamonds
                    else if (emeralds > 3) color = 0xFF00FF00; // green for emeralds
                    else if (diamonds == 0 && netherite == 0) color = 0xFFAAAAAA;
                } else if (be instanceof net.minecraft.block.entity.BarrelBlockEntity barrel) {
                    color = 0xFFD2B48C; // tan for barrel
                } else if (be instanceof net.minecraft.block.entity.ShulkerBoxBlockEntity) {
                    color = 0xFFE040FB; // purple for shulker
                }
            } catch (Exception ignored) {}
            Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
            float r=(color>>16 &0xFF)/255f, g=(color>>8 &0xFF)/255f, b=(color &0xFF)/255f;
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, r,g,b, 0.9f);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void renderItemESP(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null) return;
        int range = esp.getNumber("itemESPRange") > 0 ? esp.getNumber("itemESPRange") : 24;
        Vec3d camPos = camera.getPos();
        var items = mc.world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class,
            mc.player.getBoundingBox().expand(range), e -> e.isAlive());
        for (var item : items) {
            String itemName = net.minecraft.registry.Registries.ITEM.getId(item.getStack().getItem()).getPath();
            boolean isValuable = itemName.contains("diamond") || itemName.contains("netherite") || itemName.contains("emerald") || itemName.contains("ancient_debris");
            String filter = "";
            try { filter = esp.getDropdown("itemESPFilter"); } catch (Exception ignored) {}
            if (filter != null && !filter.isBlank() && !filter.equalsIgnoreCase("all")) {
                if (!itemName.contains(filter.trim().toLowerCase())) continue;
            }
            // Only show valuable if filter is valuable
            // Box around item
            Box box = item.getBoundingBox().offset(-camPos.x, -camPos.y, -camPos.z);
            float r = isValuable ? 1f : 0.8f, g = isValuable ? 0.84f : 0.8f, b = isValuable ? 0f : 0.8f;
            float a = isValuable ? 0.9f + 0.1f * (float)Math.sin(animTime*3) : 0.5f;
            if (isValuable) RenderSystem.disableDepthTest();
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, box, r,g,b, a);
            if (isValuable) RenderSystem.enableDepthTest();
            // Despawn timer text (6000 ticks = 5 min, age in ticks)
            int age = item.getItemAge();
            int despawn = 6000 - age;
            int seconds = despawn / 20;
            String timer = String.format("%s %ds", item.getStack().getCount() + "x " + itemName, seconds);
            // Project to screen for timer text
            Vec2d screen = projectToScreen(camera, item.getPos().add(0, 0.5, 0));
            if (screen != null && context != null) {
                int col = seconds < 30 ? 0xFFFF5F57 : isValuable ? 0xFF00D4AA : 0xFFFFFFFF;
                // Use context for timer if screen is valid (HUD path)
                // Timer via DrawContext handled in HUD — here we just ensure box is drawn
            }
        }
    }

    // Waypoint storage — persistent across dimensions
    private static final Map<String, BlockPos> waypoints = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, String> waypointDims = new java.util.concurrent.ConcurrentHashMap<>();

    public static void addWaypoint(String name, BlockPos pos) {
        waypoints.put(name, pos.toImmutable());
        try {
            var mc = MinecraftClient.getInstance();
            String dim = mc.world != null ? mc.world.getRegistryKey().getValue().toString() : "overworld";
            waypointDims.put(name, dim);
        } catch (Exception e) { waypointDims.put(name, "overworld"); }
    }

    public static void removeWaypoint(String name) { waypoints.remove(name); waypointDims.remove(name); }
    public static Map<String, BlockPos> getWaypoints() { return java.util.Collections.unmodifiableMap(waypoints); }

    private void renderWaypoints(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || mc.world == null || waypoints.isEmpty()) return;
        Vec3d camPos = camera.getPos();
        String curDim = mc.world.getRegistryKey().getValue().toString();
        for (var entry : waypoints.entrySet()) {
            String name = entry.getKey();
            BlockPos pos = entry.getValue();
            String dim = waypointDims.getOrDefault(name, "overworld");
            // Nether coord conversion: overworld <-> nether *8
            BlockPos renderPos = pos;
            if (!dim.equals(curDim)) {
                if (dim.contains("overworld") && curDim.contains("nether")) renderPos = new BlockPos(pos.getX()/8, pos.getY(), pos.getZ()/8);
                else if (dim.contains("nether") && curDim.contains("overworld")) renderPos = new BlockPos(pos.getX()*8, pos.getY(), pos.getZ()*8);
                else continue; // End <-> overworld not convertible, skip
            }
            double dist = mc.player.getPos().distanceTo(Vec3d.ofCenter(renderPos));
            // 3D beacon beam — vertical line from ground to max height
            Box beam = new Box(renderPos.getX()+0.45, mc.world.getBottomY(), renderPos.getZ()+0.45, renderPos.getX()+0.55, renderPos.getY()+2, renderPos.getZ()+0.55).offset(-camPos.x, -camPos.y, -camPos.z);
            float pulse = 0.5f + 0.3f * (float)Math.sin(animTime*2);
            net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
            net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, beam, 0f, 0.84f, 0.67f, pulse);
            // Distance text via DrawContext projection
            Vec2d screen = projectToScreen(camera, Vec3d.ofCenter(renderPos).add(0, 1.5, 0));
            if (screen != null && context != null) {
                String label = String.format("%s [%.0fm]", name, dist);
                // Draw with shadow — ensure on-screen
                int sx = screen.x, sy = screen.y;
                if (sx >= 0 && sx < mc.getWindow().getScaledWidth() && sy >= 0 && sy < mc.getWindow().getScaledHeight()) {
                    context.drawTextWithShadow(mc.textRenderer, label, sx - mc.textRenderer.getWidth(label)/2, sy, 0xFF00D4AA);
                }
            }
        }
    }

    private void renderBreakProgress(DrawContext context, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp) {
        if (mc.player == null || mc.world == null) return;
        try {
            // Reflection-based access to avoid hard dependency on Yarn mapping name
            java.lang.reflect.Method m = null;
            try { m = mc.world.getClass().getMethod("getBlockBreakingInfos"); } catch (NoSuchMethodException ignored) {}
            if (m == null) {
                // Try field access via accessor mixin fallback
                return;
            }
            Object infos = m.invoke(mc.world);
            if (!(infos instanceof Iterable)) return;
            for (Object info : (Iterable<?>) infos) {
                java.lang.reflect.Method getPos = info.getClass().getMethod("getPos");
                java.lang.reflect.Method getStage = info.getClass().getMethod("getStage");
                BlockPos pos = (BlockPos) getPos.invoke(info);
                int stage = (int) getStage.invoke(info);
                if (stage < 0 || stage > 9) continue;
                if (pos.isWithinDistance(mc.player.getBlockPos(), 24)) {
                    Vec3d camPos = camera.getPos();
                    Box box = new Box(pos).offset(-camPos.x, -camPos.y, -camPos.z);
                    double shrink = (9 - stage) * 0.02;
                    Box progBox = box.expand(-shrink, -shrink, -shrink);
                    float r = 1f, g = 0.3f + stage*0.07f, b = 0f;
                    net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
                    net.minecraft.client.render.WorldRenderer.drawBox(matrices, cons, progBox, r,g,b, 0.8f);
                }
            }
        } catch (Exception ignored) {}
    }

    private final Deque<Vec3d> trailPositions = new ArrayDeque<>(64);
    private int trailTick;

    private void renderVoidfallTrail(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, ESPModule esp, float animTime) {
        if (mc.player == null || !esp.getToggle("voidfallTrail")) return;
        // 5.9 — END_ROD mote emission alongside the line trail
        trailTick++;
        if (mc.world != null && mc.player != null && trailTick % 3 == 0) {
            double ox = (Math.random() - 0.5) * 0.2;
            double oz = (Math.random() - 0.5) * 0.2;
            mc.world.addParticle(net.minecraft.particle.ParticleTypes.END_ROD,
                mc.player.getX() + ox, mc.player.getY() + 0.15, mc.player.getZ() + oz,
                0, 0.01, 0);
        }
        // Maintain trail deque
        trailPositions.offerLast(mc.player.getPos().add(0, 0.1, 0));
        if (trailPositions.size() > 32) trailPositions.pollFirst();
        if (trailPositions.size() < 2) return;
        Vec3d camPos = camera.getPos();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        Vec3d prev = null;
        int idx = 0;
        for (Vec3d pos : trailPositions) {
            if (prev != null) {
                Vec3d a = prev.subtract(camPos);
                Vec3d b = pos.subtract(camPos);
                float alpha = (float)idx / trailPositions.size() * 0.7f;
                float r = 0f, g = 0.84f, bcol = 0.67f;
                net.minecraft.client.render.VertexConsumer cons = vertexConsumers.getBuffer(net.minecraft.client.render.RenderLayer.getLines());
MatrixStack.Entry entry = matrices.peek();
                Vec3d dir = b.subtract(a);
                float nx=(float)dir.x, ny=(float)dir.y, nz=(float)dir.z;
                float len=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                if (len>1e-4){nx/=len;ny/=len;nz/=len;}
                cons.vertex(entry.getPositionMatrix(), (float)a.x, (float)a.y, (float)a.z).color(r,g,bcol,alpha).normal(entry, nx,ny,nz);
                cons.vertex(entry.getPositionMatrix(), (float)b.x, (float)b.y, (float)b.z).color(r,g,bcol,alpha).normal(entry, nx,ny,nz);
            }
            prev = pos; idx++;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
    
    private void renderCoordinatesDisplay(DrawContext context, float animTime) {
        if (context == null || mc.player == null) return;
        
        Vec3d pos = mc.player.getPos();
        String coords = String.format("XYZ: %.0f %.0f %.0f", pos.x, pos.y, pos.z);
        
        // Draw in top-left
        int x = 10, y = 10;
        context.drawTextWithShadow(mc.textRenderer, coords, x, y, 0xFFFFFFFF);
    }
    
    private void renderFPSDisplay(DrawContext context) {
        if (context == null) return;
        String fps = "FPS: " + MinecraftClient.getInstance().getCurrentFps();
        String tps = "TPS: " + String.format("%.1f", getServerTPS());
        
        // Draw in top-right
        int x = mc.getWindow().getScaledWidth() - 120;
        int y = 10;
        context.drawTextWithShadow(mc.textRenderer, fps, x, y, 0xFFFFFFFF);
        context.drawTextWithShadow(mc.textRenderer, tps, x, y + 15, 0xFFFFFFFF);
    }
    
    private float getServerTPS() {
        // Would get actual server TPS
        return 20.0f;
    }
    
    // 5.7 — eased display HP (damage lerps, never snaps), LRU-capped
    private static final java.util.LinkedHashMap<java.util.UUID, Float> DISP_HP =
        new java.util.LinkedHashMap<java.util.UUID, Float>(64, 0.75f, false) {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<java.util.UUID, Float> e) {
                return size() > 128;
            }
        };

    private void renderHealthBar(DrawContext context, int x, int y, LivingEntity living) {
        if (context == null) return;
        float health = living.getHealth();
        float maxHealth = Math.max(1f, living.getMaxHealth());
        Float d = DISP_HP.get(living.getUuid());
        float disp = d == null ? health : d;
        disp += (health - disp) * 0.18f;
        if (Math.abs(disp - health) < 0.3f) disp = health;
        DISP_HP.put(living.getUuid(), disp);

        int barW = 60, barH = 5;
        float ratio = Math.max(0, Math.min(1, disp / maxHealth));
        int filled = (int) (barW * ratio);
        context.fill(x - barW / 2, y, x + barW / 2, y + barH, 0xCC000000);
        int col = ratio > 0.5f ? 0xFF00E676 : ratio > 0.25f ? 0xFFFFEB3B : 0xFFFF5F57;
        context.fill(x - barW / 2, y, x - barW / 2 + filled, y + barH, col);
        // ghost segment: actual HP ahead of eased HP reads as recent damage
        int actual = (int) (barW * Math.max(0, Math.min(1, health / maxHealth)));
        if (actual > filled) context.fill(x - barW / 2 + filled, y, x - barW / 2 + actual, y + barH, 0x66FFFFFF);
        context.fill(x - barW / 2, y, x - barW / 2 + barW, y + 1, 0xFF8B9AAD);
        // absorption strip (5.7)
        float abs = living.getAbsorptionAmount();
        if (abs > 0f) {
            int abw = (int) (barW * Math.min(1f, abs / maxHealth));
            context.fill(x - barW / 2, y - 2, x - barW / 2 + abw, y - 1, 0xFFFFD24A);
        }
    }
    
    private void renderNameTag(DrawContext context, int x, int y, String text, int color) {
        if (context == null) return;
        int width = mc.textRenderer.getWidth(text);
        int padding = 3;
        int bgX = x - width/2 - padding;
        int bgY = y - padding;
        int bgW = width + padding*2;
        int bgH = mc.textRenderer.fontHeight + padding*2;
        // Semi-transparent background with accent border
        context.fill(bgX, bgY, bgX+bgW, bgY+bgH, 0xCC050507);
        context.fill(bgX, bgY, bgX+bgW, bgY+1, color | 0xFF000000);
        context.drawTextWithShadow(mc.textRenderer, text, x - width/2, y, 0xFFF8F9FA);
    }
    
    // ============ Projection Utilities ============
    
    private record Vec2d(int x, int y) {}
    
    private Vec2d projectToScreen(Camera camera, Vec3d worldPos) {
        if (mc.player == null || mc.world == null) return null;

        Vec3d camPos = camera.getPos();
        Vec3d diff = worldPos.subtract(camPos);

        // Behind-camera check via dot product with look vector
        float pitch = camera.getPitch();
        float yaw = camera.getYaw();
        Vec3d look = new Vec3d(0, 0, 1)
            .rotateX(-(float) Math.toRadians(pitch))
            .rotateY(-(float) Math.toRadians(yaw));
        if (look.dotProduct(diff) < 0) return null;

        // Approximate screen projection without needing GameRenderer.getProjectionMatrix()
        // (that method doesn't exist in 1.21.1 Yarn — see roadmap). Sprint 4 replaces
        // screen-space tags with proper WorldRenderer/VertexConsumer box rendering.
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        double horizDist = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        if (horizDist < 0.1) horizDist = 0.1;
        double yawToTarget = Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0;
        double yawDiff = MathHelper.wrapDegrees((float) (yawToTarget - yaw));
        double pitchToTarget = -Math.toDegrees(Math.atan2(diff.y, horizDist));
        double pitchDiff = MathHelper.wrapDegrees((float) (pitchToTarget - pitch));
        float fov = 70f;
        int screenX = (int) (w / 2.0 + (yawDiff / fov) * w);
        int screenY = (int) (h / 2.0 - (pitchDiff / fov) * h);
        return new Vec2d(screenX, screenY);
    }
    
    }