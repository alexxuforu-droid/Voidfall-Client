package com.voidclient.notification;

import com.voidclient.VoidClientMod;
import com.voidclient.ui.render.VoidRender;
import com.voidclient.ui.sound.SoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class NotificationManager {
    
    private static NotificationManager instance;
    
    private List<Notification> notifications;
    private int maxNotifications = 5;
    private int displayDuration = 200; // ticks (10 seconds)
    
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
            Notification notification = iterator.next();
            notification.ticksRemaining--;
            
            // Update animation using normalized progress
            float progress = (float) notification.ticksRemaining / displayDuration;
            if (progress > 0.9f) {
                // Slide in and fade in (first 10% of life)
                float fadeIn = 1.0f - ((progress - 0.9f) / 0.1f);
                notification.alpha = Math.min(1.0f, fadeIn * 10.0f);
                notification.slideX = (int)(30 * (1.0f - fadeIn * 10.0f));
            } else if (progress < 0.1f) {
                // Slide out and fade out (last 10% of life)
                float fadeOut = progress / 0.1f;
                notification.alpha = Math.max(0, fadeOut);
                notification.slideX = (int)(30 * (1.0f - fadeOut));
            } else {
                notification.alpha = 1.0f;
                notification.slideX = 0;
            }
            
            if (notification.ticksRemaining <= 0) {
                iterator.remove();
            }
        }
    }
    
    public void render(DrawContext context) {
        if (notifications.isEmpty()) return;
        
        int y = 50;
        int screenWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
        
        for (Notification notification : notifications) {
            if (notification.alpha <= 0) continue;
            
            int notifWidth = 250;
            int notifHeight = 35;
            int notifX = screenWidth - notifWidth - 10 + (int) notification.slideX;
            
            // Background
            int bgColor = VoidRender.withAlpha(VoidRender.COLOR_SURFACE, (int) (220 * notification.alpha));
            int borderColor = VoidRender.withAlpha(notification.getType().getColor(), (int) (255 * notification.alpha));
            
            VoidRender.drawRoundedRectWithBorder(context, notifX, y, notifWidth, notifHeight, 8, bgColor, borderColor);
            
            // Glow effect
            if (notification.alpha > 0.5f) {
                VoidRender.drawGlowBorder(context, notifX, y, notifWidth, notifHeight, 
                    notification.getType().getColor(), notification.alpha * 0.2f);
            }
            
            // Icon
            String icon = notification.getType().getIcon();
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.of(icon), notifX + 10, y + 10, VoidRender.withAlpha(0xFFFFFF, (int) (255 * notification.alpha)));
            
            // Message
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.of(notification.getMessage()), notifX + 30, y + 10, 
                VoidRender.withAlpha(0xFFFFFF, (int) (255 * notification.alpha)));
            
            // Progress bar (time remaining)
            float progress = (float) notification.ticksRemaining / displayDuration;
            int progressWidth = (int) ((notifWidth - 20) * progress);
            int progressColor = VoidRender.withAlpha(notification.getType().getColor(), (int) (100 * notification.alpha));
            context.fill(notifX + 10, y + notifHeight - 5, notifX + 10 + progressWidth, y + notifHeight - 3, progressColor);
            
            y += notifHeight + 5;
        }
    }
    
    public void addNotification(String message, NotificationType type) {
        // Remove oldest if too many
        while (notifications.size() >= maxNotifications) {
            notifications.remove(0);
        }
        
        Notification notification = new Notification(message, type, displayDuration);
        notifications.add(notification);
        
        // Play sound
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
    
    // Notification class with animation state
    private static class Notification {
        private String message;
        private NotificationType type;
        private int ticksRemaining;
        private float alpha;
        private float slideX;
        
        public Notification(String message, NotificationType type, int duration) {
            this.message = message;
            this.type = type;
            this.ticksRemaining = duration;
            this.alpha = 0;
            this.slideX = 30; // Start off-screen
        }
        
        public String getMessage() {
            return message;
        }
        
        public NotificationType getType() {
            return type;
        }
    }
    
    // Notification type enum
    public enum NotificationType {
        INFO("§7ℹ", "Info", 0x888888),
        SUCCESS("§a✓", "Success", 0x00FF88),
        WARNING("§e⚠", "Warning", 0xFFAA00),
        ERROR("§c✗", "Error", 0xFF0044);
        
        private final String icon;
        private final String name;
        private final int color;
        
        NotificationType(String icon, String name, int color) {
            this.icon = icon;
            this.name = name;
            this.color = color;
        }
        
        public String getIcon() {
            return icon;
        }
        
        public String getName() {
            return name;
        }
        
        public int getColor() {
            return color;
        }
    }
}
