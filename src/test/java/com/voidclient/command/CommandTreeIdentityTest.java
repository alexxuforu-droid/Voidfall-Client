package com.voidclient.command;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P5.2 (ONE_VOID_PLAN) — the command-tree identity guard.
 *
 * <p>The VoidCommand registrar split moved each command family into its
 * own registrar class. The split must be PROVABLY behavior-neutral: the
 * multiset of registered literals (and their counts — a duplicated
 * literal is a different tree) is snapshotted in
 * {@code qa/command-tree-snapshot.txt} and pinned here. Any literal
 * added, removed, or duplicated by the split (or any later edit) fails
 * the build.</p>
 *
 * <p>The runtime tree (Brigadier) can't boot headless, so this is
 * source-analysis over every file in the command package — the same
 * approach DocDriftGuard uses.</p>
 */
class CommandTreeIdentityTest {

    private static final Path SNAPSHOT = Path.of("qa/command-tree-snapshot.txt");

    /** All literal("x") declarations across the command package, sorted with counts. */
    private static TreeMap<String, Integer> literalCounts() throws IOException {
        TreeMap<String, Integer> out = new TreeMap<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/com/voidclient/command"))) {
            files.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    String src = Files.readString(p);
                    Matcher m = Pattern.compile("literal\\(\"([a-z_]+)\"\\)").matcher(src);
                    while (m.find()) {
                        out.merge(m.group(1), 1, Integer::sum);
                    }
                } catch (IOException ignored) {}
            });
        }
        assertFalse(out.isEmpty(), "sanity: literals found");
        return out;
    }

    @Test
    void treeMatchesSnapshot() throws IOException {
        TreeMap<String, Integer> live = literalCounts();
        if (!Files.exists(SNAPSHOT)) {
            writeSnapshot(live);
        }
        List<String> lines = Files.readAllLines(SNAPSHOT);
        TreeMap<String, Integer> snap = new TreeMap<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            int at = line.lastIndexOf(' ');
            if (at <= 0) continue;
            try {
                snap.put(line.substring(0, at), Integer.parseInt(line.substring(at + 1)));
            } catch (NumberFormatException bad) {
                fail("snapshot line not parseable: " + line);
            }
        }
        assertFalse(snap.isEmpty(), "sanity: snapshot parses");

        List<String> drift = new ArrayList<>();
        for (var e : snap.entrySet()) {
            int liveCount = live.getOrDefault(e.getKey(), 0);
            if (liveCount != e.getValue()) {
                drift.add(e.getKey() + ": snapshot " + e.getValue() + " live " + liveCount);
            }
        }
        for (var e : live.entrySet()) {
            if (!snap.containsKey(e.getKey())) {
                drift.add(e.getKey() + ": new literal not in snapshot (add to snapshot + docs)");
            }
        }
        assertTrue(drift.isEmpty(),
            "command tree drifted from qa/command-tree-snapshot.txt — the registrar "
            + "split (or a later edit) changed the registered literals: " + drift);
    }

    private static void writeSnapshot(TreeMap<String, Integer> live) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# P5.2 command-tree identity snapshot — regenerate ONLY when a\n");
        sb.append("# command is intentionally added/removed (and update docs/commands.md\n");
        sb.append("# in the same commit; DocDriftGuardTest pins the doc side).\n");
        live.forEach((k, v) -> sb.append(k).append(' ').append(v).append('\n'));
        Files.createDirectories(SNAPSHOT.getParent());
        Files.writeString(SNAPSHOT, sb.toString());
    }
}
