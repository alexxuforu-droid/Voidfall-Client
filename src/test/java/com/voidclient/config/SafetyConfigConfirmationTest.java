package com.voidclient.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 7 (BEACON) — confirmation toggle.
 *
 * <p>Pins the {@code requireConfirmation} / {@code skipConfirmations} contract
 * so a future refactor can't accidentally flip the default to "always skip"
 * (which would defeat the safety net).</p>
 */
class SafetyConfigConfirmationTest {

    @Test
    void requireConfirmationDefaultsTrue() {
        var cfg = new VoidConfig.SafetyConfig();
        assertTrue(cfg.requireConfirmation,
            "requireConfirmation must default to true — the gate that prevents accidental destruction");
    }

    @Test
    void skipConfirmationsDefaultsFalse() {
        var cfg = new VoidConfig.SafetyConfig();
        assertFalse(cfg.skipConfirmations,
            "skipConfirmations must default to false so confirmation is honored on first run");
    }

    @Test
    void otherSafetyFlagsUntouchedByBeaconWave() {
        // Pin the unrelated defaults so the Wave 7 changes don't accidentally
        // disturb them. (The names + values come from VoidConfig.SafetyConfig.)
        var cfg = new VoidConfig.SafetyConfig();
        assertTrue(cfg.enabled);
        assertTrue(cfg.lavaDetection);
        assertTrue(cfg.fallPrevention);
        assertTrue(cfg.mobAvoidance);
        assertTrue(cfg.autoEat);
        assertTrue(cfg.autoTotem);
        assertEquals(0.2f, cfg.healthThreshold, 0.0001f);
    }

    @Test
    void requireConfirmationToggleRoundTrips() {
        var cfg = new VoidConfig.SafetyConfig();
        cfg.requireConfirmation = false;
        assertFalse(cfg.requireConfirmation);
        cfg.requireConfirmation = true;
        assertTrue(cfg.requireConfirmation);
    }

    @Test
    void skipConfirmationsToggleRoundTrips() {
        var cfg = new VoidConfig.SafetyConfig();
        cfg.skipConfirmations = true;
        assertTrue(cfg.skipConfirmations);
        cfg.skipConfirmations = false;
        assertFalse(cfg.skipConfirmations);
    }

    @Test
    void runtimeSkipSetterRoundTrips() {
        // setRuntimeSkipConfirmations must accept both true and false cleanly.
        // We don't assert on the static field directly (it's package-private)
        // but the method must be invokable from any thread without throwing.
        assertDoesNotThrow(() -> VoidConfig.setRuntimeSkipConfirmations(true));
        assertDoesNotThrow(() -> VoidConfig.setRuntimeSkipConfirmations(false));
        assertDoesNotThrow(() -> VoidConfig.setRuntimeSkipConfirmations(true));
        // restore default
        VoidConfig.setRuntimeSkipConfirmations(false);
    }
}