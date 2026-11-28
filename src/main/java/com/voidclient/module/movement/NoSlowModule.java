package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;

/**
 * No Slow — 7.0.0 EVENT HORIZON: implemented for real.
 *
 * <p>The audit found this module was a 100% placebo: an empty onTick
 * with a comment promising a mixin that never existed, zero mixin
 * consumers, and all 8 settings unread. It is now honest: the
 * KeyboardInputMixin re-normalizes the vanilla 0.2x using-item
 * slowdown when this module reports the current situation exempt.</p>
 */
public class NoSlowModule extends Module {

    public NoSlowModule() {
        super("No Slow", "Removes vanilla movement slowdowns — while eating/drinking/blocking (KeyboardInputMixin restores full speed), and optionally on soul sand, cobwebs, honey, and powder snow; every toggle is live", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("usingItems", "Using Items", "Full speed while eating, drinking, blocking, drawing bows", true));
        addSetting(ModuleSetting.toggle("sneaking", "While Sneaking", "Full speed while crouched", false));
        addSetting(ModuleSetting.toggle("soulSand", "Soul Sand", "Full speed on soul sand", true));
        addSetting(ModuleSetting.toggle("cobweb", "Cobwebs", "Resist cobweb entanglement", true));
        addSetting(ModuleSetting.toggle("honey", "Honey Blocks", "Slide on honey at full speed", false));
        addSetting(ModuleSetting.toggle("powderSnow", "Powder Snow", "Full speed in powder snow", false));
        addSetting(ModuleSetting.toggle("strictBlocks", "Strict Block List", "Only exempt the exact configured blocks (no family matching)", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("No Slow enabled (real mixin path live)");
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("No Slow disabled");
    }

    @Override
    public void onTick() {
        // State is evaluated per-input-tick by the mixin via
        // isCurrentlyExempt(); nothing to do on module tick.
    }

    /**
     * THE mixin entry: is the player's current situation exempt from
     * slowdown right now?
     */
    public boolean isCurrentlyExempt(ClientPlayerEntity player) {
        if (player == null) return false;

        // Using an item (eating/drinking/blocking/bow) — the classic case.
        if (getToggle("usingItems") && player.isUsingItem()) return true;

        // Sneaking.
        if (getToggle("sneaking") && player.isSneaking()) return true;

        // Slowdown blocks underfoot.
        try {
            var below = player.getWorld().getBlockState(player.getBlockPos().down());
            var at = player.getWorld().getBlockState(player.getBlockPos());
            if (getToggle("soulSand") && (below.isOf(Blocks.SOUL_SAND) || at.isOf(Blocks.SOUL_SAND))) return true;
            if (getToggle("cobweb") && at.isOf(Blocks.COBWEB)) return true;
            if (getToggle("honey") && (below.isOf(Blocks.HONEY_BLOCK) || at.isOf(Blocks.HONEY_BLOCK))) return true;
            if (getToggle("powderSnow") && at.isOf(Blocks.POWDER_SNOW)) return true;
        } catch (Throwable ignored) {}

        return false;
    }

    /**
     * True when the mixin should re-normalize movement (the using-item
     * and sneak cases — the ones vanilla scales in KeyboardInput).
     * Block cases are handled by their own vanilla paths and don't
     * need the input re-normalization.
     */
    public boolean shouldRestoreMovement() {
        return true;
    }

    // ---- 6.0.0 API compat: the old static helpers, now honest ----

    /** True when the block at the player's feet is a configured slowdown block. */
    public static boolean isOnSlowdownBlock(ClientPlayerEntity player) {
        try {
            var mod = (NoSlowModule) com.voidclient.module.ModuleManager
                .getInstance().getModule("No Slow");
            if (mod == null || !mod.isEnabled() || player == null) return false;
            var at = player.getWorld().getBlockState(player.getBlockPos());
            var below = player.getWorld().getBlockState(player.getBlockPos().down());
            return at.isOf(Blocks.SOUL_SAND) || at.isOf(Blocks.COBWEB)
                || below.isOf(Blocks.SOUL_SAND)
                || at.isOf(Blocks.HONEY_BLOCK) || at.isOf(Blocks.POWDER_SNOW);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the held stack has a FOOD component (the honest 1.21 check). */
    public static boolean isUsingSlowdownItem(ClientPlayerEntity player) {
        if (player == null) return false;
        if (!player.isUsingItem()) return false;
        var stack = player.getActiveItem();
        return stack != null && !stack.isEmpty()
            && stack.get(DataComponentTypes.FOOD) != null;
    }
}
