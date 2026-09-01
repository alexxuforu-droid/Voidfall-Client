package com.voidclient.ui;

import com.voidclient.i18n.LanguageManager;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * GLASS_MARROW Vein 3 (HOLLOW) — friendly crash screen.
 *
 * <p>Replaces the raw stack-trace dump when a mod-side throwable reaches
 * a top-level handler. Shows a calm one-liner, the exception summary, a
 * COLLAPSIBLE full trace, and RESTART / QUIT buttons. RESTART closes the
 * screen and resumes (the faulting subsystem is expected to have been
 * disabled by its guard); QUIT closes the game the way vanilla would.
 * ESC = RESTART.</p>
 *
 * <p>Per the plan's risk note: this can only catch throwables from OUR
 * code paths — if the JVM itself dies, no screen can render. Callers
 * should catch {@code Throwable} around risky work and open this via
 * {@link #open(MinecraftClient, Throwable, String)}.</p>
 */
import com.voidclient.i18n.LanguageManager;
public class CrashRecoveryScreen extends VoidScreen {

    private static final int PANEL_W = 440;
    private static final int PANEL_H = 250;
    private static final int PADDING = 16;

    private final Throwable cause;
    private final String where;
    private boolean traceExpanded;

    private CrashRecoveryScreen(Throwable cause, String where) {
        super(Text.of("Voidfall Recovery"));
        this.cause = cause;
        this.where = where == null ? "unknown" : where;
        this.traceExpanded = false;
    }

    /** Open the recovery screen on the client thread; never throws. */
    public static void open(MinecraftClient mc, Throwable cause, String where) {
        if (mc == null) return;
        try {
            CrashRecoveryScreen screen = new CrashRecoveryScreen(cause, where);
            mc.execute(() -> mc.setScreen(screen));
        } catch (Throwable ignored) {
            // Can't even open the screen — nothing more we can do here.
        }
    }

    @Override
    public boolean shouldPause() {
        return true; // something is broken; don't keep simulating behind it
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Full-screen scrim
        ctx.fill(0, 0, this.width, this.height, 0xEE000000);

        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;

        VoidRender.softPanel(ctx, x, y, PANEL_W, PANEL_H, 10,
            VoidRender.withAlpha(VoidRender.SURFACE, 250),
            VoidRender.mix(VoidRender.LINE, VoidRender.ERROR, 0.5f));
        VoidRender.softFocusRing(ctx, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 11,
            VoidRender.ERROR, 0.9f);

        // Header
        ctx.drawTextWithShadow(textRenderer, "\u00a7l\u00a7c" + LanguageManager.t("crash.title"),
            x + PADDING, y + 10, VoidRender.ERROR);
        String whereTxt = "§7in " + where;
        ctx.drawTextWithShadow(textRenderer, whereTxt, x + PADDING, y + 22, VoidRender.TEXT_3);

        // Calm one-liner
        int ly = y + 44;
        ctx.drawTextWithShadow(textRenderer, "§fSomething in the mod misbehaved and was stopped.",
            x + PADDING, ly, VoidRender.TEXT);
        ly += 14;
        ctx.drawTextWithShadow(textRenderer, "§7Your world and items are safe. You can continue below.",
            x + PADDING, ly, VoidRender.TEXT_2);

        // Exception summary line (always visible)
        ly += 22;
        String summary = cause == null ? "(no exception captured)"
            : cause.getClass().getSimpleName() + ": " + trim(cause.getMessage(), 90);
        ctx.drawTextWithShadow(textRenderer, "§e" + summary,
            x + PADDING, ly, VoidRender.WARN);
        ly += 16;

        // Trace toggle
        String toggleLabel = traceExpanded
            ? "\u00a77" + LanguageManager.t("crash.hide_details")
            : "\u00a77" + LanguageManager.t("crash.show_details");
        int tw = textRenderer.getWidth(toggleLabel);
        ctx.drawTextWithShadow(textRenderer, toggleLabel,
            x + PANEL_W - PADDING - tw, ly - 12, VoidRender.TEXT_3);
        if (mouseX >= x + PANEL_W - PADDING - tw && mouseX <= x + PANEL_W - PADDING
            && mouseY >= ly - 14 && mouseY <= ly - 2) {
            ctx.fill(x + PANEL_W - PADDING - tw, ly - 1, x + PANEL_W - PADDING, ly,
                VoidRender.withAlpha(VoidRender.ACCENT, 90));
        }

        // Collapsible trace (scroll-free: first N lines)
        if (traceExpanded && cause != null) {
            List<String> lines = traceLines(cause, 14);
            int ty = ly + 4;
            for (String line : lines) {
                ctx.drawTextWithShadow(textRenderer, "§8" + line,
                    x + PADDING, ty, VoidRender.TEXT_3);
                ty += 11;
                if (ty > y + PANEL_H - 50) break; // leave button room
            }
        }

        // Buttons: RESTART (left, accent) / QUIT (right, danger outline)
        int btnW = 110;
        int btnH = 26;
        int btnY = y + PANEL_H - btnH - PADDING;
        int restartX = x + PADDING;
        int quitX = x + PANEL_W - PADDING - btnW;

        boolean restartHover = inBox(mouseX, mouseY, restartX, btnY, btnW, btnH);
        int rFill = restartHover
            ? VoidRender.withAlpha(VoidRender.ACCENT, 230)
            : VoidRender.withAlpha(VoidRender.ACCENT, 170);
        VoidRender.softPanel(ctx, restartX, btnY, btnW, btnH, 6, rFill, VoidRender.ACCENT);
        ctx.drawCenteredTextWithShadow(textRenderer,
            Text.of("\u00a7l" + LanguageManager.t("common.keep_playing")),
            restartX + btnW / 2, btnY + 9, 0xFFFFFFFF);

        boolean quitHover = inBox(mouseX, mouseY, quitX, btnY, btnW, btnH);
        int qFill = quitHover
            ? VoidRender.withAlpha(VoidRender.SURFACE_2, 240)
            : VoidRender.withAlpha(VoidRender.SURFACE, 210);
        VoidRender.softPanel(ctx, quitX, btnY, btnW, btnH, 6, qFill, VoidRender.ERROR);
        ctx.drawCenteredTextWithShadow(textRenderer,
            Text.of("\u00a7c" + LanguageManager.t("common.quit_game")),
            quitX + btnW / 2, btnY + 9, VoidRender.ERROR);

        // Footer
        ctx.drawCenteredTextWithShadow(textRenderer,
            Text.of("\u00a78" + LanguageManager.t("crash.footer")),
            x + PANEL_W / 2, y + PANEL_H - 12, VoidRender.TEXT_3);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        int btnW = 110, btnH = 26;
        int btnY = y + PANEL_H - btnH - PADDING;

        // Trace toggle hit area (approximation of the label position)
        int ly = y + 44 + 14 + 22 + 16; // matches the render layout
        int tw = textRenderer.getWidth("§7[+] show full details") + 30;
        if (mouseX >= x + PANEL_W - PADDING - tw && mouseX <= x + PANEL_W - PADDING
            && mouseY >= ly - 16 && mouseY <= ly - 2) {
            traceExpanded = !traceExpanded;
            return true;
        }

        if (inBox(mouseX, mouseY, x + PADDING, btnY, btnW, btnH)) {
            // KEEP PLAYING — close the screen and continue
            close();
            return true;
        }
        if (inBox(mouseX, mouseY, x + PANEL_W - PADDING - btnW, btnY, btnW, btnH)) {
            // QUIT — the same path vanilla's quit button takes
            MinecraftClient.getInstance().scheduleStop();
            return true;
        }
        return true; // modal eats everything else
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 /* ESC */) {
            close();
            return true;
        }
        if (keyCode == 84 /* T — trace toggle */) {
            traceExpanded = !traceExpanded;
            return true;
        }
        return true; // modal eats keys
    }

    private static boolean inBox(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String trim(String s, int max) {
        if (s == null) return "(no message)";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    private static List<String> traceLines(Throwable t, int maxLines) {
        List<String> out = new ArrayList<>();
        StackTraceElement[] els = t.getStackTrace();
        for (int i = 0; i < els.length && out.size() < maxLines; i++) {
            out.add(els[i].toString());
        }
        if (t.getCause() != null && out.size() < maxLines) {
            out.add("caused by: " + t.getCause().getClass().getSimpleName());
            StackTraceElement[] causeEls = t.getCause().getStackTrace();
            for (int i = 0; i < causeEls.length && out.size() < maxLines; i++) {
                out.add("  " + causeEls[i]);
            }
        }
        return out;
    }
}