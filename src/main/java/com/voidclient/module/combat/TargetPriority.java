package com.voidclient.module.combat;

import net.minecraft.entity.LivingEntity;

import java.util.List;

/**
 * Target priority system (Phase 1.1): lets combat modules pick targets by
 * different strategies instead of always closest-first.
 */
public final class TargetPriority {

    public enum Mode {
        CLOSEST("Closest"),
        STRONGEST("Strongest"),
        WEAKEST("Weakest"),
        LOWEST_HP("Lowest HP");

        private final String label;

        Mode(String label) { this.label = label; }

        public String getLabel() { return label; }

        public static Mode fromLabel(String label) {
            for (Mode m : values()) {
                if (m.label.equalsIgnoreCase(label)) return m;
            }
            return CLOSEST;
        }
    }

    private TargetPriority() {}

    /**
     * Select the best target from a candidate list using the given strategy.
     *
     * @param candidates non-empty list of living entities near the player
     * @param reference  the player (distance reference)
     * @param mode       selection strategy
     * @return best candidate, or null if list is empty
     */
    public static <T extends LivingEntity> T select(List<T> candidates, LivingEntity reference, Mode mode) {
        if (candidates == null || candidates.isEmpty()) return null;

        T best = null;
        double bestScore = Double.MAX_VALUE;
        boolean maximize = false;

        switch (mode) {
            case STRONGEST -> {
                // Highest effective strength: max health + armor
                maximize = true;
            }
            default -> {}
        }

        for (T entity : candidates) {
            double score = score(entity, reference, mode);
            if (best == null) {
                best = entity;
                bestScore = score;
                continue;
            }
            if (maximize ? score > bestScore : score < bestScore) {
                best = entity;
                bestScore = score;
            }
        }

        return best;
    }

    private static double score(LivingEntity entity, LivingEntity reference, Mode mode) {
        return switch (mode) {
            case CLOSEST -> reference.squaredDistanceTo(entity);
            case STRONGEST -> entity.getMaxHealth()
                + entity.getArmor();
            case WEAKEST -> reference.squaredDistanceTo(entity)
                + entity.getMaxHealth(); // weak, but prefer close ones on tie
            case LOWEST_HP -> entity.getHealth();
        };
    }
}
