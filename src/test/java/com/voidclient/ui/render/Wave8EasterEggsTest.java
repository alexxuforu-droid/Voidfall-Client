package com.voidclient.ui.render;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 8 (EMBER) — easter-egg contracts.
 *
 * <p>Three things are pinned:</p>
 * <ol>
 *   <li>{@code rotateHue} math via the public {@code rainbowShift}:
 *       off by default (identity), on = hue actually rotates while
 *       alpha + achromatic colors are preserved.</li>
 *   <li>The singleplayer gate: all four egg commands must call
 *       {@code requireSingleplayer} (source-pinned so a future
 *       refactor can't silently drop the gate).</li>
 *   <li>The toggle round-trips and is session-scoped (never persisted —
 *       a fresh JVM starts black).</li>
 * </ol>
 */
class Wave8EasterEggsTest {

    @AfterEach
    void resetRainbow() {
        // Tests must leave global state as they found it.
        if (VoidRender.isSessionRainbow()) VoidRender.toggleSessionRainbow();
    }

    @Test
    void rainbowShiftIsIdentityWhenOff() {
        if (VoidRender.isSessionRainbow()) VoidRender.toggleSessionRainbow();
        int accent = 0xFF63D8D2;
        assertEquals(accent, VoidRender.rainbowShift(accent),
            "with konami off, rainbowShift must be a no-op");
    }

    @Test
    void rainbowShiftRotatesHueWhenOn() {
        if (!VoidRender.isSessionRainbow()) VoidRender.toggleSessionRainbow();
        try {
            int accent = 0xFF63D8D2; // cyan
            int shifted = VoidRender.rainbowShift(accent);
            assertNotEquals(accent, shifted,
                "with konami on, the accent hue must actually move");
            // Alpha preserved
            assertEquals((accent >>> 24), (shifted >>> 24),
                "alpha channel must survive the hue rotation");
        } finally {
            VoidRender.toggleSessionRainbow();
        }
    }

    @Test
    void rainbowShiftPreservesAchromaticColors() {
        if (!VoidRender.isSessionRainbow()) VoidRender.toggleSessionRainbow();
        try {
            // Pure grays have no hue to rotate — must pass through.
            assertEquals(0xFF808080, VoidRender.rainbowShift(0xFF808080));
            assertEquals(0xFF000000, VoidRender.rainbowShift(0xFF000000));
            assertEquals(0xFFFFFFFF, VoidRender.rainbowShift(0xFFFFFFFF));
        } finally {
            VoidRender.toggleSessionRainbow();
        }
    }

    @Test
    void toggleSessionRainbowRoundTrips() {
        boolean before = VoidRender.isSessionRainbow();
        boolean after = VoidRender.toggleSessionRainbow();
        assertEquals(!before, after, "toggle must flip the state");
        assertEquals(before, VoidRender.toggleSessionRainbow(),
            "toggling twice must restore the original state");
    }

    @Test
    void easterEggCommandsAreSingleplayerGated() throws Exception {
        // Source-pin: all four egg literals must route through the
        // requireSingleplayer gate. If a future refactor drops the gate,
        // this fails and the eggs become server-visible — the exact
        // anti-cheat-surface risk the plan called out.
        Path src = Path.of("src/main/java/com/voidclient/command/VoidCommand.java");
        String body = Files.readString(src);
        for (String egg : new String[]{"hug", "coffee", "konami", "credits"}) {
            int litIdx = body.indexOf("literal(\"" + egg + "\")");
            assertTrue(litIdx >= 0, "missing /voidfall " + egg + " command");
            // Find the executes block that follows and check for the gate call
            int windowEnd = Math.min(body.length(), litIdx + 600);
            String window = body.substring(litIdx, windowEnd);
            assertTrue(window.contains("requireSingleplayer("),
                "/voidfall " + egg + " must call requireSingleplayer() — the singleplayer gate");
        }
    }

    @Test
    void gateRefusesOnServersByDelegation() throws Exception {
        // The gate itself must consult isInSingleplayer — source-pinned.
        Path src = Path.of("src/main/java/com/voidclient/command/VoidCommand.java");
        String body = Files.readString(src);
        int gateIdx = body.indexOf("private static boolean requireSingleplayer");
        assertTrue(gateIdx >= 0, "requireSingleplayer helper must exist");
        String window = body.substring(gateIdx, Math.min(body.length(), gateIdx + 700));
        assertTrue(window.contains("isInSingleplayer"),
            "the gate must consult client.isInSingleplayer()");
    }
}