package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 5.1.0 VOIDFORGE — the CombatGuard contract, pinned.
 *
 * <p>The user-reported bug: »modules turn off randomly while I'm getting
 * attacked.« Root cause: SafetySystem's LOW_HEALTH handler called
 * stopAll(). This guard makes that class of behavior unshippable:</p>
 *
 * <ol>
 *   <li>SafetySystem must NEVER call stopAll (source-scanned).</li>
 *   <li>CombatGuard must exist, be default-ON, and contain no disable
 *       call in its engage path (only disengage-restore).</li>
 *   <li>Auto Totem must not carry the totem dependency that killed it on
 *       the lethal hit.</li>
 *   <li>AntiStuck pauses instead of stopping (resumeAll present).</li>
 *   <li>Power scaling: the Module power ladder + at least the combat
 *       modules reading it.</li>
 *   <li>The POWER row is reachable for zero-setting modules (canExpand
 *       gate, not hasSettings).</li>
 * </ol>
 */
class CombatGuardTest {

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path));
    }

    @Test
    void safetySystemNeverStopsAll() throws IOException {
        String src = read("src/main/java/com/voidclient/safety/SafetySystem.java");
        assertFalse(src.contains(".stopAll()"),
            "SafetySystem must never call .stopAll() — the LOW_HEALTH kill "
            + "path (modules off when attacked) is dead by contract. Move "
            + "combat reactions to CombatGuard.");
    }

    @Test
    void combatGuardExistsAndIsDefaultOn() throws IOException {
        String src = read("src/main/java/com/voidclient/core/CombatGuard.java");
        assertTrue(src.contains("public void tick()"), "CombatGuard ticks");
        assertTrue(src.contains("NEVER disables anything"),
            "the never-disable contract is documented in the class");
        // engage() enables + surges; the only disable lives in disengage
        // (restore of what WE turned on).
        int engageAt = src.indexOf("private void engage()");
        int disengageAt = src.indexOf("private void disengage()");
        assertTrue(engageAt > 0 && disengageAt > engageAt);
        String engageBody = src.substring(engageAt, disengageAt);
        assertFalse(engageBody.contains(".disable()"),
            "engage() must never disable a module (panic = ON only)");

        String cfg = read("src/main/java/com/voidclient/config/VoidConfig.java");
        assertTrue(cfg.contains("public boolean enabled = true;"),
            "CombatGuard defaults ON");
        assertTrue(cfg.contains("CombatGuardConfig"),
            "the config section exists");
    }

    @Test
    void combatGuardIsWiredIntoTheTickLoop() throws IOException {
        String mod = read("src/main/java/com/voidclient/VoidClientMod.java");
        assertTrue(mod.contains("CombatGuard.getInstance().tick()"),
            "CombatGuard ticks from the client loop");
    }

    @Test
    void autoTotemDependencyRemoved() throws IOException {
        String src = read("src/main/java/com/voidclient/module/safety/AutoTotemModule.java");
        assertFalse(src.contains("addDependency(ModuleDependency.item(Items.TOTEM_OF_UNDYING"),
            "Auto Totem's totem dependency auto-disabled it exactly when the "
            + "totem popped (the lethal hit). It must stay on and no-op.");
        assertTrue(src.contains("out of totems + fallbacks = quiet no-op"),
            "the no-op contract is documented");
    }

    @Test
    void antiStuckPausesNotStops() throws IOException {
        String src = read("src/main/java/com/voidclient/safety/AntiStuck.java");
        assertFalse(src.contains(".stopAll()"),
            "AntiStuck must never stopAll (a stuck player loses automation at "
            + "the worst moment — pause + auto-resume instead)");
        assertTrue(src.contains("resumeAll()"),
            "AntiStuck auto-resumes what it paused");
    }

    @Test
    void powerLadderExistsOnModule() throws IOException {
        String src = read("src/main/java/com/voidclient/module/Module.java");
        assertTrue(src.contains("public int powerScale(int base, int floor)"),
            "the shared power ladder exists");
        assertTrue(src.contains("public float powerScaleF(float base, float floor)"),
            "the float ladder exists");
        assertTrue(src.contains("public int powerInterval(int base)"),
            "the interval ladder exists (cooldowns divide — the 7.0.0 inverted-ladder bug class)");
        assertTrue(src.contains("public boolean isGodlike()"),
            "the godlike check exists");
    }

    @Test
    void combatModulesReadTheirPower() throws IOException {
        List<String[]> expectations = List.of(
            new String[]{"combat/KillAuraModule.java", "powerScale(getNumber(\"aps\""},
            new String[]{"combat/VelocityModule.java", "powerScaleF(1.0f"},
            new String[]{"combat/ReachModule.java", "powerScaleF(1.0f"},
            new String[]{"combat/CriticalHitsModule.java", "getEffectivePowerLevel()"},
            new String[]{"combat/AutoBlockModule.java", "powerScaleF(1.0f"},
            new String[]{"safety/NoFallModule.java", "powerScale(3, 1)"},
            new String[]{"safety/AutoTotemModule.java", "scaleByPower"},
            new String[]{"safety/AutoHealModule.java", "powerInterval(getNumber(\"checkInterval\"))"}
        );
        List<String> missing = new ArrayList<>();
        for (String[] e : expectations) {
            try {
                String src = read("src/main/java/com/voidclient/module/" + e[0]);
                if (!src.contains(e[1])) missing.add(e[0] + " missing " + e[1]);
            } catch (IOException notFound) {
                missing.add(e[0] + " (file missing)");
            }
        }
        assertTrue(missing.isEmpty(),
            "combat/safety modules must scale with power: " + missing);
    }

    @Test
    void powerRowReachableForEveryModule() throws IOException {
        String ui = read("src/main/java/com/voidclient/ui/ModuleListUI.java");
        assertTrue(ui.contains("private boolean canExpand(Module module)"),
            "the expansion gate exists (the old hasSettings gate kept "
            + "zero-setting modules — and their POWER row — unreachable)");
        assertTrue(ui.contains("THE POWER ROW"),
            "the POWER row renders in the settings panel");
        assertTrue(ui.contains("setModulePowerLevel(module.getName(), clamped)"),
            "power changes persist through the config API");
        // The three expand gates use canExpand, not hasSettings:
        long gates = java.util.regex.Pattern.compile("canExpand\\(")
            .matcher(ui).results().count();
        assertTrue(gates >= 5,
            "rowY/totalContentHeight/render/click gates all route through "
            + "canExpand (found " + gates + ")");
    }

    @Test
    void powerCommandExists() throws IOException {
        String cmd = read("src/main/java/com/voidclient/command/VoidCommand.java");
        assertTrue(cmd.contains("literal(\"power\")"),
            "/voidfall power exists");
        assertTrue(cmd.contains("setModulePowerLevel"),
            "it persists power levels");
    }

    @Test
    void autoHealModuleRegistered() throws IOException {
        String mm = read("src/main/java/com/voidclient/module/ModuleManager.java");
        assertTrue(mm.contains("new AutoHealModule()"),
            "Auto Heal (module #31) is registered");
    }
}
