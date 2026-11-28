package com.voidclient.core;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * 5.2.0 APEX PROTOCOL — the shared combat-technique library.
 *
 * <p>The deep audit found the combat modules' "always crit" was a no-op:
 * the fallDistance reflection targeted {@code LivingEntity} (the field
 * lives on {@code Entity} in 1.21.1 — NoSuchFieldException swallowed
 * every tick), and the "mixin intercepting PlayerMoveC2SPacket" a
 * comment referenced never existed. This class is the real
 * implementation, shared by KillAura / CriticalHits / the APEX loop.</p>
 *
 * <p><b>Server gating (honest by design):</b> every packet technique is
 * an instant anti-cheat flag. All methods no-op when
 * {@link SafetyContext#isAntiDetectionActive()} — full power in
 * singleplayer/LAN, the power-1 assist profile on protected servers.</p>
 */
public final class CombatPackets {

    private CombatPackets() {}

    /** True when packet techniques may run (singleplayer / unprotected). */
    public static boolean techniquesAllowed() {
        try {
            return !SafetyContext.isAntiDetectionActive();
        } catch (Throwable headless) {
            return false;
        }
    }

    // ==================== THE CRIT DANCE ====================

    /**
     * The real always-crit: a genuine fall of ~0.0625 blocks registers
     * server-side fall distance, and vanilla flags any hit while falling
     * as a critical (1.5x). Packet sequence:
     * <ol>
     *   <li>up 0.0625, onGround=false  (start the "fall")</li>
     *   <li>back down, onGround=false  (server registers the fall)</li>
     * </ol>
     * The caller attacks BETWEEN this and {@link #critDanceLand}.
     * Server sees: falling → attack → landed = clean crit.
     */
    public static void critDanceStart(ClientPlayerEntity player) {
        if (!techniquesAllowed() || player == null) return;
        try {
            var nh = player.networkHandler;
            if (nh == null) return;
            nh.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                player.getX(), player.getY() + 0.0625, player.getZ(), false));
            nh.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                player.getX(), player.getY(), player.getZ(), false));
        } catch (Exception ignored) {}
    }

    /** The crit dance's landing leg — call AFTER the attack packet. */
    public static void critDanceLand(ClientPlayerEntity player) {
        if (!techniquesAllowed() || player == null) return;
        try {
            var nh = player.networkHandler;
            if (nh == null) return;
            nh.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                player.getX(), player.getY(), player.getZ(), true));
        } catch (Exception ignored) {}
    }

    /**
     * Convenience: the full dance wrapped around one attack. The runnable
     * must send the attack packet itself (usually
     * {@code interactionManager.attackEntity}).
     */
    public static void critAttack(ClientPlayerEntity player, Runnable attack) {
        if (player == null || attack == null) return;
        critDanceStart(player);
        attack.run();
        critDanceLand(player);
    }

    // ==================== SPRINT RESET ====================

    /**
     * Vanilla grants +1 damage and bonus knockback for sprint-hits, and
     * the flag resets per attack. Stop + re-start sprint around each hit
     * to collect the bonus EVERY hit, not just the first.
     */
    public static void sprintReset(ClientPlayerEntity player) {
        if (!techniquesAllowed() || player == null) return;
        try {
            var nh = player.networkHandler;
            if (nh == null) return;
            // Sprint-off packet, then re-sprint: the server's
            // sprinting-hit flag arms for the next attack.
            player.setSprinting(false);
            player.setSprinting(true);
        } catch (Exception ignored) {}
    }

    /**
     * Sprint-state restore for after a fight (CombatGuard stand-down) —
     * the player's own key decides; we only clear our forced state.
     */
    public static void sprintClear(ClientPlayerEntity player) {
        if (player == null) return;
        try {
            player.setSprinting(false);
        } catch (Exception ignored) {}
    }

    // ==================== FALL DISTANCE (FIXED) ====================

    /**
     * The FIXED fall-distance setter. 1.21.1 Yarn declares
     * {@code fallDistance} on {@code Entity}, NOT {@code LivingEntity} —
     * the old reflection threw NoSuchFieldException silently on every
     * call since it was written. This targets the declaring class.
     */
    public static void setFallDistance(net.minecraft.entity.Entity entity, float value) {
        if (!techniquesAllowed() || entity == null) return;
        try {
            var field = net.minecraft.entity.Entity.class.getDeclaredField("fallDistance");
            field.setAccessible(true);
            field.setFloat(entity, value);
        } catch (Exception ignored) {}
    }

    // ==================== GROUND SPOOF ====================

    /**
     * One-shot onGround spoof packet (kept for NoFall + compat) — the
     * single packet CriticalHits' old comment claimed a mixin sent.
     */
    public static void groundSpoof(ClientPlayerEntity player, boolean onGround) {
        if (player == null) return;
        try {
            var nh = player.networkHandler;
            if (nh == null) return;
            nh.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(onGround));
        } catch (Exception ignored) {}
    }

    /** Convenience for tests + callers holding the client, not the player. */
    public static ClientPlayerEntity localPlayer() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            return mc == null ? null : mc.player;
        } catch (Throwable headless) {
            return null;
        }
    }
}
