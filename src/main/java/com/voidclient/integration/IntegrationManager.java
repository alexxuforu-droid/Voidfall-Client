package com.voidclient.integration;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.FileHandler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Optional integrations with safe local fallbacks. */
public class IntegrationManager {
    private static IntegrationManager instance;
    private static final int MAX_RECOVERY_MODULES = 256;

    private boolean discordEnabled = false;
    private long lastDiscordUpdate = 0;
    private long lastRecoverySave = 0;
    private Logger voidLogger;
    private FileHandler fileHandler;
    private final Path crashRecoveryPath;

    private IntegrationManager() {
        crashRecoveryPath = FabricLoader.getInstance().getConfigDir().resolve("voidfall/crash-recovery.json");
        initLogger();
    }

    public static IntegrationManager getInstance() {
        if (instance == null) instance = new IntegrationManager();
        return instance;
    }

    private void initLogger() {
        try {
            voidLogger = Logger.getLogger("Voidfall");
            Path logPath = FabricLoader.getInstance().getConfigDir().resolve("voidfall/voidfall.jsonl");
            Files.createDirectories(logPath.getParent());
            fileHandler = new FileHandler(logPath.toString(), 5 * 1024 * 1024, 3, true);
            fileHandler.setFormatter(new java.util.logging.Formatter() {
                @Override public String format(LogRecord record) {
                    return record.getMessage() + System.lineSeparator();
                }
            });
            voidLogger.addHandler(fileHandler);
            voidLogger.setUseParentHandlers(false);
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Failed to init structured logger", e);
        }
    }

    public void log(String module, String action, Object detail) {
        String line = formatStructuredLog(System.currentTimeMillis(), module, action, detail);
        VoidClientMod.LOGGER.info(line);
        if (voidLogger != null) voidLogger.info(line);
    }

    /** Stable JSONL formatter, kept pure so it can be regression-tested without Minecraft. */
    public static String formatStructuredLog(long timestamp, String module, String action, Object detail) {
        JsonObject json = new JsonObject();
        json.addProperty("time", timestamp);
        json.addProperty("module", safeText(module, "unknown"));
        json.addProperty("action", safeText(action, "event"));
        json.addProperty("detail", detail == null ? "" : String.valueOf(detail));
        return VoidConfig.GSON.toJson(json);
    }

    public void tickDiscord() {
        if (!discordEnabled) return;
        long now = System.currentTimeMillis();
        if (now - lastDiscordUpdate < 15_000) return;
        lastDiscordUpdate = now;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            String status = mc.player == null ? "Idle" : "Playing";
            log("DiscordRPC", "presence", status);
        } catch (RuntimeException e) {
            VoidClientMod.LOGGER.debug("Discord presence unavailable", e);
        }
    }

    public void setDiscordEnabled(boolean enabled) { discordEnabled = enabled; }

    /** Writes milestone metadata without requiring a native screenshot integration. */
    public void screenshotMilestone(String milestone) {
        String safe = safeFileName(milestone);
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("screenshots/voidfall");
            Files.createDirectories(dir);
            JsonObject meta = new JsonObject();
            meta.addProperty("milestone", safeText(milestone, "unknown"));
            meta.addProperty("time", System.currentTimeMillis());
            Files.writeString(dir.resolve(safe + ".json"), VoidConfig.GSON.toJson(meta));
            log("Screenshot", "milestone", safe);
        } catch (IOException e) {
            VoidClientMod.LOGGER.error("Screenshot metadata failed", e);
        }
    }

    /** Persist enabled module/state data periodically; the file indicates an unclean exit. */
    public synchronized void saveCrashRecovery() {
        try {
            JsonObject root = new JsonObject();
            root.addProperty("version", 1);
            root.addProperty("time", System.currentTimeMillis());
            JsonArray modules = new JsonArray();
            for (Module module : ModuleManager.getInstance().getModules()) {
                if (!module.isEnabled() || modules.size() >= MAX_RECOVERY_MODULES) continue;
                JsonObject item = new JsonObject();
                item.addProperty("name", module.getName());
                item.addProperty("state", module.getState());
                modules.add(item);
            }
            root.add("modules", modules);
            atomicWrite(crashRecoveryPath, VoidConfig.GSON.toJson(root));
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Crash recovery save failed", e);
        }
    }

    public boolean hasCrashRecovery() { return Files.isRegularFile(crashRecoveryPath); }

    /** Restore only known modules from a validated snapshot, then consume it. */
    public synchronized boolean restoreCrashRecovery() {
        if (!hasCrashRecovery()) return false;
        if (MinecraftClient.getInstance().player == null) return false;
        try {
            JsonObject root = VoidConfig.GSON.fromJson(Files.readString(crashRecoveryPath), JsonObject.class);
            if (root == null || !root.has("modules") || !root.get("modules").isJsonArray()) return false;
            int restored = 0;
            for (var element : root.getAsJsonArray("modules")) {
                if (!element.isJsonObject() || !element.getAsJsonObject().has("name")) continue;
                String name = element.getAsJsonObject().get("name").getAsString();
                Module module = ModuleManager.getInstance().getModule(name);
                if (module != null && !module.isEnabled()) {
                    try {
                        module.enable();
                        if (element.getAsJsonObject().has("state")) {
                            String state = element.getAsJsonObject().get("state").getAsString();
                            if (state.length() <= 48 && state.matches("[A-Za-z0-9_:-]+")) module.setState(state);
                        }
                        restored++;
                    } catch (RuntimeException e) {
                        VoidClientMod.LOGGER.warn("Could not restore module " + name, e);
                    }
                }
            }
            Files.deleteIfExists(crashRecoveryPath);
            log("CrashRecovery", "restore", "modules=" + restored);
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.error("Crash recovery restore failed", e);
            return false;
        }
    }

    /** Clean exits remove the pending snapshot; JVM crashes leave it for the next run. */
    public synchronized void clearCrashRecovery() {
        try { Files.deleteIfExists(crashRecoveryPath); }
        catch (IOException e) { VoidClientMod.LOGGER.warn("Could not clear crash recovery", e); }
    }

    public boolean isJEILoaded() {
        return FabricLoader.getInstance().isModLoaded("jei") || FabricLoader.getInstance().isModLoaded("rei");
    }

    public void queryJEIRecipe(String itemId) {
        if (itemId == null || itemId.isBlank() || !isJEILoaded()) return;
        log("JEI", "recipe_query", itemId);
    }

    public void onDataPackReload() {
        try {
            com.voidclient.ai.RecipeDatabase.getInstance().init();
            log("DataPacks", "reload", "recipes_refreshed");
        } catch (RuntimeException e) {
            VoidClientMod.LOGGER.warn("Data pack recipe refresh failed", e);
        }
    }

    public void detectModpacks() {
        var loader = FabricLoader.getInstance();
        if (loader.isModLoaded("create")) {
            log("Modpack", "detected", "create");
            // P1 TRUTH: was getModule("Auto Smelt") — phantom, always null.
            // Create's auto-smelting overlaps our smelt-craft service; the
            // honest note is a log line, not a dead module disable.
            log("Modpack", "note", "create_autosmelt_overlaps_crafter_service");
        }
        if (loader.isModLoaded("ae2")) log("Modpack", "detected", "ae2");
        if (loader.isModLoaded("botania")) log("Modpack", "detected", "botania");
    }

    public void tick() {
        tickDiscord();
        long now = System.currentTimeMillis();
        if (now - lastRecoverySave >= 30_000) {
            lastRecoverySave = now;
            saveCrashRecovery();
        }
    }

    private static void atomicWrite(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, content);
        try {
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String safeText(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.length() > 256 ? value.substring(0, 256) : value;
    }

    private static String safeFileName(String value) {
        String safe = safeText(value, "milestone").replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isBlank() ? "milestone" : safe.substring(0, Math.min(96, safe.length()));
    }
}
