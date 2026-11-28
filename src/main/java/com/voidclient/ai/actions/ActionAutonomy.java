package com.voidclient.ai.actions;

import net.minecraft.client.MinecraftClient;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * ARTISAN F1 (HANDS) — the autonomy gate for generic player actions.
 *
 * <p>User decision 3: full-auto on servers is »left to the user's
 * discretion« with a one-time warning, and the hard rule (enforced in
 * {@link PlayerActionExecutor}'s module-free source) is that the AI can
 * NEVER use any cheat module regardless of level.</p>
 *
 * <p>Levels:</p>
 * <ul>
 *   <li>{@code NONE} — generic verbs are refused (default). The curated
 *       high-level vocabulary keeps working as before.</li>
 *   <li>{@code MANUAL} — verbs run one at a time on request (the
 *       default when the player first enables them, singleplayer).</li>
 *   <li>{@code FULL} — verbs may chain freely (PLAN compositions).</li>
 * </ul>
 */
public final class ActionAutonomy {

    private ActionAutonomy() {}

    public enum Level { NONE, MANUAL, FULL }

    /**
     * P3.7: default MANUAL — the ladder is NONE (chat + mentor only) /
     * MANUAL (confirm per generic action) / FULL (executes). The old
     * default NONE made every verb silently refuse.
     */
    private static final AtomicInteger level = new AtomicInteger(Level.MANUAL.ordinal());
    private static volatile boolean serverWarningShown;

    public static Level get() {
        return Level.values()[level.get()];
    }

    /** Set the level. Returns null on success, an error string on refusal. */
    public static String set(Level wanted) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            boolean onServer = mc != null && !mc.isInSingleplayer();
            if (wanted != Level.NONE && onServer && !serverWarningShown) {
                serverWarningShown = true;
                return "WARN: full-auto player actions are at your discretion — "
                    + "anti-cheat systems may flag unusual input patterns. "
                    + "Cheat modules stay hard-locked OFF for the AI regardless. "
                    + "Set the level again to acknowledge.";
            }
            level.set(wanted.ordinal());
            return null;
        } catch (Throwable t) {
            return "autonomy set failed: " + t.getMessage();
        }
    }

    /** Whether generic verbs may run at all right now. */
    public static boolean verbsEnabled() {
        return level.get() != Level.NONE.ordinal();
    }

    /** Whether PLAN chains of verbs are allowed (FULL only). */
    public static boolean chainingEnabled() {
        return level.get() == Level.FULL.ordinal();
    }

    /**
     * P3.7: MANUAL is the default — at MANUAL every generic verb needs a
     * keypress confirmation before it executes. The caller wraps the
     * action in this gate: returns true when the action may run NOW
     * (FULL), false when it was queued behind a confirm (MANUAL) or
     * refused (NONE).
     */
    public static boolean gate(String verbName, Runnable action) {
        Level lvl = get();
        if (lvl == Level.NONE) return false;
        if (lvl == Level.FULL) {
            action.run();
            return true;
        }
        // MANUAL: confirm per action.
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            com.voidclient.ui.ConfirmOverlay.request(mc,
                "Allow AI action " + verbName + "?",
                action,
                false);
        } catch (Throwable headless) {
            // No UI (tests): refuse rather than auto-run at MANUAL.
            return false;
        }
        return false; // the queued action reports its own result
    }

    /** Parse a level name (command input). */
    public static Level parse(String s) {
        if (s == null) return null;
        return switch (s.toLowerCase(java.util.Locale.ROOT).trim()) {
            case "none", "off" -> Level.NONE;
            case "manual" -> Level.MANUAL;
            case "full" -> Level.FULL;
            default -> null;
        };
    }
}