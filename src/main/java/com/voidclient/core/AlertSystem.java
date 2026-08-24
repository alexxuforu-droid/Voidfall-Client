package com.voidclient.core;

import com.voidclient.VoidClientMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Alert System - Sound and chat alerts for various events.
 */
public class AlertSystem {

    private static AlertSystem instance;

    private boolean enabled = true;
    private List<AlertTrigger> triggers = new ArrayList<>();

    public enum AlertType { SOUND, CHAT, TITLE, ALL }
    public enum EventType {
        SPAWNER_FOUND, ORE_NEARBY, HOSTILE_NEARBY, HEALTH_LOW,
        INVENTORY_FULL, TOOL_BROKEN, MODULE_DONE, DANGER_DETECTED
    }

    private static class AlertTrigger {
        EventType eventType;
        AlertType alertType;
        boolean enabled;
        String message;
        float volume;

        AlertTrigger(EventType event, AlertType alert, String msg, float vol) {
            this.eventType = event;
            this.alertType = alert;
            this.message = msg;
            this.volume = vol;
            this.enabled = true;
        }
    }

    private AlertSystem() {
        triggers.add(new AlertTrigger(EventType.SPAWNER_FOUND, AlertType.ALL, "Spawner found!", 0.8f));
        triggers.add(new AlertTrigger(EventType.HEALTH_LOW, AlertType.ALL, "Health low!", 1.0f));
        triggers.add(new AlertTrigger(EventType.INVENTORY_FULL, AlertType.CHAT, "Inventory full!", 0.6f));
        triggers.add(new AlertTrigger(EventType.TOOL_BROKEN, AlertType.ALL, "Tool broke!", 0.9f));
        triggers.add(new AlertTrigger(EventType.DANGER_DETECTED, AlertType.ALL, "Danger detected!", 1.0f));
        triggers.add(new AlertTrigger(EventType.MODULE_DONE, AlertType.CHAT, "Module finished!", 0.5f));
    }

    public static AlertSystem getInstance() {
        if (instance == null) instance = new AlertSystem();
        return instance;
    }

    public void triggerAlert(EventType event) {
        if (!enabled) return;
        for (AlertTrigger trigger : triggers) {
            if (trigger.eventType == event && trigger.enabled) executeAlert(trigger);
        }
    }

    public void triggerAlert(EventType event, String customMessage) {
        if (!enabled) return;
        for (AlertTrigger trigger : triggers) {
            if (trigger.eventType == event && trigger.enabled) {
                executeAlert(new AlertTrigger(trigger.eventType, trigger.alertType, customMessage, trigger.volume));
            }
        }
    }

    private void executeAlert(AlertTrigger trigger) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return;

        if (trigger.alertType == AlertType.SOUND || trigger.alertType == AlertType.ALL) {
            playEventSound(player, trigger.eventType, trigger.volume);
        }
        if (trigger.alertType == AlertType.CHAT || trigger.alertType == AlertType.ALL) {
            player.sendMessage(Text.of("[Void] " + trigger.message), false);
        }
    }

    /** Safely extract SoundEvent from either SoundEvent or RegistryEntry.Reference */
    private SoundEvent resolve(Object obj) {
        if (obj instanceof SoundEvent se) return se;
        try {
            var ref = (net.minecraft.registry.entry.RegistryEntry.Reference<?>) obj;
            Object val = ref.value();
            if (val instanceof SoundEvent se2) return se2;
        } catch (Exception ignored) {}
        return SoundEvents.UI_BUTTON_CLICK.value();
    }

    private void playEventSound(ClientPlayerEntity player, EventType event, float volume) {
        SoundEvent sound = switch (event) {
            case SPAWNER_FOUND -> resolve(SoundEvents.BLOCK_NOTE_BLOCK_PLING);
            case HEALTH_LOW -> resolve(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP);
            case INVENTORY_FULL -> resolve(SoundEvents.BLOCK_CHEST_CLOSE);
            case TOOL_BROKEN -> resolve(SoundEvents.ENTITY_ITEM_BREAK);
            case DANGER_DETECTED -> resolve(SoundEvents.ENTITY_WITHER_HURT);
            default -> resolve(SoundEvents.UI_BUTTON_CLICK);
        };
        player.playSound(sound, volume, 1.0f);
    }

    public void setTriggerEnabled(EventType event, boolean enabled) {
        for (AlertTrigger trigger : triggers) {
            if (trigger.eventType == event) trigger.enabled = enabled;
        }
    }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isEnabled() { return enabled; }
}
