package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * FishService: casts a fishing rod if the player has one and there's water
 * within a few blocks. Stops on cancel.
 */
public class FishService {

    private static FishService instance;
    private boolean fishing = false;
    private long lastCastAt = 0L;

    public static FishService getInstance() {
        if (instance == null) instance = new FishService();
        return instance;
    }

    public boolean startFishing() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.interactionManager == null) return false;
        if (mc.player.getInventory().count(Items.FISHING_ROD) <= 0) return false;
        if (findNearbyWater(3) == null) return false;
        try {
            // Equip the rod and right-click (use item)
            int slot = findSlot(Items.FISHING_ROD);
            if (slot >= 0) mc.player.getInventory().selectedSlot = slot;
            mc.interactionManager.interactItem(mc.player, mc.player.getActiveHand());
            fishing = true;
            lastCastAt = System.currentTimeMillis();
            VoidClientMod.LOGGER.info("[FishService] Cast fishing rod");
            return true;
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[FishService] startFishing failed: " + e.getMessage());
            return false;
        }
    }

    public void stopFishing() {
        if (!fishing) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.player != null && mc.world != null) {
            // Recall the bobber if it's still out
            for (var e : mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(64))) {
                if (e instanceof FishingBobberEntity bobber) {
                    mc.player.networkHandler.sendPacket(
                        net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket
                            .interact(bobber, false, net.minecraft.util.Hand.MAIN_HAND));
                    break;
                }
            }
        }
        fishing = false;
    }

    public void tick() {
        if (!fishing) return;
        if (System.currentTimeMillis() - lastCastAt > 30000L) {
            stopFishing();
        }
    }

    private int findSlot(net.minecraft.item.Item item) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == item) return i;
        }
        return -1;
    }

    private BlockPos findNearbyWater(int radius) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null) return null;
        BlockPos playerPos = mc.player.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    m.set(playerPos.getX() + dx, playerPos.getY() + dy, playerPos.getZ() + dz);
                    if (mc.world.getBlockState(m).getBlock() == Blocks.WATER) {
                        return m.toImmutable();
                    }
                }
            }
        }
        return null;
    }
}