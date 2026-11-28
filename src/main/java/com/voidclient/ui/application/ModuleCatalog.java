package com.voidclient.ui.application;

import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.module.ModuleSetting;
import com.voidclient.ui.domain.ModuleView;
import com.voidclient.ui.domain.ModuleSnapshot;
import com.voidclient.ui.domain.SettingType;
import com.voidclient.ui.domain.SettingView;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Presentation-safe adapter around the mutable module registry.
 *
 * Screens consume snapshots and intent-like operations through this boundary;
 * they do not reach into ModuleManager collections or module implementations.
 */
public final class ModuleCatalog implements ModuleFacade {
    private final ModuleManager modules;

    public ModuleCatalog(ModuleManager modules) {
        if (modules == null) {
            throw new IllegalArgumentException("modules cannot be null");
        }
        this.modules = modules;
    }

    public List<ModuleSnapshot> snapshot() {
        return modules.getModules().stream().map(ModuleCatalog::viewOf).map(ModuleSnapshot::from).toList();
    }

    public List<ModuleSnapshot> activeSnapshot() {
        return modules.getActiveModules().stream().map(ModuleCatalog::viewOf).map(ModuleSnapshot::from).toList();
    }

    public Optional<ModuleSnapshot> find(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        String idNeedle = ModuleSnapshot.stableId(query);
        return modules.getModules().stream()
            .filter(module -> module.getName().toLowerCase(Locale.ROOT).contains(needle)
                || ModuleSnapshot.stableId(module.getName()).contains(idNeedle))
            .findFirst()
            .map(ModuleCatalog::viewOf)
            .map(ModuleSnapshot::from);
    }

    public int activeCount() {
        return modules.getActiveCount();
    }

    public int pausedCount() {
        return modules.getPausedCount();
    }

    public int totalCount() {
        return modules.getModules().size();
    }

    public void enable(String name) {
        modules.enableModule(name);
    }

    public void disable(String name) {
        modules.disableModule(name);
    }

    public void toggle(String name) {
        modules.toggleModule(name);
    }

    public void stopAll() {
        modules.stopAll();
    }

    @Override
    public boolean incrementSetting(String moduleName, String settingId, int direction) {
        ModuleSetting setting = setting(moduleName, settingId);
        if (setting == null || direction == 0) return false;
        if (direction > 0) setting.increment(); else setting.decrement();
        persistSetting(moduleName);
        return true;
    }

    @Override
    public boolean setSlider(String moduleName, String settingId, float value) {
        ModuleSetting setting = setting(moduleName, settingId);
        if (setting == null || setting.getType() != ModuleSetting.Type.SLIDER) return false;
        setting.setSlider(value);
        persistSetting(moduleName);
        return true;
    }

    @Override
    public boolean selectDropdown(String moduleName, String settingId, int index) {
        ModuleSetting setting = setting(moduleName, settingId);
        if (setting == null || setting.getType() != ModuleSetting.Type.DROPDOWN) return false;
        setting.setDropdownIndex(index);
        persistSetting(moduleName);
        return true;
    }

    private ModuleSetting setting(String moduleName, String settingId) {
        if (moduleName == null || settingId == null) return null;
        Module module = modules.getModule(moduleName);
        if (module == null) return null;
        return module.getSetting(settingId);
    }

    private void persistSetting(String moduleName) {
        Module module = modules.getModule(moduleName);
        if (module != null) VoidConfig.getInstance().onModuleSettingChanged(module);
    }

    private static ModuleView viewOf(Module module) {
        if (module == null) {
            throw new IllegalArgumentException("module cannot be null");
        }
        return new ModuleView() {
            @Override public String name() { return module.getName(); }
            @Override public String description() { return module.getDescription(); }
            @Override public String category() { return module.getCategory().getName(); }
            @Override public String categoryIcon() { return module.getCategory().getIcon(); }
            @Override public String status() { return module.getStatus(); }
            @Override public boolean enabled() { return module.isEnabled(); }
            @Override public boolean paused() { return module.isPaused(); }
            @Override public int settingCount() { return module.getSettings().size(); }
            @Override public List<SettingView> settings() {
                return module.getSettings().stream().map(ModuleCatalog::settingViewOf).toList();
            }
            @Override public boolean dependenciesMet() { return module.areDependenciesMet(); }
            @Override public String dependencyMessage() { return module.getFailedDependencyDesc(); }
            @Override public int powerLevel() { return module.getPowerLevel(); }
            @Override public int effectivePower() { return module.getEffectivePowerLevel(); }
        };
    }

    private static SettingView settingViewOf(ModuleSetting setting) {
        return new SettingView() {
            @Override public String id() { return setting.getId(); }
            @Override public String label() { return setting.getLabel(); }
            @Override public String description() { return setting.getDescription(); }
            @Override public SettingType type() {
                return switch (setting.getType()) {
                    case TOGGLE -> SettingType.TOGGLE;
                    case SLIDER -> SettingType.SLIDER;
                    case NUMBER -> SettingType.NUMBER;
                    case DROPDOWN -> SettingType.DROPDOWN;
                    case TEXT -> SettingType.TEXT;
                };
            }
            @Override public boolean toggleValue() { return setting.getToggle(); }
            @Override public float sliderValue() { return setting.getSlider(); }
            @Override public float sliderMin() { return setting.getSliderMin(); }
            @Override public float sliderMax() { return setting.getSliderMax(); }
            @Override public float sliderStep() { return setting.getSliderStep(); }
            @Override public int numberValue() { return setting.getNumber(); }
            @Override public int numberMin() { return setting.getNumberMin(); }
            @Override public int numberMax() { return setting.getNumberMax(); }
            @Override public String[] dropdownOptions() { return setting.getDropdownOptions(); }
            @Override public int dropdownIndex() { return setting.getDropdownIndex(); }
            @Override public String textValue() { return setting.getStringValue(); }
            @Override public String displayValue() { return setting.getDisplayValue(); }
        };
    }
}
