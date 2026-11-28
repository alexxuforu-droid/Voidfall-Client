package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P1 TRUTH (ONE_VOID_PLAN 1.1/1.2) — the phantom-name guard.
 *
 * <p>The 2026-09-02 audit: ~25 module names referenced modules that were
 * never registered (28 real). GoalPlanner templates, AIDecisionEngine
 * mappings, command presets, trigger shortcuts, pipeline/chain templates,
 * and PrerequisiteResolver all emitted them — every step silently no-op'd
 * through {@code getModule() == null}.</p>
 *
 * <p>This guard has two teeth:</p>
 * <ol>
 *   <li><b>Resolution test:</b> every name any caller can emit must
 *       resolve through {@link com.voidclient.core.ModuleNameResolver} to
 *       a real module (registered display name) or a service-action. This
 *       is source-analysis: the resolver table is parsed from its source
 *       (instantiating ModuleManager headless crashes on MC registries),
 *       and the caller names are extracted from the caller files.</li>
 *   <li><b>Negative scan:</b> raw {@code getModule("phantom")} /
 *       {@code enableModule("phantom")} literals in caller files are
 *       banned — callers must go through the resolver or use real names.</li>
 * </ol>
 */
class PhantomModuleGuardTest {

    // ---------------- shared source helpers ----------------

    /** Display names of modules the live registry constructs (from ModuleManager + module sources). */
    private static Set<String> registeredModuleDisplayNames() throws IOException {
        String mm = Files.readString(
            Path.of("src/main/java/com/voidclient/module/ModuleManager.java"));
        // register(new XModule()) AND register(ESPModule.getInstance())
        Set<String> classNames = new HashSet<>();
        Matcher m = Pattern.compile("register\\(\\s*(?:new\\s+)?([\\w\\.]+)\\(").matcher(mm);
        while (m.find()) {
            String fqn = m.group(1);
            classNames.add(fqn.contains(".") ? fqn.substring(fqn.lastIndexOf('.') + 1) : fqn);
        }
        Set<String> names = new HashSet<>();
        // Both trees: module package + visual package (ESP/StructureRecognition)
        for (String root : new String[]{
                "src/main/java/com/voidclient/module",
                "src/main/java/com/voidclient/visual"}) {
            try (var walk = Files.walk(Path.of(root))) {
                walk.filter(p -> p.toString().endsWith("Module.java")).forEach(path -> {
                    String base = path.getFileName().toString().replace(".java", "");
                    if (!classNames.contains(base)) return;
                    try {
                        String src = Files.readString(path);
                        Matcher sm = Pattern.compile("super\\(\"([^\"]+)\"").matcher(src);
                        if (sm.find()) names.add(sm.group(1));
                    } catch (Exception ignored) {}
                });
            }
        }
        assertFalse(names.isEmpty(), "sanity: registered display names found");
        return names;
    }

    /** Normalized names the resolver's ACTION_ALIASES + MODULE_REDIRECTS cover. */
    private static Set<String> resolverCoveredNames() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/core/ModuleNameResolver.java"));
        Set<String> covered = new HashSet<>();
        // put(m, "Auto Eat", ...) and m.put(normalize("AreaMineModule"), "Auto Miner")
        Matcher alias = Pattern.compile("put\\(m,\\s*\"([^\"]+)\"").matcher(src);
        while (alias.find()) covered.add(norm(alias.group(1)));
        Matcher redirect = Pattern.compile("m\\.put\\(normalize\\(\"([^\"]+)\"\\)").matcher(src);
        while (redirect.find()) covered.add(norm(redirect.group(1)));
        assertFalse(covered.isEmpty(), "sanity: resolver table is populated");
        return covered;
    }

    /** The knownCallerNames() list from the resolver source. */
    private static Set<String> knownCallerNames() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/core/ModuleNameResolver.java"));
        int at = src.indexOf("public static Set<String> knownCallerNames()");
        assertTrue(at > 0, "knownCallerNames must exist");
        int setOf = src.indexOf("Set.of(", at);
        assertTrue(setOf > 0, "knownCallerNames returns Set.of(...)");
        // Cut at the closing ");" of the Set.of block.
        String body = src.substring(setOf, src.indexOf(");", setOf));
        Set<String> names = new HashSet<>();
        Matcher m = Pattern.compile("\"([^\"]+)\"").matcher(body);
        while (m.find()) names.add(m.group(1));
        assertFalse(names.isEmpty());
        return names;
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // ---------------- test 1: every caller-emittable name resolves ----------------

    @Test
    void everyCallerEmittableNameResolves() throws IOException {
        Set<String> registered = registeredModuleDisplayNames();
        Set<String> covered = resolverCoveredNames();
        Set<String> registeredNorm = new HashSet<>();
        registered.forEach(n -> registeredNorm.add(norm(n)));

        List<String> unresolved = new ArrayList<>();
        for (String name : knownCallerNames()) {
            String n = norm(name);
            // Resolves if: real registered module, or in the resolver tables.
            if (registeredNorm.contains(n) || covered.contains(n)) continue;
            unresolved.add(name);
        }
        assertTrue(unresolved.isEmpty(),
            "caller-emittable names that resolve to NOTHING (add to ModuleNameResolver "
            + "MODULE_REDIRECTS / ACTION_ALIASES or fix the caller): " + unresolved);
    }

    // ---------------- test 2: GoalPlanner template steps all resolve ----------------

    @Test
    void everyGoalPlannerTemplateStepResolves() throws IOException {
        Set<String> registeredNorm = normed(registeredModuleDisplayNames());
        Set<String> covered = resolverCoveredNames();

        String gp = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/GoalPlanner.java"));
        // Every GoalStep("Name", ...
        Set<String> stepNames = new HashSet<>();
        Matcher m = Pattern.compile("new GoalStep\\(\"([^\"]+)\"").matcher(gp);
        while (m.find()) stepNames.add(m.group(1));

        assertFalse(stepNames.isEmpty(), "sanity: GoalStep names found");
        List<String> unresolved = new ArrayList<>();
        for (String name : stepNames) {
            String n = norm(name);
            if (registeredNorm.contains(n) || covered.contains(n)) continue;
            unresolved.add(name);
        }
        assertTrue(unresolved.isEmpty(),
            "GoalPlanner steps with unresolvable module names (silent no-ops): "
            + unresolved);
    }

    // ---------------- test 3: preset names all resolve ----------------

    @Test
    void everyPresetEntryResolves() throws IOException {
        Set<String> registeredNorm = normed(registeredModuleDisplayNames());
        Set<String> covered = resolverCoveredNames();

        // enableModule("X") literals in VoidCommand + moduleCatalog.enable("X") in VoidUI
        for (String file : new String[]{
                "src/main/java/com/voidclient/command/VoidCommand.java",
                "src/main/java/com/voidclient/ui/VoidUI.java"}) {
            String src = Files.readString(Path.of(file));
            List<String> unresolved = new ArrayList<>();
            Matcher enable = Pattern.compile("enableModule\\(\"([^\"]+)\"\\)").matcher(src);
            while (enable.find()) checkName(enable.group(1), registeredNorm, covered, unresolved);
            Matcher catalog = Pattern.compile("moduleCatalog\\.enable\\(\"([^\"]+)\"\\)").matcher(src);
            while (catalog.find()) checkName(catalog.group(1), registeredNorm, covered, unresolved);
            assertTrue(unresolved.isEmpty(),
                file + " enables unresolvable modules (phantom presets): " + unresolved);
        }
    }

    // ---------------- test 4: DESTRUCTIVE_MODULES are real, normalized ----------------

    @Test
    void destructiveSetMatchesRealModules() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = src.indexOf("DESTRUCTIVE_MODULES = java.util.Set.of(");
        assertTrue(at > 0, "DESTRUCTIVE_MODULES exists");
        String body = src.substring(at, src.indexOf(");", at));
        Set<String> registeredNorm = normed(registeredModuleDisplayNames());
        List<String> bad = new ArrayList<>();
        Matcher m = Pattern.compile("\"([^\"]+)\"").matcher(body);
        assertTrue(m.find(), "sanity: set is populated");
        do {
            String entry = m.group(1);
            // entries are pre-normalized forms; they must match some real module
            boolean matches = registeredNorm.contains(entry);
            if (!matches) bad.add(entry);
        } while (m.find());
        assertTrue(bad.isEmpty(),
            "DESTRUCTIVE_MODULES entries that match no registered module "
            + "(inert entries — the old set had dead aliases AND never matched "
            + "because 'Kill Aura'.toLowerCase() != 'killaura'): " + bad);
    }

    // ---------------- test 5: AIDecisionEngine mappings resolve ----------------

    @Test
    void decisionEngineMappingsResolve() throws IOException {
        Set<String> registeredNorm = normed(registeredModuleDisplayNames());
        Set<String> covered = resolverCoveredNames();
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/AIDecisionEngine.java"));
        // mapActionToModule's arrow bodies: case "x" -> "Name";
        List<String> unresolved = new ArrayList<>();
        Matcher m = Pattern.compile("->\\s*\"([^\"]+)\";").matcher(src);
        while (m.find()) {
            String name = m.group(1);
            String n = norm(name);
            if (registeredNorm.contains(n) || covered.contains(n)) continue;
            unresolved.add(name);
        }
        assertTrue(unresolved.isEmpty(),
            "AIDecisionEngine maps actions to unresolvable modules: " + unresolved);
    }

    // ---------------- test 6: raw phantom getModule/enableModule literals banned ----------------

    @Test
    void noRawPhantomLookupsInCallerFiles() throws IOException {
        Set<String> registeredNorm = normed(registeredModuleDisplayNames());
        Set<String> covered = resolverCoveredNames();
        // The files that historically emitted phantom names:
        List<String> files = List.of(
            "src/main/java/com/voidclient/command/VoidCommand.java",
            "src/main/java/com/voidclient/ui/VoidUI.java",
            "src/main/java/com/voidclient/ai/AIDecisionEngine.java",
            "src/main/java/com/voidclient/integration/IntegrationManager.java",
            "src/main/java/com/voidclient/core/ConditionalTriggerEngine.java",
            "src/main/java/com/voidclient/ai/PipelineSystem.java",
            "src/main/java/com/voidclient/core/TaskChainEngine.java",
            "src/main/java/com/voidclient/ai/PrerequisiteResolver.java");
        List<String> bad = new ArrayList<>();
        for (String file : files) {
            Path p = Path.of(file);
            if (!Files.exists(p)) continue;
            String src = Files.readString(p);
            // getModule("X") / enableModule("X") / disableModule("X")
            Matcher get = Pattern.compile("(?:getModule|enableModule|disableModule)\\(\"([^\"]+)\"\\)").matcher(src);
            while (get.find()) {
                checkName(get.group(1), registeredNorm, covered, bad, file);
            }
        }
        assertTrue(bad.isEmpty(),
            "raw module lookups that resolve to nothing — route through "
            + "ModuleNameResolver or use a real name: " + bad);
    }

    // ---------------- test 7: presets enable >= 3 real modules each (selftest-parity) ----------------

    @Test
    void presetsEnableAtLeastThreeRealModules() throws IOException {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = src.indexOf("private static void applyPreset");
        assertTrue(at > 0, "applyPreset exists");
        String body = src.substring(at, src.indexOf("\n    }", at));
        for (String preset : new String[]{"pvp", "mining", "farm"}) {
            int cAt = body.indexOf("case \"" + preset + "\"");
            assertTrue(cAt > 0, preset + " preset exists");
            int end = body.indexOf("case \"", cAt + 5);
            String block = end > 0 ? body.substring(cAt, end) : body.substring(cAt);
            int count = 0;
            Matcher enable = Pattern.compile("enableModule\\(\"([^\"]+)\"\\)").matcher(block);
            while (enable.find()) count++;
            assertTrue(count >= 3,
                "preset '" + preset + "' enables only " + count + " real modules "
                + "(the plan's selftest assertion: each preset enables >= 3 real modules)");
        }
    }

    // ---------------- helpers ----------------

    private static Set<String> normed(Set<String> names) {
        Set<String> out = new HashSet<>();
        names.forEach(n -> out.add(norm(n)));
        return out;
    }

    private static void checkName(String name, Set<String> registeredNorm,
                                  Set<String> covered, List<String> bad) {
        checkName(name, registeredNorm, covered, bad, null);
    }

    private static void checkName(String name, Set<String> registeredNorm,
                                  Set<String> covered, List<String> bad, String file) {
        String n = norm(name);
        if (registeredNorm.contains(n) || covered.contains(n)) return;
        bad.add((file != null ? file + ": " : "") + name);
    }
}
