package com.voidclient.bypass;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProtocolSpooferTest {
    @Test void vanillaBrandWhenDisabledIsPassthrough() {
        var s = ProtocolSpoofer.get();
        s.setEnabled(false);
        assertEquals("fabric", s.spoofBrand("fabric"));
        assertNull(s.onBrandQuery());
        assertFalse(s.shouldBlockPayload("fabric:registry/sync"));
    }

    @Test void vanillaBrandWhenEnabledSpoofsFabric() {
        var s = ProtocolSpoofer.get();
        s.setEnabled(true);
        s.setBrand("vanilla");
        assertEquals("vanilla", s.spoofBrand("fabric"));
        assertEquals("vanilla", s.spoofBrand("quilt:hello"));
        assertEquals("vanilla", s.spoofBrand("VoidClient 4.0"));
        assertEquals("vanilla", s.onBrandQuery());
        assertTrue(s.shouldBlockPayload("fabric:play"));
        assertTrue(s.shouldBlockPayload("voidclient:data"));
        assertFalse(s.shouldBlockPayload("minecraft:brand"));
        assertFalse(s.shouldBlockPayload(null));
        s.setEnabled(false);
    }

    @Test void customBrandOverrides() {
        var s = ProtocolSpoofer.get();
        s.setEnabled(true);
        s.setBrand("vanilla-custom");
        assertEquals("vanilla-custom", s.getBrand());
        s.setBrand("vanilla");
        s.setEnabled(false);
        assertEquals("vanilla", s.getBrand());
    }

    @Test void blockPayloadCaseInsensitive() {
        var s = ProtocolSpoofer.get();
        s.setEnabled(true);
        assertTrue(s.shouldBlockPayload("Fabric:hello"));
        assertTrue(s.shouldBlockPayload("VOidFALL:data"));
        s.setEnabled(false);
    }
}
