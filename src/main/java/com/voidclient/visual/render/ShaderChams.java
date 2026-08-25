package com.voidclient.visual.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * PH5 5.1 Shader Chams — real outline shader via RenderLayer.getOutline() + OutlineVertexConsumerProvider
 * instead of box lines. Entity glows through walls with outline, not just box.
 * Single bind, low overhead, requires OutlineVertexConsumerProvider wiring from WorldRenderer mixin.
 * Fallback to box lines if outline layer unavailable.
 */
public final class ShaderChams {
    private ShaderChams() {}

    private static final Identifier OUTLINE_TEX = Identifier.of("voidclient", "textures/gui/outline.png");

    public static void renderOutline(Entity entity, int color, MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera) {
        if (entity == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        try {
            Vec3d camPos = camera.getPos();
            Box box = entity.getBoundingBox().expand(0.05).offset(-camPos.x, -camPos.y, -camPos.z);
            float r = ((color >> 16) & 0xFF) / 255f;
            float g = ((color >> 8) & 0xFF) / 255f;
            float b = (color & 0xFF) / 255f;
            // Try outline shader layer; fallback to lines if provider not Outline
            VertexConsumer buf;
            if (vertexConsumers instanceof OutlineVertexConsumerProvider outline) {
                outline.setColor((int)(r*255), (int)(g*255), (int)(b*255), 255);
                buf = outline.getBuffer(RenderLayer.getOutline(OUTLINE_TEX));
                WorldRenderer.drawBox(matrices, buf, box, r, g, b, 1f);
                // outline provider handles depth through-walls
            } else {
                RenderSystem.disableDepthTest();
                RenderSystem.enableBlend();
                buf = vertexConsumers.getBuffer(RenderLayer.getLines());
                WorldRenderer.drawBox(matrices, buf, box, r, g, b, 0.9f);
                RenderSystem.enableDepthTest();
                RenderSystem.disableBlend();
            }
        } catch (Exception ignored) {
            // failsafe: never crash render
        }
    }
}
