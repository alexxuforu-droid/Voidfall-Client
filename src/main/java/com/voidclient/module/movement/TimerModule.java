package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;

public class TimerModule extends Module {

    private float originalSpeed = 1.0f;
    private float targetSpeed = 1.0f;

    public TimerModule() {
        super("Timer", "Game speed manipulation (0.1x - 50x)", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.slider("speed", "Speed", "Game speed multiplier", 0.1f, 50.0f, 1.0f, 0.1f));
        addSetting(ModuleSetting.toggle("affectMovement", "Affect Movement", "Apply timer to player movement", true));
        addSetting(ModuleSetting.toggle("affectBreak", "Affect Block Breaking", "Apply timer to mining speed", true));
        addSetting(ModuleSetting.toggle("affectCooldown", "Affect Attack Cooldown", "Apply timer to attack speed", true));
        addSetting(ModuleSetting.toggle("smooth", "Smooth Transitions", "Lerp speed changes", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Timer enabled: " + getSlider("speed") + "x");
        originalSpeed = 1.0f;
        targetSpeed = getSlider("speed");
    }

    @Override
    public void onDisable() {
        targetSpeed = originalSpeed;
        VoidClientMod.LOGGER.info("Timer disabled, reset to " + originalSpeed + "x");
    }

    @Override
    public void onTick() {
        targetSpeed = getSlider("speed");
        
        if (getToggle("smooth")) {
            float currentSpeed = getSpeed();
            float newSpeed = currentSpeed + (targetSpeed - currentSpeed) * 0.1f;
            // Timer is applied via mixin on tick loop
        }
    }

    public float getSpeed() {
        return getSlider("speed");
    }

    public float getOriginalSpeed() {
        return originalSpeed;
    }

    public float getTargetSpeed() {
        return targetSpeed;
    }
}