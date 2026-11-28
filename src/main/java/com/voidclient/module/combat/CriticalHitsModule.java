package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.CombatPackets;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;

/**
 * Critical Hits — 5.2.0 APEX: the first real implementation of its life.
 *
 * <p>The audit: the fallDistance reflection targeted LivingEntity (the
 * field lives on Entity in 1.21.1 — silent NoSuchFieldException every
 * tick), the "mixin intercepting PlayerMoveC2SPacket" never existed,
 * and shouldCrit/onAttack/getMinFall had zero callers. The module was a
 * no-op that shipped looking like a feature.</p>
 *
 * <p>How it actually works now: KillAura calls {@link #onAttack} right
 * before its attack packet; we run the real crit dance (0.0625-up
 * packet + down packet → the server registers a genuine fall → vanilla
 * flags the mid-fall hit as critical → 1.5x damage) and KillAura lands
 * us with the ground packet after the attack. Independent mode (no
 * KillAura) pre-arms the fall each tick so any manual hit crits.</p>
 */
public class CriticalHitsModule extends Module {

    private int critCooldown = 0;
    /** True between critDanceStart and the attack — KillAura lands us after. */
    private boolean danceArmed = false;

    public CriticalHitsModule() {
        super("Critical Hits", "Forces a genuine critical hit (1.5x damage) on every attack via the real crit dance — a 0.06-block packet fall the server accepts as falling; sprint-reset +1 damage pairs via APEX; wired directly into KillAura's attack path", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("always", "Always Crit", "Force crit on every attack", true));
        addSetting(ModuleSetting.toggle("sprintBonus", "Sprint Bonus", "+1 damage + knockback via sprint-reset every hit", true));
        addSetting(ModuleSetting.toggle("groundSpoof", "Ground Spoof", "Re-ground immediately after the attack (clean landing)", true));
        addSetting(ModuleSetting.toggle("independent", "Independent Mode", "Pre-arm the crit fall every tick for manual attacks too", false));
        addSetting(ModuleSetting.toggle("onlyWeapons", "Only Weapons", "Only crit with swords/axes/maces/tridents", true));
        addSetting(ModuleSetting.toggle("swing", "Swing Animation", "Show swing animation", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Critical Hits enabled (APEX: real crit dance)");
        critCooldown = 0;
        danceArmed = false;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Critical Hits disabled");
        danceArmed = false;
    }

    /**
     * APEX: KillAura calls this immediately BEFORE its attack packet.
     * Runs the crit dance + sprint reset; the caller sends the attack,
     * then calls {@link #onAttackLanded}.
     *
     * @return true when the dance armed (the hit will crit server-side).
     */
    public boolean onAttack(net.minecraft.entity.LivingEntity target) {
        if (!isEnabled() || player == null) return false;
        // 6.0.0: P0 (dormant) never forces crits; P1+ does.
        if (getEffectivePowerLevel() < 1) return false;
        if (!getToggle("always")) return false;
        if (critCooldown > 0) return false;
        if (getToggle("onlyWeapons") && !holdingWeapon()) return false;

        // The real crit dance: up 0.0625 + down, both onGround=false.
        CombatPackets.critDanceStart(player);
        // Genuine server-registered fall for the reflection-reliant paths.
        CombatPackets.setFallDistance(player, 0.0625f);
        // Sprint bonus: +1 damage + knockback per hit.
        if (getToggle("sprintBonus")) {
            CombatPackets.sprintReset(player);
        }
        danceArmed = true;
        critCooldown = 1;
        // 6.0.0: the Proving Ground counts armed dances as expected crits.
        com.voidclient.quality.CombatProvingGround.CombatStats.landCrit();
        return true;
    }

    /**
     * APEX: the landing leg — KillAura calls this AFTER its attack packet.
     * Re-grounds (clean landing; the server saw falling→hit→landed).
     */
    public void onAttackLanded() {
        if (player == null) return;
        if (danceArmed) {
            if (getToggle("groundSpoof")) {
                CombatPackets.critDanceLand(player);
            }
            danceArmed = false;
        }
    }

    @Override
    public void onTick() {
        if (player == null) return;
        if (critCooldown > 0) critCooldown--;

        // Independent mode: keep a micro-fall pre-armed so the player's
        // own manual hits crit too (slightly weaker than the dance —
        // no post-attack landing — but the server still sees falling).
        if (getToggle("independent") && player.isOnGround() && !danceArmed) {
            CombatPackets.setFallDistance(player, 0.0625f);
        }
    }

    private boolean holdingWeapon() {
        try {
            var stack = player.getMainHandStack();
            if (stack == null || stack.isEmpty()) return false;
            var item = stack.getItem();
            return item instanceof net.minecraft.item.SwordItem
                || item instanceof net.minecraft.item.AxeItem
                || item instanceof net.minecraft.item.TridentItem
                || item instanceof net.minecraft.item.MaceItem;
        } catch (Throwable t) {
            // MaceItem may not exist in some mappings sets — fall back to name.
            try {
                String n = player.getMainHandStack().getItem().toString().toLowerCase();
                return n.contains("sword") || n.contains("axe") || n.contains("trident") || n.contains("mace");
            } catch (Throwable t2) {
                return false;
            }
        }
    }

    /** Swing animation helper (kept from the old module; KillAura may call it). */
    public boolean shouldSwing() {
        return isEnabled() && getToggle("swing");
    }
}
