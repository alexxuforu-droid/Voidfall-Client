package com.voidclient.multiplayer;

/**
 * Anti-Cheat Profiles: Pre-configured settings for different anti-cheat systems.
 * Each profile defines how the anti-detection system should behave.
 */
public class AntiCheatProfile {
    // Static instances
    public static final AntiCheatProfile VANILLA = new AntiCheatProfile("Vanilla", true, 50, 100, 50, 10, 0.02f, 0.001f, 50, 10, 0.1f,
        true, 30000, false, true, 1800000, 600000, 30000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile NCP = new AntiCheatProfile("NoCheatPlus", true, 80, 150, 80, 15, 0.01f, 0.0005f, 30, 15, 0.2f,
        true, 60000, false, true, 1200000, 300000, 60000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile SPARTAN = new AntiCheatProfile("Spartan", true, 100, 200, 100, 20, 0.005f, 0.0002f, 20, 20, 0.3f,
        true, 120000, false, true, 900000, 180000, 120000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile AAC = new AntiCheatProfile("AAC", true, 70, 130, 70, 12, 0.015f, 0.001f, 40, 12, 0.15f,
        true, 45000, false, true, 1500000, 450000, 45000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile MATRIX = new AntiCheatProfile("Matrix", true, 90, 180, 90, 18, 0.008f, 0.0003f, 25, 18, 0.25f,
        true, 60000, false, true, 1200000, 300000, 60000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile VULCAN = new AntiCheatProfile("Vulcan", true, 75, 140, 75, 14, 0.012f, 0.0008f, 35, 14, 0.18f,
        true, 50000, false, true, 1200000, 400000, 50000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);
    
    public static final AntiCheatProfile WATCHDOG = new AntiCheatProfile("Watchdog", true, 120, 250, 120, 25, 0.003f, 0.0001f, 15, 25, 0.4f,
        true, 180000, false, true, 600000, 120000, 180000, false, 600000, false, 0.01f, 0.005f, true, true, true, 0.01f, 0.005f, true);

    // All fields - declared ONCE
    public final String name;
    public final boolean enabled;
    public final int baseClickDelay;
    public final int clickVariance;
    public final int microMovementInterval;
    public final float microMovementAmount;
    public final double movementVariance;
    public final double missChance;
    public final double missDelay;
    public final int fatigueIncrease;
    public final float jumpChance;
    public final boolean enableAFKSimulation;
    public final long afkThreshold;
    public final boolean enableAFKChat;
    public final boolean enableSessionManagement;
    public final long maxSessionDuration;
    public final long breakInterval;
    public final long breakDuration;
    public final boolean enableChatIntegration;
    public final long chatInterval;
    public final boolean respondToChat;
    public final float responseChance;
    public final float randomChatChance;
    public final boolean enableStatisticalMimicry;
    public final boolean enableMicroMovements;
    public final boolean randomizeJumpTiming;
    public final float responseChance2;
    public final float randomChatChance2;
    public final boolean enableStatisticalMimicry2;

    private AntiCheatProfile(String name, boolean enabled, int baseClickDelay, int clickVariance,
                             int microMovementInterval, float microMovementAmount, double movementVariance,
                             double missChance, double missDelay, int fatigueIncrease, float jumpChance,
                             boolean enableAFKSimulation, long afkThreshold, boolean enableAFKChat,
                             boolean enableSessionManagement, long maxSessionDuration, long breakInterval, long breakDuration,
                             boolean enableChatIntegration, long chatInterval, boolean respondToChat, float responseChance, float randomChatChance,
                             boolean enableStatisticalMimicry,
                             boolean enableMicroMovements, boolean randomizeJumpTiming,
                             float responseChance2, float randomChatChance2, boolean enableStatisticalMimicry2) {
        this.name = name;
        this.enabled = enabled;
        this.baseClickDelay = baseClickDelay;
        this.clickVariance = clickVariance;
        this.microMovementInterval = microMovementInterval;
        this.microMovementAmount = microMovementAmount;
        this.movementVariance = movementVariance;
        this.missChance = missChance;
        this.missDelay = missDelay;
        this.fatigueIncrease = fatigueIncrease;
        this.jumpChance = jumpChance;
        this.enableAFKSimulation = enableAFKSimulation;
        this.afkThreshold = afkThreshold;
        this.enableAFKChat = enableAFKChat;
        this.enableSessionManagement = enableSessionManagement;
        this.maxSessionDuration = maxSessionDuration;
        this.breakInterval = breakInterval;
        this.breakDuration = breakDuration;
        this.enableChatIntegration = enableChatIntegration;
        this.chatInterval = chatInterval;
        this.respondToChat = respondToChat;
        this.responseChance = responseChance;
        this.randomChatChance = randomChatChance;
        this.enableStatisticalMimicry = enableStatisticalMimicry;
        this.enableMicroMovements = enableMicroMovements;
        this.randomizeJumpTiming = randomizeJumpTiming;
        this.responseChance2 = responseChance2;
        this.randomChatChance2 = randomChatChance2;
        this.enableStatisticalMimicry2 = enableStatisticalMimicry2;
    }

    // No duplicate field declarations here - they are declared ONCE above the constructor

    public String getName() { return name; }
    
    public static AntiCheatProfile getByName(String name) {
        if (name == null) return VANILLA;
        if (name.equalsIgnoreCase("NCP")) return NCP;
        if (name.equalsIgnoreCase("Spartan")) return SPARTAN;
        if (name.equalsIgnoreCase("AAC")) return AAC;
        if (name.equalsIgnoreCase("Matrix")) return MATRIX;
        if (name.equalsIgnoreCase("Vulcan")) return VULCAN;
        if (name.equalsIgnoreCase("Watchdog")) return WATCHDOG;
        return VANILLA;
    }
}