package com.voidclient.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Fall Clutch - Detect lethal falls and auto-place water bucket at the last moment.
 */
public class FallClutch {

    private static FallClutch instance;

    private boolean enabled = true;
    private int cooldown = 0;
    private int clutchCount = 0;
    private boolean wasFalling = false;

    private FallClutch() {}

    public static FallClutch getInstance() {
        if (instance == null) instance = new FallClutch();
        return instance;
    }

    public void tick() {
        if (!enabled) return;
        if (cooldown > 0) { cooldown--; return; }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return;

        // Detect if falling
        boolean isFalling = player.getVelocity().y < -0.5 && player.fallDistance > 3;

        if (isFalling && !wasFalling) {
            // Just started falling - check if lethal
            double fallVelocity = Math.abs(player.getVelocity().y);
            float fallDistance = player.fallDistance;

            // Estimate damage: damage = fallDistance - 3 (simplified)
            float estimatedDamage = fallDistance - 3;

            if (estimatedDamage >= player.getHealth()) {
                // Lethal fall - try to clutch
                tryClutch(client, player);
            }
        }

        wasFalling = isFalling;
    }

    private void tryClutch(MinecraftClient client, ClientPlayerEntity player) {
        InventoryManager inventory = InventoryManager.getInstance();

        // Method 1: Water bucket clutch
        if (inventory.hasItem(Items.WATER_BUCKET)) {
            inventory.swapToItem(Items.WATER_BUCKET);

            // Look down and place water
            player.setPitch(90);

            // Raycast to find landing spot
            HitResult hit = player.raycast(5, 0, false);
            if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit) {
                BlockPos placePos = blockHit.getBlockPos().up();
                if (client.interactionManager != null) {
                    client.interactionManager.interactBlock(player, Hand.MAIN_HAND, blockHit);
                    clutchCount++;
                    cooldown = 20;
                    VoidClientMod.LOGGER.info("Water bucket clutch!");
                    return;
                }
            }

            // Fallback: just use item (place at feet)
            client.interactionManager.interactItem(player, Hand.MAIN_HAND);
            clutchCount++;
            cooldown = 20;
            VoidClientMod.LOGGER.info("Water bucket clutch (fallback)!");
            return;
        }

        // Method 2: Elytra deploy
        if (player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getItem() == Items.ELYTRA) {
            // Jump to activate elytra
            client.options.jumpKey.setPressed(true);
            VoidClientMod.LOGGER.info("Elytra deploy to slow fall!");
        }
    }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isEnabled() { return enabled; }
    public int getClutchCount() { return clutchCount; }
}
