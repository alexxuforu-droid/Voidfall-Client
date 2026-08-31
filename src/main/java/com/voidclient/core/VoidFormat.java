package com.voidclient.core;

import java.util.Locale;

/**
 * GLASS_MARROW Vein 7 (WELD) — shared formatters.
 *
 * <p>HP formatting previously lived in five places with three different
 * precisions ({@code %.0f/%.0f} in HudOverlay / StatusUI / ESPRenderer,
 * {@code %.1f/%.1f} in the AI prompt). Same data, different render —
 * exactly the drift the consistency sweep exists to kill. New code uses
 * these helpers; the sweep replaces the stragglers.</p>
 *
 * <p>All methods are null-safe (null → the "unknown" placeholder) and
 * locale-pinned to {@code ROOT} so the decimal separator never flips
 * under a Turkish locale.</p>
 */
public final class VoidFormat {

    private VoidFormat() {}

    private static final String UNKNOWN = "?";

    /** HUD-style HP: whole numbers, e.g. "17/20". */
    public static String hp(float hp, float maxHp) {
        if (!finite(hp) || !finite(maxHp)) return UNKNOWN;
        return String.format(Locale.ROOT, "%.0f/%.0f", hp, maxHp);
    }

    /** AI-prompt-style HP: one decimal, e.g. "16.5/20.0". */
    public static String hpPrecise(float hp, float maxHp) {
        if (!finite(hp) || !finite(maxHp)) return UNKNOWN;
        return String.format(Locale.ROOT, "%.1f/%.1f", hp, maxHp);
    }

    /** HP as a percentage 0-100, whole numbers, e.g. "85%". */
    public static String hpPercent(float hp, float maxHp) {
        if (!finite(hp) || !finite(maxHp) || maxHp <= 0f) return UNKNOWN;
        return String.format(Locale.ROOT, "%.0f%%", 100f * hp / maxHp);
    }

    /** Millis as m:ss, e.g. 125_000 → "2:05". Sessions, cooldowns. */
    public static String duration(long millis) {
        if (millis < 0) return UNKNOWN;
        long s = millis / 1000L;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** Millis as compact human scale: "<1s", "5s", "2m", "3h", "2d". */
    public static String durationCompact(long millis) {
        if (millis < 0) return UNKNOWN;
        if (millis < 1000L) return "<1s";
        long s = millis / 1000L;
        if (s < 60) return s + "s";
        long m = s / 60;
        if (m < 60) return m + "m";
        long h = m / 60;
        if (h < 24) return h + "h";
        return (h / 24) + "d";
    }

    /** Percentage 0-100 with one decimal, e.g. "42.5%". */
    public static String pct(float fraction) {
        if (!finite(fraction)) return UNKNOWN;
        return String.format(Locale.ROOT, "%.1f%%", 100f * Math.max(0f, Math.min(1f, fraction)));
    }

    private static boolean finite(float v) {
        return v == v && v != Float.NEGATIVE_INFINITY && v != Float.POSITIVE_INFINITY;
    }
}