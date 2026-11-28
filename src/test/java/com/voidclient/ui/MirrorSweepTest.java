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
        // P1: the launcher legend went lowercase ("hud"/"help") — pin the
        // case-insensitive shape so the KEYS stay pinned, not the casing.
        assertTrue(html.toLowerCase().contains("<span class=\"kc\">h</span><span class=\"kc-label\">hud</span>"),
            "legend must show H for HUD");
        assertTrue(html.toLowerCase().contains("<span class=\"kc\">f1</span><span class=\"kc-label\">help</span>"),
            "legend must show F1 for help");
        assertFalse(html.contains("<span class=\"kc\">V</span>"),
            "V is unbound — the legend must not show it");
        assertFalse(html.toLowerCase().contains("kc\">h</span><span class=\"kc-label\">help"),
            "H is the HUD toggle, not help");
    }

    @Test
    void systemPromptTellsTheRealHudKey() throws Exception {
        // SILK_LACQUER Wave 7: the prompt body lives in LlmPromptBuilder now.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/LlmPromptBuilder.java"));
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
        String css = Files.readString(Path.of("launcher/ui/app.css"));
        // SILK_LACQUER Wave 2 (CLEAN CUTS): the v4.4.0 milestone arrived and
        // the alias block was deleted as the plan + STYLE.md checklist
        // promised. Zero legacy tokens anywhere now — aliases included.
        // P1: --text was re-promoted to a first-class token (The Void theme
        // defines --text: #f0f0f2 directly) — the legacy ban is on the old
        // ACCENT-ALIASED tokens (cyan/red/green/dim), not on real tokens.
        for (String legacy : new String[]{"var(--cyan)", "var(--cyan-dim)",
                                           "var(--red)", "var(--green)",
                                           "var(--dim)"}) {
            assertFalse(css.contains(legacy),
                "the legacy token '" + legacy + "' must be fully gone at v4.4+");
        }
        // --text must be DEFINED (first-class), never aliased to the accent:
        assertTrue(css.contains("--text: #"),
            "--text must be a first-class defined token");
        assertFalse(css.contains("--text: var(--accent"),
            "--text must not be an accent alias (the legacy shape)");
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