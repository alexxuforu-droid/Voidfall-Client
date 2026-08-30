package com.voidclient.ai;

import com.voidclient.VoidClientMod;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/**
 * SleepService: finds the nearest bed and tries to sleep in it.
 * Returns false if no bed, or if it's night but monsters are nearby.
 */
public class SleepService {

    public static boolean trySleepInNearestBed() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return false;
        BlockPos playerPos = mc.player.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        int radius = 16;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    m.set(playerPos.getX() + dx, playerPos.getY() + dy, playerPos.getZ() + dz);
                    BlockState state = mc.world.getBlockState(m);
                    if (state.getBlock() instanceof BedBlock) {
                        try {
                            mc.player.sleep(m.toImmutable());
                            return true;
                        } catch (Exception e) {
                            // Can't sleep here (too close to spawn, monsters nearby, etc.)
                            return false;
                        }
                    }
                }
            }
        }
        return false;
    }
}