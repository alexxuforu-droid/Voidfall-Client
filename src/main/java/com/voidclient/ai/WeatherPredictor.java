package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WeatherPredictor (Phase 4B-26): Tracks rain gradient and thunder timer
 * to predict fishing bonus activation and weather-dependent farming windows.
 */
public class WeatherPredictor {

    private static WeatherPredictor instance;

    // Weather state tracking
    private boolean wasRaining = false;
    private boolean wasThundering = false;
    private int rainStartTick = -1;
    private int thunderStartTick = -1;
    private int clearStartTick = -1;
    private int currentRainLevel = 0; // 0-100%
    private int currentThunderLevel = 0;

    // History for gradient calculation
    private final Deque<WeatherSnapshot> history = new ArrayDeque<>(600); // 30 seconds at 20 tps

    // Predictions
    private volatile boolean fishingBonusActive = false;
    private volatile int predictedRainDuration = 0;
    private volatile int predictedThunderDuration = 0;
    private volatile String forecast = "Clear";

    private WeatherPredictor() {}

    public static WeatherPredictor getInstance() {
        if (instance == null) instance = new WeatherPredictor();
        return instance;
    }

    /** Called every tick */
    public void tick() {
        var mc = MinecraftClient.getInstance();
        if (mc == null) return;
        var world = mc.world;
        if (world == null) return;

        long worldTime = world.getTimeOfDay();
        boolean raining = world.isRaining();
        boolean thundering = world.isThundering();

        // Detect transitions
        if (raining && !wasRaining) {
            rainStartTick = (int) worldTime;
            wasRaining = true;
            wasThundering = thundering;
        }
        if (thundering && !wasThundering) {
            thunderStartTick = (int) worldTime;
            wasThundering = true;
        }
        if (!raining && wasRaining) {
            clearStartTick = (int) worldTime;
            wasRaining = false;
            wasThundering = false;
        }

        // Update rain/thunder gradient (0-100%)
        float rainStrength = world.getRainGradient(1.0f);
        float thunderStrength = world.getThunderGradient(1.0f);
        currentRainLevel = (int) (rainStrength * 100);
        currentThunderLevel = (int) (thunderStrength * 100);

        // Record snapshot
        history.addLast(new WeatherSnapshot(worldTime, raining, thundering, rainStrength, thunderStrength));
        if (history.size() > 600) history.removeFirst();

        // Calculate predictions
        calculatePredictions(worldTime, raining, thundering);

        // Fishing bonus: active during rain, 20% faster fishing
        fishingBonusActive = raining && currentRainLevel > 30;
    }

    private void calculatePredictions(long worldTime, boolean raining, boolean thundering) {
        if (history.size() < 20) {
            forecast = wasRaining ? "Rain continuing" : "Clear";
            return;
        }

        // Analyze recent trend
        int rainCount = 0, thunderCount = 0;
        for (WeatherSnapshot s : history) {
            if (s.raining) rainCount++;
            if (s.thundering) thunderCount++;
        }

        double rainRatio = (double) rainCount / history.size();
        double thunderRatio = (double) thunderCount / history.size();

        // Simple prediction based on MC weather cycles
        // Rain typically lasts 0.5-1 day, thunder 0.5-7.5 minutes
        if (raining) {
            int elapsed = (int) (worldTime - rainStartTick);
            predictedRainDuration = Math.max(0, 24000 - elapsed); // max 1 day
            forecast = thundering ? "Thunderstorm (" + predictedRainDuration / 1000 + "s)" : "Rain (" + predictedRainDuration / 1000 + "s)";
        } else if (thundering) {
            int elapsed = (int) (worldTime - thunderStartTick);
            predictedThunderDuration = Math.max(0, 15000 - elapsed); // max 12.5 min
            forecast = "Thunder ending in " + predictedThunderDuration / 1000 + "s";
        } else {
            // Predict next rain based on cycle
            if (rainRatio > 0.3) {
                forecast = "Rain likely soon";
            } else {
                forecast = "Clear for " + (int)(24000 * (1 - rainRatio)) / 1000 + "s";
            }
        }
    }

    /** Is fishing bonus currently active? (rain > 30%) */
    public boolean isFishingBonusActive() {
        return fishingBonusActive;
    }

    /** Get time until fishing bonus activates (ticks) */
    public int getTicksUntilFishingBonus() {
        if (fishingBonusActive) return 0;
        // Can't accurately predict without weather cycle access, return estimate
        return wasRaining ? 100 : 24000; // 5s if raining but light, else 20min
    }

    /** Get time until rain stops (ticks) */
    public int getTicksUntilClear() {
        if (!wasRaining) return 0;
        return predictedRainDuration;
    }

    /** Get time until thunder stops (ticks) */
    public int getTicksUntilThunderEnds() {
        if (!wasThundering) return 0;
        return predictedThunderDuration;
    }

    /** Get current weather forecast string */
    public String getForecast() {
        return forecast;
    }

    /** Get rain gradient (0-1) */
    public float getRainGradient() {
        return currentRainLevel / 100f;
    }

    /** Get thunder gradient (0-1) */
    public float getThunderGradient() {
        return currentThunderLevel / 100f;
    }

    /** Should activate auto-fishing module? */
    public boolean shouldAutoFish() {
        return fishingBonusActive && currentRainLevel > 50;
    }

    /** Should pause farming that requires clear weather? */
    public boolean shouldPauseClearWeatherFarming() {
        return wasRaining || wasThundering;
    }

    /** Get weather history for external analysis */
    public List<WeatherSnapshot> getHistory() {
        return new ArrayList<>(history);
    }

    public void clear() { history.clear(); }

    // --- Data Classes ---

    public static class WeatherSnapshot {
        public final long worldTime;
        public final boolean raining;
        public final boolean thundering;
        public final float rainStrength;
        public final float thunderStrength;

        public WeatherSnapshot(long worldTime, boolean raining, boolean thundering,
                               float rainStrength, float thunderStrength) {
            this.worldTime = worldTime;
            this.raining = raining;
            this.thundering = thundering;
            this.rainStrength = rainStrength;
            this.thunderStrength = thunderStrength;
        }
    }
}