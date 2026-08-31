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
