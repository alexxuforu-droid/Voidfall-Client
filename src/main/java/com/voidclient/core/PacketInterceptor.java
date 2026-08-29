package com.voidclient.core;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * Phase 0.2 — Packet Manipulation Layer
 * Injects into ClientPlayNetworkHandler.sendPacket() to modify/cancel/inject any C2S packet.
 * Thread-safe queue for async packet processing.
 */
public final class PacketInterceptor {

    private static PacketInterceptor instance;
    private final ConcurrentLinkedQueue<Packet<?>> outgoingQueue = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Packet<?>> incomingQueue = new ConcurrentLinkedQueue<>();
    private Predicate<Packet<?>> outgoingFilter = p -> true;
    private Predicate<Packet<?>> incomingFilter = p -> true;
    private boolean enabled = true;

    private PacketInterceptor() {}

    public static PacketInterceptor getInstance() {
        if (instance == null) instance = new PacketInterceptor();
        return instance;
    }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isEnabled() { return enabled; }

    public void setOutgoingFilter(Predicate<Packet<?>> filter) { this.outgoingFilter = filter; }
    public void setIncomingFilter(Predicate<Packet<?>> filter) { this.incomingFilter = filter; }

    /**
     * Called from mixin on ClientPlayNetworkHandler.sendPacket()
     * Return true to suppress the packet, false to send normally.
     */
    public boolean onSendPacket(Packet<?> packet) {
        if (!enabled) return false;
        if (outgoingFilter.test(packet)) {
            outgoingQueue.offer(packet);
            return true;
        }
        return false;
    }

    /**
     * Called from mixin on ClientPlayNetworkHandler.onPacketReceived()
     * Return true to suppress the packet.
     */
    public boolean onReceivePacket(Packet<?> packet) {
        if (!enabled) return false;
        if (incomingFilter.test(packet)) {
            incomingQueue.offer(packet);
            return true;
        }
        return false;
    }

    /** Flush queued outgoing packets (call from main thread) */
    public void flushOutgoing() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getNetworkHandler() == null) return;
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        Packet<?> packet;
        while ((packet = outgoingQueue.poll()) != null) {
            try {
                handler.sendPacket(packet);
            } catch (Exception e) {
                VoidClientMod.LOGGER.warn("Failed to send queued packet: " + packet, e);
            }
        }
    }

    /** Flush queued incoming packets (call from main thread) */
    public void flushIncoming() {
        // Incoming packets are handled by the mixin directly
        incomingQueue.clear();
    }

    /** Inject a custom packet directly (bypass queue) */
    public void injectOutgoing(Packet<?> packet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    /** Clear all queues */
    public void clear() {
        outgoingQueue.clear();
        incomingQueue.clear();
    }

    // Convenience methods for common packet types

    public void suppressKeepAlive() {
        setOutgoingFilter(p -> p instanceof KeepAliveC2SPacket);
    }

    public void suppressPlayerMove() {
        setOutgoingFilter(p -> p instanceof PlayerMoveC2SPacket);
    }

    public void suppressAllOutgoing() {
        setOutgoingFilter(p -> true);
    }

    public void allowAllOutgoing() {
        setOutgoingFilter(p -> false);
    }

    public void suppressIncoming(Predicate<Packet<?>> filter) {
        setIncomingFilter(filter);
    }

    public int getOutgoingQueueSize() { return outgoingQueue.size(); }
    public int getIncomingQueueSize() { return incomingQueue.size(); }
}