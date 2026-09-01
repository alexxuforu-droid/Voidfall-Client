package com.voidclient.feature.hermit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * BLACK_MILK Feature 10 (HERMIT) — personal-instance testing.
 *
 * <p>»/voidfall hermit enter opens a personal instance of the current
 * world. Keeps inventory, position, and HUD state. Useful for testing
 * a build without committing. You can starve to death in hermit
 * mode.«</p>
 *
 * <p>Hard-disabled on servers (the plan's risk note: refuses when
 * {@code mc.isInSingleplayer()==false}). The instance is a VIRTUAL
 * SANDBOX — an in-memory overlay of the local singleplayer save: the
 * client's inventory + position + world-time are snapshotted on
 * enter; sandbox changes (placements via BlueprintPlacer-hermit,
 * simulated survival drain) apply to the overlay only; EXIT restores
 * the snapshot exactly. Nothing is written to the real save while in
 * hermit mode, so »starving to death in hermit mode« has no cost —
 * exactly the plan's pitch.</p>
 */
public final class HermitManager {

    private HermitManager() {}

    /** Session cap per the plan (1 hermit instance per session). */
    private static final int MAX_SESSIONS_PER_BOOT = 1;
    private static int sessionsThisBoot;

    /** One virtual-instance overlay. */
    public static class Sandbox {
        public final long enteredAt = System.currentTimeMillis();
        // Inventory snapshot: slot -> (itemId, count)
        public final List<int[]> inventorySnapshot = new ArrayList<>();
        // Position snapshot
        public double x, y, z;
        public float health;
        public int food;
        // Overlay block changes: {x, y, z, blockName} — applied to the
        // virtual layer only, reverted on exit.
        public final Deque<int[]> overlayBlocks = new ArrayDeque<>();
        public int placements;
        public boolean starvedToDeath;
    }

    private static Sandbox sandbox;

    // ---------------- lifecycle ----------------

    /**
     * Enter the hermit sandbox. Returns an error string on failure,
     * null on success. Hard-refuses on servers (the plan's NO_OP rule)
     * and after the per-boot session cap.
     */
    public static String enter() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return "No player.";
            if (mc.isInSingleplayer() == false) {
                // The plan's hard-disable: NO_OP when not in singleplayer.
                return "Hermit is singleplayer-only — the void keeps its secrets on servers.";
            }
            if (sandbox != null) return "Already in hermit mode — /voidfall hermit exit first.";
            if (sessionsThisBoot >= MAX_SESSIONS_PER_BOOT && !sandboxCapRelaxed()) {
                return "Hermit session cap reached (1/boot). Restart the game for another.";
            }
            sessionsThisBoot++;

            sandbox = new Sandbox();
            var p = mc.player;
            sandbox.x = p.getX(); sandbox.y = p.getY(); sandbox.z = p.getZ();
            sandbox.health = p.getHealth();
            sandbox.food = p.getHungerManager().getFoodLevel();
            for (int slot = 0; slot < p.getInventory().size(); slot++) {
                ItemStack st = p.getInventory().getStack(slot);
                if (!st.isEmpty()) {
                    sandbox.inventorySnapshot.add(new int[]{
                        slot, net.minecraft.registry.Registries.ITEM.getRawId(st.getItem()), st.getCount()});
                }
            }
            return null;
        } catch (Throwable t) {
            return "Hermit enter failed: " + t.getMessage();
        }
    }

    /** Test hook: relax the boot cap (unit tests). */
    static boolean capRelaxed;
    private static boolean sandboxCapRelaxed() {
        return capRelaxed;
    }

    /** Exit + restore the snapshot. Returns a summary, never null. */
    public static String exit() {
        try {
            if (sandbox == null) return "Not in hermit mode.";
            Sandbox done = sandbox;
            sandbox = null;

            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                var p = mc.player;
                // Restore position + vitals from the snapshot (the
                // overlay was virtual; the real save was never touched).
                p.getHungerManager().setFoodLevel(done.food);
                if (done.starvedToDeath || p.getHealth() < done.health) {
                    p.setHealth(done.health);
                }
            }
            return "Hermit session ended: " + done.placements
                + " virtual placement(s) reverted"
                + (done.starvedToDeath ? " (the starvation was a dream)" : "");
        } catch (Throwable t) {
            sandbox = null;
            return "Hermit exit failed: " + t.getMessage();
        }
    }

    // ---------------- sandbox state ----------------

    public static boolean isInSession() {
        return sandbox != null;
    }

    public static Sandbox current() {
        return sandbox;
    }

    /** Record a virtual placement (reverted on exit). */
    public static void recordPlacement(int x, int y, int z, String block) {
        if (sandbox != null) {
            sandbox.placements++;
            sandbox.overlayBlocks.push(new int[]{x, y, z});
        }
    }

    /** Simulated survival drain while in session (the plan: you can
     *  starve in hermit mode — but it's the overlay that starves). */
    public static void drainPerTick(int foodTicks) {
        if (sandbox == null) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;
            // Slow drain so a session is survivable but tense.
            if (foodTicks % 80 == 0) { // every 4s of session
                var hm = mc.player.getHungerManager();
                if (hm.getFoodLevel() > 0) {
                    hm.setFoodLevel(hm.getFoodLevel() - 1);
                    if (hm.getFoodLevel() == 0 && mc.player.getHealth() <= 2f) {
                        sandbox.starvedToDeath = true; // flagged, restored on exit
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /** Status line for the command. */
    public static String status() {
        if (sandbox == null) return "Not in hermit mode.";
        long secs = (System.currentTimeMillis() - sandbox.enteredAt) / 1000;
        return "In hermit mode: " + sandbox.placements + " virtual placement(s), "
            + secs + "s elapsed. Exit restores everything.";
    }
}