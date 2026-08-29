package com.voidclient.build;

import net.minecraft.util.math.BlockPos;

/**
 * Lightweight wand-selection holder (1:1 with the deleted build-system classes).
 * Restored after Phase 0 cleanup so existing world-renderer / in-game-hud mixins
 * can compile. All methods are no-ops or return safe defaults — the building
 * modules that used to drive this were removed in the b65 refactor.
 */
public final class WandSelection {
    private static final WandSelection I = new WandSelection();

    public static WandSelection getInstance() { return I; }

    private WandSelection() {}

    public boolean hasSelection() { return false; }
    public BlockPos getMinCorner() { return BlockPos.ORIGIN; }
    public BlockPos getMaxCorner() { return BlockPos.ORIGIN; }
}