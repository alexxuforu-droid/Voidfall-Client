package com.voidclient.ui.domain;

import java.util.List;

/**
 * Immutable UI-facing description of a module.
 *
 * The renderer should not need to know about the mutable module lifecycle or
 * Minecraft objects. Keeping this value object small also makes the module
 * list and HUD straightforward to test without booting a client.
 */
public record ModuleSnapshot(
    String id,
    String name,
    String description,
    String category,
    String categoryIcon,
    String status,
    boolean enabled,
    boolean paused,
    int settingCount,
    List<SettingSnapshot> settings,
    ModuleLifecycle lifecycle,
    boolean dependenciesMet,
    String dependencyMessage,
    int powerLevel,
    int effectivePower
) {
    public ModuleSnapshot {
        id = requireText(id, "id");
        name = requireText(name, "name");
        description = description == null ? "" : description;
        category = requireText(category, "category");
        categoryIcon = categoryIcon == null ? "" : categoryIcon;
        status = requireText(status, "status");
        if (settingCount < 0) {
            throw new IllegalArgumentException("settingCount cannot be negative");
        }
        settings = settings == null ? List.of() : List.copyOf(settings);
        lifecycle = lifecycle == null ? ModuleLifecycle.from(enabled, paused, !dependenciesMet) : lifecycle;
        dependencyMessage = dependencyMessage == null ? "" : dependencyMessage;
        powerLevel = Math.max(0, Math.min(5, powerLevel));
        effectivePower = Math.max(0, Math.min(5, effectivePower));
    }

    public static ModuleSnapshot from(ModuleView module) {
        if (module == null) {
            throw new IllegalArgumentException("module cannot be null");
        }
        return new ModuleSnapshot(
            stableId(module.name()),
            module.name(),
            module.description(),
            module.category(),
            module.categoryIcon(),
            module.status(),
            module.enabled(),
            module.paused(),
            module.settingCount(),
            module.settings().stream().map(SettingSnapshot::from).toList(),
            module.lifecycle(),
            module.dependenciesMet(),
            module.dependencyMessage(),
            module.powerLevel(),
            module.effectivePower()
        );
    }

    public boolean running() {
        return enabled && !paused;
    }

    public boolean hasSettings() {
        return settingCount > 0;
    }

    /** Stable lookup key shared by UI search, profiles, and command aliases. */
    public static String stableId(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " cannot be blank");
        }
        return value;
    }
}
