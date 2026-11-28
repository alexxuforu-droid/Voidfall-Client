package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;

public class LLMParser {

    private static final String TAG = "[LLMParser] ";
    private static final Gson GSON = new Gson();

    public static class AIAction {
        public String action;
        public String target;
        public String reason;
        public int priority = 5;

        public boolean isValid() {
            return action != null && !action.isBlank() &&
                    target != null && !target.isBlank() &&
                    reason != null && !reason.isBlank() &&
                    isValidAction(action) &&
                    priority >= 1 && priority <= 10;
        }

        /**
         * P2.1 (ONE BRAIN): the 7-word private vocabulary is dead. The
         * autonomous engine now speaks a subset of the SAME AiAction
         * enum the orchestrator uses — mapped through the shared
         * vocabulary so any valid orchestrator action name is accepted
         * here too (mine, build, farm, fight, move, loot, idle stay as
         * aliases for backward compatibility with tuned prompts).
         */
        private boolean isValidAction(String action) {
            // Legacy 7-verb aliases — kept so existing prompts keep working.
            if (action.equals("mine") || action.equals("build") || action.equals("farm") ||
                    action.equals("fight") || action.equals("move") || action.equals("loot") ||
                    action.equals("idle")) {
                return true;
            }
            // The shared 32-action vocabulary: any real enum value is valid.
            try {
                AiAction.valueOf(action.toUpperCase(java.util.Locale.ROOT));
                return true;
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        /** Map this action to the shared AiAction enum (null → NO_OP). */
        public AiAction toAiAction() {
            switch (action) {
                case "mine": return AiAction.MINE_BLOCK;
                case "build": return AiAction.BUILD_STRUCTURE;
                case "farm": return AiAction.BREED_ANIMALS;
                case "fight": return AiAction.ENGAGE_TARGET;
                case "move": return AiAction.PATHFIND_TO;
                case "loot": return AiAction.COLLECT_DROPS;
                case "idle": return AiAction.NO_OP;
                default:
                    try {
                        return AiAction.valueOf(action.toUpperCase(java.util.Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        return AiAction.NO_OP;
                    }
            }
        }
    }

    public static AIAction parse(String json) {
        if (json == null || json.isBlank()) {
            return fallback("empty response");
        }

        try {
            JsonObject obj = GSON.fromJson(json, JsonObject.class);
            AIAction action = new AIAction();
            action.action = getString(obj, "action");
            action.target = getString(obj, "target");
            action.reason = getString(obj, "reason");
            action.priority = getInt(obj, "priority", 5);

            if (!action.isValid()) {
                return fallback("validation failed: " + action.action + " " + action.target);
            }

            LLMPrompt.getInstance().recordDecision(action.action, action.target, action.reason);
            return action;

        } catch (JsonSyntaxException e) {
            return fallback("JSON parse error: " + e.getMessage());
        }
    }

    private static String getString(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }

    private static int getInt(JsonObject obj, String key, int defaultValue) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsInt() : defaultValue;
    }

    private static AIAction fallback(String reason) {
        VoidClientMod.LOGGER.warn(TAG + "Fallback: " + reason);
        AIAction action = new AIAction();
        action.action = "idle";
        action.target = "none";
        action.reason = "LLM unavailable: " + reason;
        action.priority = 1;
        return action;
    }
}