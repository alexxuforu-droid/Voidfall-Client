package com.voidclient.visual.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;

import java.awt.*;

/**
 * Core rendering utilities for visual systems.
 * Provides low-level rendering primitives for ESP, tracers, chams, x-ray, etc.
 */
public class VoidRender {
    
    private static float animTime = 0;
    public static int COLOR_ACCENT = 0xFF00D4AA; // Changed from final to mutable, matches VoidConfig default
    public static final int COLOR_TEXT = 0xFFFFFFFF;
    public static final int COLOR_TEXT_SECONDARY = 0xFFAAAAAA;
    public static final int COLOR_SURFACE = 0xFF1E1E1E;
    public static final int COLOR_BORDER = 0xFF333333;
    public static final int COLOR_SUCCESS = 0xFF00FF88;
    public static final int COLOR_WARNING = 0xFFFFAA00;
    public static final int COLOR_ERROR = 0xFFFF3333;
    
    public static void updateAnimTime(float delta) {
        animTime += delta;
    }
    
    public static float getAnimTime() {
        return animTime;
    }
    
    public static void setAccentColor(int color) {
        COLOR_ACCENT = color;
    }
    
    public static int getAccentColor() {
        return COLOR_ACCENT;
    }
    
    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
    
    public static int lerpColor(int color1, int color2, float t) {
        int r1 = (color1 >> 16) & 0xFF;
        int g1 = (color1 >> 8) & 0xFF;
        int b1 = color1 & 0xFF;
        int a1 = (color1 >> 24) & 0xFF;
        
        int r2 = (color2 >> 16) & 0xFF;
        int g2 = (color2 >> 8) & 0xFF;
        int b2 = color2 & 0xFF;
        int a2 = (color2 >> 24) & 0xFF;
        
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        int a = (int) (a1 + (a2 - a1) * t);
        
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
    
    public static int rainbow(float speed, float offset) {
        float hue = (System.currentTimeMillis() * speed + offset) % 1.0f;
        return Color.HSBtoRGB(hue, 1.0f, 1.0f);
    }
    
    public static int pulseColor(int baseColor, float speed, float minAlpha, float maxAlpha) {
        float alpha = minAlpha + (maxAlpha - minAlpha) * (MathHelper.sin(System.currentTimeMillis() * speed) * 0.5f + 0.5f);
        return withAlpha(baseColor, (int) (alpha * 255));
    }
    
    // --- 3D Rendering Primitives ---
    
    public static void drawLine3D(MatrixStack matrices, VertexConsumerProvider vertexConsumers, 
                                   Vec3d start, Vec3d end, int color, float width) {
        // Implementation would use BufferBuilder to draw lines in 3D
    }
    
    public static void drawBox3D(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                   net.minecraft.util.math.Box box, int color, float lineWidth) {
        // Draw 3D wireframe box
    }
    
    public static void drawFilledBox3D(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                        net.minecraft.util.math.Box box, int color) {
        // Draw filled 3D box
    }
    
    // --- 2D Screen Space Rendering ---
    
    public static void drawRect(DrawContext context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + height, color);
    }
    
    public static void drawRoundedRect(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        context.fill(x, y, x + width, y + height, color);
    }
    
    public static void drawRoundedRectWithBorder(DrawContext context, int x, int y, int width, int height, int radius, int bgColor, int borderColor) {
        drawRoundedRect(context, x, y, width, height, radius, bgColor);
        drawBorder(context, x, y, width, height, 1, borderColor);
    }
    
    public static void drawBorder(DrawContext context, int x, int y, int width, int height, int thickness, int color) {
        context.fill(x, y, x + width, y + thickness, color);
        context.fill(x, y + height - thickness, x + width, y + height, color);
        context.fill(x, y, x + thickness, y + height, color);
        context.fill(x + width - thickness, y, x + width, y + height, color);
    }
    
    public static void drawProgressBar(DrawContext context, int x, int y, int width, int height, float progress, int bgColor, int fillColor) {
        context.fill(x, y, x + width, y + height, bgColor);
        int fillWidth = (int) (width * MathHelper.clamp(progress, 0, 1));
        if (fillWidth > 0) {
            context.fill(x, y, x + fillWidth, y + height, fillColor);
        }
    }
    
    public static void drawCircle(DrawContext context, int centerX, int centerY, int radius, int color, int segments) {
        double angleStep = 2 * Math.PI / segments;
        int lastX = centerX + radius;
        int lastY = centerY;
        
        for (int i = 1; i <= segments; i++) {
            double angle = i * angleStep;
            int x = centerX + (int) (Math.cos(angle) * radius);
            int y = centerY + (int) (Math.sin(angle) * radius);
            
            drawLine(context, lastX, lastY, x, y, 1, color);
            
            lastX = x;
            lastY = y;
        }
    }
    
    public static void drawLine(DrawContext context, int x1, int y1, int x2, int y2, int thickness, int color) {
        if (x1 == x2) {
            context.fill(x1, Math.min(y1, y2), x1 + thickness, Math.max(y1, y2) + thickness, color);
        } else if (y1 == y2) {
            context.fill(Math.min(x1, x2), y1, Math.max(x1, x2) + thickness, y1 + thickness, color);
        }
    }
    
    // --- World to Screen Projection ---
    
    public static record Vec2d(int x, int y) {}
    
    public static Vec2d projectToScreen(Camera camera, Vec3d worldPos) {
        var mc = MinecraftClient.getInstance();
        if (mc.gameRenderer == null) return null;
        
        Vec3d camPos = camera.getPos();
        Vec3d relPos = worldPos.subtract(camPos);
        
        // Simple orthographic projection for now
        float x = (float) relPos.x;
        float y = (float) relPos.y;
        float z = (float) relPos.z;
        
        // Simple perspective projection
        float fov = 70.0f;
        float aspect = mc.getWindow().getScaledWidth() / (float) mc.getWindow().getScaledHeight();
        float fovRad = (float) Math.toRadians(70.0);
        float f = 1.0f / (float) Math.tan(Math.toRadians(70.0) / 2.0);
        
        float clipX = x * 100;
        float clipY = y * 100 / mc.getWindow().getScaledHeight() * mc.getWindow().getScaledWidth();
        float clipW = z;
        
        if (clipW < 0.1f) return null;
        
        float ndcX = x / z;
        float ndcY = y / z;
        
        int width = mc.getWindow().getScaledWidth();
        int height = mc.getWindow().getScaledHeight();
        
        int screenX = (int) ((ndcX * 0.5f + 0.5f) * width);
        int screenY = (int) ((-ndcY * 0.5f + 0.5f) * height);
        
        return new Vec2d((int)(x * 100 + width / 2), (int)(y * 100 + height / 2));
    }
    
    // --- Text Rendering Helpers ---
    
    public static void drawTextWithShadow(DrawContext context, String text, int x, int y, int color) {
        context.drawTextWithShadow(mc().textRenderer, text, x, y, color);
    }
    
    public static void drawCenteredText(DrawContext context, String text, int centerX, int y, int color) {
        int width = mc().textRenderer.getWidth(text);
        drawTextWithShadow(context, text, centerX - width / 2, y, color);
    }
    
    public static void drawRightAlignedText(DrawContext context, String text, int rightX, int y, int color) {
        int width = mc().textRenderer.getWidth(text);
        drawTextWithShadow(context, text, rightX - width, y, color);
    }
    
    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }
}