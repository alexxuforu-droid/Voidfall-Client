package com.voidclient.preset;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

public class PresetManager {
    
    private static PresetManager instance;
    private static final String PRESETS_DIR = "voidclient/presets";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    private PresetManager() {}
    
    public static PresetManager getInstance() {
        if (instance == null) {
            instance = new PresetManager();
            instance.ensureDirectoryExists();
        }
        return instance;
    }
    
    private void ensureDirectoryExists() {
        try {
            Files.createDirectories(Paths.get(PRESETS_DIR));
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to create presets directory", e);
        }
    }

    /** Normalize a human profile name into a safe, portable filename stem. */
    public static String normalizePresetName(String name) {
        if (name == null) throw new IllegalArgumentException("profile name cannot be null");
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            throw new IllegalArgumentException("profile name must be 1-64 characters");
        }
        if (!trimmed.matches("[A-Za-z0-9][A-Za-z0-9 _-]*")) {
            throw new IllegalArgumentException("profile name may contain only letters, numbers, spaces, _ and -");
        }
        return trimmed.toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
    }

    private static Path presetPath(String name) {
        return Paths.get(PRESETS_DIR, normalizePresetName(name) + ".json");
    }
    
    // Save current configuration as preset
    public boolean savePreset(String name) {
        try {
            Path path = presetPath(name);
            ModuleManager manager = ModuleManager.getInstance();
            
            PresetData data = new PresetData();
            data.name = name.trim();
            data.modules = new HashMap<>();
            data.schemaVersion = 1;
            data.createdAt = System.currentTimeMillis();
            
            for (Module module : manager.getModules()) {
                data.modules.put(module.getName(), module.isEnabled());
            }
            
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(data));
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
            
            VoidClientMod.LOGGER.info("Preset saved: " + name);
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to save preset: " + name, e);
            return false;
        }
    }
    
    // Load preset
    public boolean loadPreset(String name) {
        try {
            Path path = presetPath(name);
            
            if (!Files.exists(path)) {
                VoidClientMod.LOGGER.warn("Preset not found: " + name);
                return false;
            }
            
            String json = Files.readString(path);
            PresetData data = GSON.fromJson(json, PresetData.class);
            if (data == null || data.modules == null || (data.schemaVersion != 0 && data.schemaVersion != 1)) {
                VoidClientMod.LOGGER.warn("Invalid profile schema: " + name);
                return false;
            }
            
            ModuleManager manager = ModuleManager.getInstance();
            
            for (Map.Entry<String, Boolean> entry : data.modules.entrySet()) {
                if (manager.getModule(entry.getKey()) != null) {
                    if (Boolean.TRUE.equals(entry.getValue())) {
                        manager.enableModule(entry.getKey());
                    } else {
                        manager.disableModule(entry.getKey());
                    }
                }
            }
            
            VoidClientMod.LOGGER.info("Preset loaded: " + name);
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to load preset: " + name, e);
            return false;
        }
    }
    
    // Delete preset
    public boolean deletePreset(String name) {
        try {
            Path path = presetPath(name);
            
            if (Files.exists(path)) {
                Files.delete(path);
                VoidClientMod.LOGGER.info("Preset deleted: " + name);
                return true;
            }
            
            return false;
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to delete preset: " + name, e);
            return false;
        }
    }
    
    // List all presets
    public List<String> listPresets() {
        try {
            File dir = new File(PRESETS_DIR);
            if (!dir.exists()) {
                return new ArrayList<>();
            }
            
            return Arrays.stream(dir.listFiles())
                .filter(f -> f.getName().endsWith(".json"))
                .map(f -> f.getName().replace(".json", "").replace("_", " "))
                .sorted()
                .collect(Collectors.toList());
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to list presets", e);
            return new ArrayList<>();
        }
    }
    
    // Get preset info
    public PresetData getPresetInfo(String name) {
        try {
            Path path = presetPath(name);
            
            if (!Files.exists(path)) {
                return null;
            }
            
            String json = Files.readString(path);
            return GSON.fromJson(json, PresetData.class);
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to get preset info: " + name, e);
            return null;
        }
    }
    
    // Preset data class
    public static class PresetData {
        public String name;
        public Map<String, Boolean> modules;
        public int schemaVersion;
        public long createdAt;
    }
}
