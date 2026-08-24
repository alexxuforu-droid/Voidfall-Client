package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.stats.Statistics;
import com.voidclient.safety.SafetySystem;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HUD Overlay - Shows active modules, player stats, and session info.
 */
public class HudOverlay {

    private static HudOverlay instance;

    private boolean enabled = true;
    private long sessionStart = System.currentTimeMillis();

    // Draggable HUD (Phase 1.4): persisted panel positions
    public static class Bounds {
        public int x, y, width, height;
        public Bounds(int x, int y, int width, int height) {
            this.x = x; this.y = y; this.width = width; this.height = height;
        }
    }

    // Current rendered bounds per panel (for hit-testing in the editor)
    private final Map<String, Bounds> panelBounds = new LinkedHashMap<>();

    // Saved positions (-1 = use default)
    private int modulesX = 5, modulesY = 5;
    private int statsX = -1, statsY = 5;      // statsX default: right-aligned
    private int sessionX = 5, sessionY = -1;  // sessionY default: bottom-aligned

    private HudOverlay() {}

    /** Load saved panel positions from config */
    public void loadPositions() {
        var config = VoidClientMod.getInstance().getConfig();
        int[] pos = config.hudPanelPositions.get("modules");
        if (pos != null && pos.length >= 2) { modulesX = pos[0]; modulesY = pos[1]; }
        pos = config.hudPanelPositions.get("stats");
        if (pos != null && pos.length >= 2) { statsX = pos[0]; statsY = pos[1]; }
        pos = config.hudPanelPositions.get("session");
        if (pos != null && pos.length >= 2) { sessionX = pos[0]; sessionY = pos[1]; }
    }

    /** Save current panel positions to config */
    public void savePositions() {
        var config = VoidClientMod.getInstance().getConfig();
        config.hudPanelPositions.put("modules", new int[]{modulesX, modulesY});
        config.hudPanelPositions.put("stats", new int[]{statsX, statsY});
        config.hudPanelPositions.put("session", new int[]{sessionX, sessionY});
    }

    /** Move a panel to a position, clamped on-screen. Called by the editor. */
    public void setPanelPosition(String panelId, int x, int y, int screenWidth, int screenHeight) {
        Bounds b = panelBounds.get(panelId);
        int maxX = b != null ? Math.max(0, screenWidth - b.width) : screenWidth;
        int maxY = b != null ? Math.max(0, screenHeight - b.height) : screenHeight;
        x = Math.max(0, Math.min(x, maxX));
        y = Math.max(0, Math.min(y, maxY));

        switch (panelId) {
            case "modules" -> { modulesX = x; modulesY = y; }
            case "stats" -> { statsX = x; statsY = y; }
            case "session" -> { sessionX = x; sessionY = y; }
        }
    }

    /** Get last-rendered bounds of a panel (for the editor) */
    public Bounds getPanelBounds(String panelId) {
        return panelBounds.get(panelId);
    }

    public static HudOverlay getInstance() {
        if (instance == null) {
            instance = new HudOverlay();
        }
        return instance;
    }

    public void render(DrawContext context) {
        if (!enabled) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        VoidRender.updateAnimTime(0.02f);

        int screenWidth = client.getWindow().getScaledWidth();
        int screenHeight = client.getWindow().getScaledHeight();

        panelBounds.clear();

        // Player stats panel
        int statsRenderX = statsX < 0 ? screenWidth - 95 : statsX;
        int statsRenderY = statsY;
        renderPlayerStats(context, statsRenderX, statsRenderY);
        panelBounds.put("stats", new Bounds(statsRenderX, statsRenderY, 90, 60));

        // Active modules panel
        renderModulePanel(context, modulesX, modulesY);
        int activeCount = ModuleManager.getInstance().getActiveModules().size();
        int modulePanelHeight = activeCount > 0 ? 18 + activeCount * 13 + 8 : 0;
        panelBounds.put("modules", new Bounds(modulesX, modulesY, 130, Math.max(modulePanelHeight, 20)));

        // Session stats (small)
        int sessionRenderY = sessionY < 0 ? screenHeight - 25 : sessionY;
        renderSessionMini(context, sessionX, sessionRenderY);
        panelBounds.put("session", new Bounds(sessionX, sessionRenderY, 130, 14));
    }

    private void renderPlayerStats(DrawContext context, int x, int y) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        int panelWidth = 90;
        int panelHeight = 60;
        VoidRender.drawRoundedRectWithBorder(context, x, y, panelWidth, panelHeight, 6,
            VoidRender.withAlpha(VoidRender.COLOR_SURFACE, 200), VoidRender.COLOR_BORDER);

        int textY = y + 5;

        // Health bar
        float health = client.player.getHealth();
        float maxHealth = client.player.getMaxHealth();
        String healthColor = health > maxHealth * 0.5 ? "\u00a7a" : (health > maxHealth * 0.25 ? "\u00a7e" : "\u00a7c");
        context.drawTextWithShadow(client.textRenderer, Text.of(healthColor + "\u2764 " + String.format("%.0f", health)), x + 5, textY, 0xFFFFFF);
        VoidRender.drawProgressBar(context, x + 5, textY + 11, panelWidth - 10, 3, health / maxHealth,
            VoidRender.COLOR_BORDER, health > maxHealth * 0.5 ? VoidRender.COLOR_SUCCESS : VoidRender.COLOR_ERROR);
        textY += 18;

        // Hunger bar
        int hunger = client.player.getHungerManager().getFoodLevel();
        String hungerColor = hunger > 14 ? "\u00a76" : (hunger > 6 ? "\u00a7e" : "\u00a7c");
        context.drawTextWithShadow(client.textRenderer, Text.of(hungerColor + "\uD83C\uDF56 " + hunger), x + 5, textY, 0xFFFFFF);
        VoidRender.drawProgressBar(context, x + 5, textY + 11, panelWidth - 10, 3, hunger / 20f,
            VoidRender.COLOR_BORDER, hunger > 14 ? 0xFFAA00 : VoidRender.COLOR_ERROR);
        textY += 18;

        // XP bar
        int xp = client.player.experienceLevel;
        context.drawTextWithShadow(client.textRenderer, Text.of("\u00a7a\uD83D\uDD35 Lv." + xp), x + 5, textY, 0xFFFFFF);
        textY += 12;
    }

    private void renderModulePanel(DrawContext context, int x, int y) {
        ModuleManager moduleManager = ModuleManager.getInstance();
        List<Module> activeModules = moduleManager.getActiveModules();

        if (activeModules.isEmpty()) return;

        int panelWidth = 130;
        int lineHeight = 13;
        int headerHeight = 18;
        int panelHeight = headerHeight + activeModules.size() * lineHeight + 8;

        VoidRender.drawRoundedRectWithBorder(context, x, y, panelWidth, panelHeight, 6,
            VoidRender.withAlpha(VoidRender.COLOR_SURFACE, 200), VoidRender.COLOR_BORDER);

        // Header
        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
            Text.of("\u00a75\u00a7l[\u00a7dVOID\u00a75\u00a7l]"), x + 5, y + 4, VoidRender.COLOR_ACCENT);

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
            Text.of("\u00a77" + activeModules.size() + " active"), x + panelWidth - 40, y + 4, VoidRender.COLOR_TEXT_SECONDARY);

        // Module list
        int moduleY = y + headerHeight;
        for (Module module : activeModules) {
            String status = module.isPaused() ? "\u00a7e\u23f8" : "\u00a7a\u25b6";
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.of(status + " \u00a7f" + module.getName()), x + 5, moduleY, VoidRender.COLOR_TEXT);
            moduleY += lineHeight;
        }

        // Safety status at bottom
        SafetySystem safety = VoidClientMod.getInstance().getSafetySystem();
        SafetySystem.HazardLevel hazard = safety.getCurrentHazardLevel();

        String safetyText;
        int safetyColor;
        switch (hazard) {
            case CRITICAL -> { safetyText = "\u00a7c\u26a0 CRIT"; safetyColor = VoidRender.COLOR_ERROR; }
            case HIGH -> { safetyText = "\u00a7e\u26a0 HIGH"; safetyColor = VoidRender.COLOR_WARNING; }
            case MEDIUM -> { safetyText = "\u00a76\u26a0 MED"; safetyColor = 0xFFAA00; }
            default -> { safetyText = "\u00a7a\u2714 SAFE"; safetyColor = VoidRender.COLOR_SUCCESS; }
        }

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
            Text.of(safetyText), x + 5, moduleY + 2, safetyColor);
    }

    private void renderSessionMini(DrawContext context, int x, int y) {
        long uptime = System.currentTimeMillis() - sessionStart;
        String timeStr = String.format("%02d:%02d", (uptime % 3600000) / 60000, (uptime % 60000) / 1000);

        Statistics stats = Statistics.getInstance();
        int totalActions = stats.cropsHarvested + stats.treesChopped + stats.mobsKilled +
            stats.blocksMined + stats.blocksPlaced + stats.itemsCrafted;

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
            Text.of("\u00a77[\u00a75Void\u00a77] " + timeStr + " | " + totalActions + " actions"),
            x + 2, y + 2, VoidRender.COLOR_TEXT_SECONDARY);
    }

    public void toggle() { enabled = !enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isEnabled() { return enabled; }
}
