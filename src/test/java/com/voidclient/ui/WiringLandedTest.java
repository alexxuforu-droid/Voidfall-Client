package com.voidclient.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 1 (WIRING) — the built-but-unwired features now
 * have callers. Each pin asserts the wiring landed and names its
 * origin so a refactor can't silently re-orphan it.
 */
class WiringLandedTest {

    @Test
    void crashRecoveryScreenHasCallers() throws Exception {
        // B1: the recovery modal was built in HOLLOW with zero callers.
        String vs = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/VoidScreen.java"));
        assertTrue(vs.contains("CrashRecoveryScreen.open("),
            "the VoidScreen fault handler must escalate to the recovery modal");
        assertTrue(vs.contains("instanceof CrashRecoveryScreen"),
            "the escalation must never recurse from the recovery screen itself");
        String mm = Files.readString(Path.of(
            "src/main/java/com/voidclient/module/ModuleManager.java"));
        assertTrue(mm.contains("CrashRecoveryScreen.open("),
            "a faulting module tick must escalate to the recovery modal");
        assertTrue(mm.contains("module.disable()"),
            "the faulting module is disabled so the tick loop survives");
    }

    @Test
    void mentorRepliesReachThePanel() throws Exception {
        // B2: replies went to chat while the panel sat on 'thinking…'.
        String orch = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/MentorOrchestrator.java"));
        assertTrue(orch.contains("instanceof MentorScreen panel"),
            "delivery must target the open MentorScreen first");
        assertTrue(orch.contains("panel.appendReply(clean)"),
            "the sanitized reply lands in the panel");
        String screen = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/MentorScreen.java"));
        assertTrue(screen.contains("thinking")) ;
        assertTrue(screen.contains("history.remove(history.size() - 1)"),
            "appendReply drops the stale thinking-placeholder line");
        assertTrue(screen.contains("wrapLines"),
            "long replies wrap to the panel column instead of overflowing");
    }

    @Test
    void fontScaleActuallyApplies() throws Exception {
        // B3: the PALM slider wrote config nothing read.
        String vs = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/VoidScreen.java"));
        assertTrue(vs.contains("fontScale()"),
            "VoidScreen reads the scale");
        assertTrue(vs.contains("matrices.scale(scale, scale, 1.0f)"),
            "and applies it as a render matrix");
        assertTrue(vs.contains("translate(this.width / 2.0f, this.height / 2.0f, 0)"),
            "scaling is anchored at the screen center");
        assertTrue(vs.contains("float[] steps = {0.8f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f}"),
            "scale snaps to the plan's pixel-font-safe steps");
        String hud = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/HudOverlay.java"));
        assertTrue(hud.contains("hudFontScale()"),
            "the HUD panels scale too");
        assertTrue(hud.contains("renderFullScreenEffects"),
            "full-screen effects (vignette/flash/badges) stay at TRUE resolution");
    }

    @Test
    void compassFadesInsteadOfHardCut() throws Exception {
        // B4: the 30s fade was a 'simple constant here' placeholder.
        String ch = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/CompassHud.java"));
        assertTrue(ch.contains("FIVE_MIN - FADE"),
            "the fade window math exists");
        assertTrue(ch.contains("30_000L"),
            "the plan's 30-second fade");
        assertTrue(ch.contains("Compass.activatedAt()"),
            "reads the real activation time");
        // And the accessor it depends on:
        String compass = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/Compass.java"));
        assertTrue(compass.contains("public static long activatedAt()"),
            "Compass exposes activatedAt()");
    }

    @Test
    void toastInfoTooltipWired() throws Exception {
        // B5: the 'i' keycap was 'ready for a future tooltip wire-up'.
        String nm = Files.readString(Path.of(
            "src/main/java/com/voidclient/notification/NotificationManager.java"));
        assertTrue(nm.contains("iHover"),
            "the keycap has hover detection");
        assertTrue(nm.contains("VoidRender.tooltip(context, mc.textRenderer, tip,"),
            "the hover shows a real tooltip");
        assertTrue(nm.contains("n.type.getName()"),
            "the tooltip carries the level");
        assertTrue(nm.contains("Instant.ofEpochMilli(n.bornAt)"),
            "the tooltip carries the timestamp");
        assertTrue(nm.contains("click \\u2317 to copy"),
            "and points at the copy affordance");
    }

    @Test
    void whisperNetShowsRealPeers() throws Exception {
        // B6: the screen showed a count; the list existed nowhere.
        String wn = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/whispernet/WhisperNet.java"));
        assertTrue(wn.contains("peerList()"),
            "WhisperNet exposes a live peer snapshot");
        assertTrue(wn.contains("120_000"),
            "peers time out of the list after 2 minutes of silence");
        String screen = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/whispernet/WhisperNetScreen.java"));
        assertTrue(screen.contains("peerList()"),
            "the screen renders the actual peers");
        assertTrue(screen.contains("broadcast"),
            "the send semantics are stated honestly (broadcast, not per-peer)");
        // The command too:
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("(broadcast to all peers"),
            "the send command reports its broadcast truth");
    }

    @Test
    void dreamJournalCoversChestOpens() throws Exception {
        // B7: 'chest opens' was in the plan; only hostiles were hooked.
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("PlayerScreenHandler"),
            "chest detection = non-player-inventory screen handler while asleep");
        assertTrue(mod.contains("SleepJournal.record(\"chest\""),
            "chest events journal");
    }

    @Test
    void dreamJournalRedstoneCutIsDocumented() throws Exception {
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("Redstone pulses remain cut"),
            "the cut is documented in-code, not silently skipped");
    }
}