package com.voidclient.feature.circuit;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ARTISAN Feature 4 (CIRCUIT) — the template designer (STRONG tier).
 *
 * <p>BUILD_CIRCUIT is template-matched, never freeform — a small model
 * hallucinating a circuit is worse than no circuit. Each template
 * carries its constraints + a parts list; unknown goals fall back to
 * describing the closest template (the plan's "no hallucinated
 * circuits" rule).</p>
 */
public final class CircuitTemplates {

    private CircuitTemplates() {}

    /** One circuit template. */
    public record Template(String id, String goal, String footprint,
                           String clearSpace, String[] parts, String notes) {}

    /** The shipped library (curated, hand-tested patterns). */
    private static final Map<String, Template> LIBRARY = buildLibrary();

    private static Map<String, Template> buildLibrary() {
        Map<String, Template> m = new LinkedHashMap<>();
        m.put("piston_door_3x3", new Template("piston_door_3x3",
            "3x3 hidden piston door", "5 deep x 7 wide x 5 tall",
            "12 blocks behind the door for the piston bays",
            new String[]{"4x sticky piston", "4x redstone dust", "2x repeater", "6x building block"},
            "Classic flush door — repeaters set to 2t prevent the door re-opening on its own dust."));
        m.put("piston_door_2x2", new Template("piston_door_2x2",
            "2x2 piston door", "4 deep x 5 wide x 4 tall",
            "8 blocks behind the door",
            new String[]{"2x sticky piston", "2x redstone dust", "1x repeater", "4x building block"},
            "The beginner classic — both pistons fire from one dust line."));
        m.put("t_flip_flop", new Template("t_flip_flop",
            "T flip-flop (button-latch)", "3x5 footprint, 2 tall",
            "clear floor 3x5",
            new String[]{"1x repeater (4t)", "2x redstone dust", "1x lever", "1x button"},
            "Press once on, press once off — repeater lock trick."));
        m.put("edge_detector", new Template("edge_detector",
            "pulse edge detector (rising)", "1x3 footprint",
            "one dust run of 3",
            new String[]{"1x repeater (1t)", "1x redstone dust", "1x redstone torch"},
            "Turns a long signal into a clean 1-tick pulse."));
        m.put("hopper_clock", new Template("hopper_clock",
            "hopper clock (slow timer)", "2x2 footprint",
            "two hoppers facing each other",
            new String[]{"2x hopper", "1x comparator", "1x redstone dust", "items for timing"},
            "Item count sets the period — 22 items ≈ 1 item/second pass."));
        m.put("item_sorter", new Template("item_sorter",
            "item sorter row", "per-slot: 1x5 footprint",
            "chest bays below each hopper",
            new String[]{"1x hopper (named-item filter)", "1x comparator", "2x redstone dust", "1x repeater"},
            "One row per item type; comparator reads the filter hopper's fill."));
        m.put("bud_switch", new Template("bud_switch",
            "BUD switch (quasi-connectivity)", "2x2 footprint",
            "an observation target adjacent",
            new String[]{"1x sticky piston", "1x redstone dust"},
            "Piston updates on quasi-power — the observer-free detector."));
        return m;
    }

    /** Match a goal phrase to a template; null when nothing fits. */
    public static Template match(String goal) {
        if (goal == null || goal.isBlank()) return null;
        String g = goal.toLowerCase(java.util.Locale.ROOT);
        if (g.contains("3x3") && (g.contains("door") || g.contains("hidden"))) return LIBRARY.get("piston_door_3x3");
        if (g.contains("2x2") && g.contains("door")) return LIBRARY.get("piston_door_2x2");
        if (g.contains("flip") || g.contains("latch") || (g.contains("button") && g.contains("toggle")))
            return LIBRARY.get("t_flip_flop");
        // BUD before edge-detector: "quasi/BUD detector" must not be eaten
        // by the generic "detector" phrase.
        if (g.contains("bud") || g.contains("quasi")) return LIBRARY.get("bud_switch");
        if (g.contains("edge") || g.contains("pulse") || g.contains("detector")) return LIBRARY.get("edge_detector");
        if (g.contains("clock") || g.contains("timer")) return LIBRARY.get("hopper_clock");
        if (g.contains("sort")) return LIBRARY.get("item_sorter");
        if (g.contains("door")) return LIBRARY.get("piston_door_2x2"); // the closest default
        return null;
    }

    /** All templates (for the AI's prompt + list commands). */
    public static Map<String, Template> all() {
        return LIBRARY;
    }

    /** The DESIGNER-tier prompt block: the library's goals + constraints. */
    public static String promptBlock() {
        StringBuilder sb = new StringBuilder();
        sb.append("Circuit templates (BUILD_CIRCUIT): ");
        boolean first = true;
        for (Template t : LIBRARY.values()) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(t.goal()).append(" [").append(t.id()).append("]");
        }
        sb.append('\n');
        return sb.toString();
    }
}