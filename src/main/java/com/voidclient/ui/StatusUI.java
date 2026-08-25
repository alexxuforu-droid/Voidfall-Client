package com.voidclient.ui;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.stats.Statistics;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

public class StatusUI extends VoidScreen {

    private ModuleManager moduleManager;
    private int savedMouseX, savedMouseY;
    private long sessionStart;

    public StatusUI() {
        super(Text.of("Status"));
        moduleManager = ModuleManager.getInstance();
        sessionStart = System.currentTimeMillis();
    }

        protected void renderContent(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        savedMouseX = mouseX;
        savedMouseY = mouseY;
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.drawGradient(context, 0, 0, this.width, this.height, VoidRender.COLOR_PRIMARY, VoidRender.COLOR_BACKGROUND);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;
        // S01 cascade fall-in for header (P1 springs, interruptible)
        int headerDy = com.voidclient.ui.render.VoidMotion.fallOffsetY("status:head", 0L, com.voidclient.ui.render.VoidMotion.DUR_STANDARD, com.voidclient.ui.render.VoidMotion.FALL_DIST);
        VoidRender.drawCenteredGlowText(context, "STATUS DASHBOARD", centerX, 20 + headerDy, VoidRender.COLOR_ACCENT, VoidRender.glowPulse());

        int leftX = 30;
        int rightX = this.width / 2 + 15;
        int panelWidth = this.width / 2 - 45;
        int y = 50;

        // Left panel - Session Info (P3 rollout: chamfer + fall, VoidWidgets-adjacent)
        int leftDy = com.voidclient.ui.render.VoidMotion.fallOffsetY("status:left", 40L, 200L, 14f);
        VoidRender.chamferPanel(context, leftX, y + leftDy, panelWidth, 200, 5, VoidRender.SURFACE, VoidRender.LINE);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a75\u00a7lSession Info"), leftX + 10, y + 8 + leftDy, VoidRender.COLOR_ACCENT);

        int sy = y + 25;
        long uptime = System.currentTimeMillis() - sessionStart;
        String uptimeStr = String.format("%02d:%02d:%02d", uptime / 3600000, (uptime % 3600000) / 60000, (uptime % 60000) / 1000);
        drawStat(context, leftX + 10, sy, "Uptime", uptimeStr); sy += 16;
        drawStat(context, leftX + 10, sy, "Active Modules", String.valueOf(moduleManager.getActiveCount())); sy += 16;
        drawStat(context, leftX + 10, sy, "Paused Modules", String.valueOf(moduleManager.getPausedCount())); sy += 16;
        drawStat(context, leftX + 10, sy, "Total Modules", String.valueOf(moduleManager.getModules().size())); sy += 16;

        // Player stats
        if (client.player != null) {
            sy += 5;
            drawStat(context, leftX + 10, sy, "Health", String.format("%.0f/%.0f", client.player.getHealth(), client.player.getMaxHealth())); sy += 16;
            drawStat(context, leftX + 10, sy, "Hunger", String.valueOf(client.player.getHungerManager().getFoodLevel())); sy += 16;
            drawStat(context, leftX + 10, sy, "XP Level", String.valueOf(client.player.experienceLevel)); sy += 16;
            drawStat(context, leftX + 10, sy, "Position", String.format("%d, %d, %d", (int)client.player.getX(), (int)client.player.getY(), (int)client.player.getZ())); sy += 16;
        }

        // Right panel - Statistics (chamfer + fall, P3.5 KV01 focus brackets on hover)
        Statistics stats = Statistics.getInstance();
        int rightDy = com.voidclient.ui.render.VoidMotion.fallOffsetY("status:right", 80L, 200L, 14f);
        VoidRender.chamferPanel(context, rightX, y + rightDy, panelWidth, 200, 5, VoidRender.SURFACE, VoidRender.LINE);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a75\u00a7lStatistics"), rightX + 10, y + 8 + rightDy, VoidRender.COLOR_ACCENT);

        sy = y + 25;
        drawStat(context, rightX + 10, sy, "Crops Harvested", String.valueOf(stats.cropsHarvested)); sy += 16;
        drawStat(context, rightX + 10, sy, "Trees Chopped", String.valueOf(stats.treesChopped)); sy += 16;
        drawStat(context, rightX + 10, sy, "Mobs Killed", String.valueOf(stats.mobsKilled)); sy += 16;
        drawStat(context, rightX + 10, sy, "Blocks Mined", String.valueOf(stats.blocksMined)); sy += 16;
        drawStat(context, rightX + 10, sy, "Blocks Placed", String.valueOf(stats.blocksPlaced)); sy += 16;
        drawStat(context, rightX + 10, sy, "Items Crafted", String.valueOf(stats.itemsCrafted)); sy += 16;
        drawStat(context, rightX + 10, sy, "Food Consumed", String.valueOf(stats.foodConsumed)); sy += 16;
        drawStat(context, rightX + 10, sy, "Ores Found", String.valueOf(stats.oresFound)); sy += 16;

        // Active modules list (tabular numbers P7, NV01 odometer-ready)
        y = 260;
        List<Module> activeModules = moduleManager.getActiveModules();
        int listHeight = Math.min(activeModules.size() * 16 + 30, this.height - y - 60);
        int listDy = com.voidclient.ui.render.VoidMotion.fallOffsetY("status:list", 120L, 200L, 14f);
        VoidRender.chamferPanel(context, leftX, y + listDy, this.width - 60, listHeight, 5, VoidRender.SURFACE, VoidRender.LINE);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a75\u00a7lActive Modules (" + activeModules.size() + ")"), leftX + 10, y + 8 + listDy, VoidRender.COLOR_ACCENT);
        // P7 tabular number for count
        VoidRender.drawTabular(context, this.textRenderer, String.valueOf(activeModules.size()), leftX + 140, y + 8 + listDy, VoidRender.ACCENT);

        int my = y + 25;
        for (Module module : activeModules) {
            if (my > y + listHeight - 15) break;
            String status = module.isPaused() ? "\u00a7e\u23f8" : "\u00a7a\u25b6";
            context.drawTextWithShadow(this.textRenderer, Text.of(status + " \u00a7f" + module.getName()), leftX + 10, my, VoidRender.COLOR_TEXT);
            context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77" + module.getCategory().getName()), leftX + panelWidth - 50, my, VoidRender.COLOR_TEXT_SECONDARY);
            my += 16;
        }

        // Back button + KV07 affordance + chamfer upgrade
        int btnY = this.height - 40;
        boolean backHover = mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25;
        int backBg = backHover ? VoidRender.COLOR_HOVER : VoidRender.COLOR_SURFACE;
        VoidRender.chamferPanel(context, 10, btnY, 60, 25, 5, backBg, VoidRender.LINE);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a7c\u2190 Back"), 40, btnY + 8, VoidRender.COLOR_TEXT);
        // KV07
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77[ESC] sink"), this.width / 2, btnY + 28, VoidRender.TEXT_3);
    }

    private void drawStat(net.minecraft.client.gui.DrawContext context, int x, int y, String label, String value) {
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77" + label), x, y, VoidRender.COLOR_TEXT_SECONDARY);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a7f" + value), x + 100, y, VoidRender.COLOR_TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int btnY = this.height - 40;
            if (mouseX >= 10 && mouseX <= 70 && mouseY >= btnY && mouseY <= btnY + 25) {
                SoundManager.getInstance().playClick();
                close();
                client.setScreen(new VoidUI());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldPause() { return false; }
}
