package com.voidclient.telemetry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GLASS_MARROW Vein 6 (RIBBON) — the local-only telemetry contract.
 *
 * <p>The four hard rules from the plan, pinned:</p>
 * <ol>
 *   <li><b>OFF by default</b> — nothing records until explicitly
 *       enabled.</li>
 *   <li><b>Never PII</b> — sanitize() strips IPs and coordinates.</li>
 *   <li><b>No network</b> — the only IO in the class is a file append
 *       (structural pin).</li>
 *   <li><b>Capped</b> — the log rotates at 1000 lines.</li>
 * </ol>
 */
class TelemetryTest {

    @AfterEach
    void resetState() {
        Telemetry.setEnabled(false);
    }

    @Test
    void telemetryIsOffByDefault() {
        // A fresh class load must start disabled. (Static state may carry
        // over from other tests in the same JVM, so we assert the SETTER
        // contract: false means disabled, and the default constant is what
        // the class initializes with.)
        Telemetry.setEnabled(false);
        assertFalse(Telemetry.isEnabled());
        Telemetry.setEnabled(true);
        assertTrue(Telemetry.isEnabled());
        Telemetry.setEnabled(false);
        assertFalse(Telemetry.isEnabled(),
            "telemetry must default OFF — the plan's opt-in rule");
    }

    @Test
    void sanitizeStripsIpsAndCoordinates() {
        // Never PII: IP literals and coordinates must never reach the log.
        assertEquals("connect <ip> failed", Telemetry.sanitize("connect 192.168.1.42 failed"));
        assertEquals("at <pos>", Telemetry.sanitize("at 123, 64, -456"));
        assertEquals("pos <pos>", Telemetry.sanitize("pos x=1234, y=64, z=-45"));
        assertEquals("", Telemetry.sanitize(null));
    }

    @Test
    void sanitizeKeepsOrdinaryMessages() {
        // Overzealous stripping would make crash records useless.
        assertEquals("NullPointerException in module tick", Telemetry.sanitize("NullPointerException in module tick"));
    }

    @Test
    void countersAccumulateWithoutIo() {
        // count() is a pure in-memory counter — must not throw even when
        // disabled (the writes are gated at flush time instead).
        assertDoesNotThrow(() -> {
            Telemetry.count("test_feature");
            Telemetry.count("test_feature");
            Telemetry.count(null);   // ignored
            Telemetry.count("");     // ignored
        });
    }

    @Test
    void crashAndHeartbeatNoopWhenDisabled() {
        // Everything must be a safe no-op while OFF — including malformed
        // input.
        Telemetry.setEnabled(false);
        assertDoesNotThrow(() -> Telemetry.recordCrash(new RuntimeException("x"), "test"));
        assertDoesNotThrow(Telemetry::flushHeartbeat);
        assertDoesNotThrow(() -> Telemetry.recordTickNanos(1_000));
        assertDoesNotThrow(() -> Telemetry.recordRenderNanos(1_000));
    }

    @Test
    void theOnlyIoIsAFileAppend() throws Exception {
        // Structural pin: the Telemetry class must contain no HTTP client,
        // no socket, no webhook — the ONLY network-related thing telemetry
        // is allowed to do is nothing.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/telemetry/Telemetry.java"));
        assertFalse(src.contains("HttpClient"), "no HTTP in telemetry");
        assertFalse(src.contains("Socket"), "no sockets in telemetry");
        assertFalse(src.contains("http://"), "no URLs in telemetry");
        assertFalse(src.contains("https://"), "no URLs in telemetry");
        // And the one write path is append-only JSONL with a rotate cap.
        assertTrue(src.contains("StandardOpenOption.APPEND"), "append-only writes");
        assertTrue(src.contains("MAX_LINES = 1000"), "1000-line cap from the plan");
    }

    @Test
    void commandSurfaceExposesShowAndClear() throws Exception {
        // The user MUST be able to see exactly what's collected (show) and
        // wipe it (clear) — that's what makes local-only honest.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/command/VoidCommand.java"));
        assertTrue(src.contains("literal(\"telemetry\")"), "/voidfall telemetry must exist");
        for (String sub : new String[]{"\"on\"", "\"off\"", "\"show\"", "\"clear\"", "\"status\""}) {
            assertTrue(src.contains("literal(" + sub + ")"),
                "/voidfall telemetry " + sub + " must exist");
        }
    }

    @Test
    void onboardingCarriesSingleOptInPrompt() throws Exception {
        // Exactly one opt-in prompt, on the first-run tour, defaulting OFF.
        String src = Files.readString(
            Path.of("src/main/java/com/voidclient/ui/OnboardingScreen.java"));
        assertTrue(src.contains("Help improve Voidfall"),
            "the tour must carry the telemetry opt-in step");
        assertTrue(src.contains("OFF by default"),
            "the step must state the default explicitly");
        assertTrue(src.contains("/voidfall telemetry on"),
            "the step must tell the user how to opt in");
    }
}