package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.ModuleManager;
import com.voidclient.notification.NotificationManager;
import com.voidclient.safety.SafetySystem;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidBackdrop;
import com.voidclient.ui.render.VoidGlyphs;
import com.voidclient.ui.render.VoidGlyphs.G;
import com.voidclient.ui.sound.SoundManager;
import com.voidclient.ui.application.ModuleCatalog;
import com.voidclient.ui.application.ModuleFacade;
import com.voidclient.ui.application.UiIntent;
import com.voidclient.ui.application.UiStateStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * VoidUI v3 — THE FALL (VISUAL_OVERHAUL §3.4/§3.5/§3.9).
 * S01 cascade fall-in · S02 title bracket draw · S03 letter cascade ·
 * S04 accent-line drip · S05 starfield fade · S06 close = sink ·
 * S07 nav fall-through · S08 version typewriter · X01 decode · A02 falling star.
 * Hitboxes are ALWAYS at final coordinates — entrance is render-offset only.
 * Ambient budget: grid descent + falling star. Nothing else.
 */
public class VoidUI extends VoidScreen {

    private ModuleFacade moduleCatalog;

    // tile geometry
    private int tw = 150, th = 56, gapX = 18, gapY = 16;
    private int startX, startY = 152;
    private int pw = 104, ph = 34, pgap = 14;
    private static final int PRIMARY_W = 224;
    private static final int PRIMARY_H = 28;

    // S06 close = sink
    private boolean closing;
    private Runnable pendingNav;

    // H11 hover tick rate-limiting
    private final Set<String> hoveredKeys = new HashSet<>();
    private long lastHoverSnd;

    // P5: CV02 cursor motes (pooled, budget 6)
    private final float[] moteX = new float[6], moteY = new float[6];
    private final long[] moteAt = new long[6];
    private int moteIdx = 0;
    private int lastMx = -1, lastMy = -1;

    // P3.5/KV: keyboard focus model (Tab / arrows / Enter), owned by a pure reducer
    private final UiStateStore uiState = new UiStateStore();
    // KV04-lite: hold SHIFT for the shortcut registry
    private boolean showCheats;

    // P01-P04 press-state family + P06/P07 destructive arm
    private int pressedTile = -1;
    private int pressedPreset = -1;
    private long pressedAt = 0L;
    private long stopArmAt = -1L;

    // Phase 0.3 — per-tick caches (no streams/concat in render)
    private int cachedActive = -1;
    private String statusLine = "";
    private int statusColor = VoidRender.OK;

    public VoidUI() {
        this(new ModuleCatalog(ModuleManager.getInstance()));
    }

    VoidUI(ModuleFacade moduleCatalog) {
        super(Text.of("Voidfall"));
        this.moduleCatalog = Objects.requireNonNull(moduleCatalog, "moduleCatalog");
    }

    @Override
    protected void init() {
        super.init();
        startX = this.width / 2 - (tw * 3 + gapX * 2) / 2;
        startY = Math.max(120, Math.min(152, this.height / 3));
        VoidMotion.reset("menu:");          // replay the fall on every open
        VoidMotion.reset("ui:sink");
        closing = false;
        pendingNav = null;
        rebuildStatusLine();
        SoundManager.getInstance().playOpen();
    }

    /** S06/S07 — every exit sinks into the black first; navigation never crossfades. */
    @Override
    public void close() { beginClose(null); }

    private void beginClose(Runnable next) {
        if (closing) return;
        closing = true;
        pendingNav = next;
        VoidMotion.restart("ui:sink");
        SoundManager.getInstance().playClose();
    }

    private void finishClose() {
        Runnable r = pendingNav;
        pendingNav = null;
        closing = false;
        if (r != null) r.run();
        else super.close();
    }

        protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        VoidRender.updateAnimTime(delta * 0.05f);
        TextRenderer tr = VoidRender.font();
        TextRenderer disp = VoidRender.fontDisplay();

        float sink = closing ? VoidMotion.sinkOut("ui:sink") : 0f;

        ctx.getMatrices().push();
        ctx.getMatrices().translate(0f, sink * VoidMotion.FALL_DIST, 0f);

        int cx = this.width / 2;
        int ty = 40;

        // ===== BACKDROP ===== S05 starfield fades from black over 400ms
        ctx.fill(0, -16, this.width, this.height + 16, VoidRender.VOID);
        float sfade = VoidMotion.progress("menu:stars", 0L, 400L);
        VoidBackdrop.render(ctx, this.width, this.height, mouseX, mouseY, sfade * 0.9f);   // P2: the living void
        float gridAlpha = VoidRender.ease("menu:grid", 1f, 0.04f);
        VoidRender.gridPerspective(ctx, this.width, this.height, 0.028f * gridAlpha * sfade);
        VoidRender.fallingStar(ctx, this.width, this.height);   // A02

        // ===== TITLE — S03 letter cascade (V·O·I·D·F·A·L·L land one-by-one) =====
        String word = "VOIDFALL";
        int wordW = disp.getWidth(word);
        int lx = cx - wordW / 2;
        for (int i = 0; i < word.length(); i++) {
            String ch = String.valueOf(word.charAt(i));
            long delay = 80L + i * VoidMotion.STAGGER_MS;
            int ly = ty + VoidMotion.fallOffsetY("menu:lt" + i, delay, 350L, VoidMotion.FALL_DIST); // ~2px overshoot (recal)
            float lp = Math.min(1f, VoidMotion.fallIn("menu:lt" + i, delay, 350L));
            ctx.drawTextWithShadow(disp, VoidRender.displayText(ch), lx, ly,
                VoidRender.withAlpha(VoidRender.ACCENT_HI, (int) (255 * lp)));
            lx += disp.getWidth(ch);
        }

        String sub = "C L I E N T";
        float subP = VoidMotion.progress("menu:sub", 420L, 250L);
        ctx.drawCenteredTextWithShadow(tr, sub, cx, ty + 22,
            VoidRender.withAlpha(VoidRender.TEXT_2, (int) (200 * subP)));

        // ===== S08 version typewriter: types left→right, cursor blinks ×3, stops =====
        String ver = "v" + VoidClientMod.VERSION;
        int vc = ver.length();
        float vp = VoidMotion.progress("menu:ver", 700L, vc * 20L + 1500L);
        if (vp > 0f) {
            int msIn = (int) (vp * (vc * 20L + 1500L));
            int typed = Math.min(vc, msIn / 20);
            boolean cursorOn = msIn > vc * 20L && msIn < vc * 20L + 1500L
                && ((msIn - vc * 20L) / 250L) % 2 == 0;
            String shown = ver.substring(0, typed) + (cursorOn ? "_" : "");
            ctx.drawCenteredTextWithShadow(tr, shown, cx, ty + 38,
                VoidRender.withAlpha(VoidRender.TEXT_3, 190));
        }

        // ===== S02 title bracket draw — starts at 150ms, 350ms draw =====
        float bp = VoidMotion.progress("menu:tbr", 150L, 350L);
        if (bp > 0f) {
            VoidRender.softFocusRing(ctx, cx - wordW / 2 - 14, ty - 8, wordW + 28, 52, 14,
                VoidRender.ACCENT, bp);
        }

        // ===== S04 accent line drip: extends left→right, then one droplet falls =====
        float lineP = VoidMotion.progress("menu:line", 480L, 260L);
        if (lineP > 0f) {
            VoidRender.hairlineH(ctx, cx - 130, ty + 54, (int) (260 * lineP),
                VoidRender.withAlpha(VoidRender.ACCENT_DIM, 150));
        }
        VoidRender.drip(ctx, "logo", cx - 1, ty + 55, 6, 220L, VoidRender.ACCENT);

        // ===== STATUS LINE ===== X01 decode effect, once per open
        float stP = VoidMotion.progress("menu:status", 950L, 300L);
        if (stP > 0f) {
            renderStatusLine(ctx, tr, cx, ty + 64, stP);
        }

        long now = System.currentTimeMillis();

        // ===== PRIMARY ACTION ===== the console entry point belongs in the middle column
        int primaryY = Math.max(108, startY - 38);
        drawPrimaryAction(ctx, tr, now, cx - PRIMARY_W / 2, primaryY, mouseX, mouseY);

        // ===== MENU TILES ===== S01 cascade fall-in, staggered, overshoot settle
        // 4 tiles: modules(1), status(2), settings(3). Index 0 is the primary action above.
        int y1 = startY;
        drawTile(ctx, tr, now, "modules",  startX,                 y1, G.MODULES,  "MODULES",  activeCount() + " active", mouseX, mouseY, 1);
        drawTile(ctx, tr, now, "status",   startX + tw + gapX,     y1, G.STATUS,   "STATUS",   safetyShort(),             mouseX, mouseY, 2);
        drawTile(ctx, tr, now, "settings", startX + (tw+gapX)*2,   y1, G.SETTINGS, "SETTINGS", "configure",               mouseX, mouseY, 3);

        // ===== PRESET ROW ===== continues the same cascade
        int py = y1 + th + gapY + 20;
        if (VoidMotion.progress("menu:pre", 110L + VoidMotion.staggerDelay(6), 200L) > 0f) {
            VoidRender.sectionHeader(ctx, tr, cx, py - 16, "QUICK");
        }
        // 7.0.0 U1 FIX: ONE geometry source shared by render + hit-test
        // (the old click handler computed a DIFFERENT py and px0 — every
        // preset button's hitbox sat 72px lower and 59px narrower than
        // the drawn button, and APEX had no click handler at all).
        int totalW = presetRowWidth();
        int px0 = presetRowX(cx);
        presetBtn(ctx, tr, now, "pvp",   px0,                 py, G.CROSSHAIR, "PVP",       mouseX, mouseY, 1);
        presetBtn(ctx, tr, now, "mine",  px0 + (pw+pgap),     py, G.MINE,      "MINING",    mouseX, mouseY, 2);
        presetBtn(ctx, tr, now, "farm",  px0 + (pw+pgap)*2,   py, G.FARM,      "FARM AFK",  mouseX, mouseY, 3);
        // 6.0.0 SUPERNOVA: the APEX quick button — everything on, power 5.
        presetBtn(ctx, tr, now, "apex",  px0 + (pw+pgap)*3,   py, G.SETTINGS,  "APEX",      mouseX, mouseY, 4);
        presetBtn(ctx, tr, now, "stop",  px0 + (pw+pgap)*4,   py, G.STOP,      "STOP ALL",  mouseX, mouseY, 5);

        // footer hint
        float hintA = 0.55f + 0.25f * VoidRender.pulse(0.7f);
        ctx.drawCenteredTextWithShadow(tr, "\u00a77ESC menu \u00b7 Ctrl+K palette \u00b7 K panic \u00b7 SHIFT shortcuts \u00b7 /voidfall",
            cx, this.height - 16, VoidRender.withAlpha(VoidRender.TEXT_3, (int) (255 * hintA)));

        // CV02 cursor motes — only while moving fast, pooled 6, fade 400ms
        if (!closing && (Math.abs(mouseX - lastMx) > 8 || Math.abs(mouseY - lastMy) > 8)) {
            moteX[moteIdx] = mouseX;
            moteY[moteIdx] = mouseY;
            moteAt[moteIdx] = now;
            moteIdx = (moteIdx + 1) % 6;
            lastMx = mouseX;
            lastMy = mouseY;
        }
        for (int i = 0; i < 6; i++) {
            long age = now - moteAt[i];
            if (age < 0 || age > 400L) continue;
            float f = 1f - age / 400f;
            ctx.fill((int) moteX[i], (int) moteY[i] + 2, (int) moteX[i] + 1, (int) moteY[i] + 3,
                VoidRender.withAlpha(VoidRender.ACCENT, (int) (120 * f)));
        }

        // KV04-lite: hold SHIFT — shortcut registry overlay
        if (showCheats) {
            ctx.fill(0, 0, this.width, this.height, VoidRender.withAlpha(0x000000, 170));
            String[] lines = {
                "\u00a7bESC\u00a77 menu button   \u00a7bK\u00a77 panic stop   \u00a7bH\u00a77 toggle HUD   \u00a7bP\u00a77 pause all",
                "\u00a7bCtrl+K\u00a77 command palette   \u00a7bO\u00a77 palette (world)   \u00a7bTAB\u00a77 focus tiles   \u00a7bENTER\u00a77 activate",
                "\u00a7b/voidfall fx\u00a77 specimen gallery   \u00a7b/voidfall quality\u00a77 quality gates"
            };
            int oy = this.height / 2 - 30;
            VoidRender.softPanel(ctx, cx - 240, oy - 14, 480, 76, 10,
                VoidRender.withAlpha(VoidRender.BG, 245), VoidRender.ACCENT_DIM);
            for (String l : lines) {
                ctx.drawCenteredTextWithShadow(tr, l, cx, oy, VoidRender.TEXT_2);
                oy += 18;
            }
        }

        ctx.getMatrices().pop();

        // ===== S06 sink into the void =====
        if (sink > 0f) {
            ctx.fill(0, 0, this.width, this.height,
                VoidRender.withAlpha(VoidRender.VOID, (int) (245 * sink)));
        }
        if (closing && sink >= 1f) finishClose();
    }

    // ==================== pieces ====================

    @Override
    public void tick() {
        super.tick();
        cachedActive = -1;
        rebuildStatusLine();
    }

    private void rebuildStatusLine() {
        SafetySystem.HazardLevel hz = VoidClientMod.getInstance().getSafetySystem().getCurrentHazardLevel();
        statusColor = switch (hz) {
            case CRITICAL -> VoidRender.ERROR;
            case HIGH     -> VoidRender.WARN;
            case MEDIUM   -> 0xFFAA00;
            default       -> VoidRender.OK;
        };
        boolean threat = hz != SafetySystem.HazardLevel.SAFE;
        String s = (threat ? "\u25c6 " + hz.name() : "\u25c6 SECURE")
            + "   \u00b7   " + activeCount() + "/" + moduleCatalog.totalCount()
            + "   \u00b7   TPS " + String.format("%.1f",
                com.voidclient.ai.PatternLearner.getInstance().getPredictedTPS());
        statusLine = s;
    }

    private void renderStatusLine(DrawContext ctx, TextRenderer tr, int cx, int y, float openP) {
        int sc = statusColor;
        SafetySystem.HazardLevel hz = VoidClientMod.getInstance().getSafetySystem().getCurrentHazardLevel();
        boolean threat = hz != SafetySystem.HazardLevel.SAFE;
        float a = threat ? 0.6f + 0.4f * VoidRender.pulse(3f) : 0.85f;
        ctx.drawCenteredTextWithShadow(tr, statusLine, cx, y,
            VoidRender.withAlpha(sc, (int) (255 * a * openP)));
    }

    /** Central command-deck entry point. The pause-menu entry mirrors this action. */
    private void drawPrimaryAction(DrawContext ctx, TextRenderer tr, long now, int x, int y,
                                   int mx, int my) {
        boolean hovered = over(mx, my, x, y, PRIMARY_W, PRIMARY_H);
        float hv = VoidMotion.spring("primary:open", hovered ? 1f : 0f);
        boolean focused = uiState.state().focusIndex() == 0;
        int lift = Math.round(hv * 2f);
        int fill = VoidRender.mix(VoidRender.SURFACE, VoidRender.SURFACE_2, hv);
        int line = VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT_DIM, hv);
        VoidRender.softPanel(ctx, x, y - lift, PRIMARY_W, PRIMARY_H, 10,
            VoidRender.withAlpha(fill, 240), VoidRender.withAlpha(line, 245));
        if (focused || hovered) {
            VoidRender.softFocusRing(ctx, x - 2, y - lift - 2, PRIMARY_W + 4, PRIMARY_H + 4, 12,
                focused ? VoidRender.ACCENT_HI : VoidRender.ACCENT, focused ? 1f : hv);
        }
        if (hovered) {
            ctx.fill(x + 12, y - lift + PRIMARY_H - 3, x + PRIMARY_W - 12,
                y - lift + PRIMARY_H - 2, VoidRender.withAlpha(VoidRender.ACCENT_HI, 120));
        }
        ctx.drawCenteredTextWithShadow(tr, "ENTER THE VOID", x + PRIMARY_W / 2, y - lift + 6,
            VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv));
        ctx.drawCenteredTextWithShadow(tr, "OPEN CONSOLE  //  ENTER", x + PRIMARY_W / 2, y - lift + 16,
            VoidRender.withAlpha(VoidRender.ACCENT_HI, (int) (150 + hv * 90)));
    }

    /**
     * Menu tile — S01 fall-in + hover lift/brighten/brackets + H11 hover tick.
     * Hitbox ALWAYS final coords.
     */
    private void drawTile(DrawContext ctx, TextRenderer tr, long now, String id, int x, int y,
                          G glyph, String label, String sub, int mx, int my, int index) {
        boolean hovered = mx >= x && mx <= x + tw && my >= y && my <= y + th;
        float hv = VoidMotion.spring("tile:" + id, hovered ? 1f : 0f);

        long delay = 110L + VoidMotion.staggerDelay(index);
        String fk = "menu:tile:" + id;
        int eyOff = VoidMotion.fallOffsetY(fk, delay, VoidMotion.DUR_STANDARD, VoidMotion.FALL_DIST);
        float lin = VoidMotion.progress(fk, delay, VoidMotion.DUR_STANDARD);
        int a = (int) (255 * lin);

        // H09 cursor parallax — panel leans 1px toward the cursor
        float par = VoidRender.ease("par:" + id,
            Math.max(-1f, Math.min(1f, (mx - (x + tw / 2f)) / 40f)), 0.12f);

        int fill = VoidRender.mix(VoidRender.SURFACE, VoidRender.SURFACE_2, hv);
        int line = VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT_DIM, hv);
        int ry = y + eyOff + Math.round(par * 2f) - (int) (hv * 3);   // H01 lift (recal) + H09 parallax 2px

        // HV04 depth shadow — the lift is only real if something darkens beneath
        if (hv > 0.05f) {
            ctx.fill(x + 2, ry + th, x + tw - 2, ry + th + 2,
                VoidRender.withAlpha(0x000000, (int) (110 * hv)));
        }

        // P01/P02 — press sink + darken (mouse-down state)
        boolean pressed = pressedTile == index;
        if (pressed) {
            ry += 1;
            fill = VoidRender.mix(fill, VoidRender.SURFACE_3, 0.6f);
            hv = 0f;
        }

        VoidRender.softPanel(ctx, x, ry, tw, th, 8,
            VoidRender.withAlpha(fill, a), VoidRender.withAlpha(line, a));

        // P03/P04 — scanline sweep + soft ring flash for 90ms under the press
        if (pressed) {
            long age = now - pressedAt;
            float sp2 = Math.min(1f, age / 90f);
            int sy2 = ry + Math.round(th * sp2);
            ctx.fill(x + 1, sy2, x + tw - 1, sy2 + 1,
                VoidRender.withAlpha(VoidRender.ACCENT, (int) (230 * (1f - sp2 * 0.5f))));
            if (age < 60) {
                VoidRender.softFocusRing(ctx, x - 1, ry - 1, tw + 2, th + 2, 10, VoidRender.ACCENT_HI, 1f);
            }
        }
        if (hv > 0.02f && lin > 0.5f) {
            VoidRender.softFocusRing(ctx, x - 1, ry - 1, tw + 2, th + 2, 10,
                VoidRender.ACCENT, hv);
        }
        // KV01 — persistent keyboard-focus soft ring, 3px offset, always visible
        if (index == uiState.state().focusIndex()) {
            VoidRender.softFocusRing(ctx, x - 3, ry - 3, tw + 6, th + 6, 12, VoidRender.ACCENT_HI, 1f);
        }
        // H08 glow halo — soft 2px outer accent ring fades in on hover
        if (hv > 0.05f) {
            int ha = (int) (31 * hv);
            ctx.fill(x - 2, ry - 2, x + tw + 2, ry - 1, VoidRender.withAlpha(VoidRender.ACCENT, ha));
            ctx.fill(x - 2, ry + th + 1, x + tw + 2, ry + th + 2, VoidRender.withAlpha(VoidRender.ACCENT, ha));
            ctx.fill(x - 2, ry, x - 1, ry + th, VoidRender.withAlpha(VoidRender.ACCENT, ha));
            ctx.fill(x + tw + 1, ry, x + tw + 2, ry + th, VoidRender.withAlpha(VoidRender.ACCENT, ha));
        }

        // H06 glyph micro-bounce — 1px hop at hover-start
        int hop = (hv > 0.02f && hv < 0.85f) ? -2 : 0;   // H06 recal: 2px or invisible
        VoidGlyphs.draw(ctx, glyph, x + 10, ry + th / 2 - 4 + hop, 1,
            VoidRender.withAlpha(hovered ? VoidRender.ACCENT : VoidRender.TEXT_2, a));
        ctx.drawTextWithShadow(tr, "\u00a7l" + label, x + 30, ry + 13,
            VoidRender.withAlpha(VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv), a));
        // H07 underline sweep — 1px accent line sweeps left→right under the label
        if (hv > 0.03f) {
            int lw = tr.getWidth(label);
            ctx.fill(x + 30, ry + 24, x + 30 + Math.round(lw * hv), ry + 26,
                VoidRender.withAlpha(VoidRender.ACCENT, (int) (200 * hv)));
        }
        ctx.drawTextWithShadow(tr, sub, x + 30, ry + 29,
            VoidRender.withAlpha(VoidRender.TEXT_3, a));

        hoverTick(id, hovered, now);
    }

    private static final int[] TAB_ORDER = {0, 1, 2, 3, 4};   // preset slot -> pressed id (5 slots now)

    // 7.0.0 U1: THE shared preset-row geometry. Render and hit-test both
    // derive from these — drift is now structurally impossible.
    private int presetRowWidth() { return pw * 5 + pgap * 4; }
    private int presetRowX(int centerX) { return centerX - presetRowWidth() / 2; }
    /** The preset row's Y — same expression the render uses. */
    private int presetRowY() { return startY + th + gapY + 20; }
    /** The X of preset slot i (0-4). */
    private int presetSlotX(int centerX, int i) { return presetRowX(centerX) + (pw + pgap) * i; }

    private void presetBtn(DrawContext ctx, TextRenderer tr, long now, String id, int x, int y,
                           G glyph, String label, int mx, int my, int index) {
        boolean hovered = mx >= x && mx <= x + pw && my >= y && my <= y + ph;
        float hv = VoidMotion.spring("pre:" + id, hovered ? 1f : 0f);

        long delay = 110L + VoidMotion.staggerDelay(index);
        String fk = "menu:pre:" + id;
        int eyOff = VoidMotion.fallOffsetY(fk, delay, VoidMotion.DUR_STANDARD, VoidMotion.FALL_DIST);
        float lin = VoidMotion.progress(fk, delay, VoidMotion.DUR_STANDARD);
        int a = (int) (255 * lin);
        int ry = y + eyOff;

        int fill = VoidRender.mix(VoidRender.BG, VoidRender.SURFACE_2, hv);
        int line = VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, hv);
        VoidRender.softPanel(ctx, x, ry, pw, ph, 7,
            VoidRender.withAlpha(fill, a), VoidRender.withAlpha(line, a));
        if (hv > 0.02f) VoidRender.softFocusRing(ctx, x - 1, ry - 1, pw + 2, ph + 2, 9, VoidRender.ACCENT, hv);

        // P01/P02 press state for presets
        boolean pressed = pressedPreset >= 0 && TAB_ORDER[index] == pressedPreset;
        if (pressed) {
            ry += 1;
            fill = VoidRender.mix(fill, VoidRender.SURFACE_3, 0.6f);
        }
        // P06/P07 — armed STOP ALL: shake + error flash until confirmed or 1s timeout
        boolean stop = id.equals("stop");
        boolean armed = stop && stopArmAt > 0 && now - stopArmAt < 1000L;
        if (armed) {
            ry += ((now / 30L) % 2 == 0) ? 1 : -1;
            line = VoidRender.ERROR;
        }

        VoidGlyphs.draw(ctx, glyph, x + 9, ry + ph / 2 - 4, 1,
            VoidRender.withAlpha(stop ? VoidRender.ERROR : (hovered ? VoidRender.ACCENT : VoidRender.TEXT_2), a));
        ctx.drawTextWithShadow(tr, armed ? "SURE?" : label, x + 24, ry + ph / 2 - 4,
            VoidRender.withAlpha(stop ? VoidRender.ERROR : VoidRender.TEXT, a));

        hoverTick(id, hovered, now);
    }

    /** H11 — hover tick sound, 1/300ms rate limit. */
    private void hoverTick(String id, boolean hovered, long now) {
        if (hovered && !hoveredKeys.add(id)) return;
        if (!hovered) { hoveredKeys.remove(id); return; }
        if (now - lastHoverSnd > 300L) {
            SoundManager.getInstance().playHover();
            lastHoverSnd = now;
        }
    }

    // ==================== input ====================

    private boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT
            || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) {
            showCheats = true;   // KV04-lite: shortcut registry while held
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_K
            && (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0 && !closing) {
            client.setScreen(new PaletteScreen());      // Ctrl+K — the palette (§6)
            return true;
        }
        // KV01/KV02: keyboard focus model — Tab cycles, arrows move, Enter activates
        if (!closing && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB
            || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT)) {
            uiState.dispatch(new UiIntent.FocusNext(7));
            return true;
        }
        if (!closing && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_UP || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT)) {
            uiState.dispatch(new UiIntent.FocusPrevious(7));
            return true;
        }
        if (!closing && keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER && uiState.state().focusIndex() >= 0) {
            SoundManager sm = SoundManager.getInstance();
            switch (uiState.state().focusIndex()) {
                case 0, 1 -> { sm.playClick(); return nav(new ModulesUI()); }
                case 2 -> { sm.playClick(); return nav(new StatusUI()); }
                case 3 -> { sm.playClick(); return nav(new SettingsUI()); }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT
            || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) {
            showCheats = false;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing) return true;                       // no input while sinking
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        SoundManager sm = SoundManager.getInstance();
        int mx = (int) mouseX, my = (int) mouseY;

        int y1 = startY, y2 = y1 + th + gapY;
        int primaryY = Math.max(108, startY - 38);

        if (over(mx, my, this.width / 2 - PRIMARY_W / 2, primaryY, PRIMARY_W, PRIMARY_H)) {
            sm.playClick();
            pressedTile = 0;
            pressedAt = System.currentTimeMillis();
            return true;
        }

        // P01-P04: mouse-down records the press; activation happens on release
        if (over(mx,my,startX,y1,tw,th))                { sm.playClick(); pressedTile = 1; pressedAt = System.currentTimeMillis(); return true; }
        if (over(mx,my,startX+tw+gapX,y1,tw,th))        { sm.playClick(); pressedTile = 2; pressedAt = System.currentTimeMillis(); return true; }
        if (over(mx,my,startX+(tw+gapX)*2,y1,tw,th))    { sm.playClick(); pressedTile = 3; pressedAt = System.currentTimeMillis(); return true; }
        if (over(mx,my,startX,y2,tw,th))                { sm.playClick(); pressedTile = 4; pressedAt = System.currentTimeMillis(); return true; }
        if (over(mx,my,startX+tw+gapX,y2,tw,th))        { sm.playClick(); pressedTile = 5; pressedAt = System.currentTimeMillis(); return true; }
        if (over(mx,my,startX+(tw+gapX)*2,y2,tw,th))    { sm.playClick(); pressedTile = 6; pressedAt = System.currentTimeMillis(); return true; }

        // 7.0.0 U1 FIX: the hit-test now uses THE SAME geometry the
        // render uses (shared presetRow* methods) — the old handler
        // computed its own drifted py/px0 and the drawn buttons were
        // unclickable. APEX gets its own handler + release path.
        int cxx = this.width / 2;
        int py = presetRowY();
        for (int i = 0; i < 5; i++) {
            int bxp = presetSlotX(cxx, i);
            if (over(mx, my, bxp, py, pw, ph)) {
                if (i == 4) {
                    // STOP ALL: arm-then-confirm (P06/P07) — unchanged behavior.
                    sm.playClick();
                    long now2 = System.currentTimeMillis();
                    if (stopArmAt < 0 || now2 - stopArmAt > 1000L) {
                        stopArmAt = now2;
                    } else {
                        stopArmAt = -1;
                        moduleCatalog.stopAll();
                        NotificationManager.getInstance().success("ALL MODULES STOPPED");
                    }
                    return true;
                }
                sm.playClick();
                pressedPreset = i;
                pressedAt = System.currentTimeMillis();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** P01: activation on release — a click is a press AND a clean let-go. */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && pressedTile >= 0 && !closing) {
            SoundManager sm = SoundManager.getInstance();
            switch (pressedTile) {
                case 0, 1 -> { sm.playClick(); pressedTile = -1; return nav(new ModulesUI()); }
                case 2 -> { sm.playClick(); pressedTile = -1; return nav(new StatusUI()); }
                case 3 -> { sm.playClick(); pressedTile = -1; return nav(new SettingsUI()); }
            }
        }
        if (button == 0 && pressedPreset >= 0) {
            int slot = pressedPreset;
            pressedPreset = -1;
            if (slot == 0) preset("pvp");
            else if (slot == 1) preset("mine");
            else if (slot == 2) preset("farm");
            // 7.0.0 U1: APEX finally has a release path (it had NO
            // click handler at all — the drawn button was dead).
            else if (slot == 3) preset("apex");
        }
        pressedTile = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** S07 nav fall-through: current content sinks out, next screen falls in. */
    private boolean nav(Screen s) { beginClose(() -> client.setScreen(s)); return true; }

    private int activeCount() {
        if (cachedActive < 0) {
            cachedActive = moduleCatalog.activeCount();
        }
        return cachedActive;
    }

    private String safetyShort() {
        var hz = VoidClientMod.getInstance().getSafetySystem().getCurrentHazardLevel();
        return switch (hz) {
            case CRITICAL -> "\u00a7cCRIT";
            case HIGH -> "\u00a7eHIGH";
            case MEDIUM -> "\u00a76MED";
            default -> "\u00a7aSECURE";
        };
    }

    private void preset(String p) {
        switch (p) {
            case "pvp" -> { moduleCatalog.enable("Auto Totem"); moduleCatalog.enable("Reach");
                moduleCatalog.enable("Critical Hits"); moduleCatalog.enable("No Knockback");
                moduleCatalog.enable("Velocity"); }
            case "mine" -> { moduleCatalog.enable("Auto Miner"); moduleCatalog.enable("Vein Miner");
                moduleCatalog.enable("Auto Tool"); }
            case "farm" -> { moduleCatalog.enable("Inventory Sort"); }
            // 6.0.0: the APEX quick button mirrors /voidfall apex — the
            // full combat stack at power 5 (command runs the authoritative
            // path; this is the UI shortcut).
            case "apex" -> {
                for (String name : new String[]{"Kill Aura", "Critical Hits", "Auto Totem",
                        "Auto Heal", "Auto Eat", "No Knockback", "Velocity", "Auto Block",
                        "Reach", "Auto Crystal", "No Fall"}) {
                    var m = com.voidclient.module.ModuleManager.getInstance().getModule(name);
                    if (m != null) {
                        m.setPowerLevel(5);
                        com.voidclient.config.VoidConfig.getInstance().setModulePowerLevel(name, 5);
                        if (!m.isEnabled()) m.enable();
                    }
                }
                var cfg = com.voidclient.config.VoidConfig.getInstance();
                if (cfg.combatGuard != null) { cfg.combatGuard.enabled = true; cfg.combatGuard.powerSurge = true; }
                var timer = com.voidclient.module.ModuleManager.getInstance().getModule("Timer");
                if (timer != null && !timer.isEnabled()) timer.enable();
                com.voidclient.notification.NotificationManager.getInstance().info(
                    "\u00a7fAPEX \u00a77engaged — full combat stack at power 5");
            }
        }
    }
}
