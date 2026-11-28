package com.voidclient.module.movement;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

/**
 * Timer — 5.2.0 APEX / 6.0.0 SUPERNOVA: the multiplier that feeds the
 * fixed TickManagerMixin.
 *
 * <p>The old module was three lies and a crash: the lerp computed a
 * value and discarded it, three settings (affectMovement/affectBreak/
 * affectCooldown) were never read by anything, and the mixin it fed
 * recursed into StackOverflowError at any speed above 1.0.</p>
 *
 * <p>Now: one honest slider (0.1-50, safe at every value — the mixin's
 * re-entrancy guard makes the crash structurally impossible) plus
 * <b>combat auto-sync</b>: when CombatGuard engages a fight and the
 * player hasn't chosen a manual override, Timer slides to 3x for the
 * fight and returns to 1x on stand-down. Manual always wins.</p>
 */
public class TimerModule extends Module {

    private float effectiveSpeed = 1.0f;
    /** True when the player explicitly moved the slider off 1.0. */
    private boolean manualOverride = false;
    /** CombatGuard's fight boost target (0 = none active). */
    private volatile float combatBoost = 0f;

    public TimerModule() {
        super("Timer", "Runs the client tick loop faster - every game system (attack cooldowns, mining, movement) accelerates with it; APEX combat auto-syncs 3x during fights and 1x after; the slider is safe at any value", ModuleCategory.MOVEMENT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.slider("speed", "Speed", "Game speed multiplier (manual - overrides combat auto-sync)", 0.1f, 50.0f, 1.0f, 0.1f));
        addSetting(ModuleSetting.toggle("combatSync", "Combat Auto-Sync", "CombatGuard boosts Timer 3x during fights (only when the slider is at 1.0)", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Timer enabled");
        refreshEffective();
    }

    @Override
    public void onDisable() {
        effectiveSpeed = 1.0f;
        combatBoost = 0f;
        VoidClientMod.LOGGER.info("Timer disabled (reset to 1.0x)");
    }

    @Override
    public void onTick() {
        // Keep the resolved speed current (slider / boost changes).
        refreshEffective();
    }

    /** Resolve the effective speed: manual override wins, else combat boost, else 1.0. */
    private void refreshEffective() {
        float manual = getSlider("speed");
        if (manual != 1.0f) {
            manualOverride = true;
            effectiveSpeed = manual;
            return;
        }
        manualOverride = false;
        if (getToggle("combatSync") && combatBoost > 1.0f) {
            effectiveSpeed = combatBoost;
        } else {
            effectiveSpeed = 1.0f;
        }
    }

    /**
     * 6.0.0: CombatGuard calls this on engage/stand-down. Zero clears
     * the boost (back to the slider). Only takes effect when the player
     * hasn't moved the slider off 1.0 (their manual choice always wins).
     */
    public void setCombatBoost(float multiplier) {
        combatBoost = Math.max(0f, Math.min(5f, multiplier));
        refreshEffective();
        if (combatBoost > 1.0f) {
            VoidClientMod.LOGGER.info("[Timer] combat sync: " + combatBoost + "x for the fight");
        } else {
            VoidClientMod.LOGGER.info("[Timer] combat sync: stood down (1.0x)");
        }
    }

    /** The speed the TickManagerMixin actually applies (safe at any value). */
    public float getEffectiveSpeed() {
        return effectiveSpeed;
    }

    /** Whether the player has a manual override active (slider off 1.0). */
    public boolean hasManualOverride() {
        return manualOverride;
    }

    /** Kept for the old callers; aliases the effective speed. */
    public float getSpeed() {
        return getEffectiveSpeed();
    }
}
