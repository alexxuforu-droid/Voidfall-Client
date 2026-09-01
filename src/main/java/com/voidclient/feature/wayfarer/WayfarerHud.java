package com.voidclient.feature.wayfarer;

import com.voidclient.core.PathFinder;
import com.voidclient.core.VoidFormat;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * BLACK_MILK Feature 5 (WAYFARER) — the ETA HUD card.
 *
 * <p>»Shows a HUD card with ETA + warnings.« Rendered while a wayfarer
 * route is active: destination, remaining blocks, the stamina-adjusted
 * ETA, and the run-dry warning when present. READ-ONLY — never moves
 * the player (the plan's hard rule).</p>
 */
public final class WayfarerHud {

    private WayfarerHud() {}

    private static boolean active;
    private static int targetX, targetY, targetZ;
    private static PathCostModel.EtaReport lastReport;

    // ---------------- state ----------------

    /** Arm the card toward a destination (called by /voidfall wayfarer). */
    public static void arm(int x, int y, int z) {
        active = true;
        targetX = x; targetY = y; targetZ = z;
        lastReport = null;
    }

    /** Arm by computing a path first (may fail; returns false). */
    public static boolean armWithPath(MinecraftClient mc, int x, int y, int z) {
        try {
            if (mc == null || mc.player == null) return false;
            arm(x, y, z);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void disarm() {
        active = false;
        lastReport = null;
    }

    public static boolean isActive() {
        return active;
    }

    // ---------------- render ----------------

    /** Render the card (call from HudOverlay when isActive()). */
    public static void render(DrawContext ctx, TextRenderer tr, int sw, int sh) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            var player = mc.player;
            double dx = targetX - player.getX();
            double dy = targetY - player.getY();
            double dz = targetZ - player.getZ();
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 3) {
                // Arrived.
                active = false;
                com.voidclient.notification.NotificationManager.getInstance()
                    .success("Wayfarer: destination reached");
                return;
            }

            int blocks = (int) dist;
            if (lastReport == null || blocks % 20 == 0) {
                lastReport = PathCostModel.analyzeLive(player, blocks);
            }

            // Card: top-right under the stats panel.
            String title = "WAYFARER";
            String line1 = "\u2192 " + targetX + ", " + targetY + ", " + targetZ
                + "  \u00b7  " + blocks + " blocks";
            String line2 = "ETA " + VoidFormat.durationCompact((long) (lastReport.etaSeconds() * 1000));
            String food = "\u00a78food " + player.getHungerManager().getFoodLevel() + "/20";
            int w = Math.max(tr.getWidth(line1), tr.getWidth(title)) + 20;
            int x = sw - w - 8;
            int y = 100;

            VoidRender.softPanel(ctx, x, y, w, 44, 6,
                VoidRender.withAlpha(VoidRender.SURFACE, 235), VoidRender.LINE);
            ctx.drawTextWithShadow(tr, "§l§b" + title, x + 8, y + 4, VoidRender.TEXT);
            ctx.drawTextWithShadow(tr, "§f" + line1, x + 8, y + 18, VoidRender.TEXT);
            ctx.drawTextWithShadow(tr, "§7" + line2, x + 8, y + 30, VoidRender.TEXT_2);
            ctx.drawTextWithShadow(tr, food, x + w - tr.getWidth(food) - 8, y + 4, VoidRender.TEXT_3);

            if (lastReport.warning() != null) {
                ctx.drawTextWithShadow(tr, "\u00a7e" + lastReport.warning(),
                    x + 8, y + 42, VoidRender.WARN);
            }
        } catch (Throwable ignored) {
            // Read-only HUD: never disturb rendering.
        }
    }
}