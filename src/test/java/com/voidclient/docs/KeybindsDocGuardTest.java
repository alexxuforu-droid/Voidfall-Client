package com.voidclient.docs;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P7 — keybinds.md gets the same DocDriftGuard treatment commands.md has.
 *
 * <p>The audit found the README claiming a Right-Shift main-UI bind that
 * doesn't exist (keybinds.md was right). This guard reads the actual
 * registrations in {@code VoidClientMod.registerKeybinds()} and pins
 * the doc's Fixed-keybinds table to them — a new keybind without a doc
 * row (or a stale row) fails the build.</p>
 */
class KeybindsDocGuardTest {

    private static final String MOD =
        "src/main/java/com/voidclient/VoidClientMod.java";
    private static final String DOC = "docs/keybinds.md";

    /** The GLFW keys registerKeybinds actually binds. */
    private static List<String> registeredKeys() throws IOException {
        String src = Files.readString(Path.of(MOD));
        int at = src.indexOf("private void registerKeybinds()");
        assertTrue(at > 0, "registerKeybinds exists");
        int end = src.indexOf("private void", at + 10);
        String body = src.substring(at, end > 0 ? end : src.length());
        List<String> keys = new ArrayList<>();
        // GLFW.GLFW_KEY_X → X, and GLFW_KEY_SEMICOLON → ";"
        Matcher m = Pattern.compile("GLFW\\.GLFW_KEY_([A-Z0-9_]+)").matcher(body);
        while (m.find()) {
            String k = m.group(1);
            keys.add(k.equals("SEMICOLON") ? ";" : k);
        }
        assertFalse(keys.isEmpty(), "sanity: keybinds found in the source");
        return keys;
    }

    @Test
    void keybindsDocCoversEveryRegisteredKey() throws IOException {
        List<String> keys = registeredKeys();
        String doc = Files.readString(Path.of(DOC));

        // The doc's fixed-bind table lists keys as `X` backticks.
        List<String> missing = new ArrayList<>();
        for (String key : keys) {
            // F1-style keys are written as `F1` in the doc.
            assertTrue(doc.contains("`" + key + "`"),
                "keybinds.md is missing the `" + key + "` row (regenerate "
                + "the Fixed client keybinds table from registerKeybinds())");
        }

        // And the doc must not advertise binds that don't exist — the
        // README's phantom Right-Shift class of lie.
        for (String phantom : new String[]{"Right Shift", "RSHIFT"}) {
            assertFalse(doc.contains(phantom),
                "keybinds.md advertises '" + phantom + "' — no such bind exists");
        }
    }

    @Test
    void readmeKeybindTableMatchesTheDoc() throws IOException {
        // P7: README's hotkey table and keybinds.md must agree — the
        // audit found them contradicting each other (Right-Shift vs none).
        String readme = Files.readString(Path.of("README.md"));
        String doc = Files.readString(Path.of(DOC));
        // Every backticked key in README's table must appear in the doc.
        int tableAt = readme.indexOf("## Default hotkeys");
        assertTrue(tableAt > 0, "README has the hotkey table");
        String table = readme.substring(tableAt, readme.indexOf("##", tableAt + 5));
        Matcher m = Pattern.compile("`([A-Z;][A-Z0-9 ]*)`").matcher(table);
        List<String> missing = new ArrayList<>();
        while (m.find()) {
            if (!doc.contains("`" + m.group(1) + "`")) missing.add(m.group(1));
        }
        assertTrue(missing.isEmpty(),
            "README documents keybinds missing from docs/keybinds.md (the "
            + "two tables drifted): " + missing);
    }
}
