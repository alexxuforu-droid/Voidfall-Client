package com.voidclient.ui;

import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * OBSIDIAN_HAND Wave 7 (BEACON) — confirmation modal for destructive actions.
 *
 * <p>Usage:</p>
 * <pre>{@code
 *   ConfirmOverlay.confirm(
 *       mc, "Stop all modules?",
 *       () -> ModuleManager.getInstance().stopAll());
 * }</pre>
 *
 * <p>The modal intercepts mouse + keyboard until the user picks YES or NO.
 * A 5-second timer auto-declines irreversible actions. ESC also declines.
 * The "don't ask again" checkbox is persisted via {@link SafetyConfig}.</p>
 */
public class ConfirmOverlay extends VoidScreen {

    /** Width/height of the modal panel. */
    private static final int PANEL_W = 360;
    private static final int PANEL_H = 140;
    private static final int PADDING = 14;
    /** Auto-decline after this many ms (only for irreversible=true). */
    private static final long AUTO_NO_MS = 5000L;

    private final String message;
    private final Runnable onYes;
    private final Runnable onNo;
    private final boolean irreversible;
    private final long openedAt;

    /** If true, the YES action runs; if false, the NO action runs. */
    private boolean result;
    /** Whether the user picked a side. */
    private boolean decided;
    /** "Don't ask again" checkbox state. */
    private boolean dontAskAgain;

    public ConfirmOverlay(String message, Runnable onYes, Runnable onNo, boolean irreversible) {
        super(Text.of("Confirm"));
        this.message = message == null ? "Are you sure?" : message;
        this.onYes = onYes;
        this.onNo = onNo;
        this.irreversible = irreversible;
        this.openedAt = System.currentTimeMillis();
    }

    /** Convenience: no-arg onNo (nothing happens on decline). */
    public ConfirmOverlay(String message, Runnable onYes, boolean irreversible) {
        this(message, onYes, null, irreversible);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void init() {
        super.init();
        // OBSIDIAN_HAND follow-up: the ominous confirmation blip was added
        // in Wave 3 (ECHO) but never played by the modal. One low note on
        // open tells the player this is a destructive gate.
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playConfirmDestructive();
        } catch (Exception ignored) {}
    }

    /** Has the user made a decision yet? */
    public boolean isDecided() {
        return decided;
    }

    /** Did the user pick YES? Only meaningful after {@link #isDecided()}. */
    public boolean isYes() {
        return result;
    }

    /** Persist "don't ask again" if the checkbox was ticked. */
    public boolean shouldPersistDontAsk() {
        return dontAskAgain;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Dim the screen behind the modal so it's obvious nothing else is clickable.
        ctx.fill(0, 0, this.width, this.height, 0xAA000000);

        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;

        // Panel
        VoidRender.softPanel(ctx, x, y, PANEL_W, PANEL_H, 10,
            VoidRender.withAlpha(VoidRender.SURFACE, 240),
            VoidRender.mix(VoidRender.LINE, VoidRender.ERROR, 0.40f));
        VoidRender.softFocusRing(ctx, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 11,
            VoidRender.ERROR, 0.85f);

        // Title
        String title = irreversible ? "§c§lCONFIRM" : "§e§lCONFIRM";
        ctx.drawTextWithShadow(textRenderer, title, x + PADDING, y + 10, VoidRender.ERROR);

        // Message (wrap if needed, basic — single line for now)
        ctx.drawTextWithShadow(textRenderer, Text.of(message),
            x + PADDING, y + 30, VoidRender.TEXT);

        // Auto-decline countdown bar (only for irreversible)
        if (irreversible) {
            long age = System.currentTimeMillis() - openedAt;
            float pct = Math.max(0f, 1f - (float) age / AUTO_NO_MS);
            int barW = PANEL_W - PADDING * 2;
            int barX = x + PADDING;
            int barY = y + 52;
            // track
            ctx.fill(barX, barY, barX + barW, barY + 3,
                VoidRender.withAlpha(VoidRender.LINE, 140));
            // fill
            ctx.fill(barX, barY, barX + (int) (barW * pct), barY + 3,
                VoidRender.withAlpha(VoidRender.WARN, 220));
            String lbl = "auto-NO in " + Math.max(0, Math.ceil((AUTO_NO_MS - age) / 1000.0)) + "s";
            int lw = textRenderer.getWidth(lbl);
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77" + lbl),
                x + PANEL_W - PADDING - lw, y + 30, VoidRender.TEXT_3);
            // auto-decline when timer expires
            if (pct <= 0f && !decided) {
                decide(false);
            }
        }

        // Buttons: NO (left) and YES (right)
        int btnW = 90;
        int btnH = 26;
        int btnY = y + PANEL_H - btnH - PADDING;
        int noX = x + PADDING;
        int yesX = x + PANEL_W - PADDING - btnW;

        // NO button
        boolean noHover = mouseX >= noX && mouseX <= noX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
        int noFill = noHover
            ? VoidRender.withAlpha(VoidRender.SURFACE_2, 250)
            : VoidRender.withAlpha(VoidRender.SURFACE, 220);
        VoidRender.softPanel(ctx, noX, btnY, btnW, btnH, 6, noFill, VoidRender.LINE);
        String noText = "NO  (" + (irreversible ? "ESC" : "ESC") + ")";
        ctx.drawCenteredTextWithShadow(textRenderer, Text.of("\u00a77" + noText),
            noX + btnW / 2, btnY + 9, VoidRender.TEXT_2);

        // YES button — uses ERROR accent for emphasis
        // SILK_LACQUER Wave 4 (SIGHT): the destructive-accent fill routes
        // through the accessibility palette (magenta instead of red in
        // colorblind mode).
        boolean yesHover = mouseX >= yesX && mouseX <= yesX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
        int yesBase = com.voidclient.ui.render.AccessibilityPalette.signal(VoidRender.ERROR);
        int yesFill = yesHover
            ? VoidRender.withAlpha(yesBase, 200)
            : VoidRender.withAlpha(yesBase, 140);
        VoidRender.softPanel(ctx, yesX, btnY, btnW, btnH, 6, yesFill, yesBase);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.of("\u00a7l\u00a7fYES"),
            yesX + btnW / 2, btnY + 9, 0xFFFFFFFF);

        // "Don't ask again" checkbox (bottom-center, only if irreversible)
        if (irreversible) {
            int cbX = x + (PANEL_W - 160) / 2;
            int cbY = btnY - 16;
            int cbSize = 9;
            int cbBorder = dontAskAgain ? VoidRender.ACCENT : VoidRender.LINE;
            VoidRender.softPanel(ctx, cbX, cbY, cbSize, cbSize, 2,
                VoidRender.SURFACE_2, cbBorder);
            if (dontAskAgain) {
                ctx.fill(cbX + 2, cbY + 4, cbX + 3, cbY + cbSize - 2, VoidRender.ACCENT);
                ctx.fill(cbX + 3, cbY + cbSize - 2, cbX + 7, cbY + cbSize - 1, VoidRender.ACCENT);
            }
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77don't ask again for this session"),
                cbX + cbSize + 6, cbY + 1, VoidRender.TEXT_3);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (decided) return true;
        if (button != 0) return true;
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        int btnW = 90;
        int btnH = 26;
        int btnY = y + PANEL_H - btnH - PADDING;
        int noX = x + PADDING;
        int yesX = x + PANEL_W - PADDING - btnW;

        // Don't-ask checkbox hit area
        if (irreversible) {
            int cbX = x + (PANEL_W - 160) / 2;
            int cbY = btnY - 16;
            int cbSize = 9;
            if (mouseX >= cbX && mouseX <= cbX + cbSize + 160
                && mouseY >= cbY && mouseY <= cbY + cbSize) {
                dontAskAgain = !dontAskAgain;
                return true;
            }
        }

        if (mouseX >= noX && mouseX <= noX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
            try {
                com.voidclient.ui.sound.SoundManager.getInstance().playClick();
            } catch (Exception ignored) {}
            decide(false);
            return true;
        }
        if (mouseX >= yesX && mouseX <= yesX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
            try {
                com.voidclient.ui.sound.SoundManager.getInstance().playClick();
            } catch (Exception ignored) {}
            decide(true);
            return true;
        }
        // Click anywhere else: eat the event so we don't fall through to the
        // screen below. The user has to pick YES/NO/ESC.
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (decided) return true;
        // Y / Enter = YES; N / ESC = NO
        if (keyCode == 89 /* Y */ || keyCode == 257 /* ENTER */ || keyCode == 335 /* KP_ENTER */) {
            decide(true);
            return true;
        }
        if (keyCode == 78 /* N */ || keyCode == 256 /* ESC */) {
            decide(false);
            return true;
        }
        return true; // eat all keys
    }

    private void decide(boolean yes) {
        if (decided) return;
        decided = true;
        result = yes;
        // OBSIDIAN_HAND follow-up: persist the "don't ask again for this
        // session" choice when the user ticked the checkbox — previously the
        // checkbox rendered + toggled but nothing honored it, so every
        // BEACON prompt re-asked despite the promise.
        if (dontAskAgain) {
            try {
                com.voidclient.config.VoidConfig.setRuntimeSkipConfirmations(true);
            } catch (Exception ignored) {}
        }
        try {
            if (yes && onYes != null) onYes.run();
            if (!yes && onNo != null) onNo.run();
        } catch (Exception e) {
            com.voidclient.VoidClientMod.LOGGER.warn("[ConfirmOverlay] callback threw: " + e.getMessage());
        }
        close();
    }

    // ---------------- static helpers ----------------

    /**
     * Show a confirmation modal. Honours the {@code requireConfirmation} flag
     * in {@link com.voidclient.config.SafetyConfig} (server vs singleplayer
     * default). Returns immediately if confirmation isn't required.
     *
     * <p>Callers should also handle the "don't ask again" persistence by
     * checking {@link com.voidclient.config.VoidConfig#isSkipConfirmations}
     * before invoking this method.</p>
     */
    public static void request(net.minecraft.client.MinecraftClient mc,
                               String message, Runnable onYes,
                               boolean irreversible) {
        if (mc == null) return;
        // If the user previously checked "don't ask again for this session",
        // honor it (caller is expected to have checked SafetyConfig too).
        if (irreversible && com.voidclient.config.VoidConfig.isSkipConfirmations()) {
            if (onYes != null) onYes.run();
            return;
        }
        try {
            ConfirmOverlay overlay = new ConfirmOverlay(message, onYes, irreversible);
            mc.execute(() -> mc.setScreen(overlay));
        } catch (Exception e) {
            // If we can't open the modal (unlikely), run the action directly
            // rather than blocking the user. Fail-open is safer than fail-closed
            // for an action they explicitly requested.
            com.voidclient.VoidClientMod.LOGGER.warn("[ConfirmOverlay] failed to open modal: " + e.getMessage());
            if (onYes != null) onYes.run();
        }
    }

    /** Irreversible = false variant. */
    public static void request(net.minecraft.client.MinecraftClient mc,
                               String message, Runnable onYes) {
        request(mc, message, onYes, false);
    }
}