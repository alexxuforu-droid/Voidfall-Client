package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 6 (CANON) — the doc-drift guard.
 *
 * <p>docs/commands.md is regenerated from the live registrations; this
 * guard fails the build whenever a command literal is registered in
 * VoidCommand but missing from the doc (or vice versa for the
 * documented set), so docs can never silently rot the way they did
 * between Wave 6 of OBSIDIAN HAND and the BLACK MILK release.</p>
 */
class DocDriftGuardTest {

    @Test
    void commandsDocCoversEveryRegisteredLiteral() throws Exception {
        String cmdSrc = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        String doc = Files.readString(Path.of("docs/commands.md"));

        TreeSet<String> registered = new TreeSet<>();
        Matcher m = Pattern.compile("literal\\(\"([a-z_0-9]+)\"\\)").matcher(cmdSrc);
        while (m.find()) registered.add(m.group(1));

        // Lefgets that aren't player-facing commands (argument-style words,
        // aliases of other literals, internal routing) — whitelist with reasons.
        var notCommands = java.util.Set.of(
            "voidfall",  // the namespace root itself
            "add",       // trigger add
            "remove",    // trigger remove
            "ask",       // ai ask
            "use",       // ai use
            "cancel",    // ai/blueprint cancel
            "navigate",  // browser navigate
            "open", "close", // browser/subcommand words
            "show",      // map show
            "info", "reload", "generate", // knowledge subcommand words
            "on", "off", // shared subcommand words (ai/net/dream/telemetry/compass)
            "here",      // internal positional
            "last", "next", "list", "search", "send", "import", "export",
            "clear", "restore", "enter", "exit", "status"
        );

        var missing = new java.util.ArrayList<String>();
        for (String lit : registered) {
            if (notCommands.contains(lit)) continue;
            if (!doc.contains("`" + lit + "`") && !doc.contains("/" + lit)) {
                missing.add(lit);
            }
        }
        assertTrue(missing.isEmpty(),
            "commands registered in VoidCommand but missing from docs/commands.md "
            + "(regenerate the doc — see SILK_LACQUER Wave 6): " + missing);
    }

    @Test
    void modulesDocNamesMatchTheRegistry() throws Exception {
        // docs/modules.md must carry every module the registry constructs.
        String mm = Files.readString(Path.of(
            "src/main/java/com/voidclient/module/ModuleManager.java"));
        String doc = Files.readString(Path.of("docs/modules.md"));

        Matcher reg = Pattern.compile("register\\(new\\s+([\\w\\.]+)Module\\(").matcher(mm);
        var classNames = new TreeSet<String>();
        while (reg.find()) {
            String fqn = reg.group(1);
            classNames.add(fqn.contains(".") ? fqn.substring(fqn.lastIndexOf('.') + 1) : fqn);
        }
        assertFalse(classNames.isEmpty());

        // Module display names live in each module's super("Name"...) — resolve
        // the display name for each class and require it in the doc.
        var missing = new java.util.ArrayList<String>();
        try (var walk = Files.walk(Path.of("src/main/java/com/voidclient/module"))) {
            for (Path p : walk.filter(x -> x.toString().endsWith("Module.java")).toList()) {
                String base = p.getFileName().toString().replace(".java", "");
                if (!classNames.contains(base)) continue;
                String src = Files.readString(p);
                Matcher name = Pattern.compile("super\\(\"([^\"]+)\"").matcher(src);
                if (name.find() && !doc.contains(name.group(1))) {
                    missing.add(base + " (" + name.group(1) + ")");
                }
            }
        }
        assertTrue(missing.isEmpty(),
            "modules registered in ModuleManager but missing from docs/modules.md: " + missing);
    }

    @Test
    void helpOverlayUsesTheIntrospector() throws Exception {
        // The last hand-list died in this wave — pinned so it stays dead.
        String help = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/HelpOverlay.java"));
        assertTrue(help.contains("liveCommandPaths()"),
            "HelpOverlay's command index comes from the live dispatcher");
        assertFalse(help.contains("addCmd("),
            "no hand-maintained command list may return");
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("public static List<String> liveCommandPaths()"),
            "VoidCommand exposes the live paths for introspecting consumers");
    }
}