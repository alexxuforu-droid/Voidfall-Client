package com.voidclient.ui;

import com.voidclient.ui.render.VoidRender;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * OBSIDIAN_HAND Wave 4 (FORK) — 4-step guided tour shown on first launch.
 *
 * <p>Steps:</p>
 * <ol>
 *   <li>Pick a module and enable it (click NEXT to open the module list).</li>
 *   <li>Bind a hotkey (open Minecraft's Options → Controls).</li>
 *   <li>Open AI chat (press the AI chat key, default <kbd>;</kbd>).</li>
 *   <li>Try a build command (e.g. <code>/voidfall blueprint small_house</code>).</li>
 * </ol>
 *
 * <p>Completion is detected by writing an empty file at
 * {@code voidclient/.onboarded}. Upgrades (presence of an existing config
 * file) suppress the tour entirely.</p>
 */
public class OnboardingScreen extends VoidScreen {

    private static final int PANEL_W = 420;
    private static final int PANEL_H = 240;
    private static final int PADDING = 18;

    /** Where we mark "user has completed the tour". */
    public static Path onboardedMarkerPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/.onboarded");
    }

    /** True if the player has already been onboarded. */
    public static boolean isOnboarded() {
        return Files.exists(onboardedMarkerPath());
    }

    /** Mark the player as onboarded. Idempotent. */
    public static void markOnboarded() {
        try {
            Path p = onboardedMarkerPath();
            Files.createDirectories(p.getParent());
            if (!Files.exists(p)) Files.writeString(p, "onboarded\n");
        } catch (Exception ignored) {}
    }

    /** True if this looks like a brand-new install (no prior config.json). */
    public static boolean isFreshInstall() {
        Path cfg = FabricLoader.getInstance().getConfigDir().resolve("voidclient/config.json");
        return !Files.exists(cfg);
    }

    /**
     * Decide whether to show the tour on launch.
     *  - Fresh install (no config.json) -> yes
     *  - Existing install, no .onboarded file -> yes (upgrade edge case)
     *  - Existing install, .onboarded present -> no
     */
    public static boolean shouldShowOnLaunch() {
        return !isOnboarded();
    }

    private final List<Step> steps;
    private int currentStep;

    public OnboardingScreen() {
        super(Text.of("Welcome to Voidfall"));
        this.steps = List.of(
            new Step("Pick a module",
                "Open the module list (RSHIFT) and enable anything that catches your eye.\n\n"
                    + "Tip: Start with AutoTool or FullbrightV2 — they're harmless and immediately useful."),
            new Step("Bind a hotkey",
                "Open Minecraft's Options \u2192 Controls and find a Voidfall key.\n\n"
                    + "Tip: Search for 'voidfall' in the keybind list to find them quickly."),
            new Step("Open AI chat",
                "Press your AI chat key (default ';') to summon Voidfall.\n\n"
                    + "Tip: Try 'what can you do?' to see the action vocabulary."),
            new Step("Try a build command",
                "Run a blueprint command from chat:\n"
                    + "  /voidfall blueprint small_house\n\n"
                    + "Tip: The placer has a 1px progress bar at the top of the screen."),
            // GLASS_MARROW Vein 6 (RIBBON): telemetry opt-in on the FIRST-RUN
            // tour only (this step shows once; /voidfall telemetry manages it
            // afterwards). Default OFF; this is the single opt-in prompt.
            new Step("Help improve Voidfall (optional)",
                "Anonymous LOCAL-ONLY telemetry can record what features get used\n"
                    + "and what crashes, to a file on your disk. Nothing is ever sent\n"
                    + "anywhere — you can read it with /voidfall telemetry show.\n\n"
                    + "It's OFF by default. Type /voidfall telemetry on to enable.")
        );
        this.currentStep = 0;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void renderContent(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Dim background
        ctx.fill(0, 0, this.width, this.height, 0xAA000000);

        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;

        // Panel
        VoidRender.softPanel(ctx, x, y, PANEL_W, PANEL_H, 12,
            VoidRender.withAlpha(VoidRender.SURFACE, 245),
            VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.50f));
        VoidRender.softFocusRing(ctx, x - 1, y - 1, PANEL_W + 2, PANEL_H + 2, 13,
            VoidRender.ACCENT, 1f);

        // Title bar
        ctx.drawTextWithShadow(textRenderer, "§l§bVOIDFALL",
            x + PADDING, y + 10, VoidRender.TEXT);
        ctx.drawTextWithShadow(textRenderer, "§7first-time tour",
            x + PADDING + 70, y + 12, VoidRender.TEXT_3);

        // Step dots
        int dotsY = y + 14;
        int dotsX = x + PANEL_W - PADDING - (steps.size() * 14);
        for (int i = 0; i < steps.size(); i++) {
            int cx = dotsX + i * 14 + 4;
            int color = i == currentStep ? VoidRender.ACCENT
                : i < currentStep ? VoidRender.OK
                : VoidRender.LINE;
            ctx.fill(cx, dotsY, cx + 8, dotsY + 8, color);
        }

        // Step content
        Step s = steps.get(currentStep);
        int contentY = y + 40;
        ctx.drawTextWithShadow(textRenderer,
            "§l§f" + (currentStep + 1) + " / " + steps.size() + "  " + s.title,
            x + PADDING, contentY, VoidRender.TEXT);

        // Body — split on \n and draw line by line
        int lineY = contentY + 20;
        for (String line : s.body.split("\n")) {
            if (line.isEmpty()) { lineY += 6; continue; }
            ctx.drawTextWithShadow(textRenderer, Text.of("\u00a77" + line),
                x + PADDING, lineY, VoidRender.TEXT_2);
            lineY += 14;
        }

        // Buttons
        int btnY = y + PANEL_H - 32;
        int btnW = 96;
        int btnH = 24;

        // SKIP (left)
        int skipX = x + PADDING;
        boolean skipHover = mouseX >= skipX && mouseX <= skipX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
        int skipFill = skipHover
            ? VoidRender.withAlpha(VoidRender.SURFACE_2, 240)
            : VoidRender.withAlpha(VoidRender.SURFACE, 220);
        VoidRender.softPanel(ctx, skipX, btnY, btnW, btnH, 6, skipFill, VoidRender.LINE);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.of("\u00a77SKIP"),
            skipX + btnW / 2, btnY + 8, VoidRender.TEXT_2);

        // PREV (middle, only if not first step)
        if (currentStep > 0) {
            int prevX = skipX + btnW + 10;
            boolean prevHover = mouseX >= prevX && mouseX <= prevX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
            int prevFill = prevHover
                ? VoidRender.withAlpha(VoidRender.SURFACE_2, 240)
                : VoidRender.withAlpha(VoidRender.SURFACE, 220);
            VoidRender.softPanel(ctx, prevX, btnY, btnW, btnH, 6, prevFill, VoidRender.LINE);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.of("\u00a77\u2190 PREV"),
                prevX + btnW / 2, btnY + 8, VoidRender.TEXT_2);
        }

        // NEXT / FINISH (right)
        boolean isLast = currentStep == steps.size() - 1;
        String nextLabel = isLast ? "\u00a7lDONE" : "\u00a7lNEXT \u2192";
        int nextX = x + PANEL_W - PADDING - btnW;
        boolean nextHover = mouseX >= nextX && mouseX <= nextX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;
        int nextFill = nextHover
            ? VoidRender.withAlpha(VoidRender.ACCENT, 220)
            : VoidRender.withAlpha(VoidRender.ACCENT, 160);
        VoidRender.softPanel(ctx, nextX, btnY, btnW, btnH, 6, nextFill, VoidRender.ACCENT);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.of(nextLabel),
            nextX + btnW / 2, btnY + 8, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        int x = (this.width - PANEL_W) / 2;
        int y = (this.height - PANEL_H) / 2;
        int btnY = y + PANEL_H - 32;
        int btnW = 96;
        int btnH = 24;

        int skipX = x + PADDING;
        if (inBox(mouseX, mouseY, skipX, btnY, btnW, btnH)) {
            markOnboarded();
            close();
            return true;
        }
        if (currentStep > 0) {
            int prevX = skipX + btnW + 10;
            if (inBox(mouseX, mouseY, prevX, btnY, btnW, btnH)) {
                currentStep--;
                return true;
            }
        }
        int nextX = x + PANEL_W - PADDING - btnW;
        if (inBox(mouseX, mouseY, nextX, btnY, btnW, btnH)) {
            if (currentStep < steps.size() - 1) {
                currentStep++;
            } else {
                markOnboarded();
                close();
            }
            return true;
        }
        // Eat all other clicks.
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 /* ESC */) {
            markOnboarded();
            close();
            return true;
        }
        if (keyCode == 257 /* ENTER */ || keyCode == 335 /* KP_ENTER */) {
            if (currentStep < steps.size() - 1) currentStep++;
            else { markOnboarded(); close(); }
            return true;
        }
        if (keyCode == 263 /* LEFT */ || keyCode == 65 /* A */) {
            if (currentStep > 0) currentStep--;
            return true;
        }
        if (keyCode == 262 /* RIGHT */ || keyCode == 68 /* D */) {
            if (currentStep < steps.size() - 1) currentStep++;
            return true;
        }
        return true;
    }

    private static boolean inBox(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private record Step(String title, String body) {}
}