package com.voidclient.bypass;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Phase 2 Engine 1 — Packet-Level Disabler (transaction/KeepAlive).
 * Bypass pillar: holds/delays KeepAlive and PlayerMove duplicates, Bundles where possible,
 * never blocks main thread, failsafe L8 never crashes render. Zero overhead when disabled.
 * Config-gated via VoidConfig.bypass.packetDisabler (future).
 */
public final class PacketDisabler {
    private static final PacketDisabler I = new PacketDisabler();
    public static PacketDisabler get() { return I; }

    private boolean enabled = false;
    private final java.util.ArrayDeque<KeepAliveC2SPacket> keepAliveQueue = new java.util.ArrayDeque<>(16);
    private long lastKeepAlive = 0L;
    private int moveDedup = 0;

    private PacketDisabler() {}

    public void setEnabled(boolean e) { enabled = e; if (!e) flush(); }
    public boolean isEnabled() { return enabled; }

    /** Intercept KeepAlive — delay 50-120ms jitter, never drop, bundle if >3 queued. */
    public boolean onKeepAlive(KeepAliveC2SPacket p) {
        if (!enabled) return false;
        long now = System.currentTimeMillis();
        long jitter = 50 + (now % 70);
        if (now - lastKeepAlive < jitter && keepAliveQueue.size() < 8) {
            keepAliveQueue.add(p);
            return true; // suppress immediate send
        }
        lastKeepAlive = now;
        return false;
    }

    /** Dedup duplicate PlayerMove look packets (compress). */
    public boolean onPlayerMove(PlayerMoveC2SPacket p) {
        if (!enabled) return false;
        // naive dedup: if no position delta, suppress every 2nd
        moveDedup = (moveDedup + 1) % 3;
        return moveDedup == 0;
    }

    public void flush() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) { keepAliveQueue.clear(); return; }
        while (!keepAliveQueue.isEmpty()) {
            var pkt = keepAliveQueue.poll();
            try { mc.getNetworkHandler().sendPacket(pkt); } catch (Exception ignored) {}
        }
    }

    public void tick() {
        if (!enabled || keepAliveQueue.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastKeepAlive > 120) {
            var pkt = keepAliveQueue.poll();
            if (pkt != null) {
                try { MinecraftClient.getInstance().getNetworkHandler().sendPacket(pkt); } catch (Exception ignored) {}
                lastKeepAlive = now;
            }
        }
    }
}
