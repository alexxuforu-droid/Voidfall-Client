package com.voidclient.ai.build;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 6 (TIME MACHINE) — the replay contract. The
 * recorder's session state machine is pure logic; persistence caps +
 * the scrubber wiring are pinned structurally.
 */
class BuildRecorderTest {

    @Test
    void recordSessionRoundTrip() {
        BuildRecorder.start("test_tower");
        assertTrue(BuildRecorder.isRecording());
        BuildRecorder.recordPlace(0, 64, 0, "stone");
        BuildRecorder.recordPlace(0, 65, 0, "stone");
        BuildRecorder.recordPlace(0, 66, 0, "glass");
        var done = BuildRecorder.finish();
        assertNotNull(done);
        assertFalse(BuildRecorder.isRecording());
        assertEquals("test_tower", done.structure);
        assertEquals(3, done.totalBlocks);
        assertTrue(done.fullDetail);
        assertEquals(3, done.places.size());
        assertEquals("glass", done.places.get(2).block());
        assertEquals(66, done.places.get(2).y());
    }

    @Test
    void summaryModeAboveTheLimit() {
        // The plan's size risk: >50 events -> metadata-only.
        BuildRecorder.start("mega");
        for (int i = 0; i < 80; i++) {
            BuildRecorder.recordPlace(i, 64, 0, "stone");
        }
        var done = BuildRecorder.finish();
        assertEquals(80, done.totalBlocks);
        assertFalse(done.fullDetail, "above the 50-event cap the replay is summary-only");
        assertEquals(BuildRecorder.FULL_DETAIL_LIMIT, done.places.size(),
            "exactly the first 50 placements are kept as preview detail");
    }

    @Test
    void finishWithoutStartIsNull() {
        assertNull(BuildRecorder.finish());
        assertFalse(BuildRecorder.isRecording());
    }

    @Test
    void recordWithoutStartIsIgnored() {
        BuildRecorder.recordPlace(1, 2, 3, "stone"); // must not throw
        assertFalse(BuildRecorder.isRecording());
    }

    @Test
    void diskCapIsPinned() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/build/BuildRecorder.java"));
        assertTrue(src.contains("MAX_REPLAYS = 20"),
            "the plan's 20-replay disk cap");
        assertTrue(src.contains("FULL_DETAIL_LIMIT = 50"),
            "the plan's snapshot-granularity cap (every 50 blocks / summary above)");
        assertTrue(src.contains("voidclient/replays"),
            "persisted under voidclient/replays per the plan");
    }

    @Test
    void blueprintPlacerWiresTheTape() throws Exception {
        String bp = Files.readString(Path.of(
            "src/main/java/com/voidclient/ai/BlueprintPlacer.java"));
        assertTrue(bp.contains("BuildRecorder.start(structureName)"),
            "start() opens the tape");
        assertTrue(bp.contains("BuildRecorder.recordPlace("),
            "each successful placement is taped");
        assertTrue(bp.contains("BuildRecorder.finish()"),
            "completion seals the tape");
    }

    @Test
    void scrubberScreenContract() throws Exception {
        String s = Files.readString(Path.of(
            "src/main/java/com/voidclient/ui/buildreplay/BuildReplayScreen.java"));
        assertTrue(s.contains("scrub") || s.contains("step"),
            "the scrubber steps through placements");
        assertTrue(s.contains("PLAY") && s.contains("STOP"),
            "auto-play transport");
        assertTrue(s.contains("SPACE"), "space toggles play (keyboard control)");
        assertTrue(s.contains("extends VoidScreen"),
            "the screen rides the VoidScreen render-fault guard (failsafe frame)");
    }

    @Test
    void commandSurface() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(cmd.contains("literal(\"replay\")"), "/voidfall replay exists");
        assertTrue(cmd.contains("literal(\"last\")"), "replay last");
        assertTrue(cmd.contains("literal(\"list\")"), "replay list");
    }
}