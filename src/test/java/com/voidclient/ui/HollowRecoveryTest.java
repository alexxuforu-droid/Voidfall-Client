package com.voidclient.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 3 (HOLLOW) — error recovery contracts.
 *
 * <p>The runtime paths need a live client (FabricLoader, Registries), so
 * the recovery machinery is pinned structurally: the crash screen must
 * exist with the right affordances, the undo autosave must run every
 * Nth placement and restore at boot, the doctor must sweep every
 * subsystem, the HUD strip must render + be dismissable, and the OOM
 * toast must be rate-limited.</p>
 */
class HollowRecoveryTest {

    @Test
    void crashRecoveryScreenExistsWithBothExits() throws Exception {
        var cls = Class.forName("com.voidclient.ui.CrashRecoveryScreen");
        assertTrue(java.lang.reflect.Modifier.isPublic(cls.getModifiers()));
        // open() is the single entry point; never throws.
        assertNotNull(cls.getMethod("open",
            net.minecraft.client.MinecraftClient.class, Throwable.class, String.class));
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/CrashRecoveryScreen.java"));
        assertTrue(src.contains("KEEP PLAYING"), "must offer a continue button");
        assertTrue(src.contains("scheduleStop()"), "must offer a quit path via vanilla's stop");
        assertTrue(src.contains("traceExpanded"), "the trace must be collapsible");
        assertTrue(src.contains("shouldPause") , "should pause the game — something is broken");
    }

    @Test
    void undoAutosaveEveryNthPlacement() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/BlueprintPlacer.java"));
        assertTrue(src.contains("UNDO_AUTOSAVE_EVERY = 10"),
            "the plan's N=10 autosave cadence must be pinned");
        assertTrue(src.contains("placedBlocks % UNDO_AUTOSAVE_EVERY == 0"),
            "autosave must trigger on the Nth placement");
        assertTrue(src.contains("voidclient/blueprint_undo.json"),
            "autosave must target voidclient/blueprint_undo.json");
    }

    @Test
    void undoRestoresAtBoot() throws Exception {
        String modSrc = Files.readString(
            Path.of("src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(modSrc.contains("restoreUndoStack()"),
            "boot must restore the autosaved undo stack");
        String bpSrc = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/BlueprintPlacer.java"));
        assertTrue(bpSrc.contains("public int restoreUndoStack()"),
            "restoreUndoStack must exist and return the restored count");
        // Unresolvable block ids are dropped, not fatal:
        assertTrue(bpSrc.contains("continue;"),
            "restore must skip unresolvable entries");
    }

    @Test
    void systemDoctorSweepsEverySubsystem() throws Exception {
        // Normalise line endings: a Windows checkout has CRLF, and this
        // assertion spans two lines.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java")).replace("\r\n", "\n");
        int docIdx = src.indexOf("private static void runSystemDoctor()");
        assertTrue(docIdx >= 0, "runSystemDoctor must exist");
        String body = src.substring(docIdx, Math.min(src.length(), docIdx + 3000));
        // The plan's checklist: config valid, keybinds registered, no
        // orphan module references, plus our extras.
        assertTrue(body.contains("configVersion"), "must report config schema");
        assertTrue(body.contains("getBindings().size()"), "must report keybind count");
        assertTrue(body.contains("orphan"), "must report orphan module references");
        assertTrue(body.contains("getUndoSize()"), "must report the undo stack");
        assertTrue(body.contains("hasCrashRecovery()"), "must report last-exit cleanliness");
        // And bare /voidfall doctor runs BOTH doctors:
        assertTrue(src.contains("runAiDoctor();\n                                runSystemDoctor();"),
            "/voidfall doctor must run the AI doctor then the system doctor");
    }

    @Test
    void brokenStateStripIsPersistentAndDismissible() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/HudOverlay.java"));
        assertTrue(src.contains("brokenStateAcknowledged"),
            "the strip must latch once dismissed (persistent until clicked)");
        assertTrue(src.contains("click to dismiss"),
            "the strip must advertise its dismissal affordance");
        assertTrue(src.contains("handleClickAt"),
            "the strip must have a click-routing method");
        assertTrue(src.contains("ModuleLifecycle.BLOCKED"),
            "the strip keys on dependency-blocked modules");
    }

    @Test
    void oomToastIsRateLimited() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/LLMBridge.java"));
        assertTrue(src.contains("notifyQueueOverflow()"),
            "the rejection handler must notify on overflow");
        assertTrue(src.contains("10_000L"),
            "overflow toasts must be rate-limited (one per 10s)");
        assertTrue(src.contains("dropped the oldest pending request"),
            "the toast must say WHAT was dropped — silent cancellation looks like the AI ignoring the player");
    }
}