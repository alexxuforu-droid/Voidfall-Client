package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;

import java.util.ArrayList;
import java.util.List;

/**
 * Parsed action with its parameters. Built from the LLM's JSON response.
 * Supports both single actions and PLAN (sub-task chains).
 */
public class AiCommand {
    public AiAction action;
    // Movement
    public String target;            // PATHFIND_TO (x y z or "home"/"spawn"), FOLLOW_PLAYER
    // Building
    public String structure;         // BUILD_STRUCTURE
    public String position;          // BUILD_STRUCTURE: "here", "near_me", or coords
    public Integer px, py, pz;       // PLACE_BLOCK: world coords
    public String pblock;             // PLACE_BLOCK: block id
    // Resource gathering
    public String resource;          // GATHER_RESOURCE
    public Integer amount;           // GATHER_RESOURCE / MINE_BLOCK
    public Integer mx, my, mz;       // MINE_BLOCK: world coords
    public String mblock;            // MINE_BLOCK: "log" / "stone" / etc
    public Integer mtreeRadius;       // MINE_TREE: search radius
    public Integer mtreeCount;       // MINE_TREE: how many trees to chop
    // Crafting & survival
    public String craftItem;         // CRAFT: item id (oak_planks, stick, ...)
    public Integer craftCount;       // CRAFT: how many to make
    // Combat
    public Integer radius;           // GUARD_AREA
    // Meta
    public String question;          // ASK_CLARIFY
    public String reason;            // NO_OP
    // BLACK_MILK 8 (ORACLE)
    public String predictQuery;       // PREDICT: the what-if to simulate
    // ARTISAN 1 (HANDS) — generic player verbs (distinct from PLACE_BLOCK's
    // px/py/pz: these reuse tx/ty/tz for coordinate targets)
    public Boolean dropAll;            // DROP: ctrl-Q semantics
    public Integer slot;               // SELECT_SLOT: 0-8
    public Integer inspectRadius;      // INSPECT_AREA: 1-10 (default 6)
    public Integer tx, ty, tz;         // LOOK / PLACE verb targets
    public Boolean sneakOn;            // SNEAK: true=press, false=release (P2.1)
    public Boolean sprintOn;           // SPRINT: true=press, false=release (P2.1)
    public String circuitGoal;         // BUILD_CIRCUIT: the goal phrase
    public String templateId;         // BUILD_CIRCUIT: optional explicit template
    /** Nested sub-actions for PLAN. Each element is the JSON object as the LLM sent it. */
    public List<AiCommand> subActions;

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
            optString(obj, "structure", s -> cmd.structure = s);
            optString(obj, "position",   s -> cmd.position = s);
            optString(obj, "target",     s -> cmd.target = s);
            optString(obj, "resource",    s -> cmd.resource = s);
            optString(obj, "question",    s -> cmd.question = s);
            optString(obj, "reason",      s -> cmd.reason = s);
            optString(obj, "predict_query", s -> cmd.predictQuery = s);
            optString(obj, "predictQuery",  s -> cmd.predictQuery = s);
            optString(obj, "circuit_goal", s -> cmd.circuitGoal = s);
            optString(obj, "circuitGoal",  s -> cmd.circuitGoal = s);
            optString(obj, "template_id",  s -> cmd.templateId = s);
            optString(obj, "templateId",   s -> cmd.templateId = s);
            // ARTISAN 1 (HANDS) verb args
            optInt(obj, "tx", i -> cmd.tx = i);
            optInt(obj, "ty", i -> cmd.ty = i);
            optInt(obj, "tz", i -> cmd.tz = i);
            optInt(obj, "slot", i -> cmd.slot = i);
            optInt(obj, "inspect_radius", i -> cmd.inspectRadius = i);
            optInt(obj, "inspectRadius",  i -> cmd.inspectRadius = i);
            optBool(obj, "drop_all", b -> cmd.dropAll = b);
            optBool(obj, "dropAll",  b -> cmd.dropAll = b);
            optBool(obj, "sneak",    b -> cmd.sneakOn = b);
            optBool(obj, "sneak_on", b -> cmd.sneakOn = b);
            optBool(obj, "sprint",   b -> cmd.sprintOn = b);
            optBool(obj, "sprint_on", b -> cmd.sprintOn = b);
            optString(obj, "craft_item",  s -> cmd.craftItem = s);
            optString(obj, "craftItem",   s -> cmd.craftItem = s);
            optString(obj, "mblock",      s -> cmd.mblock = s);
            optString(obj, "pblock",      s -> cmd.pblock = s);
            optInt(obj, "amount",        i -> cmd.amount = i);
            optInt(obj, "radius",        i -> cmd.radius = i);
            optInt(obj, "craft_count",   i -> cmd.craftCount = i);
            optInt(obj, "craftCount",    i -> cmd.craftCount = i);
            optInt(obj, "mtree_radius",  i -> cmd.mtreeRadius = i);
            optInt(obj, "mtreeRadius",   i -> cmd.mtreeRadius = i);
            optInt(obj, "mtree_count",   i -> cmd.mtreeCount = i);
            optInt(obj, "mtreeCount",    i -> cmd.mtreeCount = i);
            optInt(obj, "px", i -> cmd.px = i);
            optInt(obj, "py", i -> cmd.py = i);
            optInt(obj, "pz", i -> cmd.pz = i);
            optInt(obj, "mx", i -> cmd.mx = i);
            optInt(obj, "my", i -> cmd.my = i);
            optInt(obj, "mz", i -> cmd.mz = i);
            // PLAN: sub-actions array (each element is a command JSON)
            if (cmd.action == AiAction.PLAN && obj.has("steps")) {
                cmd.subActions = new ArrayList<>();
                for (JsonElement el : obj.getAsJsonArray("steps")) {
                    if (el.isJsonObject()) {
                        AiCommand sub = AiCommand.fromJson(el.toString());
                        if (sub != null && sub.action != null) cmd.subActions.add(sub);
                    }
                }
            }
            return cmd;
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[AiCommand] Failed to parse: " + e.getMessage());
            return null;
        }
    }

    public boolean isValid() {
        if (action == null) return false;
        switch (action) {
            case BUILD_STRUCTURE:   return structure != null && !structure.isBlank();
            case PLACE_BLOCK:       return px != null && py != null && pz != null && pblock != null;
            case GATHER_RESOURCE:   return resource != null && !resource.isBlank();
            case MINE_BLOCK:        return (mx != null || mblock != null);
            case MINE_TREE:         return true;
            case COLLECT_DROPS:     return true;
            case CRAFT:             return craftItem != null && !craftItem.isBlank();
            case EAT:               return true;
            case SLEEP:             return true;
            case EQUIP_ARMOR:       return true;
            case PATHFIND_TO:       return target != null && !target.isBlank();
            case FOLLOW_PLAYER:     return target != null && !target.isBlank();
            case ENGAGE_TARGET:     return target != null && !target.isBlank();
            case GUARD_AREA:        return radius != null && radius > 0;
            case FISH:              return true;
            case BREED_ANIMALS:     return true;
            case PREDICT:           return predictQuery != null && !predictQuery.isBlank();
            // ARTISAN 1 (HANDS) — every verb is cheap to validate; the
            // executor re-checks the world and bounds.
            case ATTACK:            return true;
            case USE_ITEM:          return true;
            case INTERACT:          return true;
            case PLACE:             return tx != null && ty != null && tz != null;
            case DROP:              return true;
            case SELECT_SLOT:       return slot != null;
            case LOOK:              return tx != null && ty != null && tz != null;
            case JUMP:              return true;
            case SNEAK:             return sneakOn != null;   // P2.1
            case SPRINT:            return sprintOn != null; // P2.1
            case INSPECT_AREA:      return true;
            case DETAIL_BUILD:      return true; // optional style arg; inspect drives
            case INSPECT_CIRCUIT:   return true; // the VERIFIER tier's read
            case BUILD_CIRCUIT:    return (circuitGoal != null && !circuitGoal.isBlank())
                                       || (templateId != null && !templateId.isBlank());
            case PLAN:              return subActions != null && !subActions.isEmpty();
            case ASK_CLARIFY:       return question != null && !question.isBlank();
            case NO_OP:             return true;
            default:                return false;
        }
    }

    private static void optString(JsonObject obj, String key, java.util.function.Consumer<String> sink) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) sink.accept(obj.get(key).getAsString());
    }

    private static void optInt(JsonObject obj, String key, java.util.function.Consumer<Integer> sink) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) sink.accept(obj.get(key).getAsInt());
    }

    private static void optBool(JsonObject obj, String key, java.util.function.Consumer<Boolean> sink) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) sink.accept(obj.get(key).getAsBoolean());
    }
}