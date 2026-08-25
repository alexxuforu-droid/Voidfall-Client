package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Phase 2 Engine 4 — Silent Combat/Aura (rotational + raytrace).
 * Silent rotations via PlayerMoveC2SPacket.LookAndOnGround, wall check via RaycastContext,
 * respects attack cooldown and 8-tick rate limit. Zero overhead when disabled.
 */
public class SilentAuraModule extends Module {
    private long lastSwing = 0L;
    private LivingEntity currentTarget = null;
    private float serverYaw, serverPitch;

    public SilentAuraModule() {
        super("Silent Aura", "Silent rotations + raytrace wall check, tick-perfect", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Attack range blocks", 3, 6, 4));
        addSetting(ModuleSetting.number("fov", "FOV", "Degrees from crosshair", 30, 180, 90));
        addSetting(ModuleSetting.toggle("walls", "Through Walls", "Allow hit through wall when enabled", false));
        addSetting(ModuleSetting.number("aps", "APS", "Attacks per second", 1, 12, 6));
        addSetting(ModuleSetting.toggle("silent", "Silent Rot", "Server-side only rotation", true));
        addSetting(ModuleSetting.toggle("raytrace", "Raytrace", "Require line-of-sight", true));
    }

    @Override public void onEnable() { VoidClientMod.LOGGER.info("Silent Aura enabled"); lastSwing = 0; }
    @Override public void onDisable() { currentTarget = null; }

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        double range = getNumber("range");
        boolean needRaytrace = getToggle("raytrace");
        boolean allowWalls = getToggle("walls");
        int aps = getNumber("aps");
        long minDelay = 1000L / Math.max(1, aps);
        // also respect vanilla attack cooldown
        if (player.getAttackCooldownProgress(0.5f) < 0.9f) return;
        if (System.currentTimeMillis() - lastSwing < minDelay) return;
        if (System.currentTimeMillis() - lastSwing < 125L) return; // min 8 ticks ~ 160ms CAP but 125ms min

        LivingEntity target = findTarget(range);
        if (target == null) { currentTarget = null; return; }
        currentTarget = target;

        // Wall check via RaycastContext COLLIDER
        if (needRaytrace && !allowWalls) {
            Vec3d eyes = player.getEyePos();
            Vec3d hitPos = target.getPos().add(0, target.getStandingEyeHeight() * 0.5, 0);
            var ctx = new RaycastContext(eyes, hitPos, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player);
            HitResult res = client.world.raycast(ctx);
            if (res != null && res.getType() == HitResult.Type.BLOCK) {
                // Block in way — skip
                double distToBlock = eyes.distanceTo(res.getPos());
                double distToTarget = eyes.distanceTo(hitPos);
                if (distToBlock + 0.2 < distToTarget) return;
            }
        }

        // Silent rotation: compute yaw/pitch, send packet without changing client yaw/pitch if silent
        Vec3d eyes = player.getEyePos();
        Vec3d tPos = target.getPos().add(0, target.getStandingEyeHeight() * 0.5, 0);
        double dx = tPos.x - eyes.x, dy = tPos.y - eyes.y, dz = tPos.z - eyes.z;
        double horiz = Math.sqrt(dx*dx + dz*dz);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(dy, horiz));
        serverYaw = (float) yaw;
        serverPitch = (float) Math.max(-90, Math.min(90, pitch));

        boolean silent = getToggle("silent");
        if (silent) {
            // Send silent look packet (server sees rotation, client yaw unchanged)
            try {
                if (client.getNetworkHandler() != null) {
                    client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(serverYaw, serverPitch, player.isOnGround()));
                }
            } catch (Exception ignored) {}
        } else {
            player.setYaw(serverYaw);
            player.setPitch(serverPitch);
        }

        // Attack
        try {
            client.interactionManager.attackEntity(player, target);
            player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            lastSwing = System.currentTimeMillis();
            currentTarget = target;
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("SilentAura attack failed", e);
        }
    }

    private LivingEntity findTarget(double range) {
        int fov = getNumber("fov");
        Box box = player.getBoundingBox().expand(range);
        var list = client.world.getEntitiesByClass(LivingEntity.class, box, e -> e != player && e.isAlive() && !e.isInvisible() && e.getHealth() > 0);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        Vec3d look = player.getRotationVec(1f);
        Vec3d eyes = player.getEyePos();
        for (LivingEntity e : list) {
            double dist = player.squaredDistanceTo(e);
            if (dist > range*range) continue;
            Vec3d to = e.getPos().add(0, e.getStandingEyeHeight()*0.5, 0).subtract(eyes).normalize();
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(to)))));
            if (fov < 180 && angle > fov) continue;
            if (dist < bestDist) { bestDist = dist; best = e; }
        }
        return best;
    }

    @Override
    protected boolean hasTarget() { return currentTarget != null && currentTarget.isAlive(); }
    @Override
    protected boolean inRange() {
        if (currentTarget == null) return false;
        double r = getNumber("range");
        return player != null && player.squaredDistanceTo(currentTarget) <= r*r;
    }
}
