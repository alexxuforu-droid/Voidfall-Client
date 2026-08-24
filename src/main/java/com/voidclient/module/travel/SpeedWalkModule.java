package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

public class SpeedWalkModule extends Module {
    public SpeedWalkModule() {
        super("Speed Walk", "Optimal sprint-jump timing for maximum ground speed (~5.6 m/s)", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("sprintJump", "Sprint Jump", "Chain sprint-jumps", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Speed Walk enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        if (!player.isOnGround()) return;
        // Optimal sprint-jump: sprint + jump when moving forward
        if (player.input.movementForward > 0.5) {
            player.setSprinting(true);
            if (getToggle("sprintJump")) {
                // Check head bump via ceiling
                var above = player.getBlockPos().up(2);
                if (client.world != null && client.world.getBlockState(above).isAir()) {
                    player.jump();
                }
            }
        }
    }
}
