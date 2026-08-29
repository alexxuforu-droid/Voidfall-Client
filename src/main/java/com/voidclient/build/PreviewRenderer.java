package com.voidclient.build;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

/**
 * In-world build preview renderer.
 *
 * Restored after Phase 0 cleanup so InGameHudMixin and WorldRendererMixin
 * still compile. The building modules that previously drove this were removed
 * in the b65 refactor; this stub is a permanent safe-no-op so the call sites
 * don't have to be threaded with null checks.
 */
public final class PreviewRenderer {
    private PreviewRenderer() {}

    public static boolean isEnabled() { return false; }

    public static void render(DrawContext context) {
        // no-op
    }

    public static void render(MatrixStack matrices, float tickDelta) {
        // no-op
    }
}