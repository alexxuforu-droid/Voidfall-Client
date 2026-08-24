package com.voidclient.multiplayer;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Server Detector: Automatically detects server software and anti-cheat.
 * Uses MOTD, server list, plugins list, and behavioral heuristics.
 */
public class ServerDetector {

    private static ServerDetector instance;

    private final Map<String, ServerProfile> knownServers = new ConcurrentHashMap<>();
    private final Map<String, AntiCheatProfile> serverProfiles = new ConcurrentHashMap<>();
    private AntiCheatProfile activeProfile = AntiCheatProfile.VANILLA;
    private String currentServer = "unknown";
    private String currentServerVersion = "unknown";
    private String currentServerSoftware = "unknown";
    private boolean detectionComplete = false;

    private ServerDetector() {
        loadKnownServers();
    }

    public static ServerDetector getInstance() {
        if (instance == null) {
            instance = new ServerDetector();
        }
        return instance;
    }

    /** Detect server on join */
    public void onServerConnect(ServerInfo serverInfo) {
        currentServer = serverInfo.address;
        detectionComplete = false;
        
        // Extract info from server address/MOTD
        String host = serverInfo.address.split(":")[0];
        
        // Check known servers first
        if (knownServers.containsKey(host)) {
            ServerProfile profile = knownServers.get(host);
            applyProfile(profile.antiCheat);
            detectionComplete = true;
            VoidClientMod.LOGGER.info("Known server detected: " + host + " -> " + profile.antiCheat);
            return;
        }

        // Schedule MOTD-based detection (passive only)
        scheduleMotdCheck();

        // Plugin list check via /plugins was removed — visible to admins and gets flagged.
        // Passive detection via MOTD + chat messages is sufficient.
        // If you really need plugin probing, trigger it manually with a command.
    }

    private void scheduleMotdCheck() {
        // Check MOTD after a few ticks
        com.voidclient.core.TaskScheduler.getInstance().schedule(() -> {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.getCurrentServerEntry() != null) {
                // Get MOTD using reflection since field name may vary
                String motd = getMotd(mc.getCurrentServerEntry());
                detectFromMotd(motd);
            }
        }, 100);
    }
    
    private String getMotd(net.minecraft.client.network.ServerInfo serverInfo) {
        try {
            // Try different field names for MOTD
            java.lang.reflect.Field[] fields = serverInfo.getClass().getDeclaredFields();
            for (java.lang.reflect.Field field : fields) {
                field.setAccessible(true);
                String name = field.getName().toLowerCase();
                if (name.contains("motd") || name.contains("description") || name.contains("name")) {
                    Object value = field.get(serverInfo);
                    if (value instanceof String) return (String) value;
                }
            }
        } catch (Exception e) {
            // Ignore
        }
        return "";
    }

    private void schedulePluginCheck() {
        // Intentionally disabled — see onServerConnect(). Auto-sending /plugins on join is
        // detectable by admins. Kept as no-op for manual/whitelisted use only.
    }

    private void detectFromMotd(String motd) {
        if (motd == null) return;
        
        String lower = motd.toLowerCase();
        
        // Detect anti-cheat from MOTD keywords
        if (lower.contains("nocheat") || lower.contains("ncp")) {
            applyProfile(AntiCheatProfile.NCP);
        } else if (lower.contains("spartan")) {
            applyProfile(AntiCheatProfile.SPARTAN);
        } else if (lower.contains("aac") || lower.contains("advancedanti")) {
            applyProfile(AntiCheatProfile.AAC);
        } else if (lower.contains("matrix")) {
            applyProfile(AntiCheatProfile.MATRIX);
        } else if (lower.contains("vulcan")) {
            applyProfile(AntiCheatProfile.VULCAN);
        } else if (lower.contains("watchdog")) {
            applyProfile(AntiCheatProfile.WATCHDOG);
        } else if (lower.contains("matrix")) {
            applyProfile(AntiCheatProfile.MATRIX);
        }

        // Detect server software
        if (lower.contains("paper")) currentServerSoftware = "Paper";
        else if (lower.contains("spigot")) currentServerSoftware = "Spigot";
        else if (lower.contains("purpur")) currentServerSoftware = "Purpur";
        else if (lower.contains("tuinity")) currentServerSoftware = "Tuinity";
        else if (lower.contains("airplane")) currentServerSoftware = "Airplane";
        else if (lower.contains("fabric")) currentServerSoftware = "Fabric";
        else if (lower.contains("forge")) currentServerSoftware = "Forge";
        
        // Detect popular servers
        if (lower.contains("hypixel")) {
            currentServer = "hypixel";
            applyProfile(AntiCheatProfile.WATCHDOG);
        } else if (lower.contains("mineplex")) {
            currentServer = "mineplex";
            applyProfile(AntiCheatProfile.MATRIX);
        } else if (lower.contains("cubecraft")) {
            currentServer = "cubecraft";
            applyProfile(AntiCheatProfile.VULCAN);
        } else if (lower.contains("the hive") || lower.contains("hive")) {
            currentServer = "thehive";
            applyProfile(AntiCheatProfile.VULCAN);
        } else if (lower.contains("2b2t")) {
            currentServer = "2b2t";
            applyProfile(AntiCheatProfile.VANILLA); // 2b2t is mostly vanilla
        } else if (lower.contains("minehut")) {
            currentServer = "minehut";
            applyProfile(AntiCheatProfile.AAC);
        }

        detectionComplete = true;
        VoidClientMod.LOGGER.info("Server detected: " + currentServer + " (" + currentServerSoftware + ") -> " + activeProfile.name);
    }

    public void onChatMessage(String message) {
        // Detect anti-cheat from chat messages
        String lower = message.toLowerCase();
        
        if (lower.contains("nocheat") || lower.contains("ncp")) {
            applyProfile(AntiCheatProfile.NCP);
        } else if (lower.contains("spartan")) {
            applyProfile(AntiCheatProfile.SPARTAN);
        } else if (lower.contains("aac")) {
            applyProfile(AntiCheatProfile.AAC);
        } else if (lower.contains("vulcan")) {
            applyProfile(AntiCheatProfile.VULCAN);
        } else if (lower.contains("matrix")) {
            applyProfile(AntiCheatProfile.MATRIX);
        } else if (lower.contains("watchdog")) {
            applyProfile(AntiCheatProfile.WATCHDOG);
        }

        // Detect server software from commands
        if (message.contains("Paper")) currentServerSoftware = "Paper";
        else if (message.contains("Spigot")) currentServerSoftware = "Spigot";
        else if (message.contains("Purpur")) currentServerSoftware = "Purpur";
        else if (message.contains("Tuinity")) currentServerSoftware = "Tuinity";
        else if (message.contains("Airplane")) currentServerSoftware = "Airplane";
        else if (message.contains("Fabric")) currentServerSoftware = "Fabric";
        else if (message.contains("Forge")) currentServerSoftware = "Forge";
    }

    public void onPluginList(String message) {
        // Parse /plugins or /pl output
        String lower = message.toLowerCase();
        
        if (lower.contains("nocheatplus")) applyProfile(AntiCheatProfile.NCP);
        else if (lower.contains("spartan")) applyProfile(AntiCheatProfile.SPARTAN);
        else if (lower.contains("aac")) applyProfile(AntiCheatProfile.AAC);
        else if (lower.contains("vulcan")) applyProfile(AntiCheatProfile.VULCAN);
        else if (lower.contains("matrix")) applyProfile(AntiCheatProfile.MATRIX);
        else if (lower.contains("watchdog")) applyProfile(AntiCheatProfile.WATCHDOG);
        
        // Detect other plugins for compatibility
        if (lower.contains("essentials")) serverProfiles.put("essentials", AntiCheatProfile.VANILLA);
        if (lower.contains("worldedit")) serverProfiles.put("worldedit", AntiCheatProfile.VANILLA);
        if (lower.contains("worldguard")) serverProfiles.put("worldguard", AntiCheatProfile.VANILLA);
        if (lower.contains("griefprevention")) serverProfiles.put("griefprevention", AntiCheatProfile.VANILLA);
        if (lower.contains("luckperms")) serverProfiles.put("luckperms", AntiCheatProfile.VANILLA);
    }

    private void applyProfile(AntiCheatProfile profile) {
        if (profile != activeProfile) {
            activeProfile = profile;
            VoidClientMod.LOGGER.info("Anti-cheat profile changed to: " + profile.name);
        }
    }

    private void loadKnownServers() {
        // Pre-populate with known servers
        knownServers.put("mc.hypixel.net", new ServerProfile("Hypixel", AntiCheatProfile.WATCHDOG, "Watchdog"));
        knownServers.put("play.mineplex.com", new ServerProfile("Mineplex", AntiCheatProfile.MATRIX, "Matrix"));
        knownServers.put("play.cubecraft.net", new ServerProfile("CubeCraft", AntiCheatProfile.VULCAN, "Vulcan"));
        knownServers.put("play.hivemc.com", new ServerProfile("The Hive", AntiCheatProfile.VULCAN, "Vulcan"));
        knownServers.put("2b2t.org", new ServerProfile("2b2t", AntiCheatProfile.VANILLA, "None"));
        knownServers.put("play.minehut.com", new ServerProfile("Minehut", AntiCheatProfile.AAC, "AAC"));
        knownServers.put("play.cubecraft.net", new ServerProfile("CubeCraft", AntiCheatProfile.VULCAN, "Vulcan"));
        knownServers.put("play.cubecraft.net", new ServerProfile("CubeCraft", AntiCheatProfile.VULCAN, "Vulcan"));
        
        // Common host patterns
        knownServers.put("play.", new ServerProfile("Generic", AntiCheatProfile.AAC, "AAC (default)"));
        knownServers.put("mc.", new ServerProfile("Generic", AntiCheatProfile.AAC, "AAC (default)"));
        knownServers.put("play.", new ServerProfile("Generic", AntiCheatProfile.AAC, "AAC (default)"));
    }

    public AntiCheatProfile getActiveProfile() {
        return activeProfile;
    }

    public void setProfile(AntiCheatProfile profile) {
        activeProfile = profile;
    }

    public String getCurrentServer() { return currentServer; }
    public String getServerSoftware() { return currentServerSoftware; }
    public String getServerVersion() { return currentServerVersion; }
    public boolean isDetectionComplete() { return detectionComplete; }

    public void setManualProfile(AntiCheatProfile profile) {
        activeProfile = profile;
        VoidClientMod.LOGGER.info("Manually set anti-cheat profile: " + profile.name);
    }

    public static class ServerProfile {
        public final String name;
        public final AntiCheatProfile antiCheat;
        public final String antiCheatName;

        public ServerProfile(String name, AntiCheatProfile antiCheat, String antiCheatName) {
            this.name = name;
            this.antiCheat = antiCheat;
            this.antiCheatName = antiCheatName;
        }
    }
}