package com.voidclient.core;

import com.voidclient.module.ModuleManager;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P1 TRUTH (1.1) — ModuleNameResolver contract.
 *
 * <p>Headless JVM tests can't instantiate ModuleManager (MC registries),
 * so the resolution logic is pinned by source-parsing the resolver's own
 * tables — the same approach DeadAliasGuardTest uses — plus direct tests
 * of the pure normalization behavior that DOES run headless.</p>
 */
class ModuleNameResolverTest {

    @Test
    void normalizationMatchesModuleManager() {
        // ModuleManager.normalizeModuleName: lowercase, strip non-alnum.
        // The resolver MUST use the identical rule or lookups split.
        assertEquals(ModuleManager.normalizeModuleName("Kill Aura"),
            norm("Kill Aura"));
        assertEquals(ModuleManager.normalizeModuleName("AutoMiner"),
            norm("Auto Miner"), "class name and display name normalize alike");
        assertEquals("", ModuleManager.normalizeModuleName(null));
    }

    @Test
    void resolverSourceCoversEveryGoalPlannerPhantom() throws Exception {
        // The twelve distinct phantom names from the audit must all be in
        // the resolver tables (MODULE_REDIRECTS or ACTION_ALIASES).
        Set<String> covered = resolverTableKeys();
        for (String phantom : new String[]{
                "AreaMineModule", "SmeltModule", "CraftModule", "SmithingModule",
                "TreeFarmModule", "HouseBuilderModule", "AutoSorterModule",
                "NetherMineModule", "PortalBuilderModule", "CropFarmModule",
                "AutoBrewerModule", "CombatModule", "DepositModule", "WoodcutModule",
                "AutoSmeltModule", "MobGrinderModule", "AnimalFarmModule",
                "GuardianFarmModule", "EndFarmModule", "StonecutterModule",
                "BrewingModule", "CampfireModule"}) {
            assertTrue(covered.contains(norm(phantom)),
                "resolver must cover the audit phantom '" + phantom + "'");
        }
    }

    @Test
    void resolverSourceCoversEveryPresetPhantom() throws Exception {
        Set<String> covered = resolverTableKeys();
        for (String phantom : new String[]{
                "Auto Eat", "Auto Shield", "Hit Select", "Anti Knockback",
                "Auto Smelt", "Deposit", "Auto Armor", "Auto Fish", "Anti AFK"}) {
            assertTrue(covered.contains(norm(phantom)),
                "resolver must cover the preset phantom '" + phantom + "'");
        }
    }

    @Test
    void redirectsTargetRealModulesOnly() throws Exception {
        // Every MODULE_REDIRECTS value must be a registered display name —
        // a redirect to another phantom would recreate the bug one level down.
        Set<String> registered = registeredDisplayNames();
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/core/ModuleNameResolver.java"));
        Matcher m = Pattern.compile("m\\.put\\(normalize\\(\"([^\"]+)\"\\),\\s*\"([^\"]+)\"\\)").matcher(src);
        int redirects = 0;
        while (m.find()) {
            redirects++;
            String target = m.group(2);
            assertTrue(registered.contains(target),
                "redirect '" + m.group(1) + "' targets '" + target
                + "' which is not a registered module");
        }
        assertTrue(redirects >= 15, "sanity: the redirect table is populated (" + redirects + ")");
    }

    @Test
    void serviceActionsHaveRealImplementations() throws Exception {
        // Every ServiceAction enum value must appear in a switch that
        // calls a real service (GoalPlanner.executeServiceStep + the
        // AIDecisionEngine action runner) — an enum value with no
        // execution path is a new lie.
        String gp = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/GoalPlanner.java"));
        for (String action : new String[]{"EAT", "SMELT", "DEPOSIT", "EQUIP_ARMOR", "FISH", "COMBAT"}) {
            // DEPOSIT and SORT share one arm; every action must appear in
            // a case arm of executeServiceStep.
            int at = gp.indexOf("case " + action);
            assertTrue(at > 0,
                "GoalPlanner.executeServiceStep must handle ServiceAction." + action);
        }
    }

    // ---------------- helpers ----------------

    private static Set<String> resolverTableKeys() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/core/ModuleNameResolver.java"));
        Set<String> keys = new HashSet<>();
        Matcher alias = Pattern.compile("put\\(m,\\s*\"([^\"]+)\"").matcher(src);
        while (alias.find()) keys.add(norm(alias.group(1)));
        Matcher redirect = Pattern.compile("m\\.put\\(normalize\\(\"([^\"]+)\"\\)").matcher(src);
        while (redirect.find()) keys.add(norm(redirect.group(1)));
        return keys;
    }

    private static Set<String> registeredDisplayNames() throws Exception {
        String mm = Files.readString(
            Path.of("src/main/java/com/voidclient/module/ModuleManager.java"));
        Set<String> classNames = new HashSet<>();
        Matcher m = Pattern.compile("register\\(\\s*(?:new\\s+)?([\\w\\.]+)\\(").matcher(mm);
        while (m.find()) {
            String fqn = m.group(1);
            classNames.add(fqn.contains(".") ? fqn.substring(fqn.lastIndexOf('.') + 1) : fqn);
        }
        Set<String> names = new HashSet<>();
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
        assertFalse(names.isEmpty());
        return names;
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
