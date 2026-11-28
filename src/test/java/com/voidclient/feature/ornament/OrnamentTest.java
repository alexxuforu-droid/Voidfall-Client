package com.voidclient.feature.ornament;

import com.voidclient.ai.actions.AreaSampler;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ARTISAN F3 (ORNAMENT) — the detail-engine contract.
 *
 * <p>The engine is pure logic over census fixtures — every rule is
 * independently testable without a world. The slider routing + the
 * AUTO-never-modules rule are pinned structurally.</p>
 */
class OrnamentTest {

    private static AreaSampler.Census census(Map<String, Integer> materials, int bare) {
        return new AreaSampler.Census(6, 500, materials,
            List.of(), bare, 0, "fixture", List.of());
    }

    private static List<DetailEngine.MaterialStat> stats(Map<String, Integer> m) {
        return DetailEngine.sortedStats(m);
    }

    @Test
    void rimRuleUsesOnSiteContrast() {
        var s = stats(Map.of("minecraft:stone_bricks", 120, "minecraft:oak_planks", 40));
        var out = DetailEngine.ruleRim(s);
        assertEquals(1, out.size());
        assertEquals("RIM", out.get(0).rule());
        assertEquals("minecraft:oak_planks", out.get(0).block(),
            "the rim uses the SECOND-most-common material — no invention");
        assertTrue(out.get(0).where().contains("stone bricks"),
            "the proposal names the wall it caps");
    }

    @Test
    void rimRuleNeedsTwoMaterials() {
        var out = DetailEngine.ruleRim(stats(Map.of("minecraft:stone", 100)));
        assertTrue(out.isEmpty(), "one material = no contrast available");
    }

    @Test
    void trimRuleSkipsAirAndPicksRarest() {
        var s = stats(new HashMap<>(Map.of(
            "minecraft:air", 300,
            "minecraft:stone_bricks", 120,
            "minecraft:oak_planks", 40,
            "minecraft:deepslate_tiles", 5)));
        var out = DetailEngine.ruleTrim(s);
        assertEquals(1, out.size());
        assertEquals("minecraft:deepslate_tiles", out.get(0).block(),
            "the darkest anchor is the rarest structural block");
        assertNotEquals("minecraft:air", out.get(0).block(), "air is never a material");
    }

    @Test
    void floorRuleFiresOnMonoculture() {
        var s = stats(Map.of("minecraft:oak_planks", 80, "minecraft:dark_oak", 10));
        var out = DetailEngine.ruleFloor(s);
        assertEquals(1, out.size());
        assertEquals("FLOOR", out.get(0).rule());
        assertEquals("minecraft:dark_oak", out.get(0).block());
        assertTrue(out.get(0).where().contains("15%"), "the plan's 15% variation mix");
    }

    @Test
    void floorRuleQuietOnMixedFloors() {
        var s = stats(Map.of("minecraft:oak_planks", 50, "minecraft:birch_planks", 40));
        assertTrue(DetailEngine.ruleFloor(s).isEmpty(),
            "60%+ monoculture is required — mixed floors are fine as-is");
    }

    @Test
    void lightRuleCapsAtFour() {
        var out = DetailEngine.ruleLight(12);
        assertEquals(4, out.size(), "bare regions are probed, not spammed — max 4 lanterns");
        assertEquals("LIGHT", out.get(0).rule());
        assertEquals("minecraft:lantern", out.get(0).block());
        assertTrue(DetailEngine.ruleLight(0).isEmpty());
    }

    @Test
    void symmetryRuleDetectsUnfinishedWing() {
        var s = stats(Map.of("minecraft:stone_bricks", 100, "minecraft:oak_planks", 10));
        var out = DetailEngine.ruleSymmetry(s);
        assertEquals(1, out.size());
        assertTrue(out.get(0).why().contains("unfinished"),
            "a 10x gap reads as a half-built wing");
        // A balanced build stays quiet:
        var balanced = stats(Map.of("minecraft:stone_bricks", 100, "minecraft:oak_planks", 60));
        assertTrue(DetailEngine.ruleSymmetry(balanced).isEmpty());
    }

    @Test
    void engineComposesAllRules() {
        var c = census(new HashMap<>(Map.of(
            "minecraft:stone_bricks", 100,
            "minecraft:oak_planks", 20,
            "minecraft:deepslate", 3)), 3);
        var out = DetailEngine.propose(c);
        assertTrue(out.size() >= 4, "RIM + TRIM + LIGHT(x3) + maybe more: got " + out.size());
        assertTrue(out.stream().anyMatch(p -> p.rule().equals("RIM")));
        assertTrue(out.stream().anyMatch(p -> p.rule().equals("TRIM")));
        assertTrue(out.stream().anyMatch(p -> p.rule().equals("LIGHT")));
    }

    @Test
    void tellNarratesWithoutPlacing() {
        var c = census(Map.of("minecraft:stone_bricks", 100, "minecraft:oak_planks", 20), 1);
        String n = DetailEngine.narrate(DetailEngine.propose(c));
        assertTrue(n.contains("I'd add"), "the narrative opens with the suggestion");
        assertTrue(n.contains("oak planks"));
        assertFalse(n.contains("{\"action\""), "narrative is prose, never action JSON");
        // Empty proposals read as complete:
        assertTrue(DetailEngine.narrate(List.of()).contains("complete"));
    }

    @Test
    void autoLevelNeverTouchesModules() throws Exception {
        // The core safety pin, ORNAMENT edition: AUTO placements route
        // through PlayerActionExecutor (zero module symbols by the HANDS
        // pin) — and the DetailEngine itself has no module refs.
        String engine = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/feature/ornament/DetailEngine.java"));
        for (String forbidden : new String[]{"ModuleManager", "KillAura", "getModule("}) {
            assertFalse(engine.contains(forbidden),
                "DetailEngine must not reference '" + forbidden + "'");
        }
        String orch = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        int at = orch.indexOf("case DETAIL_BUILD:");
        String window = orch.substring(at, Math.min(orch.length(), at + 4200));
        assertTrue(window.contains("PlayerActionExecutor"),
            "AUTO placements go through the module-free executor");
        assertFalse(window.contains("ModuleManager"), "never the module registry");
    }

    @Test
    void sliderFieldsAndCommand() throws Exception {
        var vc = new com.voidclient.config.VoidConfig.VisualConfig();
        assertEquals(0, vc.detailLevel, "the slider defaults to TELL (narrate-only)");
        assertEquals(DetailEngine.DetailLevel.TELL, vc.detailLevelEnum());
        vc.detailLevel = 2;
        assertEquals(DetailEngine.DetailLevel.AUTO, vc.detailLevelEnum());
        vc.detailLevel = 99;
        assertEquals(DetailEngine.DetailLevel.AUTO, vc.detailLevelEnum(), "out-of-range clamps");

        String cmd = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"detail\")"), "/voidfall ai detail exists");
        assertTrue(cmd.contains("detailLevelEnum()"), "it routes through the config enum");
    }
}