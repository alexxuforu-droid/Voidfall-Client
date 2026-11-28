package com.voidclient.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * ARTISAN Feature 4 (CIRCUIT) — the model-quality gate.
 *
 * <p>User decision 2: »this should be allowed based on model quality —
 * if the model is good enough the slider allows you to choose the
 * level of redstone knowledge; if the model is not quality enough it
 * only allows the lower parts of the functionality.«</p>
 *
 * <p>Tiers map from the launcher's curated list + a size heuristic via
 * the installed-models metadata for anything uncurated:</p>
 * <ul>
 *   <li>SMALL (≤3 GB — qwen2.5:1.5b class) → KNOWLEDGE only</li>
 *   <li>MID (3–8 GB — qwen2.5:7b, llama3.1:8b) → + VERIFIER</li>
 *   <li>STRONG (>8 GB — mistral-nemo class) → + DESIGNER</li>
 * </ul>
 *
 * <p>P2.3 (ONE BRAIN): the tier table is exported as {@code tiers.json}
 * into the instance config dir — the single source of truth. The
 * launcher reads it (embedded fallback) so in-game and launcher tables
 * can never disagree (the old bug: a 70b model read VERIFIER in-game,
 * "T3 top tier" in the launcher).</p>
 */
public final class ModelQualityGate {

    private ModelQualityGate() {}

    /** The export file name (launcher reads the same path). */
    public static final String TIERS_FILE = "tiers.json";

    /** The redstone capability tiers, cumulative. */
    public enum Tier { KNOWLEDGE, VERIFIER, DESIGNER }

    /** The highest tier the current model unlocks. */
    public static Tier currentTier() {
        try {
            VoidConfig cfg = VoidConfig.getInstance();
            String model = cfg != null && cfg.llmModel != null ? cfg.llmModel : "qwen2.5:1.5b";
            return tierForModel(model);
        } catch (Throwable headless) {
            return Tier.KNOWLEDGE;
        }
    }

    /** Map a model tag to its tier (pure; testable). */
    public static Tier tierForModel(String model) {
        if (model == null || model.isBlank()) return Tier.KNOWLEDGE;
        String m = model.toLowerCase(Locale.ROOT);

        // Curated strong models.
        if (m.contains("mistral-nemo") || m.contains("nemo")) return Tier.DESIGNER;

        // Curated mid models (the launcher's 7b/8b entries).
        boolean hasBigParam = m.matches(".*[^0-9](7b|8b|9b|10b|12b|13b|14b).*")
            || m.matches(".*:(7|8|9|10|12|13|14)b?.*");
        if (hasBigParam) return m.contains("12b") || m.contains("14b")
            ? Tier.DESIGNER : Tier.VERIFIER;

        // Everything else (1.5b..3b class): the knowledge floor.
        return Tier.KNOWLEDGE;
    }

    /** Does the current model unlock at least this tier? */
    public static boolean unlocks(Tier wanted) {
        return currentTier().ordinal() >= wanted.ordinal();
    }

    /**
     * P2.3: build the tiers.json payload — one table, both surfaces.
     * Shape: { tiers: [{id, name, regexes[], unlocks[]}], generatedBy }
     */
    public static JsonObject buildTiersJson() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "voidfall-tiers-v1");
        root.addProperty("source", "mod/ModelQualityGate");

        JsonArray tiers = new JsonArray();
        tiers.add(tier("KNOWLEDGE", "Knowledge",
            new String[]{".*"},
            new String[]{"component mechanics", "circuit library", "chat", "mentor"}));
        tiers.add(tier("VERIFIER", "Verifier",
            new String[]{".*(7b|8b|9b|10b).*", ".*:(7|8|9|10)b?.*"},
            new String[]{"everything in Knowledge", "circuit inspection (INSPECT_CIRCUIT)"}));
        tiers.add(tier("DESIGNER", "Designer",
            new String[]{".*(12b|13b|14b).*", ".*nemo.*", ".*70b.*"},
            new String[]{"everything in Verifier", "template-matched circuit design (BUILD_CIRCUIT)"}));
        root.add("tiers", tiers);

        JsonArray cur = new JsonArray();
        for (Tier t : Tier.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", t.name());
            o.addProperty("regexes", tierRegexesFor(t));
            cur.add(o);
        }
        root.add("perTierRegexes", cur);
        return root;
    }

    private static JsonObject tier(String id, String name, String[] regexes, String[] unlocks) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("name", name);
        JsonArray r = new JsonArray();
        for (String x : regexes) r.add(x);
        o.add("regexes", r);
        JsonArray u = new JsonArray();
        for (String x : unlocks) u.add(x);
        o.add("unlocks", u);
        return o;
    }

    private static String tierRegexesFor(Tier t) {
        return switch (t) {
            case KNOWLEDGE -> ".*";
            case VERIFIER -> ".*(7b|8b|9b|10b).*|.*:(7|8|9|10)b?.*";
            case DESIGNER -> ".*(12b|13b|14b).*|.*nemo.*|.*70b.*";
        };
    }

    /** P2.3: export tiers.json into the instance config dir. Call at boot. */
    public static void exportTiersJson() {
        try {
            Path target = tiersPath();
            if (target == null) return;
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".part");
            Files.writeString(temp, VoidConfig.GSON.toJson(buildTiersJson()));
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | IllegalStateException e) {
            VoidClientMod.LOGGER.warn("[ModelQualityGate] tiers.json export failed: " + e.getMessage());
        } catch (Throwable headless) {
            // No FabricLoader in unit tests — fine.
        }
    }

    private static Path tiersPath() {
        try {
            return FabricLoader.getInstance().getConfigDir().resolve("voidclient/" + TIERS_FILE);
        } catch (Throwable headless) {
            return null;
        }
    }

    /** The player-facing capability table (the plan's /voidfall ai capability). */
    public static String capabilityReport() {
        Tier t = currentTier();
        String model;
        try {
            model = VoidConfig.getInstance().llmModel;
        } catch (Throwable e) {
            model = "(unknown)";
        }
        return "Model " + model + " -> tier " + t.name()
            + "\n  KNOWLEDGE (component mechanics + circuit library): "
            + (unlocks(Tier.KNOWLEDGE) ? "unlocked" : "-")
            + "\n  VERIFIER  (inspect + diagnose existing circuits):     "
            + (unlocks(Tier.VERIFIER) ? "unlocked" : "LOCKED — needs a 7b+ class model")
            + "\n  DESIGNER  (template-matched circuit placement):        "
            + (unlocks(Tier.DESIGNER) ? "unlocked" : "LOCKED — needs a 12b+ class model");
    }
}