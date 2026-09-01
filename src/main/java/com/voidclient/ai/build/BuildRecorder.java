package com.voidclient.ai.build;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * BLACK_MILK Feature 6 (TIME MACHINE) — the build recorder.
 *
 * <p>»During any blueprint build, record each block placement as
 * (tick, position, block) tuples. After completion, offer a scrubber
 * UI: drag through the build tick-by-tick, watch the structure rise.«
 * Exportable per the plan as a replay artifact; capped at 20 replays
 * on disk (the plan's persistence cap).</p>
 *
 * <p>Snapshot granularity per the plan's size risk: full tuples below
 * 50 events; metadata-only summary above that (the scrubber then
 * steps uniformly through the summary instead of raw ticks).</p>
 */
public final class BuildRecorder {

    private BuildRecorder() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Replay>>() {}.getType();
    /** Events per replay before degrading to summary-only mode. */
    static final int FULL_DETAIL_LIMIT = 50;
    /** Replays kept on disk (the plan: cap 20). */
    static final int MAX_REPLAYS = 20;

    /** One recorded placement. */
    public record Place(long ts, int x, int y, int z, String block) {}

    /** One full replay. */
    public static class Replay {
        public String id;
        public String structure;
        public long startedAt;
        public long finishedAt;
        public int totalBlocks;
        public boolean fullDetail;   // false = summary-only (size cap hit)
        public List<Place> places = new ArrayList<>();
    }

    // ---------------- recording session ----------------

    private static Replay current;
    private static int eventCount;

    /** Start recording a build. */
    public static void start(String structureName) {
        try {
            current = new Replay();
            current.id = UUID.randomUUID().toString().substring(0, 8);
            current.structure = structureName == null ? "build" : structureName;
            current.startedAt = System.currentTimeMillis();
            eventCount = 0;
        } catch (Throwable ignored) {}
    }

    /** Record one placement (called from BlueprintPlacer on each block). */
    public static void recordPlace(int x, int y, int z, String block) {
        try {
            if (current == null) return;
            eventCount++;
            if (eventCount <= FULL_DETAIL_LIMIT) {
                current.places.add(new Place(System.currentTimeMillis(), x, y, z, block));
            } // else: summary-only — totalBlocks still counts
        } catch (Throwable ignored) {}
    }

    /** Finish the recording; persists + returns the replay (or null). */
    public static Replay finish() {
        try {
            if (current == null) return null;
            current.finishedAt = System.currentTimeMillis();
            current.totalBlocks = eventCount;
            current.fullDetail = eventCount <= FULL_DETAIL_LIMIT;
            Replay done = current;
            current = null;
            persist(done);
            return done;
        } catch (Throwable t) {
            current = null;
            return null;
        }
    }

    /** True while a recording session is open. */
    public static boolean isRecording() {
        return current != null;
    }

    // ---------------- persistence (cap 20) ----------------

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/replays");
    }

    private static void persist(Replay r) {
        try {
            Path d = dir();
            Files.createDirectories(d);
            Path file = d.resolve(r.id + ".json");
            Files.writeString(file, GSON.toJson(r));
            // Enforce the cap: oldest by startedAt goes first.
            List<Path> all = new ArrayList<>();
            try (var s = Files.list(d)) {
                s.filter(p -> p.toString().endsWith(".json")).forEach(all::add);
            }
            if (all.size() > MAX_REPLAYS) {
                List<Replay> loaded = new ArrayList<>();
                for (Path p : all) {
                    try {
                        Replay x = GSON.fromJson(Files.readString(p), Replay.class);
                        if (x != null) { x.id = p.getFileName().toString().replace(".json", ""); loaded.add(x); }
                    } catch (Exception ignored) {}
                }
                loaded.sort((a, b) -> Long.compare(a.startedAt, b.startedAt));
                int excess = loaded.size() - MAX_REPLAYS;
                for (int i = 0; i < excess; i++) {
                    try { Files.deleteIfExists(d.resolve(loaded.get(i).id + ".json")); }
                    catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[BuildRecorder] persist failed: " + e.getMessage());
        }
    }

    /** The persisted replays, newest first. */
    public static List<Replay> list() {
        List<Replay> out = new ArrayList<>();
        try {
            Path d = dir();
            if (!Files.exists(d)) return out;
            try (var s = Files.list(d)) {
                for (Path p : s.filter(x -> x.toString().endsWith(".json")).toList()) {
                    try {
                        Replay r = GSON.fromJson(Files.readString(p), Replay.class);
                        if (r != null) { r.id = p.getFileName().toString().replace(".json", ""); out.add(r); }
                    } catch (Exception ignored) {}
                }
            }
            out.sort((a, b) -> Long.compare(b.startedAt, a.startedAt));
        } catch (Exception ignored) {}
        return out;
    }

    /** Most recent replay, or null (the /voidfall replay last path). */
    public static Replay last() {
        List<Replay> l = list();
        return l.isEmpty() ? null : l.get(0);
    }
}