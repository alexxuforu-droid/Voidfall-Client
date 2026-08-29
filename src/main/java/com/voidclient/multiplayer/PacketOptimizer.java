package com.voidclient.multiplayer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

import java.util.ArrayDeque;
import java.util.Queue;

public class PacketOptimizer {

    private static PacketOptimizer instance;
    private boolean enabled = true;
    private boolean bundleMoves = true;
    private boolean compressLooks = true;
    private final Queue<PlayerMoveC2SPacket> moveQueue = new ArrayDeque<>();
    private PlayerMoveC2SPacket lastMovePacket = null;

    private PacketOptimizer() {}

    public static PacketOptimizer getInstance() {
        if (instance == null) instance = new PacketOptimizer();
        return instance;
    }

    public void onPacketSend(PlayerMoveC2SPacket packet) {
        if (!enabled) return;
        if (packet == null) return;

        if (bundleMoves && (packet instanceof PlayerMoveC2SPacket.PositionAndOnGround
                || packet instanceof PlayerMoveC2SPacket.LookAndOnGround)) {
            // Bundle movement packets
            if (shouldBundle(packet)) {
                moveQueue.add(packet);
                return; // Don't send immediately, queue for bundling
            }
        }

        if (compressLooks && packet instanceof PlayerMoveC2SPacket.LookAndOnGround) {
            // Skip duplicate look packets
            if (isDuplicateLook(packet)) {
                return;
            }
            lastMovePacket = packet;
        }
    }

    private boolean shouldBundle(PlayerMoveC2SPacket packet) {
        // Simple bundling: if queue has packets, keep bundling up to 3
        return moveQueue.size() < 3;
    }

    private boolean isDuplicateLook(PlayerMoveC2SPacket packet) {
        if (lastMovePacket == null) return false;
        // getYaw(float) and getPitch(float) take a default value in 1.21.1
        return packet.getYaw(0) == lastMovePacket.getYaw(0)
                && packet.getPitch(0) == lastMovePacket.getPitch(0);
    }

    public void flush() {
        // Called to send queued packets - in real implementation would send via NetworkHandler
        moveQueue.clear();
    }

    public void setEnabled(boolean e) { enabled = e; }
    public void setBundleMoves(boolean b) { bundleMoves = b; }
    public void setCompressLooks(boolean c) { compressLooks = c; }
    public boolean isEnabled() { return enabled; }
    public int getQueuedPackets() { return moveQueue.size(); }
}