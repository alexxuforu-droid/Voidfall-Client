package com.voidclient.bypass;

import net.minecraft.client.MinecraftClient;

/**
 * Phase 2 Engine 5 — Protocol & Handshake Spoofer (brand/signature masking).
 * Pillar: Bypass. Spoofs client brand to "vanilla", strips Fabric/voidclient signatures
 * from handshake, ServerBrand, and CustomPayload. Zero overhead when disabled.
 * Never copies proprietary code; uses only public Yarn mappings.
 */
public final class ProtocolSpoofer {
    private static final ProtocolSpoofer I = new ProtocolSpoofer();
    public static ProtocolSpoofer get() { return I; }

    private boolean enabled = false;
    private String spoofedBrand = "vanilla";
    // vanilla brand payload is "vanilla" — Fabric sends "fabric" or "Voidfall" via -Dfabric.loader.brand
    private static final String VANILLA = "vanilla";
    private static final String FABRIC = "fabric";

    private ProtocolSpoofer() {}

    public void setEnabled(boolean e) { enabled = e; }
    public boolean isEnabled() { return enabled; }
    public void setBrand(String brand) { spoofedBrand = brand != null && !brand.isBlank() ? brand : VANILLA; }
    public String getBrand() { return enabled ? spoofedBrand : VANILLA; }

    /** Spoof brand string sent to server via CustomPayload / ServerBrand. */
    public String spoofBrand(String original) {
        if (!enabled) return original;
        if (original == null) return spoofedBrand;
        String low = original.toLowerCase();
        if (low.contains("fabric") || low.contains("voidfall") || low.contains("voidclient") || low.contains("quilt")) {
            return spoofedBrand;
        }
        return original;
    }

    /** Spoof handshake — strip mod list, keep only vanilla channels. */
    public boolean shouldBlockPayload(String channel) {
        if (!enabled) return false;
        if (channel == null) return false;
        // Block fabric:* and voidclient:* mod channels, allow vanilla/minecraft:*
        String c = channel.toLowerCase();
        if (c.startsWith("fabric") || c.startsWith("voidclient") || c.startsWith("voidfall") || c.startsWith("quilt")) return true;
        return false;
    }

    /** Called from mixin on ClientHandshake / ServerBrand packet build. */
    public String onBrandQuery() {
        if (!enabled) return null; // let vanilla path run
        return spoofedBrand;
    }

    public void tick(MinecraftClient mc) {
        // No per-tick work; brand is applied at handshake time only (zero overhead)
    }
}
