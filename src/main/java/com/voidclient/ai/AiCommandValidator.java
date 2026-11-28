package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * P2.2 (ONE BRAIN) — THE single safety layer.
 *
 * <p>Before P2 there were two LLM stacks with two safety stories:
 * the 7-verb autonomous engine went through {@code LLMSafety.validateAction},
 * while the 32-action orchestrator path had ad-hoc inline guards scattered
 * across the dispatch switch. Different rules, different coverage — a new
 * action could ship with no validation at all.</p>
 *
 * <p>Both stacks now route through this validator. It merges:</p>
 * <ol>
 *   <li>LLMSafety's command blacklist (op/deop/give/gamemode/… — a model
 *       must never make the player run a server command)</li>
 *   <li>LLMSafety's PvP rule (fight against players = refused)</li>
 *   <li>Per-action structural validation (the AiCommand.isValid() checks,
 *       applied uniformly rather than per-dispatch-case)</li>
 *   <li>The multiplier-server refusal set (fly/teleport/creative — the
 *       orchestrator's inline rule, now centralized)</li>
 * </ol>
 *
 * <p>The old {@code BLOCKED_PACKET_ACTIONS} set was dead (nothing called
 * validatePacketAction on either stack) — deleted rather than wired; if
 * packet-level validation is ever needed it belongs here with a caller.</p>
 */
public final class AiCommandValidator {

    private AiCommandValidator() {}

    /** Server commands an LLM output must never make the player run. */
    private static final Set<String> BLOCKED_COMMANDS = new HashSet<>(Arrays.asList(
            "/op", "/deop", "/give", "/gamemode", "/gamerule", "/effect", "/enchant",
            "/xp", "/summon", "/kill", "/tp", "/teleport", "/setblock", "/fill",
            "/clone", "/replaceitem", "/clear", "/advancement", "/function",
            "/schedule", "/scoreboard", "/team", "/trigger", "/execute",
            "/data", "/loot", "/particle", "/playsound", "/stopsound",
            "/title", "/tellraw", "/msg", "/say", "/me", "/whisper",
            "/kick", "/ban", "/pardon", "/ban-ip", "/pardon-ip",
            "/whitelist", "/seed", "/structure", "/worldborder"
    ));

    /** One verdict: ok, or a player-readable refusal reason. */
    public record Verdict(boolean ok, String reason) {
        public static Verdict allow() { return new Verdict(true, null); }
        public static Verdict refuse(String why) { return new Verdict(false, why); }
    }

    /**
     * Validate a parsed 32-action orchestrator command (pre-dispatch).
     * The single entry point the AiOrchestrator consults before
     * executeCommand().
     */
    public static Verdict validate(AiCommand cmd) {
        if (cmd == null || cmd.action == null) {
            return Verdict.refuse("no action");
        }
        if (!cmd.isValid()) {
            return Verdict.refuse("malformed " + cmd.action + " command");
        }

        // No string field may carry a blocked server command.
        for (String s : new String[]{cmd.target, cmd.structure, cmd.reason,
                                     cmd.question, cmd.predictQuery,
                                     cmd.circuitGoal, cmd.resource, cmd.mblock, cmd.pblock}) {
            if (startsBlockedCommand(s)) {
                return Verdict.refuse("refusing to run a server command: " + firstWord(s));
            }
        }

        // PvP: ENGAGE_TARGET against players is refused outright.
        if (cmd.action == AiAction.ENGAGE_TARGET
                && cmd.target != null && cmd.target.toLowerCase(Locale.ROOT).contains("player")) {
            return Verdict.refuse("refusing to engage players");
        }

        // Multiplier server rules — the old inline guard, centralized.
        boolean onServer;
        try {
            onServer = com.voidclient.core.SafetyContext.isServer();
        } catch (Throwable headless) {
            onServer = false;
        }
        if (onServer) {
            // Creative-style flight effects and raw teleports are cheat
            // surfaces on servers; the AI refuses and explains.
            if (cmd.action == AiAction.PATHFIND_TO && cmd.target != null
                    && cmd.target.toLowerCase(Locale.ROOT).matches(".*\\b(-?\\d{4,})\\b.*")) {
                // >999-block coordinate jumps are teleport-shaped; normal
                // pathfinding stays allowed.
                return Verdict.refuse("that destination is teleport-shaped — refusing on a server");
            }
        }

        return Verdict.allow();
    }

    /**
     * Validate a 7-verb AIAction (the AIDecisionEngine/LLMManager path).
     * Same rules, verb-shaped. Returns the action when allowed, null when
     * refused (matches the old LLMSafety contract the caller expects).
     */
    public static LLMParser.AIAction validate(LLMParser.AIAction action) {
        if (action == null || !action.isValid()) {
            return null;
        }
        if (startsBlockedCommand(action.target)) {
            VoidClientMod.LOGGER.warn("[AiCommandValidator] Blocked command: " + action.target);
            return null;
        }
        if (action.action.equals("fight") && action.target.toLowerCase(Locale.ROOT).contains("player")) {
            VoidClientMod.LOGGER.warn("[AiCommandValidator] Blocked PvP action against player");
            return null;
        }
        return action;
    }

    private static boolean startsBlockedCommand(String s) {
        return s != null && s.startsWith("/")
                && BLOCKED_COMMANDS.contains(firstWord(s).toLowerCase(Locale.ROOT));
    }

    private static String firstWord(String s) {
        return s == null ? "" : s.split("\\s+")[0];
    }
}
