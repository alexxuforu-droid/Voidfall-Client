package com.voidclient.ui.render;

import com.voidclient.config.VoidConfig;

/**
 * GLASS_MARROW Vein 5 (PALM) — the accessibility palette.
 *
 * <p>~8% of male players can't distinguish the OK-green from the
 * ERROR-red. When {@code visuals.colorMode == "colorblind"} every
 * SIGNAL color routed through {@link #signal(int)} is remapped to a
 * deuteranopia-safe trio:</p>
 * <ul>
 *   <li>OK green → teal {@code #00C8B4}</li>
 *   <li>ERROR red → magenta {@code #FF6F91}</li>
 *   <li>WARN yellow → orange {@code #FF9F1C}</li>
 * </ul>
 *
 * <p>Non-signal colors (text, surfaces, lines) pass through untouched —
 * only semantic signals get remapped, so the brand stays the brand.
 * High-contrast mode ("highcontrast") instead BRIGHTENS the three
 * signals toward pure white-adjacent hues for low-vision players.</p>
 *
 * <p>Usage: wrap signal colors at their use site:
 * {@code AccessibilityPalette.signal(VoidRender.OK)}. The HP bar,
 * module status glyphs, and notification colors all route through it.</p>
 */
public final class AccessibilityPalette {

    private AccessibilityPalette() {}

    // The deuteranopia-safe remap (from the plan).
    public static final int CB_OK   = 0xFF00C8B4; // green  -> teal
    public static final int CB_ERR  = 0xFFFF6F91; // red    -> magenta
    public static final int CB_WARN = 0xFFFF9F1C; // yellow -> orange

    // High-contrast variants: same hues, pushed toward full brightness.
    public static final int HC_OK   = 0xFF3BFFB0;
    public static final int HC_ERR  = 0xFFFF8FA6;
    public static final int HC_WARN = 0xFFFFC24D;

    /** The brand cyan is already colorblind-safe; identity. */
    public static int brand(int accent) {
        return accent;
    }

    /**
     * Remap a signal color for the active color mode. Pass one of the
     * VoidRender signal constants (OK / WARN / ERROR). ACCENT passes
     * through unchanged (cyan is deuteranopia-safe).
     */
    public static int signal(int color) {
        VoidConfig.VisualConfig visuals = currentVisuals();
        if (visuals == null) return color;
        if (visuals.isColorblind()) {
            if (color == VoidRender.OK)   return CB_OK;
            if (color == VoidRender.ERROR) return CB_ERR;
            if (color == VoidRender.WARN) return CB_WARN;
        } else if (visuals.isHighContrastExtra()) {
            if (color == VoidRender.OK)   return HC_OK;
            if (color == VoidRender.ERROR) return HC_ERR;
            if (color == VoidRender.WARN) return HC_WARN;
        }
        return color;
    }

    /**
     * SILK_LACQUER Wave 4 (SIGHT): palette-aware §-code remapping. Chat-code
     * strings (§a green, §c red, §e yellow) carry signal colors that
     * colorblind mode must translate AT THE DRAW BOUNDARY — screen code can't
     * be rewritten at every literal, so this remaps the code CHAR itself.
     *
     * <p>Mapping (deuteranopia): §a→§b (OK green renders as the safe cyan),
     * §c→§d (ERROR red renders as magenta), §e stays visually distinct in
     * colorblind mode but shifts toward the CB_WARN orange via the §6 lane.
     * High-contrast mode uses the same lanes (vanilla's bright variants).</p>
     */
    public static char code(char formattingCode) {
        VoidConfig.VisualConfig visuals = currentVisuals();
        if (visuals == null) return formattingCode;
        if (visuals.isColorblind()) {
            return switch (formattingCode) {
                case 'a' -> 'b'; // OK  green  -> brand cyan (safe)
                case 'c' -> 'd'; // ERR red    -> magenta
                case 'e' -> '6'; // WARN yellow -> gold-orange lane
                default -> formattingCode;
            };
        }
        // High-contrast mode keeps vanilla codes: §a/§c/§e are already
        // vanilla-bright; the HC palette applies to the panel ACCENTS,
        // not to text lanes (HC token path).
        return formattingCode;
    }

    private static VoidConfig.VisualConfig currentVisuals() {
        try {
            VoidConfig cfg = VoidConfig.getInstance();
            return cfg == null ? null : cfg.visuals;
        } catch (Throwable headless) {
            return null;
        }
    }
}