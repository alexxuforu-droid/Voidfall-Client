package com.voidclient.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 7 (WELD) — consolidated helpers.
 *
 * <p>Two contracts:</p>
 * <ol>
 *   <li>{@link VoidFormat} — the shared formatters that replaced 5 HP-
 *       formatting sites with 3 precisions. Locale-pinned, null-safe.</li>
 *   <li>{@link SafetyContext} — the plan's risk note required pinning
 *       the current power-cap behavior BEFORE the refactor; the headless
 *       tests here pin the pure-function parts, and source-pins assert
 *       the delegation landed.</li>
 * </ol>
 */
class WeldConsolidationTest {

    // ---- VoidFormat ----

    @Test
    void hpFormatsWholeNumbers() {
        assertEquals("17/20", VoidFormat.hp(16.7f, 20f));
        assertEquals("20/20", VoidFormat.hp(20f, 20f));
        assertEquals("0/20", VoidFormat.hp(0f, 20f));
    }

    @Test
    void hpPreciseFormatsOneDecimal() {
        assertEquals("16.5/20.0", VoidFormat.hpPrecise(16.5f, 20f));
        assertEquals("0.0/20.0", VoidFormat.hpPrecise(0f, 20f));
    }

    @Test
    void hpPercentWholeNumbers() {
        assertEquals("85%", VoidFormat.hpPercent(17f, 20f));
        assertEquals("0%", VoidFormat.hpPercent(0f, 20f));
        assertEquals("50%", VoidFormat.hpPercent(10f, 20f));
    }

    @Test
    void formattersAreLocaleStable() {
        // %.1f under a Turkish default locale could render "16,5" — the
        // helpers pin Locale.ROOT so the decimal separator never flips.
        java.util.Locale prev = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(new java.util.Locale("tr", "TR"));
            assertEquals("16.5/20.0", VoidFormat.hpPrecise(16.5f, 20f));
            assertEquals("16,5/20,0".equals(VoidFormat.hpPrecise(16.5f, 20f))
                ? "UNEXPECTED" : "ok", "ok");
        } finally {
            java.util.Locale.setDefault(prev);
        }
    }

    @Test
    void formatorsGuardNonFinite() {
        assertEquals("?", VoidFormat.hp(Float.NaN, 20f));
        assertEquals("?", VoidFormat.hp(20f, Float.NaN));
        assertEquals("?", VoidFormat.hp(Float.POSITIVE_INFINITY, 20f));
        assertEquals("?", VoidFormat.hpPercent(Float.NaN, 20f));
        assertEquals("?", VoidFormat.duration(-1));
        assertEquals("?", VoidFormat.pct(Float.NaN));
    }

    @Test
    void durationFormats() {
        assertEquals("0:05", VoidFormat.duration(5_000L));
        assertEquals("2:05", VoidFormat.duration(125_000L));
        assertEquals("61:00", VoidFormat.duration(3_660_000L));
        assertEquals("<1s", VoidFormat.durationCompact(500L));
        assertEquals("45s", VoidFormat.durationCompact(45_000L));
        assertEquals("5m", VoidFormat.durationCompact(300_000L));
        assertEquals("3h", VoidFormat.durationCompact(3 * 3_600_000L));
        assertEquals("2d", VoidFormat.durationCompact(48 * 3_600_000L));
    }

    @Test
    void pctClampsAndFormats() {
        assertEquals("42.5%", VoidFormat.pct(0.425f));
        assertEquals("100.0%", VoidFormat.pct(1.5f));   // clamps up
        assertEquals("0.0%", VoidFormat.pct(-0.5f));   // clamps down
    }

    // ---- SafetyContext: pinned power-cap semantics ----

    @Test
    void capPowerLevelPinsCurrentBehavior() throws Exception {
        // THE plan-mandated pin: the refactor must be observationally a
        // no-op. In a headless test MinecraftClient.getInstance() is null
        // so isServer() == false, therefore NO cap applies — any level
        // passes through unchanged. This is exactly the old inline logic:
        // "config lookup throws -> return powerLevel".
        for (int lvl : new int[]{0, 1, 3, 5}) {
            assertEquals(lvl, SafetyContext.capPowerLevel(lvl),
                "headless (no client) must not cap power level " + lvl);
        }
    }

    @Test
    void capPowerLevelZeroAlwaysStaysZero() {
        assertEquals(0, SafetyContext.capPowerLevel(0));
        assertEquals(0, SafetyContext.capPowerLevel(-3));
    }

    @Test
    void isServerFailsPermissiveWhenHeadless() {
        // No MinecraftClient in tests -> false (matches old
        // AiOrchestrator.isServerContext exactly).
        assertFalse(SafetyContext.isServer());
        assertTrue(SafetyContext.isLocal());
    }

    // ---- delegation source-pins ----

    @Test
    void moduleAndOrchestratorDelegateToSafetyContext() throws Exception {
        String module = Files.readString(
            Path.of("src/main/java/com/voidclient/module/Module.java"));
        assertTrue(module.contains("SafetyContext.capPowerLevel(powerLevel)"),
            "Module.getEffectivePowerLevel must delegate to SafetyContext");

        String orch = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(orch.contains("SafetyContext.isServer()"),
            "AiOrchestrator.isServerContext must delegate to SafetyContext");
        assertFalse(orch.contains("!mc.isInSingleplayer()"),
            "the orchestrator must not inline its own singleplayer check anymore");
    }

    @Test
    void commandIntrospectorExistsAndIsPublic() throws Exception {
        var cls = Class.forName("com.voidclient.core.CommandIntrospector");
        assertTrue(java.lang.reflect.Modifier.isPublic(cls.getModifiers()));
        assertNotNull(cls.getMethod("inspect", com.mojang.brigadier.CommandDispatcher.class));
        assertNotNull(cls.getMethod("renderChatLines", com.mojang.brigadier.CommandDispatcher.class));
        assertNotNull(cls.getMethod("renderMarkdown", com.mojang.brigadier.CommandDispatcher.class));
    }

    @Test
    void showHelpUsesIntrospectionWithFallback() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(src.contains("CommandIntrospector.renderChatLines(activeDispatcher)"),
            "showHelp must render from the live dispatcher");
        assertTrue(src.contains("activeDispatcher = dispatcher;"),
            "the dispatcher must be captured at registration");
    }
}