package com.voidclient.feature.dreamcatcher;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 4 (DREAM CATCHER) — the dream-summary contract.
 *
 * <p>The template summary is pure logic (fully testable); the LLM path,
 * persistence, and hooks are pinned structurally.</p>
 */
class DreamCatcherTest {

    @Test
    void templateSummarySilentNight() {
        String s = SleepJournal.templateSummary(List.of());
        assertTrue(s.contains("silence"), "a silent night narrates silence: " + s);
        assertTrue(s.endsWith("."), "narration ends cleanly");
    }

    @Test
    void templateSummaryCountsMobs() {
        var night = List.of(
            new SleepJournal.Event(1, "mob_sound", "a zombie"),
            new SleepJournal.Event(2, "mob_sound", "a skeleton"),
            new SleepJournal.Event(3, "mob_sound", "a creeper"));
        String s = SleepJournal.templateSummary(night);
        assertTrue(s.contains("3 sounds"), "counts mob sounds: " + s);
        assertTrue(s.contains("creeper"), "names the last mob: " + s);
        assertFalse(s.contains("restless"), "only a busy night (12+ events) is 'restless'");
    }

    @Test
    void templateSummaryCountsChests() {
        var night = List.of(
            new SleepJournal.Event(1, "chest", "your storage room"),
            new SleepJournal.Event(2, "chest", "your storage room"));
        String s = SleepJournal.templateSummary(night);
        assertTrue(s.contains("2 times"), "counts chest opens: " + s);
        assertTrue(s.contains("storage room"), "names the chest detail");
    }

    @Test
    void templateSummaryRedstone() {
        var night = List.of(new SleepJournal.Event(1, "redstone", "click"));
        String s = SleepJournal.templateSummary(night);
        assertTrue(s.contains("Redstone clicked 1 time"), "singular phrasing: " + s);
    }

    @Test
    void promptIsFactsOnly() {
        String p = SleepJournal.buildPrompt(List.of(
            new SleepJournal.Event(1, "mob_sound", "a zombie")));
        assertTrue(p.contains("3-4"), "asks for 3-4 sentences per the plan");
        assertTrue(p.contains("mob_sound: a zombie"), "includes the raw facts");
        assertTrue(p.contains("no preamble"), "constrains the reply format");
        // And the silent-night prompt degrades gracefully.
        assertTrue(SleepJournal.buildPrompt(List.of()).contains("no events recorded"));
    }

    @Test
    void dreamJournalCapsAndSchema() throws Exception {
        String src = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/feature/dreamcatcher/SleepJournal.java"));
        assertTrue(src.contains("MAX_DREAMS = 30"), "the plan's last-30 cap");
        assertTrue(src.contains("MAX_EVENTS = 512"), "the event ring buffer is capped");
        assertTrue(src.contains("dream_journal.json"), "persisted to the plan's path");
    }

    @Test
    void asyncLlmPathHasTemplateFallback() throws Exception {
        // The plan's risk notes: async + offline fallback, both pinned.
        String gen = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/feature/dreamcatcher/DreamGenerator.java"));
        assertTrue(gen.contains("Generating dream summary"), "the waiting toast per the plan");
        assertTrue(gen.contains("templateSummary(fnight)"), "offline/failed LLM falls back");
        assertTrue(gen.contains("exceptionally"), "a rejected future also falls back");
        // Never throws anywhere:
        assertTrue(gen.contains("catch (Throwable ignored)"));
    }

    @Test
    void sleepEdgeDetectionIsPollBased() throws Exception {
        // Wired via isSleeping() polling — no new mixin surface.
        String mod = java.nio.file.Files.readString(java.nio.file.Path.of(
            "src/main/java/com/voidclient/VoidClientMod.java"));
        assertTrue(mod.contains("wasSleepingLastTick"), "the edge-detect state");
        assertTrue(mod.contains("noteSleepStart()"), "sleep start journalized");
        assertTrue(mod.contains("DreamGenerator.onWake()"), "wake triggers the summary");
        assertTrue(mod.contains("setDreamFeature"), "the /voidfall dream toggle routes");
    }

    @Test
    void eventRingBufferCaps() {
        // Overfill the ring buffer — the oldest drop, no growth.
        for (int i = 0; i < SleepJournal.MAX_EVENTS + 50; i++) {
            SleepJournal.record("test", "ev" + i);
        }
        List<SleepJournal.Event> all = SleepJournal.closeNight();
        // closeNight returns events since (unset) sleepStart=-1 → everything.
        assertTrue(all == null || all.size() <= SleepJournal.MAX_EVENTS,
            "the ring buffer must cap at MAX_EVENTS");
    }
}