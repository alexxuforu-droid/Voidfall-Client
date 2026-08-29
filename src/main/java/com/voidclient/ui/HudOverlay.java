package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.ModuleManager;
import com.voidclient.stats.Statistics;
import com.voidclient.safety.SafetySystem;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidGlyphs;
import com.voidclient.ui.render.VoidGlyphs.G;
import com.voidclient.ui.application.ModuleCatalog;
import com.voidclient.ui.application.ModuleFacade;
import com.voidclient.ui.domain.ModuleSnapshot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HUD Overlay v3 — THE FALL in-game (VISUAL_OVERHAUL §3.6/§3.8).
 * U01 module rows descend from the screen edge · U02 panels materialize
 * top→bottom on join · U03 low-HP void rises at the bottom edge ·
 * D01 eased bars · D02 bar-tip drips · D03 number tickers · D04 damage flash ·
 * D05 heartbeat · D06 value flash · D07 hazard escalation flicker.
 * Ambient budget: hazard breathe only (conditional).
 */
public class HudOverlay {

    private static HudOverlay instance;

    private boolean enabled = true;
    private final long sessionStart = System.currentTimeMillis();

    public static class Bounds {
        public int x, y, width, height;
        public Bounds(int x, int y, int w, int h) { this.x=x; this.y=y; this.width=w; this.height=h; }
    }

    private final Map<String, Bounds> panelBounds = new LinkedHashMap<>();

    private int modulesX = 8, modulesY = 8;
    private int statsX = -1, statsY = 8;
    private int sessionX = 8, sessionY = -1;

    // U01: active-row set for re-descend on re-enable
    private final Set<String> prevActiveRows = new HashSet<>();
    // last raw values for drip/flash deltas
    private float lastHp = -1;
    private int lastFood = -1, lastArmor = -1, lastLevel = -1;
    // event timestamps
    private long hpDripAt = -1, foodDripAt = -1, dmgAt = -1;
    private SafetySystem.HazardLevel lastHz;
    private long hzChangeAt = -1;
    // D03 tickers / D06 value flashes
    private final Map<String, Integer> tickerVals = new HashMap<>();
    private final Map<String, String> lastValStr = new HashMap<>();
    private final Map<String, Long> valFlashAt = new HashMap<>();
    // Phase 0.3 — string caches (no per-frame concat/format)
    private String sessLine = "";
    private long sessKey = -1;
    private int lastDia = -1;
    private String hpLine = "";
    private int hpKey = -1;
    private String fdLine = "";
    private int fdKey = -1;
    // U05 hotbar sync
    private int lastHotbarSlot = -1;
    // UV01 event feed — right-edge kill-feed style, max 5, fall in + sink out
    private static class HudEvent { String text; long at; int color; }
    private final java.util.ArrayDeque<HudEvent> eventFeed = new java.util.ArrayDeque<>();
    // UV03 panic radial state
    private long panicHoldStart = -1L;
    private boolean panicArmed = false;
    private final ModuleFacade moduleFacade;

    private HudOverlay() {
        moduleFacade = new ModuleCatalog(ModuleManager.getInstance());
    }

    /** UV01 — push module/event to right-edge feed (max 5, fall in). */
    public void pushEvent(String text, int color) {
        if (eventFeed.size() >= 5) eventFeed.removeFirst();
        HudEvent e = new HudEvent();
        e.text = text; e.color = color; e.at = System.currentTimeMillis();
        eventFeed.addLast(e);
        VoidMotion.restart("hud:evt:" + text + e.at);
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
        config.hudPanelPositions.put("stats", new int[]{statsX, statsY});
        config.hudPanelPositions.put("session", new int[]{sessionX, sessionY});
    }

    public void setPanelPosition(String panelId, int x, int y, int screenWidth, int screenHeight) {
        Bounds b = panelBounds.get(panelId);
        int maxX = b != null ? Math.max(0, screenWidth - b.width) : screenWidth;
        int maxY = b != null ? Math.max(0, screenHeight - b.height) : screenHeight;
        x = Math.max(0, Math.min(x, maxX));
        y = Math.max(0, Math.min(y, maxY));
        switch (panelId) {
            case "modules" -> { modulesX = x; modulesY = y; }
            case "stats"   -> { statsX = x; statsY = y; }
            case "session" -> { sessionX = x; sessionY = y; }
        }
    }

    public Bounds getPanelBounds(String panelId) { return panelBounds.get(panelId); }

    public void toggle() { enabled = !enabled; }
    public void setEnabled(boolean e) { enabled = e; }
    public boolean isEnabled() { return enabled; }

    public void render(DrawContext ctx) {
        if (!enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        long t0 = System.nanoTime();
        long now = System.currentTimeMillis();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        VoidRender.updateAnimTime(0.05f);
        TextRenderer tr = VoidRender.font();

        panelBounds.clear();

        // ===== MODULES (top-left) ===== U01/U02
        renderModules(ctx, tr, modulesX, modulesY, now);

        // ===== PLAYER STATS (top-right) ===== D01–D06
        int sx = statsX < 0 ? sw - 122 : statsX;
        renderStats(ctx, tr, sx, statsY, now);

        // ===== SESSION (bottom-left) ===== D03
        int sy2 = sessionY < 0 ? sh - 26 : sessionY;
        renderSession(ctx, tr, sessionX, sy2, now);

        // ===== U03 low-HP: the void rises from the bottom edge =====
        float hpFrac = mc.player.getHealth() / Math.max(1f, mc.player.getMaxHealth());
        if (hpFrac < 0.55f) {
            int va = (int) (150 * (0.55f - hpFrac) / 0.55f);
            VoidRender.drawGradient(ctx, 0, sh - 46, sw, 20, 0x00000000, VoidRender.withAlpha(0x000000, va));
            VoidRender.drawGradient(ctx, 0, sh - 26, sw, 26, VoidRender.withAlpha(0x000000, va / 2), VoidRender.withAlpha(0x000000, va * 2));
        }

        // ===== D04 damage flash: 8% red vignette drops 4px and fades =====
        if (dmgAt > 0) {
            long dt = now - dmgAt;
            if (dt < 160L) {
                float q = dt / 160f;
                ctx.fill(0, (int) (4 * q), sw, sh,
                    VoidRender.withAlpha(VoidRender.ERROR, (int) (20 * (1f - q))));
            } else {
                dmgAt = -1;
            }
        }

        // ===== U05 hotbar sync: selector brackets pulse once on slot change =====
        if (mc.player.getInventory() != null) {
            int slot = mc.player.getInventory().selectedSlot;
            if (slot != lastHotbarSlot) {
                lastHotbarSlot = slot;
                VoidMotion.restart("hud:hotsel");
            }
            float hp5 = VoidMotion.progress("hud:hotsel", 0L, 300L);
            if (hp5 > 0f && hp5 < 1f) {
                int sx2 = sw / 2 - 91 + slot * 20;
                int sy3 = sh - 22;
                VoidRender.brackets(ctx, sx2 - 1, sy3 - 1, 24, 24, 6, VoidRender.ACCENT,
                    1f - hp5);
            }
        }

        // ===== UV01 event feed — right-edge, fall in, sink expire, max 5 =====
        renderEventFeed(ctx, tr, sw, sh, now);

        // ===== UV03 panic radial — hold K 400ms → ring fills → STOP ALL → edge flash =====
        renderPanicRadial(ctx, sw, sh, now);

        // ===== PH5 5.8 container preview — hover chest within 8 blocks shows 9 slots DrawContext tooltip =====
        renderContainerPreview(ctx, tr, sw, sh, now);

        // Phase 2 E2 — Full-Spectrum Render budget check (1.5ms HUD, 0.8ms backdrop separate)
        float hudMs = (System.nanoTime() - t0) / 1_000_000f;
        com.voidclient.visual.render.RenderBudget.recordHudMs(hudMs);
    }

    private void renderEventFeed(DrawContext ctx, TextRenderer tr, int sw, int sh, long now) {
        int baseX = sw - 8;
        int baseY = sh / 2 - 40;
        int idx = 0;
        var it = eventFeed.iterator();
        while (it.hasNext()) {
            HudEvent e = it.next();
            long age = now - e.at;
            if (age > 4000L) { it.remove(); continue; }
            // fall in 180ms, sink 200ms at 3.5s
            float inP = VoidMotion.progress("hud:evt:" + e.text + e.at, idx * 60L, 180L);
            float sink = age > 3500L ? VoidMotion.progress("hud:evt:sink:" + e.at, 0L, 200L) : 0f;
            if (inP <= 0f) { idx++; continue; }
            int w = tr.getWidth(e.text) + 14;
            int x = baseX - w - (int)((1f - inP) * 12) + (int)(sink * 18);
            int y = baseY + idx * 18;
            int a = (int)(230 * inP * (1f - sink));
            VoidRender.chamferFill(ctx, x, y, w, 14, 3, VoidRender.withAlpha(VoidRender.BG, a));
            ctx.drawTextWithShadow(tr, e.text, x + 7, y + 3, VoidRender.withAlpha(e.color, a));
            idx++;
        }
    }

    private void renderPanicRadial(DrawContext ctx, int sw, int sh, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean holdingK = mc.options != null && mc.options.sneakKey.isPressed(); // placeholder: K hold mapped to sneak for scaffold; real K is HudEdit
        // Use actual K key: GLFW_KEY_K 75 — check via GLFW press
        try {
            long win = mc.getWindow().getHandle();
            holdingK = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_K) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        } catch (Exception ignored) {}
        if (holdingK) {
            if (panicHoldStart < 0) panicHoldStart = now;
            long held = now - panicHoldStart;
            float p = Math.min(1f, held / 400f);
            int cx = sw / 2, cy = sh / 2;
            // ring fills clockwise 0..1
            int segs = (int)(p * 32);
            for (int i = 0; i < segs; i++) {
                double ang = Math.toRadians(i * 11.25 - 90);
                int rx = cx + (int)(Math.cos(ang) * 34);
                int ry = cy + (int)(Math.sin(ang) * 34);
                ctx.fill(rx, ry, rx + 2, ry + 2, VoidRender.withAlpha(VoidRender.ERROR, 220));
            }
            VoidRender.brackets(ctx, cx - 40, cy - 40, 80, 80, 8, VoidRender.ERROR, p);
            if (p >= 1f && !panicArmed) {
                panicArmed = true;
                moduleFacade.stopAll();
                dmgAt = now; // edge flash ERROR once
                pushEvent("PANIC STOP", VoidRender.ERROR);
            }
        } else {
            panicHoldStart = -1L;
            panicArmed = false;
        }
        if (panicArmed && now - panicHoldStart > 600L) panicArmed = false;
    }

    private void renderContainerPreview(DrawContext ctx, TextRenderer tr, int sw, int sh, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) return;
        if (mc.player == null || mc.world == null) return;
        net.minecraft.util.hit.BlockHitResult hit = (net.minecraft.util.hit.BlockHitResult) mc.crosshairTarget;
        net.minecraft.util.math.BlockPos pos = hit.getBlockPos();
        if (mc.player.getBlockPos().getManhattanDistance(pos) > 8) return;
        var be = mc.world.getBlockEntity(pos);
        if (!(be instanceof net.minecraft.block.entity.LockableContainerBlockEntity chest)) return;
        // filter: only if not empty
        boolean hasItems = false; for (int i=0;i<Math.min(9,chest.size());i++) if (!chest.getStack(i).isEmpty()) {hasItems=true;break;}
        if (!hasItems) return;
        int cols=3, cell=18, pad=4;
        int w = cols*cell + pad*2, h = 3*cell + pad*2 + 12;
        int x = sw/2 - w/2, y = sh/2 + 24;
        VoidRender.chamferPanel(ctx, x, y, w, h, 5, VoidRender.withAlpha(VoidRender.BG, 235), VoidRender.ACCENT_DIM);
        ctx.drawTextWithShadow(tr, "CONTAINER " + pos.toShortString(), x+6, y+4, VoidRender.TEXT_3);
        for (int i=0;i<9;i++) {
            int cx = x+pad + (i%3)*cell, cy = y+14 + (i/3)*cell;
            ctx.fill(cx, cy, cx+cell-2, cy+cell-2, VoidRender.withAlpha(VoidRender.SURFACE_2, 200));
            var stack = i < chest.size() ? chest.getStack(i) : net.minecraft.item.ItemStack.EMPTY;
            if (!stack.isEmpty()) {
                ctx.drawItem(stack, cx+1, cy+1);
            }
        }
        VoidRender.brackets(ctx, x-1, y-1, w+2, h+2, 6, VoidRender.ACCENT, 0.9f);
    }

    // ==================== MODULES PANEL ====================

    private void renderModules(DrawContext ctx, TextRenderer tr, int x, int y, long now) {
        List<ModuleSnapshot> active = moduleFacade.activeSnapshot();

        if (active.isEmpty()) {
            VoidRender.chamferPanel(ctx, x, y, 158, 20, 4, VoidRender.withAlpha(VoidRender.SURFACE, 215), VoidRender.LINE);
            VoidGlyphs.draw(ctx, G.CUBE, x + 7, y + 6, 1, VoidRender.ACCENT_DIM);
            ctx.drawTextWithShadow(tr, "VOIDFALL", x + 19, y + 3, VoidRender.TEXT_2);
            ctx.drawTextWithShadow(tr, "V \u00b7 open", x + 116, y + 3, VoidRender.TEXT_3);
            panelBounds.put("modules", new Bounds(x, y, 158, 20));
            prevActiveRows.clear();
            return;
        }

        // U01 — re-arm the descend whenever a row (re)appears in the active set
        Set<String> nowActive = new HashSet<>();
        for (ModuleSnapshot m : active) nowActive.add(m.name());
        for (String n : nowActive) {
            if (!prevActiveRows.contains(n)) {
                VoidMotion.restart("hud:row:" + n);
                pushEvent("+ " + n, VoidRender.OK);
            }
        }
        for (String n : prevActiveRows) {
            if (!nowActive.contains(n)) pushEvent("- " + n, VoidRender.TEXT_3);
        }
        prevActiveRows.clear();
        prevActiveRows.addAll(nowActive);

        int W = 168, rowH = 15, headH = 22, footH = 16;
        int H = headH + active.size() * rowH + footH + 4;

        // U02 panel materialize: header lands first, footer follows
        int hyOff = VoidMotion.fallOffsetY("hud:m:head", 0L, 160L, 6);
        int fyOff = VoidMotion.fallOffsetY("hud:m:foot", 90L, 160L, 6);

        VoidRender.chamferPanel(ctx, x, y, W, H, 5, VoidRender.withAlpha(VoidRender.SURFACE, 235), VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.35f));
        VoidRender.brackets(ctx, x - 1, y - 1, W + 2, H + 2, 8, VoidRender.ACCENT, 0.85f);

        // header
        VoidGlyphs.draw(ctx, G.CUBE, x + 7, y + 7 + hyOff, 1, VoidRender.ACCENT);
        ctx.drawTextWithShadow(tr, "\u00a7lVOIDFALL", x + 19, y + 6 + hyOff, VoidRender.TEXT);
        String cnt = active.size() + " ON";
        ctx.drawTextWithShadow(tr, cnt, x + W - tr.getWidth(cnt) - 7, y + 6 + hyOff, VoidRender.ACCENT);
        VoidRender.hairlineH(ctx, x + 6, y + headH - 3, W - 12, VoidRender.LINE);

        // rows — U01: each descends from the top screen edge into its slot, 250ms
        int ry = y + headH;
        for (int i = 0; i < active.size(); i++) {
            ModuleSnapshot m = active.get(i);
            String n = m.name();
            long delay = Math.min(40L * i, 200L);           // light stagger on join burst
            float lin = VoidMotion.progress("hud:row:" + n, delay, 250L);
            int off = VoidMotion.fallOffsetY("hud:row:" + n, delay, 250L,
                Math.min(ry, 26));                           // travel clamped to slot depth
            int a = (int) (255 * Math.max(0.15f, lin));

            boolean paused = m.paused();
            VoidGlyphs.draw(ctx, paused ? G.PAUSE : G.PLAY, x + 8 + off, ry + 3, 1,
                VoidRender.withAlpha(paused ? VoidRender.WARN : VoidRender.OK, a));
            ctx.drawTextWithShadow(tr, m.name(), x + 20 + off, ry + 3,
                VoidRender.withAlpha(VoidRender.TEXT, a));

            String st = m.status().toUpperCase();
            if (!st.equals("RUNNING") && !st.equals("DISABLED") && !st.equals("PAUSED")) {
                String tag = "[" + st.toLowerCase() + "]";
                ctx.drawTextWithShadow(tr, tag, x + W - tr.getWidth(tag) - 7 + off, ry + 3,
                    VoidRender.withAlpha(VoidRender.TEXT_3, a));
            }
            ry += rowH;
        }

        // safety footer strip — D07 escalation flicker, then conditional breathe
        SafetySystem.HazardLevel hz = VoidClientMod.getInstance().getSafetySystem().getCurrentHazardLevel();
        if (hz != lastHz) { lastHz = hz; hzChangeAt = now; }
        int sc = switch (hz) {
            case CRITICAL -> VoidRender.ERROR;
            case HIGH     -> VoidRender.WARN;
            case MEDIUM   -> 0xFFAA00;
            default       -> VoidRender.OK;
        };
        boolean threat = hz != SafetySystem.HazardLevel.SAFE;
        float breathe;
        if (hzChangeAt > 0 && now - hzChangeAt < 60L) {
            breathe = (now / 30L) % 2 == 0 ? 1.35f : 0.25f;  // D07 single flicker
        } else if (threat) {
            breathe = 0.45f + 0.55f * VoidRender.pulse(hz == SafetySystem.HazardLevel.CRITICAL ? 5f : 2.2f);
        } else {
            breathe = 1f;
        }

        VoidRender.hairlineH(ctx, x + 6, y + H - footH, W - 12, VoidRender.LINE);
        ctx.fill(x + 5, y + H - footH + 4 + fyOff, x + W - 5, y + H - footH + 7 + fyOff,
            VoidRender.withAlpha(sc, Math.min(255, (int) (200 * breathe))));
        String label = threat ? hz.name() : "SECURE";
        ctx.drawTextWithShadow(tr, label, x + 8, y + H - footH + 9 + fyOff, VoidRender.mix(sc, VoidRender.TEXT, 0.25f));

        panelBounds.put("modules", new Bounds(x, y, W, H));
    }

    // ==================== STATS PANEL ====================

    private void renderStats(DrawContext ctx, TextRenderer tr, int x, int y, long now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int W = 114, H = 102; // increased height for FPS/TPS/Ping/Coords/Biome
        int barW = W - 14;

        VoidRender.chamferPanel(ctx, x, y, W, H, 5, VoidRender.withAlpha(VoidRender.SURFACE, 235), VoidRender.LINE);

        // HP — D01 eased bar · D02 drip on gain · D04 red brackets on drop · D05 heartbeat
        float hp = mc.player.getHealth(), maxHp = mc.player.getMaxHealth();
        float hpR = VoidRender.ease("hud:hp", hp / maxHp, 0.14f);
        boolean hpDrop = lastHp >= 0 && hp < lastHp - 2f;
        if (lastHp >= 0 && hp > lastHp + 0.01f) { hpDripAt = now; VoidMotion.restart("drip:hud:hp"); }
        lastHp = hp;

        int hpBlock = VoidMotion.fallOffsetY("hud:s:hp", 0L, 160L, 6);   // U02
        int hColor = hpR < 0.3f ? VoidRender.ERROR : hpR < 0.6f ? VoidRender.WARN : VoidRender.OK;

        // D05 heartbeat — HP<30%: glyph hops at 1.2s intervals (double-thump)
        int hop = 0; int hcol = hColor;
        if (hpR < 0.3f) {
            double ph = (now % 1200L) / 1000.0;
            if (ph < 0.10 || (ph >= 0.20 && ph < 0.28)) {
                hop = -2;
                hcol = VoidRender.mix(hColor, VoidRender.TEXT, 0.55f);
            }
        }
        VoidGlyphs.draw(ctx, G.HEART, x + 7, y + 7 + hpBlock + hop, 1, hcol);
        int hpKey2 = (int) hp ^ ((int) maxHp << 16);
        if (hpKey2 != hpKey) {
            hpKey = hpKey2;
            hpLine = String.format("%.0f/%.0f", hp, maxHp);
        }
        ctx.drawTextWithShadow(tr, hpLine, x + 19, y + 6 + hpBlock,
            flashVal("hud:hpv", hpLine, VoidRender.TEXT, now));   // D06
        VoidRender.statBar(ctx, x + 7, y + 17 + hpBlock, barW, 4, hpR, hColor);
        if (now - hpDripAt < 200L) {
            VoidRender.drip(ctx, "hud:hp", x + 7 + Math.round(barW * hpR) - 1, y + 21 + hpBlock, 4, 220L, hColor);
        }
        if (hpDrop) dmgAt = now;
        if (dmgAt > 0 && now - dmgAt < 400L) {
            VoidRender.brackets(ctx, x, y, W, H, 8, VoidRender.ERROR, VoidRender.pulse(6f));
        }

        // Hunger — D01 eased · D02 drip
        int food = mc.player.getHungerManager().getFoodLevel();
        if (lastFood >= 0 && food > lastFood) { foodDripAt = now; VoidMotion.restart("drip:hud:food"); }
        lastFood = food;
        float fdR = VoidRender.ease("hud:food", food / 20f, 0.14f);
        int fBlock = VoidMotion.fallOffsetY("hud:s:food", 70L, 160L, 6); // U02
        int fColor = fdR < 0.35f ? VoidRender.WARN : 0xFFC98A5B;
        VoidGlyphs.draw(ctx, G.HUNGER, x + 7, y + 27 + fBlock, 1, fColor);
        if (food != fdKey) {
            fdKey = food;
            fdLine = food + "/20";
        }
        ctx.drawTextWithShadow(tr, fdLine, x + 19, y + 26 + fBlock,
            flashVal("hud:fdv", fdLine, VoidRender.TEXT, now));
        VoidRender.statBar(ctx, x + 7, y + 37 + fBlock, barW, 4, fdR, fColor);
        if (now - foodDripAt < 200L) {
            VoidRender.drip(ctx, "hud:food", x + 7 + Math.round(barW * fdR) - 1, y + 41 + fBlock, 4, 220L, fColor);
        }

        // XP + armor pips row — U02 lands last · U04 level-up drip · D06 flashes
        int xpBlock = VoidMotion.fallOffsetY("hud:s:xp", 140L, 160L, 6);
        int xp = mc.player.experienceLevel;
        float armor = mc.player.getArmor();
        if (lastLevel >= 0 && xp > lastLevel) VoidMotion.restart("drip:hud:xp");   // U04
        lastLevel = xp;
        String lvStr = "Lv." + xp;
        ctx.drawTextWithShadow(tr, lvStr, x + 7, y + H - 53 + xpBlock,
            flashVal("hud:xpv", lvStr, VoidRender.INFO, now));
        VoidRender.drip(ctx, "hud:xp", x + 7 + tr.getWidth(lvStr) + 1,
            y + H - 51 + xpBlock, 4, 220L, VoidRender.INFO);
        int px = x + 34;
        int pips = Math.min(4, Math.round(armor / 5f));
        for (int i = 0; i < 4; i++) {
            boolean lit = i < pips;
            ctx.fill(px + i * 10, y + H - 51 + xpBlock, px + i * 10 + 6, y + H - 50 + xpBlock,
                lit ? VoidRender.ACCENT : VoidRender.LINE);
        }
        if (armor > 0) {
            String arStr = (int) armor + "";
            ctx.drawTextWithShadow(tr, arStr, px + 44, y + H - 53 + xpBlock,
                flashVal("hud:arv", arStr, VoidRender.TEXT_2, now));
        }

        // PH10 10.1 — FPS HUD: FPS, TPS, Ping, Coords, Biome
        int lineY = y + H - 40;
        int fps = mc.getCurrentFps();
        String fpsStr = fps + " FPS";
        ctx.drawTextWithShadow(tr, fpsStr, x + 7, lineY, fps < 30 ? VoidRender.ERROR : fps < 60 ? VoidRender.WARN : VoidRender.OK);

        int tps = com.voidclient.ai.PatternLearner.getInstance().getPredictedTPS() != 0
            ? (int) com.voidclient.ai.PatternLearner.getInstance().getPredictedTPS() : 20;
        String tpsStr = tps + " TPS";
        ctx.drawTextWithShadow(tr, tpsStr, x + 7, lineY + 12, tps < 15 ? VoidRender.ERROR : tps < 18 ? VoidRender.WARN : VoidRender.OK);

        int ping = 0;
        if (mc.player.networkHandler != null) {
            try {
                var entry = mc.player.networkHandler.getPlayerListEntry(mc.player.getUuid());
                if (entry != null) ping = entry.getLatency();
            } catch (Exception ignored) {}
        }
        String pingStr = ping + "ms";
        ctx.drawTextWithShadow(tr, pingStr, x + 7, lineY + 24, ping > 200 ? VoidRender.ERROR : ping > 100 ? VoidRender.WARN : VoidRender.OK);

        int coordX = (int) mc.player.getX();
        int coordY = (int) mc.player.getY();
        int coordZ = (int) mc.player.getZ();
        String coordStr = "X:" + coordX + " Y:" + coordY + " Z:" + coordZ;
        ctx.drawTextWithShadow(tr, coordStr, x + 7, lineY + 36, VoidRender.TEXT_2);

        String biomeStr = mc.world.getBiome(mc.player.getBlockPos()).getKey().map(k -> k.getValue().toString()).orElse("unknown");
        if (biomeStr.length() > 18) biomeStr = biomeStr.substring(0, 18) + "...";
        ctx.drawTextWithShadow(tr, biomeStr, x + 7, lineY + 48, VoidRender.TEXT_2);

        panelBounds.put("stats", new Bounds(x, y, W, H));
    }

    /** D03 — displayed ints count toward target (~18%/frame, min step 1). */
    private int ticker(String key, int target) {
        int cur = tickerVals.getOrDefault(key, target);
        if (cur != target) {
            cur += Math.max(1, Math.round((target - cur) * 0.18f));
            if ((target - cur) * (target >= cur ? 1 : -1) < 0) cur = target;
            cur = target >= cur ? Math.min(target, cur) : Math.max(target, cur);
            tickerVals.put(key, cur);
        }
        return cur;
    }

    /** D06 — changed values flash accent for 100ms before returning to base color. */
    private int flashVal(String key, String val, int base, long now) {
        String prev = lastValStr.put(key, val);
        if (prev == null || !prev.equals(val)) valFlashAt.put(key, now);
        return now - valFlashAt.getOrDefault(key, 0L) < 140L ? VoidRender.ACCENT_HI : base;
    }

    // ==================== SESSION STRIP ====================

    private void renderSession(DrawContext ctx, TextRenderer tr, int x, int y, long now) {
        long ms = System.currentTimeMillis() - sessionStart;
        Statistics stats = Statistics.getInstance();

        // D03 — diamonds and blocks tick toward their targets (cached line, rebuilt on change)
        int dia = ticker("dia", stats.diamondsFound);
        int blk = ticker("blk", stats.blocksMined);
        // NV04 milestone burst — every 100 diamonds, 6 motes fall from the counter
        if (lastDia >= 0 && (dia / 100) > (lastDia / 100)) VoidMotion.restart("fx:hud:mile");
        lastDia = dia;
        long sec = ms / 1000L;
        long key = sec ^ ((long) dia << 20) ^ ((long) blk << 40);
        if (key != sessKey) {
            sessKey = key;
            sessLine = String.format("%02d:%02d", ms / 60000, (ms % 60000) / 1000)
                + "  \u00b7  \u25c6 " + dia + "  \u00b7  [] " + blk;
        }
        String line = sessLine;
        int w = tr.getWidth(line) + 18;

        int sOff = VoidMotion.fallOffsetY("hud:s:sess", 140L, 160L, 6);   // U02

        VoidRender.chamferFill(ctx, x, y + sOff, w, 18, 4, VoidRender.withAlpha(VoidRender.BG, 190));
        VoidRender.hairlineH(ctx, x + 3, y + sOff, w - 6, VoidRender.LINE);
        VoidGlyphs.draw(ctx, G.CLOCK, x + 6, y + 5 + sOff, 1, VoidRender.TEXT_3);
        ctx.drawTextWithShadow(tr, line, x + 17, y + 5 + sOff, VoidRender.TEXT_2);

        // NV04 milestone motes (fall — gravity is law)
        float mp = VoidMotion.progress("fx:hud:mile", 0L, 700L);
        if (mp > 0f && mp < 1f) {
            int bx = x + 17 + tr.getWidth("\u00a77" + String.format("%02d:%02d", ms / 60000, 0)) + 8;
            for (int i = 0; i < 6; i++) {
                float dir = (i - 2.5f) / 2.5f;
                int mxp = bx + Math.round(dir * 12 * mp);
                int myp = y + 4 + Math.round(14 * mp * mp) - Math.round(8 * mp);
                ctx.fill(mxp + sOff, myp + sOff, mxp + 1 + sOff, myp + 1 + sOff,
                    VoidRender.withAlpha(VoidRender.ACCENT, (int) (255 * (1f - mp))));
            }
        }

        panelBounds.put("session", new Bounds(x, y + sOff, w, 18));
    }
}
