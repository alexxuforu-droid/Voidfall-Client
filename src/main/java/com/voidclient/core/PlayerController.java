package com.voidclient.core;

import com.voidclient.VoidClientMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class PlayerController {
    
    private static PlayerController instance;
    
    private MinecraftClient client;
    private ClientPlayerEntity player;
    private ClientPlayerInteractionManager interactionManager;
    
    private boolean moving = false;
    private Vec3d targetPosition;
    
    private int actionDelay = 0;
    
    // Swing timing randomization (Phase 1.1): varies between 0.5-0.8s like real players
    private static final float SWING_MIN_DELAY_SEC = 0.5f;
    private static final float SWING_MAX_DELAY_SEC = 0.8f;
    
    private PlayerController() {
        client = MinecraftClient.getInstance();
    }
    
    public static PlayerController getInstance() {
        if (instance == null) {
            instance = new PlayerController();
        }
        return instance;
    }
    
    public void tick() {
        // Always update player references
        player = client.player;
        if (player == null) return;
        
        interactionManager = client.interactionManager;
        
        // Always decrement delays
        if (actionDelay > 0) {
            actionDelay--;
        }
        
        // Execute movement if active
        if (moving && targetPosition != null) {
            moveToPosition(targetPosition);
        }
    }
    
    // Movement
    public void moveTo(Vec3d position) {
        targetPosition = position;
        moving = true;
    }
    
    private void moveToPosition(Vec3d position) {
        if (player == null) return;
        
        Vec3d currentPos = player.getPos();
        double dx = position.x - currentPos.x;
        double dy = position.y - currentPos.y;
        double dz = position.z - currentPos.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        
        if (distance < 0.5) {
            // Reached target
            stop();
            return;
        }
        
        // Set movement input
        double normDx = dx / distance;
        double normDz = dz / distance;
        
        player.input.movementForward = (float) normDz;
        player.input.movementSideways = (float) -normDx;
        
        // Look at direction
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
        pitch = Math.max(-90, Math.min(90, pitch));
        
        player.setYaw(yaw);
        player.setPitch(pitch);
    }
    
    public void stop() {
        if (player != null) {
            player.input.movementForward = 0;
            player.input.movementSideways = 0;
            player.input.jumping = false;
        }
        targetPosition = null;
        moving = false;
    }
    
    // Look-at with eased rotation (Phase 1.1: ease in/out curve instead of linear)
    public void lookAtBlock(BlockPos pos) {
        lookAtBlock(pos, 0.3f);
    }
    
    /**
     * Smooth interpolation using a smoothstep ease-in/out curve.
     * Smoothing param: 0 = instant, 1 = very slow. Default 0.3.
     */
    public void lookAtBlock(BlockPos pos, float smoothing) {
        if (player == null) return;
        
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(pos);
        Vec3d direction = blockCenter.subtract(eyePos);
        
        float targetYaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float targetPitch = (float) Math.toDegrees(Math.atan2(-direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z)));
        targetPitch = Math.max(-90, Math.min(90, targetPitch));
        
        // Normalize yaw delta to -180..180 to avoid spinning the wrong way
        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();
        
        float deltaYaw = wrapDegrees(targetYaw - currentYaw);
        float deltaPitch = targetPitch - currentPitch;
        
        float t = 1.0f - smoothing;
        // Smoothstep easing: 3t^2 - 2t^3 gives natural accel/decel
        float eased = t * t * (3.0f - 2.0f * t);
        
        float newYaw = currentYaw + deltaYaw * eased;
        float newPitch = currentPitch + deltaPitch * eased;
        
        player.setYaw(newYaw);
        player.setPitch(newPitch);
    }
    
    /** Wrap angle to -180..180 */
    private static float wrapDegrees(float degrees) {
        float d = degrees % 360.0f;
        if (d >= 180.0f) d -= 360.0f;
        if (d < -180.0f) d += 360.0f;
        return d;
    }
    
    public boolean breakBlock(BlockPos pos) {
        if (player == null || interactionManager == null) return false;
        if (actionDelay > 0) return false;
        
        lookAtBlock(pos);
        Direction direction = getDirectionToBlock(pos);
        
        boolean started = interactionManager.updateBlockBreakingProgress(pos, direction);
        
        if (started) {
            player.swingHand(Hand.MAIN_HAND);
            actionDelay = jitteredBlockDelay();
            // Invalidate world scanner cache for this chunk
            WorldScanner.getInstance().invalidateChunk(pos);
        }
        
        return started;
    }
    
    public boolean placeBlock(BlockPos pos, Direction direction) {
        if (player == null || interactionManager == null) return false;
        if (actionDelay > 0) return false;
        
        lookAtBlock(pos);
        
        Vec3d hitPos = Vec3d.ofCenter(pos);
        BlockHitResult hitResult = new BlockHitResult(hitPos, direction, pos, false);
        
        var result = interactionManager.interactBlock(player, Hand.MAIN_HAND, hitResult);
        boolean placed = result.isAccepted();
        
        if (placed) {
            player.swingHand(Hand.MAIN_HAND);
            actionDelay = jitteredBlockDelay();
            // Invalidate world scanner cache for this chunk
            WorldScanner.getInstance().invalidateChunk(pos);
        }
        
        return placed;
    }
    
    public boolean interactBlock(BlockPos pos) {
        if (player == null || interactionManager == null) return false;
        if (actionDelay > 0) return false;
        
        lookAtBlock(pos);
        
        Direction direction = getDirectionToBlock(pos);
        Vec3d hitPos = Vec3d.ofCenter(pos);
        BlockHitResult hitResult = new BlockHitResult(hitPos, direction, pos, false);
        
        Hand hand = hasValidItem() ? Hand.MAIN_HAND : Hand.OFF_HAND;
        var result = interactionManager.interactBlock(player, hand, hitResult);
        boolean interacted = result.isAccepted();
        
        if (interacted) {
            player.swingHand(hand);
            actionDelay = jitteredBlockDelay();
        }
        
        return interacted;
    }
    
    public boolean attackEntity(net.minecraft.entity.Entity entity) {
        if (player == null || interactionManager == null) return false;
        if (actionDelay > 0) return false;
        
        // Aim at head for critical hits (Phase 1.1: look-at-head tracking)
        lookAtEntity(entity);
        
        interactionManager.attackEntity(player, entity);
        player.swingHand(Hand.MAIN_HAND);
        actionDelay = randomSwingDelayTicks(); // Human-like swing timing
        return true;
    }
    
    public boolean interactEntity(net.minecraft.entity.Entity entity) {
        if (player == null || interactionManager == null) return false;
        if (actionDelay > 0) return false;
        
        lookAtEntity(entity);
        
        Hand hand = hasValidItem() ? Hand.MAIN_HAND : Hand.OFF_HAND;
        var result = interactionManager.interactEntity(player, entity, hand);
        boolean interacted = result.isAccepted();
        
        if (interacted) {
            player.swingHand(hand);
            actionDelay = jitteredBlockDelay();
        }
        
        return interacted;
    }
    
    /**
     * Aim at the entity's head/hitbox center rather than its feet
     * (Phase 1.1: look-at-head tracking for critical hits).
     */
    public void lookAtEntity(net.minecraft.entity.Entity entity) {
        if (player == null) return;
        
        double eyeHeight = entity.getStandingEyeHeight();
        Vec3d targetPos = new Vec3d(
            entity.getX(),
            entity.getY() + Math.max(eyeHeight * 0.85, entity.getHeight() * 0.7),
            entity.getZ()
        );
        
        Vec3d eyePos = player.getEyePos();
        Vec3d direction = targetPos.subtract(eyePos);
        
        float targetYaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float targetPitch = (float) Math.toDegrees(Math.atan2(-direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z)));
        targetPitch = Math.max(-90, Math.min(90, targetPitch));
        
        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();
        
        float t = 0.7f; // mostly-snap with slight smoothing
        float eased = t * t * (3.0f - 2.0f * t);
        
        player.setYaw(currentYaw + wrapDegrees(targetYaw - currentYaw) * eased);
        player.setPitch(currentPitch + (targetPitch - currentPitch) * eased);
    }
    
    // Inventory
    public boolean swapToItem(Item itemType) {
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == itemType) {
                if (i < 9) {
                    inventory.selectedSlot = i;
                } else {
                    ItemStack temp = inventory.getStack(inventory.selectedSlot);
                    inventory.setStack(inventory.selectedSlot, stack.copy());
                    inventory.setStack(i, temp);
                }
                return true;
            }
        }
        
        return false;
    }
    
    public boolean hasItem(Item itemType) {
        if (player == null) return false;
        
        PlayerInventory inventory = player.getInventory();
        
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == itemType) {
                return true;
            }
        }
        
        return false;
    }
    
    public boolean hasValidItem() {
        if (player == null) return false;
        
        ItemStack mainHand = player.getMainHandStack();
        return !mainHand.isEmpty();
    }
    
    // Movement controls
    public void setSprinting(boolean sprinting) {
        if (player != null) {
            player.setSprinting(sprinting);
        }
    }
    
    public void setJumping(boolean jumping) {
        if (player != null) {
            player.input.jumping = jumping;
        }
    }
    
    public void setSneaking(boolean sneaking) {
        if (player != null) {
            player.setSneaking(sneaking);
        }
    }
    
    // Utility
    /**
     * Swing timing randomization (Phase 1.1): human-like attack delays
     * varying between 0.5-0.8 seconds, converted to ticks.
     */
    public int randomSwingDelayTicks() {
        float sec = SWING_MIN_DELAY_SEC + (float) Math.random() * (SWING_MAX_DELAY_SEC - SWING_MIN_DELAY_SEC);
        return Math.max(2, Math.round(sec * 20.0f));
    }
    
    /** Small jitter for block interactions so they don't look robotic */
    private int jitteredBlockDelay() {
        return 3 + (int) (Math.random() * 3); // 3-5 ticks
    }
    
    private Direction getDirectionToBlock(BlockPos pos) {
        if (player == null) return Direction.NORTH;
        
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(pos);
        Vec3d direction = blockCenter.subtract(eyePos);
        
        double absX = Math.abs(direction.x);
        double absY = Math.abs(direction.y);
        double absZ = Math.abs(direction.z);
        
        if (absY > absX && absY > absZ) {
            return direction.y > 0 ? Direction.UP : Direction.DOWN;
        } else if (absX > absZ) {
            return direction.x > 0 ? Direction.EAST : Direction.WEST;
        } else {
            return direction.z > 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }
    
    public boolean isMoving() { return moving; }
    public void setActionDelay(int ticks) { this.actionDelay = ticks; }
    public ClientPlayerEntity getPlayer() { return player; }
}
