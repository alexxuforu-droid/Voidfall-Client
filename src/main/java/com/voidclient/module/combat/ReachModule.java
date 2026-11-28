package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

public class ReachModule extends Module {
    public ReachModule() {
        super("Reach", "Extend interaction range within server limits (3.0->3.5)", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("reach", "Reach", "Extended reach (3.0-3.5, 0.05 steps)", 30, 35, 33));
        addSetting(ModuleSetting.toggle("onlyCombat", "Only Combat", "Only extend for entity attacks", true));
        addSetting(ModuleSetting.toggle("hitThroughWalls", "Hit Through Walls", "Allow hitting through walls (uses RaycastContext ignore)", false));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Reach enabled: " + getNumber("reach")/10.0); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        double reach = getNumber("reach") / 10.0; // 3.3
        if (reach > 3.5) reach = 3.5;
        if (reach < 3.0) reach = 3.0;
        // Note: actual reach extension is via mixin on PlayerEntity.getBlockInteractionRange / getEntityInteractionRange
        // This module just holds the config; mixin reads getReach()
        // We also handle packet-level extension for entity interaction beyond vanilla 3.0
        if (getToggle("onlyCombat")) {
            // Only apply when targeting entity — checked in mixin
        }
    }

    public double getReach() {
        try {
            double base = getNumber("reach") / 10.0;
            // 5.1.0: the power ladder raises the ceiling — P1 = setting
            // (3.0-3.5), P3 = 4.0, P5 = 4.5. The old hard 3.5 cap is the
            // ceiling at P1 only; godlike power reaches further.
            double extra = (powerScaleF(1.0f, 0.5f) - 1.0f) * 0.25; // 0 .. 1.0
            return Math.min(4.5, base + extra);
        } catch (Exception e) { return 3.0; }
    }
}
