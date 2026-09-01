package com.voidclient.feature.ornament;

import com.voidclient.ai.actions.AreaSampler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * ARTISAN Feature 3 (ORNAMENT) — the build detailer.
 *
 * <p>»Inspect the environment and then tell you — or on its own add
 * details.« The detail engine is PURE LOGIC over the HANDS census:
 * five rules propose concrete block placements; the autonomy slider
 * (user decision 1) decides what happens to the proposals.</p>
 *
 * <p>The rules (each independently testable, no world needed):</p>
 * <ol>
 *   <li>RIM — the top edge of walls gets a contrast band</li>
 *   <li>TRIM — corners get the darkest material in the census</li>
 *   <li>FLOOR — >60% single-material floors get a 15% variation mix</li>
 *   <li>LIGHT — bare regions get a lantern</li>
 *   <li>SYMMETRY — mirrored regions copy the richer side (proposed as
 *       a description; placement is the player's or AUTO's call)</li>
 * </ol>
 */
public final class DetailEngine {

    private DetailEngine() {}

    /** One proposed change. */
    public record Proposal(String rule, String block, String where, String why) {}

    /** The autonomy slider (user decision 1). */
    public enum DetailLevel { TELL, SUGGEST, AUTO }

    // ---------------- rule inputs ----------------

    /** A tiny material stat the rules consume (derived from the census). */
    record MaterialStat(String id, int count) {}

    static List<MaterialStat> sortedStats(Map<String, Integer> materials) {
        List<MaterialStat> out = new ArrayList<>();
        materials.forEach((k, v) -> out.add(new MaterialStat(k, v)));
        out.sort(Comparator.comparingInt(MaterialStat::count).reversed());
        return out;
    }

    // ---------------- the five rules (pure) ----------------

    /**
     * RULE 1 RIM: the top edge of the dominant wall material gets a band
     * of the SECOND-most-common material (contrast without invention —
     * it uses materials already on site).
     */
    static List<Proposal> ruleRim(List<MaterialStat> stats) {
        List<Proposal> out = new ArrayList<>();
        if (stats.size() < 2) return out;
        String wall = stats.get(0).id();
        String contrast = stats.get(1).id();
        out.add(new Proposal("RIM", contrast,
            "top edge of every " + shortName(wall) + " wall",
            "a " + shortName(contrast) + " cap band frames the structure"));
        return out;
    }

    /**
     * RULE 2 TRIM: corners get the DARKEST plausible material in the census
     * (deepest-dye heuristic: the least-common structural block).
     */
    static List<Proposal> ruleTrim(List<MaterialStat> stats) {
        List<Proposal> out = new ArrayList<>();
        // Skip air first (censuses include it).
        List<MaterialStat> structural = stats.stream()
            .filter(s -> !s.id.contains("air"))
            .toList();
        if (structural.size() < 3) return out;
        String darkest = structural.get(structural.size() - 1).id();
        out.add(new Proposal("TRIM", darkest,
            "all four vertical corners",
            "corner posts in " + shortName(darkest) + " anchor the silhouette"));
        return out;
    }

    /**
     * RULE 3 FLOOR: if one material is >60% of the floor census, propose a
     * 15% inlay of the runner-up.
     */
    static List<Proposal> ruleFloor(List<MaterialStat> stats) {
        List<Proposal> out = new ArrayList<>();
        if (stats.size() < 2) return out;
        int total = 0;
        for (MaterialStat s : stats) total += s.count();
        if (total == 0) return out;
        MaterialStat dom = stats.get(0);
        if (dom.count() > total * 0.6) {
            String accent = stats.get(1).id();
            out.add(new Proposal("FLOOR", accent,
                "15% of the " + shortName(dom.id()) + " floor area, scattered",
                "breaks the monotony — a cobble-in-plains look"));
        }
        return out;
    }

    /**
     * RULE 4 LIGHT: each bare region (from the census) gets a lantern —
     * placed on the region's floor center, styled by the brand.
     */
    static List<Proposal> ruleLight(int bareRegions) {
        List<Proposal> out = new ArrayList<>();
        for (int i = 0; i < Math.min(bareRegions, 4); i++) {
            out.add(new Proposal("LIGHT", "minecraft:lantern",
                "center of bare region " + (i + 1),
                "an empty 3x3x3 pocket deserves a light"));
        }
        return out;
    }

    /**
     * RULE 5 SYMMETRY: the census summary notes material variety — a big
     * gap between the top two suggests an unfinished wing. Proposed as a
     * DESCRIPTION (mirror the richer side), not coordinates.
     */
    static List<Proposal> ruleSymmetry(List<MaterialStat> stats) {
        List<Proposal> out = new ArrayList<>();
        if (stats.size() < 2) return out;
        int a = stats.get(0).count();
        int b = stats.get(1).count();
        // One material at 4x the next = a half-finished build.
        if (b > 0 && a / b >= 4) {
            out.add(new Proposal("SYMMETRY", stats.get(1).id(),
                "the sparse wing",
                "the " + shortName(stats.get(1).id()) + " side looks unfinished — mirror the "
                    + shortName(stats.get(0).id()) + " side for balance"));
        }
        return out;
    }

    // ---------------- the engine ----------------

    /** Run all five rules over a census. Pure; headless-safe (null -> empty). */
    public static List<Proposal> propose(AreaSampler.Census census) {
        List<Proposal> out = new ArrayList<>();
        if (census == null) return out;
        List<MaterialStat> stats = sortedStats(census.materials());
        out.addAll(ruleRim(stats));
        out.addAll(ruleTrim(stats));
        out.addAll(ruleFloor(stats));
        out.addAll(ruleLight(census.bareRegions()));
        out.addAll(ruleSymmetry(stats));
        return out;
    }

    /** The TELL-level narrative: proposals as mentor-style prose. */
    public static String narrate(List<Proposal> proposals) {
        if (proposals == null || proposals.isEmpty()) {
            return "The area reads as complete — no changes I'd suggest.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Here's what I'd add:\n");
        for (int i = 0; i < proposals.size(); i++) {
            Proposal p = proposals.get(i);
            sb.append(i + 1).append(". ").append(p.why())
              .append(" — ").append(shortName(p.block()))
              .append(" at ").append(p.where()).append(".\n");
        }
        return sb.toString();
    }

    /** A block id's short name ("minecraft:oak_planks" -> "oak planks"). */
    static String shortName(String id) {
        if (id == null) return "block";
        String s = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return s.replace('_', ' ');
    }
}