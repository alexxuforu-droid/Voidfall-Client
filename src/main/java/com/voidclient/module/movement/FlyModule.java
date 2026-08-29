package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

public class FlyModule extends Module {

    public FlyModule() {
        super("Fly", "Client-side fly with adjustable speed and creative-like abilities", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.slider("speed", "Speed", "Flight speed", 0.1f, 5.0f, 1.0f, 0.1f));
        addSetting(ModuleSetting.toggle("creative", "Creative Mode", "Allow free vertical flight via abilities.allowFlying", true));
        addSetting(ModuleSetting.toggle("antiKick", "Anti Kick", "Slow descent to avoid server-side anti-fly kick", true));
        addSetting(ModuleSetting.toggle("timerBoost", "Timer Boost", "Pair with Timer module for additional acceleration", false));
        addSetting(ModuleSetting.toggle("phaseOnLand", "Phase On Land", "Phase through the ground on landing", false));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Fly enabled");
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && getToggle("creative")) {
            player.getAbilities().allowFlying = true;
            player.getAbilities().flying = true;
        }
    }

    @Override
    public void onDisable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && getToggle("creative")) {
            if (!player.isCreative()) {
                player.getAbilities().allowFlying = false;
                player.getAbilities().flying = false;
            }
        }
    }

    @Override
    public void onTick() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        if (getToggle("antiKick") && !player.getAbilities().flying) {
            // Subtle downward motion to avoid server disconnect for being airborne too long.
            // This is a placeholder; vanilla clients typically use vanilla flight or anti-cheat bypass.
        }
    }
}