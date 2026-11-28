package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.ModuleManager;
import com.voidclient.safety.SafetySystem;
import com.voidclient.stats.Statistics;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.application.ModuleFacade;
import com.voidclient.ui.application.ModuleCatalog;
import com.voidclient.ui.domain.ModuleSnapshot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/**
 * Soft Void HUD v4 — minimal, soft, no chrome.
 *
 * Three panels:
 *   - modules (top-left): active module rows with soft ease-in
 *   - stats   (top-right): HP, hunger, XP, armor — nothing else
 *   - session (bottom-left): timer, diamonds, blocks
 *
 * Plus a low-HP gradient at the screen bottom and a soft hotbar ring on slot change.
 * Plus a soft stop button in the modules footer (click to stop all).
 *
 * No container preview, no kill-feed, no milestone confetti, no FPS/TPS/ping spam,
 * no panic radial, no animation tax. The void settles in place.
 */
public class HudOverlay {

    private static HudOverlay instance;

    private boolean enabled = true;
    private final long sessionStart = System.currentTimeMillis();

    public static class Bounds {
        public int x, y, width, height;
        public Bounds(int x, int y, int w, int h) { this.x=x; this.y=y; this.width=w; this.height=h; }
    }

    private final ModuleFacade moduleFacade;
    private int modulesX = 8, modulesY = 8;
    private int statsX = -1, statsY = 8;
    private int sessionX = 8, sessionY = -1;

    // Soft hotbar ring on slot change
    private int lastHotbarSlot = -1;

    // Damage-flash timestamp
    private long dmgAt = -1;

    // Cached strings (no per-frame concat)
    private String sessLine = "";
    private long sessKey = -1;
    private String hpLine = "";
    private int hpKey = -1;
    private String fdLine = "";
    private int fdKey = -1;
    private float lastHp = -1f;

    // Stop-button hover state
    private boolean stopHover = false;

    private HudOverlay() {
        moduleFacade = new ModuleCatalog(ModuleManager.getInstance());
    }

    public static HudOverlay getInstance() {
        if (instance == null) instance = new HudOverlay();
        return instance;
    }

    public void loadPositions() {
        var config = VoidClientMod.getInstance().getConfig();
        int[] pos = config.hudPanelPositions.get("modules");
        if (pos != null && pos.length >= 2) { modulesX = pos[0]; modulesY = pos[1]; }
        pos = config.hudPanelPositions.get("stats");
        if (pos != null && pos.length >= 2) { statsX = pos[0]; statsY = pos[1]; }
        pos = config.hudPanelPositions.get("session");
        if (pos != null && pos.length >= 2) { sessionX = pos[0]; sessionY = pos[1]; }
    }

    public void savePositions() {
        var config = VoidClientMod.getInstance().getConfig();
        config.hudPanelPositions.put("modules", new int[]{modulesX, modulesY});
        config.hudPanelPositions.put("stats",   new int[]{statsX, statsY});
        config.hudPanelPositions.put("session", new int[]{sessionX, sessionY});
    }

    public void setPanelPosition(String panelId, int x, int y, int screenWidth, int screenHeight) {
        x = Math.max(0, Math.min(x, screenWidth));
        y = Math.max(0, Math.min(y, screenHeight));
        switch (panelId) {
            case "modules" -> { modulesX = x; modulesY = y; }
            case "stats"   -> { statsX = x; statsY = y; }
            case "session" -> { sessionX = x; sessionY = y; }
        }
    }

    public Bounds getPanelBounds(String panelId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return null;
        int sw = mc.getWindow().getScaledWidth();
        return switch (panelId) {
            case "modules" -> {
                List<ModuleSnapshot> active = moduleFacade.activeSnapshot();
                int h = active.isEmpty() ? 20
                    : 22 + active.size() * 15 + 26 + 4;
                yield new Bounds(modulesX, modulesY, 168, h);
            }
            case "stats" -> new Bounds(
                statsX < 0 ? sw - 122 : statsX, statsY, 114, 80);
            case "session" -> {
                int w = estimateSessionWidth();
                yield new Bounds(sessionX, getSessionY(), w, 18);
            }
            default -> null;
        };
    }

    private int getSessionY() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return 0;
        int sh = mc.getWindow().getScaledHeight();
        return sessionY < 0 ? sh - 30 : sessionY;
    }

    private int estimateSessionWidth() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return 180;
        long ms = System.currentTimeMillis() - sessionStart;
        Statistics stats = Statistics.getInstance();
        String line = String.format("%02d:%02d", ms / 60000, (ms % 60000) / 1000)
            + "  \u00b7  \u25c6 " + stats.diamondsFound + "  \u00b7  [] " + stats.blocksMined;
        return mc.textRenderer.getWidth(line) + 18;
    }

    public void toggle() { enabled = !enabled; }
    public void setEnabled(boolean e) { enabled = e; }
    public boolean isEnabled() { return enabled; }

    /** Returns the clickable bounds of the stop button (or null if hidden). */
    public Bounds getStopButtonBounds() {
        if (!enabled) return null;
        Bounds mp = getPanelBounds("modules");
        if (mp == null) return null;
        int footerH = 26;
        return new Bounds(mp.x + mp.width - 70, mp.y + mp.height - footerH + 4, 60, 16);
    }

    /** Called from HudEditScreen on mouse click. Returns true if stop was triggered. */
    public boolean onClickStopButton(double mouseX, double mouseY) {
        Bounds b = getStopButtonBounds();
        if (b == null) return false;
        if (mouseX >= b.x && mouseX < b.x + b.width && mouseY >= b.y && mouseY < b.y + b.height) {
            moduleFacade.stopAll();
            com.voidclient.notification.NotificationManager.getInstance()
                .warning("All modules stopped");
            return true;
        }
        return false;
    }

    public void render(DrawContext ctx) {
        if (!enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        VoidRender.updateAnimTime(0.05f);
        TextRenderer tr = VoidRender.font();

        // SILK_LACQUER Wave 1 (WIRING): fontScale applies to the HUD panels
        // too — anchored about the top-center so the modules/stats/session
        // panels grow away from the corners symmetrically. Full-screen
        // effects (vignette, damage flash, AI badge positioning) stay at
        // 1.0 so they always cover the real screen.
        float scale = hudFontScale();
        boolean scaled = scale != 1.0f;
        int panelSw = sw, panelSh = sh;
        if (scaled) {
            var matrices = ctx.getMatrices();
            matrices.push();
            matrices.translate(sw / 2.0f, 0, 0);
            matrices.scale(scale, scale, 1.0f);
            matrices.translate(-sw / 2.0f, 0, 0);
            panelSw = Math.round(sw / scale);
            panelSh = Math.round(sh / scale);
        }
        try {
            renderPanels(ctx, tr, panelSw, panelSh, sw, sh, now, mc);
        } finally {
            if (scaled) ctx.getMatrices().pop();
        }

        // Full-screen effects at the true resolution (outside the scale).
        renderFullScreenEffects(ctx, mc, sw, sh, now);
    }

    /** The panel set (modules, stats, session, badges) — inside fontScale. */
    private void renderPanels(DrawContext ctx, TextRenderer tr, int sw, int sh,
                               int realSw, int realSh, long now, MinecraftClient mc) {
        // Soft panel materialization on world join
        VoidMotion.fallIn("hud:open", 0L, 220L);

        // Modules (top-left)
        renderModules(ctx, tr, modulesX, modulesY, now);

        // Stats (top-right)
        int sx = statsX < 0 ? sw - 122 : statsX;
        renderStats(ctx, tr, sx, statsY, now);

        // Session (bottom-left)
        int sy2 = sessionY < 0 ? sh - 30 : sessionY;
        renderSession(ctx, tr, sessionX, sy2, now, sw, sh);

        // Soft hotbar ring on slot change
        if (mc.player.getInventory() != null) {
            int slot = mc.player.getInventory().selectedSlot;
            if (slot != lastHotbarSlot) {
                lastHotbarSlot = slot;
                VoidMotion.restart("hud:hotsel");
            }
            float hp = VoidMotion.progress("hud:hotsel", 0L, 320L);
            if (hp > 0f && hp < 1f) {
                int sx2 = sw / 2 - 91 + slot * 20;
                int sy3 = sh - 22;
                // Soft rounded accent ring, fading
                int a = (int) (200 * (1f - hp));
                int col = VoidRender.withAlpha(VoidRender.ACCENT, a);
                VoidRender.softFill(ctx, sx2 - 1, sy3 - 1, 26, 26, 6, col);
            }
        }

        // GLASS_MARROW Vein 3 (HOLLOW): persistent broken-state warning.
        // If any module is dependency-blocked, a warning strip sits above
        // the hotbar until clicked (acknowledged). Re-appears on the next
        // blocked module.
        if (!brokenStateAcknowledged) {
            int broken = 0;
            for (var m : moduleFacade.snapshot()) {
                if (m.lifecycle() == com.voidclient.ui.domain.ModuleLifecycle.BLOCKED) broken++;
            }
            if (broken > 0) {
                String msg = "\u26a0 " + broken + " module(s) blocked by failed dependencies \u00b7 click to dismiss";
                int w = tr.getWidth(msg) + 16;
                int wx = (sw - w) / 2;
                int wy = sh - 42;
                float pulse = 0.6f + 0.4f * VoidRender.pulse(1.2f);
                VoidRender.softPanel(ctx, wx, wy, w, 16, 4,
                    VoidRender.withAlpha(VoidRender.SURFACE, 235),
                    VoidRender.withAlpha(VoidRender.WARN, (int) (200 * pulse)));
                ctx.drawTextWithShadow(tr, msg, wx + 8, wy + 4,
                    VoidRender.withAlpha(VoidRender.WARN, 255));
            }
        }

        // BLACK_MILK Feature 3 (COMPASS): the first-spawn goal marker.
        if (com.voidclient.feature.compass.Compass.isActive()) {
            com.voidclient.feature.compass.CompassHud.render(ctx, tr, sw, sh);
        }

        // BLACK_MILK Feature 5 (WAYFARER): the stamina-aware ETA card.
        if (com.voidclient.feature.wayfarer.WayfarerHud.isActive()) {
            com.voidclient.feature.wayfarer.WayfarerHud.render(ctx, tr, sw, sh);
        }

        // BLACK_MILK Feature 10 (HERMIT): the session chip — always-visible
        // while in the virtual instance so the player can't forget.
        if (com.voidclient.feature.hermit.HermitManager.isInSession()) {
            float pulse = 0.6f + 0.4f * VoidRender.pulse(1.6f);
            String tag = "\u25c7 HERMIT (virtual)";
            int tw = tr.getWidth(tag) + 16;
            int tx = sw - tw - 8;
            int ty = 82;
            VoidRender.softPanel(ctx, tx, ty, tw, 15, 5,
                VoidRender.withAlpha(VoidRender.SURFACE, 235),
                VoidRender.withAlpha(VoidRender.ACCENT, (int) (190 * pulse)));
            ctx.drawTextWithShadow(tr, tag, tx + 8, ty + 4,
                VoidRender.withAlpha(VoidRender.ACCENT, 255));
        }
    }

    /**
     * Full-screen effects at the TRUE resolution — outside the fontScale
     * matrix so vignettes always cover the real screen and the AI badge /
     * progress bar stay pinned to the top edge at any scale.
     */
    private void renderFullScreenEffects(DrawContext ctx, MinecraftClient mc, int sw, int sh, long now) {
        TextRenderer tr = VoidRender.font();

        // Low-HP void rises from the bottom edge
        float hpFrac = mc.player.getHealth() / Math.max(1f, mc.player.getMaxHealth());
        if (hpFrac < 0.55f) {
            int va = (int) (140 * (0.55f - hpFrac) / 0.55f);
            VoidRender.drawGradient(ctx, 0, sh - 60, sw, 60, 0x00000000, VoidRender.withAlpha(0x000000, va));
        }

        // Damage flash (4% red vignette, 160ms)
        if (dmgAt > 0) {
            long dt = now - dmgAt;
            if (dt < 160L) {
                float q = dt / 160f;
                ctx.fill(0, (int) (4 * q), sw, sh,
                    VoidRender.withAlpha(VoidRender.ERROR, (int) (18 * (1f - q))));
            } else {
                dmgAt = -1;
            }
        }

        // Batch 6: AI badge (top-center) — shows active model when AI is on
        var aiOrch = com.voidclient.ai.AiOrchestrator.getInstance();
        if (aiOrch.isEnabled()) {
            String aiBadge = "§bAI: §f" + aiOrch.getModel();
            int aiW = tr.getWidth(aiBadge) + 12;
            int aiX = sw / 2 - aiW / 2;
            int aiY = 6;
            float aiPulse = 0.6f + 0.4f * VoidRender.pulse(1.5f);
            // OBSIDIAN_HAND Wave 8 (EMBER): konami mode hue-shifts the badge accent
            int badgeAccent = VoidRender.rainbowShift(VoidRender.ACCENT);
            VoidRender.softPanel(ctx, aiX, aiY, aiW, 14, 6,
                VoidRender.withAlpha(VoidRender.SURFACE, (int) (180 * aiPulse)),
                VoidRender.withAlpha(badgeAccent, (int) (200 * aiPulse)));
            ctx.drawTextWithShadow(tr, aiBadge, aiX + 6, aiY + 3, VoidRender.TEXT);
        }

        // Batch 6: thin Blueprint placer progress bar (1px at top of screen)
        var bp = com.voidclient.ai.BlueprintPlacer.getInstance();
        if (bp.isRunning()) {
            float pct = bp.getProgress();
            int barW = Math.max(1, (int) (sw * pct));
            ctx.fill(0, 0, barW, 1, VoidRender.withAlpha(VoidRender.rainbowShift(VoidRender.ACCENT), 220));
        }
    }

    /**
     * SILK_LACQUER Wave 1 (WIRING): the HUD's share of fontScale — same
     * snapped steps as VoidScreen.fontScale (0.8/0.9/1.0/1.1/1.25/1.5),
     * 1.0 on any failure/headless path.
     */
    private static float hudFontScale() {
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

    /** GLASS_MARROW Vein 3 (HOLLOW): set when the broken-state strip is clicked. */
    private boolean brokenStateAcknowledged = false;

    /** HUD click routing: acknowledge the broken-state strip when hit. */
    public boolean handleClickAt(double mx, double my, int sw, int sh, TextRenderer tr) {
        if (brokenStateAcknowledged) return false;
        int broken = 0;
        for (var m : moduleFacade.snapshot()) {
            if (m.lifecycle() == com.voidclient.ui.domain.ModuleLifecycle.BLOCKED) broken++;
        }
        if (broken == 0) return false;
        String msg = "\u26a0 " + broken + " module(s) blocked by failed dependencies \u00b7 click to dismiss";
        int w = tr.getWidth(msg) + 16;
        int wx = (sw - w) / 2;
        int wy = sh - 42;
        if (mx >= wx && mx <= wx + w && my >= wy && my <= wy + 16) {
            brokenStateAcknowledged = true;
            return true;
        }
        return false;
    }

    // ==================== MODULES PANEL ====================

    private void renderModules(DrawContext ctx, TextRenderer tr, int x, int y, long now) {
        List<ModuleSnapshot> active = moduleFacade.activeSnapshot();

        if (active.isEmpty()) {
            int W = 158, H = 20;
            // Soft, very low-contrast idle bar — just a hint that the HUD is alive
            int a = (int) (140 * VoidMotion.fallIn("hud:open"));
            VoidRender.softFill(ctx, x, y, W, H, 10, VoidRender.withAlpha(VoidRender.SURFACE, a));
            ctx.drawTextWithShadow(tr, "VOIDFALL", x + 12, y + 6, VoidRender.withAlpha(VoidRender.TEXT_3, a));
            // GLASS_MARROW Vein 2 (MIRROR): the old hint said 'V · open' but
            // nothing is bound to V — the menu opens via /voidfall.
            ctx.drawTextWithShadow(tr, "\u2195 /voidfall", x + W - 62, y + 6, VoidRender.withAlpha(VoidRender.TEXT_3, a));
            return;
        }

        int W = 168, rowH = 15, headH = 22, footerH = 26;
        int H = headH + active.size() * rowH + footerH + 4;

        // Panel materializes softly
        float open = VoidMotion.fallIn("hud:open", 0L, 220L);
        int panelA = (int) (235 * open);
        VoidRender.softPanel(ctx, x, y, W, H, 8,
            VoidRender.withAlpha(VoidRender.SURFACE, panelA),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.30f));

        // Header
        int headerA = (int) (255 * open);
        // OBSIDIAN_HAND Wave 1 (PULSE): "M" keycap icon for the modules panel
        // (V toggles the HUD; this is just a visual mnemonic).
        VoidRender.softKeycap(ctx, tr, x + 6, y + 4, "M");
        ctx.drawTextWithShadow(tr, "\u00a7lVOIDFALL", x + 25, y + 6,
            VoidRender.withAlpha(VoidRender.TEXT, headerA));
        String cnt = active.size() + " ON";
        ctx.drawTextWithShadow(tr, cnt, x + W - tr.getWidth(cnt) - 7, y + 6,
            VoidRender.withAlpha(VoidRender.ACCENT, headerA));
        VoidRender.hairlineH(ctx, x + 6, y + headH - 3, W - 12, VoidRender.LINE);

        // Rows: each row eases in via VoidMotion.progress on first appearance
        int ry = y + headH;
        for (int i = 0; i < active.size(); i++) {
            ModuleSnapshot m = active.get(i);
            String n = m.name();
            long delay = Math.min(40L * i, 200L);
            float lin = VoidMotion.progress("hud:row:" + n, delay, 220L);
            int a = (int) (255 * Math.max(0.20f, lin));

            boolean paused = m.paused();
            int rowColor = paused ? VoidRender.WARN : VoidRender.OK;
            // small rounded status pip
            VoidRender.softFill(ctx, x + 7, ry + 4, 5, 5, 2, VoidRender.withAlpha(rowColor, a));
            ctx.drawTextWithShadow(tr, m.name(), x + 19, ry + 3,
                VoidRender.withAlpha(VoidRender.TEXT, a));

            // 7.0.0 (U3): the 5-pip POWER bar — the marquee mechanic,
            // finally visible during play. Filled pips to the effective
            // level; surging levels glow.
            int pips = m.effectivePower();
            int pipX = x + W - 7 - (5 * 3 + 4);
            for (int p = 0; p < 5; p++) {
                boolean filled = p < pips;
                boolean hot = filled && pips >= 4;
                ctx.fill(pipX + p * 3, ry + 5, pipX + p * 3 + 2, ry + 11,
                    filled
                        ? VoidRender.withAlpha(hot ? VoidRender.ACCENT_HI : VoidRender.ACCENT, a)
                        : VoidRender.withAlpha(VoidRender.SURFACE_3, a));
            }

            String st = m.status().toUpperCase();
            if (!st.equals("RUNNING") && !st.equals("DISABLED") && !st.equals("PAUSED")) {
                String tag = "[" + st.toLowerCase() + "]";
                int tagX = x + W - tr.getWidth(tag) - 7 - 22;
                if (tagX > x + 19) {
                    ctx.drawTextWithShadow(tr, tag, tagX, ry + 3,
                        VoidRender.withAlpha(VoidRender.TEXT_3, a));
                }
            }
            ry += rowH;
        }

        // Footer: hazard strip + soft stop button
        int fy = y + H - footerH;
        VoidRender.hairlineH(ctx, x + 6, fy, W - 12, VoidRender.LINE);

        // 7.0.0 (U3): the CombatGuard ENGAGED chip — pulsing beside the
        // hazard strip when a fight is live.
        boolean guardEngaged = com.voidclient.core.CombatGuard.getInstance().isInFight();

        SafetySystem.HazardLevel hz = VoidClientMod.getInstance().getSafetySystem().getCurrentHazardLevel();
        int sc = switch (hz) {
            case CRITICAL -> VoidRender.ERROR;
            case HIGH     -> VoidRender.WARN;
            case MEDIUM   -> 0xFFAA00;
            default       -> VoidRender.OK;
        };
        boolean threat = hz != SafetySystem.HazardLevel.SAFE;
        // Soft breathing for the hazard dot — smooth, no flicker
        float breathe = threat
            ? 0.55f + 0.45f * VoidRender.pulse(hz == SafetySystem.HazardLevel.CRITICAL ? 4f : 2f)
            : 1f;
        // rounded status pip
        VoidRender.softFill(ctx, x + 7, fy + 8, 6, 6, 3,
            VoidRender.withAlpha(sc, Math.min(255, (int) (210 * breathe))));
        String label = threat ? hz.name() : "SECURE";
        ctx.drawTextWithShadow(tr, label, x + 18, fy + 6,
            VoidRender.mix(sc, VoidRender.TEXT, 0.20f));

        // 7.0.0 (U3): the ENGAGED chip — right of the hazard label when
        // CombatGuard is in a fight (pulsing accent; the guard is the
        // thing keeping you alive right now, it deserves the state).
        if (guardEngaged) {
            float pulse = 0.6f + 0.4f * VoidRender.pulse(3f);
            int chipX = x + 18 + tr.getWidth(label) + 8;
            ctx.drawTextWithShadow(tr, "\u25c6 ENGAGED", chipX, fy + 6,
                VoidRender.withAlpha(VoidRender.ACCENT_HI, (int) (255 * pulse)));
        }

        // Soft stop button — right side of footer
        renderStopButton(ctx, tr, x + W - 70, fy + 4);
    }

    /** Soft, hover-soft, click-soft stop button. */
    private void renderStopButton(DrawContext ctx, TextRenderer tr, int x, int y) {
        int W = 60, H = 16;
        // Hover detection via GLFW (cursor position is window-level, not screen)
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            double[] mx = new double[1], my = new double[1];
            org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().getHandle(), mx, my);
            double sx = mx[0] * mc.getWindow().getScaledWidth()  / (double) Math.max(1, mc.getWindow().getWidth());
            double sy = my[0] * mc.getWindow().getScaledHeight() / (double) Math.max(1, mc.getWindow().getHeight());
            stopHover = sx >= x && sx < x + W && sy >= y && sy < y + H;
        } catch (Exception ignored) {}
        // Soft hover spring + press-shift
        float hv = VoidMotion.spring("hud:stop", stopHover ? 1f : 0f);
        int fillA = (int) (200 + 55 * hv);
        int borderC = VoidRender.mix(VoidRender.LINE, VoidRender.WARN, 0.45f + 0.45f * hv);
        VoidRender.softPanel(ctx, x, y, W, H, 8,
            VoidRender.withAlpha(VoidRender.SURFACE_2, fillA), borderC);
        int labelA = (int) (200 + 55 * hv);
        int lblW = tr.getWidth("STOP ALL");
        ctx.drawTextWithShadow(tr, "STOP ALL", x + (W - lblW) / 2, y + 4,
            VoidRender.withAlpha(VoidRender.WARN, labelA));
    }

    // ==================== STATS PANEL ====================

    private void renderStats(DrawContext ctx, TextRenderer tr, int x, int y, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int W = 114, H = 80; // 4 stat rows only — no FPS/TPS/ping/coords/biome wall
        int barW = W - 14;

        // GLASS_MARROW Vein 1 (WHISPER): hoist the player ref once per frame.
        // This method runs every render frame (60-240fps) and previously
        // dereferenced mc.player 6+ times (each a null-checked field lookup).
        var player = mc.player;
        if (player == null) return; // render() checks, but a world-unload race
                                    // between frames makes this cheap insurance.

        VoidRender.softPanel(ctx, x, y, W, H, 8,
            VoidRender.withAlpha(VoidRender.SURFACE, 235), VoidRender.LINE);

        // OBSIDIAN_HAND Wave 1 (PULSE): "S" keycap mnemonic for the stats panel.
        VoidRender.softKeycap(ctx, tr, x + 4, y + 3, "S");

        // HP
        float hp = player.getHealth(), maxHp = player.getMaxHealth();
        float hpR = VoidRender.ease("hud:hp", hp / maxHp, 0.14f);
        if (lastHp >= 0 && hp < lastHp - 2f) dmgAt = now;
        lastHp = hp;
        int hpBlock = (int) (4 * VoidMotion.fallIn("hud:s:hp", 0L, 160L));
        // GLASS_MARROW Vein 5 (PALM): route signal colors through the
        // accessibility palette (colorblind teal/magenta/orange or
        // high-contrast variants when enabled).
        int hColor = com.voidclient.ui.render.AccessibilityPalette.signal(
            hpR < 0.3f ? VoidRender.ERROR : hpR < 0.6f ? VoidRender.WARN : VoidRender.OK);
        int hpKey2 = (int) hp ^ ((int) maxHp << 16);
        if (hpKey2 != hpKey) {
            hpKey = hpKey2;
            // GLASS_MARROW Vein 7 (WELD): shared formatter.
            hpLine = com.voidclient.core.VoidFormat.hp(hp, maxHp);
        }
        ctx.drawTextWithShadow(tr, hpLine, x + 7, y + 4 + hpBlock, VoidRender.TEXT);
        VoidRender.softBar(ctx, x + 7, y + 14 + hpBlock, barW, 4, hpR, hColor);

        // Hunger
        int food = player.getHungerManager().getFoodLevel();
        float fdR = VoidRender.ease("hud:food", food / 20f, 0.14f);
        int fBlock = (int) (4 * VoidMotion.fallIn("hud:s:food", 70L, 160L));
        int fColor = fdR < 0.35f ? VoidRender.WARN : 0xFFC98A5B;
        if (food != fdKey) {
            fdKey = food;
            fdLine = food + "/20";
        }
        ctx.drawTextWithShadow(tr, fdLine, x + 7, y + 24 + fBlock, VoidRender.TEXT);
        VoidRender.softBar(ctx, x + 7, y + 34 + fBlock, barW, 4, fdR, fColor);

        // XP + armor pips
        int xpBlock = (int) (4 * VoidMotion.fallIn("hud:s:xp", 140L, 160L));
        int xp = player.experienceLevel;
        float armor = player.getArmor();
        String lvStr = "Lv." + xp;
        ctx.drawTextWithShadow(tr, lvStr, x + 7, y + 49 + xpBlock, VoidRender.INFO);
        int px = x + 34;
        int pips = Math.min(4, Math.round(armor / 5f));
        for (int i = 0; i < 4; i++) {
            boolean lit = i < pips;
            VoidRender.softFill(ctx, px + i * 10, y + 50 + xpBlock, 6, 4, 2,
                lit ? VoidRender.ACCENT : VoidRender.LINE);
        }
        if (armor > 0) {
            String arStr = (int) armor + "";
            ctx.drawTextWithShadow(tr, arStr, px + 44, y + 49 + xpBlock, VoidRender.TEXT_2);
        }
    }

    // ==================== SESSION STRIP ====================

    private void renderSession(DrawContext ctx, TextRenderer tr, int x, int y, long now, int sw, int sh) {
        long ms = System.currentTimeMillis() - sessionStart;
        Statistics stats = Statistics.getInstance();
        int dia = stats.diamondsFound;
        int blk = stats.blocksMined;
        long sec = ms / 1000L;
        long key = sec ^ ((long) dia << 20) ^ ((long) blk << 40);
        if (key != sessKey) {
            sessKey = key;
            sessLine = String.format("%02d:%02d", ms / 60000, (ms % 60000) / 1000)
                + "  \u00b7  \u25c6 " + dia + "  \u00b7  [] " + blk;
        }
        int lineW = tr.getWidth(sessLine) + 18;
        int sOff = (int) (4 * VoidMotion.fallIn("hud:s:sess", 140L, 160L));

        int sessA = (int) (210 * VoidMotion.fallIn("hud:open"));
        VoidRender.softFill(ctx, x, y + sOff, lineW, 18, 9, VoidRender.withAlpha(VoidRender.BG, sessA));
        VoidRender.hairlineH(ctx, x + 3, y + sOff, lineW - 6, VoidRender.LINE);
        ctx.drawTextWithShadow(tr, sessLine, x + 9, y + 5 + sOff, VoidRender.TEXT_2);
    }
}