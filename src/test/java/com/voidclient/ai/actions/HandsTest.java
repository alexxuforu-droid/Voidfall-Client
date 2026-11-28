package com.voidclient.ai.actions;

import com.voidclient.ai.AiAction;
import com.voidclient.ai.AiCommand;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ARTISAN F1 (HANDS) — the generic-verb contract.
 *
 * <p>The centerpiece is the STRUCTURAL SAFETY PIN: the executor source
 * must contain zero module symbols. The AI in full-auto mode can never
 * touch a cheat module — not by prompt, not by accident, not at all.
 * That guarantee is compile-time (no imports), enforced by this test
 * reading the source.</p>
 */
class HandsTest {

    @Test
    void executorContainsZeroModuleSymbols() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/actions/PlayerActionExecutor.java"));
        // THE rule (user decision 3). No module imports, no module calls,
        // no enable paths — the absence is the guarantee.
        for (String forbidden : new String[]{
                "ModuleManager", "*Module", "enableModule", "disableModule",
                "module.combat", "module.mining", "module.movement",
                "KillAura", "Nuker", "getModule("}) {
            assertFalse(src.contains(forbidden),
                "PlayerActionExecutor must NEVER reference '" + forbidden
                + "' — the full-auto AI's module lock is structural");
        }
    }

    @Test
    void verbsParse() {
        // Each verb round-trips through the JSON parser with its args.
        var attack = AiCommand.fromJson("{\"action\":\"ATTACK\"}");
        assertEquals(AiAction.ATTACK, attack.action);
        assertTrue(attack.isValid());

        var place = AiCommand.fromJson(
            "{\"action\":\"PLACE\",\"tx\":12,\"ty\":64,\"tz\":-8}");
        assertEquals(AiAction.PLACE, place.action);
        assertEquals(12, place.tx);
        assertTrue(place.isValid());

        var drop = AiCommand.fromJson("{\"action\":\"DROP\",\"drop_all\":true}");
        assertEquals(Boolean.TRUE, drop.dropAll);

        var slot = AiCommand.fromJson("{\"action\":\"SELECT_SLOT\",\"slot\":3}");
        assertEquals(3, slot.slot);

        var look = AiCommand.fromJson(
            "{\"action\":\"LOOK\",\"tx\":0,\"ty\":70,\"tz\":0}");
        assertTrue(look.isValid());

        var inspect = AiCommand.fromJson(
            "{\"action\":\"INSPECT_AREA\",\"inspect_radius\":8}");
        assertEquals(8, inspect.inspectRadius);
        assertTrue(inspect.isValid());
    }

    @Test
    void argMissingInvalidates() {
        var place = AiCommand.fromJson("{\"action\":\"PLACE\"}");
        assertFalse(place.isValid(), "PLACE requires coordinates");
        var slot = AiCommand.fromJson("{\"action\":\"SELECT_SLOT\"}");
        assertFalse(slot.isValid(), "SELECT_SLOT requires a slot");
    }

    @Test
    void executorIsHeadlessSafe() {
        // No world -> a readable failure, never a throw.
        for (var r : new com.voidclient.ai.actions.PlayerActionExecutor.Result[]{
                PlayerActionExecutor.attack(),
                PlayerActionExecutor.useItem(),
                PlayerActionExecutor.interact(),
                PlayerActionExecutor.place(0, 64, 0),
                PlayerActionExecutor.drop(false),
                PlayerActionExecutor.selectSlot(2),
                PlayerActionExecutor.look(0, 64, 0),
                PlayerActionExecutor.jump(),
                PlayerActionExecutor.setSneaking(true),
                PlayerActionExecutor.setSprinting(true)}) {
            assertNotNull(r);
            // ok or a clean reason — either way, no exception escaped.
        }
        assertDoesNotThrow(() -> AreaSampler.inspect(5));
    }

    @Test
    void autonomyLevelsParseAndGate() {
        assertEquals(ActionAutonomy.Level.NONE, ActionAutonomy.parse("none"));
        assertEquals(ActionAutonomy.Level.NONE, ActionAutonomy.parse("off"));
        assertEquals(ActionAutonomy.Level.MANUAL, ActionAutonomy.parse("manual"));
        assertEquals(ActionAutonomy.Level.FULL, ActionAutonomy.parse("full"));
        assertNull(ActionAutonomy.parse("banana"));

        // P3.7: default = MANUAL (the one autonomy ladder: NONE chat+mentor
        // only / MANUAL confirm-per-action / FULL chain). Verbs allowed but
        // gated; chaining still refused at MANUAL.
        assertEquals(ActionAutonomy.Level.MANUAL, ActionAutonomy.get(),
            "P3.7: default autonomy is MANUAL");
        assertTrue(ActionAutonomy.verbsEnabled(), "MANUAL allows verbs (each is confirmed)");
        assertFalse(ActionAutonomy.chainingEnabled(), "MANUAL still refuses PLAN chains");
    }

    @Test
    void autonomySetHeadlessNeverThrows() {
        // Headless: no client -> the set() path either succeeds or returns
        // an error string; either way no exception.
        assertDoesNotThrow(() -> ActionAutonomy.set(ActionAutonomy.Level.MANUAL));
        String err = ActionAutonomy.set(ActionAutonomy.Level.FULL);
        assertTrue(err == null || err.startsWith("WARN") || err.contains("failed"),
            "set() returns null-or-reason: " + err);
    }

    @Test
    void orchestratorGatesVerbsOnAutonomy() throws Exception {
        String orch = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        assertTrue(orch.contains("ActionAutonomy.verbsEnabled()"),
            "the verb dispatch is gated on the autonomy level");
        assertTrue(orch.contains("Cheat modules stay OFF for the AI at every level"),
            "the refusal message carries the module-lock rule");
        // INSPECT_AREA is exempt (read-only):
        assertTrue(orch.contains("Read-only: no autonomy gate"));
    }

    @Test
    void promptDocumentsVerbsAndTheModuleLock() throws Exception {
        String p = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/LlmPromptBuilder.java"));
        // P2.7: the verb table is the compressed numbered line (19.) which
        // names every verb incl. the P2.1 SNEAK/SPRINT additions.
        assertTrue(p.contains("19. ATTACK / 20. USE_ITEM / 21. INTERACT / 22. PLACE {tx,ty,tz} / 23. DROP {drop_all} / "),
            "the verb table is in the prompt (P2.7 compressed)");
        assertTrue(p.contains("27. SNEAK {sneak_on} / 28. SPRINT {sprint_on}"),
            "P2.1: SNEAK/SPRINT verbs are documented");
        assertTrue(p.contains("HARD RULE: you have NO access to modules"),
            "the module lock is a hard prompt rule");
        assertTrue(p.contains("INSPECT_AREA"),
            "the read-only census verb is documented");
        assertTrue(p.contains("ai autonomy"),
            "the enable command is referenced");
    }

    @Test
    void commandSurfaceExists() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"autonomy\")"),
            "/voidfall ai autonomy exists");
        assertTrue(cmd.contains("ActionAutonomy.parse("),
            "it parses levels through the manager");
        assertTrue(cmd.contains("WARN"),
            "the server warn-once ack is handled");
    }
}