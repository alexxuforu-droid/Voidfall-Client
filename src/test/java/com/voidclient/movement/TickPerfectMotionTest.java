package com.voidclient.movement;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TickPerfectMotionTest {
    @Test void enableAndReset() {
        var m = TickPerfectMotion.get();
        m.setEnabled(false);
        m.reset();
        assertFalse(m.isEnabled());
        assertEquals(0, m.rubberbands());
        m.setEnabled(true);
        assertTrue(m.isEnabled());
        m.setEnabled(false);
        assertFalse(m.isEnabled());
        m.reset();
    }

    @Test void didCorrectInitiallyFalse() {
        var m = TickPerfectMotion.get();
        m.reset();
        assertFalse(m.didCorrect());
        // after reset rubberbands == 0
        assertEquals(0, m.rubberbands());
    }

    @Test void tickWithoutPlayerIsNoOp() {
        var m = TickPerfectMotion.get();
        m.setEnabled(true);
        // MinecraftClient.getInstance() exists but player is null in unit env — must not throw
        assertDoesNotThrow(() -> m.tick(net.minecraft.client.MinecraftClient.getInstance()));
        m.setEnabled(false);
        m.reset();
    }

    @Test void onServerPosRequiresEnable() {
        var m = TickPerfectMotion.get();
        m.reset();
        m.setEnabled(false);
        assertDoesNotThrow(() -> m.onServerPos(net.minecraft.util.math.Vec3d.ZERO));
        m.setEnabled(true);
        assertDoesNotThrow(() -> m.onServerPos(new net.minecraft.util.math.Vec3d(1,2,3)));
        m.setEnabled(false);
        m.reset();
    }
}
