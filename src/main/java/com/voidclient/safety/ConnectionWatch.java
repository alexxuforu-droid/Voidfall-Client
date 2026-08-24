package com.voidclient.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PathFinder;
import com.voidclient.module.ModuleManager;
import com.voidclient.notification.NotificationManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Connection safety (Phase 1.5):
 * - Logout detection: auto-disable all modules when disconnected from server
 * - Chunk unload safety: pause modules while the local chunk is unloaded (lag),
 *   resume automatically once it loads back.
 */
public class ConnectionWatch {

    private static boolean pausedByChunkUnload = false;

    private ConnectionWatch() {}

    public static void register() {
        // Logout detection: stop everything on disconnect
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            try {
                ModuleManager.getInstance().stopAll();
                PathFinder.getInstance().stopPathing();
                AntiStuck.getInstance().reset();
                pausedByChunkUnload = false;
                VoidClientMod.LOGGER.info("Disconnected - all modules auto-disabled (logout detection)");
            } catch (Exception e) {
                VoidClientMod.LOGGER.error("Failed to stop modules on disconnect", e);
            }
        });

        VoidClientMod.LOGGER.info("ConnectionWatch registered");
    }

    /** Call each client tick: handles chunk-unload pausing */
    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;

        if (player == null || world == null) {
            pausedByChunkUnload = false;
            return;
        }

        BlockPos pos = player.getBlockPos();
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;

        boolean chunkLoaded = world.getChunkManager().isChunkLoaded(cx, cz);

        ModuleManager moduleManager = ModuleManager.getInstance();

        if (!chunkLoaded && !pausedByChunkUnload && moduleManager.getActiveCount() > 0) {
            moduleManager.pauseAll();
            pausedByChunkUnload = true;
            NotificationManager.getInstance().warning("Chunks unloaded - modules paused");
            VoidClientMod.LOGGER.warn("Local chunk unloaded, modules paused");
        } else if (chunkLoaded && pausedByChunkUnload) {
            moduleManager.resumeAll();
            pausedByChunkUnload = false;
            NotificationManager.getInstance().success("Chunks reloaded - modules resumed");
            VoidClientMod.LOGGER.info("Chunk reloaded, modules resumed");
        }
    }

    public static boolean isPausedByChunkUnload() {
        return pausedByChunkUnload;
    }
}
