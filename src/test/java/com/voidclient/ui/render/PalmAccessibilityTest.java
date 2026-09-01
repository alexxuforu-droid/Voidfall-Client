package com.voidclient.ui.render;

import com.voidclient.config.VoidConfig;
import com.voidclient.i18n.LanguageManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 5 (PALM) — accessibility contracts.
 *
 * <p>Three surfaces:</p>
 * <ol>
 *   <li>{@link AccessibilityPalette} — the deuteranopia-safe remap
 *       (green→teal, red→magenta, yellow→orange) and the
 *       high-contrast brightening. Identity for accent/text colors and
 *       in normal mode.</li>
 *   <li>{@link VoidConfig.VisualConfig} — the new persisted fields
 *       (fontScale bounds, colorMode, leftHandMode) with sane defaults.</li>
 *   <li>{@link LanguageManager} — the en_us scaffolding: known keys
 *       translate, unknown keys echo (visible, never crash), bad locale
 *       tags normalize to en_us.</li>
 * </ol>
 */
class PalmAccessibilityTest {

    // ---- palette ----

    @Test
    void paletteRemapsSignalsWhenColorblind() {
        // Every remapped signal must actually CHANGE (the whole point of
        // the remap), and every source/target pair must differ by a
        // visible margin (>16 on at least one channel).
        int[][] pairs = {
            {VoidRender.OK, AccessibilityPalette.CB_OK},
            {VoidRender.ERROR, AccessibilityPalette.CB_ERR},
            {VoidRender.WARN, AccessibilityPalette.CB_WARN},
        };
        for (int[] p : pairs) {
            int dr = Math.abs(((p[0] >> 16) & 0xFF) - ((p[1] >> 16) & 0xFF));
            int dg = Math.abs(((p[0] >> 8) & 0xFF) - ((p[1] >> 8) & 0xFF));
            int db = Math.abs((p[0] & 0xFF) - (p[1] & 0xFF));
            int maxDelta = Math.max(dr, Math.max(dg, db));
            assertTrue(maxDelta > 16,
                "each remap must be visually distinct from its source: "
                    + String.format("%06X->%06X", p[0] & 0xFFFFFF, p[1] & 0xFFFFFF));
        }
    }

    @Test
    void paletteKeepsThreeDistinctTargets() {
        // The three remapped signals must stay mutually distinguishable:
        // no two targets may be within 24 of each other on BOTH R and B
        // (the channels deuteranopia relies on).
        int[] targets = {AccessibilityPalette.CB_OK, AccessibilityPalette.CB_ERR, AccessibilityPalette.CB_WARN};
        for (int i = 0; i < targets.length; i++) {
            for (int j = i + 1; j < targets.length; j++) {
                int rDiff = Math.abs(((targets[i] >> 16) & 0xFF) - ((targets[j] >> 16) & 0xFF));
                int bDiff = Math.abs((targets[i] & 0xFF) - (targets[j] & 0xFF));
                assertFalse(rDiff < 24 && bDiff < 24,
                    "targets " + i + " and " + j + " are too close for deuteranopia");
            }
        }
    }

    @Test
    void paletteSignalIsIdentityForNormalMode() {
        // With no config available (headless), signal() must pass through.
        assertEquals(VoidRender.OK, AccessibilityPalette.signal(VoidRender.OK));
        assertEquals(VoidRender.ACCENT, AccessibilityPalette.signal(VoidRender.ACCENT),
            "the brand cyan is already safe — identity");
        assertEquals(VoidRender.TEXT, AccessibilityPalette.signal(VoidRender.TEXT),
            "non-signal colors never remap");
    }

    // ---- VisualConfig fields ----

    @Test
    void accessibilityFieldsHaveSaneDefaults() {
        VoidConfig.VisualConfig v = new VoidConfig.VisualConfig();
        assertEquals(1.0f, v.fontScale, 0.0001f, "font scale defaults to 100%");
        assertEquals("normal", v.colorMode, "color mode defaults to normal");
        assertFalse(v.leftHandMode, "left-hand mode defaults off");
        assertFalse(v.isColorblind());
        assertFalse(v.isHighContrastExtra());
        assertTrue(v.isColorblind() == ("colorblind".equalsIgnoreCase(v.colorMode)));
    }

    @Test
    void colorModeAcceptsAllThreeVariants() {
        VoidConfig.VisualConfig v = new VoidConfig.VisualConfig();
        for (String mode : new String[]{"normal", "colorblind", "highcontrast"}) {
            v.colorMode = mode;
            assertEquals(mode, v.colorMode);
        }
        v.colorMode = "colorblind";
        assertTrue(v.isColorblind());
        v.colorMode = "highcontrast";
        assertFalse(v.isColorblind());
        assertTrue(v.isHighContrastExtra());
    }

    // ---- LanguageManager ----

    @Test
    void knownKeysTranslate() {
        LanguageManager.setLocale("en_us");
        assertEquals("KEEP PLAYING", LanguageManager.t("common.keep_playing"));
        assertEquals("QUIT GAME", LanguageManager.t("common.quit_game"));
        assertEquals("YES", LanguageManager.t("common.yes"));
    }

    @Test
    void unknownKeysEchoNotCrash() {
        LanguageManager.setLocale("en_us");
        assertEquals("some.missing.key", LanguageManager.t("some.missing.key"),
            "missing keys return the key — visible so gaps get noticed, never a crash");
        assertEquals("", LanguageManager.t(null));
    }

    @Test
    void badLocaleTagsNormalize() {
        LanguageManager.setLocale("not a locale!!");
        assertEquals("en_us", LanguageManager.locale());
        LanguageManager.setLocale("EN-US");
        assertEquals("en_us", LanguageManager.locale(),
            "hyphenated uppercase tags normalize to underscore form");
        LanguageManager.setLocale("");
        assertEquals("en_us", LanguageManager.locale());
    }
}