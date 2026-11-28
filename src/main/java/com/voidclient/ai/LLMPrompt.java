package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import com.voidclient.ai.AIDecisionEngine.GameContext;
import com.voidclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class LLMPrompt {

    private static final String TAG = "[LLMPrompt] ";
    private static final int MAX_RECENT_DECISIONS = 5;
    private static final int MAX_PROMPT_TOKENS = 300;

    private static LLMPrompt instance;
    private final Deque<String> recentDecisions = new ArrayDeque<>(MAX_RECENT_DECISIONS);

    public static LLMPrompt getInstance() {
        if (instance == null) instance = new LLMPrompt();
        return instance;
    }

    public String buildPrompt(GameContext ctx) {
        String phase = ctx.phase != null ? ctx.phase.name() : "UNKNOWN";
        float health = (float) ctx.healthPercent;
        float hunger = (float) ctx.hungerPercent;
        int nearbyHostiles = ctx.nearbyHostiles;
        int inventoryUsed = (int) (ctx.inventoryFullness / 100.0 * 36);
        int inventoryTotal = 36;
        float inventoryPct = inventoryTotal > 0 ? (float) inventoryUsed / inventoryTotal : 0f;

        StringBuilder sb = new StringBuilder();
        sb.append("You are Voidfall AI, a tactical Minecraft assistant.\n");
        sb.append("Current phase: ").append(phase).append("\n");
        sb.append("Health: ").append(String.format("%.0f%%", health * 100)).append("\n");
        sb.append("Hunger: ").append(String.format("%.0f%%", hunger * 100)).append("\n");
        sb.append("Nearby hostiles: ").append(nearbyHostiles).append("\n");
        sb.append("Inventory: ").append(inventoryUsed).append("/").append(inventoryTotal)
                .append(" (").append(String.format("%.0f%%", inventoryPct * 100)).append(")\n");

        if (!recentDecisions.isEmpty()) {
            sb.append("Recent decisions:\n");
            for (String d : recentDecisions) {
                sb.append("  - ").append(d).append("\n");
            }
        }

        sb.append("Recommend next action as JSON: ");
        // P2.1 (ONE BRAIN): the same 32-action vocabulary the orchestrator
        // uses (compact form — the legacy 7 verbs stay valid aliases).
        sb.append("{\"action\":\"<one of: MINE_BLOCK, GATHER_RESOURCE, CRAFT, BUILD_STRUCTURE, ")
                .append("PLACE_BLOCK, PATHFIND_TO, FOLLOW_PLAYER, ENGAGE_TARGET, GUARD_AREA, ")
                .append("FISH, BREED_ANIMALS, EAT, SLEEP, EQUIP_ARMOR, MINE_TREE, COLLECT_DROPS, ")
                .append("ASK_CLARIFY, NO_OP — legacy aliases mine/build/farm/fight/move/loot/idle also accepted>\",")
                .append("\"target\":\"block/entity/type\",\"reason\":\"brief reason\"}");

        String prompt = sb.toString();
        if (estimateTokens(prompt) > MAX_PROMPT_TOKENS) {
            return truncatePrompt(prompt);
        }
        return prompt;
    }

    public void recordDecision(String action, String target, String reason) {
        String entry = String.format("%s %s (%s)", action, target, reason);
        recentDecisions.addLast(entry);
        if (recentDecisions.size() > MAX_RECENT_DECISIONS) {
            recentDecisions.removeFirst();
        }
    }

    private int estimateTokens(String text) {
        return text.length() / 4;
    }

    private String truncatePrompt(String prompt) {
        String[] lines = prompt.split("\n");
        StringBuilder sb = new StringBuilder();
        int tokens = 0;
        for (String line : lines) {
            int lineTokens = line.length() / 4;
            if (tokens + lineTokens > MAX_PROMPT_TOKENS) break;
            sb.append(line).append("\n");
            tokens += lineTokens;
        }
        return sb.toString();
    }
}