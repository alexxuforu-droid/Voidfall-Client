package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P2.4 (ONE BRAIN) — the golden prompt contract.
 *
 * <p>The launcher's playground claims "the game's exact pipeline" —
 * before P2 that was false: a one-sentence hardcoded prompt vs the
 * mod's ~150-line builder, num_predict 128 vs 100, no temperature.</p>
 *
 * <p>This contract makes the claim true BY CONSTRUCTION: the golden
 * test serializes the real builder output + generation params to
 * {@code qa/prompt-golden.json}; the launcher embeds the same file at
 * build time; drift tests on both sides fail when they diverge.</p>
 *
 * <p>Headless: the builder is defensive (module list unavailable, player
 * context "not in a world"), so the golden captures the deterministic
 * headless shape — which is exactly what the launcher can reproduce.</p>
 */
class PromptGoldenContractTest {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path GOLDEN = Path.of("qa/prompt-golden.json");

    @Test
    void goldenMatchesLiveBuilder() throws IOException {
        String prompt = LlmPromptBuilder.buildSystemPrompt("qwen2.5:1.5b");
        LLMBridge.GenParams gen = LLMBridge.genParamsFor("qwen2.5:1.5b");

        JsonObject now = new JsonObject();
        now.addProperty("schema", "voidfall-prompt-golden-v1");
        now.addProperty("modelClass", "qwen2.5:1.5b");
        now.addProperty("systemPrompt", prompt);
        now.addProperty("num_predict", gen.numPredict());
        now.addProperty("temperature", gen.temperature());

        if (!Files.exists(GOLDEN)) {
            writeGolden(now);
        }
        JsonObject golden = GSON.fromJson(Files.readString(GOLDEN), JsonObject.class);
        assertNotNull(golden, "golden parses");

        // Drift check: prompt text + params must match exactly. When the
        // builder legitimately changes, regenerate the golden AND update
        // the launcher's embedded copy in the same commit.
        assertEquals(golden.get("systemPrompt").getAsString(), prompt,
            "LlmPromptBuilder drifted from qa/prompt-golden.json — regenerate the golden "
            + "(and the launcher's embedded copy) or revert the prompt change");
        assertEquals(golden.get("num_predict").getAsInt(), gen.numPredict(),
            "num_predict drifted from the golden");
        assertEquals(golden.get("temperature").getAsDouble(), gen.temperature(),
            "temperature drifted from the golden");
    }

    @Test
    void goldenRegeneratesDeterministically() throws IOException {
        // The builder must be deterministic headless — same input, same
        // output, every run (otherwise the golden contract is meaningless).
        String a = LlmPromptBuilder.buildSystemPrompt("qwen2.5:1.5b");
        String b = LlmPromptBuilder.buildSystemPrompt("qwen2.5:1.5b");
        assertEquals(a, b, "builder output must be deterministic");
    }

    @Test
    void goldenCoversTheActionVocabulary() throws IOException {
        if (!Files.exists(GOLDEN)) return; // first-run write covered by test 1
        JsonObject golden = GSON.fromJson(Files.readString(GOLDEN), JsonObject.class);
        String prompt = golden.get("systemPrompt").getAsString();
        // The compressed action list (P2.7) must be in the golden:
        for (String action : new String[]{"PLAN", "BUILD_STRUCTURE", "CRAFT", "EAT",
                "PATHFIND_TO", "ENGAGE_TARGET", "PREDICT", "ASK_CLARIFY", "NO_OP",
                "SNEAK", "SPRINT"}) {
            assertTrue(prompt.contains(action),
                "golden prompt must document the " + action + " action");
        }
    }

    private static void writeGolden(JsonObject now) throws IOException {
        Files.createDirectories(GOLDEN.getParent());
        Path temp = GOLDEN.resolveSibling(GOLDEN.getFileName() + ".part");
        Files.writeString(temp, GSON.toJson(now));
        try {
            Files.move(temp, GOLDEN, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temp, GOLDEN, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
