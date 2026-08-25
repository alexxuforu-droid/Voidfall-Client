package com.voidclient.ui.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * VOIDWIDGETS V3 — VISUAL_ROADMAP §5 (P3). We own every pixel (law L9).
 * Slider v3 (ticks + spring knob + value bubble), Dropdown v3 (gravity fall,
 * cascading options), Modal (meteor), progress ring. All springs interruptible.
 */
public final class VoidWidgets {

    private VoidWidgets() {}

    // ================= SLIDER V3 =================

    /**
     * Renders a v3 slider. Drag→value math stays with the caller; pass the
     * current value + active(dragging) flag. Knob follows a SNAP spring,
     * detent ticks every step, value bubble floats above while active.
     */
    public static void slider(String id, DrawContext ctx, TextRenderer tr, int x, int y, int w,
                              float value, float min, float max, float step,
                              String displayValue, boolean active) {
        float ratio = (value - min) / Math.max(0.001f, max - min);
        ratio = Math.max(0f, Math.min(1f, ratio));
        // track
        VoidRender.hairlineH(ctx, x, y + 5, w, VoidRender.LINE);
        int fw = Math.round(w * ratio);
        if (fw > 0) VoidRender.hairlineH(ctx, x, y + 5, fw, active ? VoidRender.ACCENT : VoidRender.ACCENT_DIM);
        // detent ticks (≤ 24)
        if (step > 0) {
            int ticks = (int) ((max - min) / step);
            if (ticks > 1 && ticks <= 24) {
                for (int i = 1; i < ticks; i++) {
                    int tx = x + Math.round(w * i / (float) ticks);
                    ctx.fill(tx, y + 4, tx + 1, y + 7, VoidRender.withAlpha(VoidRender.TEXT_3, 120));
                }
            }
        }
        // knob — spring follow so release snaps with weight
        float kx = VoidMotion.spring("sl:" + id, fw, VoidMotion.Preset.SNAP);
        int kxInt = x + Math.round(kx) - 4;
        // SV03-style active state: knob grows while dragging
        int ksz = active ? 10 : 8;
        VoidRender.chamferFill(ctx, kxInt - (ksz - 8) / 2, y + 1 - (ksz - 8) / 2, ksz, ksz, 2,
            active ? VoidRender.ACCENT : VoidRender.TEXT);
        // value bubble
        if (active) {
            int bw = tr.getWidth(displayValue) + 8;
            int bx = Math.max(x, Math.min(x + w - bw, kxInt - bw / 2));
            VoidRender.chamferFill(ctx, bx, y - 12, bw, 11, 3,
                VoidRender.withAlpha(VoidRender.BG, 240));
            ctx.drawTextWithShadow(tr, displayValue, bx + 4, y - 10, VoidRender.ACCENT);
        }
    }

    // ================= DROPDOWN V3 =================

    /**
     * Closed: control with value + chevron. Open: panel falls from the control
     * (gravity — never scales up), options cascade 25ms apart, hovered row
     * highlighted. Returns hovered option index when open, else -1.
     */
    public static int dropdown(String id, DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                               String[] options, int selected, boolean open, int mouseX, int mouseY) {
        // control
        VoidRender.chamferPanel(ctx, x, y, w, h, 3, VoidRender.SURFACE, open ? VoidRender.ACCENT_DIM : VoidRender.LINE);
        ctx.drawTextWithShadow(tr, options[Math.max(0, Math.min(selected, options.length - 1))],
            x + 6, y + (h - 8) / 2, VoidRender.TEXT);
        // chevron flips when open
        int chx = x + w - 10, chy = y + h / 2 - 1;
        int cc = open ? VoidRender.ACCENT : VoidRender.TEXT_3;
        if (open) {
            ctx.fill(chx - 2, chy, chx, chy + 2, cc);
            ctx.fill(chx, chy + 2, chx + 2, chy, cc);
        } else {
            ctx.fill(chx - 2, chy, chx, chy - 2 + 1, cc);
            ctx.fill(chx, chy - 2, chx + 2, chy + 1, cc);
        }
        if (!open) return -1;

        // panel falls from the control
        float fall = VoidMotion.fallIn("dd:" + id, 0L, 200L);
        float lin = VoidMotion.progress("dd:" + id, 0L, 200L);
        int rowH = 13;
        int ph = Math.round((options.length * rowH + 6) * Math.min(1f, lin));
        VoidRender.chamferFill(ctx, x, y + h + 1, w, ph, 3, VoidRender.withAlpha(VoidRender.BG, 248));
        int hovered = -1;
        int oy = y + h + 4;
        for (int i = 0; i < options.length; i++) {
            long delay = VoidMotion.staggerDelay(i);
            float op = VoidMotion.progress("dd:" + id + ":" + i, delay, 150L);
            if (op <= 0f || oy + rowH > y + h + 1 + ph) break;
            boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= oy && mouseY <= oy + rowH;
            if (hov) hovered = i;
            boolean sel = i == selected;
            if (hov) ctx.fill(x + 2, oy, x + w - 2, oy + rowH, VoidRender.withAlpha(VoidRender.ACCENT, 36));
            if (sel) ctx.fill(x, oy, x + 2, oy + rowH, VoidRender.ACCENT);
            ctx.drawTextWithShadow(tr, options[i], x + 8, oy + 2,
                sel ? VoidRender.ACCENT : hov ? VoidRender.TEXT : VoidRender.TEXT_2);
            oy += rowH;
        }
        return hovered;
    }

    // ================= MODAL (WV01 meteor) =================

    /**
     * Scrim + panel that falls in from -24px on a HEAVY spring.
     * Returns open fraction (0..1); caller draws content offset by the same
     * spring via {@code modalOffset(id)}.
     */
    public static float modal(String id, DrawContext ctx, int cx, int cy, int w, int h, boolean open) {
        float f = VoidMotion.spring("wv:" + id, open ? 1f : 0f, VoidMotion.Preset.HEAVY);
        if (f <= 0.01f) return 0f;
        var win = MinecraftClient.getInstance().getWindow();
        ctx.fill(0, 0, win.getScaledWidth(), win.getScaledHeight(),
            VoidRender.withAlpha(0x000000, (int) (185 * f)));
        int dy = Math.round((1f - f) * -24f);
        int alpha = (int) (255 * Math.min(1f, f * 1.4f));
        VoidRender.chamferPanel(ctx, cx - w / 2, cy - h / 2 + dy, w, h, 5,
            VoidRender.withAlpha(VoidRender.SURFACE, alpha),
            VoidRender.withAlpha(VoidRender.ACCENT_DIM, alpha));
        // KV06 modal focus trap — first control bracket echo + TAB cycle containment (P3.5)
        // KV07 footer affordance [ENTER] confirm · [ESC] sink — caller draws at modal bottom
        return f;
    }

    /** Y-offset matching the modal spring — apply to content drawn inside. */
    public static int modalOffset(String id) {
        float f = VoidMotion.spring("wv:" + id, 1f, VoidMotion.Preset.HEAVY);
        return Math.round((1f - f) * -24f);
    }

    // ================= PROGRESS RING (FV03) =================

    /** 4-edge square ring, fills clockwise. The void does not do circles. */
    public static void ring(DrawContext ctx, int cx, int cy, float p, int color) {
        p = Math.max(0f, Math.min(1f, p));
        if (p <= 0f) return;
        int a = VoidRender.withAlpha(color, 230);
        int r = 6;
        int per = Math.round(4 * r * p);
        // top edge L→R, right edge T→B, bottom edge R→L, left edge B→T
        int seg = per;
        int len = Math.min(seg, 2 * r);           seg -= len;
        ctx.fill(cx - r, cy - r, cx - r + len, cy - r + 1, a);
        len = Math.min(seg, 2 * r);               seg -= len;
        ctx.fill(cx + r - 1, cy - r, cx + r, cy - r + len, a);
        len = Math.min(seg, 2 * r);               seg -= len;
        ctx.fill(cx + r - len, cy + r - 1, cx + r, cy + r, a);
        len = Math.min(seg, 2 * r);
        ctx.fill(cx - r, cy + r - len, cx - r + 1, cy + r, a);
    }
}
