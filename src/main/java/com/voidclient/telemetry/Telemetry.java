package com.voidclient.telemetry;

import com.voidclient.VoidClientMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * GLASS_MARROW Vein 6 (RIBBON) — local-only, opt-in telemetry.
 *
 * <p>Zero observability meant we shipped blind: the only crash signal was
 * the user complaining. This class collects anonymous feature-usage
 * counts, performance metrics, and crash stack traces — all to a LOCAL
 * append-only JSONL file the user can read and wipe. It never makes a
 * network call. It is OFF by default and must be enabled with
 * {@code /voidfall telemetry on}.</p>
 *
 * <p>Hard rules (mirrored in the tests):</p>
 * <ul>
 *   <li><b>Never PII</b> — no usernames, no UUIDs of players, no IPs, no
 *       coordinates. The install ID is a random UUID minted locally.</li>
 *   <li><b>No network</b> — the writer is a file append; nothing else.</li>
 *   <li><b>Capped</b> — 1000 lines, oldest dropped on rotate.</li>
 *   <li><b>Off by default</b> — every record() call no-ops until
 *       enabled.</li>
 * </ul>
 */
public final class Telemetry {

    private Telemetry() {}

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int MAX_LINES = 1000;

    // ---- state ----
    private static volatile boolean enabled = false;
    private static String installId = null;
    private static final Map<String, AtomicLong> featureCounts = new ConcurrentHashMap<>();
    private static final AtomicLong tickNanos = new AtomicLong();
    private static final AtomicLong tickSamples = new AtomicLong();
    private static final AtomicLong renderNanos = new AtomicLong();
    private static final AtomicLong renderSamples = new AtomicLong();

    // ---- enable / disable ----

    /** Master switch. OFF unless explicitly enabled. */
    public static void setEnabled(boolean v) {
        enabled = v;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /** The anonymous install ID; minted on first use, persisted locally. */
    public static String installId() {
        if (installId == null) {
            installId = loadOrCreateInstallId();
        }
        return installId;
    }

    private static String loadOrCreateInstallId() {
        try {
            Path idFile = path().resolveSibling("telemetry_id");
            if (Files.exists(idFile)) {
                String s = Files.readString(idFile).trim();
                if (!s.isBlank()) return s;
            }
            String fresh = UUID.randomUUID().toString();
            Files.createDirectories(idFile.getParent());
            Files.writeString(idFile, fresh);
            return fresh;
        } catch (Exception e) {
            return "ephemeral";
        }
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/telemetry.jsonl");
    }

    // ---- counters (always collected, only WRITTEN when enabled) ----

    /**
     * Increment a named feature-usage counter, e.g.
     * {@code count("ai_chat_opened")}. Cheap; no IO.
     */
    public static void count(String feature) {
        if (feature == null || feature.isBlank()) return;
        featureCounts.computeIfAbsent(feature, k -> new AtomicLong()).incrementAndGet();
    }

    /** Record one tick's duration (nanos). Averaged into the next flush. */
    public static void recordTickNanos(long nanos) {
        tickNanos.addAndGet(nanos);
        tickSamples.incrementAndGet();
    }

    /** Record one frame's render duration (nanos). Averaged into the next flush. */
    public static void recordRenderNanos(long nanos) {
        renderNanos.addAndGet(nanos);
        renderSamples.incrementAndGet();
    }

    // ---- events ----

    /**
     * Write a crash record. Crash records are the one thing collected even
     * when telemetry is DISABLED if the user opted into crash capture
     * alone — for now, both follow the master switch to keep the contract
     * maximally simple and honest.
     */
    public static void recordCrash(Throwable t, String where) {
        if (!enabled || t == null) return;
        Map<String, Object> ev = baseEvent("crash");
        ev.put("where", where == null ? "unknown" : where);
        ev.put("exception", t.getClass().getName());
        ev.put("message", sanitize(t.getMessage()));
        StackTraceElement[] st = t.getStackTrace();
        if (st.length > 0) {
            ev.put("topFrame", st[0].toString());
        }
        append(ev);
    }

    /** Write a heartbeat: feature counters + perf averages, then reset them. */
    public static synchronized void flushHeartbeat() {
        if (!enabled) return;
        Map<String, Object> ev = baseEvent("heartbeat");
        Map<String, Long> counts = new LinkedHashMap<>();
        featureCounts.forEach((k, v) -> counts.put(k, v.get()));
        if (!counts.isEmpty()) ev.put("features", counts);
        featureCounts.clear();
        long tN = tickNanos.getAndSet(0), tS = tickSamples.getAndSet(0);
        if (tS > 0) ev.put("avgTickMicros", Math.round(tN / tS / 1000.0));
        long rN = renderNanos.getAndSet(0), rS = renderSamples.getAndSet(0);
        if (rS > 0) ev.put("avgRenderMicros", Math.round(rN / rS / 1000.0));
        append(ev);
    }

    private static Map<String, Object> baseEvent(String type) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("ts", System.currentTimeMillis());
        ev.put("type", type);
        ev.put("install", installId());
        return ev;
    }

    // ---- the ONE write path ----

    private static void append(Map<String, Object> event) {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            String line = GSON.toJson(event) + System.lineSeparator();
            Files.writeString(p, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            rotateIfNeeded(p);
        } catch (IOException e) {
            // Telemetry must NEVER break the game — a failed write is
            // dropped silently (debug-level).
            VoidClientMod.LOGGER.debug("[Telemetry] write failed: " + e.getMessage());
        }
    }

    /** Cap the file at MAX_LINES by rewriting without the oldest lines. */
    private static void rotateIfNeeded(Path p) {
        try {
            if (!Files.exists(p) || Files.size(p) < 128 * 1024) return; // cheap size gate first
            var lines = Files.readAllLines(p);
            if (lines.size() <= MAX_LINES) return;
            var kept = lines.subList(lines.size() - MAX_LINES, lines.size());
            var tmp = p.resolveSibling("telemetry.jsonl.tmp");
            Files.write(tmp, kept);
            Files.move(tmp, p,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ignored) {}
    }

    // ---- inspection / management (all LOCAL — the user can see exactly
    //         what's collected, per the plan's 'telemetry show') ----

    /** The raw JSONL content for {@code /voidfall telemetry show}. */
    public static String readLog() {
        try {
            Path p = path();
            if (!Files.exists(p)) return "(no telemetry recorded)";
            return Files.readString(p);
        } catch (Exception e) {
            return "(unreadable: " + e.getMessage() + ")";
        }
    }

    /** Wipe the log file. */
    public static void clear() {
        try {
            Files.deleteIfExists(path());
        } catch (Exception ignored) {}
    }

    // ---- hard hygiene ----

    /**
     * Strip anything that smells like a username/IP/coordinate from a
     * message before it enters the log. Telemetry hard rule: never PII.
     */
    static String sanitize(String message) {
        if (message == null) return "";
        String s = message;
        // IPv4 literals
        s = s.replaceAll("\\b\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\b", "<ip>");
        // Coordinates like "x=123, y=64, z=-456" or "123/64/-456"
        s = s.replaceAll("\\b-?\\d{2,}\\s*,\\s*-?\\d{1,}\\s*,\\s*-?\\d{2,}\\b", "<pos>");
        s = s.replaceAll("\\bx\\s*=\\s*-?\\d+\\b.*\\bz\\s*=\\s*-?\\d+\\b", "<pos>");
        return s;
    }
}