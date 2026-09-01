package com.voidclient.notification;

import com.voidclient.VoidClientMod;
import com.voidclient.ui.render.VoidMotion;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Toast stack — VISUAL_OVERHAUL §3.9: X02 notifications descend from the top
 * screen edge, stack, oldest sinks out; X03 error toasts shake once before
 * settling. Gravity points down; nothing slides in sideways.
 */
public class NotificationManager {

    private static NotificationManager instance;

    private List<Notification> notifications;
    private int maxNotifications = 5;
    private int displayDuration = 200; // ticks (10 seconds)
    private int nextId = 0;

    /** Batch 3: ring buffer of the last 20 error messages (most recent first). */
    private final java.util.ArrayDeque<String> recentErrors = new java.util.ArrayDeque<>();
    private static final int MAX_RECENT_ERRORS = 20;

    private static final long ENTER_MS = 250;
    private static final int EXIT_TICKS = 10;   // sink-out window at end of life

    private NotificationManager() {
        notifications = new ArrayList<>();
    }

    public static NotificationManager getInstance() {
        if (instance == null) {
            instance = new NotificationManager();
        }
        return instance;
    }

    public void tick() {
        Iterator<Notification> iterator = notifications.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().ticksRemaining-- <= 0) iterator.remove();
        }
    }

    public void render(DrawContext context) {
        if (notifications.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        int screenWidth = mc.getWindow().getScaledWidth();
        int notifWidth = 250;
        int notifHeight = 35;
        long now = System.currentTimeMillis();

        int y = 6;
        for (Notification n : notifications) {
            // X02 — enter: descend from above the screen edge with overshoot settle
            float enterLin = VoidMotion.progress("toast:" + n.id, 0L, ENTER_MS);
            int dy = VoidMotion.fallOffsetY("toast:" + n.id, 0L, ENTER_MS,
                y + notifHeight + 8f);                    // travel: fully off-screen -> slot
            // exit: last EXIT_TICKS — sinks out downward, accelerating
            float exitP = n.ticksRemaining < EXIT_TICKS
                ? VoidMotion.inQuad(1f - n.ticksRemaining / (float) EXIT_TICKS) : 0f;
            float alpha = Math.min(1f, enterLin) * (1f - exitP);

            // X03 — error shake: 1px horizontal, 3 cycles, 120ms, on arrival
            int shake = 0;
            long age = now - n.bornAt;
            if (n.type == NotificationType.ERROR && age < 120L) {
                shake = ((age / 20L) % 2 == 0) ? 1 : -1;
            }

            int x = screenWidth - notifWidth - 10 + shake;
            int ny = y + dy + Math.round(VoidMotion.FALL_DIST * exitP);
            int a = (int) (255 * alpha);
            if (a <= 2) { y += notifHeight + 5; continue; }

            int bgColor = VoidRender.withAlpha(VoidRender.SURFACE, (int) (230 * alpha));
            int borderColor = VoidRender.withAlpha(n.type.getRenderColor(), a);

        VoidRender.softPanel(context, x, ny, notifWidth, notifHeight, 8, bgColor, borderColor);
        if (alpha > 0.6f) {
            VoidRender.softFocusRing(context, x - 1, ny - 1, notifWidth + 2, notifHeight + 2, 9,
                n.type.getRenderColor(), VoidMotion.fallIn("toastb:" + n.id, 40L, 200L));
        }

            context.drawTextWithShadow(mc.textRenderer,
                Text.of(n.type.icon), x + 10, ny + 10, VoidRender.withAlpha(n.type.getRenderColor(), a));
            context.drawTextWithShadow(mc.textRenderer,
                Text.of(n.message), x + 30, ny + 13, VoidRender.withAlpha(VoidRender.TEXT, a));

            // OBSIDIAN_HAND Wave 1 (PULSE) + SILK_LACQUER Wave 1 (WIRING):
            // "i" info keycap on long error toasts — hovering it NOW shows
            // the tooltip with the level + timestamp (was a placeholder).
            if (n.type == NotificationType.ERROR && n.message.length() > 40) {
                int iX = x + 6, iY = ny + notifHeight - 14;
                VoidRender.softKeycap(context, mc.textRenderer, iX, iY, "i");
                // 13x13 matches the keycap's drawn box (softKeycap geometry).
                boolean iHover = lastMouseX >= iX && lastMouseX <= iX + 16
                    && lastMouseY >= iY && lastMouseY <= iY + 13;
                if (iHover) {
                    List<String> tip = List.of(
                        "\u00a7c\u00a7l" + n.type.getName(),
                        "\u00a77at " + java.time.Instant.ofEpochMilli(n.bornAt)
                            .toString().substring(11, 19) + " UTC",
                        "\u00a78click \u2317 to copy the full message");
                    VoidRender.tooltip(context, mc.textRenderer, tip,
                        (int) lastMouseX + 12, (int) lastMouseY + 8);
                }
            }

            // time-remaining hairline
            float progress = (float) n.ticksRemaining / displayDuration;
            int progressWidth = (int) ((notifWidth - 20) * progress);
            context.fill(x + 10, ny + notifHeight - 5, x + 10 + progressWidth, ny + notifHeight - 4,
                VoidRender.withAlpha(n.type.getRenderColor(), (int) (110 * alpha)));

            // Batch 3: COPY button on every toast (so error messages can be shared)
            int copyW = 14;
            int copyX = x + notifWidth - 16 - copyW - 4;
            int copyY = ny + 4;
            boolean copyHover = lastMouseX >= copyX && lastMouseX <= copyX + copyW
                && lastMouseY >= copyY && lastMouseY <= copyY + 12;
            int copyA = (int) (a * (copyHover ? 1.0f : 0.55f));
            context.drawTextWithShadow(mc.textRenderer, Text.of("§7⧉"),
                copyX + 3, copyY + 1,
                VoidRender.withAlpha(copyHover ? VoidRender.TEXT : VoidRender.TEXT_3, copyA));
            n.copyBounds = new int[]{copyX, copyY, copyW, 12};

            // Batch 6: X dismiss button (top-right of toast)
            int dismissX = x + notifWidth - 16;
            int dismissY = ny + 4;
            boolean dismissHover = lastMouseX >= dismissX && lastMouseX <= dismissX + 12
                && lastMouseY >= dismissY && lastMouseY <= dismissY + 12;
            int dismissA = (int) (a * (dismissHover ? 1.0f : 0.55f));
            context.drawTextWithShadow(mc.textRenderer, Text.of("§7✕"),
                dismissX + 2, dismissY + 1,
                VoidRender.withAlpha(dismissHover ? VoidRender.TEXT : VoidRender.TEXT_3, dismissA));
            n.dismissBounds = new int[]{dismissX, dismissY, 12, 12};

            y += notifHeight + 5;
        }
    }

    /** Last known mouse coords (set by mixin/handshake; not all callers wire this). */
    private double lastMouseX = -1;
    private double lastMouseY = -1;
    public void setMousePos(double mx, double my) { lastMouseX = mx; lastMouseY = my; }

    /** Click-test for dismiss buttons. Returns the dismissed notification's id, or -1. */
    public int onMouseClick(double mx, double my) {
        for (int i = 0; i < notifications.size(); i++) {
            Notification n = notifications.get(i);
            if (n.dismissBounds == null) continue;
            int[] b = n.dismissBounds;
            if (mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3]) {
                int id = n.id;
                notifications.remove(i);
                return id;
            }
        }
        return -1;
    }

    /** Click-test for COPY buttons. Returns the copied message, or null. */
    public String onCopyClick(double mx, double my) {
        for (Notification n : notifications) {
            if (n.copyBounds == null) continue;
            int[] b = n.copyBounds;
            if (mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3]) {
                return n.message;
            }
        }
        return null;
    }

    public void addNotification(String message, NotificationType type) {
        // oldest sinks out first when the stack overflows
        while (notifications.size() >= maxNotifications) {
            notifications.remove(0);
        }

        Notification notification = new Notification(nextId++, message, type, displayDuration);
        notifications.add(notification);
        VoidMotion.restart("toast:" + notification.id);
        VoidMotion.restart("toastb:" + notification.id);

        SoundManager soundManager = SoundManager.getInstance();
        switch (type) {
            case SUCCESS -> soundManager.playSuccess();
            case WARNING -> soundManager.playWarning();
            case ERROR -> soundManager.playError();
            default -> {}
        }

        // Batch 3: track recent errors
        if (type == NotificationType.ERROR) {
            synchronized (recentErrors) {
                if (recentErrors.size() >= MAX_RECENT_ERRORS) recentErrors.removeLast();
                recentErrors.addFirst(message);
            }
        }

        VoidClientMod.LOGGER.info(type.name() + ": " + message);
    }

    public void info(String message) {
        addNotification(message, NotificationType.INFO);
    }

    public void success(String message) {
        addNotification(message, NotificationType.SUCCESS);
    }

    public void warning(String message) {
        addNotification(message, NotificationType.WARNING);
    }

    public void error(String message) {
        addNotification(message, NotificationType.ERROR);
    }

    public void clear() {
        notifications.clear();
    }

    /** Batch 3: most recent N error messages, newest first. */
    public java.util.List<String> getLastErrors(int n) {
        // OBSIDIAN_HAND Wave 5 (LANTERN): ArrayDeque is not thread-safe; the
        // error() write path and this read can race (render thread vs chat
        // thread). Snapshot under the same monitor the writer uses.
        java.util.List<String> out;
        synchronized (recentErrors) {
            out = new java.util.ArrayList<>(recentErrors);
        }
        if (out.size() > n) return out.subList(0, n);
        return out;
    }

    private static class Notification {
        final int id;
        final String message;
        final NotificationType type;
        final long bornAt = System.currentTimeMillis();
        int ticksRemaining;
        int[] dismissBounds = null;
        int[] copyBounds = null;

        Notification(int id, String message, NotificationType type, int duration) {
            this.id = id;
            this.message = message;
            this.type = type;
            this.ticksRemaining = duration;
        }
    }

    public enum NotificationType {
        INFO("\u00a77i", "Info", 0xFF9BA6C2),
        SUCCESS("\u00a7a+", "Success", 0xFF00E676),
        WARNING("\u00a7e!", "Warning", 0xFFFFB300),
        ERROR("\u00a7cx", "Error", 0xFFFF3B5C);

        final String icon;
        final String name;
        final int color;

        NotificationType(String icon, String name, int color) {
            this.icon = icon;
            this.name = name;
            this.color = color;
        }

        public String getIcon() { return icon; }
        public String getName() { return name; }
        public int getColor() { return color; }

        /**
         * GLASS_MARROW Vein 5 (PALM): the color used for rendering — the raw
         * enum color routed through the accessibility palette so colorblind
         * and high-contrast modes remap the signal trio (OK/WARN/ERROR)
         * everywhere notifications appear (border, icon, progress line).
         */
        public int getRenderColor() {
            return com.voidclient.ui.render.AccessibilityPalette.signal(color);
        }
    }
}
