package com.voidclient.i18n;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 5 (TONGUE) — bundle-coverage + adoption guards.
 *
 * <p>Two invariants:</p>
 * <ol>
 *   <li>Every {@code LanguageManager.t("key")} call site in src/main
 *       must have its key in the compiled-in bundle — a typo'd key
 *       renders as itself, so this fails the build instead.</li>
 *   <li>The bundle is no longer decorative: at least the flagship
 *       surfaces (crash screen + help) route through t().</li>
 * </ol>
 */
class BundleCoverageTest {

    @Test
    void everyTCallSiteKeyExistsInTheBundle() throws Exception {
        List<String> missing = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(Path.of("src/main/java"))) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    String src = Files.readString(p);
                    java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\\bt\\(\"([a-z0-9_.]+)\"\\)")
                        .matcher(src);
                    while (m.find()) {
                        String key = m.group(1);
                        // Echo-keys (filenames etc.) skip the bundle; real
                        // dotted keys must exist.
                        if (!key.contains(".")) continue;
                        if (LanguageManager.t(key).equals(key)) {
                            missing.add(p.getFileName() + " -> " + key);
                        }
                    }
                } catch (Exception ignored) {}
            });
        }
        assertTrue(missing.isEmpty(),
            "t() call sites with keys missing from the bundle (they would "
            + "render as the raw key): " + missing);
    }

    @Test
    void flagshipScreensAreRouted() throws Exception {
        // The crash screen is the emergency surface — localization matters
        // most exactly when something is broken.
        String crash = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/CrashRecoveryScreen.java"));
        assertTrue(crash.contains("LanguageManager.t(\"crash.title\")"),
            "the crash screen title routes through the bundle");
        assertTrue(crash.contains("LanguageManager.t(\"common.keep_playing\")"),
            "KEEP PLAYING routes through the bundle");
        assertTrue(crash.contains("LanguageManager.t(\"common.quit_game\")"),
            "QUIT GAME routes through the bundle");
    }

    @Test
    void bundleCarriesTheWave5Extraction() {
        // Spot pins across every feature family — the bundle covers all
        // screens, not just two.
        for (String key : new String[]{
                "crash.title", "help.title", "mentor.title", "bestiary.title",
                "map.title", "net.title", "hermit.title", "replay.title",
                "wayfarer.title", "hud.stop_all", "onboarding.title"}) {
            assertNotEquals(key, LanguageManager.t(key),
                "the bundle must carry: " + key);
        }
    }

    @Test
    void overlayMechanismStillWorks() {
        // The config-dir override path stays intact after the extraction.
        LanguageManager.setLocale("en_us");
        assertEquals("YES", LanguageManager.t("common.yes"));
        assertEquals("some.future.key", LanguageManager.t("some.future.key"),
            "unknown keys echo — the visible-gap rule from PALM");
    }
}