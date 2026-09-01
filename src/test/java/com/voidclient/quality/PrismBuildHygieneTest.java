package com.voidclient.quality;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 8 (PRISM) — build-hygiene contracts.
 *
 * <p>Build scripts are hard to unit-test; these pins assert the
 * infrastructure exists and carries the right invariants:</p>
 * <ul>
 *   <li>Gradle config-cache + parallel + caching flags are on.</li>
 *   <li>The CI matrix covers all three desktop OSes for BOTH the mod
 *       and the launcher, with Go module caching.</li>
 *   <li>The launcher size budget (25MB, -s -w) is enforced in CI and
 *       in the release build script.</li>
 *   <li>lint.sh + install-hooks.sh exist and are skip-tolerant.</li>
 * </ul>
 */
class PrismBuildHygieneTest {

    @Test
    void gradlePerformanceFlagsAreEnabled() throws Exception {
        String props = Files.readString(Path.of("gradle.properties"));
        assertTrue(props.contains("org.gradle.configuration-cache=true"),
            "configuration cache must be enabled (PRISM target: cold <12s)");
        assertTrue(props.contains("org.gradle.parallel=true"),
            "parallel execution must be enabled");
        assertTrue(props.contains("org.gradle.caching=true"),
            "build caching must be enabled");
    }

    @Test
    void ciMatrixCoversThreeOsesForBothArtifacts() throws Exception {
        String ci = Files.readString(Path.of(".github/workflows/build.yml"));
        for (String os : new String[]{"ubuntu-latest", "macos-latest", "windows-latest"}) {
            assertTrue(ci.contains(os), "CI matrix must include " + os);
        }
        // Both the mod job and a dedicated launcher job exist, both on
        // the same 3-OS matrix.
        assertTrue(ci.contains("jobs:"), "has jobs");
        assertTrue(ci.contains("  build:"), "the mod build job exists");
        assertTrue(ci.contains("  launcher:"), "a dedicated launcher job exists");
        assertTrue(ci.contains("actions/setup-go@v5"), "launcher job uses setup-go");
        assertTrue(ci.contains("cache-dependency-path: launcher/go.sum"),
            "Go module cache keyed on go.sum");
        assertTrue(ci.contains("go test ./..."), "launcher job runs the Go tests");
    }

    @Test
    void launcherSizeBudgetIsEnforced() throws Exception {
        String ci = Files.readString(Path.of(".github/workflows/build.yml"));
        assertTrue(ci.contains("25 * 1024 * 1024"),
            "CI must enforce the 25MB launcher size budget");
        assertTrue(ci.contains("-ldflags=\"-s -w\""),
            "CI must build with stripped symbols");
        String build = Files.readString(Path.of("scripts/build-launcher.sh"));
        assertTrue(build.contains("-trimpath"), "release build strips local paths");
        assertTrue(build.contains("-s -w"), "release build strips symtab + DWARF");
        assertTrue(build.contains("25 * 1024 * 1024"), "release script enforces the budget");
    }

    @Test
    void lintAndHookScriptsExist() throws Exception {
        String lint = Files.readString(Path.of("scripts/lint.sh"));
        assertTrue(lint.contains("check -x test"), "lint runs gradle check without tests (fast)");
        assertTrue(lint.contains("go vet"), "lint vets the launcher");
        String install = Files.readString(Path.of("scripts/install-hooks.sh"));
        assertTrue(install.contains("pre-commit"), "installs the pre-commit hook");
        assertTrue(install.contains("lint.sh"), "the hook delegates to lint.sh");
        assertTrue(install.contains(".bak"), "an existing hook is backed up, not clobbered");
    }
}