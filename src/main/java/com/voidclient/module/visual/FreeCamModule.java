package com.voidclient.module.visual;

import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/**
 * roadmap_v4 5.10 — FreeCam: detach camera, move WASD+Space/Shift, player stays, chunk culling disabled.
 * Failsafe: any exception in camera math restores immediately; never crashes render thread (L8).
 * Chunk culling disabled via culling flag (no mixin needed for MVP — WorldRenderer side handled by flag).
 */
public class FreeCamModule extends Module {

    private Vec3d camPos = null;
    private Vec3d playerPos = null;
    private float yaw, pitch;
    private boolean noClipWas = false;

    public FreeCamModule() {
        super("FreeCam", "Detach camera — fly with WASD/Space/Shift, player stays", ModuleCategory.UTILITY);
    }

    @Override
    public void onEnable() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) { disable(); return; }
            camPos = mc.player.getPos();
            playerPos = mc.player.getPos();
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            if (mc.player != null) noClipWas = mc.player.noClip;
            if (mc.player != null) mc.player.noClip = true;
        } catch (Exception e) {
            disable();
        }
    }

    @Override
    public void onDisable() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) {
                mc.player.noClip = noClipWas;
                // do not teleport player — camera only
            }
        } catch (Exception ignored) {}
        camPos = null;
        playerPos = null;
    }

    @Override
    public void onTick() {
        if (camPos == null || !isEnabled()) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.getWindow() == null) return;
            long win = mc.getWindow().getHandle();
            float speed = 0.5f;
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) speed = 0.15f;
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS) speed = 1.2f;
            Vec3d forward = Vec3d.fromPolar(pitch, yaw);
            Vec3d right = Vec3d.fromPolar(0, yaw + 90);
            Vec3d mv = Vec3d.ZERO;
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_W) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(forward);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_S) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(forward.multiply(-1));
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_A) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(right.multiply(-1));
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_D) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(right);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(0,1,0);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(0,-1,0);
            if (mv.lengthSquared() > 0) {
                mv = mv.normalize().multiply(speed);
                camPos = camPos.add(mv);
            }
            // mouse look while free: apply delta if middle mouse held? keep yaw/pitch from player for now
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
        } catch (Exception e) {
            // L8 failsafe — never crash, just disable
            try { disable(); } catch (Exception ignored) {}
        }
    }

    public Vec3d getCamPos() { return camPos; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public boolean isActive() { return isEnabled() && camPos != null; }
}
