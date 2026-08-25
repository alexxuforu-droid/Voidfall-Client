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
            int borderColor = VoidRender.withAlpha(n.type.color, a);

            VoidRender.chamferPanel(context, x, ny, notifWidth, notifHeight, 5, bgColor, borderColor);
            if (alpha > 0.6f) {
                VoidRender.brackets(context, x - 1, ny - 1, notifWidth + 2, notifHeight + 2, 7,
                    n.type.color, VoidMotion.fallIn("toastb:" + n.id, 40L, 200L));
            }

            context.drawTextWithShadow(mc.textRenderer,
                Text.of(n.type.icon), x + 10, ny + 10, VoidRender.withAlpha(n.type.color, a));
            context.drawTextWithShadow(mc.textRenderer,
                Text.of(n.message), x + 30, ny + 13, VoidRender.withAlpha(VoidRender.TEXT, a));

            // time-remaining hairline
            float progress = (float) n.ticksRemaining / displayDuration;
            int progressWidth = (int) ((notifWidth - 20) * progress);
            context.fill(x + 10, ny + notifHeight - 5, x + 10 + progressWidth, ny + notifHeight - 4,
                VoidRender.withAlpha(n.type.color, (int) (110 * alpha)));

            y += notifHeight + 5;
        }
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

    private static class Notification {
        final int id;
        final String message;
        final NotificationType type;
        final long bornAt = System.currentTimeMillis();
        int ticksRemaining;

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
    }
}
