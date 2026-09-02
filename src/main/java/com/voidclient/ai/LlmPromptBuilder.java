package com.voidclient.ai;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/**
 * SILK_LACQUER Wave 7 (GRACE) — the system-prompt builder, extracted
 * verbatim from AiOrchestrator (which keeps the behavior, loses ~180
 * lines, and gains a unit-testable seam: the builder's output is
 * assertable directly).
 *
 * <p>Content preserved exactly: the live module registry, the schematic
 * list, recipes, command/keybind tables, behavior rules (incl. the
 * PREDICT + ENGAGE_TARGET + base-waypoint rules), the 20-action
 * vocabulary, and the response format.</p>
 */
public final class LlmPromptBuilder {

    private LlmPromptBuilder() {}

    /** The full system prompt. */
    public static String buildSystemPrompt(String model) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Voidfall, the AI co-pilot for the Voidfall Minecraft mod.\n");
        sb.append("You run locally via Ollama using model ").append(model).append(".\n\n");

        sb.append("# Player context\n");
        sb.append(buildPlayerContext()).append("\n\n");

        sb.append("# Available modules (the complete registry, all 28)\n");
        // OBSIDIAN_HAND Wave 6 (ATLAS): the prompt previously listed ~18
        // module names from memory, several of which don't exist (Speed,
        // Sprint, TriggerBot, AutoArmor, AutoFish). This block is
        // generated from the live ModuleManager so it can never drift.
        try {
            var modMgr = com.voidclient.module.ModuleManager.getInstance();
            java.util.List<String> names = modMgr.getModuleNames();
            sb.append(String.join(", ", names)).append("\n");
        } catch (Exception ignored) {
            sb.append("(module list unavailable)\n");
        }
        sb.append("Notable capabilities: VeinMiner (chops connected logs/ores), AutoTool (auto-equip best tool), Scaffold (walk-and-place blocks under feet), Freecam (camera detach), KillAura + Nuker (power 0-5).\n\n");

        sb.append("# Available schematics (build by name via BUILD_STRUCTURE)\n");
        sb.append(String.join(", ", SchematicLibrary.getInstance().getNamesForPrompt()));
        sb.append("\n\n");

        sb.append("# Craftable items (via CRAFT)\n");
        try {
            sb.append(String.join(", ", CrafterService.getInstance().getRecipeNames()));
        } catch (Exception ignored) {
            sb.append("(recipe list unavailable)");
        }
        sb.append("\n\n");

        // Phase D (AI STUDIO): the player's custom instructions, written by
        // the launcher into llm.json userPreamble and surfaced by VoidConfig
        // as llmUserPreamble. Appended verbatim, budget-capped at 2000 chars
        // launcher-side; a blank preamble adds nothing.
        try {
            String preamble = com.voidclient.VoidClientMod.getInstance().getConfig().llmUserPreamble;
            if (preamble != null && !preamble.isBlank()) {
                sb.append("# Player instructions\n");
                sb.append(preamble.strip()).append("\n\n");
            }
        } catch (Throwable ignored) {}

        // ARTISAN F2 (LIBRARY): the enabled knowledge packs (budget-capped,
        // sanitized — a hostile pack can't smuggle an action into the prompt).
        try {
            String packs = com.voidclient.knowledge.KnowledgeLibrary.buildPromptSection();
            if (!packs.isBlank()) {
                sb.append(packs).append('\n');
            }
        } catch (Throwable ignored) {}

        sb.append("# Commands the player can type\n");
        sb.append("/voidfall ai on|off|cancel|status|ask|models|use|doctor\n");
        sb.append("/voidfall browser open|close|navigate|quality\n");
        sb.append("/voidfall blueprint status|cancel\n");
        sb.append("/voidfall start|stop|enable|disable|toggle <module>\n");
        sb.append("/voidfall help [search <query>]  (searchable help overlay)\n");
        sb.append("/voidfall tour  (replay the first-time tour)\n");
        sb.append("/voidfall hud  (open draggable HUD editor)\n\n");
        sb.append("# Default keybinds\n");
        sb.append("[RSHIFT]   Open main UI\n");
        sb.append("[;]        Open AI chat overlay\n");
        sb.append("[B]        Open browser\n");
        sb.append("[X]        Close browser\n");
        sb.append("[G]        Cycle browser quality\n");
        sb.append("[H]        Toggle HUD\n");
        sb.append("[F1]       Open searchable help overlay\n\n");

        sb.append("# Behavior rules\n");
        sb.append("- Respond with JSON only. No prose, no markdown, no explanation outside the JSON.\n");
        sb.append("- Be concise. The player is in the middle of a game.\n");
        sb.append("- For multi-step goals, use PLAN with a `steps` array.\n");
        sb.append("- Confirm destructive actions (\"break your castle\") with ASK_CLARIFY first.\n");
        sb.append("- If you don't know an answer, return ASK_CLARIFY. Never invent actions or coordinates.\n");
        sb.append("- You never act on the world directly; each action delegates to a module or service.\n");
        sb.append("- Safety: refuse to fly/teleport/creative on multiplayer servers. Use NO_OP with a reason.\n");
        sb.append("- PREDICT runs in-memory what-if simulation (max depth 5). Use it BEFORE risky multi-step plans to preview outcomes; it never changes the world.\n");
        sb.append("- ENGAGE_TARGET is ONLY for mobs the player explicitly names as hostile. For ambiguous targets (players, pets, villagers) return NO_OP with a reason instead.\n");
        sb.append("- MINE_BLOCK near a player waypoint named \"base\" (within 32 blocks) is refused by the orchestrator. If the player wants to mine there, tell them to move or rename the waypoint first.\n\n");

        sb.append("# Actions (vocabulary)\n");
        sb.append("- {\"action\":\"PLAN\",\"steps\":[<sub-action-json>, ...]}\n");
        sb.append("- {\"action\":\"BUILD_STRUCTURE\",\"structure\":\"<name>\"}\n");
        sb.append("- {\"action\":\"PLACE_BLOCK\",\"px\":<x>,\"py\":<y>,\"pz\":<z>,\"pblock\":\"<block_id>\"}\n");
        sb.append("- {\"action\":\"GATHER_RESOURCE\",\"resource\":\"<name>\",\"amount\":<n>}\n");
        sb.append("- {\"action\":\"MINE_BLOCK\",\"mblock\":\"<block_id>\",\"amount\":<n>,\"mx\":<x>,\"my\":<y>,\"mz\":<z>}\n");
        sb.append("- {\"action\":\"MINE_TREE\",\"mtreeRadius\":<n>,\"mtreeCount\":<n>}\n");
        sb.append("- {\"action\":\"COLLECT_DROPS\"}\n");
        sb.append("- {\"action\":\"CRAFT\",\"craftItem\":\"<item_id>\",\"craftCount\":<n>}\n");
        sb.append("- {\"action\":\"EAT\"}\n");
        sb.append("- {\"action\":\"SLEEP\"}\n");
        sb.append("- {\"action\":\"EQUIP_ARMOR\"}\n");
        sb.append("- {\"action\":\"PATHFIND_TO\",\"target\":\"<x> <y> <z>\"}\n");
        sb.append("- {\"action\":\"FOLLOW_PLAYER\",\"target\":\"<player_name>\"}\n");
        sb.append("- {\"action\":\"ENGAGE_TARGET\",\"target\":\"<name_or_type>\"}\n");
        sb.append("- {\"action\":\"GUARD_AREA\",\"radius\":<n>}\n");
        sb.append("- {\"action\":\"FISH\"}\n");
        sb.append("- {\"action\":\"BREED_ANIMALS\"}\n");
        sb.append("- {\"action\":\"PREDICT\",\"predict_query\":\"<what-if>\",\"radius\":<depth 1-5>}\n");
        // ARTISAN 1 (HANDS): the generic player verbs — compose them like a
        // player presses buttons. Gated by the player's autonomy setting.
        sb.append("- Generic player verbs (only when the player enabled them via /voidfall ai autonomy): "
            + "{\"action\":\"ATTACK\"}, {\"action\":\"USE_ITEM\"}, {\"action\":\"INTERACT\"}, "
            + "{\"action\":\"PLACE\",\"tx\":<x>,\"ty\":<y>,\"tz\":<z>}, {\"action\":\"DROP\",\"drop_all\":<bool>}, "
            + "{\"action\":\"SELECT_SLOT\",\"slot\":<0-8>}, {\"action\":\"LOOK\",\"tx\":<x>,\"ty\":<y>,\"tz\":<z>}, "
            + "{\"action\":\"JUMP\"}\n");
        sb.append("- {\"action\":\"INSPECT_AREA\",\"inspect_radius\":<1-10>} — read-only area census; ALWAYS allowed. Use before PLACE/ornament suggestions.\n");
        sb.append("- {\"action\":\"DETAIL_BUILD\"} — inspect + propose detail improvements (RIM/TRIM/FLOOR/LIGHT/SYMMETRY). The player's detail slider decides: TELL narrates, SUGGEST confirms, AUTO places lanterns. Structural rules always describe.\n");
        // ARTISAN F4 (CIRCUIT): redstone intelligence, tier-gated by model quality.
        sb.append("- {\"action\":\"INSPECT_CIRCUIT\",\"inspect_radius\":<1-10>} — read + diagnose existing redstone (requires a 7b+ class model).\n");
        sb.append("- {\"action\":\"BUILD_CIRCUIT\",\"circuit_goal\":\"<goal>\",\"template_id\":\"<optional id>\"} — template-matched circuit plans, never freeform (requires a 12b+ class model). Ask /voidfall ai capability if unsure.\n");
        try {
            sb.append(com.voidclient.feature.circuit.CircuitTemplates.promptBlock());
        } catch (Throwable ignored) {}
        sb.append("- HARD RULE: you have NO access to modules and will NEVER gain it. If a task needs module effects, tell the player to enable them. Any 'ENABLE_MODULE' style output is invalid.\n");
        sb.append("- {\"action\":\"ASK_CLARIFY\",\"question\":\"<text>\"}\n");
        sb.append("- {\"action\":\"NO_OP\",\"reason\":\"<text>\"}\n\n");

        sb.append("# Response format\n");
        sb.append("Single action: {\"action\":\"...\",\"key\":\"value\",...}\n");
        sb.append("Plan:           {\"action\":\"PLAN\",\"steps\":[{...},{...}]}\n");
        sb.append("Clarification:  {\"action\":\"ASK_CLARIFY\",\"question\":\"...\"}\n");
        sb.append("Refusal:        {\"action\":\"NO_OP\",\"reason\":\"...\"}");
        return sb.toString();
    }

    /**
     * Build a one-block-per-line player context: name, position, dimension,
     * biome, time of day, hp/hunger, current situation, held item. Defensive:
     * every field falls back to a sane default if the world or player is null.
     */
    public static String buildPlayerContext() {
        StringBuilder sb = new StringBuilder();
        try {
            var mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) {
                sb.append("- Status: not in a world\n");
                return sb.toString();
            }
            var player = mc.player;
            sb.append("- Username: ").append(player.getName().getString()).append("\n");
            BlockPos pos = player.getBlockPos();
            String dim;
            try {
                dim = mc.world.getRegistryKey().getValue().getPath();
            } catch (Exception e) { dim = "overworld"; }
            sb.append("- Position: (").append(pos.getX()).append(", ").append(pos.getY()).append(", ").append(pos.getZ()).append(") in ").append(dim).append("\n");

            String biome = "unknown";
            try {
                biome = mc.world.getBiome(pos).getKey().map(k -> k.getValue().getPath()).orElse("unknown");
            } catch (Exception ignored) {}
            sb.append("- Biome: ").append(biome).append("\n");

            long time = mc.world.getTimeOfDay() % 24000L;
            String tod;
            if (time < 6000) tod = "day";
            else if (time < 12000) tod = "noon";
            else if (time < 13000) tod = "sunset";
            else if (time < 18000) tod = "night";
            else if (time < 22000) tod = "midnight";
            else tod = "sunrise";
            sb.append("- Time of day: ").append(tod).append(" (t=").append(time).append(")\n");

            float hp = player.getHealth();
            float maxHp = player.getMaxHealth();
            int hunger = player.getHungerManager().getFoodLevel();
            sb.append("- Health: ").append(com.voidclient.core.VoidFormat.hpPrecise(hp, maxHp))
              .append("  Hunger: ").append(hunger).append("/20\n");

            boolean sleeping = player.isSleeping();
            boolean inCombat = player.getAttacker() != null || (hp < maxHp);
            String ctx;
            if (sleeping) ctx = "sleeping";
            else if (inCombat) ctx = "in_combat";
            else if (mc.isInSingleplayer()) ctx = "in_singleplayer";
            else ctx = "on_server";
            sb.append("- Currently: ").append(ctx).append("\n");

            String held = "empty";
            try {
                var stack = player.getMainHandStack();
                if (stack != null && !stack.isEmpty()) {
                    held = stack.getItem().toString();
                    if (held.startsWith("Item{minecraft:")) held = held.substring(15);
                    if (held.endsWith("}")) held = held.substring(0, held.length() - 1);
                }
            } catch (Exception ignored) {}
            sb.append("- Held item: ").append(held);
        } catch (Exception e) {
            sb.append("- (player context unavailable: ").append(e.getMessage()).append(")");
        }
        return sb.toString();
    }
}