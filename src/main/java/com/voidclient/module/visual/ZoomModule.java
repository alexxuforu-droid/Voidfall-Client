package com.voidclient.module.visual;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;

/**
 * roadmap_v4 5.12 — Zoom: hold C, FOV lerps to target, sensitivity of the
 * moment preserved. Restores exactly on release/disable.
 */
public class ZoomModule extends Module {

    private boolean holding;
    private int originalFov = -1;

    public ZoomModule() {
        super("Zoom", "Hold C to zoom the camera smoothly", ModuleCategory.UTILITY);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("zoomFov", "Zoom FOV", "FOV while zoomed", 5, 60, 15));
    }

    @Override
    public void onEnable() {
        originalFov = -1;
    }

    @Override
    public void onDisable() {
        restore();
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.options == null || mc.getWindow() == null) return;
        boolean down = org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getHandle(),
            org.lwjgl.glfw.GLFW.GLFW_KEY_C) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (down && !holding) {
            holding = true;
            if (originalFov < 0) originalFov = mc.options.getFov().getValue();
        }
        if (!down && holding) {
            holding = false;
            restore();
            return;
        }
        if (holding) {
            int target = getNumber("zoomFov");
            int cur = mc.options.getFov().getValue();
            int nv = cur + Math.round((target - cur) * 0.3f);   // 0.2s-equivalent ease
            if (Math.abs(target - cur) < 1) nv = target;
            mc.options.getFov().setValue(nv);
        }
    }

    private void restore() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (originalFov >= 0 && mc != null && mc.options != null) {
            mc.options.getFov().setValue(originalFov);
            originalFov = -1;
        }
    }
}
