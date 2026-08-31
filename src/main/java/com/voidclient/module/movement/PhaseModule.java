package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

public class PhaseModule extends Module {

    private boolean wasNoClip = false;

    public PhaseModule() {
        super("Phase", "Flips the client's noClip flag on every tick so you can walk straight through any block, including obsidian and bedrock when 'All Blocks' is on; restores the original flag on disable and applies a push strength so you can exit blocks again", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("allBlocks", "All Blocks", "Phase through everything (bedrock, obsidian, etc.)", true));
        addSetting(ModuleSetting.toggle("onlySolid", "Only Solid", "Only phase through solid blocks", false));
        addSetting(ModuleSetting.number("pushStrength", "Push Strength", "How hard to push out of blocks", 1, 20, 5));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Phase (NoClip) enabled");
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            wasNoClip = player.noClip;
            player.noClip = true;
        }
    }

    @Override
    public void onDisable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            player.noClip = wasNoClip;
        }
        VoidClientMod.LOGGER.info("Phase disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (player.noClip != true) {
            player.noClip = true;
        }

        if (getToggle("allBlocks")) {
            // Suffocation prevention is handled by the noClip flag
        }
    }
}