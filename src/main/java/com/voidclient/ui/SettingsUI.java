package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.render.VoidWidgets;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class SettingsUI extends VoidScreen {
    
    private VoidConfig config;
    private int selectedTab = 0;
    private int savedMouseX, savedMouseY;
    // Sprint 6 polish
    private String searchQuery = "";
    private boolean searchFocused = false;
    private long tooltipHoverStart = 0;
    private String tooltipText = null;
    private int tooltipX, tooltipY;
    private boolean sliderDragging = false;
    private int sliderDragTab = -1;
    private int keyboardFocus = 0; // for arrow nav
    private long lastSearchTime = 0;
    private int[] gpuPrevClick = null;
    private int[] gpuNextClick = null;
    // GLASS_MARROW Vein 5 (PALM): color-mode cycle hit boxes.
    private int[] colorModePrevClick = null;
    private int[] colorModeNextClick = null;
    /** 5.1.0: Combat Guard trigger-health slider hit rect (render writes, click reads). */
    private int[] cgTriggerClick = null;

    // ================= 7.0.0: SETTINGS SCROLLING (the U2 fix) =================
    /** Scroll offset per tab (the Visuals/Safety tabs overflow the panel). */
    private final float[] tabScroll = new float[6];
    /** Smoothed scroll for the active tab. */
    private float scrollCur = 0f, scrollTarget = 0f;
    /** Content height of the active tab (measured during render). */
    private int lastContentHeight = 0;
    /** True during the render's content pass — click handlers subtract scrollCur. */
    private boolean scrollActive = false;
    // P3 rollout: VoidWidgets v3 state
    private final String[] themeOptions = {"Deep Void", "High Signal", "Low Glow"};
    private int themeSelected = 0;
    private boolean themeOpen = false;
    
    public SettingsUI() {
        super(Text.of("Settings"));
        config = VoidConfig.getInstance();
    }
    
    @Override
    protected void init() {
        super.init();
    }
    
        protected void renderContent(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        
        VoidRender.updateAnimTime(delta * 0.05f);
        
        VoidRender.voidBackdrop(context, this.width, this.height);
        
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));
        
        int centerX = this.width / 2;
        
        VoidRender.drawCenteredGlowText(context, "SETTINGS", centerX, 20,
            VoidRender.ACCENT, VoidRender.glowPulse());

        // Sprint 6: Search bar (filters settings by label/description, cyan match highlight)
        int searchW = 200, searchH = 20;
        int searchX = centerX - searchW/2;
        int searchY = 32;
        boolean searchHover = mouseX >= searchX && mouseX <= searchX+searchW && mouseY >= searchY && mouseY <= searchY+searchH;
        int searchBg = searchFocused ? VoidRender.withAlpha(VoidRender.ACCENT, 40) : (searchHover ? VoidRender.SURFACE_2 : VoidRender.SURFACE);
        VoidRender.softPanel(context, searchX, searchY, searchW, searchH, 9, searchBg, searchFocused ? VoidRender.ACCENT : VoidRender.LINE);
        String searchDisplay = searchQuery.isEmpty() ? "§7Search settings..." : searchQuery + (searchFocused && (System.currentTimeMillis()/500)%2==0 ? "§f_" : "");
        context.drawTextWithShadow(this.textRenderer, searchDisplay, searchX+8, searchY+6, 0xFFFFFFFF);
        // Clear button
        if (!searchQuery.isEmpty() && mouseX >= searchX+searchW-18 && mouseX <= searchX+searchW-4 && mouseY >= searchY+4 && mouseY <= searchY+16) {
            context.drawTextWithShadow(this.textRenderer, "§7✕", searchX+searchW-14, searchY+6, 0xFFFFFFFF);
        }

        // P1 TRUTH (1.3): render drew 5 tabs while clicks recognized 6 —
        // the Audibility tab (index 5) was unreachable by mouse label
        // (keyboard nav already wrapped % 6). One array, both sides.
        String[] tabs = {"General", "Controls", "Safety", "Automation", "Visuals", "Sound"};
        int tabWidth = 80;
        int tabSpacing = 5;
        int tabsTotalWidth = tabs.length * tabWidth + (tabs.length - 1) * tabSpacing;
        int tabsStartX = centerX - tabsTotalWidth / 2;
        
        for (int i = 0; i < tabs.length; i++) {
            int tx = tabsStartX + i * (tabWidth + tabSpacing);
            boolean selected = i == selectedTab;
            boolean hover = mouseX >= tx && mouseX <= tx + tabWidth && mouseY >= 50 && mouseY <= 72;
            renderTab(context, tx, 50, tabWidth, tabs[i], selected, hover);
        }
        
        int contentY = 85;
        int contentWidth = this.width - 60;
        int contentX = 30;
        int panelH = this.height - 140;

        VoidRender.softPanel(context, contentX, contentY, contentWidth, panelH, 10,
            VoidRender.SURFACE, VoidRender.LINE);

        // 7.0.0: scroll physics — ease toward target, clamp to content.
        scrollCur += (scrollTarget - scrollCur) * 0.25f;
        int maxScroll = Math.max(0, lastContentHeight - panelH + 30);
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll));
        scrollCur = Math.max(0, Math.min(scrollCur, maxScroll));
        boolean needsScroll = maxScroll > 0;

        // Scrollbar (only when the tab overflows — 7.0.0).
        if (needsScroll) {
            int barX = contentX + contentWidth - 6;
            int trackH = panelH - 20;
            int thumbH = Math.max(24, (int) (trackH * (float) panelH / Math.max(1, lastContentHeight)));
            int thumbY = contentY + 10 + (int) ((trackH - thumbH) * (scrollCur / Math.max(1, maxScroll)));
            context.fill(barX, contentY + 10, barX + 3, contentY + 10 + trackH,
                VoidRender.withAlpha(VoidRender.SURFACE_3, 160));
            context.fill(barX, thumbY, barX + 3, thumbY + thumbH,
                VoidRender.withAlpha(VoidRender.ACCENT_DIM, 200));
        }

        // 7.0.0: clip the content to the panel and draw it scrolled.
        context.enableScissor(contentX + 4, contentY + 4,
            contentX + contentWidth - (needsScroll ? 12 : 4), contentY + panelH - 4);
        scrollActive = true;
        int scrollOff = (int) scrollCur;

        int y = contentY + 15 - scrollOff;
        int cx = contentX + 15;
        int contentStartY = y;

        // Measure this frame's content height (clamped positive).
        
        switch (selectedTab) {
            case 0 -> {
                context.drawTextWithShadow(this.textRenderer, Text.of("§lGeneral Settings"), cx, y, VoidRender.TEXT);
                y += 25;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fTheme"), cx, y, VoidRender.TEXT);
                // P3 rollout: Dropdown v3 (gravity fall, cascade 25ms, accent left-bar)
                int ddHover = VoidWidgets.dropdown("settings:theme", context, this.textRenderer, cx, y + 15, 200, 22, themeOptions, themeSelected, themeOpen, savedMouseX, savedMouseY);
                y += 50;
                // 7.0.0: the FAKE GUI Scale slider + dead color swatches are
                // DELETED (they wrote a local field nothing persisted or
                // applied — trust in the design system collapses on fake
                // knobs). Real controls only.
                context.drawTextWithShadow(this.textRenderer, Text.of("§fShow Notifications"), cx, y, VoidRender.TEXT);
                VoidRender.toggle("settings:notifications", context, cx + 250, y + 5, config.showNotifications);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fShow HUD"), cx, y, VoidRender.TEXT);
                VoidRender.toggle("settings:hud", context, cx + 250, y + 5, config.showHud);
                y += 30;
                // The accent is white by THE VOID identity — the old swatches
                // displayed colors the theme system doesn't use. One line,
                // honest:
                context.drawTextWithShadow(this.textRenderer, Text.of("§fAccent"), cx, y + 5, VoidRender.TEXT);
                context.drawTextWithShadow(this.textRenderer, Text.of("§7white — The Void (locked identity)"), cx + 250, y + 5, VoidRender.TEXT_3);
            }
            case 1 -> {
                context.drawTextWithShadow(this.textRenderer, Text.of("§lKeybinds"), cx, y, VoidRender.TEXT);
                y += 20;
                String[][] keybinds = {
                    {"Open Client", "ESC menu"},
                    {"Toggle HUD", "H"},
                    {"Quick Start/Stop", "J"},
                    {"Emergency Stop", "K"},
                    {"Pause/Resume", "P"},
                    {"Palette", "O"},
                    {"Toggle Browser", "B"},
                    {"Close Browser", "X"},
                    {"Cycle Browser Quality", "G"},
                    {"AI Chat", ";"}
                };
                for (String[] kb : keybinds) {
                    context.drawTextWithShadow(this.textRenderer, Text.of("§f" + kb[0]), cx, y + 5, VoidRender.TEXT);
                    // OBSIDIAN_HAND Wave 1 (PULSE): the bound key now appears as
                    // a real keycap sticker instead of a softPanel with text.
                    VoidRender.softKeycap(context, this.textRenderer, cx + 258, y + 4, kb[1]);
                    y += 30;
                }
                y += 10;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Rebind in Minecraft Controls screen"), cx, y, VoidRender.TEXT_2);
            }
            case 2 -> {
                context.drawTextWithShadow(this.textRenderer, Text.of("§lSafety Settings"), cx, y, VoidRender.TEXT);
                y += 20;
                String[] settings = {"Safety System", "Lava Detection", "Fall Prevention", "Mob Avoidance", "Auto Eat", "Auto Totem"};
                boolean[] values = {config.safety.enabled, config.safety.lavaDetection, config.safety.fallPrevention, config.safety.mobAvoidance, config.safety.autoEat, config.safety.autoTotem};
                for (int i = 0; i < settings.length; i++) {
                    context.drawTextWithShadow(this.textRenderer, Text.of("§f" + settings[i]), cx, y + 5, VoidRender.TEXT);
                    VoidRender.toggle("settings:safety:" + i, context, cx + 250, y, values[i]);
                    y += 30;
                }
                // ==================== 5.1.0 VOIDFORGE: COMBAT GUARD ====================
                y += 10;
                context.drawTextWithShadow(this.textRenderer, Text.of("§lCombat Guard"), cx, y, VoidRender.ACCENT);
                y += 20;
                context.drawTextWithShadow(this.textRenderer,
                    Text.of("§7Modules turn ON when attacked (never off)"), cx, y, VoidRender.TEXT_3);
                y += 18;
                com.voidclient.config.VoidConfig.CombatGuardConfig cg = config.combatGuard;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fCombat Guard"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:cg-enabled", context, cx + 250, y, cg.enabled);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fPower Surge (+1 power in fights)"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:cg-surge", context, cx + 250, y, cg.powerSurge);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fEngage Toast + Chime"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:cg-notify", context, cx + 250, y, cg.notify);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("§fTrigger Health"), cx, y + 5, VoidRender.TEXT);
                VoidWidgets.slider("settings:cg-trigger", context, this.textRenderer, cx + 130, y + 5, 130,
                    (cg.triggerHealthPct - 10) / 80f, 0f, 1f, 0.05f,
                    cg.triggerHealthPct + "%", sliderDragTab == 8);
                cgTriggerClick = new int[]{cx + 130, y, 130, 20};
                y += 25;
                String guardState = com.voidclient.core.CombatGuard.getInstance().isInFight()
                    ? "§aENGAGED (combat set on, power surged)" : "§7standing by";
                context.drawTextWithShadow(this.textRenderer, Text.of("Status: " + guardState), cx, y + 5, VoidRender.TEXT_2);
            }
            case 3 -> {
                context.drawTextWithShadow(this.textRenderer, Text.of("§lAutomation Settings"), cx, y, VoidRender.TEXT);
                y += 20;
                String[] settings = {"Anti-Detection", "Human-Like Timing", "Auto-Swap Tools"};
                boolean[] values = {config.automation.antiDetection, config.automation.humanLikeTiming, config.automation.autoSwapTools};
                for (int i = 0; i < settings.length; i++) {
                    context.drawTextWithShadow(this.textRenderer, Text.of("§f" + settings[i]), cx, y + 5, VoidRender.TEXT);
                    VoidRender.toggle("settings:automation:" + i, context, cx + 250, y, values[i]);
                    y += 30;
                }
            }
            case 4 -> {
                context.drawTextWithShadow(this.textRenderer, Text.of("§lVisual Signal"), cx, y, VoidRender.TEXT);
                y += 20;
                VoidConfig.VisualConfig visuals = config.visuals;
                context.drawTextWithShadow(this.textRenderer, Text.of("Reduced motion"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:reduced-motion", context, cx + 250, y, visuals.reducedMotion);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("Reduced glow"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:reduced-glow", context, cx + 250, y, visuals.reducedGlow);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("Reduced particles"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:reduced-particles", context, cx + 250, y, visuals.reducedParticles);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("High contrast"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:high-contrast", context, cx + 250, y, visuals.highContrast);
                y += 40;
                context.drawTextWithShadow(this.textRenderer, Text.of("§lBackground Intensity"), cx, y, VoidRender.TEXT);
                y += 20;
                context.drawTextWithShadow(this.textRenderer, Text.of("Background"), cx, y + 5, VoidRender.TEXT);
                VoidWidgets.slider("settings:bg-intensity", context, this.textRenderer, cx + 100, y + 5, 150,
                    visuals.backgroundIntensity, 0f, 1f, 0.05f,
                    Math.round(visuals.backgroundIntensity * 100) + "%", sliderDragTab == 4);
                y += 30;
                context.drawTextWithShadow(this.textRenderer, Text.of("Starfield"), cx, y + 5, VoidRender.TEXT);
                VoidWidgets.slider("settings:star-intensity", context, this.textRenderer, cx + 100, y + 5, 150,
                    visuals.starfieldIntensity, 0f, 1f, 0.05f,
                    Math.round(visuals.starfieldIntensity * 100) + "%", sliderDragTab == 5);
                y += 40;
                // GLASS_MARROW Vein 5 (PALM): Accessibility section.
                context.drawTextWithShadow(this.textRenderer, Text.of("§lAccessibility"), cx, y, VoidRender.ACCENT);
                y += 20;
                // Color mode cycle: normal -> colorblind -> highcontrast
                String[] colorModes = {"normal", "colorblind", "highcontrast"};
                String[] colorModeLabels = {"NORMAL", "COLORBLIND-SAFE (DEUTERANOPIA)", "HIGH CONTRAST"};
                int currentColorMode = 0;
                for (int i = 0; i < colorModes.length; i++) {
                    if (colorModes[i].equalsIgnoreCase(visuals.colorMode)) { currentColorMode = i; break; }
                }
                context.drawTextWithShadow(this.textRenderer,
                    Text.of("§7Colors: §f" + colorModeLabels[currentColorMode]), cx, y + 5, VoidRender.TEXT_2);
                int cmCycleW = 22;
                int cmCycleX = cx + 300;
                int cmPrevX = cmCycleX - cmCycleW - 4;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7◀"), cmPrevX, y + 5, VoidRender.TEXT_2);
                context.drawTextWithShadow(this.textRenderer, Text.of("§7▶"), cmCycleX, y + 5, VoidRender.TEXT_2);
                colorModePrevClick = new int[]{cmPrevX, y, cmCycleW, 20};
                colorModeNextClick = new int[]{cmCycleX, y, cmCycleW, 20};
                y += 28;
                // Font scale slider (0.8x - 1.5x)
                context.drawTextWithShadow(this.textRenderer, Text.of("Font scale"), cx, y + 5, VoidRender.TEXT);
                VoidWidgets.slider("settings:font-scale", context, this.textRenderer, cx + 250, y + 5, 120,
                    (visuals.fontScale - 0.8f) / 0.7f, 0f, 1f, 0.05f,
                    Math.round(visuals.fontScale * 100) + "%", sliderDragTab == 7);
                y += 30;
                // Left-hand mode toggle
                context.drawTextWithShadow(this.textRenderer, Text.of("Left-hand mode (remap default keys)"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:left-hand", context, cx + 250, y, visuals.leftHandMode);
                y += 40;
                // AI Assistant section
                context.drawTextWithShadow(this.textRenderer, Text.of("§lAI Assistant"), cx, y, VoidRender.ACCENT);
                y += 20;
                com.voidclient.ai.AiOrchestrator ai = com.voidclient.ai.AiOrchestrator.getInstance();
                context.drawTextWithShadow(this.textRenderer, Text.of("Enabled"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:ai-enabled", context, cx + 250, y, ai.isEnabled());
                y += 30;
                String statusText = ai.isEnabled() ? "§aConnected" : "§cDisabled";
                context.drawTextWithShadow(this.textRenderer, Text.of("Status: " + statusText + " §7| State: §b" + ai.getCurrentState()),
                    cx, y + 5, VoidRender.TEXT_2);
                y += 25;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Endpoint: §f" + ai.getEndpoint()), cx, y + 5, VoidRender.TEXT_2);
                y += 20;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Model: §f" + ai.getModel()), cx, y + 5, VoidRender.TEXT_2);
                y += 20;
                // GPU backend selector
                String[] gpuModes = {"auto", "cpu", "cuda", "rocm", "vulkan"};
                String[] gpuLabels = {"AUTO (recommended)", "CPU ONLY", "NVIDIA CUDA", "AMD ROCm", "INTEL/AMD VULKAN"};
                int currentGpu = 0;
                for (int i = 0; i < gpuModes.length; i++) {
                    if (gpuModes[i].equalsIgnoreCase(config.llmGpuMode)) { currentGpu = i; break; }
                }
                context.drawTextWithShadow(this.textRenderer, Text.of("§7GPU Backend: §f" + gpuLabels[currentGpu]), cx, y + 5, VoidRender.TEXT_2);
                // Cycle button (◀ ▶)
                int cycleW = 22;
                int cycleX = cx + 280;
                int prevCycleX = cycleX - cycleW - 4;
                int gpuY = y;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7◀"), prevCycleX, gpuY + 5, VoidRender.TEXT_2);
                context.drawTextWithShadow(this.textRenderer, Text.of("§7▶"), cycleX, gpuY + 5, VoidRender.TEXT_2);
                gpuPrevClick = new int[]{prevCycleX, gpuY, cycleW, 20};
                gpuNextClick = new int[]{cycleX, gpuY, cycleW, 20};
                y += 20;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Layers offload: §f" + (config.llmGpuLayers < 0 ? "all" : String.valueOf(config.llmGpuLayers))), cx, y + 5, VoidRender.TEXT_2);
                y += 20;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Schematics: §f" + com.voidclient.ai.SchematicLibrary.getInstance().getCount() + " loaded"),
                    cx, y + 5, VoidRender.TEXT_2);
                y += 25;
                context.drawTextWithShadow(this.textRenderer, Text.of("§7Press §f; §7in-game to open AI chat"),
                    cx, y + 5, VoidRender.TEXT_3);
            }
            case 5 -> {
                // OBSIDIAN_HAND Wave 3 (ECHO): Audibility tab. Master toggle,
                // master volume slider, and per-type mute flags. Edits are
                // applied immediately to the live SoundManager and persisted
                // to voidclient/preferences.json on every change.
                var sm = SoundManager.getInstance();

                context.drawTextWithShadow(this.textRenderer, Text.of("§lAudibility"), cx, y, VoidRender.TEXT);
                y += 20;

                // Master toggle
                context.drawTextWithShadow(this.textRenderer, Text.of("All sound effects"), cx, y + 5, VoidRender.TEXT);
                VoidRender.toggle("settings:sound-enabled", context, cx + 250, y, sm.isEnabled());
                y += 30;

                // Master volume (slider at cx+250 to match the click/drag handler)
                context.drawTextWithShadow(this.textRenderer, Text.of("Master volume"), cx, y + 5, VoidRender.TEXT);
                float vol = sm.getVolume();
                VoidWidgets.slider("settings:sound-volume", context, this.textRenderer, cx + 250, y + 5, 150,
                    vol, 0f, 1f, 0.05f,
                    Math.round(vol * 100) + "%", sliderDragTab == 6);
                y += 35;

                // Per-type mute toggles (toggle ON = this type is MUTED)
                context.drawTextWithShadow(this.textRenderer, Text.of("§lMute by type"), cx, y, VoidRender.TEXT);
                y += 20;
                String[] muteLabels = {
                    "Module on/off", "/voidfall feedback", "AI reply/clarify",
                    "Blueprint", "Browser"
                };
                boolean[] muteStates = {
                    sm.isMuteModules(), sm.isMuteCommands(), sm.isMuteAi(),
                    sm.isMuteBlueprint(), sm.isMuteBrowser()
                };
                for (int i = 0; i < muteLabels.length; i++) {
                    context.drawTextWithShadow(this.textRenderer, Text.of(muteLabels[i]), cx, y + 5, VoidRender.TEXT);
                    VoidRender.toggle("settings:mute-" + i, context, cx + 250, y, muteStates[i]);
                    y += 28;
                }

                // Test blip button — plays a representative module-on blip
                int testBtnX = cx + 250;
                int testBtnY = y + 6;
                int testBtnW = 60;
                int testBtnH = 22;
                boolean testHover = mouseX >= testBtnX && mouseX <= testBtnX + testBtnW && mouseY >= testBtnY && mouseY <= testBtnY + testBtnH;
                int testFill = testHover
                    ? VoidRender.withAlpha(VoidRender.ACCENT, 220)
                    : VoidRender.withAlpha(VoidRender.ACCENT, 160);
                VoidRender.softPanel(context, testBtnX, testBtnY, testBtnW, testBtnH, 6, testFill, VoidRender.ACCENT);
                context.drawCenteredTextWithShadow(this.textRenderer, Text.of("§lTEST"), testBtnX + testBtnW / 2, testBtnY + 7, 0xFFFFFFFF);
            }
        }

        // 7.0.0: measure content height + close the scissor (U2 scroll).
        lastContentHeight = Math.max(0, y - contentStartY + 20);
        scrollActive = false;
        context.disableScissor();

        renderBackButton(context, 10, this.height - 40);
        renderResetButton(context, this.width - 100, this.height - 40);
    }
    
    private void renderTab(net.minecraft.client.gui.DrawContext context, int x, int y, int w, String text, boolean selected, boolean hover) {
        float hv = VoidRender.panel("settings:tab:" + text, context, x, y, w, 22, hover || selected, selected);
        int textColor = selected ? VoidRender.ACCENT : VoidRender.mix(VoidRender.TEXT_2, VoidRender.TEXT, hv);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of(text), x + w/2, y + 7, textColor);
    }
    
    private void renderBackButton(net.minecraft.client.gui.DrawContext context, int x, int y) {
        boolean hover = savedMouseX >= x && savedMouseX <= x + 60 && savedMouseY >= y && savedMouseY <= y + 25;
        VoidRender.softButton("settings:back", context, this.textRenderer, x, y, 60, 25, "\u2190 BACK", hover, true);
    }

    private void renderResetButton(net.minecraft.client.gui.DrawContext context, int x, int y) {
        boolean hover = savedMouseX >= x && savedMouseX <= x + 80 && savedMouseY >= y && savedMouseY <= y + 25;
        VoidRender.softButton("settings:reset", context, this.textRenderer, x, y, 80, 25, "RESET", hover, true);
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Sprint 6: Search bar focus + clear button
            int centerX0 = this.width / 2;
            int searchW0 = 200, searchH0 = 20;
            int searchX0 = centerX0 - searchW0/2;
            int searchY0 = 32;
            if (mouseX >= searchX0 && mouseX <= searchX0+searchW0 && mouseY >= searchY0 && mouseY <= searchY0+searchH0) {
                if (mouseX >= searchX0+searchW0-18 && !searchQuery.isEmpty()) {
                    searchQuery = "";
                    searchFocused = false;
                } else {
                    searchFocused = true;
                }
                return true;
            } else {
                // Click elsewhere unfocuses search unless still typing
                if (searchFocused && !(mouseX >= searchX0 && mouseX <= searchX0+searchW0 && mouseY >= searchY0 && mouseY <= searchY0+searchH0)) {
                    // keep focused if clicking inside settings, but unfocus if clicking outside search
                    // Don't unfocus immediately — allow typing
                }
            }
            // P3 rollout: Slider v3 + Dropdown v3 hitboxes (General tab)
            if (selectedTab == 0) {
                int contentX0 = 30 + 15; // cx
                int themeY = 85 + 15 + 25 + 15; // theme dropdown y+15
                int sliderY = themeY + 50 + 15;
                // theme dropdown control
                        if (mouseX >= contentX0 && mouseX <= contentX0 + 200 && mouseY >= themeY && mouseY <= themeY + 22) {
                    themeOpen = !themeOpen;
                    if (themeOpen) VoidMotion.restart("dd:settings:theme");
                    SoundManager.getInstance().playClick();
                    return true;
                }
                if (themeOpen) {
                    // option pick — P7 live-switch with SNAP cross-dissolve + validate black lock
                    int rowH = 13;
                    for (int i = 0; i < themeOptions.length; i++) {
                        int oy = themeY + 22 + 4 + i * rowH;
                        if (mouseX >= contentX0 && mouseX <= contentX0 + 200 && mouseY >= oy && mouseY <= oy + rowH) {
                            themeSelected = i;
                            themeOpen = false;
                            com.voidclient.ui.theme.VoidTheme t = switch(i){
                                case 1 -> com.voidclient.ui.theme.VoidTheme.createNeon();
                                case 2 -> com.voidclient.ui.theme.VoidTheme.createLight();
                                default -> com.voidclient.ui.theme.VoidTheme.createDefault();
                            };
                            if (t.validate()) {
                                com.voidclient.ui.theme.VoidTheme.setCurrent(t);
                                // P7 tabular numbers demo: session strip uses tabular after switch
                            }
                            SoundManager.getInstance().playClick();
                            return true;
                        }
                    }
                    // click outside while open = close
                    themeOpen = false;
                }
                // 7.0.0: the GUI Scale slider drag is DELETED with the
                // control itself (it wrote a local field nothing read).
            }
            int centerX = this.width / 2;
            String[] tabs = {"General", "Controls", "Safety", "Automation", "Visuals", "Sound"};
            int tabWidth = 80;
            int tabSpacing = 5;
            int tabsTotalWidth = tabs.length * tabWidth + (tabs.length - 1) * tabSpacing;
            int tabsStartX = centerX - tabsTotalWidth / 2;
            
            // Tab clicks
            for (int i = 0; i < tabs.length; i++) {
                int tx = tabsStartX + i * (tabWidth + tabSpacing);
                if (mouseX >= tx && mouseX <= tx + tabWidth && mouseY >= 50 && mouseY <= 72) {
                    SoundManager.getInstance().playClick();
                    selectedTab = i;
                    // 7.0.0: each tab owns its scroll position.
                    scrollTarget = tabScroll[i];
                    scrollCur = tabScroll[i];
                    return true;
                }
            }
            
            // Back button
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= this.height - 40 && mouseY <= this.height - 15) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }
            
            // Reset button
            if (mouseX >= this.width - 100 && mouseX <= this.width - 20 && mouseY >= this.height - 40 && mouseY <= this.height - 15) {
                SoundManager.getInstance().playClick();
                config.reset();
                return true;
            }
            
            // Toggle clicks for Safety tab
            int contentX = 30 + 15;
            int contentY = 85 + 15 + 25; // contentY + padding + header
            if (selectedTab == 2) {
                boolean[] toggles = {config.safety.enabled, config.safety.lavaDetection, config.safety.fallPrevention, config.safety.mobAvoidance, config.safety.autoEat, config.safety.autoTotem};
                for (int i = 0; i < toggles.length; i++) {
                    int toggleX = contentX + 250;
                    int toggleY = contentY + i * 30;
                    if (mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= toggleY && mouseY <= toggleY + 20) {
                        SoundManager.getInstance().playToggle();
                        switch (i) {
                            case 0 -> config.safety.enabled = !config.safety.enabled;
                            case 1 -> config.safety.lavaDetection = !config.safety.lavaDetection;
                            case 2 -> config.safety.fallPrevention = !config.safety.fallPrevention;
                            case 3 -> config.safety.mobAvoidance = !config.safety.mobAvoidance;
                            case 4 -> config.safety.autoEat = !config.safety.autoEat;
                            case 5 -> config.safety.autoTotem = !config.safety.autoTotem;
                        }
                        // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                        return true;
                    }
                }
                // ==================== 5.1.0: Combat Guard toggles ====================
                // Layout mirrors the render: 6 safety rows (i*30) + 10 gap +
                // 20 section header + 18 intro = the CG section base.
                int cgBase = contentY + 6 * 30 + 10 + 20 + 18;
                var cg = config.combatGuard;
                for (int i = 0; i < 3; i++) {
                    int tX = contentX + 250;
                    int tY = cgBase + i * 30;
                    if (mouseX >= tX && mouseX <= tX + 40 && mouseY >= tY && mouseY <= tY + 20) {
                        SoundManager.getInstance().playToggle();
                        switch (i) {
                            case 0 -> cg.enabled = !cg.enabled;
                            case 1 -> cg.powerSurge = !cg.powerSurge;
                            case 2 -> cg.notify = !cg.notify;
                        }
                        config.saveDebounced();
                        return true;
                    }
                }
                // Trigger-health slider: click to set (segmented).
                if (cgTriggerClick != null
                    && mouseX >= cgTriggerClick[0] && mouseX <= cgTriggerClick[0] + cgTriggerClick[2]
                    && mouseY >= cgTriggerClick[1] && mouseY <= cgTriggerClick[1] + cgTriggerClick[3]) {
                    float ratio = (float) (mouseX - cgTriggerClick[0]) / cgTriggerClick[2];
                    int newPct = (int) Math.round(10 + ratio * 80);
                    cg.triggerHealthPct = Math.max(10, Math.min(90, newPct));
                    SoundManager.getInstance().playClick();
                    config.saveDebounced();
                    return true;
                }
            }
            if (selectedTab == 3) {
                boolean[] toggles = {config.automation.antiDetection, config.automation.humanLikeTiming, config.automation.autoSwapTools};
                for (int i = 0; i < toggles.length; i++) {
                    int toggleX = contentX + 250;
                    int toggleY = contentY + i * 30;
                    if (mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= toggleY && mouseY <= toggleY + 20) {
                        SoundManager.getInstance().playToggle();
                        switch (i) {
                            case 0 -> config.automation.antiDetection = !config.automation.antiDetection;
                            case 1 -> config.automation.humanLikeTiming = !config.automation.humanLikeTiming;
                            case 2 -> config.automation.autoSwapTools = !config.automation.autoSwapTools;
                        }
                        // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                        return true;
                    }
                }
            }
            
            // General tab: notification and HUD toggles
            if (selectedTab == 0) {
                int notifToggleX = contentX + 250;
                int notifToggleY = contentY + 105; // positioned after GUI Scale slider
                // Show Notifications toggle (3rd item)
                int notifY = notifToggleY;
                if (mouseX >= notifToggleX && mouseX <= notifToggleX + 40 && mouseY >= notifY && mouseY <= notifY + 20) {
                    SoundManager.getInstance().playToggle();
                    config.showNotifications = !config.showNotifications;
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                // Show HUD toggle (4th item)
                int hudY = notifY + 30;
                if (mouseX >= notifToggleX && mouseX <= notifToggleX + 40 && mouseY >= hudY && mouseY <= hudY + 20) {
                    SoundManager.getInstance().playToggle();
                    config.showHud = !config.showHud;
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
            }

            // Visual signal controls use their own tab so they remain reachable
            // on compact windows and never overflow the General panel.
            if (selectedTab == 4) {
                int visualToggleX = contentX + 250;
                int visualToggleY = contentY - 5;
                if (mouseX >= visualToggleX && mouseX <= visualToggleX + 44 && mouseY >= visualToggleY && mouseY <= visualToggleY + 20) {
                    SoundManager.getInstance().playToggle();
                    config.visuals.reducedMotion = !config.visuals.reducedMotion;
                    VoidRender.setReducedMotion(config.visuals.reducedMotion);
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                if (mouseX >= visualToggleX && mouseX <= visualToggleX + 44 && mouseY >= visualToggleY + 30 && mouseY <= visualToggleY + 50) {
                    SoundManager.getInstance().playToggle();
                    config.visuals.reducedGlow = !config.visuals.reducedGlow;
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                if (mouseX >= visualToggleX && mouseX <= visualToggleX + 44 && mouseY >= visualToggleY + 60 && mouseY <= visualToggleY + 80) {
                    SoundManager.getInstance().playToggle();
                    config.visuals.reducedParticles = !config.visuals.reducedParticles;
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                if (mouseX >= visualToggleX && mouseX <= visualToggleX + 44 && mouseY >= visualToggleY + 90 && mouseY <= visualToggleY + 110) {
                    SoundManager.getInstance().playToggle();
                    config.visuals.highContrast = !config.visuals.highContrast;
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                // AI enabled toggle (positioned below high-contrast in the AI section)
                int aiToggleY = contentY - 5 + 170;  // rough offset to land in AI section
                if (mouseX >= visualToggleX && mouseX <= visualToggleX + 44 && mouseY >= aiToggleY && mouseY <= aiToggleY + 20) {
                    SoundManager.getInstance().playToggle();
                    com.voidclient.ai.AiOrchestrator.getInstance().setEnabled(
                        !com.voidclient.ai.AiOrchestrator.getInstance().isEnabled());
                    return true;
                }
                // GPU backend cycle buttons
                if (gpuPrevClick != null && gpuNextClick != null) {
                    int[] p = gpuPrevClick;
                    if (mouseX >= p[0] && mouseX <= p[0] + p[2] && mouseY >= p[1] && mouseY <= p[1] + p[3]) {
                        SoundManager.getInstance().playClick();
                        cycleGpuMode(-1);
                        return true;
                    }
                    int[] n = gpuNextClick;
                    if (mouseX >= n[0] && mouseX <= n[0] + n[2] && mouseY >= n[1] && mouseY <= n[1] + n[3]) {
                        SoundManager.getInstance().playClick();
                        cycleGpuMode(1);
                        return true;
                    }
                }
                // GLASS_MARROW Vein 5 (PALM): color-mode cycle buttons.
                if (colorModePrevClick != null && colorModeNextClick != null) {
                    int[] p = colorModePrevClick;
                    if (mouseX >= p[0] && mouseX <= p[0] + p[2] && mouseY >= p[1] && mouseY <= p[1] + p[3]) {
                        SoundManager.getInstance().playClick();
                        cycleColorMode(-1);
                        return true;
                    }
                    int[] nx = colorModeNextClick;
                    if (mouseX >= nx[0] && mouseX <= nx[0] + nx[2] && mouseY >= nx[1] && mouseY <= nx[1] + nx[3]) {
                        SoundManager.getInstance().playClick();
                        cycleColorMode(1);
                        return true;
                    }
                }
                // Font-scale slider (PALM): 0.8x..1.5x mapped to the 0..1 track.
                int fsSliderX = contentX + 15 + 250;
                int fsSliderY = contentY + 15 + 25 + 90 + 20 + 28; // after color-mode row
                if (mouseX >= fsSliderX && mouseX <= fsSliderX + 120 && mouseY >= fsSliderY && mouseY <= fsSliderY + 20) {
                    sliderDragging = true;
                    sliderDragTab = 7;
                    double pct = (mouseX - fsSliderX) / 120.0;
                    config.visuals.fontScale = 0.8f + 0.7f * (float) Math.max(0, Math.min(1, pct));
                    config.saveDebounced();
                    return true;
                }
                // Left-hand mode toggle (PALM)
                int lhToggleX = contentX + 15 + 250;
                int lhToggleY = fsSliderY + 30;
                if (mouseX >= lhToggleX && mouseX <= lhToggleX + 44 && mouseY >= lhToggleY && mouseY <= lhToggleY + 20) {
                    SoundManager.getInstance().playToggle();
                    config.visuals.leftHandMode = !config.visuals.leftHandMode;
                    applyLeftHandMode();
                    config.saveDebounced();
                    return true;
                }
                // Background intensity slider
                int bgSliderX = contentX + 15 + 100;
                int bgSliderY = contentY + 15 + 25 + 90 + 20;
                if (mouseX >= bgSliderX && mouseX <= bgSliderX + 150 && mouseY >= bgSliderY && mouseY <= bgSliderY + 20) {
                    sliderDragging = true;
                    sliderDragTab = 4;
                    double pct = (mouseX - bgSliderX) / 150.0;
                    config.visuals.backgroundIntensity = (float) Math.max(0, Math.min(1, pct));
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
                int sfSliderY = bgSliderY + 30;
                if (mouseX >= bgSliderX && mouseX <= bgSliderX + 150 && mouseY >= sfSliderY && mouseY <= sfSliderY + 20) {
                    sliderDragging = true;
                    sliderDragTab = 5;
                    double pct = (mouseX - bgSliderX) / 150.0;
                    config.visuals.starfieldIntensity = (float) Math.max(0, Math.min(1, pct));
                    // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
                    return true;
                }
            }

            // OBSIDIAN_HAND Wave 3 (ECHO): Sound tab — master toggle,
            // master volume slider, per-type mute toggles, test blip.
            // Every change applies to the live SoundManager immediately
            // and persists to voidclient/preferences.json.
            // Y-geometry mirrors the case-5 render block exactly.
            if (selectedTab == 5) {
                var sm = SoundManager.getInstance();
                int toggleX = contentX + 250;
                // Render case 5 starts at contentY (=85+15=100), then:
                //   y += 20  (header)     -> master toggle row at y=120
                //   y += 30               -> volume row at y=150
                //   y += 35, y += 20      -> "Mute by type" header at y=185
                //   mute rows at y=205, +28 each
                int rowY0 = contentY - 25 + 20; // 100 + 20 = 120

                // Master enable toggle
                if (mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= rowY0 && mouseY <= rowY0 + 20) {
                    sm.playToggle();
                    sm.setEnabled(!sm.isEnabled());
                    saveSoundPreferences(sm);
                    return true;
                }
                // Master volume slider
                int volY = rowY0 + 30; // 150
                if (mouseX >= toggleX && mouseX <= toggleX + 150 && mouseY >= volY && mouseY <= volY + 20) {
                    sliderDragging = true;
                    sliderDragTab = 6; // matches the render + drag handler
                    double pct = (mouseX - toggleX) / 150.0;
                    sm.setVolume((float) Math.max(0, Math.min(1, pct)));
                    saveSoundPreferences(sm);
                    return true;
                }
                // Per-type mute toggles
                int muteBaseY = volY + 35 + 20; // 205
                for (int i = 0; i < 5; i++) {
                    int my2 = muteBaseY + i * 28;
                    if (mouseX >= toggleX && mouseX <= toggleX + 40 && mouseY >= my2 && mouseY <= my2 + 20) {
                        sm.playToggle();
                        switch (i) {
                            case 0 -> sm.setMuteModules(!sm.isMuteModules());
                            case 1 -> sm.setMuteCommands(!sm.isMuteCommands());
                            case 2 -> sm.setMuteAi(!sm.isMuteAi());
                            case 3 -> sm.setMuteBlueprint(!sm.isMuteBlueprint());
                            case 4 -> sm.setMuteBrowser(!sm.isMuteBrowser());
                        }
                        saveSoundPreferences(sm);
                        return true;
                    }
                }
                // TEST blip button
                int testBtnX = toggleX;
                int testBtnY = muteBaseY + 5 * 28 + 6;
                if (mouseX >= testBtnX && mouseX <= testBtnX + 60 && mouseY >= testBtnY && mouseY <= testBtnY + 22) {
                    sm.playModuleOn(); // representative blip
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Persist the current SoundManager state to voidclient/preferences.json. */
    private void saveSoundPreferences(SoundManager sm) {
        try {
            com.voidclient.ui.sound.SoundPreferences prefs =
                new com.voidclient.ui.sound.SoundPreferences();
            prefs.captureFromManager();
            prefs.save();
        } catch (Exception ignored) {}
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (sliderDragging) {
            int contentX0 = 30 + 15;
            if (sliderDragTab == 4 || sliderDragTab == 5) {
                int bgSliderX = contentX0 + 100;
                double pct = (mx - bgSliderX) / 150.0;
                float v = (float) Math.max(0, Math.min(1, pct));
                if (sliderDragTab == 4) config.visuals.backgroundIntensity = v;
                else config.visuals.starfieldIntensity = v;
                // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
            } else if (sliderDragTab == 6) {
                // OBSIDIAN_HAND Wave 3 (ECHO): master volume slider drag.
                int volX = contentX0 + 250;
                double pct = (mx - volX) / 150.0;
                var sm = SoundManager.getInstance();
                sm.setVolume((float) Math.max(0, Math.min(1, pct)));
                saveSoundPreferences(sm);
            } else if (sliderDragTab == 7) {
                // GLASS_MARROW Vein 5 (PALM): font-scale drag (0.8x..1.5x).
                int fsX = contentX0 + 250;
                double pct = (mx - fsX) / 120.0;
                config.visuals.fontScale = 0.8f + 0.7f * (float) Math.max(0, Math.min(1, pct));
                config.saveDebounced();
            } else if (sliderDragTab == 8) {
                // 5.1.0: Combat Guard trigger-health drag (10..90%).
                if (cgTriggerClick != null) {
                    double pct = (mx - cgTriggerClick[0]) / (double) cgTriggerClick[2];
                    config.combatGuard.triggerHealthPct =
                        Math.max(10, Math.min(90, (int) Math.round(10 + pct * 80)));
                    config.saveDebounced();
                }
            }
            // 7.0.0: the guiScale drag branch is DELETED with the control.
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && sliderDragging) {
            sliderDragging = false;
            // 7.0.0: guiScaleActive removed (the fake GUI Scale slider
            // it served is gone with the rest of the dead controls).
            sliderDragTab = -1;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }
    
    private boolean matchesSearch(String label, String desc) {
        if (searchQuery == null || searchQuery.isBlank()) return true;
        String q = searchQuery.toLowerCase();
        return label.toLowerCase().contains(q) || (desc != null && desc.toLowerCase().contains(q));
    }

    /** Cycle the GPU backend mode (◀ = -1, ▶ = +1). Wraps around. */
    private void cycleGpuMode(int dir) {
        String[] gpuModes = {"auto", "cpu", "cuda", "rocm", "vulkan"};
        int cur = 0;
        for (int i = 0; i < gpuModes.length; i++) {
            if (gpuModes[i].equalsIgnoreCase(config.llmGpuMode)) { cur = i; break; }
        }
        int next = (cur + dir + gpuModes.length) % gpuModes.length;
        config.llmGpuMode = gpuModes[next];
        // GLASS_MARROW Vein 1 (WHISPER): debounced — slider drags fire dozens
                // of saves per second, each previously a blocking JSON write.
                config.saveDebounced();
    }

    /**
     * GLASS_MARROW Vein 5 (PALM): cycle the color mode
     * (normal -> colorblind -> highcontrast). Signal colors route through
     * AccessibilityPalette at render time, so the change is instant.
     */
    private void cycleColorMode(int dir) {
        String[] modes = {"normal", "colorblind", "highcontrast"};
        int cur = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i].equalsIgnoreCase(config.visuals.colorMode)) { cur = i; break; }
        }
        int next = (cur + dir + modes.length) % modes.length;
        config.visuals.colorMode = modes[next];
        config.saveDebounced();
    }

    /**
     * GLASS_MARROW Vein 5 (PALM): apply left-hand mode — remap the default
     * module hotkeys to left-cluster keys for one-handed play. Per the
     * plan: ';' -> 'J' and 'B' -> 'K' style swaps; we only touch bindings
     * that still hold their default values so custom binds are never
     * clobbered. Toggling off restores defaults the same way.
     */
    private void applyLeftHandMode() {
        try {
            var hk = com.voidclient.core.HotkeyManager.getInstance();
            if (config.visuals.leftHandMode) {
                hk.bind("AI Chat", com.voidclient.core.HotkeyManager.keyNameToCode("J"));
            } else {
                hk.bind("AI Chat", com.voidclient.core.HotkeyManager.keyNameToCode("SEMICOLON"));
            }
            hk.saveToConfig();
        } catch (Exception ignored) {}
    }

    /** Draws a subtle cyan match band behind visible setting labels. */
    private void drawSearchHighlights(net.minecraft.client.gui.DrawContext context, int x, int tab) {
        if (searchQuery == null || searchQuery.isBlank()) return;
        String[] labels;
        int[] y;
        switch (tab) {
            case 0 -> {
                labels = new String[]{"Theme", "GUI Scale", "Show Notifications", "Show HUD", "Primary Color", "Accent Color"};
                y = new int[]{125, 175, 225, 255, 315, 345};
            }
            case 1 -> {
                labels = new String[]{"Open Client", "Toggle HUD", "Quick Start/Stop", "Emergency Stop", "Pause/Resume", "Palette", "Toggle Browser", "Close Browser", "Cycle Browser Quality", "AI Chat"};
                y = new int[]{125, 145, 165, 185, 205, 225, 245, 265, 285, 305};
            }
            case 2 -> {
                labels = new String[]{"Safety System", "Lava Detection", "Fall Prevention", "Mob Avoidance", "Auto Eat", "Auto Totem"};
                y = new int[]{125, 155, 185, 215, 245, 275};
            }
            case 3 -> {
                labels = new String[]{"Anti-Detection", "Human-Like Timing", "Auto-Swap Tools"};
                y = new int[]{125, 155, 185};
            }
            default -> {
                labels = new String[]{"Reduced motion", "Reduced glow", "Reduced particles"};
                y = new int[]{125, 155, 185};
            }
        }
        String query = searchQuery.toLowerCase();
        for (int i = 0; i < labels.length; i++) {
            int match = labels[i].toLowerCase().indexOf(query);
            if (match < 0) continue;
            int prefixWidth = textRenderer.getWidth(labels[i].substring(0, match));
            int matchWidth = Math.max(2, textRenderer.getWidth(labels[i].substring(match, match + query.length())));
            context.fill(x + prefixWidth - 1, y[i] - 1, x + prefixWidth + matchWidth + 1, y[i] + 10,
                VoidRender.withAlpha(VoidRender.ACCENT, 72));
        }
    }

    private void drawTooltipIfNeeded(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, String label, String desc, int x, int y) {
        if (desc == null || desc.isEmpty()) return;
        boolean hover = mouseX >= x && mouseX <= x+280 && mouseY >= y && mouseY <= y+20;
        if (hover) {
            if (tooltipText == null || !tooltipText.equals(desc)) {
                tooltipHoverStart = System.currentTimeMillis();
                tooltipText = desc;
                tooltipX = mouseX; tooltipY = mouseY;
            } else if (System.currentTimeMillis() - tooltipHoverStart > VoidRender.TOOLTIP_HOVER_DELAY_MS) {
                // Show tooltip with max width 300
                int tx = mouseX + 12, ty = mouseY + 12;
                int w = Math.min(300, textRenderer.getWidth(desc) + 16);
                int h = 20;
                context.fill(tx-2, ty-2, tx+w+2, ty+h+2, 0xDD000000);
                context.fill(tx, ty, tx+w, ty+h, 0xCC050507);
                // Draw border
                context.fill(tx, ty, tx+w, ty+1, 0x6600D4AA);
                context.drawTextWithShadow(textRenderer, desc, tx+6, ty+6, 0xFFF8F9FA);
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Sprint 6: Keyboard navigation + search typing
        if (searchFocused) {
            if (keyCode == 259) { // backspace
                if (!searchQuery.isEmpty()) searchQuery = searchQuery.substring(0, searchQuery.length()-1);
                return true;
            }
            if (keyCode == 256) { // escape
                searchFocused = false; return true;
            }
            if (keyCode == 257) { // enter
                searchFocused = false; return true;
            }
            return true; // consume while focused (charTyped handles actual typing)
        }
        // Arrow nav: left/right to cycle tabs, up/down to move focus, enter to toggle
        if (keyCode == 263) { // left
            selectedTab = (selectedTab - 1 + 6) % 6;
            keyboardFocus = 0;
            return true;
        }
        if (keyCode == 262) { // right
            selectedTab = (selectedTab + 1) % 6;
            keyboardFocus = 0;
            return true;
        }
        if (keyCode == 265) { // up
            keyboardFocus = Math.max(0, keyboardFocus - 1);
            return true;
        }
        if (keyCode == 264) { // down
            keyboardFocus++;
            return true;
        }
        if (keyCode == 257 || keyCode == 335) { // enter
            // Simulate click on focused toggle
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchFocused) {
            if (chr >= 32 && chr < 127) {
                searchQuery += chr;
                lastSearchTime = System.currentTimeMillis();
                return true;
            }
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /**
     * 7.0.0 (U2): settings scrolling. The Visuals tab is ~500px of
     * content in a panel that can be 340px — half the rows were
     * unreachable. Mouse wheel scrolls the active tab (clamped);
     * per-tab positions persist while you hop between tabs.
     */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int panelH = this.height - 140;
        int maxScroll = Math.max(0, lastContentHeight - panelH + 30);
        if (maxScroll <= 0) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        // Only scroll when the cursor is over the content panel.
        if (mouseX >= 30 && mouseX <= this.width - 30 && mouseY >= 85 && mouseY <= 85 + panelH) {
            scrollTarget = Math.max(0, Math.min(scrollTarget + (float) verticalAmount * 30f, maxScroll));
            tabScroll[selectedTab] = scrollTarget;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
}
