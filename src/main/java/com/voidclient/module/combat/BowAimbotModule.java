package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public class BowAimbotModule extends Module {
    private LivingEntity target = null;

    public BowAimbotModule() {
        super("Bow Aimbot", "Calculate projectile trajectory with gravity/drag compensation", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("predict", "Predict Movement", "Predict target position by velocity", true));
        addSetting(ModuleSetting.number("gravity", "Gravity", "Arrow gravity per tick (*100)", 3, 7, 5));
        addSetting(ModuleSetting.number("fov", "FOV", "Max angle from crosshair to target", 10, 60, 30));
        addSetting(ModuleSetting.toggle("autoRelease", "Auto Release", "Auto release at full charge", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Bow Aimbot enabled"); target = null; }

    @Override
    public void onDisable() { target = null; }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        // Only active holding bow/crossbow
        var stack = player.getMainHandStack();
        if (!stack.isOf(net.minecraft.item.Items.BOW) && !stack.isOf(net.minecraft.item.Items.CROSSBOW)) return;
        target = findTarget();
        if (target == null) return;
        double gravity = getNumber("gravity") / 100.0; // 0.05 default
        double drag = 0.99;
        double speed = 3.0; // full charge
        // Predict target
        Vec3d targetPos = target.getPos().add(0, target.getHeight() * 0.5, 0);
        if (getToggle("predict")) {
            Vec3d vel = target.getVelocity();
            double dist = player.getEyePos().distanceTo(targetPos);
            double flightTime = dist / speed;
            // Clamp flight time
            flightTime = Math.min(20, Math.max(1, flightTime));
            targetPos = targetPos.add(vel.multiply(flightTime));
        }
        // Ballistic calc
        Vec3d eyes = player.getEyePos();
        double dx = targetPos.x - eyes.x;
        double dz = targetPos.z - eyes.z;
        double dy = targetPos.y - eyes.y;
        double horiz = Math.sqrt(dx*dx + dz*dz);
        double v = speed;
        double g = gravity;
        // Pitch from ballistic formula: pitch = atan2(v² ± sqrt(v⁴ - g(g·d² + 2y·v²)), g·d)
        double v2 = v*v, v4 = v2*v2;
        double inside = v4 - g*(g*horiz*horiz + 2*dy*v2);
        if (inside < 0) return; // no solution, too far
        double sqrt = Math.sqrt(inside);
        double pitch1 = Math.toDegrees(Math.atan2(v2 + sqrt, g*horiz));
        double pitch2 = Math.toDegrees(Math.atan2(v2 - sqrt, g*horiz));
        double pitch = Math.min(pitch1, pitch2); // lower arc
        // Yaw
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        // Check FOV
        float yawDiff = net.minecraft.util.math.MathHelper.wrapDegrees((float)(yaw - player.getYaw()));
        float pitchDiff = net.minecraft.util.math.MathHelper.wrapDegrees((float)(-pitch - player.getPitch()));
        int fov = getNumber("fov");
        if (Math.abs(yawDiff) > fov || Math.abs(pitchDiff) > fov) return;
        // Smooth aim
        float strength = 0.3f;
        player.setYaw(player.getYaw() + yawDiff * strength);
        player.setPitch(player.getPitch() + pitchDiff * strength);
        // Auto release at full charge (use time > 20 ticks)
        if (getToggle("autoRelease") && player.getItemUseTime() >= 20) {
            client.interactionManager.stopUsingItem(player);
        }
    }

    private LivingEntity findTarget() {
        var list = client.world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(30), e -> e != player && e.isAlive());
        LivingEntity best = null;
        double bestAngle = Double.MAX_VALUE;
        Vec3d look = player.getRotationVec(1f);
        for (var e : list) {
            Vec3d to = e.getPos().add(0, e.getHeight()/2, 0).subtract(player.getEyePos()).normalize();
            double angle = Math.toDegrees(Math.acos(look.dotProduct(to)));
            if (angle < bestAngle) { bestAngle = angle; best = e; }
        }
        return best;
    }
}
