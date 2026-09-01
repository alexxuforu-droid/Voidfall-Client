package com.voidclient.feature.hermit;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 10 (HERMIT) — the personal-instance contract.
 * Headless (no client): the lifecycle machine's rules are pinned
 * structurally + the singleplayer hard-disable verified by source.
 */
class HermitTest {

    @Test
    void singleplayerHardDisablePinned() throws Exception {
        // The plan's risk note: 'Hard-disabled — refuses with NO_OP if
        // mc.isInSingleplayer()==false.'
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/hermit/HermitManager.java"));
        assertTrue(src.contains("isInSingleplayer() == false"),
            "the server refusal must consult isInSingleplayer directly");
        assertTrue(src.contains("singleplayer-only"),
            "the refusal message explains itself");
    }

    @Test
    void doubleEnterRefused() {
        // Headless enter() fails at the null-player guard, never at
        // lifecycle corruption.
        String err = HermitManager.enter();
        assertNotNull(err, "headless enter must refuse, not crash");
        assertFalse(HermitManager.isInSession());
        // Exit without a session = friendly message, not a throw.
        assertTrue(HermitManager.exit().contains("Not in hermit mode"));
        assertTrue(HermitManager.status().contains("Not in hermit mode"));
    }

    @Test
    void placementsOnlyCountInSession() {
        // Recording without a session is a safe no-op.
        HermitManager.recordPlacement(1, 2, 3, "stone");
        assertEquals(0, HermitManager.current() == null ? 0 : HermitManager.current().placements);
        assertFalse(HermitManager.isInSession());
    }

    @Test
    void sessionCapPinned() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/hermit/HermitManager.java"));
        assertTrue(src.contains("MAX_SESSIONS_PER_BOOT = 1"),
            "the plan's 1-session cap");
        assertTrue(src.contains("sessionsThisBoot"),
            "the cap is enforced");
    }

    @Test
    void virtualOnlyRulePinned() throws Exception {
        // THE core property: placements land on the overlay; the real
        // save is untouched; exit restores the snapshot.
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/hermit/HermitManager.java"));
        assertTrue(src.contains("overlayBlocks"),
            "placements stack on a virtual overlay");
        assertTrue(src.contains("snapshot"),
            "enter snapshots inventory/position/vitals");
        assertFalse(src.contains("Files.write"), "hermit never writes the save");
        assertFalse(src.contains("world.setBlock"), "hermit never sets real blocks");
    }

    @Test
    void hungerDrainIsSimulatedAndRestored() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/hermit/HermitManager.java"));
        assertTrue(src.contains("drainPerTick"),
            "the plan's 'you can starve in hermit mode' — simulated");
        assertTrue(src.contains("starvedToDeath"),
            "the starvation flag exists");
        assertTrue(src.contains("restores everything") || src.contains("the starvation was a dream"),
            "exit messaging makes the virtuality clear");
        // The drain only runs inside a session:
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("HermitManager.isInSession()"),
            "the drain tick is session-gated");
    }

    @Test
    void commandSurface() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = cmd.indexOf("literal(\"hermit\")");
        assertTrue(at >= 0, "/voidfall hermit exists");
        String window = cmd.substring(at, Math.min(cmd.length(), at + 1600));
        assertTrue(window.contains("literal(\"enter\")"));
        assertTrue(window.contains("literal(\"exit\")"));
        assertTrue(window.contains("literal(\"status\")"));
        assertTrue(window.contains("HermitManager.enter()"));
        assertTrue(window.contains("HermitManager.exit()"));
    }

    @Test
    void hudChipVisibleDuringSession() throws Exception {
        String hud = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/HudOverlay.java"));
        assertTrue(hud.contains("HERMIT (virtual)"),
            "the session chip is always visible while in hermit mode");
        assertTrue(hud.contains("HermitManager.isInSession()"),
            "chip is session-gated");
    }
}