package com.voidclient.module.visual;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PacketInterceptor;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public class FreecamModule extends Module {

    private Vec3d camPos = null;
    private Vec3d playerPos = null;
    private float yaw = 0, pitch = 0;
    private boolean wasNoClip = false;
    private boolean wasFlying = false;
    private double originalY = 0;

    public FreecamModule() {
        super("Freecam", "Detach camera - fly through walls, mine remotely, player stays", ModuleCategory.VISUAL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("speed", "Speed", "Camera movement speed", 1, 20, 5));
        addSetting(ModuleSetting.number("fastSpeed", "Fast Speed", "Speed with Ctrl held", 5, 50, 20));
        addSetting(ModuleSetting.toggle("remoteMine", "Remote Mine", "Break blocks at camera position", true));
        addSetting(ModuleSetting.toggle("remotePlace", "Remote Place", "Place blocks at camera position", false));
        addSetting(ModuleSetting.toggle("noClip", "NoClip", "Camera passes through blocks", true));
        addSetting(ModuleSetting.toggle("renderPlayer", "Render Player", "Show player body in freecam", true));
        addSetting(ModuleSetting.toggle("chunkCulling", "Chunk Culling", "Disable chunk culling for far rendering", true));
        addSetting(ModuleSetting.number("range", "Remote Range", "Max remote interaction distance", 10, 100, 50));
    }

    @Override
    public void onEnable() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) { disable(); return; }
            
            camPos = mc.player.getPos();
            playerPos = mc.player.getPos();
            originalY = mc.player.getY();
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            
            wasNoClip = mc.player.noClip;
            wasFlying = mc.player.getAbilities().flying;
            
            if (getToggle("noClip")) {
                mc.player.noClip = true;
            }
            
            VoidClientMod.LOGGER.info("Freecam enabled");
        } catch (Exception e) {
            disable();
        }
    }

    @Override
    public void onDisable() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) {
                mc.player.noClip = wasNoClip;
                mc.player.getAbilities().flying = wasFlying;
                mc.player.sendAbilitiesUpdate();
            }
        } catch (Exception ignored) {}
        camPos = null;
        playerPos = null;
        VoidClientMod.LOGGER.info("Freecam disabled");
    }

    @Override
    public void onTick() {
        if (camPos == null || !isEnabled()) return;
        
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.getWindow() == null) return;
            
            long win = mc.getWindow().getHandle();
            float speed = getNumber("speed") * 0.1f;
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS) {
                speed = getNumber("fastSpeed") * 0.1f;
            }
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) {
                speed *= 0.3f;
            }
            
            Vec3d forward = Vec3d.fromPolar(pitch, yaw);
            Vec3d right = Vec3d.fromPolar(0, yaw + 90);
            Vec3d mv = Vec3d.ZERO;
            
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_W) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(forward);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_S) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(forward.multiply(-1));
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_A) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(right.multiply(-1));
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_D) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(right);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(0, 1, 0);
            if (org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) mv = mv.add(0, -1, 0);
            
            if (mv.lengthSquared() > 0) {
                mv = mv.normalize().multiply(speed);
                camPos = camPos.add(mv);
            }
            
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            
            // Remote mining
            if (getToggle("remoteMine") && org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) {
                remoteBreakBlock(mc);
            }
            
            // Remote placing
            if (getToggle("remotePlace") && org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT) == org.lwjgl.glfw.GLFW.GLFW_PRESS) {
                remotePlaceBlock(mc);
            }
            
        } catch (Exception e) {
            disable();
        }
    }

    private void remoteBreakBlock(MinecraftClient mc) {
        if (mc == null || mc.world == null || mc.player == null) return;
        
        Vec3d start = camPos;
        Vec3d direction = Vec3d.fromPolar(pitch, yaw);
        Vec3d end = start.add(direction.multiply(getNumber("range")));
        
        var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(
            start, end, 
            net.minecraft.world.RaycastContext.ShapeType.OUTLINE, 
            net.minecraft.world.RaycastContext.FluidHandling.NONE, 
            mc.player));
        
        if (hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            if (mc.player.squaredDistanceTo(net.minecraft.util.math.Vec3d.ofCenter(pos)) > getNumber("range") * getNumber("range")) {
                Direction dir = hit.getSide();
                var interceptor = com.voidclient.core.PacketInterceptor.getInstance();
                interceptor.injectOutgoing(new net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket(
                    net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, dir));
                interceptor.injectOutgoing(new net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket(
                    net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, dir));
                mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            }
        }
    }

    private void remotePlaceBlock(MinecraftClient mc) {
        if (mc == null || mc.world == null || mc.player == null) return;
        
        Vec3d start = camPos;
        Vec3d direction = Vec3d.fromPolar(pitch, yaw);
        Vec3d end = start.add(direction.multiply(getNumber("range")));
        
        var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(
            start, end, 
            net.minecraft.world.RaycastContext.ShapeType.OUTLINE, 
            net.minecraft.world.RaycastContext.FluidHandling.NONE, 
            mc.player));
        
        if (hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos().offset(hit.getSide());
            if (mc.player.squaredDistanceTo(net.minecraft.util.math.Vec3d.ofCenter(pos)) > getNumber("range") * getNumber("range")) {
                Direction dir = hit.getSide();
                var interceptor = com.voidclient.core.PacketInterceptor.getInstance();
                interceptor.injectOutgoing(new net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket(
                    net.minecraft.util.Hand.MAIN_HAND, 
                    new net.minecraft.util.hit.BlockHitResult(
                        net.minecraft.util.math.Vec3d.ofCenter(pos).add(net.minecraft.util.math.Vec3d.of(dir.getVector()).multiply(0.5)),
                        dir, pos, false
                    ), 
                    0
                ));
                mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            }
        }
    }

    public Vec3d getCamPos() { return camPos; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public boolean isActive() { return isEnabled() && camPos != null; }
}