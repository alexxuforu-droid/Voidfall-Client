package com.voidclient.visual.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenderBudgetTest {
    @Test void capsAreFinite() {
        assertEquals(220, RenderBudget.MAX_LIVE);
        assertEquals(512, RenderBudget.MAX_MOTION);
        assertEquals(1.5f, RenderBudget.HUD_BUDGET_MS, 0.001f);
        assertEquals(0.8f, RenderBudget.BACKDROP_BUDGET_MS, 0.001f);
        assertEquals(3.0f, RenderBudget.MENU_BUDGET_MS, 0.001f);
    }

    @Test void capClamps() {
        assertEquals(10, RenderBudget.cap(10, 220));
        assertEquals(220, RenderBudget.cap(999, 220));
        assertEquals(0, RenderBudget.cap(0, 220));
    }

    @Test void scratchIsPooled() {
        float[] a = RenderBudget.scratch();
        float[] b = RenderBudget.scratch();
        assertSame(a, b);
        assertEquals(64, a.length);
        double[] d = RenderBudget.distScratch();
        assertEquals(16, d.length);
    }

    @Test void measureRecordsMs() {
        RenderBudget.measure(() -> {
            // tiny work
            int x = 0;
            for (int i = 0; i < 1000; i++) x += i;
        });
        assertTrue(RenderBudget.lastMs() >= 0, "lastMs non-negative");
    }

    @Test void recordHudMsCountsOverBudget() {
        int before = RenderBudget.hudOverCount();
        RenderBudget.recordHudMs(0.5f);
        assertFalse(RenderBudget.hudOverBudget());
        RenderBudget.recordHudMs(2.0f);
        assertTrue(RenderBudget.hudOverBudget());
        assertTrue(RenderBudget.hudOverCount() > before);
        // reset for isolation
        RenderBudget.recordHudMs(0.1f);
    }

    @Test void recordBackdropMsCountsOverBudget() {
        RenderBudget.recordBackdropMs(0.1f);
        assertFalse(RenderBudget.backdropOverBudget());
        RenderBudget.recordBackdropMs(1.0f);
        assertTrue(RenderBudget.backdropOverBudget());
        RenderBudget.recordBackdropMs(0.1f);
    }

    @Test void shouldCullDistance() {
        // null camera never culls
        assertFalse(RenderBudget.shouldCull(null, 0, 0, 0, 100));
    }

    @Test void frustumCullIsStub() {
        assertFalse(RenderBudget.frustumCull(null, null));
    }
}
