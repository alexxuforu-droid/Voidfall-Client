package com.voidclient.build;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

/**
 * P3.4 (HANDS): the build preview — enabled while a wand selection is
 * in progress. WorldRendererMixin draws the 3D ghost box; this class
 * carries the enable-state and the HUD status line (InGameHudMixin).
 *
 * <p>Before P1: {@code isEnabled() == false} hardcoded — the ghost-box
 * renderer never fired, CopyPaste was 100% dead.</p>
 */
public final class PreviewRenderer {
    private PreviewRenderer() {}

    /** Enabled while the player holds the wand (the 3D ghost box shows). */
    public static boolean isEnabled() {
        return WandSelection.isHoldingWand();
    }

    /** HUD status line: the wand's current selection state. */
    public static void render(DrawContext context) {
        if (!isEnabled()) return;
        try {
            var mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            String line = WandSelection.getInstance().describe();
            int w = mc.textRenderer.getWidth(line);
            int x = (mc.getWindow().getScaledWidth() - w) / 2;
            int y = mc.getWindow().getScaledHeight() / 4;
            context.drawTextWithShadow(mc.textRenderer, line, x, y, 0xFFFFFFFF);
        } catch (Throwable ignored) {}
    }

    /** Kept for the mixin's 3D path (world draw happens in WorldRendererMixin). */
    public static void render(MatrixStack matrices, float tickDelta) {
        // The 3D ghost box is drawn by WorldRendererMixin directly.
    }
}
