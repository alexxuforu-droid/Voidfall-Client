package com.voidclient.ui.application;

import com.voidclient.ui.domain.ModuleSnapshot;

import java.util.List;

/** Application contract used by screens; Minecraft-backed implementations live in adapters. */
public interface ModuleFacade {
    List<ModuleSnapshot> snapshot();
    List<ModuleSnapshot> activeSnapshot();
    int activeCount();
    int pausedCount();
    int totalCount();
    void enable(String name);
    void disable(String name);
    void toggle(String name);
    void stopAll();
    boolean incrementSetting(String moduleName, String settingId, int direction);
    boolean setSlider(String moduleName, String settingId, float value);
    boolean selectDropdown(String moduleName, String settingId, int index);
}
