package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 7 (GRACE) — the prompt-extraction pin.
 *
 * <p>The builder moved verbatim from AiOrchestrator to LlmPromptBuilder.
 * These pins assert (1) the delegation landed and the orchestrator no
 * longer carries the inline body, (2) the builder's output is directly
 * assertable — every rule, section, and action the prior plans fought
 * for is present in its text.</p>
 */
class LlmPromptBuilderTest {

    @Test
    void orchestratorDelegatesAndCarriesNoInlineBody() throws Exception {
        String orch = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(orch.contains("LlmPromptBuilder.buildSystemPrompt(model)"),
            "the orchestrator delegates to the builder");
        assertFalse(orch.contains("You are Voidfall, the AI co-pilot"),
            "the inline prompt body is gone from the orchestrator");
        assertFalse(orch.contains("private String getPlayerContext()"),
            "the inline player-context body is gone too");
    }

    @Test
    void builderOutputCarriesEveryHardWonRule() throws Exception {
        // Source-pinned (runtime would load ModuleManager -> MC registries,
        // which headless tests can't): every hard-won rule must be in the
        // builder's static text.
        String p = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/LlmPromptBuilder.java"));
        assertTrue(p.contains("You are Voidfall"), "the identity");
        assertTrue(p.contains("Ollama using model "), "the model tag");
        // The OBSIDIAN_HAND Wave 6 rules:
        assertTrue(p.contains("ENGAGE_TARGET is ONLY for mobs"),
            "the ENGAGE_TARGET scope rule (ATLAS)");
        assertTrue(p.contains("MINE_BLOCK near a player waypoint named \\\"base\\\""),
            "the base-waypoint guard rule (ATLAS)");
        // The BLACK_MILK ORACLE rule:
        assertTrue(p.contains("PREDICT runs in-memory what-if simulation (max depth 5)"),
            "the PREDICT rule + cap (ORACLE)");
        // The action vocabulary incl. the 19th — P2.7 compressed one-liner
        // format (numbered list, not the old escaped-JSON lines):
        assertTrue(p.contains("18. PREDICT {predict_query,radius:1-5}"), "the PREDICT action format");
        assertTrue(p.contains("1. PLAN {steps:"), "PLAN chains");
        // The MIRROR fix:
        assertTrue(p.contains("[H]        Toggle HUD"), "the real HUD keybind");
        assertFalse(p.contains("[V]        Toggle HUD"), "no stale unbound key");
        // Response format block:
        assertTrue(p.contains("Refusal:"), "the response-format section");
        // And the headless-safe runtime check stays for player context only:
        assertDoesNotThrow(LlmPromptBuilder::buildPlayerContext);
    }

    @Test
    void playerContextIsDefensiveHeadless() {
        // Headless (no client): the documented not-in-a-world fallback.
        String ctx = LlmPromptBuilder.buildPlayerContext();
        assertNotNull(ctx);
        assertFalse(ctx.isBlank(), "context always renders something");
        // In a headless JVM MinecraftClient.getInstance() may be null or a
        // bare instance without a world — both must land on the fallback
        // or the defensive catch, never throw.
        assertDoesNotThrow(LlmPromptBuilder::buildPlayerContext);
    }
}