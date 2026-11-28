package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 8 (ORACLE) — the PREDICT contract. The oracle is
 * pure logic (headless-safe); parse + dispatch + prompt docs pinned.
 */
class OraclePredictTest {

    @Test
    void parsesPredictAction() {
        var cmd = AiCommand.fromJson(
            "{\"action\":\"PREDICT\",\"predict_query\":\"what happens if I mine this diamond\",\"radius\":3}");
        assertNotNull(cmd);
        assertEquals(AiAction.PREDICT, cmd.action);
        assertEquals("what happens if I mine this diamond", cmd.predictQuery);
        assertEquals(3, cmd.radius);
        assertTrue(cmd.isValid());
    }

    @Test
    void predictWithoutQueryIsInvalid() {
        var cmd = AiCommand.fromJson("{\"action\":\"PREDICT\"}");
        assertNotNull(cmd);
        assertEquals(AiAction.PREDICT, cmd.action);
        assertFalse(cmd.isValid(), "a query is required");
    }

    @Test
    void depthIsCappedAtFive() {
        // The plan's risk note: refuse beyond 5 simulated ticks.
        assertTrue(PredictiveOracle.exceedsReliableDepth(6));
        assertTrue(PredictiveOracle.exceedsReliableDepth(50));
        assertFalse(PredictiveOracle.exceedsReliableDepth(5));
        assertFalse(PredictiveOracle.exceedsReliableDepth(1));
        assertFalse(PredictiveOracle.exceedsReliableDepth(null), "absent = default depth");
        // And predict() clamps internally.
        var p = PredictiveOracle.predict("walk far", 99);
        assertEquals(PredictiveOracle.MAX_DEPTH, p.depth(), "the depth clamps to the cap");
    }

    @Test
    void deepMiningPredictionIsCautious() {
        var p = PredictiveOracle.predict("what happens if I mine this diamond at y=-50", 5);
        assertTrue(p.narrative().toLowerCase().contains("eat")
                || p.narrative().toLowerCase().contains("hunger"),
            "deep mining warns about food: " + p.narrative());
        assertTrue(p.foodAfter() < 20, "hunger drains");
        assertTrue(p.threatLevel() >= 0.4, "dark mining carries threat");
    }

    @Test
    void combatPredictionIsDangerous() {
        var p = PredictiveOracle.predict("what if I attack the warden", 4);
        assertTrue(p.threatLevel() >= 0.7, "combat is high-threat");
        assertTrue(p.hpAfter() < 20, "combat costs health");
    }

    @Test
    void buildingPredictionIsSafe() {
        var p = PredictiveOracle.predict("what if I build a wall here", 3);
        assertTrue(p.threatLevel() <= 0.15, "building is low-threat");
        assertTrue(p.hpAfter() >= 19.9, "building costs no health");
    }

    @Test
    void predictionNeverThrowsHeadless() {
        assertDoesNotThrow(() -> PredictiveOracle.predict(null, null));
        assertNotNull(PredictiveOracle.predict(null, null));
    }

@Test
    void orchestratorDispatchAndPromptDocs() throws Exception {
        // SILK_LACQUER Wave 7: the prompt body moved to LlmPromptBuilder;
        // the orchestrator keeps the dispatch, the builder carries the docs.
        String orch = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(orch.contains("case PREDICT:"),
            "the orchestrator dispatches PREDICT");
        assertTrue(orch.contains("Too far to predict reliably"),
            "the refusal phrasing from the plan's risk note");
        assertTrue(orch.contains("PredictiveOracle.predictEnriched("),
            "dispatch routes through the oracle (P3.6: the predictor-wired enriched path)");
        String builder = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/LlmPromptBuilder.java"));
        assertTrue(builder.contains("18. PREDICT {predict_query,radius:1-5}"),
            "the system prompt documents the new action (P2.7 compressed line)");
        assertTrue(builder.contains("max depth 5"),
            "the behavior rules explain the cap");
    }

    @Test
    void promptRuleEncouragesPredictBeforeRiskyPlans() throws Exception {
        String builder = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/LlmPromptBuilder.java"));
        assertTrue(builder.contains("BEFORE risky multi-step plans"),
            "the models are told to predict before acting");
    }
}