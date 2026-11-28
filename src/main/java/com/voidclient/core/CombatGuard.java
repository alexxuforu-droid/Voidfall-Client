package com.voidclient.core;

import com.voidclient.VoidClientMod;
import com.voidclient.config.VoidConfig;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 5.1.0 VOIDFORGE — CombatGuard.
 *
 * <p>The user-facing bug this kills: »modules turn off randomly while
 * I'm getting attacked.« The old path was SafetySystem's LOW_HEALTH
 * handler calling stopAll() at <20% HP — silent, permanent, and it
 * fired exactly when the player needed modules MOST.</p>
 *
 * <p>CombatGuard inverts the philosophy: being attacked is the moment
 * modules should be STRONGEST. FULL PANIC mode (user decision):</p>
 * <ol>
 *   <li>Trigger: hurtTime > 0 with a hostile within 16 blocks, OR
 *       HP below the configured trigger percentage.</li>
 *   <li>On trigger: force-enable the combat set AND temporarily raise
 *       each combat module's power +1 (capped at 5) for the fight.</li>
 *   <li>Remember the pre-fight enabled set + power levels; restore
 *       exactly when the fight ends (no hostiles 8s + HP above the
 *       trigger). Modules the player turned on stay on.</li>
 *   <li>NEVER disables anything. Not once. Not ever.</li>
 * </ol>
 */
public class CombatGuard {

    private static CombatGuard instance;

    /** The panic set — every combat + survival module worth panicking with. */
    private static final String[] PANIC_SET = {
        "Kill Aura", "Auto Totem", "No Knockback", "Velocity",
        "Critical Hits", "Auto Block", "Reach", "Auto Crystal",
        "Auto Heal", "No Fall"
    };

    private boolean inFight = false;
    private long lastCombatAt = 0L;
    private long fightEndCheckAt = 0L;
    private final List<String> wasEnabledBefore = new ArrayList<>();
    private final List<int[]> powerBefore = new ArrayList<>(); // [moduleIndex, power]

    private CombatGuard() {}

    public static CombatGuard getInstance() {
        if (instance == null) instance = new CombatGuard();
        return instance;
    }

    /** Are we currently in a CombatGuard-managed fight? */
    public boolean isInFight() {
        return inFight;
    }

    /** Call every client tick (wired from VoidClientMod's tick hook). */
    public void tick() {
        try {
            var cfg = VoidConfig.getInstance();
            if (cfg == null || cfg.combatGuard == null || !cfg.combatGuard.enabled) return;

            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.world == null) return;

            var player = mc.player;
            float hpPct = player.getHealth() / player.getMaxHealth();
            boolean hurtRecently = player.hurtTime > 0;
            boolean hostileNear = hostileWithin(16);
            double triggerPct = clamp01(cfg.combatGuard.triggerHealthPct / 100.0);

            boolean shouldEngage = (hurtRecently && hostileNear) || hpPct <= triggerPct;

            if (shouldEngage) {
                lastCombatAt = System.currentTimeMillis();
                if (!inFight) engage();
            } else if (inFight) {
                // Fight over? Require no hostiles for 8s AND recovered HP,
                // OR 20s hard timeout since last combat activity.
                long quiet = System.currentTimeMillis() - lastCombatAt;
                if (quiet >= 8000L && !hostileWithin(16)) {
                    disengage();
                } else if (quiet >= 20000L) {
                    disengage();
                }
            }
        } catch (Throwable t) {
            // CombatGuard must never throw into the tick loop.
            VoidClientMod.LOGGER.debug("[CombatGuard] tick skipped: " + t.getMessage());
        }
    }

    /** FULL PANIC: enable the combat set + power +1 for the fight. */
    private void engage() {
        inFight = true;
        wasEnabledBefore.clear();
        powerBefore.clear();

        ModuleManager mm = ModuleManager.getInstance();
        for (String name : PANIC_SET) {
            Module m = mm.getModule(name);
            if (m == null) continue;

            // Remember pre-fight state for restore.
            if (m.isEnabled()) wasEnabledBefore.add(name);
            powerBefore.add(new int[]{System.identityHashCode(m), m.getPowerLevel()});

            // Enable it.
            if (!m.isEnabled()) {
                m.enable();
                VoidClientMod.LOGGER.info("[CombatGuard] engaged: " + name);
            }
            // Raise power +1 for the fight (config toggle).
            var cfg = VoidConfig.getInstance();
            if (cfg != null && cfg.combatGuard != null && cfg.combatGuard.powerSurge) {
                int boosted = Math.min(5, m.getPowerLevel() + 1);
                m.setPowerLevel(boosted);
            }
        }

        try {
            var cgCfg = VoidConfig.getInstance().combatGuard;
            if (cgCfg == null || cgCfg.notify) {
                com.voidclient.notification.NotificationManager.getInstance().warning(
                    "\u00a7fCOMBAT GUARD \u00a77engaged — combat set on, power surged");
                com.voidclient.ui.sound.SoundManager.getInstance().playGuardEngage();
            }
        } catch (Throwable ignored) {}
        // 6.0.0 SUPERNOVA: APEX timer sync — 3x ticks during the fight
        // (attack cooldowns refill 3x faster = 3x full-damage attacks/sec
        // in singleplayer). Stands down with the guard.
        try {
            var timer = (com.voidclient.module.movement.TimerModule)
                ModuleManager.getInstance().getModule("Timer");
            if (timer != null && timer.isEnabled()) {
                timer.setCombatBoost(3.0f);
            }
        } catch (Throwable ignored) {}
        VoidClientMod.LOGGER.info("[CombatGuard] FIGHT START — panic set engaged");
    }

    /** Restore the pre-fight state exactly: power first, then off the modules we forced on. */
    private void disengage() {
        inFight = false;
        ModuleManager mm = ModuleManager.getInstance();

        // Restore power levels.
        var cfg = VoidConfig.getInstance();
        boolean surgeWasOn = cfg != null && cfg.combatGuard != null && cfg.combatGuard.powerSurge;
        if (surgeWasOn) {
            for (int[] rec : powerBefore) {
                Module m = findByIdentity(mm, rec[0]);
                if (m != null) m.setPowerLevel(rec[1]);
            }
        }

        // Turn off only the modules WE turned on.
        for (String name : PANIC_SET) {
            if (wasEnabledBefore.contains(name)) continue;
            Module m = mm.getModule(name);
            if (m != null && m.isEnabled()) {
                m.disable();
                VoidClientMod.LOGGER.info("[CombatGuard] stood down: " + name);
            }
        }

        try {
            com.voidclient.notification.NotificationManager.getInstance().info(
                "\u00a7fCOMBAT GUARD \u00a77stood down — pre-fight state restored");
        } catch (Throwable ignored) {}
        // 6.0.0: the APEX timer boost stands down with us.
        try {
            var timer = (com.voidclient.module.movement.TimerModule)
                ModuleManager.getInstance().getModule("Timer");
            if (timer != null) timer.setCombatBoost(0f);
        } catch (Throwable ignored) {}
        VoidClientMod.LOGGER.info("[CombatGuard] FIGHT OVER — state restored");
    }

    private static Module findByIdentity(ModuleManager mm, int identity) {
        for (Module m : mm.getModules()) {
            if (System.identityHashCode(m) == identity) return m;
        }
        return null;
    }

    private boolean hostileWithin(int radius) {
        try {
            var mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player == null || mc.world == null) return false;
            return !mc.world.getEntitiesByClass(net.minecraft.entity.Entity.class,
                mc.player.getBoundingBox().expand(radius),
                e -> e instanceof net.minecraft.entity.mob.Monster && e.isAlive()).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
