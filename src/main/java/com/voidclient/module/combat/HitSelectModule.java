package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

public class HitSelectModule extends Module {
    public HitSelectModule() {
        super("Hit Select", "Only attack when opponent looking away or eating", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("strictness", "Strictness", "Angle threshold strictness", new String[]{"Loose 90°", "Medium 120°", "Strict 150°"}, 0));
        addSetting(ModuleSetting.toggle("eatCheck", "Eat Check", "Also attack if target eating/drinking", true));
        addSetting(ModuleSetting.number("range", "Range", "Attack range", 3, 6, 3));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Hit Select enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        var target = findTarget();
        if (target == null) return;
        if (!shouldAttack(target)) return;
        if (player.getAttackCooldownProgress(0f) < 1f) return;
        PlayerController.getInstance().attackEntity(target);
    }

    private boolean shouldAttack(LivingEntity target) {
        // Check if target is eating/drinking
        if (getToggle("eatCheck") && target.isUsingItem()) return true;
        if (!(target instanceof PlayerEntity pe)) return true; // non-player always attack
        float targetYaw = pe.getYaw();
        double dx = player.getX() - target.getX();
        double dz = player.getZ() - target.getZ();
        double angleToUs = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double diff = MathHelper.wrapDegrees((float)(targetYaw - angleToUs));
        double threshold = switch (getDropdown("strictness")) {
            case "Medium 120°" -> 120;
            case "Strict 150°" -> 150;
            default -> 90;
        };
        // Looking away if abs(diff) > 90
        return Math.abs(diff) > threshold/2;
    }

    private LivingEntity findTarget() {
        int range = getNumber("range");
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(range), e -> e != player && e.isAlive());
        LivingEntity best = null;
        double closest = Double.MAX_VALUE;
        for (var e : list) {
            double d = player.squaredDistanceTo(e);
            if (d < closest) { closest = d; best = e; }
        }
        return best;
    }
}
