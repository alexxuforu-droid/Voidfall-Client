package com.voidclient.ui.buildreplay;

import com.voidclient.ai.build.BuildRecorder;
import com.voidclient.ui.VoidScreen;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * BLACK_MILK Feature 6 (TIME MACHINE) — the replay scrubber.
 *
 * <p>»Drag through the build tick-by-tick, watch the structure rise.« A
 * timeline strip at the bottom: left/right arrows step one placement,
 * the slider scrubbs continuously, PLAY auto-advances. The event list
 * (position + block) renders in time order above; the scrub head
 * highlights the current step.</p>
 */
public class BuildReplayScreen extends VoidScreen {

    private static final int PADDING = 18;
    private static final int VISIBLE_EVENTS = 12;

    private final BuildRecorder.Replay replay;
    private int step;          // 0..places.size
    private boolean playing;
    private long lastAdvanceAt;

    public BuildReplayScreen(BuildRecorder.Replay replay) {
        super(Text.of("Build Replay"));
        this.replay = replay;
        this.step = 0;
        this.playing = false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xB8000000);
        VoidRender.voidBackdrop(ctx, this.width, this.height);
        var tr = this.textRenderer;

        // Header
        ctx.drawTextWithShadow(tr, "§l§bBUILD REPLAY", PADDING, 12, VoidRender.TEXT);
        String meta = replay.structure + " · " + replay.totalBlocks + " blocks"
            + (replay.fullDetail ? "" : " (summary mode)");
        int mw = tr.getWidth(meta);
        ctx.drawTextWithShadow(tr, "§7" + meta, this.width - PADDING - mw, 14, VoidRender.TEXT_3);

        int n = replay.places.size();
        if (n == 0) {
            ctx.drawCenteredTextWithShadow(tr, Text.of("§7No placement details recorded (summary mode)."),
                this.width / 2, this.height / 2, VoidRender.TEXT_3);
            return;
        }

        // Auto-play advance (~120ms per step)
        if (playing) {
            long now = System.currentTimeMillis();
            if (now - lastAdvanceAt > 120) {
                lastAdvanceAt = now;
                step = (step + 1) % (n + 1);
            }
        }

        // Event list — the visible window around the scrub head
        int listY = 44;
        int rowH = 16;
        int from = Math.max(0, Math.min(step - VISIBLE_EVENTS / 2, n - VISIBLE_EVENTS));
        for (int i = 0; i < VISIBLE_EVENTS && from + i < n; i++) {
            var p = replay.places.get(from + i);
            int y = listY + i * rowH;
            boolean isHead = from + i == step - 1;
            if (isHead) {
                ctx.fill(PADDING, y, this.width - PADDING, y + rowH - 1,
                    VoidRender.withAlpha(VoidRender.ACCENT, 50));
            }
            ctx.drawTextWithShadow(tr, (isHead ? "§b\u25b8 " : "§8  ")
                    + (from + i + 1) + ". §f" + p.block()
                    + " §7@ " + p.x() + ", " + p.y() + ", " + p.z(),
                PADDING + 4, y + 2, VoidRender.TEXT);
        }

        // Scrubber bar (bottom)
        int barY = this.height - 64;
        int barW = this.width - PADDING * 2;
        int barX = PADDING;
        // track
        ctx.fill(barX, barY, barX + barW, barY + 4, VoidRender.withAlpha(VoidRender.LINE, 200));
        // fill up to head
        int headX = barX + (int) (barW * (step / (double) n));
        ctx.fill(barX, barY, headX, barY + 4, VoidRender.withAlpha(VoidRender.ACCENT, 230));
        // knob
        VoidRender.softFill(ctx, headX - 4, barY - 4, 9, 12, 3, VoidRender.ACCENT);
        // head label
        String head = step + " / " + n;
        ctx.drawCenteredTextWithShadow(tr, Text.of("§f" + head),
            this.width / 2, barY - 16, VoidRender.TEXT);

        // Transport buttons (bottom)
        int btnY = this.height - 40;
        int btnW = 72, btnH = 24;
        int prevX = PADDING;
        int playX = (this.width - btnW) / 2;
        int nextX = this.width - PADDING - btnW;

        drawBtn(ctx, tr, prevX, btnY, btnW, btnH, "\u00a77\u2190 STEP", mouseX, mouseY);
        drawBtn(ctx, tr, playX, btnY, btnW, btnH,
            playing ? "\u00a7c\u25a0 STOP" : "\u00a7a\u25b6 PLAY", mouseX, mouseY);
        drawBtn(ctx, tr, nextX, btnY, btnW, btnH, "STEP \u2192", mouseX, mouseY);
    }

    private void drawBtn(DrawContext ctx, net.minecraft.client.font.TextRenderer tr, int x, int y, int w, int h, String label,
                        int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        VoidRender.softPanel(ctx, x, y, w, h, 5,
            hover ? VoidRender.SURFACE_2 : VoidRender.SURFACE, VoidRender.LINE);
        ctx.drawCenteredTextWithShadow(tr, Text.of(label), x + w / 2, y + 8, VoidRender.TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        int n = Math.max(1, replay.places.size());
        int btnY = this.height - 40;
        int btnW = 72, btnH = 24;
        if (mouseY >= btnY && mouseY <= btnY + btnH) {
            if (mouseX >= PADDING && mouseX <= PADDING + btnW) {
                step = Math.max(0, step - 1);
                playing = false;
                click();
                return true;
            }
            int playX = (this.width - btnW) / 2;
            if (mouseX >= playX && mouseX <= playX + btnW) {
                playing = !playing;
                lastAdvanceAt = System.currentTimeMillis();
                click();
                return true;
            }
            int nextX = this.width - PADDING - btnW;
            if (mouseX >= nextX && mouseX <= nextX + btnW) {
                step = Math.min(n, step + 1);
                click();
                return true;
            }
        }
        // Scrubber track click -> jump
        int barY = this.height - 64;
        int barW = this.width - PADDING * 2;
        if (mouseY >= barY - 8 && mouseY <= barY + 12 && mouseX >= PADDING && mouseX <= PADDING + barW) {
            step = (int) ((mouseX - PADDING) / (double) barW * n);
            step = Math.max(0, Math.min(n, step));
            click();
            return true;
        }
        return true;
    }

    /** SILK_LACQUER Wave 3 (VOICE): the screen joins the sound matrix. */
    private static void click() {
        try {
            com.voidclient.ui.sound.SoundManager.getInstance().playClick();
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int n = Math.max(1, replay.places.size());
        if (keyCode == 263 /* LEFT */) { step = Math.max(0, step - 1); playing = false; return true; }
        if (keyCode == 262 /* RIGHT */) { step = Math.min(n, step + 1); return true; }
        if (keyCode == 32 /* SPACE */) { playing = !playing; lastAdvanceAt = System.currentTimeMillis(); return true; }
        if (keyCode == 256 /* ESC */) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}