package com.voidclient.feature.circuit;

import com.voidclient.ai.ModelQualityGate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ARTISAN F4 (CIRCUIT) — the model-quality gate + analyzer + designer
 * contract.
 */
class CircuitTest {

    // ---- the gate (user decision 2) ----

    @Test
    void gateTiersFollowModelQuality() {
        // SMALL models (the 1.5b class) — knowledge floor only:
        assertEquals(ModelQualityGate.Tier.KNOWLEDGE, ModelQualityGate.tierForModel("qwen2.5:1.5b"));
        assertEquals(ModelQualityGate.Tier.KNOWLEDGE, ModelQualityGate.tierForModel("llama3.2:3b"));
        assertEquals(ModelQualityGate.Tier.KNOWLEDGE, ModelQualityGate.tierForModel(""));
        assertEquals(ModelQualityGate.Tier.KNOWLEDGE, ModelQualityGate.tierForModel(null));
        // MID models (7b/8b) — + verifier:
        assertEquals(ModelQualityGate.Tier.VERIFIER, ModelQualityGate.tierForModel("qwen2.5:7b"));
        assertEquals(ModelQualityGate.Tier.VERIFIER, ModelQualityGate.tierForModel("llama3.1:8b"));
        // STRONG (12b+) — + designer:
        assertEquals(ModelQualityGate.Tier.DESIGNER, ModelQualityGate.tierForModel("mistral-nemo"));
        assertEquals(ModelQualityGate.Tier.DESIGNER, ModelQualityGate.tierForModel("some-model:12b"));
    }

    @Test
    void headlessDefaultsToKnowledge() {
        // A small model can't hallucinate its way past the gate.
        assertEquals(ModelQualityGate.Tier.KNOWLEDGE, ModelQualityGate.currentTier());
        assertTrue(ModelQualityGate.unlocks(ModelQualityGate.Tier.KNOWLEDGE));
        assertFalse(ModelQualityGate.unlocks(ModelQualityGate.Tier.VERIFIER));
        assertFalse(ModelQualityGate.unlocks(ModelQualityGate.Tier.DESIGNER));
    }

    @Test
    void capabilityReportNamesTheTable() {
        String r = ModelQualityGate.capabilityReport();
        assertTrue(r.contains("KNOWLEDGE"), "the knowledge tier is always listed");
        assertTrue(r.contains("VERIFIER"));
        assertTrue(r.contains("DESIGNER"));
        assertTrue(r.contains("LOCKED"), "locked tiers say so — no guessing (the plan's rule)");
    }

    // ---- the verifier's pure analyzer ----

    private static CircuitAnalyzer.Component comp(String kind, boolean powered,
                                                  boolean src, boolean consumer) {
        return new CircuitAnalyzer.Component(kind, 1, 64, 1, "", powered, false, src, consumer);
    }

    @Test
    void deadDustDetected() {
        // Dust connected to nothing at all.
        var defects = CircuitAnalyzer.analyze(List.of(comp("dust", false, false, false)));
        assertTrue(defects.stream().anyMatch(d -> d.rule().equals("DEAD_DUST")));
    }

    @Test
    void healthyDustStaysQuiet() {
        // Dust with a source neighbor is fine.
        var defects = CircuitAnalyzer.analyze(List.of(comp("dust", true, true, false)));
        assertFalse(defects.stream().anyMatch(d -> d.rule().equals("DEAD_DUST")));
    }

    @Test
    void unpoweredInputLineDetected() {
        // A cluster with NO source feeding a repeater that has consumers.
        var defects = CircuitAnalyzer.analyze(List.of(
            comp("dust", false, false, true),      // feeds the repeater
            comp("repeater", false, false, true))); // feeds a consumer, no source anywhere
        assertTrue(defects.stream().anyMatch(d -> d.rule().equals("UNPOWERED_INPUT")),
            "a line with consumers but no source is diagnosed");
    }

    @Test
    void torchBurnoutTrapDetected() {
        // An unpowered torch sitting in a sourced cluster = burnout risk.
        var defects = CircuitAnalyzer.analyze(List.of(
            comp("source", true, true, true),
            comp("torch", false, true, false)));
        assertTrue(defects.stream().anyMatch(d -> d.rule().equals("TORCH_TRAP")));
        assertTrue(defects.get(defects.size() - 1).fix().contains("burnout"));
    }

    @Test
    void emptyCircuitIsClean() {
        assertTrue(CircuitAnalyzer.analyze(List.of()).isEmpty());
        assertTrue(CircuitAnalyzer.analyze(null).isEmpty());
    }

    // ---- the designer's template matching ----

    @Test
    void templateMatchingByGoalPhrase() {
        var t = CircuitTemplates.match("3x3 hidden door");
        assertNotNull(t);
        assertEquals("piston_door_3x3", t.id());
        assertEquals("piston_door_2x2", CircuitTemplates.match("2x2 door").id());
        assertEquals("t_flip_flop", CircuitTemplates.match("button toggle latch").id());
        assertEquals("hopper_clock", CircuitTemplates.match("slow timer clock").id());
        assertEquals("item_sorter", CircuitTemplates.match("item sorter").id());
        assertEquals("bud_switch", CircuitTemplates.match("quasi connectivity detector").id());
        // The closest default:
        assertEquals("piston_door_2x2", CircuitTemplates.match("secret door").id());
        // And nothing matches gibberish:
        assertNull(CircuitTemplates.match("banana submarine"));
        assertNull(CircuitTemplates.match(null));
    }

    @Test
    void templatesCarryConstraintsAndParts() {
        for (var t : CircuitTemplates.all().values()) {
            assertNotNull(t.footprint(), t.id() + " carries a footprint");
            assertNotNull(t.clearSpace(), t.id() + " carries clear-space needs");
            assertTrue(t.parts().length > 0, t.id() + " has a parts list");
        }
    }

    @Test
    void builtinRedstonePackShips() throws Exception {
        // The knowledge tier's content — pinned as a resource.
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
            "src/main/resources/assets/voidclient/knowledge/builtin_redstone.json")),
            "the builtin redstone pack ships with the mod");
        String lib = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/knowledge/KnowledgeLibrary.java"));
        assertTrue(lib.contains("installBuiltins"),
            "builtins copy to the config dir on first load (user-editable)");
        assertTrue(lib.contains("if (Files.exists(target)) continue"),
            "a user-modified builtin copy is never overwritten");
        String pack = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/resources/assets/voidclient/knowledge/builtin_redstone.json"));
        assertTrue(pack.contains("quasi-connectivity"), "the QC mechanic (component knowledge)");
        assertTrue(pack.contains("burnout"), "torch burnout (the analyzer's TORCH_TRAP doc)");
        assertTrue(pack.contains("signal strength"), "the 15-block rule");
    }

    @Test
    void orchestratorGatesCircuitTiers() throws Exception {
        String orch = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(orch.contains("case INSPECT_CIRCUIT:"), "the verifier action dispatches");
        assertTrue(orch.contains("case BUILD_CIRCUIT:"), "the designer action dispatches");
        // Tier gates on both:
        int insp = orch.indexOf("case INSPECT_CIRCUIT:");
        assertTrue(orch.substring(insp, insp + 600).contains("ModelQualityGate.unlocks"),
            "INSPECT_CIRCUIT is tier-gated");
        int build = orch.indexOf("case BUILD_CIRCUIT:");
        assertTrue(orch.substring(build, build + 600).contains("ModelQualityGate.unlocks"),
            "BUILD_CIRCUIT is tier-gated");
        // No freeform: unknown goals describe, never hallucinate:
        assertTrue(orch.contains("No template matches that goal"));
        // The capability command:
        String cmd = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"capability\")"), "/voidfall ai capability exists");
    }
}