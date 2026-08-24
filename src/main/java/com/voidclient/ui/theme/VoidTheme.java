package com.voidclient.ui.theme;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class VoidTheme {
    
    private static VoidTheme currentTheme;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    
    private static Path getThemesDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/themes");
    }
    
    // Colors
    public int primary;
    public int secondary;
    public int accent;
    public int accent2;
    public int success;
    public int warning;
    public int error;
    public int text;
    public int textSecondary;
    public int background;
    public int surface;
    public int border;
    public int hover;
    
    // Visual settings
    public boolean enableAnimations;
    public boolean enableGlow;
    public boolean enableParticles;
    public float backgroundOpacity;
    public float glowIntensity;
    
    // Default Void Dark theme
    public static VoidTheme createDefault() {
        VoidTheme theme = new VoidTheme();
        
        // Colors
        theme.primary = 0xFF1a0a2e;
        theme.secondary = 0xFF2d1b4e;
        theme.accent = 0xFF00ffff;
        theme.accent2 = 0xFFFF00ff;
        theme.success = 0xFF00ff88;
        theme.warning = 0xFFffaa00;
        theme.error = 0xFFff0044;
        theme.text = 0xFFffffff;
        theme.textSecondary = 0xFF8888aa;
        theme.background = 0xFF0a0a14;
        theme.surface = 0xFF141428;
        theme.border = 0xFF2a2a4a;
        theme.hover = 0xFF3a3a5a;
        
        // Settings
        theme.enableAnimations = true;
        theme.enableGlow = true;
        theme.enableParticles = true;
        theme.backgroundOpacity = 0.85f;
        theme.glowIntensity = 0.5f;
        
        return theme;
    }
    
    // Light theme
    public static VoidTheme createLight() {
        VoidTheme theme = createDefault();
        
        theme.primary = 0xFFe8e0f0;
        theme.secondary = 0xFFd0c8e0;
        theme.background = 0xFFf5f0fa;
        theme.surface = 0xFFffffff;
        theme.border = 0xFFc0b8d0;
        theme.hover = 0xFFe0d8f0;
        theme.text = 0xFF1a1a2e;
        theme.textSecondary = 0xFF6a6a8a;
        
        return theme;
    }
    
    // Neon theme
    public static VoidTheme createNeon() {
        VoidTheme theme = createDefault();
        
        theme.primary = 0xFF0a0a1e;
        theme.secondary = 0xFF1a1a3e;
        theme.accent = 0xFF00ffaa;
        theme.accent2 = 0xFFff00aa;
        theme.glowIntensity = 0.8f;
        
        return theme;
    }
    
    // Get current theme
    public static VoidTheme getCurrent() {
        if (currentTheme == null) {
            currentTheme = createDefault();
        }
        return currentTheme;
    }
    
    // Set current theme
    public static void setCurrent(VoidTheme theme) {
        currentTheme = theme;
    }
    
    // Load theme from file
    public static VoidTheme load(String name) {
        Path path = getThemesDir().resolve(name + ".json");
        
        if (Files.exists(path)) {
            try {
                String json = Files.readString(path);
                return GSON.fromJson(json, VoidTheme.class);
            } catch (IOException e) {
                // Fall back to default
            }
        }
        
        return createDefault();
    }
    
    // Save theme to file
    public void save(String name) {
        try {
            Path dir = getThemesDir();
            Files.createDirectories(dir);
            
            Path file = dir.resolve(name + ".json");
            Files.writeString(file, GSON.toJson(this));
        } catch (IOException e) {
            // Ignore
        }
    }
    
    // Helper methods
    public int withAlpha(int color, float alpha) {
        int a = (int) (255 * alpha);
        return (color & 0x00FFFFFF) | (a << 24);
    }
    
    public int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
