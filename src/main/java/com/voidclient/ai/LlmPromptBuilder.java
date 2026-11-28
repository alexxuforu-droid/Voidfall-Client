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

        // P2.7: WorldUnderstanding's W1-W12 scan summary — ores, caves,
        // biome intel. The 969-LOC scanner was barely used before; this is
        // the compressed read of what it knows. Defensive: absent headless.
        try {
            String wu = buildWorldSummary();
            if (!wu.isBlank()) {
                sb.append("# World knowledge (auto-scan)\n");
                sb.append(wu).append("\n\n");
            }
        } catch (Throwable ignored) {}

        sb.append("# Available modules (the complete registry)\n");
        // OBSIDIAN_HAND Wave 6 (ATLAS): the prompt previously listed ~18
        // module names from memory, several of which don't exist (Speed,
        // Sprint, TriggerBot, AutoArmor, AutoFish). This block is
        // generated from the live ModuleManager so it can never drift.
        try {
            var modMgr = com.voidclient.module.ModuleManager.getInstance();
            java.util.List<String> names = modMgr.getModuleNames();
            sb.append(String.join(", ", names)).append("\n");
        } catch (Throwable ignored) {
            // P2: Throwable (not Exception) — headless MC registry bootstrap
            // throws NoClassDefFoundError, which must not kill the builder.
            sb.append("(module list unavailable)\n");
        }
        sb.append("Notable capabilities: VeinMiner (chops connected logs/ores), AutoTool (auto-equip best tool), Scaffold (walk-and-place blocks under feet), Freecam (camera detach), KillAura + Nuker (power 0-5).\n\n");

        sb.append("# Available schematics (build by name via BUILD_STRUCTURE)\n");
        sb.append(String.join(", ", SchematicLibrary.getInstance().getNamesForPrompt()));
        sb.append("\n\n");

        sb.append("# Craftable items (via CRAFT)\n");
        try {
            sb.append(String.join(", ", CrafterService.getInstance().getRecipeNames()));
        } catch (Throwable ignored) {
            // P2: registry bootstrap errors (NoClassDefFoundError) are
            // caught — the recipe list is optional headless.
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

        sb.append("# Actions (vocabulary — numbered, one line each)\n");
        // P2.7: compressed to one-liners (measured token drop frees context
        // room for the memory window + world summary below).
        sb.append("1. PLAN {steps:[<sub-action-json>,...]} — multi-step chains\n");
        sb.append("2. BUILD_STRUCTURE {structure:\"<name>\"}\n");
        sb.append("3. PLACE_BLOCK {px,py,pz,pblock}\n");
        sb.append("4. GATHER_RESOURCE {resource:\"<name>\",amount}\n");
        sb.append("5. MINE_BLOCK {mblock:\"<block_id>\",amount,mx,my,mz}\n");
        sb.append("6. MINE_TREE {mtreeRadius,mtreeCount}\n");
        sb.append("7. COLLECT_DROPS {}\n");
        sb.append("8. CRAFT {craftItem:\"<item_id>\",craftCount}\n");
        sb.append("9. EAT {} / 10. SLEEP {} / 11. EQUIP_ARMOR {}\n");
        sb.append("12. PATHFIND_TO {target:\"<x> <y> <z>\" or waypoint name}\n");
        sb.append("13. FOLLOW_PLAYER {target:\"<player>\"}\n");
        sb.append("14. ENGAGE_TARGET {target:\"<mob>\"} — named hostiles only\n");
        sb.append("15. GUARD_AREA {radius} / 16. FISH {} / 17. BREED_ANIMALS {}\n");
        sb.append("18. PREDICT {predict_query,radius:1-5} — in-memory what-if, use before risky plans\n");
        sb.append("19. ATTACK / 20. USE_ITEM / 21. INTERACT / 22. PLACE {tx,ty,tz} / 23. DROP {drop_all} / "
            + "24. SELECT_SLOT {slot:0-8} / 25. LOOK {tx,ty,tz} / 26. JUMP / 27. SNEAK {sneak_on} / 28. SPRINT {sprint_on} — "
            + "generic player verbs (gated by the player's /voidfall ai autonomy setting; compose them like keypresses)\n");
        sb.append("29. INSPECT_AREA {inspect_radius:1-10} — read-only census, ALWAYS allowed\n");
        sb.append("30. DETAIL_BUILD {} — propose detail improvements (RIM/TRIM/FLOOR/LIGHT/SYMMETRY; the player's slider decides)\n");
        sb.append("31. INSPECT_CIRCUIT {inspect_radius} — diagnose redstone (7b+ model)\n");
        sb.append("32. BUILD_CIRCUIT {circuit_goal,template_id?} — template-matched plans (12b+ model)\n");
        sb.append("33. ASK_CLARIFY {question} / 34. NO_OP {reason}\n");
        sb.append("- HARD RULE: you have NO access to modules and will NEVER gain it. If a task needs module effects, tell the player to enable them. Any 'ENABLE_MODULE' style output is invalid.\n");
        try {
            sb.append(com.voidclient.feature.circuit.CircuitTemplates.promptBlock());
        } catch (Throwable ignored) {}
        sb.append("\n");

        sb.append("# Response format\n");
        sb.append("Single action: {\"action\":\"...\",\"key\":\"value\",...}\n");
        sb.append("Plan:           {\"action\":\"PLAN\",\"steps\":[{...},{...}]}\n");
        sb.append("Clarification:  {\"action\":\"ASK_CLARIFY\",\"question\":\"...\"}\n");
        sb.append("Refusal:        {\"action\":\"NO_OP\",\"reason\":\"...\"}");
        return sb.toString();
    }

    /**
     * P2.7: compact WorldUnderstanding summary for the prompt — the W1-W12
     * scanner's knowledge, compressed to a few lines. Never throws; returns
     * "" headless (no world → nothing to report; registry classes stay
     * un-touched so tests don't hit MC bootstrap).
     */
    public static String buildWorldSummary() {
        StringBuilder sb = new StringBuilder();
        try {
            var mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) return "";
            // Double-guard: any registry bootstrap issue below must not
            // poison the prompt builder (the summary is optional context).
            try {
                var wu = WorldUnderstanding.getInstance();
                var pos = mc.player.getBlockPos();
                String biome = wu.getCurrentBiome();
                if (biome != null && !biome.isBlank() && !"unknown".equals(biome)) {
                    sb.append("- Biome: ").append(biome);
                    // Optimal Y for the ores the scanner tracks.
                    String oreY = wu.getOptimalYForOre("diamond", biome);
                    if (oreY != null && !oreY.isBlank()) sb.append(" (diamond Y ").append(oreY).append(")");
                    sb.append('\n');
                }
                try {
                    var ores = wu.getKnownOres("diamond");
                    if (ores != null && !ores.isEmpty()) {
                        sb.append("- Known diamond veins: ").append(ores.size()).append('\n');
                    }
                } catch (Throwable ignored) {}
                try {
                    var caves = wu.getKnownCaves();
                    if (caves != null && !caves.isEmpty()) {
                        sb.append("- Known caves: ").append(caves.size()).append('\n');
                    }
                } catch (Throwable ignored) {}
                try {
                    var spawners = wu.getNearbySpawners(32);
                    if (spawners != null && !spawners.isEmpty()) {
                        sb.append("- Spawners within 32: ").append(spawners.size()).append('\n');
                    }
                } catch (Throwable ignored) {}
                try {
                    var entities = wu.getTrackedEntities();
                    if (entities != null && !entities.isEmpty()) {
                        sb.append("- Tracked entities: ").append(entities.size()).append('\n');
                    }
                } catch (Throwable ignored) {}
            } catch (Throwable ignored) {
                // WU unavailable headless — the summary is optional.
            }
        } catch (Throwable ignored) {
            return "";
        }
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