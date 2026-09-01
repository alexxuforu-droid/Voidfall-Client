package com.voidclient.feature.compass;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 3 (COMPASS) — contract pins: the two auto-off
 * exits (5-minute timeout, 3-biome quota), the singleplayer-only gate,
 * the loaded-chunks-only scan rule, and the explore fallback.
 */
class CompassContractTest {

    @Test
    void fiveMinuteTimeoutIsPinned() throws Exception {
        // Source pin: the 5-minute constant.
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/Compass.java"));
        assertTrue(src.contains("5 * 60_000L"),
            "the five-minute budget from the plan must be pinned");
    }

    @Test
    void threeBiomeQuotaIsPinned() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/Compass.java"));
        assertTrue(src.contains(">= 3"),
            "the 3-distinct-biomes exit from the plan must be pinned");
        assertTrue(src.contains("deactivate()"),
            "meeting either exit must deactivate the compass");
    }

    @Test
    void scanOnlyLoadedChunks() throws Exception {
        // The plan's implicit safety: no chunk-generating scans.
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/GoalFinder.java"));
        assertTrue(src.contains("isChunkLoaded"),
            "the goal scan must only inspect already-loaded chunks");
    }

    @Test
    void exploreFallbackExists() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/compass/GoalFinder.java"));
        assertTrue(src.contains("Unexplored terrain"),
            "the plan's 'explore any direction' fallback must exist");
        assertTrue(src.contains("return best != null ? best : exploreGoal"),
            "no match must fall back to the explore goal, never null");
    }

    @Test
    void singleplayerOnlyGate() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = cmd.indexOf("literal(\"compass\")");
        assertTrue(at >= 0);
        String window = cmd.substring(at, Math.min(cmd.length(), at + 2400));
        assertTrue(window.contains("SafetyContext.isServer()"),
            "the compass command must refuse on servers");
        // And the auto-activation is isLocal()-gated in the tick.
        String mod = Files.readString(Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("SafetyContext.isLocal()"),
            "auto-activation must be singleplayer/LAN-gated");
    }

    @Test
    void fullyDefensive() throws Exception {
        for (String f : new String[]{
                "src/main/java/com/voidclient/feature/compass/Compass.java",
                "src/main/java/com/voidclient/feature/compass/GoalFinder.java",
                "src/main/java/com/voidclient/feature/compass/CompassHud.java"}) {
            String src = Files.readString(Path.of(f));
            assertTrue(src.contains("catch (Throwable"),
                f + " must catch Throwable — a read-only assist can never disturb the game");
        }
    }
}