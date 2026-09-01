package com.voidclient.feature.dreamcatcher;

import com.voidclient.ai.LLMBridge;
import com.voidclient.notification.NotificationManager;
import net.minecraft.client.MinecraftClient;

/**
 * BLACK_MILK Feature 4 (DREAM CATCHER) — the AI dream summary.
 *
 * <p>Called on wake: extracts the night's events, runs the LLM prompt
 * async (»show 'Generating dream summary…' toast; reveal when ready«),
 * falls back to the deterministic template when the LLM is offline or
 * slow — the plan's two risk notes. Result is toasted + persisted to
 * the dream journal.</p>
 */
public final class DreamGenerator {

    private DreamGenerator() {}

    /** Generate + deliver the morning summary. Never throws. */
    public static void onWake() {
        try {
            java.util.List<SleepJournal.Event> night = SleepJournal.closeNight();
            if (night == null) return; // never slept (or vanilla skipped the night)

            NotificationManager.getInstance().info("Generating dream summary…");

            // Async LLM attempt; template fallback on any failure/timeout.
            SleepJournal.record("dream", "summary requested (" + night.size() + " events)");
            final java.util.List<SleepJournal.Event> fnight = night;
            boolean llmOn = false;
            try {
                var cfg = com.voidclient.config.VoidConfig.getInstance();
                llmOn = cfg != null && cfg.llmEnabled;
            } catch (Throwable ignored) {}

            if (llmOn) {
                try {
                    LLMBridge.getInstance().query(SleepJournal.buildPrompt(fnight))
                        .thenAccept(reply -> MinecraftClient.getInstance().execute(() -> {
                            String summary = (reply != null && !reply.isBlank())
                                ? reply.trim()
                                : SleepJournal.templateSummary(fnight);
                            deliver(summary, fnight.size());
                        }))
                        .exceptionally(ex -> {
                            MinecraftClient.getInstance().execute(() ->
                                deliver(SleepJournal.templateSummary(fnight), fnight.size()));
                            return null;
                        });
                    return;
                } catch (Throwable ignored) {
                    // fall through to the template
                }
            }
            // Synchronous template path (LLM off / headless).
            deliver(SleepJournal.templateSummary(fnight), fnight.size());
        } catch (Throwable ignored) {
            // Flavor feature: never disturb the game.
        }
    }

    private static void deliver(String summary, int eventCount) {
        try {
            SleepJournal.saveDream(summary, eventCount);
            NotificationManager.getInstance().success("Dream: " + summary);
        } catch (Throwable ignored) {}
    }
}