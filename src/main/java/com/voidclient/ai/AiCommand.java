package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;

/**
 * Parsed action with its parameters. Built from the LLM's JSON response.
 */
public class AiCommand {
    public AiAction action;
    public String structure;
    public String position;
    public String resource;
    public Integer amount;
    public String target;
    public Integer radius;
    public String question;
    public String reason;

    public static AiCommand fromJson(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonObject obj = new Gson().fromJson(json, JsonObject.class);
            if (obj == null || !obj.has("action")) return null;
            AiCommand cmd = new AiCommand();
            String actionStr = obj.get("action").getAsString().toUpperCase();
            try {
                cmd.action = AiAction.valueOf(actionStr);
            } catch (IllegalArgumentException e) {
                cmd.action = AiAction.NO_OP;
                cmd.reason = "Unknown action: " + actionStr;
                return cmd;
            }
            if (obj.has("structure")) cmd.structure = obj.get("structure").getAsString();
            if (obj.has("position")) cmd.position = obj.get("position").getAsString();
            if (obj.has("resource")) cmd.resource = obj.get("resource").getAsString();
            if (obj.has("amount")) cmd.amount = obj.get("amount").getAsInt();
            if (obj.has("target")) cmd.target = obj.get("target").getAsString();
            if (obj.has("radius")) cmd.radius = obj.get("radius").getAsInt();
            if (obj.has("question")) cmd.question = obj.get("question").getAsString();
            if (obj.has("reason")) cmd.reason = obj.get("reason").getAsString();
            return cmd;
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiCommand] Failed to parse: " + e.getMessage());
            return null;
        }
    }

    public boolean isValid() {
        if (action == null) return false;
        switch (action) {
            case BUILD_STRUCTURE: return structure != null && !structure.isBlank();
            case GATHER_RESOURCE: return resource != null && !resource.isBlank();
            case PATHFIND_TO:    return target != null && !target.isBlank();
            case ENGAGE_TARGET:  return target != null && !target.isBlank();
            case GUARD_AREA:     return radius != null && radius > 0;
            case ASK_CLARIFY:    return question != null && !question.isBlank();
            case NO_OP:          return true;
            default:             return false;
        }
    }
}