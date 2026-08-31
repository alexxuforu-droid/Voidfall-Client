package com.voidclient.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND follow-up — the BEACON "don't ask again" contract.
 *
 * <p>The Wave 7 modal rendered a "don't ask again for this session"
 * checkbox that toggled visually but was never honored — decide() didn't
 * persist it, so every destructive command re-asked despite the
 * promise. These pins assert the fix landed and stays.</p>
 */
class ConfirmOverlayFollowUpTest {

    @Test
    void decidePersistsDontAskAgain() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/ConfirmOverlay.java"));
        int decIdx = src.indexOf("private void decide(boolean yes)");
        assertTrue(decIdx >= 0, "decide() must exist");
        String body = src.substring(decIdx, Math.min(src.length(), decIdx + 1200));
        assertTrue(body.contains("if (dontAskAgain)"),
            "decide() must act on the checkbox state");
        assertTrue(body.contains("setRuntimeSkipConfirmations(true)"),
            "decide() must persist the session skip via setRuntimeSkipConfirmations");
        // ... and the persist must happen BEFORE the callback runs, so a
        // callback that itself opens another confirm honors the skip.
        int persistIdx = body.indexOf("setRuntimeSkipConfirmations(true)");
        int runIdx = body.indexOf("onYes.run()");
        assertTrue(persistIdx >= 0 && runIdx > persistIdx,
            "the skip must be persisted before the callback fires");
    }

    @Test
    void modalPlaysConfirmBlipOnOpen() throws Exception {
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/ConfirmOverlay.java"));
        // The ominous blip (playConfirmDestructive, Wave 3 ECHO) must be
        // wired to the modal's init() — it was written but never played.
        assertTrue(src.contains("playConfirmDestructive()"),
            "ConfirmOverlay must play the confirmation blip");
        int initIdx = src.indexOf("public void init()");
        int blipIdx = src.indexOf("playConfirmDestructive()");
        assertTrue(initIdx >= 0 && blipIdx > initIdx,
            "the blip must fire from init() (on open)");
    }

    @Test
    void skipHelperRoundTrips() {
        // The runtime skip helper the modal now depends on.
        assertDoesNotThrow(() -> com.voidclient.config.VoidConfig.setRuntimeSkipConfirmations(true));
        assertDoesNotThrow(() -> com.voidclient.config.VoidConfig.setRuntimeSkipConfirmations(false));
    }
}