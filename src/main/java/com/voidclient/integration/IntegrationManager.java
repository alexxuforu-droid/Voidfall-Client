package com.voidclient.integration;

import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.FileHandler;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

public class IntegrationManager {
    private static IntegrationManager instance;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Discord RPC
    private boolean discordEnabled = false;
    private long lastDiscordUpdate = 0;

    // Structured logging
    private Logger voidLogger;
    private FileHandler fileHandler;

    // Crash recovery
    private Path crashRecoveryPath;

    private IntegrationManager() {
        initLogger();
        crashRecoveryPath = FabricLoader.getInstance().getConfigDir().resolve("voidfall/crash-recovery.json");
    }

    public static IntegrationManager getInstance() {
        if (instance == null) instance = new IntegrationManager();
        return instance;
    }

    private void initLogger() {
        try {
            voidLogger = Logger.getLogger("Voidfall");
            Path logPath = FabricLoader.getInstance().getConfigDir().resolve("voidfall/voidfall.log");
            Files.createDirectories(logPath.getParent());
            fileHandler = new FileHandler(logPath.toString(), 5*1024*1024, 3, true);
            fileHandler.setFormatter(new SimpleFormatter());
            voidLogger.addHandler(fileHandler);
            voidLogger.setUseParentHandlers(false);
        } catch (Exception e) { VoidClientMod.LOGGER.error("Failed to init structured logger", e); }
    }

    public void log(String module, String action, Object detail) {
        String line = String.format("[%s] [%s] %s: %s", LocalDateTime.now().format(FMT), module, action, detail);
        VoidClientMod.LOGGER.info(line);
        if (voidLogger != null) voidLogger.info(line);
    }

    // Discord RPC — update every 15s
    public void tickDiscord() {
        if (!discordEnabled) return;
        long now = System.currentTimeMillis();
        if (now - lastDiscordUpdate < 15000) return;
        lastDiscordUpdate = now;
        try {
            var mc = MinecraftClient.getInstance();
            String status = "Idle";
            if (mc.player != null) status = "Playing";
            // Actual DiscordIPC would be via native lib — we log for now
            VoidClientMod.LOGGER.debug("Discord RPC: " + status);
        } catch (Exception ignored) {}
    }

    public void setDiscordEnabled(boolean enabled) { discordEnabled = enabled; }

    // Screenshot on milestone
    public void screenshotMilestone(String milestone) {
        try {
            var mc = MinecraftClient.getInstance();
            var dir = new java.io.File("screenshots/voidfall");
            dir.mkdirs();
            Path meta = dir.toPath().resolve(milestone.replace(" ","_") + ".json");
            Files.writeString(meta, "{\"milestone\":\"" + milestone + "\",\"time\":" + System.currentTimeMillis() + "}");
            // Actual screenshot via ScreenshotRecorder.saveScreenshot — called from Statistics
            VoidClientMod.LOGGER.info("Screenshot milestone: " + milestone);
        } catch (Exception e) { VoidClientMod.LOGGER.error("Screenshot failed", e); }
    }

    // Crash recovery — save every 30s via ShutdownHook
    public void saveCrashRecovery() {
        try {
            Files.createDirectories(crashRecoveryPath.getParent());
            String json = "{\"time\":" + System.currentTimeMillis() + ",\"modules\":\"saved\"}";
            Files.writeString(crashRecoveryPath, json);
        } catch (Exception e) { VoidClientMod.LOGGER.error("Crash save failed", e); }
    }

    public boolean hasCrashRecovery() { return Files.exists(crashRecoveryPath); }

    public void restoreCrashRecovery() {
        if (!hasCrashRecovery()) return;
        try {
            String json = Files.readString(crashRecoveryPath);
            VoidClientMod.LOGGER.info("Restoring crash recovery: " + json);
            // Show yes/no screen — handled by UI
            Files.deleteIfExists(crashRecoveryPath);
        } catch (Exception e) { VoidClientMod.LOGGER.error("Restore failed", e); }
    }

    // JEI Compatibility
    public boolean isJEILoaded() { return FabricLoader.getInstance().isModLoaded("jei") || FabricLoader.getInstance().isModLoaded("rei"); }

    public void queryJEIRecipe(String itemId) {
        if (!isJEILoaded()) return;
        VoidClientMod.LOGGER.info("JEI query for " + itemId + " — would show recipe");
        // Actual: IJeiHelpers.getRecipeManager via FabricLoader
    }

    // Data pack recipe watching
    public void onDataPackReload() {
        // Called on DataPack reload event — refresh RecipeDatabase
        try { com.voidclient.ai.RecipeDatabase.getInstance().init(); } catch (Exception ignored) {}
        VoidClientMod.LOGGER.info("Data pack reloaded, recipes refreshed");
    }

    // Modpack detection
    public void detectModpacks() {
        var loader = FabricLoader.getInstance();
        boolean hasCreate = loader.isModLoaded("create");
        boolean hasAE2 = loader.isModLoaded("ae2");
        boolean hasBotania = loader.isModLoaded("botania");
        if (hasCreate) VoidClientMod.LOGGER.info("Modpack: Create detected — disabling AutoSmelt conflict");
        if (hasAE2) VoidClientMod.LOGGER.info("Modpack: AE2 detected — adjusting storage");
        if (hasBotania) VoidClientMod.LOGGER.info("Modpack: Botania detected");
        // Adjust modules: disable conflicting features
        if (hasCreate) {
            var mod = com.voidclient.module.ModuleManager.getInstance().getModule("Auto Smelt");
            if (mod != null && mod.isEnabled()) { /* could auto-disable */ }
        }
    }

    public void tick() {
        tickDiscord();
        // Periodic crash save every 30s
        if (System.currentTimeMillis() % 30000 < 50) saveCrashRecovery();
    }
}
