package com.voidclient.feature.whispernet;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BLACK_MILK Feature 11 (WHISPER NET) — the LAN-chat contract. Pure
 * logic (LAN heuristics, sanitizer, rate limiter) fully exercised; the
 * network-safety rules pinned structurally.
 */
class WhisperNetTest {

    @Test
    void lanHeuristic() {
        assertTrue(WhisperNet.isLanAddress("localhost"));
        assertTrue(WhisperNet.isLanAddress("127.0.0.1"));
        assertTrue(WhisperNet.isLanAddress("192.168.1.20"));
        assertTrue(WhisperNet.isLanAddress("10.0.0.5"));
        assertTrue(WhisperNet.isLanAddress("172.16.3.1"));
        assertTrue(WhisperNet.isLanAddress("172.31.255.255"));
        assertTrue(WhisperNet.isLanAddress("jens-pc"), "bare hostnames are LAN-style");
        assertTrue(WhisperNet.isLanAddress(null));
        assertFalse(WhisperNet.isLanAddress("play.hypixel.net"));
        assertFalse(WhisperNet.isLanAddress("172.32.0.1"), "outside the private range");
        assertFalse(WhisperNet.isLanAddress("8.8.8.8"));
    }

    @Test
    void sanitizerStripsFormattingAndControlChars() {
        assertEquals("hello", WhisperNet.sanitize("\u00a7chello"));
        assertEquals("ab c", WhisperNet.sanitize("a\u0000b c\u0007"));
        assertEquals("", WhisperNet.sanitize(null));
        assertEquals("", WhisperNet.sanitize("   "));
    }

    @Test
    void rateLimitFivePerSecondThenMuteStrikes() {
        String id = "test-peer";
        for (int i = 0; i < WhisperNet.MSG_PER_SEC; i++) {
            assertFalse(WhisperNet.rateLimited(id, System.currentTimeMillis()),
                "the first 5 within a second pass");
        }
        assertTrue(WhisperNet.rateLimited(id, System.currentTimeMillis()),
            "the 6th within the same second is dropped");
    }

    @Test
    void rateWindowResetsAfterASecond() throws Exception {
        String id = "reset-peer";
        long old = System.currentTimeMillis() - 1100;
        // Prime the window as expired.
        for (int i = 0; i < WhisperNet.MSG_PER_SEC + 2; i++) {
            WhisperNet.rateLimited(id, old);
        }
        assertFalse(WhisperNet.rateLimited(id, System.currentTimeMillis()),
            "a new window admits again");
    }

    @Test
    void ttlAndGroupPinned() {
        assertEquals(1, WhisperNet.TTL, "TTL=1 — packets never leave the subnet");
        assertEquals("239.255.42.42", WhisperNet.GROUP, "the plan's group");
        assertEquals(4242, WhisperNet.PORT, "the plan's port");
    }

    @Test
    void defaultOffAndNeverOnPublicServers() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/whispernet/WhisperNet.java"));
        // Default OFF is the class invariant (enabled starts false).
        assertFalse(WhisperNet.isEnabled(), "never enabled in a unit-test JVM");
        // And the public-server hard-lock:
        assertTrue(src.contains("isInSingleplayer()"), "the join context is checked");
        assertTrue(src.contains("isLanAddress(mc.getCurrentServerEntry().address)"),
            "the net stack refuses to start for public server addresses");
        // The warning gate exists:
        assertTrue(src.contains("WARN: Whisper Net sends your chat name"),
            "the first-enable warning per the plan's risk note");
    }

    @Test
    void sendChatGuards() {
        // Off by default -> refuses cleanly.
        String err = WhisperNet.sendChat("hello?");
        assertNotNull(err, "sending while off must refuse");
        assertTrue(err.contains("off"));
        // Never throws on formatting-only or empty payloads.
        assertDoesNotThrow(() -> WhisperNet.sendChat("\u00a7c  "));
    }

    @Test
    void commandSurface() throws Exception {
        String cmd = Files.readString(Path.of(
            "src/main/java/com/voidclient/command/VoidCommand.java"));
        int at = cmd.indexOf("literal(\"net\")");
        assertTrue(at >= 0, "/voidfall net exists");
        String window = cmd.substring(at, Math.min(cmd.length(), at + 2200));
        assertTrue(window.contains("literal(\"on\")"));
        assertTrue(window.contains("literal(\"off\")"));
        assertTrue(window.contains("literal(\"send\")"));
        assertTrue(window.contains("setEnabled(true, false)"), "on honors the warning gate");
    }

    @Test
    void packetHandlingDefensive() throws Exception {
        String src = Files.readString(Path.of(
            "src/main/java/com/voidclient/feature/whispernet/WhisperNet.java"));
        assertTrue(src.contains("512"), "512-byte packet cap");
        assertTrue(src.contains("catch (Throwable ignored)"),
            "a bad packet never kills the listener");
        assertTrue(src.contains("id.equals(selfId)"), "own loopback packets are ignored");
    }
}