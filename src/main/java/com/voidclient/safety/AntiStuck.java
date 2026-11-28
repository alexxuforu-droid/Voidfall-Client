package com.voidclient.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PathFinder;
import com.voidclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

/**
 * Anti-stuck system (Phase 1.5).
 * Detects when the player hasn't moved for N seconds while automation is
 * active, then attempts to unstick (jump + random nudges). If still stuck,
 * stops all modules to prevent infinite loops.
 */
public class AntiStuck {

    private static final int UNSTICK_AFTER_TICKS = 100;   // 5 seconds no movement
    private static final int GIVE_UP_AFTER_TICKS = 400;   // 20 seconds -> stop everything

    private BlockPos lastPosition;
    private int stuckTicks = 0;
    private boolean unstickAttemptsActive = false;
    /** 5.1.0: the soft-cap pause replaces stopAll — modules resume on movement. */
    private boolean pausedModules = false;

    private static AntiStuck instance;

    private AntiStuck() {}

    public static AntiStuck getInstance() {
        if (instance == null) {
            instance = new AntiStuck();
        }
        return instance;
    }

    public void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            reset();
            return;
        }

        // Only care when some automation is running
        ModuleManager moduleManager = ModuleManager.getInstance();
        if (moduleManager.getActiveCount() == 0 && !PathFinder.getInstance().isPathing()) {
            reset();
            return;
        }

        BlockPos current = player.getBlockPos();

        if (lastPosition != null && lastPosition.equals(current)) {
            stuckTicks++;

            if (!unstickAttemptsActive && stuckTicks >= UNSTICK_AFTER_TICKS) {
                unstickAttemptsActive = true;
                VoidClientMod.LOGGER.warn("AntiStuck: player hasn't moved for 5s, attempting to unstick");
            }

            if (unstickAttemptsActive) {
                attemptUnstick(player);
            }

            if (stuckTicks >= GIVE_UP_AFTER_TICKS) {
                // 5.1.0 VOIDFORGE: NO MORE stopAll(). A stuck player loses
                // their automation at the worst moment — instead, pause the
                // pathing/movement modules (they're the ones spinning),
                // keep everything else running, auto-resume on movement.
                VoidClientMod.LOGGER.warn("AntiStuck: player stuck for 20s — pausing movement automation (auto-resumes)");
                pauseMovementModules(moduleManager);
                PathFinder.getInstance().stopPathing();
                notifyPlayer(client, "\u00a7e[Void] Anti-stuck: movement paused (walk a step to resume)");
            }
        } else {
            if (stuckTicks > UNSTICK_AFTER_TICKS / 2) {
                VoidClientMod.LOGGER.info("AntiStuck: movement resumed");
            }
            if (pausedModules) {
                // Movement detected — restore everything we paused.
                ModuleManager.getInstance().resumeAll();
                pausedModules = false;
                notifyPlayer(client, "\u00a7a[Void] Anti-stuck: resumed");
            }
            reset();
            lastPosition = current;
        }
    }

    /** Pause only the modules that drive movement (the spinners). */
    private void pauseMovementModules(ModuleManager mm) {
        for (String name : new String[]{"Auto Miner", "Nuker", "Vein Miner",
                "Auto Bridge", "Scaffold", "Goto", "Auto Tool"}) {
            var m = mm.getModule(name);
            if (m != null && m.isEnabled() && !m.isPaused()) {
                m.pause();
            }
        }
        pausedModules = true;
    }

    private void attemptUnstick(ClientPlayerEntity player) {
        // Jump repeatedly and wiggle input
        player.input.jumping = true;

        double angle = Math.random() * Math.PI * 2;
        player.input.movementForward = (float) Math.sin(angle);
        player.input.movementSideways = (float) Math.cos(angle);

        // Occasionally sneak to slip out of tight gaps
        player.setSneaking(Math.random() < 0.3);
    }

    private void notifyPlayer(MinecraftClient client, String message) {
        if (client.player != null) {
            client.player.sendMessage(net.minecraft.text.Text.of(message), false);
        }
    }

    public void reset() {
        lastPosition = null;
        stuckTicks = 0;
        unstickAttemptsActive = false;
    }

    public boolean isStuck() {
        return unstickAttemptsActive;
    }

    public int getStuckSeconds() {
        return stuckTicks / 20;
    }
}
