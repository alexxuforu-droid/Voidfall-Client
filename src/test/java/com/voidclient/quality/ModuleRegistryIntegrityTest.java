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
 * b52 — Module registry integrity (roadmap_v4 Phase 14.1 audit all 90+ modules).
 * Source-based (no Minecraft bootstrap) + lightweight stub lifecycle checks.
 */
public class ModuleRegistryIntegrityTest {

    private String moduleManagerSource() throws Exception {
        return Files.readString(Path.of("src/main/java/com/voidclient/module/ModuleManager.java"));
    }

    private List<String> registeredClassNames() throws Exception {
        String src = moduleManagerSource();
        Pattern p = Pattern.compile("register\\(new\\s+([\\w\\.]+)\\(");
        Matcher m = p.matcher(src);
        List<String> out = new java.util.ArrayList<>();
        while (m.find()) {
            String fqn = m.group(1);
            String simple = fqn.contains(".") ? fqn.substring(fqn.lastIndexOf('.') + 1) : fqn;
            out.add(simple);
        }
        return out;
    }

    @Test
    void moduleCountAtLeast90() throws Exception {
        List<String> regs = registeredClassNames();
        int count = regs.size();
        assertTrue(count >= 90, "Expected >=90 register(new ...) calls, got " + count);
        assertTrue(count >= 120, "Expected >=120 modules (Phase2+Phase14), got " + count + " — " + regs);
    }

    @Test
    void noDuplicateModuleNames() throws Exception {
        List<String> regs = registeredClassNames();
        Set<String> uniq = new HashSet<>(regs);
        assertEquals(uniq.size(), regs.size(), "Duplicate register class names found: " + regs.stream().filter(n -> regs.stream().filter(x -> x.equals(n)).count() > 1).collect(Collectors.toSet()));
        // also ensure SilentAura only once
        long silentCount = regs.stream().filter(s -> s.equals("SilentAuraModule")).count();
        assertEquals(1, silentCount, "SilentAuraModule should appear exactly once");
    }

    @Test
    void allModulesHaveNonNullNameAndCategoryViaSource() throws Exception {
        // Verify each registered class file exists and defines a name/category via source scan
        List<String> regs = registeredClassNames();
        for (String cls : regs) {
            // find file
            var matches = Files.walk(Path.of("src/main/java"))
                    .filter(p -> p.getFileName().toString().equals(cls + ".java"))
                    .toList();
            assertFalse(matches.isEmpty(), "Source file missing for " + cls);
            String src = Files.readString(matches.get(0));
            // each Module constructor should call super("Name", "desc", Category.XXX
            assertTrue(src.contains("super(") || src.contains("Category"), "Module " + cls + " should call super with name/category or define Category");
        }
    }

    @Test
    void categoriesCoverAllExpected() throws Exception {
        String src = moduleManagerSource();
        // count category sections by comment markers
        assertTrue(src.contains("// Farming"));
        assertTrue(src.contains("// Combat"));
        assertTrue(src.contains("// Mining"));
        assertTrue(src.contains("// Travel") || src.contains("// Utility"));
        assertTrue(src.contains("// Storage"));
        assertTrue(src.contains("// Building"));
        assertTrue(src.contains("// Safety"));
        assertTrue(src.contains("// Visual"));
        long combatRegs = registeredClassNames().stream().filter(s -> src.contains(s)).count(); // sanity
        // combat block should have >=15 registers between // Combat and // Mining
        int combatStart = src.indexOf("// Combat");
        int miningStart = src.indexOf("// Mining");
        String combatBlock = src.substring(combatStart, miningStart);
        long combatCount = combatBlock.chars().filter(c -> false).count(); // placeholder
        // count register( in combat block
        long c = Pattern.compile("register\\(new").matcher(combatBlock).results().count();
        assertTrue(c >= 15, "COMBAT block expected >=15 registers, got " + c);
    }

    @Test
    void silentAuraRegisteredAndHasExpectedSettings() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("SilentAuraModule"), "SilentAuraModule should be registered in ModuleManager (Phase2 E4)");
        String src = Files.readString(Path.of("src/main/java/com/voidclient/module/combat/SilentAuraModule.java"));
        assertTrue(src.contains("APS") || src.contains("aps") || src.contains("AttackPerSecond"));
        assertTrue(src.contains("FOV") || src.contains("fov"));
        assertTrue(src.contains("RaycastContext") || src.contains("COLLIDER"), "Should use RaycastContext wall check");
        assertTrue(src.contains("LookAndOnGround") || src.contains("silent"), "Should use silent rotation");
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
        // verify ModuleCategory enum has at least 6 values
        ModuleCategory[] vals = ModuleCategory.values();
        assertTrue(vals.length >= 6, "Expected >=6 categories, got " + java.util.Arrays.toString(vals));
        Set<String> names = java.util.Arrays.stream(vals).map(Enum::name).collect(Collectors.toSet());
        assertTrue(names.contains("COMBAT"));
        // MINING may be named MINING or similar — at least one mining-like exists
        boolean hasMiningLike = names.stream().anyMatch(n -> n.contains("MINING") || n.contains("WORLD") || n.contains("GATHERING"));
        assertTrue(hasMiningLike, "Should have mining-related category: " + names);
    }

    @Test
    void visualModulesRegistered() throws Exception {
        String mmSrc = moduleManagerSource();
        assertTrue(mmSrc.contains("ESPModule"), "ESPModule missing");
        boolean hasZoom = mmSrc.contains("ZoomModule");
        boolean hasFullbright = mmSrc.contains("Fullbright");
        boolean hasFreeCam = mmSrc.contains("FreeCamModule");
        assertTrue(hasZoom, "ZoomModule missing");
        assertTrue(hasFullbright, "Fullbright module missing");
        assertTrue(hasFreeCam, "FreeCam module missing");
        boolean hasStructure = mmSrc.contains("StructureRecognitionModule");
        assertTrue(hasStructure, "StructureRecognitionModule missing");
    }

    @Test
    void farmingAndBuildingCounts() throws Exception {
        String mmSrc = moduleManagerSource();
        int farmingStart = mmSrc.indexOf("// Farming");
        int combatStart = mmSrc.indexOf("// Combat");
        String farmingBlock = mmSrc.substring(farmingStart, combatStart);
        long farming = Pattern.compile("register\\(new").matcher(farmingBlock).results().count();
        int buildingStart = mmSrc.indexOf("// Building");
        int safetyStart = mmSrc.indexOf("// Safety");
        String buildingBlock = mmSrc.substring(buildingStart, safetyStart);
        long building = Pattern.compile("register\\(new").matcher(buildingBlock).results().count();
        assertTrue(farming >= 10, "Farming modules expected >=10, got " + farming);
        assertTrue(building >= 8, "Building modules expected >=8, got " + building);
    }
}
