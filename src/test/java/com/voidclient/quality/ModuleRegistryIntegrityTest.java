package com.voidclient.quality;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Module registry integrity — 32 modules (9 Combat, 5 Mining, 5 Movement, 2 Travel, 2 Utility, 1 Storage, 4 Safety, 4 Visual).
 */
public class ModuleRegistryIntegrityTest {

    private String moduleManagerSource() throws Exception {
        return Files.readString(Path.of("src/main/java/com/voidclient/module/ModuleManager.java"));
    }

    private List<String> registeredClassNames() throws Exception {
        String src = moduleManagerSource();
        // P1: matches register(new XModule()) AND register(XModule.getInstance()),
        // but NOT the private register(Module module) definition (the \w+
        // capture must be immediately followed by () or .getInstance()).
        Pattern p = Pattern.compile("register\\(\\s*(?:new\\s+)?(\\w+)(?:\\.getInstance)?\\(\\)\\)");
        Matcher m = p.matcher(src);
        List<String> out = new java.util.ArrayList<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    @Test
    void moduleCountIs28() throws Exception {
        List<String> regs = registeredClassNames();
        int count = regs.size();
        // 6.0.0 SUPERNOVA: 31 + Auto Eat = 32.
        assertEquals(32, count, "Expected exactly 32 modules, got " + count + " — " + regs);
    }

    @Test
    void everyConcreteModuleSourceIsRegistered() throws Exception {
        Set<String> registered = new HashSet<>(registeredClassNames());
        Pattern classPattern = Pattern.compile("public class\\s+(\\w+Module)\\s+extends\\s+Module");
        List<String> missing = new java.util.ArrayList<>();
        // P1 TRUTH (1.2): ESP + StructureRecognition live in
        // com/voidclient/visual (outside the module package) — walk both.
        List<Path> roots = List.of(
            Path.of("src/main/java/com/voidclient/module"),
            Path.of("src/main/java/com/voidclient/visual"));
        for (Path root : roots) {
            try (var paths = Files.walk(root)) {
                paths.filter(p -> p.toString().endsWith("Module.java")).forEach(path -> {
                    try {
                        Matcher matcher = classPattern.matcher(Files.readString(path));
                        while (matcher.find()) {
                            if (!registered.contains(matcher.group(1))) missing.add(matcher.group(1));
                        }
                    } catch (Exception e) {
                        missing.add(path.getFileName().toString() + " (unreadable)");
                    }
                });
            }
        }
        assertTrue(missing.isEmpty(), "Concrete module source files missing from ModuleManager: " + missing);
    }

    @Test
    void noDuplicateModuleNames() throws Exception {
        List<String> regs = registeredClassNames();
        Set<String> uniq = new HashSet<>(regs);
        assertEquals(uniq.size(), regs.size(), "Duplicate register class names found");
    }

    @Test
    void allModulesHaveNonNullNameAndCategoryViaSource() throws Exception {
        List<String> regs = registeredClassNames();
        for (String cls : regs) {
            var matches = Files.walk(Path.of("src/main/java"))
                    .filter(p -> p.getFileName().toString().equals(cls + ".java"))
                    .toList();
            assertFalse(matches.isEmpty(), "Source file missing for " + cls);
            String src = Files.readString(matches.get(0));
            assertTrue(src.contains("super(") || src.contains("Category"), "Module " + cls + " should call super with name/category or define Category");
        }
    }

    @Test
    void categoriesCoverExpected() throws Exception {
        String src = moduleManagerSource();
        assertTrue(src.contains("// Combat"));
        assertTrue(src.contains("// Mining"));
        assertTrue(src.contains("// Movement"));
        assertTrue(src.contains("// Travel"));
        assertTrue(src.contains("// Utility"));
        assertTrue(src.contains("// Storage"));
        assertTrue(src.contains("// Safety"));
        assertTrue(src.contains("// Visual"));
        
        // Combat block should have 9 registers
        int combatStart = src.indexOf("// Combat");
        int miningStart = src.indexOf("// Mining");
        String combatBlock = src.substring(combatStart, miningStart);
        long c = Pattern.compile("register\\(new").matcher(combatBlock).results().count();
        assertEquals(9, c, "COMBAT block expected 9 registers, got " + c);

        // Mining block should have 5 registers
        int miningBlockStart = src.indexOf("// Mining");
        int movementStart = src.indexOf("// Movement");
        String miningBlock = src.substring(miningBlockStart, movementStart);
        long mCount = Pattern.compile("register\\(new").matcher(miningBlock).results().count();
        assertEquals(5, mCount, "MINING block expected 5 registers, got " + mCount);

        // Movement block should have 5 registers
        String movementBlock = src.substring(movementStart, src.indexOf("// Travel"));
        long movCount = Pattern.compile("register\\(new").matcher(movementBlock).results().count();
        assertEquals(5, movCount, "MOVEMENT block expected 5 registers, got " + movCount);
    }

    @Test
    void killAuraRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("KillAuraModule"), "KillAuraModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/KillAuraModule.java"));
        assertTrue(src.contains("APS") || src.contains("aps") || src.contains("AttackPerSecond"));
        assertTrue(src.contains("FOV") || src.contains("fov"));
        assertTrue(src.contains("RaycastContext") || src.contains("COLLIDER"), "Should use RaycastContext wall check");
        assertTrue(src.contains("LookAndOnGround") || src.contains("silent"), "Should use silent rotation");
    }

    @Test
    void autoCrystalRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("AutoCrystalModule"), "AutoCrystalModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/AutoCrystalModule.java"));
        assertTrue(src.contains("FacePlace") || src.contains("facePlace"));
        assertTrue(src.contains("AntiSuicide") || src.contains("antiSuicide"));
        assertTrue(src.contains("AntiFriend") || src.contains("antiFriend"));
    }

    @Test
    void hitBoxRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("HitBoxModule"), "HitBoxModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/HitBoxModule.java"));
        assertTrue(src.contains("expand") || src.contains("Expand"));
        assertTrue(src.contains("throughWalls") || src.contains("Through Walls"));
    }

    @Test
    void noKnockbackRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("NoKnockbackModule"), "NoKnockbackModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/NoKnockbackModule.java"));
        assertTrue(src.contains("horizontal") || src.contains("Horizontal"));
        assertTrue(src.contains("explosions") || src.contains("Explosions"));
    }

    @Test
    void criticalHitsRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("CriticalHitsModule"), "CriticalHitsModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/CriticalHitsModule.java"));
        assertTrue(src.contains("groundSpoof") || src.contains("Ground Spoof"));
        assertTrue(src.contains("fallDistance") || src.contains("Fall Distance"));
    }

    @Test
    void autoMinerRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("AutoMinerModule"), "AutoMinerModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/mining/AutoMinerModule.java"));
        assertTrue(src.contains("scanRadius") || src.contains("Scan Radius"));
        assertTrue(src.contains("requireTool") || src.contains("Require Correct Tool"));
        assertTrue(src.contains("avoidLava") || src.contains("Avoid Lava"));
    }

    @Test
    void instantMineRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("InstantMineModule"), "InstantMineModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/mining/InstantMineModule.java"));
        assertTrue(src.contains("packet") || src.contains("Packet Mine"));
        assertTrue(src.contains("maxBlocks") || src.contains("Max Blocks"));
    }

    @Test
    void packetMineRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("PacketMineModule"), "PacketMineModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/mining/PacketMineModule.java"));
        assertTrue(src.contains("raycastBlock") || src.contains("Crosshair"));
        assertTrue(src.contains("noRepeat") || src.contains("No Repeat"));
    }

    @Test
    void nukerRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("NukerModule"), "NukerModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/mining/NukerModule.java"));
        assertTrue(src.contains("radius") || src.contains("Radius"));
        assertTrue(src.contains("packet") || src.contains("Packet Mode"));
    }

    @Test
    void veinMinerRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("VeinMinerModule"), "VeinMinerModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/mining/VeinMinerModule.java"));
        assertTrue(src.contains("floodFill") || src.contains("maxVein") || src.contains("Max Vein"));
        assertTrue(src.contains("sameBlock") || src.contains("Same Block"));
    }

    @Test
    void flyModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("FlyModule"), "FlyModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/movement/FlyModule.java"));
        assertTrue(src.contains("creative") || src.contains("Creative Mode"));
        assertTrue(src.contains("timer") || src.contains("Timer Boost"));
        assertTrue(src.contains("phase") || src.contains("Phase"));
    }

    @Test
    void timerModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("TimerModule"), "TimerModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/movement/TimerModule.java"));
        assertTrue(src.contains("speed") || src.contains("Speed"));
        // 6.0.0: Timer's honest settings — the manual slider + combat
        // auto-sync (the dead smooth/affect* settings were removed).
        assertTrue(src.contains("combatSync") || src.contains("Combat Auto-Sync"),
            "Timer exposes the combat auto-sync setting");
    }

    @Test
    void phaseModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("PhaseModule"), "PhaseModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/movement/PhaseModule.java"));
        assertTrue(src.contains("allBlocks") || src.contains("All Blocks"));
        assertTrue(src.contains("noClip") || src.contains("NoClip"));
    }

    @Test
    void scaffoldModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("ScaffoldModule"), "ScaffoldModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/movement/ScaffoldModule.java"));
        assertTrue(src.contains("mode") || src.contains("Mode"));
        assertTrue(src.contains("tower") || src.contains("Tower"));
    }

    @Test
    void noSlowModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("NoSlowModule"), "NoSlowModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/movement/NoSlowModule.java"));
        assertTrue(src.contains("soulSand") || src.contains("Soul Sand"));
        assertTrue(src.contains("cobweb") || src.contains("Cobweb"));
    }

    @Test
    void freecamModuleRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("FreecamModule"), "FreecamModule should be registered");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/visual/FreecamModule.java"));
        assertTrue(src.contains("remoteMine") || src.contains("Remote Mine"));
        assertTrue(src.contains("noClip") || src.contains("NoClip"));
    }

    // Lightweight stub to test base Module lifecycle without touching registries
    static class StubModule extends Module {
        StubModule(String name, ModuleCategory cat) { super(name, "stub", cat); }
        @Override public void onEnable() {}
        @Override public void onDisable() {}
        @Override public void onTick() {}
    }

    @Test
    void moduleEnableDisableCycleNoException() {
        StubModule m = new StubModule("StubTest", ModuleCategory.COMBAT);
        assertFalse(m.isEnabled());
        assertDoesNotThrow(m::enable);
        assertTrue(m.isEnabled());
        assertDoesNotThrow(m::disable);
        assertFalse(m.isEnabled());
        assertDoesNotThrow(m::toggle);
        assertTrue(m.isEnabled());
        assertDoesNotThrow(m::toggle);
        assertFalse(m.isEnabled());
    }

    @Test
    void moduleTogglePauseResumeContracts() {
        StubModule a = new StubModule("StubA", ModuleCategory.COMBAT);
        StubModule b = new StubModule("StubB", ModuleCategory.MINING);
        a.enable(); b.enable();
        assertTrue(a.isEnabled() && b.isEnabled());
        a.pause(); assertTrue(a.isPaused());
        a.resume(); assertFalse(a.isPaused());
        a.disable(); b.disable();
        assertEquals(0, (a.isEnabled()?1:0) + (b.isEnabled()?1:0));
    }

    @Test
    void moduleCategoryEnumCoversExpectedValues() {
        ModuleCategory[] vals = ModuleCategory.values();
        assertEquals(8, vals.length, "Expected exactly 8 categories, got " + java.util.Arrays.toString(vals));
        Set<String> names = java.util.Arrays.stream(vals).map(Enum::name).collect(Collectors.toSet());
        assertTrue(names.contains("COMBAT"));
        assertTrue(names.contains("MINING"));
        assertTrue(names.contains("MOVEMENT"));
        assertTrue(names.contains("TRAVEL"));
        assertTrue(names.contains("UTILITY"));
        assertTrue(names.contains("STORAGE"));
        assertTrue(names.contains("SAFETY"));
        assertTrue(names.contains("VISUAL"));
    }

    @Test
    void visualModulesRegistered() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("FullbrightV2Module"), "FullbrightV2Module missing");
        assertTrue(mmSrc.contains("FreecamModule"), "FreecamModule missing");
        // P1 TRUTH (1.2): ESP + Structure Finder registered — the ESPRenderer
        // un-deads the moment these are in the registry.
        assertTrue(mmSrc.contains("ESPModule"), "ESPModule must be registered (P1: was 100% dead)");
        assertTrue(mmSrc.contains("StructureRecognitionModule"), "StructureRecognitionModule must be registered (P1)");
    }
}