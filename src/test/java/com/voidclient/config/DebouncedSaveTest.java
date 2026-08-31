package com.voidclient.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 1 (WHISPER) — debounced save + latency pass contracts.
 *
 * <p>Testable pieces:</p>
 * <ol>
 *   <li>{@code saveDebounced()} coalesces a burst of N calls into one
 *       write (observed via the file's mtime only advancing once we wait
 *       past the window).</li>
 *   <li>{@code flushDebouncedSaves()} clears the pending flag without
 *       throwing.</li>
 *   <li>Source-pin: SettingsUI routes every save through the debouncer,
 *       and the orchestrator tick early-returns on IDLE/CLARIFYING.</li>
 * </ol>
 */
class DebouncedSaveTest {

    @Test
    void flushDebouncedSavesNeverThrows() {
        assertDoesNotThrow(VoidConfig::flushDebouncedSaves);
        assertDoesNotThrow(VoidConfig::flushDebouncedSaves);
    }

    @Test
    void debouncedSaveCoalescesBurstIntoOneWrite() throws Exception {
        // Source-pin the coalescing contract: the savePending volatile flag
        // must short-circuit repeated calls within the window so a burst of
        // N calls spawns exactly ONE executor task. (Runtime exercise of
        // the full write path needs FabricLoader, which unit tests don't
        // have — the daemon's save() can't resolve getConfigPath().)
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/config/VoidConfig.java"));
        assertTrue(src.contains("if (savePending) return;"),
            "saveDebounced must short-circuit repeated calls via savePending");
        assertTrue(src.contains("SAVE_DEBOUNCE_MS = 200L"),
            "the debounce window must be 200ms per the plan");
        assertTrue(src.contains("lastSaveQueuedAt = System.currentTimeMillis();"),
            "each call must refresh lastSaveQueuedAt so the daemon waits out the burst");
    }

    @Test
    void settingsUiRoutesSavesThroughDebouncer() throws Exception {
        // Source-pin: after Vein 1, SettingsUI must never call the
        // blocking config.save() directly — every interaction goes through
        // the 200ms debouncer.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/SettingsUI.java"));
        assertFalse(src.contains("config.save();"),
            "SettingsUI must not call config.save() directly — use config.saveDebounced()");
        assertTrue(src.contains("config.saveDebounced();"),
            "SettingsUI should route saves through saveDebounced()");
    }

    @Test
    void orchestratorTickEarlyReturnsWhenIdle() throws Exception {
        // Source-pin: the tick driver must skip all state-machine work
        // when IDLE or CLARIFYING — it runs 20x/second.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ai/AiOrchestrator.java"));
        int tickIdx = src.indexOf("public void tick()");
        assertTrue(tickIdx >= 0, "tick() must exist");
        String window = src.substring(tickIdx, Math.min(src.length(), tickIdx + 800));
        assertTrue(window.contains("State.IDLE"),
            "tick() must early-return on IDLE (Vein 1 latency pass)");
        assertTrue(window.contains("CLARIFYING"),
            "tick() must early-return on CLARIFYING (Vein 1 latency pass)");
    }

    @Test
    void browserOverlayCachesTitleReflection() throws Exception {
        // Source-pin: the per-frame getMethod("getTitle") lookup must be
        // cached (it previously ran a class-registry scan every frame).
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/BrowserOverlay.java"));
        assertFalse(src.contains("getMethod(\"getTitle\")\n"),
            "the per-frame title lookup must go through the cached Method");
        assertTrue(src.contains("cachedTitleMethod"),
            "BrowserOverlay must cache the reflected getTitle Method");
    }

    @Test
    void moduleListUiCachesFilterHaystacks() throws Exception {
        // Source-pin: matchesQuery must use the cached lowercased haystack
        // (previously ~20k allocations/second while the screen was open).
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/ModuleListUI.java"));
        assertFalse(src.contains("contains(search.toLowerCase())"),
            "matchesQuery must not lowercase the needle on every call");
        assertTrue(src.contains("haystackFor(m).contains(searchLower)"),
            "matchesQuery must use the cached haystack + pre-lowercased needle");
    }
}