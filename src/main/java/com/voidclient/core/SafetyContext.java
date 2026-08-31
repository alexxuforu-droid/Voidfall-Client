package com.voidclient.core;

import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;

/**
 * GLASS_MARROW Vein 7 (WELD) — the single source of truth for "where am I
 * and what am I allowed to do."
 *
 * <p>Three sites previously each decided this independently:</p>
 * <ul>
 *   <li>{@code AiOrchestrator.isServerContext()} — "is this a server?"</li>
 *   <li>{@code VoidConfig.automation.antiDetection} — "should I behave?"</li>
 *   <li>{@code Module.getEffectivePowerLevel()} — the per-module cap,
 *       inlining both checks with its own {@code isInSingleplayer()} read</li>
 * </ul>
 *
 * <p>Drift between them meant the orchestrator could throttle itself on a
 * server while a module happily ran at full power (or the reverse). All
 * three now delegate here so they cannot disagree.</p>
 *
 * <p>Behavior is pinned by {@code SafetyContextTest} — this refactor must
 * be a no-op observationally, per the plan's risk note ("add a test that
 * pins the current power level cap behavior before refactoring").</p>
 */
public final class SafetyContext {

    private SafetyContext() {}

    /** True when playing on a remote server (i.e. NOT singleplayer/LAN-host). */
    public static boolean isServer() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            return mc != null && !mc.isInSingleplayer();
        } catch (Throwable headless) {
            // Unit tests / headless: no client, treat as the permissive case
            // (matches the old AiOrchestrator behavior exactly).
            return false;
        }
    }

    /** True in singleplayer or a self-hosted LAN world. */
    public static boolean isLocal() {
        return !isServer();
    }

    /**
     * True when anti-detection behavior should apply: on servers AND the
     * user hasn't disabled the toggle.
     */
    public static boolean isAntiDetectionActive() {
        try {
            VoidConfig config = VoidConfig.getInstance();
            return isServer()
                && config != null
                && config.automation != null
                && config.automation.antiDetection;
        } catch (Throwable headless) {
            return false;
        }
    }

    /**
     * The effective module power level after applying the anti-detection
     * cap: on servers with anti-detection on, capped at 1; otherwise the
     * raw level. Exact semantics of the old inline logic in
     * {@code Module.getEffectivePowerLevel()}.
     */
    public static int capPowerLevel(int powerLevel) {
        if (powerLevel <= 0) return 0;
        try {
            if (isAntiDetectionActive()) {
                return Math.min(powerLevel, 1);
            }
        } catch (Throwable ignored) {}
        return powerLevel;
    }
}