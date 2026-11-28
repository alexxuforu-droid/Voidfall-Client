package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 7.0.0 EVENT HORIZON P0 — the resurrection guards. Each of these pins a
 * systemic fix from Pillar 0 (docs/plans/EVENT_HORIZON_PLAN.md) with a
 * source-scan so the bug class is unshippable:
 *
 * <ul>
 *   <li>P0.1 — no module may register a hidden internal "enabled" toggle;
 *       the UI toggle is the one true toggle (seven no-ops at audit time).</li>
 *   <li>P0.4 — no mixin or module may reference "FastBreak", the module
 *       that never existed (dead gates masked as InstantMine backing).</li>
 *   <li>P0.6 — safety-critical modules must opt into the fixed 1-tick
 *       cadence via {@code tickEveryTick()}.</li>
 *   <li>P0.6b — AutoMiner must scan via the WorldScanner cache and
 *       invalidate on break (S6: the ~72k-position hand-rolled cube).</li>
 * </ul>
 */
class EventHorizonP0GuardTest {

    private static final Path MODULES = Path.of("src/main/java/com/voidclient/module");

    private static String read(Path p) throws IOException {
        return Files.readString(p);
    }

    /** Recursively collect .java files under a directory. */
    private static List<Path> javaFiles(Path dir) throws IOException {
        List<Path> out = new ArrayList<>();
        try (var walk = Files.walk(dir)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(out::add);
        }
        return out;
    }

    @Test
    void noModuleRegistersAnInternalEnabledToggle() throws IOException {
        // P0.1/S1: `ModuleSetting.toggle("enabled", ...)` inside a module's
        // registerSettings is a second OFF switch the settings panel shows
        // while the UI toggle is the real gate. Seven modules shipped this
        // way as silent no-ops.
        List<String> offenders = new ArrayList<>();
        for (Path p : javaFiles(MODULES)) {
            String src = read(p);
            Pattern reg = Pattern.compile("ModuleSetting\\.toggle\\(\\s*\"enabled\"");
            if (reg.matcher(src).find()) {
                offenders.add(p.toString());
            }
        }
        assertTrue(offenders.isEmpty(),
            "modules registering an internal 'enabled' toggle (P0.1 violation — "
                + "the UI toggle is the one true toggle): " + offenders);
    }

    @Test
    void noReadsOfADeadInternalEnabledToggle() throws IOException {
        // The read side of P0.1: a getToggle("enabled") in a module is the
        // no-op gate itself (there is no other legitimate "enabled" setting
        // id; enabled-ness is Module.isEnabled()).
        List<String> offenders = new ArrayList<>();
        for (Path p : javaFiles(MODULES)) {
            String src = read(p);
            if (src.contains("getToggle(\"enabled\")")) {
                offenders.add(p.toString());
            }
        }
        assertTrue(offenders.isEmpty(),
            "modules still gating on a phantom internal 'enabled' setting: " + offenders);
    }

    @Test
    void fastBreakIsGoneEverywhere() throws IOException {
        // P0.4/S7: "FastBreak" never existed in the registry. Every
        // reference (mixin gates, module descriptions) was dead code
        // pretending to be live.
        List<String> offenders = new ArrayList<>();
        for (Path p : javaFiles(Path.of("src/main/java/com/voidclient"))) {
            if (p.toString().endsWith("EventHorizonP0GuardTest.java")) continue;
            String src = read(p);
            if (src.contains("FastBreak")) {
                offenders.add(p.toString());
            }
        }
        String mixins = read(Path.of("src/main/resources/voidclient.mixins.json"));
        if (mixins.contains("PlayerInteractionManagerMixin")) {
            offenders.add("voidclient.mixins.json (PlayerInteractionManagerMixin)");
        }
        assertTrue(offenders.isEmpty(),
            "references to the never-existing FastBreak module remain: " + offenders);
    }

    @Test
    void safetyCriticalModulesTickEveryTick() throws IOException {
        // P0.6/S2: the base-class adaptive throttle counts module-ticks,
        // not game-ticks; a throttled safety module can miss the lethal
        // window. These modules must override tickEveryTick() = true.
        List<String[]> required = List.of(
            new String[]{"module/safety/NoFallModule.java", "tickEveryTick()"},
            new String[]{"module/safety/AutoTotemModule.java", "tickEveryTick()"},
            new String[]{"module/safety/AutoHealModule.java", "tickEveryTick()"},
            new String[]{"module/safety/AutoEatModule.java", "tickEveryTick()"}
        );
        List<String> missing = new ArrayList<>();
        for (String[] e : required) {
            String src = read(Path.of("src/main/java/com/voidclient").resolve(e[0]));
            if (!src.contains(e[1])) missing.add(e[0]);
        }
        assertTrue(missing.isEmpty(),
            "safety-critical modules without the fixed 1-tick cadence: " + missing);
    }

    @Test
    void moduleBaseHonorsTickEveryTick() throws IOException {
        // The base-class side of P0.6: the cadence bypass must actually be
        // wired into Module.tick().
        String src = read(Path.of("src/main/java/com/voidclient/module/Module.java"));
        assertTrue(src.contains("protected boolean tickEveryTick()"),
            "the tickEveryTick() hook exists on Module");
        assertTrue(src.contains("if (!tickEveryTick())"),
            "Module.tick() gates the cadence throttle on tickEveryTick()");
    }

    @Test
    void autoMinerUsesTheScannerCache() throws IOException {
        // P0.6b/S6: AutoMiner hand-rolled an O(cube) scan while holding a
        // WorldScanner it never queried. The cached path must be used and
        // invalidated on break.
        String src = read(Path.of("src/main/java/com/voidclient/module/mining/AutoMinerModule.java"));
        assertTrue(src.contains("findBlocksCached"),
            "AutoMiner scans via WorldScanner.findBlocksCached");
        assertTrue(src.contains("invalidateChunk(pos)"),
            "AutoMiner invalidates the chunk cache when it breaks a block");
        assertTrue(src.contains("SCAN_TARGETS"),
            "the cached scan has an explicit target registry");
        assertTrue(!src.contains("for (int x = -radius"),
            "the hand-rolled cube walk is gone (S6)");
    }

    @Test
    void instantMineDescriptionIsHonest() throws IOException {
        // The description claimed a mixin backing that never existed.
        String src = read(Path.of("src/main/java/com/voidclient/module/mining/InstantMineModule.java"));
        Matcher lie = Pattern.compile("mixin", Pattern.CASE_INSENSITIVE).matcher(src);
        assertTrue(!lie.find(),
            "InstantMine no longer claims mixin backing anywhere");
        assertTrue(src.contains("insta-break"),
            "InstantMine's description tells the one-hit truth (P1.6 rebuild)");
    }
}
