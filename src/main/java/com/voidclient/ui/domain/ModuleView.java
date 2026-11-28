package com.voidclient.ui.domain;

import java.util.List;

/** Minimal read-only shape needed to build a UI module snapshot. */
public interface ModuleView {
    String name();
    String description();
    String category();
    String categoryIcon();
    String status();
    boolean enabled();
    boolean paused();
    int settingCount();

    default List<SettingView> settings() { return List.of(); }

    default boolean dependenciesMet() { return true; }
    default String dependencyMessage() { return ""; }
    default ModuleLifecycle lifecycle() {
        return ModuleLifecycle.from(enabled(), paused(), !dependenciesMet());
    }
    /** 7.0.0: power for the HUD pips (0 = dormant, 5 = godlike). */
    default int powerLevel() { return 3; }
    /** 7.0.0: the anti-detection-capped level actually in effect. */
    default int effectivePower() { return powerLevel(); }
}
