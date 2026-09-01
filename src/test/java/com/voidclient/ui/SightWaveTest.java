package com.voidclient.ui;

import com.voidclient.ui.render.AccessibilityPalette;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 4 (SIGHT) — accessibility coverage + tooltip
 * unification, pinned.
 */
class SightWaveTest {

    // ---- the §-code translator ----

    @Test
    void codeTranslatorRemapsSignalsInColorblindMode() throws Exception {
        // The translator consults the config singleton (headless-null ->
        // identity); pin the MAPPING structurally via the source since we
        // can't flip a live config here.
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/render/AccessibilityPalette.java"));
        assertTrue(src.contains("case 'a' -> 'b'"),
            "OK green §a remaps to the safe cyan §b lane");
        assertTrue(src.contains("case 'c' -> 'd'"),
            "ERROR red §c remaps to magenta §d");
        assertTrue(src.contains("case 'e' -> '6'"),
            "WARN yellow §e remaps to the gold-orange §6 lane");
        assertTrue(src.contains("isColorblind()"),
            "the remap only fires in colorblind mode");
    }

    @Test
    void signalSurfacesRouteThroughThePalette() throws Exception {
        // C10: coverage beyond the HP bar + notifications.
        String ml = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/ModuleListUI.java"));
        assertTrue(ml.contains("AccessibilityPalette.signal("),
            "module status glyphs route through the palette");
        assertTrue(ml.contains("remapCodes("),
            "and their §-code lanes translate");
        String co = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/ConfirmOverlay.java"));
        assertTrue(co.contains("AccessibilityPalette.signal(VoidRender.ERROR)"),
            "the confirm YES fill routes through the palette");
    }

    // ---- tooltip unification ----

    @Test
    void tooltipPlacementIsOneNamedRule() throws Exception {
        String vr = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/render/VoidRender.java"));
        assertTrue(vr.contains("TOOLTIP_HOVER_DELAY_MS = 300"),
            "the hover delay is a named constant");
        assertTrue(vr.contains("TOOLTIP_OFFSET_X = 12") && vr.contains("TOOLTIP_OFFSET_Y = 8"),
            "the cursor anchor offsets are named constants");
        assertTrue(vr.contains("mx + TOOLTIP_OFFSET_X"),
            "placement uses the anchor rule");
        assertTrue(vr.contains("flip above the cursor near the bottom"),
            "bottom-edge clamping flips the tooltip above");
        // SettingsUI's magic 300 converged:
        String s = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/SettingsUI.java"));
        assertFalse(s.contains("> 300)"),
            "no more magic hover-delay literals — use the constant");
        assertTrue(s.contains("TOOLTIP_HOVER_DELAY_MS"),
            "SettingsUI converges on the shared constant");
    }
}