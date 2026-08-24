package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public class ComboSystemModule extends Module {
    private LivingEntity lastTarget = null;
    private int combo = 0;
    private int cooldown = 0;
    private Vec3d lastVelocity = Vec3d.ZERO;

    public ComboSystemModule() {
        super("Combo System", "Chain knockback→crit→follow-up with cooldown tracking", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("onlyCrit", "Only Crit", "Only swing when crit possible (!onGround)", false));
        addSetting(ModuleSetting.number("minCooldown", "Min Cooldown", "Ticks between swings min", 5, 20, 10));
        addSetting(ModuleSetting.toggle("sprintReset", "Sprint Reset", "Sprint to reset knockback between hits", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Combo System enabled");
        combo = 0;
        lastTarget = null;
        cooldown = 0;
    }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (cooldown > 0) cooldown--;
        var target = findTarget();
        if (target == null) { combo = 0; lastTarget = null; return; }
        if (target != lastTarget) { combo = 0; lastTarget = target; }

        // Only swing at full cooldown
        if (player.getAttackCooldownProgress(0f) < 1.0f) return;
        if (cooldown > 0) return;
        double dist = player.distanceTo(target);
        if (dist > 3.5) return;

        // Decide hit type: hit 1 normal, jump->crit, sprint->knockback
        boolean isCrit = !player.isOnGround() && player.getVelocity().y < 0;
        if (getToggle("onlyCrit") && !isCrit) {
            // Try to jump for crit
            if (player.isOnGround()) player.jump();
            return;
        }

        // Check knockback state: if target has velocity from last hit, close gap
        Vec3d vel = target.getVelocity();
        boolean hasKnockback = vel.lengthSquared() > 0.1;
        if (hasKnockback && combo > 0) {
            // Sprint to close gap
            if (getToggle("sprintReset")) player.setSprinting(true);
            // Move toward target
            Vec3d dir = target.getPos().subtract(player.getPos()).normalize();
            player.setVelocity(dir.multiply(0.3).add(0, 0.1, 0));
        }

        // Attack
        PlayerController.getInstance().attackEntity(target);
        cooldown = getNumber("minCooldown");
        combo++;
        if (combo == 1) {
            // After hit 1, jump for crit
            if (player.isOnGround()) player.jump();
        } else if (combo == 2) {
            // After crit, sprint for knockback
            player.setSprinting(true);
        } else if (combo >= 3) {
            combo = 0; // reset chain
        }

        // Reset on heal or target change
        if (target.getHealth() > lastTarget.getHealth()) combo = 0;
        lastTarget = target;
    }

    private LivingEntity findTarget() {
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(6), e -> e != player && e.isAlive() && e.getHealth() > 0);
        LivingEntity best = null;
        double closest = Double.MAX_VALUE;
        for (var e : list) {
            double d = player.squaredDistanceTo(e);
            if (d < closest) { closest = d; best = e; }
        }
        return best;
    }
}
