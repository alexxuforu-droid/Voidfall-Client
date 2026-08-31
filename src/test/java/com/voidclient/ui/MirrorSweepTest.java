package com.voidclient.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 2 (MIRROR) — the consistency sweep, pinned.
 *
 * <p>The sweep itself is a one-time migration; these tests pin the
 * invariants so the drift can't come back:</p>
 * <ul>
 *   <li>The launcher status-bar legend shows the REAL keybinds
 *       (H toggles the HUD, F1 opens help — not the V mixup).</li>
 *   <li>The AI system prompt tells the player the real HUD key.</li>
 *   <li>The launcher CSS carries zero legacy token uses outside the
 *       alias block.</li>
 *   <li>Notification icons are glyph-only (no prose levels).</li>
 * </ul>
 */
class MirrorSweepTest {

    @Test
    void launcherLegendShowsRealKeys() throws Exception {
        String html = Files.readString(
            Path.of("launcher/ui/index.html"));
        // H = toggle HUD (toggleHudKey), F1 = searchable help — the legend
        // previously claimed 'V' (unbound) and 'H=HELP' (wrong).
        assertTrue(html.contains("<span class=\"kc\">H</span><span class=\"kc-label\">HUD</span>"),
            "legend must show H for HUD");
        assertTrue(html.contains("<span class=\"kc\">F1</span><span class=\"kc-label\">HELP</span>"),
            "legend must show F1 for help");
        assertFalse(html.contains("<span class=\"kc\">V</span>"),
            "V is unbound — the legend must not show it");
        assertFalse(html.contains("kc\">H</span><span class=\"kc-label\">HELP"),
            "H is the HUD toggle, not help");
    }

    @Test
    void systemPromptTellsTheRealHudKey() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(src.contains("\"[H]        Toggle HUD\\n\""),
            "the prompt must say H toggles the HUD (it said V — an unbound key)");
        assertFalse(src.contains("\"[V]        Toggle HUD\\n\""),
            "the stale [V] line must be gone");
    }

    @Test
    void hudIdleHintNamesTheRealEntryPoint() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/HudOverlay.java"));
        assertFalse(src.contains("V \\u00b7 open"),
            "the 'V · open' hint pointed at an unbound key");
        assertTrue(src.contains("/voidfall"),
            "the idle bar must name the real entry point");
    }

    @Test
    void launcherCssHasNoLegacyTokenUses() throws Exception {
        String css = Files.readString(
            Path.of("launcher/ui/app.css"));
        // Everything after the alias block must use canonical tokens only.
        String body = (css.split("Legacy aliases \\(deprecated v4\\.2\\.0; remove in v4\\.4\\)", 2))[1];
        String afterAliases = (body.split("\\}", 2))[1];
        for (String legacy : new String[]{"var(--cyan)", "var(--red)", "var(--green)",
                                           "var(--text)", "var(--dim)"}) {
            assertFalse(afterAliases.contains(legacy),
                "component CSS must use canonical tokens, found " + legacy);
        }
        // The aliases themselves stay for one more release (v4.4.0) per plan.
        assertTrue(css.contains("--cyan: var(--accent-brand);"),
            "the :root alias block must remain until v4.4");
    }

    @Test
    void notificationIconsAreGlyphOnly() throws Exception {
        // The plan: standardize to glyph-only in toast + log — the enum
        // must keep short glyphs, not prose words like "INFO"/"Error:".
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/notification/NotificationManager.java"));
        assertTrue(src.contains("INFO(\"\\u00a77i\""),
            "INFO glyph stays '§7i'");
        assertTrue(src.contains("SUCCESS(\"\\u00a7a+\""),
            "SUCCESS glyph stays '§a+'");
        assertTrue(src.contains("WARNING(\"\\u00a7e!\""),
            "WARNING glyph stays '§e!'");
        assertTrue(src.contains("ERROR(\"\\u00a7cx\""),
            "ERROR glyph stays '§cx'");
    }
}