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
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    public int configVersion = 5; // GLASS_MARROW Vein 4 (TIDE): module settings merged into config.json
    // General
    public boolean enabled = true;
    public boolean showNotifications = true;
    public boolean showHud = true;
    /** Player-facing visual controls. Maximum quality remains the default. */
    public VisualConfig visuals = new VisualConfig();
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
    /** GPU backend selection. Persisted for the launcher's reference; the mod does
     *  not directly launch Ollama. "auto" lets Ollama detect, "cpu" forces CPU,
     *  "cuda" / "rocm" / "vulkan" select a specific backend. */
    public String llmGpuMode = "auto";
    /** Layers to offload. -1 = all, 0 = none (CPU only), N = first N layers. */
    public int llmGpuLayers = -1;
    /** Player instructions from the launcher's AI Studio (llm.json
     * userPreamble, <= 2000 chars). Appended verbatim to every system
     * prompt under "# Player instructions". */
    public String llmUserPreamble = "";
    
    // Phase 4C: Swarm Coordination (opt-in, zero overhead when disabled)
    public boolean swarmEnabled = false;
    public int swarmMaxVirtualBots = 8;
    public int swarmBotTickBudget = 1;
    /** P3.5: SwarmComms' 25.6s realism delay — OFF by default (honest mode). */
    public boolean swarmCommsDelay = false;
    public int swarmCommsDelayTicks = 512;
    public int swarmMemoryCapacity = 1000;

    // PH10 10.6 - Theme Editor
    public ThemeConfig theme = new ThemeConfig();

    // Safety
    public SafetyConfig safety = new SafetyConfig();
    public AutomationConfig automation = new AutomationConfig();
    /** 5.1.0: CombatGuard — modules turn ON when attacked (never off). */
    public CombatGuardConfig combatGuard = new CombatGuardConfig();
    
    // Per-module hotkeys: moduleName -> GLFW keycode (Phase 1.3)
    public Map<String, Integer> moduleHotkeys = new HashMap<>();

    // Browser panel persisted state: [x, y, w, h]
    public int[] browserPanel = null;

    // Browser quality mode 0..2 (360p/480p/720p)
    public int browserQualityMode = 1;

    // Per-module power levels: moduleName -> level (0-5)
    public Map<String, Integer> modulePowerLevels = new HashMap<>();
    
    // Draggable HUD panel positions (Phase 1.4): panelId -> {x, y}
    public Map<String, int[]> hudPanelPositions = new HashMap<>();
    
    // Per-module settings: moduleName -> { settingId -> value }
    // GLASS_MARROW Vein 4 (TIDE): previously a separate
    // module_settings.json + a transient in-memory map that drifted from
    // config.json on every save. Now a serialized sub-object inside
    // config.json; the legacy file is migrated in on first v5 load, then
    // deleted.
    private Map<String, JsonObject> moduleSettings = new HashMap<>();

    public Map<String, JsonObject> getModuleSettings() {
        return moduleSettings;
    }
    
    public static class SafetyConfig {
        public boolean enabled = true;
        public boolean lavaDetection = true;
        public boolean fallPrevention = true;
        public boolean mobAvoidance = true;
        public float healthThreshold = 0.2f;
        public boolean autoEat = true;
        public boolean autoTotem = true;
        // OBSIDIAN_HAND Wave 7 (BEACON): when true, destructive actions
        // (/voidfall stop, preset pvp, wand, etc.) open a confirmation
        // modal. Defaults to true on servers, false in singleplayer — the
        // caller (ConfirmOverlay.request) consults isInSingleplayer() at
        // click time to decide the effective value.
        public boolean requireConfirmation = true;
        // Persisted across launches: when true, the user has previously
        // checked "don't ask again for this session" and we don't open
        // the modal at all. Lives here so it's saved on next config save.
        public boolean skipConfirmations = false;
    }

    /**
     * OBSIDIAN_HAND Wave 7 (BEACON): session-scoped "don't ask again" override.
     * Set by {@link com.voidclient.ui.ConfirmOverlay} when the user ticks the
     * checkbox; cleared on next launch (not persisted, just a runtime flag).
     * The {@link SafetyConfig#skipConfirmations} field is the persisted
     * equivalent — both are consulted in {@code isSkipConfirmations()}.
     */
    private static volatile boolean runtimeSkipConfirmations = false;

    public static boolean isSkipConfirmations() {
        return runtimeSkipConfirmations
            || (getInstance() != null && getInstance().safety != null
                && getInstance().safety.skipConfirmations);
    }

    public static void setRuntimeSkipConfirmations(boolean v) {
        runtimeSkipConfirmations = v;
    }
    
    public static class AutomationConfig {
        public boolean antiDetection = true;
        public boolean humanLikeTiming = true;
        public int minDelay = 50;
        public int maxDelay = 200;
        public boolean autoSwapTools = true;
        /** Global default power level for modules (0-5). Individual modules can override. */
        public int defaultPowerLevel = 3;
    }

    /**
     * 5.1.0 VOIDFORGE — CombatGuard settings. Full panic: being attacked
     * ENABLES the combat set (never disables anything) and surges power +1
     * for the fight, then restores the pre-fight state exactly.
     */
    public static class CombatGuardConfig {
        /** Master switch — default ON: the old LOW_HEALTH stopAll is dead. */
        public boolean enabled = true;
        /** HP % at/below which the guard engages even without a visible attacker. */
        public int triggerHealthPct = 50;
        /** Temporarily raise combat-module power +1 during the fight. */
        public boolean powerSurge = true;
        /** Toast + chime on engage/stand-down. */
        public boolean notify = true;
    }

    public static class VisualConfig {
        public boolean reducedMotion = false;
        public boolean reducedGlow = false;
        public boolean reducedParticles = false;
        public boolean highContrast = false;
        public float backgroundIntensity = 1.0f;
        public float starfieldIntensity = 1.0f;
        public float uiScale = 1.0f;
        // GLASS_MARROW Vein 5 (PALM): accessibility fields.
        /** Text size multiplier for Voidfall's own HUD/panel text. 0.8..1.5. */
        public float fontScale = 1.0f;
        /** "normal" | "colorblind" (deuteranopia-safe) | "highcontrast". */
        public String colorMode = "normal";
        /** Left-hand mode: swap right-side default keybinds for one-handed play. */
        public boolean leftHandMode = false;

        // ARTISAN F3 (ORNAMENT): the AI build-detailer slider.
        /** 0=TELL (narrate only), 1=SUGGEST (confirm then place), 2=AUTO (place lanterns directly). */
        public int detailLevel = 0;

        /** The ORNAMENT slider as the named level. */
        public com.voidclient.feature.ornament.DetailEngine.DetailLevel detailLevelEnum() {
            int idx = Math.max(0, Math.min(2, detailLevel));
            return com.voidclient.feature.ornament.DetailEngine.DetailLevel.values()[idx];
        }

        /** Is the deuteranopia-safe palette active? */
        public boolean isColorblind() {
            return "colorblind".equalsIgnoreCase(colorMode);
        }

        /** Is the high-contrast mode active? */
        public boolean isHighContrastExtra() {
            return "highcontrast".equalsIgnoreCase(colorMode);
        }
    }
    
    public static class ThemeConfig {
        public int accentColor = 0xFF00D4AA;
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
                if (version < 4) {
                    VoidClientMod.LOGGER.info("Migrating config v" + version + " -> v4");
                    // v1->v2: added hudPanelPositions, v2->v3: added moduleHotkeys,
                    // v3->v4: added the visual signal controls.
                    instance = GSON.fromJson(json, VoidConfig.class);
                    if (instance.hudPanelPositions == null) instance.hudPanelPositions = new HashMap<>();
                    if (instance.moduleHotkeys == null) instance.moduleHotkeys = new HashMap<>();
                    if (instance.visuals == null) instance.visuals = new VisualConfig();
                    instance.configVersion = 4;
                    instance.save();
                    VoidClientMod.LOGGER.info("Config migrated to v4");
                    version = 4; // fall through to the v5 migration below
                }
                if (version < 5) {
                    // GLASS_MARROW Vein 4 (TIDE): module settings move from the
                    // legacy module_settings.json into this file's
                    // moduleSettings sub-object. The actual merge happens in
                    // loadModuleSettings() (it needs ModuleManager booted);
                    // here we just stamp the version — the merge + legacy
                    // delete run right after, and save() persists the result.
                    if (instance == null) instance = GSON.fromJson(json, VoidConfig.class);
                    if (instance.moduleSettings == null) instance.moduleSettings = new HashMap<>();
                    instance.configVersion = 5;
                    VoidClientMod.LOGGER.info("Migrating config v" + version + " -> v5 (module settings merge pending)");
                } else {
                    if (instance == null) instance = GSON.fromJson(json, VoidConfig.class);
                    VoidClientMod.LOGGER.info("Config loaded v" + version);
                }
            } else {
                instance = new VoidConfig();
                instance.save();
                VoidClientMod.LOGGER.info("Created default config v5");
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

        if (instance.visuals == null) instance.visuals = new VisualConfig();
        instance.visuals.backgroundIntensity = normalizeIntensity(instance.visuals.backgroundIntensity);
        instance.visuals.starfieldIntensity = normalizeIntensity(instance.visuals.starfieldIntensity);
        instance.visuals.uiScale = Math.max(0.75f, Math.min(1.5f, instance.visuals.uiScale));

        // Migrate stale module references — hotkeys and per-module settings may
        // reference modules that were renamed or removed in a prior refactor.
        instance.migrateStaleModuleReferences();

        // Load per-module settings (TIDE: merges + deletes the legacy
        // module_settings.json when present)
        instance.loadModuleSettings();

        // TIDE: if the legacy merge just happened (v4 -> v5), persist the
        // merged moduleSettings into config.json. loadModuleSettings
        // already deleted the legacy file; this save seals the migration.
        if (instance.configVersion == 5 && !instance.getModuleSettings().isEmpty()) {
            try {
                Path legacy = getModuleSettingsPath();
                if (!Files.exists(legacy)) {
                    instance.save(); // safe: save() no longer writes the legacy file
                    VoidClientMod.LOGGER.info("TIDE migration sealed: module settings now in config.json");
                }
            } catch (Exception ignored) {}
        }

        // Apply persisted power levels
        instance.applyPowerLevels();

        // P2 (ONE BRAIN): bridge the launcher's llm.json (AI Studio writes
        // it to config/voidfall/llm.json — endpoint/model/preamble/enabled).
        // The launcher is the source of truth for these; the mod adopts
        // them on every load so both surfaces agree.
        instance.applyLauncherLlmBridge();

        return instance;
    }

    /**
     * P2: adopt the launcher's AI Studio settings (config/voidfall/llm.json)
     * when present. Fields the launcher owns: enabled, model, endpoint,
     * userPreamble. GPU fields stay mod-side.
     */
    private void applyLauncherLlmBridge() {
        try {
            Path launcherLlm = FabricLoader.getInstance().getConfigDir()
                .resolve("voidfall").resolve("llm.json");
            if (!Files.exists(launcherLlm)) return;
            JsonObject raw = GSON.fromJson(Files.readString(launcherLlm), JsonObject.class);
            if (raw == null) return;
            if (raw.has("enabled")) llmEnabled = raw.get("enabled").getAsBoolean();
            if (raw.has("model") && !raw.get("model").isJsonNull()
                && !raw.get("model").getAsString().isBlank()) llmModel = raw.get("model").getAsString();
            if (raw.has("endpoint") && !raw.get("endpoint").isJsonNull()
                && !raw.get("endpoint").getAsString().isBlank()) llmEndpoint = raw.get("endpoint").getAsString();
            if (raw.has("userPreamble") && !raw.get("userPreamble").isJsonNull()) {
                llmUserPreamble = raw.get("userPreamble").getAsString();
            }
            VoidClientMod.LOGGER.info("Adopted launcher AI settings (model=" + llmModel + ")");
        } catch (Throwable ignored) {
            // No file / headless — mod-side config stands.
        }
    }

    /**
     * Drops hotkey entries and per-module settings for modules that no longer
     * exist in {@link ModuleManager}. Runs on every load; cheap when no drift.
     */
    private void migrateStaleModuleReferences() {
        java.util.Set<String> valid = new java.util.HashSet<>(
            ModuleManager.getInstance().getModuleNames());
        int removedHotkeys = 0;
        if (moduleHotkeys != null) {
            var it = moduleHotkeys.entrySet().iterator();
            while (it.hasNext()) {
                if (!valid.contains(it.next().getKey())) {
                    it.remove();
                    removedHotkeys++;
                }
            }
        }
        int removedPowerLevels = 0;
        if (modulePowerLevels != null) {
            var it = modulePowerLevels.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                if (!valid.contains(entry.getKey())) {
                    it.remove();
                    removedPowerLevels++;
                } else if (entry.getValue() < 0 || entry.getValue() > 5) {
                    it.remove();
                    removedPowerLevels++;
                }
            }
        }
        int removedSettings = 0;
        if (moduleSettings != null) {
            var it = moduleSettings.entrySet().iterator();
            while (it.hasNext()) {
                if (!valid.contains(it.next().getKey())) {
                    it.remove();
                    removedSettings++;
                }
            }
        }
        if (removedHotkeys > 0 || removedSettings > 0 || removedPowerLevels > 0) {
            VoidClientMod.LOGGER.info(
                "Config migration: dropped " + removedHotkeys
                + " stale hotkey(s), " + removedPowerLevels
                + " stale power level(s), and " + removedSettings + " stale module setting block(s)");
            save();
        }
    }

    /** Apply persisted power levels to all registered modules. */
    public void applyPowerLevels() {
        if (modulePowerLevels == null) return;
        int defaultLevel = automation != null ? automation.defaultPowerLevel : 3;
        for (Module module : ModuleManager.getInstance().getModules()) {
            Integer saved = modulePowerLevels.get(module.getName());
            if (saved != null) {
                module.setPowerLevel(Math.max(0, Math.min(5, saved)));
            } else {
                module.setPowerLevel(defaultLevel);
            }
        }
    }

    /** Persist a single module's power level. */
    public void setModulePowerLevel(String moduleName, int level) {
        if (modulePowerLevels == null) modulePowerLevels = new HashMap<>();
        modulePowerLevels.put(moduleName, Math.max(0, Math.min(5, level)));
        save();
    }

    private static float clamp01(float value) {
        return Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : 1f;
    }

    private static float normalizeIntensity(float value) {
        return !Float.isFinite(value) || value <= 0f ? 1f : clamp01(value);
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

    // ================= GLASS_MARROW Vein 1 (WHISPER): debounced save =================
    // Every settings change previously hit save() — a blocking JSON write
    // to disk. Dragging a slider fires dozens per second. saveDebounced()
    // coalesces bursts into one write at most every 200ms; the pending
    // write lands on a daemon thread so the render thread never blocks.
    // Critical paths (shutdown hook, BEACON confirmations, world exit)
    // keep calling save() directly — immediacy beats coalescing there.

    private static final long SAVE_DEBOUNCE_MS = 200L;
    private static volatile long lastSaveQueuedAt = 0L;
    private static volatile boolean savePending = false;

    /** Coalesce rapid save requests into one write per 200ms. */
    public void saveDebounced() {
        lastSaveQueuedAt = System.currentTimeMillis();
        if (savePending) return; // a write is already scheduled; it'll pick this up
        savePending = true;
        SAVE_EXECUTOR.execute(() -> {
            try {
                // Sleep until 200ms has elapsed since the LAST request, so
                // a burst of N calls results in exactly one write.
                long wait;
                while ((wait = SAVE_DEBOUNCE_MS
                        - (System.currentTimeMillis() - lastSaveQueuedAt)) > 0) {
                    Thread.sleep(Math.min(wait, SAVE_DEBOUNCE_MS));
                }
                savePending = false;
                save();
            } catch (InterruptedException ie) {
                savePending = false;
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                savePending = false;
            }
        });
    }

    private static final java.util.concurrent.ExecutorService SAVE_EXECUTOR =
        java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Voidfall-Config-Debounced-Save");
            t.setDaemon(true);
            return t;
        });

    /** Flush any pending debounced write immediately (shutdown path). */
    public static void flushDebouncedSaves() {
        // A final save() from the shutdown hook supersedes pending writes;
        // just clear the flag so a late daemon write is a harmless duplicate.
        savePending = false;
    }
    
    // --- Per-module settings persistence ---
    // GLASS_MARROW Vein 4 (TIDE): settings live inside config.json now.
    // The load path: (1) if the legacy module_settings.json exists, merge
    // it in (legacy wins so nothing is lost) and delete it; (2) apply.

    private void loadModuleSettings() {
        if (moduleSettings == null) moduleSettings = new HashMap<>();
        Path legacy = getModuleSettingsPath();
        try {
            if (Files.exists(legacy)) {
                String json = Files.readString(legacy);
                JsonObject root = GSON.fromJson(json, JsonObject.class);
                if (root != null) {
                    for (String key : root.keySet()) {
                        moduleSettings.put(key, root.getAsJsonObject(key));
                    }
                }
                VoidClientMod.LOGGER.info("TIDE migration: merged " + root.size()
                    + " module setting block(s) from legacy module_settings.json into config.json");
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to migrate legacy module settings", e);
            return; // keep the legacy file if the merge failed — try again next boot
        }
        try {
            Files.deleteIfExists(legacy);
        } catch (Exception ignored) {}

        // Apply saved settings to all modules
        for (Module module : ModuleManager.getInstance().getModules()) {
            applyModuleSettings(module);
        }
    }

    private void saveModuleSettings() {
        // GLASS_MARROW Vein 4 (TIDE): collect current settings from all
        // modules into the in-memory map; the caller (save()) serializes
        // it into config.json as the moduleSettings sub-object. No second
        // file anymore.
        if (moduleSettings == null) moduleSettings = new HashMap<>();
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject moduleObj = new JsonObject();
            for (ModuleSetting setting : module.getSettings()) {
                moduleObj.add(setting.getId(), setting.toJson());
            }
            if (!module.getSettings().isEmpty()) {
                moduleSettings.put(module.getName(), moduleObj);
            }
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
        visuals = new VisualConfig();
        com.voidclient.ui.render.VoidRender.setReducedMotion(false);
        enabled = true;
        showNotifications = true;
        showHud = true;
        moduleSettings.clear();
        if (modulePowerLevels != null) modulePowerLevels.clear();
        if (moduleHotkeys != null) moduleHotkeys.clear();
        save();
    }
}
