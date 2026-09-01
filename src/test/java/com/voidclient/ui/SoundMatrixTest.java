package com.voidclient.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SILK_LACQUER Wave 3 (VOICE) — the sound-matrix contract.
 *
 * <p>ECHO defined the click/toggle semantics; this wave brought the
 * BLACK_MILK-era screens into the matrix (they shipped silent). The
 * guard: every interactive surface in the listed screens must carry a
 * SoundManager call site, and the feature commands that complete
 * meaningful actions must pair with the success blip.</p>
 */
class SoundMatrixTest {

    /** Screens with pointer interactivity — each must have a sound call. */
    private static final String[] INTERACTIVE_SCREENS = {
        "src/main/java/com/voidclient/ui/buildreplay/BuildReplayScreen.java",
        "src/main/java/com/voidclient/ai/MentorScreen.java",
        "src/main/java/com/voidclient/ui/ConfirmOverlay.java",
        "src/main/java/com/voidclient/ui/BrowserOverlay.java",
        "src/main/java/com/voidclient/feature/bestiary/BestiaryScreen.java",
        "src/main/java/com/voidclient/ui/HelpOverlay.java",
    };

    @Test
    void everyInteractiveScreenSounds() throws Exception {
        List<String> silent = new ArrayList<>();
        for (String f : INTERACTIVE_SCREENS) {
            String src = Files.readString(Path.of(f));
            if (!src.contains("playClick") && !src.contains("playToggle")
                && !src.contains("playChime") && !src.contains("playHover")) {
                silent.add(f);
            }
        }
        assertTrue(silent.isEmpty(),
            "interactive screens must carry at least one SoundManager call "
            + "(the ECHO matrix): silent = " + silent);
    }

    @Test
    void featureCommandsPairWithSuccessBlips() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        // The meaningful-action pairings wired in this wave:
        String[] afterSuccess = {
            "Imported schematic",
            "Hermit session open",
            "HermitManager.exit()",
            "Map exported: ",
            "Bestiary wiped.",
        };
        for (String anchor : afterSuccess) {
            int at = cmd.indexOf(anchor);
            assertTrue(at >= 0, "anchor missing: " + anchor);
            String window = cmd.substring(at, Math.min(cmd.length(), at + 400));
            assertTrue(window.contains("playFeatureSuccess()"),
                "the success path for '" + anchor + "' must play the success blip");
        }
        // The replay open routes through the same pairing:
        int openReplay = cmd.indexOf("private static void openReplay(");
        String body = cmd.substring(openReplay, Math.min(cmd.length(), openReplay + 600));
        assertTrue(body.contains("playFeatureSuccess()"),
            "opening a replay is a meaningful action — it pairs with the blip");
    }

    @Test
    void confirmModalClicksAndBlips() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/ConfirmOverlay.java"));
        // YES/NO click feedback:
        assertTrue(src.contains("playClick()"),
            "the YES/NO buttons click");
        // The ominous open blip (wired in the OBSIDIAN follow-up):
        assertTrue(src.contains("playConfirmDestructive()"),
            "the modal still plays its open blip");
    }

    @Test
    void browserNavSounds() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/BrowserOverlay.java"));
        int clickAt = src.indexOf("public boolean onMouseClick(");
        String body = src.substring(clickAt, Math.min(src.length(), clickAt + 1200));
        assertTrue(body.contains("uiClick()"),
            "nav buttons (close/back/forward) must click");
    }
}