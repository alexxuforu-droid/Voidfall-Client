package com.voidclient.ui;

import com.voidclient.module.ModuleManager;
import com.voidclient.stats.Statistics;
import com.voidclient.ui.application.ModuleCatalog;
import com.voidclient.ui.application.ModuleFacade;
import com.voidclient.ui.domain.ModuleSnapshot;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Soft status dashboard — uptime, module count, player stats, lifetime stats.
 * Two-column layout (session | statistics) with a wide active-modules strip below.
 */
public class StatusUI extends VoidScreen {

    private final ModuleFacade moduleFacade;
    private long sessionStart;

    public StatusUI() {
        this(new ModuleCatalog(ModuleManager.getInstance()));
    }

    StatusUI(ModuleFacade moduleFacade) {
        super(Text.of("Status"));
        this.moduleFacade = java.util.Objects.requireNonNull(moduleFacade, "moduleFacade");
        sessionStart = System.currentTimeMillis();
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        VoidRender.updateAnimTime(delta * 0.05f);

        VoidRender.voidBackdrop(context, this.width, this.height);
        int overlayAlpha = (int) (200 * VoidRender.getCurrent().backgroundOpacity);
        context.fill(0, 0, this.width, this.height, (overlayAlpha << 24));

        int centerX = this.width / 2;
        int headerDy = VoidMotion.fallOffsetY("status:head", 0L, VoidMotion.DUR_STANDARD, VoidMotion.FALL_DIST);
        VoidRender.drawCenteredGlowText(context, "STATUS DASHBOARD", centerX, 20 + headerDy,
            VoidRender.COLOR_ACCENT, VoidRender.glowPulse());

        int leftX = 30;
        int rightX = this.width / 2 + 15;
        int panelWidth = this.width / 2 - 45;
        int y = 50;

        // Left panel — Session Info
        int leftDy = VoidMotion.fallOffsetY("status:left", 40L, 200L, 14f);
        int leftH = 200;
        boolean leftHover = inBox(mouseX, mouseY, leftX, y + leftDy, panelWidth, leftH);
        VoidRender.softPanelHover("status:left", context, leftX, y + leftDy, panelWidth, leftH, leftHover, false);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a7lSession Info"),
            leftX + 12, y + 8 + leftDy, VoidRender.COLOR_ACCENT);

        int sy = y + 25 + leftDy;
        long uptime = System.currentTimeMillis() - sessionStart;
        String uptimeStr = String.format("%02d:%02d:%02d",
            uptime / 3600000, (uptime % 3600000) / 60000, (uptime % 60000) / 1000);
        drawStat(context, leftX + 12, sy, "Uptime", uptimeStr); sy += 16;
        drawStat(context, leftX + 12, sy, "Active Modules", String.valueOf(moduleFacade.activeCount())); sy += 16;
        drawStat(context, leftX + 12, sy, "Paused Modules", String.valueOf(moduleFacade.pausedCount())); sy += 16;
        drawStat(context, leftX + 12, sy, "Total Modules", String.valueOf(moduleFacade.totalCount())); sy += 16;

        if (client.player != null) {
            sy += 5;
            drawStat(context, leftX + 12, sy, "Health",
                com.voidclient.core.VoidFormat.hp(client.player.getHealth(), client.player.getMaxHealth())); sy += 16;
            drawStat(context, leftX + 12, sy, "Hunger",
                String.valueOf(client.player.getHungerManager().getFoodLevel())); sy += 16;
            drawStat(context, leftX + 12, sy, "XP Level",
                String.valueOf(client.player.experienceLevel)); sy += 16;
            drawStat(context, leftX + 12, sy, "Position",
                String.format("%d, %d, %d",
                    (int) client.player.getX(), (int) client.player.getY(), (int) client.player.getZ()));
        }

        // Right panel — Statistics
        Statistics stats = Statistics.getInstance();
        int rightDy = VoidMotion.fallOffsetY("status:right", 80L, 200L, 14f);
        int rightH = 200;
        boolean rightHover = inBox(mouseX, mouseY, rightX, y + rightDy, panelWidth, rightH);
        VoidRender.softPanelHover("status:right", context, rightX, y + rightDy, panelWidth, rightH, rightHover, false);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a7lStatistics"),
            rightX + 12, y + 8 + rightDy, VoidRender.COLOR_ACCENT);

        sy = y + 25 + rightDy;
        drawStat(context, rightX + 12, sy, "Crops Harvested", String.valueOf(stats.cropsHarvested)); sy += 16;
        drawStat(context, rightX + 12, sy, "Trees Chopped",   String.valueOf(stats.treesChopped)); sy += 16;
        drawStat(context, rightX + 12, sy, "Mobs Killed",    String.valueOf(stats.mobsKilled)); sy += 16;
        drawStat(context, rightX + 12, sy, "Blocks Mined",   String.valueOf(stats.blocksMined)); sy += 16;
        drawStat(context, rightX + 12, sy, "Blocks Placed",  String.valueOf(stats.blocksPlaced)); sy += 16;
        drawStat(context, rightX + 12, sy, "Items Crafted",  String.valueOf(stats.itemsCrafted)); sy += 16;
        drawStat(context, rightX + 12, sy, "Food Consumed",  String.valueOf(stats.foodConsumed)); sy += 16;
        drawStat(context, rightX + 12, sy, "Ores Found",     String.valueOf(stats.oresFound));

        // Active modules strip
        y = 260;
        List<ModuleSnapshot> activeModules = moduleFacade.activeSnapshot();
        int listHeight = Math.min(activeModules.size() * 16 + 32, this.height - y - 60);
        int listDy = VoidMotion.fallOffsetY("status:list", 120L, 200L, 14f);
        int stripW = this.width - 60;
        boolean listHover = inBox(mouseX, mouseY, leftX, y + listDy, stripW, listHeight);
        VoidRender.softPanelHover("status:list", context, leftX, y + listDy, stripW, listHeight, listHover, false);
        context.drawTextWithShadow(this.textRenderer,
            Text.of("\u00a7lActive Modules (" + activeModules.size() + ")"),
            leftX + 12, y + 8 + listDy, VoidRender.COLOR_ACCENT);
        VoidRender.drawTabular(context, this.textRenderer, String.valueOf(activeModules.size()),
            leftX + 160, y + 8 + listDy, VoidRender.ACCENT);

        int my = y + 25 + listDy;
        for (ModuleSnapshot module : activeModules) {
            if (my > y + listDy + listHeight - 15) break;
            String status = module.paused() ? "\u00a7e\u23f8" : "\u00a7a\u25b6";
            context.drawTextWithShadow(this.textRenderer, Text.of(status + " \u00a7f" + module.name()),
                leftX + 12, my, VoidRender.COLOR_TEXT);
            context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77" + module.category()),
                leftX + stripW - 60, my, VoidRender.COLOR_TEXT_SECONDARY);
            my += 16;
        }

        // Back button — soft + hover-spring
        int btnY = this.height - 40;
        boolean backHover = inBox(mouseX, mouseY, 10, btnY, 60, 25);
        VoidRender.softButton("status:back", context, this.textRenderer, 10, btnY, 60, 25,
            "\u2190 BACK", backHover, true);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.of("\u00a77[ESC] close"),
            this.width / 2, btnY + 28, VoidRender.TEXT_3);
    }

    private static boolean inBox(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void drawStat(DrawContext context, int x, int y, String label, String value) {
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a77" + label), x, y, VoidRender.COLOR_TEXT_SECONDARY);
        context.drawTextWithShadow(this.textRenderer, Text.of("\u00a7f" + value), x + 110, y, VoidRender.COLOR_TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int btnY = this.height - 40;
            if (inBox(mouseX, mouseY, 10, btnY, 60, 25)) {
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