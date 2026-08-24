package com.voidclient.ui.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public class VoidRender {
    
    // Void Theme Colors
    public static final int COLOR_PRIMARY = 0xFF1a0a2e;      // Deep void purple
    public static final int COLOR_SECONDARY = 0xFF2d1b4e;     // Lighter purple
    public static final int COLOR_ACCENT = 0xFF00ffff;        // Cyan glow
    public static final int COLOR_ACCENT2 = 0xFFFF00ff;       // Magenta glow
    public static final int COLOR_SUCCESS = 0xFF00ff88;       // Void green
    public static final int COLOR_WARNING = 0xFFffaa00;       // Amber
    public static final int COLOR_ERROR = 0xFFff0044;         // Void red
    public static final int COLOR_TEXT = 0xFFffffff;          // White
    public static final int COLOR_TEXT_SECONDARY = 0xFF8888aa; // Muted purple
    public static final int COLOR_BACKGROUND = 0xFF0a0a14;    // Almost black
    public static final int COLOR_SURFACE = 0xFF141428;       // Dark panel
    public static final int COLOR_BORDER = 0xFF2a2a4a;        // Subtle border
    public static final int COLOR_HOVER = 0xFF3a3a5a;         // Hover state
    
    private static float animTime = 0;
    
    // Draw filled rounded rectangle
    public static void drawRoundedRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        // Top-left corner
        ctx.fill(x + radius, y, x + w - radius, y + h, color);
        ctx.fill(x, y + radius, x + w, y + h - radius, color);
        
        // Corners using small fills (approximation)
        ctx.fill(x, y, x + radius, y + radius, color);
        ctx.fill(x + w - radius, y, x + w, y + radius, color);
        ctx.fill(x, y + h - radius, x + radius, y + h, color);
        ctx.fill(x + w - radius, y + h - radius, x + w, y + h, color);
    }
    
    // Draw rounded rect with border
    public static void drawRoundedRectWithBorder(DrawContext ctx, int x, int y, int w, int h, 
                                                  int radius, int bgColor, int borderColor) {
        // Background
        drawRoundedRect(ctx, x, y, w, h, radius, bgColor);
        
        // Border (top, bottom, left, right)
        ctx.fill(x + radius, y, x + w - radius, y + 1, borderColor);
        ctx.fill(x + radius, y + h - 1, x + w - radius, y + h, borderColor);
        ctx.fill(x, y + radius, x + 1, y + h - radius, borderColor);
        ctx.fill(x + w - 1, y + radius, x + w, y + h - radius, borderColor);
    }
    
    // Draw glowing border effect
    public static void drawGlowBorder(DrawContext ctx, int x, int y, int w, int h, 
                                       int color, float intensity) {
        int alpha = (int) (40 * intensity);
        int glowColor = (color & 0x00FFFFFF) | (alpha << 24);
        
        // Outer glow
        ctx.fill(x - 2, y - 2, x + w + 2, y + h + 2, glowColor);
        
        // Inner glow
        alpha = (int) (80 * intensity);
        glowColor = (color & 0x00FFFFFF) | (alpha << 24);
        ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, glowColor);
    }
    
    // Draw gradient background
    public static void drawGradient(DrawContext ctx, int x, int y, int w, int h, 
                                     int colorTop, int colorBottom) {
        for (int i = 0; i < h; i++) {
            float ratio = (float) i / h;
            int r = (int) (lerp((colorTop >> 16) & 0xFF, (colorBottom >> 16) & 0xFF, ratio));
            int g = (int) (lerp((colorTop >> 8) & 0xFF, (colorBottom >> 8) & 0xFF, ratio));
            int b = (int) (lerp(colorTop & 0xFF, colorBottom & 0xFF, ratio));
            int a = 0xFF;
            
            int color = (a << 24) | (r << 16) | (g << 8) | b;
            ctx.fill(x, y + i, x + w, y + i + 1, color);
        }
    }
    
    // Draw text with glow effect
    public static void drawGlowText(DrawContext ctx, String text, int x, int y, 
                                     int color, float glowIntensity) {
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        
        // Draw glow (shadow layers)
        if (glowIntensity > 0) {
            int glowAlpha = (int) (100 * glowIntensity);
            int glowColor = (color & 0x00FFFFFF) | (glowAlpha << 24);
            
            ctx.drawTextWithShadow(textRenderer, Text.of(text), x - 1, y, glowColor);
            ctx.drawTextWithShadow(textRenderer, Text.of(text), x + 1, y, glowColor);
            ctx.drawTextWithShadow(textRenderer, Text.of(text), x, y - 1, glowColor);
            ctx.drawTextWithShadow(textRenderer, Text.of(text), x, y + 1, glowColor);
        }
        
        // Draw main text
        ctx.drawTextWithShadow(textRenderer, Text.of(text), x, y, color);
    }
    
    // Draw centered text with glow
    public static void drawCenteredGlowText(DrawContext ctx, String text, int centerX, int y,
                                             int color, float glowIntensity) {
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        int textWidth = textRenderer.getWidth(text);
        drawGlowText(ctx, text, centerX - textWidth / 2, y, color, glowIntensity);
    }
    
    // Draw progress bar
    public static void drawProgressBar(DrawContext ctx, int x, int y, int w, int h,
                                        float progress, int bgColor, int fillColor) {
        // Background
        drawRoundedRect(ctx, x, y, w, h, h / 2, bgColor);
        
        // Fill
        int fillWidth = (int) (w * MathHelper.clamp(progress, 0, 1));
        if (fillWidth > 0) {
            drawRoundedRect(ctx, x, y, fillWidth, h, h / 2, fillColor);
        }
    }
    
    // Draw toggle switch
    public static void drawToggle(DrawContext ctx, int x, int y, boolean enabled, float animProgress) {
        int width = 40;
        int height = 20;
        int knobSize = 16;
        
        // Track
        int trackColor = enabled ? COLOR_SUCCESS : COLOR_BORDER;
        drawRoundedRect(ctx, x, y, width, height, height / 2, trackColor);
        
        // Knob
        int knobX = enabled ? x + width - knobSize - 2 : x + 2;
        int knobTargetX = enabled ? x + width - knobSize - 2 : x + 2;
        
        // Animated knob position
        float animKnobX = x + 2 + (width - knobSize - 4) * animProgress;
        
        drawRoundedRect(ctx, (int) animKnobX, y + 2, knobSize, knobSize, knobSize / 2, COLOR_TEXT);
    }
    
    // Draw slider
    public static void drawSlider(DrawContext ctx, int x, int y, int w, int h,
                                   float value, int bgColor, int fillColor) {
        // Track background
        drawRoundedRect(ctx, x, y + h/2 - 2, w, 4, 2, bgColor);
        
        // Fill
        int fillWidth = (int) (w * MathHelper.clamp(value, 0, 1));
        if (fillWidth > 0) {
            drawRoundedRect(ctx, x, y + h/2 - 2, fillWidth, 4, 2, fillColor);
        }
        
        // Knob
        int knobX = x + fillWidth - 8;
        int knobY = y + h/2 - 8;
        drawRoundedRect(ctx, knobX, knobY, 16, 16, 8, COLOR_TEXT);
    }
    
    // Draw checkbox
    public static void drawCheckbox(DrawContext ctx, int x, int y, boolean checked) {
        int size = 16;
        
        // Box
        drawRoundedRectWithBorder(ctx, x, y, size, size, 3, 
            checked ? COLOR_ACCENT : COLOR_SURFACE, 
            checked ? COLOR_ACCENT : COLOR_BORDER);
        
        // Check mark
        if (checked) {
            ctx.fill(x + 3, y + 8, x + 7, y + 10, COLOR_TEXT);
            ctx.fill(x + 7, y + 10, x + 13, y + 4, COLOR_TEXT);
        }
    }
    
    // Draw dropdown
    public static void drawDropdown(DrawContext ctx, int x, int y, int w, int h,
                                     String selected, boolean expanded) {
        // Background
        drawRoundedRectWithBorder(ctx, x, y, w, h, 4, COLOR_SURFACE, COLOR_BORDER);
        
        // Text
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        ctx.drawTextWithShadow(textRenderer, Text.of(selected), x + 8, y + (h - 8) / 2, COLOR_TEXT);
        
        // Arrow
        String arrow = expanded ? "▲" : "▼";
        int arrowWidth = textRenderer.getWidth(arrow);
        ctx.drawTextWithShadow(textRenderer, Text.of(arrow), x + w - arrowWidth - 8, y + (h - 8) / 2, COLOR_TEXT_SECONDARY);
    }
    
    // Draw tooltip
    public static void drawTooltip(DrawContext ctx, List<String> lines, int x, int y) {
        if (lines.isEmpty()) return;
        
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        
        // Calculate size
        int maxWidth = 0;
        for (String line : lines) {
            int lineWidth = textRenderer.getWidth(line);
            if (lineWidth > maxWidth) maxWidth = lineWidth;
        }
        
        int tooltipWidth = maxWidth + 16;
        int tooltipHeight = lines.size() * 12 + 8;
        
        // Ensure tooltip stays on screen
        int screenWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
        int screenHeight = MinecraftClient.getInstance().getWindow().getScaledHeight();
        
        if (x + tooltipWidth > screenWidth) x = screenWidth - tooltipWidth - 4;
        if (y + tooltipHeight > screenHeight) y = screenHeight - tooltipHeight - 4;
        
        // Background
        drawRoundedRectWithBorder(ctx, x, y, tooltipWidth, tooltipHeight, 6, 
            0xE0141428, COLOR_ACCENT);
        
        // Text
        int textY = y + 4;
        for (String line : lines) {
            ctx.drawTextWithShadow(textRenderer, Text.of(line), x + 8, textY, COLOR_TEXT);
            textY += 12;
        }
    }
    
    // Helper: lerp
    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
    
    // Get current theme
    public static com.voidclient.ui.theme.VoidTheme getCurrent() {
        return com.voidclient.ui.theme.VoidTheme.getCurrent();
    }
    
    // With alpha helper
    public static int withAlpha(int color, float alpha) {
        int a = (int) (255 * Math.min(1, Math.max(0, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }
    
    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
    
    // Update animation time
    public static void updateAnimTime(float delta) {
        animTime += delta;
    }
    
    public static float getAnimTime() {
        return animTime;
    }
    
    // Pulse effect (returns 0-1)
    public static float pulse(float speed) {
        return (float) (Math.sin(animTime * speed) * 0.5 + 0.5);
    }
    
    // Glow pulse
    public static float glowPulse() {
        return pulse(2.0f) * 0.5f + 0.3f;
    }
}
