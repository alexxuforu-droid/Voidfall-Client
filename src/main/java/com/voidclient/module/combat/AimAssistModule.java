package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public class AimAssistModule extends Module {
    public AimAssistModule() {
        super("Aim Assist", "Gradual rotation toward nearest target in FOV cone", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("fov", "FOV Cone", "Degrees from crosshair", 10, 60, 30));
        addSetting(ModuleSetting.number("strength", "Strength", "Assist %", 10, 100, 50));
        addSetting(ModuleSetting.toggle("onlyWeapon", "Only Weapon", "Only active holding sword/axe", true));
        addSetting(ModuleSetting.number("stopDist", "Stop Dist", "Stop assist within degrees", 1, 5, 2));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Aim Assist enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (getToggle("onlyWeapon")) {
            var stack = player.getMainHandStack();
            String n = stack.getItem().toString().toLowerCase();
            if (!n.contains("sword") && !n.contains("axe")) return;
        }
        LivingEntity target = findNearestInFOV();
        if (target == null) return;
        Vec3d eyes = player.getEyePos();
        Vec3d targetPos = target.getPos().add(0, target.getStandingEyeHeight(), 0);
        double dx = targetPos.x - eyes.x;
        double dy = targetPos.y - eyes.y;
        double dz = targetPos.z - eyes.z;
        double horiz = Math.sqrt(dx*dx + dz*dz);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(dy, horiz));
        float yawDiff = net.minecraft.util.math.MathHelper.wrapDegrees((float)(yaw - player.getYaw()));
        float pitchDiff = net.minecraft.util.math.MathHelper.wrapDegrees((float)(pitch - player.getPitch()));
        int stop = getNumber("stopDist");
        if (Math.abs(yawDiff) < stop && Math.abs(pitchDiff) < stop) return;
        float strength = (getNumber("strength") / 100f) * 0.3f;
        // Smoothstep easing
        float easedYaw = yawDiff * strength;
        float easedPitch = pitchDiff * strength;
        // Apply with lerp for human-like
        player.setYaw(player.getYaw() + easedYaw);
        player.setPitch(net.minecraft.util.math.MathHelper.clamp(player.getPitch() + easedPitch, -90, 90));
    }

    private LivingEntity findNearestInFOV() {
        int fov = getNumber("fov");
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(12), e -> e != player && e.isAlive() && e.getHealth() > 0);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        Vec3d look = player.getRotationVec(1f);
        for (var e : list) {
            Vec3d to = e.getPos().add(0, e.getStandingEyeHeight()/2, 0).subtract(player.getEyePos()).normalize();
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(to)))));
            if (angle > fov) continue;
            double d = player.squaredDistanceTo(e);
            if (d < bestDist) { bestDist = d; best = e; }
        }
        return best;
    }
}
