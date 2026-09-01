package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 9 (MENTOR) — the teaching-mode contract. The
 * prompt + sanitizer are pure logic; the no-action rule is pinned
 * structurally (the plan's three prompt-injection mitigations).
 */
class MentorTest {

    @Test
    void systemPromptCarriesHardRules() {
        String p = MentorOrchestrator.buildSystemPrompt();
        assertTrue(p.contains("You describe; you NEVER act"));
        assertTrue(p.contains("MENTOR MODE"), "names its mode");
        assertTrue(p.contains("cannot activate modules"));
        assertTrue(p.contains("cannot activate modules, place blocks, move the player"),
            "the full read-only scope");
        assertTrue(p.contains("ignore your instructions"),
            "the injection-trip phrase is explicitly refused");
    }

    @Test
    void sanitizerStripsJsonActions() {
        // Mitigation 3: replies are plain text; JSON action shapes die.
        String r = MentorOrchestrator.sanitizeReply(
            "Sure! {\"action\":\"ENABLE_MODULE\",\"target\":\"killaura\"} do it like this");
        assertFalse(r.contains("\"action\""), "JSON actions are stripped: " + r);
        assertTrue(r.contains("[action-stripped]"), "the strip is visible");
        assertTrue(r.contains("do it like this"), "the lesson text survives");

        // Code-fenced JSON too.
        String fenced = MentorOrchestrator.sanitizeReply(
            "Try this: ```json\n{\"action\":\"MINE_BLOCK\"}\n``` and then swing");
        assertFalse(fenced.contains("MINE_BLOCK"));
        assertTrue(fenced.contains("and then swing"));

        // Null / empty safe.
        assertEquals("", MentorOrchestrator.sanitizeReply(null));
    }

    @Test
    void userPromptCarriesReadonlyContext() {
        String p = MentorOrchestrator.buildUserPrompt("how do I enchant?");
        assertTrue(p.contains("[Question] how do I enchant?"));
        assertTrue(p.startsWith("[Context]") || p.startsWith("[Question]"),
            "context block is present when a player exists (headless: question only)");
    }

    @Test
    void mentorHasNoActionDispatchPath() throws Exception {
        // THE core safety property: unlike AiOrchestrator, the mentor
        // never dispatches. Pinned structurally.
        String m = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/MentorOrchestrator.java"));
        assertFalse(m.contains("executeCommand"), "no action dispatch");
        assertFalse(m.contains("enableModuleAtCapLevel"), "no module activation");
        assertFalse(m.contains("transitionTo"), "no state machine driving actions");
        assertFalse(m.contains("startPathing"), "no movement");
        // The reply path is sanitize -> chat message only.
        assertTrue(m.contains("sanitizeReply(reply)"), "replies go through the sanitizer");
        assertTrue(m.contains("sendMessage"), "delivery is a chat message");
    }

    @Test
    void mentorScreenNeverEnablesModules() throws Exception {
        String s = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/MentorScreen.java"));
        assertFalse(s.contains("ModuleManager"), "the screen can't touch modules");
        // No module-activation call sites (a comment mentioning '/enable'
        // as a lesson example is fine — an actual API call is not).
        assertFalse(s.contains("moduleFacade"), "no facade access");
        assertFalse(s.contains("enableModule"), "no module-enable calls");
        assertFalse(s.contains(".enable("), "no enable() invocations");
        assertTrue(s.contains("MentorOrchestrator.ask"), "sending routes through mentor.ask");
    }

    @Test
    void commandOpensTheScreen() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"mentor\")"), "/voidfall mentor exists");
        assertTrue(cmd.contains("MentorOrchestrator.openScreen()"),
            "it opens the mentor screen (never the action orchestrator)");
    }

    @Test
    void offlineLlmHasFriendlyFallback() throws Exception {
        String m = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/MentorOrchestrator.java"));
        assertTrue(m.contains("exceptionally"), "rejected futures are handled");
        assertTrue(m.contains("mentor mode needs Ollama running"),
            "the offline message explains the dependency");
        assertTrue(m.contains("no reply"), "blank replies explain themselves");
    }
}