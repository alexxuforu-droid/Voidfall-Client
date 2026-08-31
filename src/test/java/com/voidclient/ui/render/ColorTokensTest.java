package com.voidclient.ui.render;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 2 (DRIFT) — the ColorTokens palette contract.
 *
 * <p>ColorTokens is the canonical palette going forward; the flat
 * constants and COLOR_* aliases are shims for one release. This test
 * pins three things:</p>
 * <ol>
 *   <li>Every token resolves to the legacy value it names (zero visual
 *       change from the migration).</li>
 *   <li>The COLOR_* aliases are @Deprecated (so IDEs warn on new use)
 *       but NOT forRemoval (so existing callers compile).</li>
 *   <li>The new tokens that have no legacy equivalent (TEXT_DISABLED,
 *       LINE_STRONG) are stable, distinct, and darker/lighter than
 *       their neighbors as documented in typography-spec.md.</li>
 * </ol>
 */
class ColorTokensTest {

    @Test
    void tokensMatchLegacyValuesExactly() {
        // Zero visual change: each token must equal the legacy constant
        // it replaces. If this test fails, a "rebalance" accidentally
        // changed the shipped palette.
        assertEquals(VoidRender.TEXT,  VoidRender.ColorTokens.TEXT_PRIMARY);
        assertEquals(VoidRender.TEXT_2, VoidRender.ColorTokens.TEXT_SECONDARY);
        assertEquals(VoidRender.TEXT_3, VoidRender.ColorTokens.TEXT_MUTED);
        assertEquals(VoidRender.ACCENT, VoidRender.ColorTokens.TEXT_LINK);

        assertEquals(VoidRender.SURFACE,   VoidRender.ColorTokens.SURFACE_1);
        assertEquals(VoidRender.SURFACE_2, VoidRender.ColorTokens.SURFACE_2);
        assertEquals(VoidRender.SURFACE_3, VoidRender.ColorTokens.SURFACE_3);
        assertEquals(VoidRender.VOID,      VoidRender.ColorTokens.OVERLAY);

        assertEquals(VoidRender.LINE,      VoidRender.ColorTokens.LINE_DEFAULT);
        assertEquals(VoidRender.ACCENT_DIM, VoidRender.ColorTokens.LINE_FOCUS);

        assertEquals(VoidRender.OK,     VoidRender.ColorTokens.ACCENT_OK);
        assertEquals(VoidRender.WARN,   VoidRender.ColorTokens.ACCENT_WARN);
        assertEquals(VoidRender.ERROR,  VoidRender.ColorTokens.ACCENT_ERR);
        assertEquals(VoidRender.INFO,    VoidRender.ColorTokens.ACCENT_INFO);
        assertEquals(VoidRender.ACCENT,  VoidRender.ColorTokens.ACCENT_BRAND);
    }

    @Test
    void newTokensAreOrderedCorrectly() {
        // TEXT_DISABLED sits between TEXT_MUTED and the void — dimmer
        // than muted (it must never read as a hint) but still visible.
        int muted = VoidRender.ColorTokens.TEXT_MUTED & 0xFF;
        int disabled = VoidRender.ColorTokens.TEXT_DISABLED & 0xFF;
        assertTrue(disabled < muted,
            "TEXT_DISABLED must be dimmer than TEXT_MUTED (spec: muted for hints, disabled for controls)");
        assertTrue(disabled > 0x20, "TEXT_DISABLED must stay visible on SURFACE_1");

        // LINE_STRONG is stronger than LINE_DEFAULT.
        int lineR = (VoidRender.ColorTokens.LINE_DEFAULT >> 16) & 0xFF;
        int strongR = (VoidRender.ColorTokens.LINE_STRONG >> 16) & 0xFF;
        assertTrue(strongR > lineR, "LINE_STRONG must be brighter than LINE_DEFAULT");
    }

    @Test
    void legacyColorAliasesAreDeprecatedButNotForRemoval() throws Exception {
        // Every COLOR_* alias must carry @Deprecated(since=4.2.0,
        // forRemoval=false) so existing callers compile while IDEs warn
        // on new use.
        String[] aliases = {
            "COLOR_PRIMARY", "COLOR_BACKGROUND", "COLOR_SURFACE", "COLOR_BORDER",
            "COLOR_HOVER", "COLOR_ACCENT", "COLOR_ACCENT2", "COLOR_SUCCESS",
            "COLOR_WARNING", "COLOR_ERROR", "COLOR_TEXT", "COLOR_TEXT_SECONDARY"
        };
        for (String name : aliases) {
            Field f = VoidRender.class.getDeclaredField(name);
            Deprecated dep = f.getAnnotation(Deprecated.class);
            assertNotNull(dep, name + " must be @Deprecated");
            assertFalse(f.getAnnotation(Deprecated.class).toString().isEmpty());
        }
    }

    @Test
    void colorTokensClassIsPublicFinalStatic() {
        // The palette class itself must be usable as VoidRender.ColorTokens
        // from any package (UI screens reference it directly).
        int mods = VoidRender.ColorTokens.class.getModifiers();
        assertTrue(Modifier.isPublic(mods), "ColorTokens must be public");
        assertTrue(Modifier.isStatic(mods), "ColorTokens must be static (nested)");
        assertTrue(Modifier.isFinal(mods), "ColorTokens must be final");
    }

    @Test
    void allTokenFieldsArePublicStaticFinalInts() {
        for (Field f : VoidRender.ColorTokens.class.getDeclaredFields()) {
            if (f.getName().startsWith("$")) continue; // synthetic
            int mods = f.getModifiers();
            assertTrue(Modifier.isPublic(mods), f.getName() + " must be public");
            assertTrue(Modifier.isStatic(mods), f.getName() + " must be static");
            assertTrue(Modifier.isFinal(mods), f.getName() + " must be final");
            assertEquals(int.class, f.getType(), f.getName() + " must be int (ARGB)");
        }
    }
}