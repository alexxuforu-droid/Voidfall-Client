package com.voidclient.ui;

import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidGlyphs;
import com.voidclient.ui.render.VoidGlyphs.G;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SPECIMEN GALLERY — VISUAL_ROADMAP §4.9 (P1.5 PROOF).
 * Every catalog interaction as a labeled, replayable tile. Press a specimen's
 * key to fire it; 1-8 switch tabs; P plays the whole tab; ESC closes.
 * This screen is the proof surface for the micro-interaction catalog and the
 * regression harness target (qa_check drives it).
 */
public class FxGalleryScreen extends VoidScreen {

    private static final String[] TABS = {"HOVER", "PRESS", "TEXT", "LISTS", "WINDOW", "HUD", "AMBIENT", "DATA"};

    private static final class Spec {
        final String id, name, spec;
        final char key;
        final long dur;
        Spec(String id, String name, String spec, char key, long dur) {
            this.id = id; this.name = name; this.spec = spec; this.key = key; this.dur = dur;
        }
    }

    private static final Map<String, List<Spec>> TAB_SPECIMENS = new HashMap<>();
    private final Map<String, Long> fireAt = new HashMap<>();
    private final Map<String, Integer> odometers = new HashMap<>();

    private int tab = 0;
    private int rowTop = 74;
    private boolean playAll;
    private long playNextAt;
    private int playIdx;
    private float scroll = 0f;

    static {
        List<Spec> h = new ArrayList<>();
        h.add(new Spec("h01", "LIFT + SHADOW", "H01/HV04 -3px + darkens beneath", 'q', 1200));
        h.add(new Spec("h0406", "BRACKETS + HOP", "H04/H06 draw-in + 2px glyph hop", 'w', 1200));
        h.add(new Spec("h07", "UNDERLINE SWEEP", "H07 2px accent, left to right", 'e', 800));
        h.add(new Spec("h08", "GLOW HALO", "H08 outer accent ring", 'r', 1000));
        h.add(new Spec("h09", "CURSOR PARALLAX", "H09 leans toward your cursor (live)", 't', 1500));
        TAB_SPECIMENS.put("HOVER", h);

        List<Spec> p = new ArrayList<>();
        p.add(new Spec("pv01", "VOID PULL", "PV01 gravity blip under cursor", 'q', 300));
        p.add(new Spec("p03", "SCANLINE", "P03 1px accent sweep top-bottom", 'w', 260));
        p.add(new Spec("pv03", "HOLD RING", "PV03 hold-to-confirm fill", 'e', 700));
        p.add(new Spec("pv04", "SHAKE", "PV04 3-cycle spring shake", 'r', 260));
        TAB_SPECIMENS.put("PRESS", p);

        List<Spec> t = new ArrayList<>();
        t.add(new Spec("x01", "DECODE", "X01 scramble-resolve, locks L-R", 'q', 700));
        t.add(new Spec("s08", "TYPEWRITER", "S08 types + cursor blink x3", 'w', 900));
        t.add(new Spec("tv02", "ODOMETER", "TV02 digits roll to target", 'e', 800));
        t.add(new Spec("tv05", "ERROR SHAKE", "TV05 shake + red flash", 'r', 300));
        TAB_SPECIMENS.put("TEXT", t);

        List<Spec> l = new ArrayList<>();
        l.add(new Spec("s01", "CASCADE FALL", "S01 staggered fall-in, cap 14", 'q', 800));
        l.add(new Spec("m01", "DROP + WIPE", "M01/M03 -8px + 2px accent wipe", 'w', 500));
        l.add(new Spec("m02", "SINK", "M02 +6px, ease-in-quad + fade", 'e', 400));
        l.add(new Spec("m06", "COLLAPSE", "M06 height eases to 0", 'r', 600));
        TAB_SPECIMENS.put("LISTS", l);

        List<Spec> w = new ArrayList<>();
        w.add(new Spec("wv01", "MODAL METEOR", "WV01 falls in HEAVY + scrim", 'q', 700));
        w.add(new Spec("s06", "SINK OUT", "S06 +14px into the black", 'w', 400));
        TAB_SPECIMENS.put("WINDOW", w);

        List<Spec> u = new ArrayList<>();
        u.add(new Spec("u01", "ROW DESCEND", "U01 from screen edge, 250ms", 'q', 500));
        u.add(new Spec("d02", "BAR DRIP", "D02 tip sheds 2px droplet", 'w', 400));
        u.add(new Spec("d04", "DAMAGE FLASH", "D04 vignette drops 4px + brackets", 'e', 400));
        u.add(new Spec("d05", "HEARTBEAT", "D05 double-thump under 30% HP", 'r', 2400));
        TAB_SPECIMENS.put("HUD", u);

        List<Spec> a = new ArrayList<>();
        a.add(new Spec("a02", "FALLING STAR", "A02 30 deg streak, white-hot head", 'q', 700));
        a.add(new Spec("av02", "LOGO DRIP", "AV02 line + single droplet", 'w', 600));
        TAB_SPECIMENS.put("AMBIENT", a);

        List<Spec> d = new ArrayList<>();
        d.add(new Spec("nv03", "SPARKLINE", "NV03 draws in, latest point pulses", 'q', 600));
        d.add(new Spec("nv04", "MILESTONE", "NV04 motes burst and fall", 'w', 700));
        TAB_SPECIMENS.put("DATA", d);
    }

    public FxGalleryScreen() {
        super(Text.of("Specimen Gallery"));
    }

    private void fire(Spec s) {
        fireAt.put(s.id, System.currentTimeMillis());
        VoidMotion.restart("fx:" + s.id);
        if (s.id.equals("tv02")) odometers.put(s.id, 0);
        SoundManager.getInstance().playHover(1.1f);
    }

    private float p(String id, long dur, long now) {
        Long at = fireAt.get(id);
        if (at == null) return -1f;
        float p = (now - at) / (float) dur;
        return p >= 1f ? -1f : Math.max(0f, p);
    }

    /** hover-window helper: 1 while effect active (drives springs). */
    private float active(String id, long dur, long now) {
        return p(id, dur, now) >= 0f ? 1f : 0f;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        TextRenderer tr = this.textRenderer;
        long now = System.currentTimeMillis();
        mouseXCached = mouseX;

        ctx.fill(0, 0, width, height, VoidRender.VOID);
        VoidRender.starfield(ctx, width, height, 0.5f);

        // header
        VoidRender.decodeText(ctx, tr, "fxg", "SPECIMEN GALLERY", width / 2, 14,
            VoidRender.ACCENT, true, 500L);
        ctx.drawCenteredTextWithShadow(tr, "\u00a77every interaction, visible. keys 1-8 tabs \u00b7 P play tab \u00b7 ESC close",
            width / 2, 28, VoidRender.TEXT_3);

        // tab row
        int tx = 12;
        for (int i = 0; i < TABS.length; i++) {
            boolean sel = i == tab;
            int tw = tr.getWidth(TABS[i]) + 12;
            int col = sel ? VoidRender.ACCENT : VoidRender.TEXT_3;
            VoidRender.chamferFill(ctx, tx, 42, tw, 14, 3,
                VoidRender.withAlpha(sel ? VoidRender.ACCENT : VoidRender.SURFACE, sel ? 40 : 200));
            ctx.drawTextWithShadow(tr, TABS[i], tx + 6, 45, col);
            if (sel) VoidRender.hairlineH(ctx, tx, 56, tw, VoidRender.ACCENT);
            tx += tw + 6;
        }

        // PLAY ALL ring
        if (playAll) {
            List<Spec> specs = TAB_SPECIMENS.get(TABS[tab]);
            long period = 950L;
            long in = (now - playNextAt) + period;
            float ring = 1f - (in % period) / (float) period;
            drawRing(ctx, width - 30, 49, ring);
            if (now >= playNextAt) {
                playNextAt = now + period;
                if (playIdx >= specs.size()) {
                    playAll = false;
                } else {
                    fire(specs.get(playIdx++));
                }
            }
        }

        // specimens
        List<Spec> specs = TAB_SPECIMENS.get(TABS[tab]);
        int y = rowTop - Math.round(scroll);
        for (Spec s : specs) {
            boolean fired = p(s.id, s.dur, now) >= 0f || active(s.id, s.dur, now) > 0;
            int zoneX = width - 104;
            // row card
            VoidRender.chamferFill(ctx, 12, y, width - 24, 30, 4,
                VoidRender.withAlpha(VoidRender.SURFACE, 220));
            // hotkey chip
            VoidRender.chamferFill(ctx, 18, y + 8, 16, 14, 3,
                VoidRender.withAlpha(fired ? VoidRender.ACCENT : VoidRender.SURFACE_2, 255));
            ctx.drawCenteredTextWithShadow(tr, String.valueOf(s.key), 26, y + 11,
                fired ? VoidRender.ACCENT : VoidRender.TEXT_2);
            ctx.drawTextWithShadow(tr, "\u00a7f" + s.name, 42, y + 6, VoidRender.TEXT);
            ctx.drawTextWithShadow(tr, "\u00a77" + s.spec, 42, y + 17, VoidRender.TEXT_2);
            // demo zone
            ctx.fill(zoneX, y + 3, zoneX + 86, y + 27, VoidRender.withAlpha(VoidRender.BG, 255));
            VoidRender.chamferFill(ctx, zoneX, y + 3, 86, 24, 3,
                VoidRender.withAlpha(fired ? VoidRender.ACCENT_DIM : VoidRender.LINE, 200));
            renderEffect(ctx, s, zoneX + 3, y + 5, 80, 20, now);
            y += 34;
        }
        scroll *= 0.9f;

        VoidRender.hairlineH(ctx, 12, height - 26, width - 24, VoidRender.LINE);
        ctx.drawCenteredTextWithShadow(tr, "\u00a77press a specimen's key to fire it \u00b7 the catalog you can SEE",
            width / 2, height - 18, VoidRender.TEXT_3);
    }

    private int mouseXCached;

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int y = rowTop - Math.round(scroll);
            for (Spec s : TAB_SPECIMENS.get(TABS[tab])) {
                if (mouseX >= 12 && mouseX <= width - 12 && mouseY >= y && mouseY <= y + 30) {
                    fire(s);
                    return true;
                }
                y += 34;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, TAB_SPECIMENS.get(TABS[tab]).size() * 34 - (height - rowTop - 40));
        scroll = Math.max(-max, Math.min(0f, scroll - (float) verticalAmount * 12f));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode >= org.lwjgl.glfw.GLFW.GLFW_KEY_1 && keyCode <= org.lwjgl.glfw.GLFW.GLFW_KEY_8) {
            tab = keyCode - org.lwjgl.glfw.GLFW.GLFW_KEY_1;
            scroll = 0f;
            playAll = false;
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_P) {
            playAll = true;
            playIdx = 0;
            playNextAt = System.currentTimeMillis();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        for (Spec s : TAB_SPECIMENS.get(TABS[tab])) {
            if (s.key == chr) { fire(s); return true; }
        }
        return super.charTyped(chr, modifiers);
    }

    private void drawRing(DrawContext ctx, int cx, int cy, float p) {
        // 4-edge progress ring (chamfer-square style)
        int a = VoidRender.withAlpha(VoidRender.ACCENT, 230);
        int per = Math.round(12 * Math.max(0f, Math.min(1f, p)));
        ctx.fill(cx - 6, cy - 6, cx - 6 + per, cy - 5, a);
        ctx.fill(cx + 5, cy - 6, cx + 6, cy - 6 + per, a);
        ctx.fill(cx + 6 - per, cy + 5, cx + 6, cy + 6, a);
        ctx.fill(cx - 6, cy + 6 - per, cx - 5, cy + 6, a);
    }

    // ==================== effects ====================

    private void renderEffect(DrawContext ctx, Spec s, int x, int y, int w, int h, long now) {
        TextRenderer tr = this.textRenderer;
        String id = s.id;
        float pr = p(id, s.dur, now);
        float act = active(id, s.dur, now);

        switch (id) {
            case "h01" -> {
                float hv = VoidMotion.spring("fxg:h01", act, VoidMotion.Preset.FALL);
                int ry = y + 4 - Math.round(hv * 3f);
                if (hv > 0.05f) ctx.fill(x + 4, ry + 12, x + w - 4, ry + 14,
                    VoidRender.withAlpha(0x000000, (int) (140 * hv)));
                VoidRender.chamferFill(ctx, x + 10, ry, w - 20, 12, 3, VoidRender.SURFACE_2);
                ctx.drawCenteredTextWithShadow(tr, "TILE", x + w / 2, ry + 2,
                    VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv));
            }
            case "h0406" -> {
                float hv = VoidMotion.spring("fxg:h0406", act, VoidMotion.Preset.FALL);
                int hop = (hv > 0.02f && hv < 0.85f) ? -2 : 0;
                VoidRender.chamferFill(ctx, x + 10, y + 4, w - 20, 12, 3, VoidRender.SURFACE_2);
                VoidGlyphs.draw(ctx, G.STAR, x + 16, y + 7 + hop, 1,
                    VoidRender.mix(VoidRender.TEXT_2, VoidRender.ACCENT, hv));
                VoidRender.brackets(ctx, x + 9, y + 3, w - 18, 14, 5, VoidRender.ACCENT, hv);
            }
            case "h07" -> {
                float hv = VoidMotion.spring("fxg:h07", act, VoidMotion.Preset.FALL);
                ctx.drawCenteredTextWithShadow(tr, "BUTTON", x + w / 2, y + 3,
                    VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv));
                int lw = tr.getWidth("BUTTON");
                if (hv > 0.03f) ctx.fill(x + w / 2 - lw / 2, y + 13,
                    x + w / 2 - lw / 2 + Math.round(lw * hv), y + 15,
                    VoidRender.withAlpha(VoidRender.ACCENT, (int) (220 * hv)));
            }
            case "h08" -> {
                float hv = VoidMotion.spring("fxg:h08", act, VoidMotion.Preset.FALL);
                int ha = (int) (90 * hv);
                ctx.fill(x + 8, y + 2, x + w - 8, y + 3, VoidRender.withAlpha(VoidRender.ACCENT, ha));
                ctx.fill(x + 8, y + 17, x + w - 8, y + 18, VoidRender.withAlpha(VoidRender.ACCENT, ha));
                ctx.fill(x + 8, y + 3, x + 9, y + 17, VoidRender.withAlpha(VoidRender.ACCENT, ha));
                ctx.fill(x + w - 9, y + 3, x + w - 8, y + 17, VoidRender.withAlpha(VoidRender.ACCENT, ha));
                VoidRender.chamferFill(ctx, x + 12, y + 5, w - 24, 10, 3, VoidRender.SURFACE_2);
            }
            case "h09" -> {
                float par = VoidMotion.spring("fxg:h09",
                    Math.max(-1f, Math.min(1f, (mouseXFlag(x, w) - (x + w / 2f)) / 30f)));
                VoidRender.chamferFill(ctx, x + 14 + Math.round(par * 2f), y + 4, w - 28, 12, 3,
                    VoidRender.SURFACE_2);
                ctx.drawCenteredTextWithShadow(tr, "LEAN " + (par >= 0 ? "+" : "") + Math.round(par * 2),
                    x + w / 2, y + 7, VoidRender.TEXT_2);
            }
            case "pv01" -> {
                if (pr >= 0f) {
                    int sz = Math.max(1, Math.round(14 * (1f - pr)));
                    ctx.fill(x + w / 2 - sz / 2, y + h / 2 - sz / 2,
                        x + w / 2 + sz / 2, y + h / 2 + sz / 2,
                        VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * (1f - pr))));
                } else {
                    ctx.drawCenteredTextWithShadow(tr, "CLICK", x + w / 2, y + 6, VoidRender.TEXT_3);
                }
            }
            case "p03" -> {
                VoidRender.chamferFill(ctx, x + 10, y + 2, w - 20, 16, 3, VoidRender.SURFACE);
                if (pr >= 0f) {
                    int sy = y + 2 + Math.round(16 * pr);
                    ctx.fill(x + 10, sy, x + w - 10, sy + 1,
                        VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * (1f - pr * 0.4f))));
                }
            }
            case "pv03" -> {
                float f = pr >= 0f ? pr : 0f;
                drawRing(ctx, x + w / 2, y + h / 2, f);
                ctx.drawCenteredTextWithShadow(tr, f >= 1f ? "CONFIRM" : "HOLD",
                    x + w / 2, y + h - 8, f >= 1f ? VoidRender.ACCENT : VoidRender.TEXT_3);
            }
            case "pv04" -> {
                int sx = 0;
                if (pr >= 0f) sx = ((now / 20L) % 2 == 0) ? 1 : -1;
                VoidRender.chamferFill(ctx, x + 14 + sx, y + 4, w - 28, 12, 3,
                    pr >= 0f ? VoidRender.ERROR : VoidRender.SURFACE_2);
                ctx.drawCenteredTextWithShadow(tr, "STOP", x + w / 2 + sx, y + 7,
                    pr >= 0f ? VoidRender.ERROR : VoidRender.TEXT_2);
            }
            case "x01" -> VoidRender.decodeText(ctx, tr, "fxg:" + id, "VOIDFALL",
                x + w / 2, y + 6, VoidRender.ACCENT, true, 500L);
            case "s08" -> {
                String v = "v4.0.0";
                int typed = pr >= 0f ? Math.min(v.length(), Math.round(pr * v.length() / 0.6f)) : v.length();
                boolean caret = pr >= 0f && pr > 0.6f && (now / 250L) % 2 == 0;
                ctx.drawCenteredTextWithShadow(tr, v.substring(0, Math.min(typed, v.length())) + (caret ? "_" : ""),
                    x + w / 2, y + 6, VoidRender.TEXT_2);
            }
            case "tv02" -> {
                int target = 512;
                int cur = odometers.merge(id, pr >= 0f ? 0 : target,
                    (oldV, newV) -> pr >= 0f ? (int) (oldV + Math.max(1, (target - oldV) * 0.18f)) : target);
                if (cur > target) cur = target;
                odometers.put(id, cur);
                ctx.drawCenteredTextWithShadow(tr, "\u00a7b\u25c6 " + cur, x + w / 2, y + 6, VoidRender.TEXT);
            }
            case "tv05" -> {
                int sx = pr >= 0f ? (((now / 30L) % 2 == 0) ? 1 : -1) : 0;
                ctx.drawCenteredTextWithShadow(tr, "INVALID INPUT", x + w / 2 + sx, y + 6,
                    pr >= 0f ? VoidRender.ERROR : VoidRender.TEXT_3);
            }
            case "s01" -> {
                for (int i = 0; i < 5; i++) {
                    long delay = VoidMotion.staggerDelay(i);
                    int dy = VoidMotion.fallOffsetY("fxg:" + id + i, delay, 200L, VoidMotion.FALL_DIST);
                    float lin = VoidMotion.progress("fxg:" + id + i, delay, 200L);
                    VoidRender.chamferFill(ctx, x + 6, y + 1 + i * 4 + dy, w - 12, 3, 1,
                        VoidRender.withAlpha(VoidRender.SURFACE_2, (int) (255 * Math.min(1f, lin))));
                }
            }
            case "m01" -> {
                float f = pr >= 0f ? 0f : 1f;
                int dy = VoidMotion.fallOffsetY("fxg:" + id, 0L, 200L, VoidMotion.ROW_FALL);
                float lin = VoidMotion.progress("fxg:" + id, 0L, 200L);
                VoidRender.chamferFill(ctx, x + 6, y + 4 + dy, w - 12, 12, 2,
                    VoidRender.withAlpha(VoidRender.SURFACE_2, (int) (255 * lin)));
                if (f < 1f) {
                    float wp = VoidMotion.progress("fxg:wipe", 0L, 150L);
                    if (wp > 0f && wp < 1f) ctx.fill(x + 6, y + 4, x + 8,
                        y + 4 + Math.round(12 * wp), VoidRender.withAlpha(VoidRender.ACCENT, 230));
                }
            }
            case "m02" -> {
                float sp = pr >= 0f ? VoidMotion.sinkOut("fxg:" + id, 200L) : 0f;
                VoidRender.chamferFill(ctx, x + 6, y + 4 + Math.round(VoidMotion.ROW_SINK * sp),
                    w - 12, 12, 2, VoidRender.withAlpha(VoidRender.SURFACE_2,
                    (int) (255 * VoidMotion.sinkFade("fxg:" + id, 200L))));
            }
            case "m06" -> {
                float f = pr >= 0f ? 1f - pr : 0f;
                int hh = Math.round(16 * f);
                if (hh > 0) VoidRender.chamferFill(ctx, x + 6, y + 2, w - 12, hh, 2,
                    VoidRender.withAlpha(VoidRender.SURFACE_2, (int) (255 * f)));
                ctx.drawCenteredTextWithShadow(tr, f <= 0f ? "GONE" : "FILTER",
                    x + w / 2, y + h - 6, VoidRender.TEXT_3);
            }
            case "wv01" -> {
                if (pr >= 0f) ctx.fill(x, y, x + w, y + h, VoidRender.withAlpha(0x000000, (int) (120 * (1f - pr))));
                int dy = VoidMotion.fallOffsetY("fxg:" + id, 0L, 350L, 20f);
                VoidRender.chamferPanel(ctx, x + 8, y + 2 + dy, w - 16, 16, 3,
                    VoidRender.SURFACE, VoidRender.ACCENT_DIM);
                ctx.drawCenteredTextWithShadow(tr, "CONFIRM?", x + w / 2, y + 7 + dy, VoidRender.TEXT);
            }
            case "s06" -> {
                float sp = pr >= 0f ? VoidMotion.sinkOut("fxg:" + id, 180L) : 0f;
                VoidRender.chamferPanel(ctx, x + 8, y + 2 + Math.round(VoidMotion.FALL_DIST * sp),
                    w - 16, 16, 3, VoidRender.withAlpha(VoidRender.SURFACE,
                    (int) (255 * VoidMotion.sinkFade("fxg:" + id, 180L))),
                    VoidRender.withAlpha(VoidRender.LINE, (int) (255 * VoidMotion.sinkFade("fxg:" + id, 180L))));
            }
            case "u01" -> {
                int dy = VoidMotion.fallOffsetY("fxg:" + id, 0L, 250L, 20f);
                float lin = VoidMotion.progress("fxg:" + id, 0L, 250L);
                VoidGlyphs.draw(ctx, G.PLAY, x + 4, y + 6 + dy, 1,
                    VoidRender.withAlpha(VoidRender.OK, (int) (255 * lin)));
                ctx.drawTextWithShadow(tr, "KillAura", x + 14, y + 6 + dy,
                    VoidRender.withAlpha(VoidRender.TEXT, (int) (255 * lin)));
            }
            case "d02" -> {
                VoidRender.statBar(ctx, x + 4, y + 8, w - 8, 4, 0.72f, VoidRender.ACCENT);
                VoidRender.drip(ctx, "fxg:" + id, x + 4 + Math.round((w - 8) * 0.72f) - 1,
                    y + 13, 4, 220L, VoidRender.ACCENT);
            }
            case "d04" -> {
                if (pr >= 0f) {
                    ctx.fill(x, y + Math.round(4 * pr), x + w, y + h,
                        VoidRender.withAlpha(VoidRender.ERROR, (int) (26 * (1f - pr))));
                    VoidRender.brackets(ctx, x + 2, y + 2, w - 4, h - 4, 5, VoidRender.ERROR,
                        VoidRender.pulse(6f));
                } else {
                    VoidRender.chamferFill(ctx, x + 4, y + 4, w - 8, 12, 2, VoidRender.SURFACE_2);
                }
            }
            case "d05" -> {
                double ph = (now % 1200L) / 1000.0;
                boolean thump = ph < 0.10 || (ph >= 0.20 && ph < 0.28);
                VoidGlyphs.draw(ctx, G.HEART, x + w / 2 - 4, y + 5 + (thump ? -2 : 0), 1,
                    thump ? VoidRender.mix(VoidRender.ERROR, VoidRender.TEXT, 0.55f) : VoidRender.ERROR);
                ctx.drawCenteredTextWithShadow(tr, "27%", x + w / 2, y + 14, VoidRender.TEXT_2);
            }
            case "a02" -> {
                if (pr >= 0f) {
                    float fx = x + 4 + (w - 8) * pr * 0.5f;
                    float fy = y + 2 + (h - 4) * pr;
                    int env = (int) (235 * (pr < 0.15f ? pr / 0.15f : pr > 0.7f ? (1f - pr) / 0.3f : 1f));
                    for (int i = 0; i < 6; i++) {
                        int ta = (int) (env * (1f - i / 6f));
                        ctx.fill(Math.round(fx - i * 1.5f), Math.round(fy - i * 2.5f),
                            Math.round(fx - i * 1.5f) + 1, Math.round(fy - i * 2.5f) + 1,
                            VoidRender.withAlpha(VoidRender.TEXT, ta));
                    }
                } else {
                    ctx.drawCenteredTextWithShadow(tr, "SKY", x + w / 2, y + 6, VoidRender.TEXT_3);
                }
            }
            case "av02" -> {
                VoidRender.hairlineH(ctx, x + 10, y + 6, w - 20, VoidRender.withAlpha(VoidRender.ACCENT_DIM, 150));
                VoidRender.drip(ctx, "fxg:" + id, x + w / 2, y + 7, 6, 220L, VoidRender.ACCENT);
            }
            case "nv03" -> {
                float f = pr >= 0f ? pr : 1f;
                int pts = 12;
                int lastX = x + 4, lastY = y + 12;
                for (int i = 0; i < pts; i++) {
                    float t = i / (float) (pts - 1);
                    if (t > f) break;
                    int px = x + 4 + Math.round((w - 8) * t);
                    int py = y + 12 - Math.round(7 * (float) Math.sin(t * 6.0) * (0.5f + t * 0.5f));
                    if (i > 0) {
                        ctx.fill(Math.min(lastX, px), Math.min(lastY, py),
                            Math.max(lastX, px) + 1, Math.max(lastY, py) + 1,
                            VoidRender.withAlpha(VoidRender.ACCENT, 200));
                    }
                    lastX = px; lastY = py;
                    if (t == f) ctx.fill(px - 1, py - 1, px + 1, py + 1, VoidRender.ACCENT_HI);
                }
            }
            case "nv04" -> {
                ctx.drawCenteredTextWithShadow(tr, "\u00a7b1000", x + w / 2, y + 6, VoidRender.TEXT);
                if (pr >= 0f) {
                    for (int i = 0; i < 6; i++) {
                        float dir = (i - 2.5f) / 2.5f;
                        int mx2 = x + w / 2 + Math.round(dir * 10 * pr);
                        int my2 = y + 8 + Math.round(10 * pr * pr) - Math.round(6 * pr);
                        ctx.fill(mx2, my2, mx2 + 1, my2 + 1,
                            VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * (1f - pr))));
                    }
                }
            }
            default -> ctx.drawCenteredTextWithShadow(tr, s.name, x + w / 2, y + 6, VoidRender.TEXT_3);
        }
    }

    /** live cursor x for the parallax demo. */
    private int mouseXFlag(int x, int w) {
        return mouseXCached;
    }
}
