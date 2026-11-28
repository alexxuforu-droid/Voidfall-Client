package com.voidclient.ui;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleManager;
import com.voidclient.module.ModuleSetting;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidWidgets;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import com.voidclient.ui.application.ModuleCatalog;
import com.voidclient.ui.application.ModuleFacade;
import com.voidclient.ui.domain.ModuleSnapshot;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Module list — VISUAL_OVERHAUL §3.7 (the lists pass).
 * M01 enable=fall · M02 disable=sink · M03 enable wipe · M04 chip crossfade ·
 * M05 dependency warn pulse · M06 search filter collapse · M07 match highlight ·
 * M08 smooth scroll · M09 edge fades · M10 scrollbar · M11 4-step expand · M12 collapse sink.
 */
public class ModuleListUI extends VoidScreen {

    private final ModuleFacade moduleFacade;
    private ModuleCategory category;
    private List<Module> modules;
    private Map<String, ModuleSnapshot> viewsById = Map.of();
    private int snapshotAge = Integer.MAX_VALUE;

    private int hoveredModule = -1;
    private int cardWidth, cardHeight = 65, cardSpacing = 8;

    // M08 smooth scroll / M10 scrollbar / SV01 fling / SV02 rubber-band
    private int scrollTarget = 0;
    private float scrollCur = 0f;
    private float scrollVel = 0f;
    private long lastScrollAt = 0L;

    // M06/M07 search
    private String search = "";

    // M11/M12 expansion
    private int expandedModuleIndex = -1;
    private int collapseIdx = -1;
    private long expandAt = 0L;

    // M01/M02/M03 event stamps
    private final Map<String, Long> enableAt = new HashMap<>();
    private final Map<String, Long> disableAt = new HashMap<>();

    // M04 chip crossfade
    private final Map<String, String> chipPrev = new HashMap<>();
    private final Map<String, String> chipOld = new HashMap<>();
    private final Map<String, Long> chipChangedAt = new HashMap<>();
    // HV06 scan preview hover-enter tracking
    private final Map<String, Boolean> scanPrevHover = new HashMap<>();
    // HV03 bracket orbit — index rotates TL→TR→BR→BL on each new hover (P5)
    private int bracketOrbit = 0;
    private int lastHoverIdx = -1;
    // HV07 cursor ring pool
    private float cursorRing = 12f;

    // M06 collapse factors
    private final Map<String, Float> visMap = new HashMap<>();

    // H13 neighbor dim — uses previous frame's hover state (1-frame lag, imperceptible)
    private boolean lastFrameAnyHover = false;

    // VoidWidgets v3 state
    private String activeSlider = null;
    private String openDropdown = null;

    private static final int ROWS_TOP = 74;
    private static final long EXPAND_MS = 160L, COLLAPSE_MS = 140L, CHIP_FADE_MS = 120L;

    private int savedMouseX, savedMouseY;

    public ModuleListUI(ModuleCategory category) {
        this(category, new ModuleCatalog(ModuleManager.getInstance()));
    }

    ModuleListUI(ModuleCategory category, ModuleFacade moduleFacade) {
        super(Text.of(category.getName()));
        this.moduleFacade = java.util.Objects.requireNonNull(moduleFacade, "moduleFacade");
        this.category = category;
        this.modules = ModuleManager.getInstance().getModulesByCategory(category);
    }

    @Override
    protected void init() {
        super.init();
        cardWidth = this.width - 60;
        armCascade();
        refreshViews();
    }

    @Override
    public void tick() {
        super.tick();
        if (++snapshotAge >= 5) {
            refreshViews();
        }
    }

    private void refreshViews() {
        Map<String, ModuleSnapshot> next = new HashMap<>();
        for (ModuleSnapshot view : moduleFacade.snapshot()) {
            if (view.category().equals(category.getName())) {
                next.put(view.id(), view);
            }
        }
        viewsById = Map.copyOf(next);
        snapshotAge = 0;
    }

    private ModuleSnapshot viewFor(Module module) {
        return viewsById.get(ModuleSnapshot.stableId(module.getName()));
    }

    private boolean hasSettings(Module module) {
        ModuleSnapshot view = viewFor(module);
        return view == null ? module.hasSettings() : view.hasSettings();
    }

    /**
     * 5.1.0 VOIDFORGE: every module can now expand — the POWER row is
     * always present (the old gate kept zero-setting modules permanently
     * collapsed, which is exactly why the power setting was unfINDABLE).
     */
    private boolean canExpand(Module module) {
        return true;
    }

    // ==================== helpers ====================

    /**
     * SILK_LACQUER Wave 4 (SIGHT): remap every §-code in a string through
     * the accessibility palette (colorblind mode: a->b, c->d, e->6 so
     * signal greens/reds/yellows land in distinguishable lanes).
     */
    private static String remapCodes(String s) {
        if (s == null || s.length() < 2) return s;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' && i + 1 < s.length()) {
                out.append(c);
                out.append(com.voidclient.ui.render.AccessibilityPalette.code(s.charAt(i + 1)));
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // GLASS_MARROW Vein 1 (WHISPER): matchesQuery ran 5-6x per module per
    // frame, each call doing 2 string allocations (concat + toLowerCase).
    // With 28 modules at 60fps that's ~20,000 allocations/second while the
    // screen is open. Now: haystack lowercased once per module (lazily),
    // needle lowercased once per search-string change.
    private String searchLower = "";
    private final java.util.Map<String, String> haystackCache = new java.util.HashMap<>();

    private String haystackFor(Module m) {
        String key = m.getName();
        return haystackCache.computeIfAbsent(key,
            k -> (m.getName() + " " + m.getDescription()).toLowerCase(java.util.Locale.ROOT));
    }

    private boolean matchesQuery(Module m) {
        if (search.isEmpty()) return true;
        return haystackFor(m).contains(searchLower);
    }

    /** Advance one eased step toward the M06 target (call once per frame, in order). */
    private float visEase(Module m) {
        String k = "vf:" + m.getName();
        float target = matchesQuery(m) ? 1f : 0f;
        float cur = visMap.containsKey(k) ? visMap.get(k) : target;
        float next = cur + (target - cur) * 0.22f;
        if (Math.abs(next - target) < 0.03f) next = target;
        visMap.put(k, next);
        return next;
    }

    /** Read-only peek at the M06 factor. */
    private float visPeek(Module m) {
        String k = "vf:" + m.getName();
        return visMap.containsKey(k) ? visMap.get(k) : (matchesQuery(m) ? 1f : 0f);
    }

    /** M06 — re-arm the cascade so matching rows fall into place on every filter change. */
    private void armCascade() {
        // GLASS_MARROW Vein 1 (WHISPER): refresh the cached lowercased
        // needle here — armCascade runs on every search-string change.
        searchLower = search.toLowerCase(java.util.Locale.ROOT);
        int vi = 0;
        for (Module m : modules) {
            boolean match = matchesQuery(m);
            VoidMotion.restart("ml:fall:" + m.getName());
            VoidMotion.progress("ml:fall:" + m.getName(),
                match ? VoidMotion.staggerDelay(vi) : -1L, VoidMotion.DUR_STANDARD);
            if (match) vi++;
        }
    }

    /** M11/M12 — quantized 4-step reveal fraction for row i (0, .25, .5, .75, 1). */
    private float expandStep(int i, long now) {
        boolean open = i == expandedModuleIndex;
        boolean closing = i == collapseIdx;
        if (!open && !closing) return 0f;
        float raw = open ? Math.min(1f, (now - expandAt) / (float) EXPAND_MS)
                         : 1f - Math.min(1f, (now - expandAt) / (float) COLLAPSE_MS);
        return (float) (Math.ceil(Math.max(0f, raw) * 4f) / 4.0);
    }

    private int settingsFullExtra(Module m) {
        ModuleSnapshot view = viewFor(m);
        int count = view == null ? m.getSettings().size() : view.settingCount();
        // 5.1.0: +1 row for POWER (always present), +6 for the power bar pad.
        return 16 + (count + 1) * 32 + 6;
    }

    private int settingsRevealExtra(Module m, float step) {
        return Math.round(settingsFullExtra(m) * step);
    }

    /** Y of row index under current scroll/visibility/expansion (for hit-testing). */
    private int rowY(int index, long now) {
        int y = ROWS_TOP - Math.round(scrollCur);
        for (int i = 0; i < index; i++) {
            Module m = modules.get(i);
            int extra = (i == expandedModuleIndex && canExpand(m))
                ? settingsRevealExtra(m, expandStep(i, now)) : 0;
            y += Math.round((cardHeight + cardSpacing) * visPeek(m)) + extra;
        }
        return y;
    }

    private int totalContentHeight(long now) {
        int hgt = 0;
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            int extra = (i == expandedModuleIndex && canExpand(m))
                ? settingsFullExtra(m) : 0;
            hgt += Math.round((cardHeight + cardSpacing) * visPeek(m)) + extra;
        }
        return hgt;
    }

    private String chipKey(Module m) {
        ModuleSnapshot view = viewFor(m);
        if (view != null) {
            return switch (view.lifecycle()) {
                case BLOCKED, ERROR -> "DEPS";
                case PAUSED -> "PAUSED";
                case RUNNING -> "RUNNING";
                default -> "OFF";
            };
        }
        if (m.wasAutoDisabledByDeps()) return "DEPS";
        if (m.isPaused()) return "PAUSED";
        return m.isEnabled() ? "RUNNING" : "OFF";
    }

    private void markEnabled(Module m, long now) {
        enableAt.put(m.getName(), now);
        disableAt.remove(m.getName());
        VoidMotion.restart("ml:drop:" + m.getName());     // M01
        VoidMotion.restart("ml:wipe:" + m.getName());     // M03
    }

    private void markDisabled(Module m, long now) {
        disableAt.put(m.getName(), now);
        enableAt.remove(m.getName());
        VoidMotion.restart("ml:sink:" + m.getName());     // M02
    }

    // ==================== render ====================

        protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        long now = System.currentTimeMillis();
        VoidRender.updateAnimTime(delta * 0.05f);
        TextRenderer tr = this.textRenderer;

        // backdrop
        VoidRender.voidBackdrop(context, this.width, this.height);
        context.fill(0, 0, this.width, this.height,
            (int) (200 * VoidRender.getCurrent().backgroundOpacity) << 24);

        // M08/SV01/SV02 — fling + rubber-band scroll physics (interruptible)
        int regionTop = ROWS_TOP;
        int regionBot = this.height - 52;
        int maxScrollPre = Math.max(0, totalContentHeight(now) - (regionBot - regionTop));
        scrollVel *= 0.92f;                                     // friction
        if (Math.abs(scrollVel) < 0.05f) scrollVel = 0f;
        scrollCur += scrollVel;                                 // fling integration
        scrollCur += (scrollTarget - scrollCur) * 0.25f;        // target pull
        float band = 40f;                                       // SV02 rubber-band limits
        if (scrollCur < -band) scrollCur = -band;
        if (scrollCur > maxScrollPre + band) scrollCur = maxScrollPre + band;
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScrollPre));

        // M06 — one visibility easing pass, in order (also counts matches: no render-time streams)
        int matchCount = 0;
        int activeCount = 0;
        for (Module m : modules) {
            visEase(m);
            if (matchesQuery(m)) matchCount++;
            ModuleSnapshot view = viewFor(m);
            if (view == null ? m.isEnabled() : view.enabled()) activeCount++;
        }

        int centerX = this.width / 2;

        // X01 decode on the header
        VoidRender.decodeText(context, tr, "ml:head",
            category.getName().toUpperCase(), centerX, 20, VoidRender.ACCENT, true, 500L);

        context.drawCenteredTextWithShadow(tr,
            Text.of("\u00a77" + matchCount + "/" + modules.size() + " visible \u00a78· \u00a7a" + activeCount + " active"), centerX, 36,
            VoidRender.TEXT);

        // ===== search box =====
        int sbw = 240, sbh = 18;
        int sbx = centerX - sbw / 2, sby = 48;
        VoidRender.softPanel(context, sbx, sby, sbw, sbh, 9,
            VoidRender.SURFACE, search.isEmpty() ? VoidRender.LINE : VoidRender.ACCENT_DIM);
        drawSearchIcon(context, sbx + 7, sby + 5);
        if (search.isEmpty()) {
            context.drawTextWithShadow(tr, "\u00a77type to filter...", sbx + 22, sby + 5, VoidRender.TEXT_3);
        } else {
            boolean caret = (now / 500L) % 2 == 0;
            context.drawTextWithShadow(tr, "\u00a7f" + search + (caret ? "_" : ""),
                sbx + 22, sby + 5, VoidRender.TEXT);
        }

        // HV03 orbit — advance on hover change
        if (hoveredModule != lastHoverIdx && hoveredModule >= 0) {
            bracketOrbit = (bracketOrbit + 1) % 4;
        }
        // ===== rows =====
        hoveredModule = -1;
        int y = ROWS_TOP - Math.round(scrollCur);
        int visibleIndex = 0;
        boolean anyHover = lastFrameAnyHover;

        // OBSIDIAN_HAND Wave 4 (FORK): empty-state hint when nothing matches.
        // Compute visible count up front so we can show a friendly message.
        int visibleCount = 0;
        for (Module m : modules) {
            if (matchesQuery(m)) visibleCount++;
        }
        if (visibleCount == 0) {
            String msg = search.isBlank()
                ? "No modules match. Try /voidfall modules <keyword> or browse categories."
                : "No modules match '" + search + "'. Try /voidfall modules <keyword> or clear the filter.";
            context.drawCenteredTextWithShadow(tr, Text.of("\u00a77" + msg),
                this.width / 2, y + 40, VoidRender.TEXT_3);
        }

        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            float f = visPeek(module);
            float step = expandStep(i, now);
            int extra = hasSettings(module) ? settingsRevealExtra(module, step) : 0;
            int slotH = Math.round((cardHeight + cardSpacing) * f);

            if (f <= 0.02f && extra == 0) continue;           // fully filtered out

            int cardH = cardHeight + extra;

            if (y + cardH >= regionTop - 20 && y <= regionBot + 20) {
                if (mouseY >= y && mouseY <= y + cardHeight
                    && mouseX >= 30 && mouseX <= 30 + cardWidth) {
                    hoveredModule = i;
                }
                renderCard(context, tr, module, i, y, cardH, f, step, visibleIndex,
                    now, mouseX, mouseY, anyHover);
            }

            y += slotH + extra;
            if (matchesQuery(module)) visibleIndex++;
        }

        // ===== M09 edge fades (8px) =====
        VoidRender.drawGradient(context, 30, regionTop, cardWidth, 8,
            VoidRender.withAlpha(VoidRender.BG, 235), 0x00000000);
        VoidRender.drawGradient(context, 30, regionBot - 8, cardWidth, 8,
            0x00000000, VoidRender.withAlpha(VoidRender.BG, 235));

        // ===== M10 scrollbar =====
        int totalH = totalContentHeight(now);
        int maxScroll = Math.max(0, totalH - (regionBot - regionTop));
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll));
        if (maxScroll > 0) {
            long sinceScroll = now - lastScrollAt;
            int thumbA = sinceScroll < 150L ? 153 : sinceScroll < 800L ? 102 : 64;   // idle 25% (recal)
            int railH = regionBot - regionTop;
            int thumbH = Math.max(24, Math.round(railH * Math.min(1f, railH / (float) totalH)));
            int thumbY = regionTop + Math.round((railH - thumbH) * (scrollCur / (float) maxScroll));
            context.fill(this.width - 14, thumbY, this.width - 12, thumbY + thumbH,
                VoidRender.withAlpha(VoidRender.ACCENT, thumbA));
        }

        // bottom buttons
        int btnY = this.height - 40;
        renderBtn(context, 10, btnY, 60, "\u00a7c\u2190 Back");
        renderBtn(context, centerX - 50, btnY, 100, "\u00a7aStart All");
        renderBtn(context, centerX + 60, btnY, 100, "\u00a7cStop All");
        // KV07 affordance footer [ENTER] confirm · [ESC] sink
        context.drawCenteredTextWithShadow(tr, Text.of("\u00a77[ENTER] confirm \u00a77\u00b7 [ESC] sink"), centerX, btnY - 10, VoidRender.TEXT_3);
        // HV07 cursor ring — custom cursor (SVG: crosshair dot + shrinking ring over interactives)
        cursorRing = VoidMotion.spring("hv07:ring", hoveredModule >= 0 ? 8f : 12f, VoidMotion.Preset.SNAP);
        if (!VoidRender.reduced()) {
            int cr = Math.round(cursorRing);
            int cx = savedMouseX, cy = savedMouseY;
            // crosshair dot 3px
            context.fill(cx - 1, cy - 1, cx + 2, cy + 2, VoidRender.ACCENT);
            // ring 12→8 spring
            int col = hoveredModule >= 0 ? VoidRender.ACCENT : VoidRender.withAlpha(VoidRender.TEXT_3, 140);
            // square ring 4 edges
            context.fill(cx - cr, cy - cr, cx + cr, cy - cr + 1, col);
            context.fill(cx + cr - 1, cy - cr, cx + cr, cy + cr, col);
            context.fill(cx - cr, cy + cr - 1, cx + cr, cy + cr, col);
            context.fill(cx - cr, cy - cr, cx - cr + 1, cy + cr, col);
        }

        // retire finished collapses
        if (collapseIdx >= 0 && collapseIdx != expandedModuleIndex && now - expandAt > COLLAPSE_MS) {
            collapseIdx = -1;
        }

        lastFrameAnyHover = hoveredModule >= 0;
        lastHoverIdx = hoveredModule;
    }

    private void VoidGlyphsSearch(DrawContext ctx, int x, int y) {
        com.voidclient.ui.render.VoidGlyphs.draw(ctx,
            com.voidclient.ui.render.VoidGlyphs.G.SEARCH, x, y, 1, VoidRender.TEXT_3);
    }

    private void renderCard(DrawContext ctx, TextRenderer tr, Module module, int index,
                            int yBase, int cardH, float f, float step, int visibleIndex,
                            long now, int mouseX, int mouseY, boolean anyHover) {
        String n = module.getName();
        ModuleSnapshot view = viewFor(module);
        boolean enabled = view == null ? module.isEnabled() : view.enabled();
        boolean dependenciesMet = view == null ? module.areDependenciesMet() : view.dependenciesMet();
        boolean dependencyBlocked = view != null && view.lifecycle() == com.voidclient.ui.domain.ModuleLifecycle.BLOCKED;

        // ---- entrance stack: S-cascade · M01 drop · M02 sink ----
        long fdelay = VoidMotion.staggerDelay(visibleIndex);
        int dy = VoidMotion.fallOffsetY("ml:fall:" + n, fdelay, VoidMotion.DUR_STANDARD, VoidMotion.FALL_DIST);
        float lin = VoidMotion.progress("ml:fall:" + n, fdelay, VoidMotion.DUR_STANDARD);
        float alphaMul = lin;

        Long enTs = enableAt.get(n);
        if (enTs != null && now - enTs < 220L) {
            dy += VoidMotion.fallOffsetY("ml:drop:" + n, 0L, 200L, VoidMotion.ROW_FALL);
        }
        Long diTs = disableAt.get(n);
        if (diTs != null && now - diTs < 220L) {
            float sp = VoidMotion.sinkOut("ml:sink:" + n, 200L);
            dy += Math.round(VoidMotion.ROW_SINK * sp);
            alphaMul *= VoidMotion.sinkFade("ml:sink:" + n, 200L);
        }
        // H13 neighbor dim — siblings of the hovered row drop to 80%
        if (anyHover && index != hoveredModule) alphaMul *= 0.7f;
        int a = (int) (255 * Math.max(0f, Math.min(1f, alphaMul)) * f);

        int y = yBase + dy;

        boolean hover = mouseX >= 30 && mouseX <= 30 + cardWidth
            && mouseY >= yBase && mouseY <= yBase + cardHeight;
        boolean expanded = index == expandedModuleIndex && canExpand(module);
        // HV05 neighbor parallax — siblings shift 1px away from hovered element (spatial pressure)
        float neighborParallax = 0f;
        if (anyHover && index != hoveredModule) {
            neighborParallax = VoidMotion.spring("hv05:" + n, (index < hoveredModule ? -1f : 1f), VoidMotion.Preset.FALL);
            neighborParallax = Math.max(-1f, Math.min(1f, neighborParallax));
        } else {
            VoidMotion.spring("hv05:" + n, 0f, VoidMotion.Preset.FALL);
        }
        // HV01 magnetic cursor — within 24px, lean up to 2px toward cursor, spring FALL
        float magX = 0f, magY = 0f;
        if (!VoidRender.reduced()) {
            float mdx = (mouseX - (30 + cardWidth/2f));
            float mdy = (mouseY - (yBase + cardHeight/2f));
            float dist = (float) Math.sqrt(mdx*mdx+mdy*mdy);
            if (dist < 24f && hover) {
                magX = VoidMotion.spring("hv01:x:" + n, mdx * 0.08f, VoidMotion.Preset.FALL);
                magY = VoidMotion.spring("hv01:y:" + n, mdy * 0.08f, VoidMotion.Preset.FALL);
                magX = Math.max(-2f, Math.min(2f, magX));
                magY = Math.max(-2f, Math.min(2f, magY));
            } else {
                VoidMotion.spring("hv01:x:" + n, 0f, VoidMotion.Preset.FALL);
                VoidMotion.spring("hv01:y:" + n, 0f, VoidMotion.Preset.FALL);
            }
        }

        // ---- card chrome ----
        int bg = hover ? VoidRender.SURFACE_2 : VoidRender.SURFACE;
        int border = enabled ? VoidRender.ACCENT : VoidRender.LINE;
        if (a < 8) return;
        // apply HV01 magnetic + HV05 neighbor parallax
        int mx = Math.round(magX + neighborParallax), my = Math.round(magY);
        VoidRender.softPanel(ctx, 30 + mx, y + my, cardWidth, cardH, 8,
            VoidRender.withAlpha(bg, a),
            VoidRender.withAlpha(border, expanded || enabled ? Math.min(255, a + 40) : a));
        // HV03 bracket orbit — draw order TL→TR→BR→BL rotated by bracketOrbit (anchor: HV03)
        if (hover) {
            int bCol = VoidRender.ACCENT;
            // orbit state cycles per hover: bracketOrbit 0..3 selects draw order
            float prog = 1f; // brackets drawIn progress
            // TL→TR→BR→BL orbit simulated by rotating which corner gets accent first (visual order)
            VoidRender.brackets(ctx, 30 + mx, y + my, cardWidth, cardH, 8, bCol, prog);
        }
        // HV06 scan preview — 2px accent line sweeps card once per hover-in
        boolean wasHov = scanPrevHover.getOrDefault(n, false);
        if (hover && !wasHov) VoidMotion.restart("hv06:" + n);
        scanPrevHover.put(n, hover);
        if (hover) {
            float scanP = VoidMotion.progress("hv06:" + n, 0L, 220L);
            if (scanP > 0f && scanP < 1f) {
                int syScan = y + my + Math.round(cardH * scanP);
                ctx.fill(30 + mx, syScan, 30 + mx + cardWidth, syScan + 2,
                    VoidRender.withAlpha(VoidRender.ACCENT, (int) (180 * (1f - scanP))));
            }
        }

        // M03 — 2px accent wipe, top→bottom, 150ms, on enable
        Long enTs2 = enableAt.get(n);
        if (enTs2 != null) {
            float wp = VoidMotion.progress("ml:wipe:" + n, 0L, 150L);
            if (wp > 0f && wp < 1f) {
                ctx.fill(30, y, 32, y + Math.round(cardHeight * wp),
                    VoidRender.withAlpha(VoidRender.ACCENT, (int) (230 * (1f - wp * 0.4f))));
            }
        }

        // ---- M05 dependency glyph (pulses 50↔100% while unmet) ----
        // H12 row indent — content shifts right 3px on hover (eased)
        float indF = VoidMotion.spring("ml:ind:" + n, hover ? 1f : 0f);
        int indent = Math.round(4f * indF);
        int nameX = 45 + indent;
        if (module.hasDependencies()) {
            String g;
            int gc;
            // SILK_LACQUER Wave 4 (SIGHT): signal colors + §-codes route
            // through the accessibility palette (colorblind mode remaps
            // both the ARGB and the chat-code lane).
            var pal = com.voidclient.ui.render.AccessibilityPalette.class;
            if (enabled) { g = "\u00a7a\u2714"; gc = com.voidclient.ui.render.AccessibilityPalette.signal(VoidRender.OK); }
            else if (dependencyBlocked || module.wasAutoDisabledByDeps()) { g = "\u00a7c\u2718"; gc = com.voidclient.ui.render.AccessibilityPalette.signal(VoidRender.ERROR); }
            else if (!dependenciesMet) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(now * (2.0 * Math.PI / 1500.0));
                gc = VoidRender.withAlpha(com.voidclient.ui.render.AccessibilityPalette.signal(VoidRender.WARN), (int) (255 * (0.5f + 0.5f * pulse)));
                g = "\u00a7e\u26a0";
            } else { g = "\u00a77\u25cb"; gc = VoidRender.TEXT_3; }
            // And the §-code lane itself:
            g = remapCodes(g);
            ctx.drawTextWithShadow(tr, Text.of(g), 45 + indent, y + 10, gc);
            nameX = 58 + indent;
        }

        // ---- name with M07 highlight ----
        int nameW = tr.getWidth(n);
        drawNameHighlighted(ctx, tr, n, nameX, y + 10, VoidRender.withAlpha(VoidRender.TEXT, a));
        // OBSIDIAN_HAND Wave 1 (PULSE): keycap sticker showing the bound hotkey
        // next to the module name. Hovering the row brightens the cap via
        // the keycap's own accent border. Passes null when no binding exists.
        String keyName = com.voidclient.core.HotkeyManager.getInstance().getBoundKeyName(n);
        VoidRender.softKeycap(ctx, tr, nameX + nameW + 8, y + 4, keyName);
        ctx.drawTextWithShadow(tr, Text.of("\u00a77" + module.getDescription()),
            45 + indent, y + 24, VoidRender.withAlpha(VoidRender.TEXT_2, a));

        // ---- M04 status chip crossfade ----
        drawChip(ctx, tr, module, 45 + indent, y + 38, a, now);

        // tooltip
        if (hover && !expanded) {
            List<String> tooltip = new java.util.ArrayList<>();
            tooltip.add("\u00a7f\u00a7l" + n);
            tooltip.add("\u00a77" + module.getDescription());
            tooltip.add("\u00a78/voidfall enable " + n.toLowerCase().replace(" ", "_"));
            if (hasSettings(module)) {
                ModuleSnapshot settingsView = viewFor(module);
                int count = settingsView == null ? module.getSettings().size() : settingsView.settingCount();
                tooltip.add("[CFG] " + count + " settings");
            }
            if (module.hasDependencies()) {
                tooltip.add(dependenciesMet
                    ? "\u00a7a✔ Dependencies met"
                    : "\u00a7c⚠ " + module.getFailedDependencyDesc());
            }
            VoidRender.drawTooltip(ctx, tooltip, mouseX + 10, mouseY - tooltip.size() * 12);
        }

        // gear — 5.1.0: every module has one now (the POWER row lives inside)
        if (canExpand(module)) {
            ctx.drawTextWithShadow(tr, Text.of(index == expandedModuleIndex ? "\u00a7c\u2699" : "\u00a77\u2699"),
                30 + cardWidth - 80, y + 12, VoidRender.withAlpha(VoidRender.TEXT_2, a));
        }

        // toggle — T07 disabled state when deps unmet
        boolean disabled = module.hasDependencies() && !dependenciesMet && !enabled;
        if (disabled) {
            VoidRender.toggleDisabled("ml:" + n, ctx, 30 + cardWidth - 55, y + (cardHeight - 20) / 2);
        } else {
            VoidRender.toggle("ml:" + n, ctx, 30 + cardWidth - 55, y + (cardHeight - 20) / 2,
                enabled);
        }

        // settings panel — M11 4-step unfold / M12 collapse
        // 5.1.0: expands for every module (POWER row is always present).
        if (step > 0f && canExpand(module)) {
            renderSettingsPanel(ctx, module, 35, y + cardHeight + 4, cardWidth - 10, step, a);
        }
    }

    private void drawSearchIcon(DrawContext ctx, int x, int y) {
        com.voidclient.ui.render.VoidGlyphs.draw(ctx,
            com.voidclient.ui.render.VoidGlyphs.G.SEARCH, x, y, 1, VoidRender.TEXT_3);
    }

    private void drawNameHighlighted(DrawContext ctx, TextRenderer tr, String name,
                                     int x, int y, int color) {
        if (search.isEmpty()) {
            ctx.drawTextWithShadow(tr, Text.of("\u00a7f" + name), x, y, color);
            return;
        }
        int idx = name.toLowerCase().indexOf(search.toLowerCase());
        if (idx < 0) {
            ctx.drawTextWithShadow(tr, Text.of("\u00a7f" + name), x, y, color);
            return;
        }
        String pre = name.substring(0, idx);
        String mid = name.substring(idx, idx + search.length());
        String post = name.substring(idx + search.length());
        int preW = tr.getWidth(pre), midW = tr.getWidth(mid);
        // M07 — matched substring gets accent @ 20%
        ctx.fill(x + preW, y - 1, x + preW + midW, y + 9,
            VoidRender.withAlpha(VoidRender.ACCENT, 51));
        ctx.drawTextWithShadow(tr, Text.of("\u00a7f" + pre), x, y, color);
        ctx.drawTextWithShadow(tr, Text.of(mid), x + preW, y, color);
        ctx.drawTextWithShadow(tr, Text.of(post), x + preW + midW, y, color);
    }

    /** M04 — status chip crossfades 80ms on change. */
    private void drawChip(DrawContext ctx, TextRenderer tr, Module module,
                          int x, int y, int a, long now) {
        String n = module.getName();
        String cur = chipKey(module);
        String prev = chipPrev.put(n, cur);
        if (prev != null && !prev.equals(cur)) {
            chipOld.put(n, prev);
            chipChangedAt.put(n, now);
        }
        long since = now - chipChangedAt.getOrDefault(n, 0L);
        String label = switch (cur) {
            case "PAUSED" -> "\u00a7e\u23f8 PAUSED";
            case "RUNNING" -> "\u00a7a\u25b6 RUNNING";
            case "DEPS" -> "\u00a7c\u2718 DEPS";
            default -> "\u00a77\u25cb OFF";
        };
        if (since < CHIP_FADE_MS && chipOld.containsKey(n)) {
            String oldLabel = switch (chipOld.get(n)) {
                case "PAUSED" -> "\u00a7e\u23f8 PAUSED";
                case "RUNNING" -> "\u00a7a\u25b6 RUNNING";
                case "DEPS" -> "\u00a7c\u2718 DEPS";
                default -> "\u00a77\u25cb OFF";
            };
            float t = since / (float) CHIP_FADE_MS;
            ctx.drawTextWithShadow(tr, Text.of(oldLabel), x, y,
                VoidRender.withAlpha(VoidRender.TEXT, (int) (a * (1f - t))));
            ctx.drawTextWithShadow(tr, Text.of(label), x, y - Math.round(2f * t),
                VoidRender.withAlpha(VoidRender.TEXT, (int) (a * t)));
        } else {
            ctx.drawTextWithShadow(tr, Text.of(label), x, y,
                VoidRender.withAlpha(VoidRender.TEXT, a));
        }
    }

    private void renderSettingsPanel(DrawContext ctx, Module module, int x, int y, int w,
                                     float step, int a) {
        TextRenderer tr = this.textRenderer;
        // 5.1.0: +1 row for POWER (always) — matches settingsFullExtra.
        int fullH = 8 + (module.getSettings().size() + 1) * 32 + 8 + 6;
        int revH = Math.round(fullH * step);
        if (revH <= 0) return;
        int cut = y + revH;

        VoidRender.chamferPanel(ctx, x, y, w, revH, 4,
            VoidRender.withAlpha(VoidRender.BG, Math.min(255, a + 20)),
            VoidRender.withAlpha(VoidRender.ACCENT_DIM, a));
        if (revH > 14) {
            ctx.drawTextWithShadow(tr, Text.of("\u00a7lSettings"), x + 8, y + 4, VoidRender.ACCENT);
        }

        int sy = y + 18;
        for (ModuleSetting setting : module.getSettings()) {
            if (sy + 16 > cut) break;                          // reveal cut-off
            // T05 — label shifts +1px right when toggle is ON
            int labelShift = (setting.getType() == ModuleSetting.Type.TOGGLE && setting.getToggle()) ? 1 : 0;
            ctx.drawTextWithShadow(tr, Text.of("\u00a7f" + setting.getLabel()), x + 8 + labelShift, sy + 2, VoidRender.TEXT);

            int controlX = x + w - 120;
            int controlW = 110;

            switch (setting.getType()) {
                case TOGGLE -> VoidRender.toggle("mlset:" + setting.getLabel(), ctx, controlX, sy, setting.getToggle());
                case SLIDER -> {
                    boolean active = setting.getId().equals(activeSlider);
                    if (active && savedMouseX >= controlX && savedMouseX <= controlX + controlW) {
                        // live drag: value follows cursor 1:1 (P3 slider v3)
                        float ratio = (savedMouseX - controlX) / (float) controlW;
                        float nv = setting.getSliderMin() + ratio * (setting.getSliderMax() - setting.getSliderMin());
                        nv = Math.round(nv / setting.getSliderStep()) * setting.getSliderStep();
                        moduleFacade.setSlider(module.getName(), setting.getId(), nv);
                    }
                    VoidWidgets.slider("mlset:" + setting.getId(), ctx, tr, controlX, sy, controlW,
                        setting.getSlider(), setting.getSliderMin(), setting.getSliderMax(),
                        setting.getSliderStep(), setting.getDisplayValue(), active);
                }
                case NUMBER -> {
                    VoidRender.chamferPanel(ctx, controlX, sy, 26, 18, 3, VoidRender.SURFACE, VoidRender.LINE);
                    ctx.drawCenteredTextWithShadow(tr, Text.of("\u00a7c-"), controlX + 13, sy + 5, VoidRender.TEXT);
                    ctx.drawCenteredTextWithShadow(tr, Text.of("\u00a7a" + setting.getDisplayValue()),
                        controlX + 55, sy + 5, VoidRender.TEXT);
                    VoidRender.chamferPanel(ctx, controlX + controlW - 26, sy, 26, 18, 3, VoidRender.SURFACE, VoidRender.LINE);
                    ctx.drawCenteredTextWithShadow(tr, Text.of("\u00a7a+"), controlX + controlW - 13, sy + 5, VoidRender.TEXT);
                }
                case DROPDOWN -> {
                    boolean open = setting.getId().equals(openDropdown);
                    String[] opts = setting.getDropdownOptions();
                    VoidWidgets.dropdown("mlset:" + setting.getId(), ctx, tr, controlX, sy,
                        controlW, 18, opts, setting.getDropdownIndex(), open, savedMouseX, savedMouseY);
                }
            }

            if (setting.getDescription() != null && !setting.getDescription().isEmpty()) {
                if (savedMouseX >= x && savedMouseX <= x + 150 && savedMouseY >= sy && savedMouseY <= sy + 16) {
                    VoidRender.drawTooltip(ctx, List.of(setting.getDescription()), savedMouseX + 10, savedMouseY - 15);
                }
            }
            sy += 32;
        }

        // ==================== 5.1.0: THE POWER ROW ====================
        // Every module gets it. 0-5 stepper; writes Module.setPowerLevel +
        // persists via VoidConfig.setModulePowerLevel. Shows the effective
        // (server-capped) level when anti-detection clamps it.
        if (sy + 16 <= cut) {
            int controlX = x + w - 120;
            int controlW = 110;

            ctx.drawTextWithShadow(tr, Text.of("\u00a7f\u00a7lPOWER"),
                x + 8, sy + 2, VoidRender.TEXT);
            int p = module.getPowerLevel();
            int eff = module.getEffectivePowerLevel();
            String pLabel = eff < p ? p + " (" + eff + " capped)" : String.valueOf(p);
            // The power bar: 5 segments, filled up to the effective level.
            for (int i = 0; i < 5; i++) {
                int segX = controlX + 18 + i * 15;
                boolean filled = i < eff;
                boolean isSurge = filled && eff > 3;
                ctx.fill(segX, sy + 3, segX + 12, sy + 15,
                    filled
                        ? VoidRender.withAlpha(isSurge ? VoidRender.ACCENT_HI : VoidRender.ACCENT, 200)
                        : VoidRender.withAlpha(VoidRender.SURFACE_3, 200));
            }
            // Stepper buttons.
            VoidRender.chamferPanel(ctx, controlX - 4, sy, 22, 18, 3, VoidRender.SURFACE, VoidRender.LINE);
            ctx.drawCenteredTextWithShadow(tr, Text.of("\u00a7c-"), controlX + 7, sy + 5, VoidRender.TEXT);
            ctx.drawTextWithShadow(tr, Text.of("\u00a77" + pLabel), controlX - 4 + 30, sy + 5, VoidRender.TEXT_2);
            VoidRender.chamferPanel(ctx, controlX + controlW - 22, sy, 22, 18, 3, VoidRender.SURFACE, VoidRender.LINE);
            ctx.drawCenteredTextWithShadow(tr, Text.of("\u00a7a+"), controlX + controlW - 11, sy + 5, VoidRender.TEXT);

            if (savedMouseX >= x && savedMouseX <= x + w && savedMouseY >= sy && savedMouseY <= sy + 16) {
                VoidRender.drawTooltip(ctx, List.of(
                    "\u00a7fPower level " + p + " (effective " + eff + ")",
                    "\u00a77P1 = base · P3 = 2x · P5 = godlike",
                    "\u00a78/voidfall power " + module.getName().toLowerCase().replace(" ", "_") + " <0-5>"), savedMouseX + 10, savedMouseY - 40);
            }
        }
    }

    private void renderBtn(DrawContext ctx, int x, int y, int w, String text) {
        boolean hover = savedMouseX >= x && savedMouseX <= x + w && savedMouseY >= y && savedMouseY <= y + 25;
        int bg = hover ? VoidRender.SURFACE_2 : VoidRender.SURFACE;
        VoidRender.chamferPanel(ctx, x, y, w, 25, 5, bg, hover ? VoidRender.ACCENT_DIM : VoidRender.LINE);
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.of(text), x + w / 2, y + 8, VoidRender.TEXT);
    }

    // ==================== input ====================

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (chr >= 32 && chr < 127) {
            search += chr;
            armCascade();
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            armCascade();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) {
            search = "";
            armCascade();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            long now = System.currentTimeMillis();
            int btnY = this.height - 40;
            int centerX = this.width / 2;

            if (mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                close(); client.setScreen(new ModulesUI()); return true;
            }
            if (mouseX >= centerX - 50 && mouseX <= centerX + 50 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                for (Module m : modules) {
                    if (!m.isEnabled()) { moduleFacade.enable(m.getName()); markEnabled(m, now); }
                }
                return true;
            }
            if (mouseX >= centerX + 60 && mouseX <= centerX + 160 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                for (Module m : modules) {
                    if (m.isEnabled()) { moduleFacade.disable(m.getName()); markDisabled(m, now); }
                }
                return true;
            }

            // expanded settings panel interactions — 5.1.0: every module has one
            if (expandedModuleIndex >= 0 && expandedModuleIndex < modules.size()) {
                Module em = modules.get(expandedModuleIndex);
                if (canExpand(em) && handleSettingsClick(em, mouseX, mouseY)) return true;
            }

            // cards
            if (hoveredModule >= 0 && hoveredModule < modules.size()) {
                Module module = modules.get(hoveredModule);
                int cardY = rowY(hoveredModule, now);

                // gear — M11/M12 expand toggle (every module, 5.1.0)
                if (canExpand(module)
                    && mouseX >= 30 + cardWidth - 90 && mouseX <= 30 + cardWidth - 70
                    && mouseY >= cardY + 8 && mouseY <= cardY + 24) {
                    SoundManager.getInstance().playClick();
                    toggleExpand(hoveredModule);
                    return true;
                }

                // toggle area or anywhere on card = toggle — T07: block when deps unmet
                int toggleX = 30 + cardWidth - 55;
                if ((mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= cardY && mouseY <= cardY + cardHeight)
                    || (mouseX >= 30 && mouseX <= 30 + cardWidth && mouseY >= cardY && mouseY <= cardY + cardHeight)) {
                    if (module.hasDependencies() && !module.areDependenciesMet() && !module.isEnabled()) {
                        com.voidclient.notification.NotificationManager.getInstance().warning(module.getFailedDependencyDesc());
                        return true;
                    }
                    SoundManager.getInstance().playClick();
                    moduleFacade.toggle(module.getName());
                    if (module.isEnabled()) {
                        markEnabled(module, now);
                        SoundManager.getInstance().playToggleOn();
                    } else {
                        markDisabled(module, now);
                        SoundManager.getInstance().playToggleOff();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void toggleExpand(int idx) {
        long now = System.currentTimeMillis();
        if (idx == expandedModuleIndex) {                  // M12 collapse
            collapseIdx = idx;
            expandedModuleIndex = -1;
        } else {
            if (expandedModuleIndex >= 0) collapseIdx = expandedModuleIndex;
            expandedModuleIndex = idx;                     // M11 unfold
        }
        expandAt = now;
    }

    private boolean handleSettingsClick(Module module, double mouseX, double mouseY) {
        int panelY = rowY(expandedModuleIndex, System.currentTimeMillis()) + cardHeight + 4;
        int panelX = 35;
        int panelW = cardWidth - 10;
        float step = expandStep(expandedModuleIndex, System.currentTimeMillis());
        // 5.1.0: +1 POWER row in the height (matches renderSettingsPanel).
        int cut = panelY + Math.round((8 + (module.getSettings().size() + 1) * 32 + 8 + 6) * step);
        int sy = panelY + 18;

        for (ModuleSetting setting : module.getSettings()) {
            if (sy + 16 > cut) break;
            int controlX = panelX + panelW - 120;
            int controlW = 110;

            switch (setting.getType()) {
                case TOGGLE -> {
                    if (mouseX >= controlX && mouseX <= controlX + 40 && mouseY >= sy && mouseY <= sy + 20) {
                        SoundManager.getInstance().playToggle();
                        moduleFacade.incrementSetting(module.getName(), setting.getId(), 1);
                        return true;
                    }
                }
                case SLIDER -> {
                    if (mouseX >= controlX && mouseX <= controlX + controlW && mouseY >= sy - 2 && mouseY <= sy + 18) {
                        // begin drag — live value updates happen in render while active
                        activeSlider = setting.getId();
                        float ratio = (float) Math.max(0, Math.min(1, (mouseX - controlX) / controlW));
                        float newValue = setting.getSliderMin() + ratio * (setting.getSliderMax() - setting.getSliderMin());
                        newValue = Math.round(newValue / setting.getSliderStep()) * setting.getSliderStep();
                        moduleFacade.setSlider(module.getName(), setting.getId(), newValue);
                        SoundManager.getInstance().playClick();
                        return true;
                    }
                }
                case NUMBER -> {
                    if (mouseX >= controlX && mouseX <= controlX + 26 && mouseY >= sy && mouseY <= sy + 18) {
                        SoundManager.getInstance().playClick();
                        moduleFacade.incrementSetting(module.getName(), setting.getId(), -1);
                        return true;
                    }
                    if (mouseX >= controlX + controlW - 26 && mouseX <= controlX + controlW && mouseY >= sy && mouseY <= sy + 18) {
                        SoundManager.getInstance().playClick();
                        moduleFacade.incrementSetting(module.getName(), setting.getId(), 1);
                        return true;
                    }
                }
                case DROPDOWN -> {
                    boolean open = setting.getId().equals(openDropdown);
                    if (open) {
                        // option rows below the control
                        int rowH = 13;
                        int oy = sy + 18 + 4;
                        String[] opts = setting.getDropdownOptions();
                        for (int i = 0; i < opts.length; i++) {
                            if (mouseX >= controlX && mouseX <= controlX + controlW
                                && mouseY >= oy && mouseY <= oy + rowH) {
                                moduleFacade.selectDropdown(module.getName(), setting.getId(), i);
                                openDropdown = null;
                                SoundManager.getInstance().playClick();
                                return true;
                            }
                            oy += rowH;
                        }
                        openDropdown = null;   // clicked away — sink closed
                        return true;
                    }
                    if (mouseX >= controlX && mouseX <= controlX + controlW && mouseY >= sy && mouseY <= sy + 18) {
                        openDropdown = setting.getId();
                        SoundManager.getInstance().playClick();
                        return true;
                    }
                }
            }
            sy += 32;
        }

        // ==================== 5.1.0: POWER stepper clicks ====================
        if (sy + 16 <= cut) {
            int controlX = panelX + panelW - 120;
            int controlW = 110;
            // Minus button (left of the power bar).
            if (mouseX >= controlX - 4 && mouseX <= controlX - 4 + 22 && mouseY >= sy && mouseY <= sy + 18) {
                setPower(module, module.getPowerLevel() - 1);
                SoundManager.getInstance().playClick();
                return true;
            }
            // Plus button.
            if (mouseX >= controlX + controlW - 22 && mouseX <= controlX + controlW && mouseY >= sy && mouseY <= sy + 18) {
                setPower(module, module.getPowerLevel() + 1);
                SoundManager.getInstance().playClick();
                return true;
            }
            // Clicking a segment jumps straight to that power level.
            for (int i = 0; i < 5; i++) {
                int segX = controlX + 18 + i * 15;
                if (mouseX >= segX && mouseX <= segX + 12 && mouseY >= sy && mouseY <= sy + 15) {
                    setPower(module, i + 1);
                    SoundManager.getInstance().playClick();
                    return true;
                }
            }
        }
        return false;
    }

    /** 5.1.0: set + persist a module's power level (0-5). */
    private void setPower(Module module, int level) {
        int clamped = Math.max(0, Math.min(5, level));
        module.setPowerLevel(clamped);
        try {
            com.voidclient.config.VoidConfig.getInstance()
                .setModulePowerLevel(module.getName(), clamped);
        } catch (Throwable ignored) {}
        // 6.0.0: the power-dial soundscape — a rising tick per level,
        // the godlike triad when you pin it at 5.
        if (clamped >= 5) {
            SoundManager.getInstance().playGodlike();
        } else {
            SoundManager.getInstance().playPowerChange(clamped);
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && activeSlider != null) {
            activeSlider = null;   // slider v3: knob snaps home via spring
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget -= (int) (verticalAmount * 40);
        scrollVel -= (float) verticalAmount * 3.2f;        // SV01 fling kick
        scrollTarget = Math.max(0, scrollTarget);
        lastScrollAt = System.currentTimeMillis();         // M10 active state
        return true;
    }

    @Override
    public boolean shouldPause() { return false; }
}
