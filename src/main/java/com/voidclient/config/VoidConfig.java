package com.voidclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import com.voidclient.module.ModuleSetting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class VoidConfig {
    
    private static VoidConfig instance;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    public int configVersion = 3; // Sprint 8: config migration version
    // General
    public boolean enabled = true;
    public boolean showNotifications = true;
    public boolean showHud = true;
    // Phase 2 ULTIMATE engines — bypass toggles (default off, zero overhead)
    public boolean packetDisablerEnabled = false;
    public boolean tickPerfectMotionEnabled = false;
    public boolean silentAuraEnabled = false;
    public boolean protocolSpooferEnabled = false;
    public String spoofedBrand = "vanilla";

    // Phase 4A: LLM-Enhanced Decision (optional, launcher-gated, zero overhead when disabled)
    public boolean llmEnabled = false;
    public String llmModel = "qwen2.5:1.5b";
    public String llmEndpoint = "http://localhost:11434";
    
    // Safety
    public SafetyConfig safety = new SafetyConfig();
    public AutomationConfig automation = new AutomationConfig();
    
    // Per-module hotkeys: moduleName -> GLFW keycode (Phase 1.3)
    public Map<String, Integer> moduleHotkeys = new HashMap<>();
    
    // Draggable HUD panel positions (Phase 1.4): panelId -> {x, y}
    public Map<String, int[]> hudPanelPositions = new HashMap<>();
    
    // Per-module settings: moduleName -> { settingId -> value }
    private transient Map<String, JsonObject> moduleSettings = new HashMap<>();
    
    public static class SafetyConfig {
        public boolean enabled = true;
        public boolean lavaDetection = true;
        public boolean fallPrevention = true;
        public boolean mobAvoidance = true;
        public float healthThreshold = 0.2f;
        public boolean autoEat = true;
        public boolean autoTotem = true;
    }
    
    public static class AutomationConfig {
        public boolean antiDetection = true;
        public boolean humanLikeTiming = true;
        public int minDelay = 50;
        public int maxDelay = 200;
        public boolean autoSwapTools = true;
    }
    
    private VoidConfig() {}
    
    private static Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/config.json");
    }
    
    private static Path getModuleSettingsPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/module_settings.json");
    }
    
    public static VoidConfig load() {
        Path path = getConfigPath();
        try {
            if (Files.exists(path)) {
                String json = Files.readString(path);
                JsonObject raw = GSON.fromJson(json, JsonObject.class);
                int version = raw != null && raw.has("configVersion") ? raw.get("configVersion").getAsInt() : 1;
                if (version < 3) {
                    VoidClientMod.LOGGER.info("Migrating config v" + version + " -> v3");
                    // v1->v2: added hudPanelPositions, v2->v3: added moduleHotkeys, configVersion
                    instance = GSON.fromJson(json, VoidConfig.class);
                    if (instance.hudPanelPositions == null) instance.hudPanelPositions = new HashMap<>();
                    if (instance.moduleHotkeys == null) instance.moduleHotkeys = new HashMap<>();
                    instance.configVersion = 3;
                    instance.save();
                    VoidClientMod.LOGGER.info("Config migrated to v3");
                } else {
                    instance = GSON.fromJson(json, VoidConfig.class);
                    VoidClientMod.LOGGER.info("Config loaded v" + version);
                }
            } else {
                instance = new VoidConfig();
                instance.save();
                VoidClientMod.LOGGER.info("Created default config v3");
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to load config (fallback to default)", e);
            instance = new VoidConfig();
            // Graceful fallback: don't crash, use defaults
            try {
                // Backup corrupted config
                Path path2 = getConfigPath();
                if (Files.exists(path2)) Files.move(path2, path2.resolveSibling("config.json.corrupted." + System.currentTimeMillis()));
            } catch (Exception ignored) {}
        }
        
        // Load per-module settings
        instance.loadModuleSettings();
        
        return instance;
    }
    
    public void save() {
        try {
            Path path = getConfigPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this));
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to save config", e);
        }
        saveModuleSettings();
    }
    
    // --- Per-module settings persistence ---
    
    private void loadModuleSettings() {
        moduleSettings = new HashMap<>();
        Path path = getModuleSettingsPath();
        try {
            if (Files.exists(path)) {
                String json = Files.readString(path);
                JsonObject root = GSON.fromJson(json, JsonObject.class);
                if (root != null) {
                    for (String key : root.keySet()) {
                        moduleSettings.put(key, root.getAsJsonObject(key));
                    }
                }
                VoidClientMod.LOGGER.info("Module settings loaded (" + moduleSettings.size() + " modules)");
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to load module settings", e);
        }
        
        // Apply saved settings to all modules
        for (Module module : ModuleManager.getInstance().getModules()) {
            applyModuleSettings(module);
        }
    }
    
    private void saveModuleSettings() {
        // Collect current settings from all modules
        JsonObject root = new JsonObject();
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject moduleObj = new JsonObject();
            for (ModuleSetting setting : module.getSettings()) {
                moduleObj.add(setting.getId(), setting.toJson());
            }
            if (!module.getSettings().isEmpty()) {
                root.add(module.getName(), moduleObj);
            }
        }
        
        Path path = getModuleSettingsPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root));
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to save module settings", e);
        }
    }
    
    /** Apply saved settings to a single module */
    public void applyModuleSettings(Module module) {
        JsonObject saved = moduleSettings.get(module.getName());
        if (saved == null) return;
        
        for (ModuleSetting setting : module.getSettings()) {
            if (saved.has(setting.getId())) {
                setting.fromJson(saved.getAsJsonObject(setting.getId()));
            }
        }
    }
    
    /** Called when a module setting is changed in the UI */
    public void onModuleSettingChanged(Module module) {
        saveModuleSettings();
    }
    
    public static VoidConfig getInstance() {
        if (instance == null) instance = load();
        return instance;
    }
    
    public void reset() {
        safety = new SafetyConfig();
        automation = new AutomationConfig();
        enabled = true;
        showNotifications = true;
        showHud = true;
        moduleSettings.clear();
        save();
    }
}
