package com.voidclient.ai;

import com.voidclient.config.VoidConfig;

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
 */
public final class ModelQualityGate {

    private ModelQualityGate() {}

    /** The redstone capability tiers, cumulative. */
    public enum Tier { KNOWLEDGE, VERIFIER, DESIGNER }

    /**
     * The highest tier the current model unlocks. Headless: KNOWLEDGE
     * (the safe floor — small models can't hallucinate their way past).
     */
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