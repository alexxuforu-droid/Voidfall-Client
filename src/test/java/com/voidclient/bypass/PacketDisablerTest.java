package com.voidclient.bypass;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PacketDisablerTest {
    @Test void disabledPassthrough() {
        var d = PacketDisabler.get();
        d.setEnabled(false);
        d.reset();
        assertFalse(d.isEnabled());
        assertFalse(d.shouldSuppress(new Object()));
        // KeepAlive / PlayerMove not tested without constructing packets (requires Minecraft jars) — covered via isEnabled guard
    }

    @Test void enableSuppressCounts() {
        var d = PacketDisabler.get();
        d.setEnabled(true);
        d.reset();
        long before = d.suppressed();
        // generic non-matching packet should not suppress even when enabled
        assertFalse(d.shouldSuppress("hello"));
        assertEquals(before, d.suppressed(), "non-matching packet must not increment suppressed");
        d.setEnabled(false);
        d.reset();
    }

    @Test void flushAndResetDoesNotCrashWithoutNetworkHandler() {
        var d = PacketDisabler.get();
        d.setEnabled(true);
        d.reset();
        // MinecraftClient.getInstance().getNetworkHandler() likely null in unit test — should not throw
        assertDoesNotThrow(d::flush);
        assertDoesNotThrow(d::tick);
        d.setEnabled(false);
    }

    @Test void suppressedAndFlushedCountersExist() {
        var d = PacketDisabler.get();
        d.setEnabled(false);
        assertTrue(d.suppressed() >= 0);
        assertTrue(d.flushed() >= 0);
    }
}
