package com.voidclient.feature.dreamcatcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * BLACK_MILK Feature 4 (DREAM CATCHER) — the overnight journal.
 *
 * <p>»On waking from sleep, the AI generates a 3-4 sentence 'what
 * happened while you slept' summary from a journal of in-world events
 * (mob sounds, chest opens, redstone pulses). Pure flavor.«</p>
 *
 * <p>The journal is a rolling in-memory ring buffer (capped; nothing
 * persisted). On wake, the events since falling asleep are formatted
 * into a prompt; the summary runs async via the LLM with a
 * deterministic template fallback when offline — the plan's risk
 * notes handled.</p>
 */
public final class SleepJournal {

    private SleepJournal() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Dream>>() {}.getType();

    /** Cap on buffered events — one night can't balloon memory. */
    static final int MAX_EVENTS = 512;
    /** Persisted dream log cap (the plan: last 30 dreams). */
    static final int MAX_DREAMS = 30;

    /** One world event worth journaling. */
    public record Event(long ts, String kind, String detail) {}

    /** One generated dream summary (persisted). */
    public static class Dream {
        public long wokeAt;
        public String summary;
        public int eventCount;
    }

    // ---------------- rolling event buffer ----------------

    private static final Deque<Event> events = new ArrayDeque<>();

    /** Record one in-world event. Cheap; drops the oldest past the cap. */
    public static void record(String kind, String detail) {
        try {
            if (events.size() >= MAX_EVENTS) events.removeFirst();
            events.addLast(new Event(System.currentTimeMillis(), kind, detail));
        } catch (Throwable ignored) {}
    }

    // ---------------- sleep window ----------------

    private static long sleepStartedAt = -1L;

    /** Mark the sleep window open (called on the sleep-start hook). */
    public static void noteSleepStart() {
        sleepStartedAt = System.currentTimeMillis();
    }

    /**
     * Close the sleep window and extract the night's events.
     * Returns null if the sleep window was never opened or nothing
     * happened (the plan: vanilla just says "You slept").
     */
    public static List<Event> closeNight() {
        if (sleepStartedAt < 0) return null;
        long from = sleepStartedAt;
        sleepStartedAt = -1;
        List<Event> night = new ArrayList<>();
        for (Event e : events) {
            if (e.ts() >= from) night.add(e);
        }
        return night;
    }

    public static boolean isAsleep() {
        return sleepStartedAt >= 0;
    }

    // ---------------- dream persistence (last 30) ----------------

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir()
            .resolve("voidclient/dream_journal.json");
    }

    /** Append a dream to the persisted journal (capped at 30). */
    public static void saveDream(String summary, int eventCount) {
        try {
            List<Dream> all = loadDreams();
            Dream d = new Dream();
            d.wokeAt = System.currentTimeMillis();
            d.summary = summary;
            d.eventCount = eventCount;
            all.add(d);
            while (all.size() > MAX_DREAMS) all.remove(0);
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(all));
        } catch (Throwable ignored) {}
    }

    /** The persisted dream history, newest last. */
    public static List<Dream> loadDreams() {
        try {
            if (Files.exists(file())) {
                List<Dream> l = GSON.fromJson(Files.readString(file()), LIST_TYPE);
                if (l != null) return l;
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[DreamJournal] load failed: " + e.getMessage());
        }
        return new ArrayList<>();
    }

    // ---------------- the summary ----------------

    /**
     * The deterministic fallback (the plan's LLM-offline risk): a
     * template summary built from real event counts. Always works.
     */
    public static String templateSummary(List<Event> night) {
        if (night == null || night.isEmpty()) {
            return "The night passed in total silence. Not a single sound reached your bed — the world held its breath while you slept.";
        }
        int mobs = 0, chests = 0, redstone = 0, other = 0;
        String lastMob = null, lastChest = null;
        for (Event e : night) {
            switch (e.kind()) {
                case "mob_sound" -> { mobs++; lastMob = e.detail(); }
                case "chest" -> { chests++; lastChest = e.detail(); }
                case "redstone" -> redstone++;
                default -> other++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("The night was ");
        sb.append(night.size() > 12 ? "restless" : "quiet");
        sb.append(". ");
        if (mobs > 0) {
            sb.append("Something moved nearby — ").append(mobs)
                .append(mobs == 1 ? " sound" : " sounds");
            if (lastMob != null) sb.append(" (last: ").append(lastMob).append(")");
            sb.append(" echoed in the dark. ");
        }
        if (chests > 0) {
            sb.append("A chest ").append(chests == 1 ? "was" : "chests were")
                .append(" opened ").append(chests).append(chests == 1 ? " time" : " times");
            if (lastChest != null) sb.append(" — ").append(lastChest);
            sb.append(". ");
        }
        if (redstone > 0) {
            sb.append("Redstone clicked ").append(redstone).append(redstone == 1 ? " time" : " times")
                .append(" in the distance. ");
        }
        if (mobs == 0 && chests == 0 && redstone == 0) {
            sb.append("Nothing stirred. ");
        }
        sb.append("By morning, all was still again.");
        return sb.toString();
    }

    /** The LLM prompt for a night's summary. */
    public static String buildPrompt(List<Event> night) {
        StringBuilder sb = new StringBuilder();
        sb.append("Summarize what happened overnight near a sleeping player, in 3-4 ");
        sb.append("sentences of quiet dreamlike narration. Facts only from these events:\n");
        if (night == null || night.isEmpty()) {
            sb.append("(no events recorded — the night was silent)");
        } else {
            for (Event e : night) {
                sb.append("- ").append(e.kind()).append(": ").append(e.detail()).append('\n');
            }
        }
        sb.append("\nRespond with the narration only — no preamble, no quotes.");
        return sb.toString();
    }

    /** Pretty-print the wake timestamp for chat display. */
    public static String dreamDate(Dream d) {
        try {
            return Instant.ofEpochMilli(d.wokeAt).toString().substring(0, 16).replace('T', ' ');
        } catch (Exception e) {
            return "?";
        }
    }
}