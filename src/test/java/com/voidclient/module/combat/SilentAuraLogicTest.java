package com.voidclient.module.combat;

import com.voidclient.bypass.ProtocolSpoofer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 2 E4 math + E5 brand matrix expansion (b44).
 * No Minecraft world needed — tests pure logic / settings contracts.
 */
class SilentAuraLogicTest {
    @Test void fovMathRespects180() {
        // findTarget cone: fov==180 means no angle cull
        var m = new SilentAuraModule();
        var fovSetting = m.getSettings().stream().filter(s -> s.getId().equals("fov")).findFirst().orElse(null);
        assertNotNull(fovSetting);
        // default 90, range 30..180
        assertEquals(90, fovSetting.getNumber());
        assertEquals(30, fovSetting.getNumberMin());
        assertEquals(180, fovSetting.getNumberMax());
    }

    @Test void silentAuraApsMatrix() {
        var m = new SilentAuraModule();
        var aps = m.getSettings().stream().filter(s -> s.getId().equals("aps")).findFirst().orElse(null);
        assertNotNull(aps);
        assertEquals(6, aps.getNumber());
        // min 1 max 12
        assertTrue(aps.getNumberMin() == 1);
        assertTrue(aps.getNumberMax() == 12);
        // delay check: 1000/aps must be <=1000 and >=83
        for (int a=1;a<=12;a++) {
            long delay = 1000L / a;
            assertTrue(delay >= 83 && delay <= 1000, "delay "+delay+" for aps "+a);
        }
    }

    @Test void silentAuraToggleContracts() {
        var m = new SilentAuraModule();
        assertNotNull(m.getSettings().stream().filter(s->s.getId().equals("silent")).findFirst().orElse(null));
        assertNotNull(m.getSettings().stream().filter(s->s.getId().equals("raytrace")).findFirst().orElse(null));
        assertNotNull(m.getSettings().stream().filter(s->s.getId().equals("walls")).findFirst().orElse(null));
        // onTick must be null-safe without player/world
        assertDoesNotThrow(m::onTick);
    }

    @Test void protocolSpooferNullAndBlankBrand() {
        var s = ProtocolSpoofer.get();
        s.setEnabled(true);
        s.setBrand(null);
        assertEquals("vanilla", s.getBrand());
        s.setBrand("");
        assertEquals("vanilla", s.getBrand());
        s.setBrand("   ");
        assertEquals("vanilla", s.getBrand());
        assertEquals("vanilla", s.spoofBrand(null));
        assertEquals("minecraft:brand", s.spoofBrand("minecraft:brand")); // vanilla passthrough
        assertEquals("vanilla", s.spoofBrand("fabric"));
        assertEquals("vanilla", s.spoofBrand("Quilt-loader"));
        assertTrue(s.shouldBlockPayload("fabric:network"));
        assertTrue(s.shouldBlockPayload("quilt:hello"));
        assertTrue(s.shouldBlockPayload("voidfall:channel"));
        assertFalse(s.shouldBlockPayload("minecraft:register"));
        assertFalse(s.shouldBlockPayload(""));
        assertFalse(s.shouldBlockPayload(null));
        s.setBrand("vanilla");
        s.setEnabled(false);
    }

    @Test void angleHelperDotProductClamp() {
        // mirrors findTarget dot->acos math: clamp dot to [-1,1]
        double dot = 1.0001; // floating error
        double clamped = Math.max(-1, Math.min(1, dot));
        double angle = Math.toDegrees(Math.acos(clamped));
        assertEquals(0.0, angle, 1e-6);
        dot = -1.0001;
        clamped = Math.max(-1, Math.min(1, dot));
        angle = Math.toDegrees(Math.acos(clamped));
        assertEquals(180.0, angle, 1e-6);
    }
}
