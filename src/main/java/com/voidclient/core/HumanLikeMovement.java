package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.util.Random;

public class HumanLikeMovement {
    
    private static HumanLikeMovement instance;
    
    private Random random;
    
    private double targetX, targetY, targetZ;
    private boolean isMoving;
    private boolean isJumping;
    private boolean isSneaking;
    
    private int actionDelay;
    
    private HumanLikeMovement() {
        random = new Random();
    }
    
    public static HumanLikeMovement getInstance() {
        if (instance == null) instance = new HumanLikeMovement();
        return instance;
    }
    
    public void tick() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        
        // Always decrement delays
        if (actionDelay > 0) actionDelay--;
        
        // Apply movement if active
        if (isMoving) {
            applyMovement(player);
        }
    }
    
    private void applyMovement(ClientPlayerEntity player) {
        double dx = targetX - player.getX();
        double dy = targetY - player.getY();
        double dz = targetZ - player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        
        if (distance < 0.5) {
            stop();
            return;
        }
        
        // Normalize direction
        double normDx = dx / distance;
        double normDz = dz / distance;
        
        // Apply movement input
        player.input.movementForward = (float) normDz;
        player.input.movementSideways = (float) -normDx;
        
        // Look at target with optional jitter
        VoidConfig config = VoidConfig.getInstance();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
        pitch = MathHelper.clamp(pitch, -90, 90);
        
        // Apply human-like jitter (small random offsets, not fighting rotation)
        if (config.automation.humanLikeTiming && config.automation.antiDetection) {
            float jitterAmount = 0.5f;
            yaw += (random.nextFloat() - 0.5f) * jitterAmount;
            pitch += (random.nextFloat() - 0.5f) * jitterAmount * 0.5f;
        }
        
        player.setYaw(yaw);
        player.setPitch(pitch);
    }
    
    // Public movement API
    public void moveTo(double x, double y, double z) {
        targetX = x;
        targetY = y;
        targetZ = z;
        isMoving = true;
    }
    
    public void lookAt(double x, double y, double z) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        
        double dx = x - player.getX();
        double dy = y - player.getEyeY();
        double dz = z - player.getZ();
        
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
        
        player.setYaw(yaw);
        player.setPitch(MathHelper.clamp(pitch, -90, 90));
    }
    
    public void stop() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            player.input.movementForward = 0;
            player.input.movementSideways = 0;
            player.input.jumping = false;
            player.setSneaking(false);
        }
        isMoving = false;
        isJumping = false;
        isSneaking = false;
    }
    
    public void setActionDelay(int ticks) {
        this.actionDelay = ticks;
    }
    
    public boolean isMoving() { return isMoving; }
    public boolean isActionReady() { return actionDelay <= 0; }
}
