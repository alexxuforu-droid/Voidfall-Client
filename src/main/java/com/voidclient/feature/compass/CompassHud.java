package com.voidclient.feature.compass;

import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * BLACK_MILK Feature 3 (COMPASS) — the HUD marker.
 *
 * <p>A subtle screen-edge directional chip pointing at the current
 * goal, with the label + distance. Fades out over the last 30 seconds
 * of the five-minute window so it never hard-disappears.</p>
 */
public final class CompassHud {

    private CompassHud() {}

    /** Render the compass chip. Call from HudOverlay when Compass.isActive(). */
    public static void render(DrawContext ctx, TextRenderer tr, int sw, int sh) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            Compass.Goal goal = Compass.currentGoal();
            if (goal == null) return;

            // SILK_LACQUER Wave 1 (WIRING): the fade-out — the last 30s of the
            // 5-minute budget ramps alpha to 0 so the marker dissolves instead
            // of hard-cutting (the design that was placeholdered at birth).
            long elapsed = System.currentTimeMillis() - Compass.activatedAt();
            long FIVE_MIN = 5 * 60_000L, FADE = 30_000L;
            float fade = 1f;
            if (elapsed > FIVE_MIN - FADE) {
                fade = Math.max(0f, (FIVE_MIN - elapsed) / (float) FADE);
            }
            if (fade <= 0.02f) return; // fully dissolved; Compass.tick will deactivate

            // Direction: the horizontal angle from the player's yaw to the goal.
            double dx = goal.x() - mc.player.getX();
            double dz = goal.z() - mc.player.getZ();
            double targetAngle = Math.toDegrees(Math.atan2(-dz, dx)) - 90.0;
            double yaw = mc.player.getYaw();
            double rel = normalizeAngle(targetAngle - yaw);

            // Distance in blocks
            int dist = (int) Math.sqrt(dx * dx + dz * dz);

            // The chip sits at the top-center, offset horizontally by the
            // relative angle so it slides toward the target side.
            int slide = (int) (Math.max(-1, Math.min(1, rel / 90.0)) * (sw / 2 - 90));
            int cx = sw / 2 + slide;
            int cy = 26;

            String label = goal.label();
            String distStr = dist + "m";
            int lw = tr.getWidth(label);
            int dw = tr.getWidth(distStr);
            int w = lw + dw + 34;
            int x = cx - w / 2;

            // The arrow glyph rotates through the 8 compass points.
            String arrow = arrowFor(rel);

            int a = (int) (220 * fade);
            VoidRender.softPanel(ctx, x, cy, w, 15, 6,
                VoidRender.withAlpha(VoidRender.SURFACE, (int) (235 * fade)),
                VoidRender.mix(VoidRender.LINE, VoidRender.ACCENT, 0.4f));
            ctx.drawTextWithShadow(tr, "§b" + arrow + " §f" + label,
                x + 6, cy + 4, VoidRender.withAlpha(VoidRender.TEXT, a));
            ctx.drawTextWithShadow(tr, "§7" + distStr,
                x + w - dw - 6, cy + 4, VoidRender.withAlpha(VoidRender.TEXT_3, a));
        } catch (Throwable ignored) {
            // Read-only HUD: never disturb rendering.
        }
    }

    private static double normalizeAngle(double deg) {
        while (deg > 180) deg -= 360;
        while (deg < -180) deg += 360;
        return deg;
    }

    /** One of 8 directional arrows relative to the player's facing. */
    private static String arrowFor(double rel) {
        if (rel < -157.5 || rel >= 157.5) return "←";   // behind
        if (rel >= -22.5 && rel < 22.5) return "↑";     // ahead
        if (rel >= 22.5 && rel < 67.5) return "↗";      // ahead-right
        if (rel >= 67.5 && rel < 112.5) return "→";      // right
        if (rel >= 112.5) return "↘";                    // behind-right
        if (rel < -112.5) return "↙";                    // behind-left
        if (rel < -67.5) return "←";                     // left
        return "↖";                                      // ahead-left
    }
}