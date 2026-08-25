package com.voidclient.util;

import com.voidclient.VoidClientMod;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pollinations AI client for generating UI/UX reference images and texture concepts.
 * Free unlimited image generation via Pollinations.ai API.
 */
public class PollinationsClient {
    
    private static final String BASE_URL = "https://image.pollinations.ai/prompt/";
    private static final String DEFAULT_MODEL = "flux";
    private static final ExecutorService executor = Executors.newCachedThreadPool();
    
    // THE BLACK LOCK: true black void, white stars, cyan is the ONLY color
    private static final String VOIDFALL_PALETTE = "pure black #000000 background, white stars, cyan accent #00d4aa, success green #00e676, error red #ff3b5c, warning amber #ffb300";
    private static final String VOIDFALL_STYLE = "retro-futuristic technical aesthetic, holographic elements, cyan accents, pure black background, glowing panels, neutral monochrome grays, technical schematic style";
    
    private PollinationsClient() {}
    
    /**
     * Build a Pollinations AI image URL with Voidfall-optimized defaults.
     */
    public static String buildUrl(String prompt, int width, int height) {
        try {
            String enhancedPrompt = enhancePrompt(prompt);
            String encoded = URLEncoder.encode(enhancedPrompt, StandardCharsets.UTF_8);
            return BASE_URL + URLEncoder.encode(enhancedPrompt, StandardCharsets.UTF_8) 
                + "?width=" + width 
                + "&height=" + height 
                + "&model=flux"
                + "&nologo=true"
                + "&enhance=true"
                + "&private=true";
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to build Pollinations URL", e);
            return null;
        }
    }
    
    private static String enhancePrompt(String prompt) {
        return prompt + ", " + VOIDFALL_STYLE + ", " + VOIDFALL_PALETTE 
            + ", high quality, production ready, technical aesthetic, no watermark";
    }
    
    /**
     * Download an image asynchronously.
     */
    public static CompletableFuture<Path> downloadAsync(String prompt, Path outputPath, int width, int height) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String url = buildUrl(prompt, width, height);
                if (url == null) throw new IOException("Failed to build URL");
                
                Files.createDirectories(outputPath.getParent());
                
                try (InputStream in = new URL(url).openStream()) {
                    Files.copy(in, outputPath, StandardCopyOption.REPLACE_EXISTING);
                }
                return outputPath;
            } catch (Exception e) {
                VoidClientMod.LOGGER.error("Pollinations download failed: " + prompt, e);
                throw new RuntimeException(e);
            }
        }, executor);
    }
    
    /**
     * Generate HUD reference images for Voidfall redesign.
     */
    public static void generateHUDReferences(Path outputDir) {
        String[] prompts = {
            "retro-futuristic Minecraft HUD overlay, pure black #000000 background, cyan accent #00d4aa, glowing panel borders, animated health/hunger bars, module list with pulsing status dots, technical UI aesthetic, holographic elements",
            "Minecraft HUD module list panel, pure black theme, cyan accent, pulsing status dots, staggered entrance animations, state machine state badges, dependency icons",
            "Minecraft HUD safety indicator, hazard levels CRITICAL HIGH MEDIUM SAFE, pulsing colors red orange yellow green, animated background pulse",
            "Minecraft HUD session mini panel, time counter, diamond/block counters, animated background pulse",
            "Minecraft mod main menu, retro-futuristic, animated grid background with perspective, floating geometric particles with hue shift, animated title glow, gradient accent lines, 6 main buttons with staggered entrance, 4 quick preset buttons"
        };
        
        for (int i = 0; i < prompts.length; i++) {
            final int idx = i;
            Path output = Path.of("pollinations-ref", "hud-" + i + ".png");
            downloadAsync(prompts[i], output, 1920, 1080)
                .thenAccept(p -> VoidClientMod.LOGGER.info("Generated: " + p))
                .exceptionally(e -> {
                    VoidClientMod.LOGGER.error("Failed to generate HUD reference " + idx, e);
                    return null;
                });
        }
    }
    
    /**
     * Generate texture pack concept images.
     */
    public static void generateTextureConcepts(Path outputDir) {
        String[] prompts = {
            "Minecraft texture pack 512x512, voidfall theme, cyan #00d4aa on pure black #000000, animated diamond ore with pulsing glow, holographic item frames, technical schematic style items, cyan accent borders",
            "Minecraft block texture atlas, voidfall theme, animated ores with pulsing glow, holographic item icons, technical schematic style blocks, cyan teal palette",
            "Minecraft item texture concepts, voidfall wand blaze rod retexture, cyan glow, holographic particles, reticle crosshair, 32x32",
            "Minecraft GUI textures, dark theme, cyan accent, animated toggle switches, progress bars, scrollbars, buttons, holographic panels"
        };
        
        for (int i = 0; i < prompts.length; i++) {
            final int idx = i;
            Path output = Path.of("pollinations-ref", "texture-" + i + ".png");
            downloadAsync(prompts[i], output, 1024, 1024)
                .thenAccept(p -> VoidClientMod.LOGGER.info("Generated texture concept: " + p))
                .exceptionally(e -> {
                    VoidClientMod.LOGGER.error("Failed to generate texture " + idx, e);
                    return null;
                });
        }
    }
    
    /**
     * Generate main menu/UI concept images.
     */
    public static void generateUIConcepts(Path outputDir) {
        String[] prompts = {
            "Voidfall Client main menu, retro-futuristic, animated grid background with perspective, floating geometric particles with hue shift, animated title glow, gradient accent lines, 6 main buttons with staggered entrance animations, 4 quick preset buttons, animated status bar with safety indicator, 1920x1080",
            "Minecraft mod module list UI, pure black #000000 theme, cyan accent #00d4aa, animated toggle switches with cyan glow, expandable settings panels, search bar with highlight, favorites tab, dependency icons, state machine state badges",
            "Minecraft mod settings UI, dark theme, cyan accent, organized categories, animated sliders, dropdowns, toggles, tooltips, search highlight",
            "Minecraft mod preset buttons, PvP Mining Farm Stop, cyan accent, hover glow, entrance stagger animations, 4-button row"
        };
        
        for (int i = 0; i < prompts.length; i++) {
            final int idx = i;
            Path output = Path.of("pollinations-ref", "ui-" + i + ".png");
            downloadAsync(prompts[i], output, 1920, 1080)
                .thenAccept(p -> VoidClientMod.LOGGER.info("Generated UI concept: " + p))
                .exceptionally(e -> {
                    VoidClientMod.LOGGER.error("Failed to generate UI concept " + idx, e);
                    return null;
                });
        }
    }
    
    /**
     * Generate all reference images for Voidfall redesign.
     */
    public static void generateAllReferences() {
        Path refDir = Path.of("pollinations-ref");
        try {
            Files.createDirectories(refDir);
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Failed to create ref directory", e);
            return;
        }
        
        VoidClientMod.LOGGER.info("Starting Pollinations AI reference generation...");
        generateHUDReferences(Path.of("pollinations-ref"));
        generateUIConcepts(Path.of("pollinations-ref"));
        generateTextureConcepts(Path.of("pollinations-ref"));
        VoidClientMod.LOGGER.info("Reference generation started. Check pollinations-ref/ folder.");
    }
    
    /**
     * Command to trigger reference generation in-game.
     */
    public static void registerCommands() {
        // Could be hooked into VoidCommand as /voidfall generate-refs
    }
    
    public static void shutdown() {
        executor.shutdown();
    }
}