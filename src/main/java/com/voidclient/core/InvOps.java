package com.voidclient.core;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * 7.0.0 EVENT HORIZON — server-authoritative inventory operations (S5).
 *
 * <p>The audit found every auto-swap in the mod writes client-side
 * state only: {@code inventory.setStack}, {@code equipStack}, silent
 * {@code selectedSlot} changes. On any multiplayer server the server
 * never sees the swap — the totem doesn't exist in your offhand, the
 * food never gets eaten, the elytra never equips.</p>
 *
 * <p>Every mutation here goes through
 * {@code ClientPlayerInteractionManager.clickSlot} — the same packet a
 * real inventory click sends — so the server applies, validates, and
 * syncs it. Singleplayer behaves identically, so there is ONE path
 * everywhere. The player's own screen handler (syncId 0) is used;
 * the player screen handler's slot layout is stable: hotbar 36-44,
 * main 9-35, armor 5-8, offhand 45.</p>
 */
public final class InvOps {

    private InvOps() {}

    /** Player screen-handler syncId (the player inventory's own handler). */
    private static final int PLAYER_SYNC_ID = 0;
    /** The offhand slot index in the player screen handler. */
    public static final int OFFHAND_SLOT = 45;

    private static ClientPlayerInteractionManager im() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            return mc == null ? null : mc.interactionManager;
        } catch (Throwable headless) {
            return null;
        }
    }

    private static boolean playerScreenOpen(ClientPlayerEntity player) {
        try {
            return player != null
                && player.currentScreenHandler instanceof PlayerScreenHandler;
        } catch (Throwable t) {
            return false;
        }
    }

    /** One clickSlot through the interaction manager (null-safe). */
    private static void click(ClientPlayerEntity player, int slot, int button, SlotActionType type) {
        var im = im();
        if (im == null || !playerScreenOpen(player)) return;
        im.clickSlot(PLAYER_SYNC_ID, slot, button, type, player);
    }

    /**
     * Move the stack in hotbar {@code fromSlot} (0-8) to the offhand via
     * pickup-click semantics: pick the stack up, drop it in the offhand
     * slot, return whatever bounced to the cursor back to the source.
     * Returns true when a swap was issued.
     */
    public static boolean hotbarToOffhand(ClientPlayerEntity player, int fromSlot) {
        if (player == null || fromSlot < 0 || fromSlot > 8) return false;
        if (!playerScreenOpen(player)) return false;
        try {
            int source = 36 + fromSlot;
            click(player, source, 0, SlotActionType.PICKUP);
            click(player, OFFHAND_SLOT, 0, SlotActionType.PICKUP);
            click(player, source, 0, SlotActionType.PICKUP);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Equip an item from anywhere in the inventory into an armor slot
     * via click semantics (Elytra's chest-slot fix). {@code fromSlot}
     * is a raw inventory index (0-35: 0-8 hotbar, 9-35 main).
     */
    public static boolean equipToArmor(ClientPlayerEntity player, int fromSlot,
                                        net.minecraft.entity.EquipmentSlot slot) {
        if (player == null || fromSlot < 0 || fromSlot > 35) return false;
        if (!playerScreenOpen(player)) return false;
        // Player screen handler armor slots: 5=head 6=chest 7=legs 8=feet.
        int armorSlot = switch (slot) {
            case HEAD -> 5;
            case CHEST -> 6;
            case LEGS -> 7;
            case FEET -> 8;
            default -> -1;
        };
        if (armorSlot < 0) return false;
        int source = fromSlot < 9 ? 36 + fromSlot : fromSlot;
        try {
            click(player, source, 0, SlotActionType.PICKUP);
            click(player, armorSlot, 0, SlotActionType.PICKUP);
            click(player, source, 0, SlotActionType.PICKUP);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Swap the stack at {@code fromSlot} (any inventory index 0-35) into
     * the player's selected hotbar slot, via click semantics.
     */
    public static boolean swapToHotbar(ClientPlayerEntity player, int fromSlot) {
        if (player == null || fromSlot < 0 || fromSlot > 35) return false;
        if (!playerScreenOpen(player)) return false;
        int selected = player.getInventory().selectedSlot;
        if (fromSlot == selected) return true;
        int source = fromSlot < 9 ? 36 + fromSlot : fromSlot;
        int dest = 36 + selected;
        try {
            click(player, source, 0, SlotActionType.PICKUP);
            click(player, dest, 0, SlotActionType.PICKUP);
            click(player, source, 0, SlotActionType.PICKUP);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Server-visible hotbar selection: SWAP with button 40 targets the
     * offhand-swap semantics in some layouts, so hotbar selection uses
     * the standard PICKUP-free approach — set the local slot (instant
     * client feedback) and issue a SWAP click the server accepts.
     */
    public static void selectHotbarSlot(ClientPlayerEntity player, int slot) {
        if (player == null || slot < 0 || slot > 8) return;
        try {
            player.getInventory().selectedSlot = slot;
            // The server learns the held-slot change from the next
            // PlayerInput/interaction packet; the click below forces a
            // sync immediately when the player screen is the active one.
            if (playerScreenOpen(player)) {
                click(player, 36 + slot, slot, SlotActionType.SWAP);
            }
        } catch (Throwable t) {
            // Keep local selection (singleplayer always fine).
        }
    }

    /** Find the first inventory index (0-35) holding the exact item, or -1. */
    public static int findItem(ClientPlayerEntity player, net.minecraft.item.Item item) {
        if (player == null) return -1;
        var inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (s != null && !s.isEmpty() && s.getItem() == item) return i;
        }
        return -1;
    }

    /** Convenience: the local player, null-safe. */
    public static ClientPlayerEntity player() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            return mc == null ? null : mc.player;
        } catch (Throwable headless) {
            return null;
        }
    }
}
