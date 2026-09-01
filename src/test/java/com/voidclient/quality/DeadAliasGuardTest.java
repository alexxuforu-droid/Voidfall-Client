package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 2 (CLEAN CUTS) — the dead-alias guard.
 *
 * <p>The audit found 3 of 6 command aliases ({@code antibot},
 * {@code antiknockback}, {@code triggerbot}) toggling modules that
 * never existed — silent no-ops wearing a working look.</p>
 *
 * <p>This guard is pure source-analysis (instantiating ModuleManager in
 * a headless test crashes on MC registries): it walks every command
 * literal routing through {@code toggleNamedModule} and resolves the
 * module name against the registry's own constructor names, the same
 * file-parse ModuleRegistryIntegrityTest uses. A dead alias fails the
 * build the moment it's added.</p>
 */
class DeadAliasGuardTest {

    /** The module names the live registry constructs (from ModuleManager source). */
    private static Set<String> registeredModuleClassNames() throws IOException {
        String mm = Files.readString(
            Path.of("src/main/java/com/voidclient/module/ModuleManager.java"));
        Pattern p = Pattern.compile("register\\(new\\s+([\\w\\.]+)\\(");
        Matcher m = p.matcher(mm);
        Set<String> out = new HashSet<>();
        while (m.find()) {
            String fqn = m.group(1);
            out.add(fqn.contains(".") ? fqn.substring(fqn.lastIndexOf('.') + 1) : fqn);
        }
        return out;
    }

    /** The display names those modules construct themselves with (super("Name",...)). */
    private static Set<String> registeredModuleDisplayNames() throws IOException {
        Set<String> classNames = registeredModuleClassNames();
        Set<String> names = new HashSet<>();
        try (var walk = Files.walk(Path.of("src/main/java/com/voidclient/module"))) {
            walk.filter(p -> p.toString().endsWith("Module.java")).forEach(path -> {
                String base = path.getFileName().toString().replace(".java", "");
                if (!classNames.contains(base)) return;
                try {
                    String src = Files.readString(path);
                    Matcher m = Pattern.compile("super\\(\"([^\"]+)\"").matcher(src);
                    if (m.find()) names.add(m.group(1));
                } catch (Exception ignored) {}
            });
        }
        return names;
    }

    @Test
    void everyToggleAliasResolvesALiveModule() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));

        // All call sites: literal("x") ... toggleNamedModule("Name")
        Pattern p = Pattern.compile(
            "literal\\(\"([a-z_]+)\"\\)[^;]{0,200}?toggleNamedModule\\(\"([^\"]+)\"\\)",
            Pattern.DOTALL);
        Matcher m = p.matcher(src);
        Set<String> aliases = new HashSet<>();
        Set<String> modules = new HashSet<>();
        while (m.find()) {
            aliases.add(m.group(1));
            modules.add(m.group(2));
        }
        assertFalse(aliases.isEmpty(), "sanity: aliases exist to check");

        Set<String> live = registeredModuleDisplayNames();
        for (String name : modules) {
            assertTrue(live.contains(name),
                "command alias targets module '" + name
                + "' which does not exist in the registry — a dead alias "
                + "that silently no-ops. Remove it or fix the name.");
        }

        // And the specific cut ones stay cut:
        for (String dead : new String[]{"antibot", "antiknockback", "triggerbot"}) {
            assertFalse(aliases.contains(dead),
                "'" + dead + "' was a dead alias (module never existed) — it stays deleted");
        }
    }

    @Test
    void fallbackHelpDoesNotAdvertiseDeadAliases() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        String helpLine = src.lines()
            .filter(l -> l.contains("Toggle quick aliases"))
            .findFirst().orElse("");
        assertFalse(helpLine.isBlank(), "the fallback help alias line exists");
        for (String dead : new String[]{"antibot", "antiknockback", "triggerbot"}) {
            assertFalse(helpLine.contains(dead),
                "the fallback help still advertises the dead alias '" + dead + "'");
        }
        // Everything it DOES advertise (the pipe-separated tokens before the
        // dash) must exist as a registered command literal.
        String aliasPart = helpLine.substring(helpLine.indexOf("/voidfall") + "/voidfall".length());
        if (aliasPart.contains("-")) aliasPart = aliasPart.substring(0, aliasPart.indexOf('-'));
        for (String rawToken : aliasPart.split("\\|")) {
            String token = rawToken.trim();
            if (token.isEmpty() || token.equals("voidfall")) continue;
            assertTrue(src.contains("literal(\"" + token + "\")"),
                "help advertises '" + token + "' but no such command literal exists");
        }
    }

    @Test
    void keybindHelpScreenIsGone() throws IOException {
        // Deleted in this wave (orphaned since F1 -> HelpOverlay).
        assertFalse(Files.exists(
            Path.of("src/main/java/com/voidclient/ui/KeybindHelpScreen.java")),
            "KeybindHelpScreen was replaced by HelpOverlay — it must stay deleted");
    }
}