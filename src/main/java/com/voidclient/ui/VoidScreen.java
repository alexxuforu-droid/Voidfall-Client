package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Failsafe base for every Voidfall screen (VISUAL_ROADMAP Phase 0.2, law L8).
 * A render-path exception must NEVER crash the game: it logs once, flips to a
 * bare fallback frame, and the screen stays dismissable with ESC.
 *
 * Subclasses implement {@link #renderContent} instead of overriding render.
 */
public abstract class VoidScreen extends Screen {

    private boolean faulted;
    private boolean faultLogged;

    protected VoidScreen(Text title) {
        super(title);
    }

    /** The screen's real render body. Exceptions are contained here. */
    protected abstract void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta);

    /**
     * SILK_LACQUER Wave 1 (WIRING): the accessibility text scale, read at
     * render time. Snapped to the 0.8/0.9/1.0/1.1/1.25/1.5 steps per the
     * plan's pixel-font risk note (non-integer scales blur the bitmap
     * font); headless/absent configs read 1.0.
     */
    private static float fontScale() {
        try {
            var cfg = com.voidclient.config.VoidConfig.getInstance();
            if (cfg == null || cfg.visuals == null) return 1.0f;
            float raw = Math.max(0.8f, Math.min(1.5f, cfg.visuals.fontScale));
            float[] steps = {0.8f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f};
            float best = steps[0];
            for (float s : steps) {
                if (Math.abs(s - raw) < Math.abs(best - raw)) best = s;
            }
            return best;
        } catch (Throwable t) {
            return 1.0f;
        }
    }

    /** Vanilla widget pass for screens that mix in native controls. */
    protected final void renderWidgets(DrawContext ctx, int mouseX, int mouseY, float delta) {
        for (net.minecraft.client.gui.Element e : this.children()) {
            if (e instanceof net.minecraft.client.gui.Drawable d) {
                d.render(ctx, mouseX, mouseY, delta);
            }
        }
    }

    @Override
    public final void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // SILK_LACQUER Wave 1 (WIRING): fontScale finally does something.
        // The PALM slider wrote the config but nothing read it at render
        // time — a slider that changed nothing. Scale about the screen
        // center so panels grow symmetrically; skip entirely at 1.0 (the
        // common case costs zero matrix work).
        float scale = fontScale();
        boolean scaled = scale != 1.0f;
        if (scaled) {
            var matrices = ctx.getMatrices();
            matrices.push();
            matrices.translate(this.width / 2.0f, this.height / 2.0f, 0);
            matrices.scale(scale, scale, 1.0f);
            matrices.translate(-this.width / 2.0f, -this.height / 2.0f, 0);
        }
        try {
            renderInner(ctx, mouseX, mouseY, delta);
        } finally {
            if (scaled) ctx.getMatrices().pop();
        }
    }

    private void renderInner(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (!faulted) {
            try {
                renderContent(ctx, mouseX, mouseY, delta);
            } catch (Exception e) {
                faulted = true;
                // GLASS_MARROW Vein 6 (RIBBON): feed the caught fault into
                // local telemetry (no-op when disabled).
                com.voidclient.telemetry.Telemetry.recordCrash(e, getClass().getSimpleName());
                if (!faultLogged) {
                    faultLogged = true;
                    VoidClientMod.LOGGER.error(
                        "[VOIDFALL] render fault in " + getClass().getSimpleName()
                        + " — failsafe frame active", e);
                    // SILK_LACQUER Wave 1 (WIRING): escalate to the friendly
                    // recovery modal (collapsible trace + KEEP PLAYING / QUIT).
                    // Deferred via execute() — setScreen mid-render is unsafe,
                    // this lands on the main thread after the current frame.
                    // Never escalates from the recovery screen itself (a fault
                    // there keeps the bare fallback frame instead of looping).
                    if (!(this instanceof CrashRecoveryScreen)) {
                        try {
                            net.minecraft.client.MinecraftClient.getInstance().execute(() ->
                                CrashRecoveryScreen.open(
                                    net.minecraft.client.MinecraftClient.getInstance(),
                                    e, getClass().getSimpleName()));
                        } catch (Throwable ignored) {
                            // The bare fallback frame below still covers us.
                        }
                    }
                }
            }
        }
        if (faulted) renderFallback(ctx);
    }

    private void renderFallback(DrawContext ctx) {
        ctx.fill(0, 0, this.width, this.height, 0xFF000000);
        TextRenderer tr = this.textRenderer;
        String name = getTitle().getString();
        ctx.drawCenteredTextWithShadow(tr, "\u00a7cRENDER FAULT // " + name,
            this.width / 2, this.height / 2 - 12, 0xFFFF3B5C);
        ctx.drawCenteredTextWithShadow(tr, "\u00a77logged to latest.log \u00b7 ESC to close",
            this.width / 2, this.height / 2 + 2, 0xFF9A9AA2);
        VoidRender.softFocusRing(ctx, this.width / 2 - 90, this.height / 2 - 22, 180, 36, 8,
            0xFFFF3B5C, 1f);
    }
}
