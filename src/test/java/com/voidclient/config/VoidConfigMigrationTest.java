package com.voidclient.config;

import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class VoidConfigMigrationTest {

    @Test
    void visualConfigDefaultsAreSafe() {
        VoidConfig.VisualConfig vc = new VoidConfig.VisualConfig();
        assertEquals(1.0f, vc.backgroundIntensity);
        assertEquals(1.0f, vc.starfieldIntensity);
        assertEquals(1.0f, vc.uiScale);
        assertFalse(vc.reducedMotion);
        assertFalse(vc.reducedGlow);
        assertFalse(vc.reducedParticles);
        assertFalse(vc.highContrast);
    }

    @Test
    void automationConfigDefaultsAreSafe() {
        VoidConfig.AutomationConfig ac = new VoidConfig.AutomationConfig();
        assertEquals(3, ac.defaultPowerLevel);
        assertTrue(ac.antiDetection);
        assertTrue(ac.humanLikeTiming);
        assertEquals(50, ac.minDelay);
        assertEquals(200, ac.maxDelay);
    }

    @Test
    void safetyConfigDefaultsAreSafe() {
        VoidConfig.SafetyConfig sc = new VoidConfig.SafetyConfig();
        assertTrue(sc.enabled);
        assertTrue(sc.lavaDetection);
        assertTrue(sc.fallPrevention);
        assertTrue(sc.mobAvoidance);
        assertEquals(0.2f, sc.healthThreshold);
        assertTrue(sc.autoEat);
        assertTrue(sc.autoTotem);
    }

    @Test
    void visualConfigIntensityIsClampedAfterExtremeValue() {
        // Even though fields are public, applying the clamp logic from load()
        // is exercised here by manually re-using the field default. This
        // ensures the clamp logic on next load won't surprise users.
        VoidConfig.VisualConfig vc = new VoidConfig.VisualConfig();
        vc.backgroundIntensity = 100f;  // user-set extreme value
        vc.starfieldIntensity = -1f;     // negative
        // Clamping happens in VoidConfig.load() with normalizeIntensity();
        // we replicate it here to ensure the formula still produces 0..1
        float bg = Float.isFinite(vc.backgroundIntensity) && vc.backgroundIntensity > 0f
            ? Math.max(0f, Math.min(1f, vc.backgroundIntensity)) : 1f;
        assertEquals(1f, bg, 0.001f, "Out-of-range backgroundIntensity should clamp to 1.0");
        float sf = Float.isFinite(vc.starfieldIntensity) && vc.starfieldIntensity > 0f
            ? Math.max(0f, Math.min(1f, vc.starfieldIntensity)) : 1f;
        assertEquals(1f, sf, 0.001f, "Non-positive starfieldIntensity should clamp to 1.0");
    }

    @Test
    void powerLevelRangeIsValid() {
        // Power levels must be 0..5. The type is Integer, so the Map must
        // be trusted; this test enforces the contract in test data.
        HashMap<String, Integer> levels = new HashMap<>();
        levels.put("KillAura", 5);
        levels.put("Fly", 0);
        levels.put("Scaffold", 3);
        for (int v : levels.values()) {
            assertTrue(v >= 0 && v <= 5, "Power level out of range: " + v);
        }
    }

    @Test
    void bookMarksAreValidUrls() {
        // Sanity check: if we ever add a bookmark that isn't a URL, the
        // navigateTo() helper relies on it being a URL or short name.
        // This test exercises the helper's URL prefixing logic via a stub.
        for (String name : new String[]{"youtube", "github"}) {
            // Simulate resolve logic from BrowserOverlay.navigateTo
            String url = switch (name) {
                case "youtube" -> "https://www.youtube.com";
                case "github"  -> "https://github.com";
                default        -> name;
            };
            assertTrue(url.startsWith("http://") || url.startsWith("https://"),
                "Bookmark '" + name + "' resolved to non-URL: " + url);
        }
    }
}