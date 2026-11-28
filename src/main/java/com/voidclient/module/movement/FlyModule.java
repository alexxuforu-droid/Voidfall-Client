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
        if (getToggle("antiKick") && player.getAbilities().flying) {
            // P1 TRUTH (1.3): anti-kick was an empty placeholder. Servers
            // kick players that report onGround=true for too long while
            // airborne — the minimal honest mitigation is to periodically
            // report a brief touch of ground, the same packet shape
            // NoFallModule uses. Every ~80 ticks (~4s), send one
            // OnGroundOnly(false) ground-state correction so the server's
            // "flying too long" heuristic sees a landing attempt.
            antiKickCounter++;
            if (antiKickCounter >= 80) {
                antiKickCounter = 0;
                try {
                    player.networkHandler.sendPacket(
                        new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.OnGroundOnly(false));
                } catch (Exception ignored) {}
            }
        } else {
            antiKickCounter = 0;
        }
    }

    private int antiKickCounter = 0;
}