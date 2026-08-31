package com.voidclient.module.visual;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.client.MinecraftClient;

/**
 * roadmap_v4 5.11 — Fullbright v2: gamma 16 (not the old gentle boost).
 * Original gamma restored exactly on disable.
 */
public class FullbrightV2Module extends Module {

    private double originalGamma = -1;

    public FullbrightV2Module() {
        super("Fullbright V2", "Pushes the gamma option to 16 so caves and night are fully lit without torches; remembers your previous gamma on enable, re-asserts it every tick in case the options screen or another mod resets it, and restores the original value on disable", ModuleCategory.VISUAL);
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.options == null) return;
        originalGamma = mc.options.getGamma().getValue();
        mc.options.getGamma().setValue(16.0);
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (originalGamma >= 0 && mc != null && mc.options != null) {
            mc.options.getGamma().setValue(originalGamma);
        }
        originalGamma = -1;
    }

    @Override
    public void onTick() {
        // re-assert gamma — other mods / options screen may reset it while active
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null && mc.options.getGamma().getValue() < 16.0) {
            mc.options.getGamma().setValue(16.0);
        }
    }
}
