package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Conditional triggers system (Phase 2.1): "If X then Y" automation rules.
 * Examples: "If inventory > 90% full, run Deposit module"
 *           "If health < 20%, enable AutoEat"
 *           "If in nether, enable PiglinBarter"
 */
public class ConditionalTriggerEngine {

    private static ConditionalTriggerEngine instance;

    private final List<Trigger> triggers = new ArrayList<>();
    private final Map<String, BooleanSupplier> conditionRegistry = new HashMap<>();
    private final Map<String, Runnable> actionRegistry = new HashMap<>();

    private ConditionalTriggerEngine() {
        registerDefaultConditions();
        registerDefaultActions();
    }

    public static ConditionalTriggerEngine getInstance() {
        if (instance == null) {
            instance = new ConditionalTriggerEngine();
        }
        return instance;
    }

    public void tick() {
        for (Trigger trigger : triggers) {
            if (!trigger.enabled) continue;
            
            try {
                if (trigger.condition.getAsBoolean()) {
                    long now = System.currentTimeMillis();
                    if (now - trigger.lastActivated >= trigger.cooldownMs) {
                        trigger.action.run();
                        trigger.lastActivated = now;
                        VoidClientMod.LOGGER.debug("Trigger fired: " + trigger.name);
                    }
                }
            } catch (Exception e) {
                VoidClientMod.LOGGER.error("Trigger error: " + trigger.name, e);
            }
        }
    }

    public void addTrigger(String name, String conditionKey, String actionKey, long cooldownMs) {
        BooleanSupplier condition = conditionRegistry.get(conditionKey);
        Runnable action = actionRegistry.get(actionKey);
        
        if (condition == null) {
            VoidClientMod.LOGGER.warn("Unknown condition: " + conditionKey);
            return;
        }
        if (action == null) {
            VoidClientMod.LOGGER.warn("Unknown action: " + actionKey);
            return;
        }
        
        triggers.add(new Trigger(name, condition, action, cooldownMs));
        VoidClientMod.LOGGER.info("Registered trigger: " + name + " (" + conditionKey + " -> " + actionKey + ")");
    }

    public void removeTrigger(String name) {
        triggers.removeIf(t -> t.name.equals(name));
    }

    public void clearTriggers() {
        triggers.clear();
    }

    public List<Trigger> getTriggers() {
        return Collections.unmodifiableList(triggers);
    }

    public void registerCondition(String key, BooleanSupplier supplier) {
        conditionRegistry.put(key, supplier);
    }

    public void registerAction(String key, Runnable runnable) {
        actionRegistry.put(key, runnable);
    }

    private void registerDefaultConditions() {
        // Inventory conditions
        registerCondition("inventory_full_90", () -> {
            var inv = InventoryManager.getInstance();
            return inv.getFreeSlots() <= 3; // ~90% full (36 slots)
        });
        registerCondition("inventory_full_80", () -> {
            var inv = InventoryManager.getInstance();
            return inv.getFreeSlots() <= 7; // ~80% full
        });
        registerCondition("inventory_full_50", () -> {
            var inv = InventoryManager.getInstance();
            return inv.getFreeSlots() <= 18; // ~50% full
        });
        registerCondition("has_food", InventoryManager.getInstance()::hasFood);
        registerCondition("low_health_50", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            return player != null && player.getHealth() / player.getMaxHealth() < 0.5f;
        });
        registerCondition("low_health_20", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            return player != null && player.getHealth() / player.getMaxHealth() < 0.2f;
        });
        registerCondition("in_nether", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            return player != null && player.getWorld().getRegistryKey() == net.minecraft.world.World.NETHER;
        });
        registerCondition("in_end", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            return player != null && player.getWorld().getRegistryKey() == net.minecraft.world.World.END;
        });
        registerCondition("daytime", () -> {
            var world = net.minecraft.client.MinecraftClient.getInstance().world;
            return world != null && world.isDay();
        });
        registerCondition("nighttime", () -> {
            var world = net.minecraft.client.MinecraftClient.getInstance().world;
            return world != null && !world.isDay();
        });
        registerCondition("holding_pickaxe", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            if (player == null) return false;
            var stack = player.getMainHandStack();
            return stack.getItem() instanceof net.minecraft.item.PickaxeItem;
        });
        registerCondition("holding_sword", () -> {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            if (player == null) return false;
            var stack = player.getMainHandStack();
            return stack.getItem() instanceof net.minecraft.item.SwordItem;
        });
    }

    private void registerDefaultActions() {
        // Module enable/disable actions
        for (Module module : ModuleManager.getInstance().getModules()) {
            String name = module.getName();
            registerAction("enable_" + name.toLowerCase().replace(" ", "_"), () -> module.enable());
            registerAction("disable_" + name.toLowerCase().replace(" ", "_"), () -> module.disable());
            registerAction("toggle_" + name.toLowerCase().replace(" ", "_"), () -> module.toggle());
        }
        
        // Common module shortcuts
        registerAction("enable_deposit", () -> ModuleManager.getInstance().enableModule("Deposit"));
        registerAction("enable_autoeat", () -> ModuleManager.getInstance().enableModule("Auto Eat"));
        registerAction("enable_autototem", () -> ModuleManager.getInstance().enableModule("Auto Totem"));
        registerAction("enable_autoshield", () -> ModuleManager.getInstance().enableModule("Auto Shield"));
        registerAction("stop_all", ModuleManager.getInstance()::stopAll);
        registerAction("pause_all", ModuleManager.getInstance()::pauseAll);
    }

    public static class Trigger {
        public final String name;
        public final BooleanSupplier condition;
        public final Runnable action;
        public final long cooldownMs;
        public boolean enabled = true;
        public long lastActivated = 0;

        public Trigger(String name, BooleanSupplier condition, Runnable action, long cooldownMs) {
            this.name = name;
            this.condition = condition;
            this.action = action;
            this.cooldownMs = cooldownMs;
        }
    }
}