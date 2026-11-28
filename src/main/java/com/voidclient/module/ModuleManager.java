package com.voidclient.module;

import com.voidclient.VoidClientMod;
import com.voidclient.module.combat.*;
import com.voidclient.module.mining.*;
import com.voidclient.module.movement.FlyModule;
import com.voidclient.module.movement.NoSlowModule;
import com.voidclient.module.movement.PhaseModule;
import com.voidclient.module.movement.ScaffoldModule;
import com.voidclient.module.movement.TimerModule;
import com.voidclient.module.travel.*;
import com.voidclient.module.utility.*;
import com.voidclient.module.storage.*;
import com.voidclient.module.safety.*;
import com.voidclient.module.visual.*;
import com.voidclient.visual.ESPModule;
import com.voidclient.visual.StructureRecognitionModule;

import java.util.*;
import java.util.stream.Collectors;

public class ModuleManager {

    private static ModuleManager instance;

    private List<Module> modules;
    private Map<ModuleCategory, List<Module>> modulesByCategory;
    private List<Module> activeModules;
    // OBSIDIAN_HAND Wave 5 (LANTERN): index by normalized module name so
    // getModule(String) is O(1) instead of O(n) per call. The old impl did
    // a linear scan AND called normalizeModuleName (which allocated a fresh
    // String) on every module per call — terrible in the chat tick path
    // where the orchestrator looks up modules by name on every AI tick.
    private Map<String, Module> modulesByNormalized;

    private ModuleManager() {
        modules = new ArrayList<>();
        modulesByCategory = new HashMap<>();
        activeModules = new ArrayList<>();
        modulesByNormalized = new HashMap<>();

        registerModules();
    }

    public static ModuleManager getInstance() {
        if (instance == null) {
            instance = new ModuleManager();
        }
        return instance;
    }

    private void registerModules() {
        // Combat (9)
        register(new KillAuraModule());
        register(new AutoCrystalModule());
        register(new VelocityModule());
        register(new ReachModule());
        register(new BlinkModule());
        register(new HitBoxModule());
        register(new CriticalHitsModule());
        register(new NoKnockbackModule());
        register(new AutoBlockModule());

        // Mining (5)
        register(new AutoMinerModule());
        register(new InstantMineModule());
        register(new PacketMineModule());
        register(new NukerModule());
        register(new VeinMinerModule());

        // Movement (5)
        register(new FlyModule());
        register(new TimerModule());
        register(new PhaseModule());
        register(new ScaffoldModule());
        register(new NoSlowModule());

        // Travel (2)
        register(new GotoModule());
        register(new ElytraModule());

        // Utility (2)
        register(new AutoBridgeModule());
        register(new AutoToolModule());

        // Storage (1)
        register(new InventorySortModule());

        // Safety (4)
        register(new NoFallModule());
        register(new AutoTotemModule());
        // 5.1.0 VOIDFORGE: Auto Heal — drinks potions / eats gapples when
        // hurt; the survival half of CombatGuard.
        register(new AutoHealModule());
        // 6.0.0 SUPERNOVA: Auto Eat — the real hunger module (the name
        // existed only as an AI service alias before).
        register(new AutoEatModule());

        // Visual (4)
        register(new FullbrightV2Module());
        register(new FreecamModule());
        // P1 TRUTH (1.2): ESP + Structure Finder are fully implemented
        // (328 + 290 LOC) but were never registered — the 909-line
        // ESPRenderer was 100% dead because getModule("ESP") returned
        // null. Register the ESP singleton (ESPRenderer reads
        // ESPModule.getInstance(), so registering a second instance
        // would split state) and a plain StructureRecognitionModule.
        register(ESPModule.getInstance());
        register(new StructureRecognitionModule());

        VoidClientMod.LOGGER.info("Registered " + modules.size() + " modules");
    }

    private void register(Module module) {
        modules.add(module);

        modulesByCategory.computeIfAbsent(module.getCategory(), k -> new ArrayList<>()).add(module);

        // Populate the normalized-name index. Same name registered twice
        // would clobber the first; modules have unique names so this is safe.
        String norm = normalizeModuleName(module.getName());
        modulesByNormalized.put(norm, module);
    }

public void tick() {
        for (Module module : modules) {
            if (module.isEnabled() && !module.isPaused()) {
                // SILK_LACQUER Wave 1 (WIRING): one module's tick fault must
                // not kill the whole tick loop (every later module silently
                // stops working). Guard + disable the faulting module +
                // escalate to the recovery modal once.
                try {
                    module.tick();
                } catch (Throwable t) {
                    module.disable();
                    VoidClientMod.LOGGER.error(
                        "[VOIDFALL] module '" + module.getName()
                        + "' threw in tick() — disabled it and continuing", t);
                    com.voidclient.telemetry.Telemetry.recordCrash(
                        t, "module:" + module.getName());
                    try {
                        net.minecraft.client.MinecraftClient mc =
                            net.minecraft.client.MinecraftClient.getInstance();
                        if (mc != null) {
                            mc.execute(() -> com.voidclient.ui.CrashRecoveryScreen.open(
                                mc, t, "module " + module.getName()));
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
    }

    public void enableModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.enable();
            updateActiveModules();
        }
    }

    public void disableModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.disable();
            updateActiveModules();
        }
    }

    public void toggleModule(String name) {
        Module module = getModule(name);
        if (module != null) {
            module.toggle();
            updateActiveModules();
        }
    }

    public void stopAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.disable();
            }
        }
        updateActiveModules();
        VoidClientMod.LOGGER.info("All modules stopped");
    }

    public void togglePause() {
        boolean anyRunning = modules.stream().anyMatch(Module::isEnabled);

        if (anyRunning) {
            for (Module module : modules) {
                if (module.isEnabled()) {
                    module.pause();
                }
            }
            VoidClientMod.LOGGER.info("All modules paused");
        } else {
            for (Module module : modules) {
                if (module.isEnabled()) {
                    module.resume();
                }
            }
            VoidClientMod.LOGGER.info("All modules resumed");
        }
    }

    public void pauseAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.pause();
            }
        }
    }

    public void resumeAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.resume();
            }
        }
    }

    public Module getModule(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        // Fast path: exact (case-insensitive) match in a pre-built index of
        // normalized names. O(1), no allocation.
        String norm = normalizeModuleName(name);
        return modulesByNormalized.get(norm);
    }

    public static String normalizeModuleName(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public List<String> getModuleNames() {
        return modules.stream().map(Module::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public List<Module> findModules(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return getModules();
        }
        return modules.stream()
            .filter(m -> m.getName().toLowerCase(Locale.ROOT).contains(needle)
                || m.getDescription().toLowerCase(Locale.ROOT).contains(needle))
            .toList();
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<Module> getModulesByCategory(ModuleCategory category) {
        return Collections.unmodifiableList(modulesByCategory.getOrDefault(category, Collections.emptyList()));
    }

    public List<Module> getActiveModules() {
        updateActiveModules();
        return Collections.unmodifiableList(activeModules);
    }

    private void updateActiveModules() {
        activeModules = modules.stream()
            .filter(Module::isEnabled)
            .collect(Collectors.toList());
    }

    public int getActiveCount() {
        return (int) modules.stream().filter(Module::isEnabled).count();
    }

    public int getPausedCount() {
        return (int) modules.stream().filter(m -> m.isEnabled() && m.isPaused()).count();
    }
}