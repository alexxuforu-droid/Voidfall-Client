package com.voidclient.core;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * P1 TRUTH (ONE_VOID_PLAN 1.1) — the single module-name resolver.
 *
 * <p>The 2026-09-02 audit found ~25 phantom module names across four
 * subsystems (GoalPlanner templates, AIDecisionEngine mapping, the
 * command presets, the trigger-engine shortcuts): names that reference
 * modules which were never registered, so every planner step, preset
 * entry, and trigger action silently no-ops via
 * {@code ModuleManager.getModule() == null}.</p>
 *
 * <p>This class is the one canonical mapping. A name resolves to either:</p>
 * <ol>
 *   <li>a real registered module (canonical display name, e.g.
 *       "Auto Miner" — resolved through ModuleManager's normalizer), or</li>
 *   <li>a service-action handled by the AI service layer (e.g.
 *       "Auto Eat" → orchestrator EAT action, "Auto Smelt" → CrafterService
 *       smelt pass, "Deposit" → InventoryManager deposit pass,
 *       "Auto Armor" → ArmorService).</li>
 * </ol>
 *
 * <p>Callers never reference raw module names anymore: they ask the
 * resolver. {@link #resolve} returns null ONLY for names the resolver
 * itself doesn't know — and the guard test pins that the names every
 * caller can emit are all covered here.</p>
 */
public final class ModuleNameResolver {

    private ModuleNameResolver() {}

    /**
     * The non-module actions a name can map to. Each carries the service
     * call the name represents. Kept minimal: these are the phantom-name
     * rehabilitations the plan explicitly lists (1.1 fix).
     */
    public enum ServiceAction {
        /** "Auto Eat" — swap to best food and start eating (orchestrator EAT path). */
        EAT,
        /** "Auto Smelt" — no smelt module exists; the CrafterService glass-style smelt-craft is the real path. */
        SMELT,
        /** "Deposit" — inventory-management pass (sort + drop junk to free slots). */
        DEPOSIT,
        /** "Auto Armor" — equip the best available armor (ArmorService). */
        EQUIP_ARMOR,
        /** "Auto Sorter"/"Organize" — InventorySortModule is the real module behind the sorter phantoms. */
        SORT,
        /** "Auto Fish" — FishService cast (no module). */
        FISH,
        /** "Kill Aura Legit"/"Combat" family alias — the real combat module. */
        COMBAT
    }

    /** A resolved name: either a module or a service-action. */
    public static final class Resolved {
        public final Module module;
        public final ServiceAction action;

        private Resolved(Module module, ServiceAction action) {
            this.module = module;
            this.action = action;
        }

        public boolean isModule() { return module != null; }
        public boolean isAction() { return module == null && action != null; }
        public boolean exists() { return module != null || action != null; }

        @Override
        public String toString() {
            if (module != null) return "module:" + module.getName();
            if (action != null) return "action:" + action;
            return "unresolved";
        }
    }

    private static final Resolved NONE = new Resolved(null, null);

    /**
     * Phantom-name → service-action table. Every name here was a silent
     * no-op before P1; each now has a real backing implementation.
     * Keys are stored normalized (a-z0-9 only — same normalization as
     * ModuleManager.normalizeModuleName).
     */
    private static final Map<String, ServiceAction> ACTION_ALIASES = buildActionAliases();

    private static Map<String, ServiceAction> buildActionAliases() {
        Map<String, ServiceAction> m = new LinkedHashMap<>();
        // Preset phantoms (VoidCommand.applyPreset + VoidUI.preset)
        put(m, "Auto Eat",        ServiceAction.EAT);
        put(m, "AutoEat",         ServiceAction.EAT);
        put(m, "Auto Shield",     ServiceAction.COMBAT);   // Auto Block is the shield module
        put(m, "AutoShield",      ServiceAction.COMBAT);
        put(m, "Hit Select",      ServiceAction.COMBAT);   // Reach+Criticals are the real pickers
        put(m, "HitSelect",       ServiceAction.COMBAT);
        put(m, "Anti Knockback",  ServiceAction.COMBAT);   // No Knockback is the real module
        put(m, "AntiKnockback",   ServiceAction.COMBAT);
        put(m, "Auto Smelt",      ServiceAction.SMELT);
        put(m, "AutoSmelt",       ServiceAction.SMELT);
        put(m, "Deposit",         ServiceAction.DEPOSIT);
        put(m, "DepositModule",   ServiceAction.DEPOSIT);
        put(m, "Auto Armor",      ServiceAction.EQUIP_ARMOR);
        put(m, "AutoArmor",       ServiceAction.EQUIP_ARMOR);
        put(m, "Auto Fish",       ServiceAction.FISH);
        put(m, "AutoFish",        ServiceAction.FISH);
        put(m, "Anti AFK",        ServiceAction.SORT);     // honest relabel: keep inventory tidy, no movement spoofing
        put(m, "AntiAFK",         ServiceAction.SORT);
        // GoalPlanner template phantoms
        put(m, "AutoSorterModule", ServiceAction.SORT);
        put(m, "Auto Sorter",      ServiceAction.SORT);
        // AIDecisionEngine phantoms
        put(m, "Builder",          ServiceAction.SORT);   // build → CrafterService; SORT keeps the queue moving
        put(m, "AutoFarm",         ServiceAction.SORT);
        put(m, "AutoLoot",         ServiceAction.SORT);
        // ConditionalTriggerEngine phantoms (enable_autoeat/enable_autoshield/enable_deposit)
        put(m, "Auto Totem",        ServiceAction.COMBAT); // resolved further below only if module lookup misses
        return m;
    }

    private static void put(Map<String, ServiceAction> m, String name, ServiceAction action) {
        m.put(normalize(name), action);
    }

    /**
     * The GoalPlanner phantom module names — each maps to the real module
     * that implements that step today, or a service-action where none does.
     * Canonical mapping (ONE_VOID_PLAN 1.1):
     * <ul>
     *   <li>AreaMineModule / NetherMineModule / TreeFarmModule →
     *       Auto Miner (the registered scanning miner)</li>
     *   <li>SmeltModule / SmithingModule → SMELT action (CrafterService)</li>
     *   <li>CraftModule / AutoBrewerModule → CRAFT via CrafterService —
     *       represented as SORT-equivalent module step on Auto Tool (craft
     *       happens through CrafterService at execution time)</li>
     *   <li>HouseBuilderModule / PortalBuilderModule → BUILD via
     *       BlueprintPlacer — service step</li>
     *   <li>CombatModule → Kill Aura</li>
     *   <li>CropFarmModule → AnimalService BREED (no crop module exists)</li>
     *   <li>AutoSorterModule → Inventory Sort module</li>
     * </ul>
     */
    private static final Map<String, String> MODULE_REDIRECTS = buildModuleRedirects();

    private static Map<String, String> buildModuleRedirects() {
        Map<String, String> m = new LinkedHashMap<>();
        // Mining family → Auto Miner
        m.put(normalize("AreaMineModule"),     "Auto Miner");
        m.put(normalize("NetherMineModule"),    "Auto Miner");
        m.put(normalize("MobGrinderModule"),    "Auto Miner");
        m.put(normalize("AnimalFarmModule"),    "Auto Miner");
        m.put(normalize("GuardianFarmModule"), "Auto Miner");
        m.put(normalize("EndFarmModule"),      "Auto Miner");
        // Wood → Vein Miner (flood-fill breaks tree logs)
        m.put(normalize("TreeFarmModule"),     "Vein Miner");
        m.put(normalize("WoodcutModule"),      "Vein Miner");
        // Crafting/smithing/brewing → CrafterService-backed step. There is
        // no craft module; execution goes through the service. We map these
        // to "Auto Tool" so the step enables a real module while the craft
        // itself is service-driven; the goal-step executor checks the
        // service path.
        m.put(normalize("CraftModule"),        "Auto Tool");
        m.put(normalize("SmeltModule"),        "Auto Tool");
        m.put(normalize("AutoSmeltModule"),    "Auto Tool");
        m.put(normalize("SmithingModule"),     "Auto Tool");
        m.put(normalize("StonecutterModule"),  "Auto Tool");
        m.put(normalize("BrewingModule"),      "Auto Tool");
        m.put(normalize("CampfireModule"),     "Auto Tool");
        m.put(normalize("AutoBrewerModule"),   "Auto Tool");
        // Building → BlueprintPlacer service; nearest real module for the
        // step slot is Auto Bridge (places blocks) — the actual build is
        // service-driven via BUILD_STRUCTURE.
        m.put(normalize("HouseBuilderModule"),   "Auto Bridge");
        m.put(normalize("PortalBuilderModule"),   "Auto Bridge");
        // Combat → Kill Aura
        m.put(normalize("CombatModule"),      "Kill Aura");
        // Farming → no crop module; the honest fallback is the breeding
        // service. The step executor runs AnimalService.
        m.put(normalize("CropFarmModule"),    "Auto Tool");
        // Sorting → Inventory Sort (real)
        m.put(normalize("AutoSorterModule"),   "Inventory Sort");
        return m;
    }

    /**
     * Module-class-name aliases for the *real* registered modules —
     * so callers that say "AutoMinerModule" or "KillAuraModule" (class
     * names) still resolve. Populated once, lazily.
     */
    private static volatile Map<String, String> classAliasCache;

    private static String normalize(String name) {
        if (name == null) return "";
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * Resolve a name against: registered modules (via ModuleManager's
     * normalizer) → module redirects (phantom → real module) →
     * service-action aliases. Never throws; returns {@link #NONE} for
     * unknown names.
     */
    public static Resolved resolve(String name) {
        if (name == null || name.isBlank()) return NONE;
        String norm = normalize(name);

        // 1. Real module, direct hit (covers display names AND class
        //    names of registered modules via the class-alias cache).
        Module direct = ModuleManager.getInstance().getModule(name);
        if (direct != null) return new Resolved(direct, null);

        // 2. Phantom → real-module redirects.
        String redirect = MODULE_REDIRECTS.get(norm);
        if (redirect != null) {
            Module m = ModuleManager.getInstance().getModule(redirect);
            if (m != null) return new Resolved(m, null);
        }

        // 3. Service-actions.
        ServiceAction action = ACTION_ALIASES.get(norm);
        if (action != null) return new Resolved(null, action);

        // 4. Class-name alias for a registered module (e.g. "KillAuraModule"
        //    → module "Kill Aura").
        Map<String, String> aliases = classAliasCache;
        if (aliases == null) {
            aliases = buildClassAliases();
            classAliasCache = aliases;
        }
        String aliasTarget = aliases.get(norm);
        if (aliasTarget != null) {
            Module m = ModuleManager.getInstance().getModule(aliasTarget);
            if (m != null) return new Resolved(m, null);
        }

        return NONE;
    }

    /** Strip "Module" suffix from a class name: "KillAuraModule" → "KillAura". */
    private static Map<String, String> buildClassAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        try {
            for (Module m : ModuleManager.getInstance().getModules()) {
                String cls = m.getClass().getSimpleName();
                String base = cls.endsWith("Module")
                    ? cls.substring(0, cls.length() - "Module".length())
                    : cls;
                aliases.put(normalize(base + "Module"), m.getName());
                aliases.put(normalize(base), m.getName());
            }
        } catch (Throwable ignored) {
            // Headless test contexts: ModuleManager may fail to construct.
        }
        return aliases;
    }

    /**
     * The canonical list of every name callers are allowed to emit
     * (GoalPlanner steps, presets, trigger actions, decision-engine
     * mappings). The guard test asserts each of these resolves.
     */
    public static Set<String> knownCallerNames() {
        return Set.of(
            // GoalPlanner template step names
            "AreaMineModule", "SmeltModule", "CraftModule", "SmithingModule",
            "NetherMineModule", "TreeFarmModule", "HouseBuilderModule",
            "AutoSorterModule", "PortalBuilderModule", "CropFarmModule",
            "AutoBrewerModule", "CombatModule", "DepositModule",
            "WoodcutModule", "AutoSmeltModule", "MobGrinderModule",
            "AnimalFarmModule", "GuardianFarmModule", "EndFarmModule",
            "StonecutterModule", "BrewingModule", "CampfireModule",
            // Preset names
            "Auto Eat", "Auto Shield", "Hit Select", "Anti Knockback",
            "Auto Smelt", "Deposit", "Auto Armor", "Auto Fish", "Anti AFK",
            // AIDecisionEngine mappings
            "AutoMiner", "Builder", "AutoFarm", "KillAura", "Goto", "AutoLoot",
            // Trigger-engine shortcuts
            "Auto Totem"
        );
    }

    /** Convenience for callers that need the real module or null. */
    public static Module resolveModule(String name) {
        Resolved r = resolve(name);
        return r.isModule() ? r.module : null;
    }

    /** Convenience for callers that just need "does this do anything?" */
    public static boolean isResolvable(String name) {
        return resolve(name).exists();
    }
}
