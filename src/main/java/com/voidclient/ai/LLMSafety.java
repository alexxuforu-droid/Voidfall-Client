package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class LLMSafety {

    private static final String TAG = "[LLMSafety] ";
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

    private static final Set<String> BLOCKED_PACKET_ACTIONS = new HashSet<>(Arrays.asList(
            "creative_inventory_action", "set_creative_slot", "window_click",
            "player_action", "use_item_on", "use_item", "drop_item"
    ));

    public static boolean validateAction(LLMParser.AIAction action) {
        if (action == null || !action.isValid()) {
            return false;
        }

        if (action.target.startsWith("/")) {
            String cmd = action.target.split(" ")[0].toLowerCase();
            if (BLOCKED_COMMANDS.contains(cmd)) {
                VoidClientMod.LOGGER.warn(TAG + "Blocked command: " + action.target);
                return false;
            }
        }

        if (action.action.equals("fight") && action.target.toLowerCase().contains("player")) {
            VoidClientMod.LOGGER.warn(TAG + "Blocked PvP action against player");
            return false;
        }

        return true;
    }

    public static boolean validatePacketAction(String packetType) {
        if (BLOCKED_PACKET_ACTIONS.contains(packetType.toLowerCase())) {
            VoidClientMod.LOGGER.warn(TAG + "Blocked packet action: " + packetType);
            return false;
        }
        return true;
    }

    public static String sanitizeResponse(String response) {
        if (response == null) return "";
        String sanitized = response.trim();
        if (sanitized.length() > 500) {
            sanitized = sanitized.substring(0, 500);
        }
        return sanitized;
    }
}