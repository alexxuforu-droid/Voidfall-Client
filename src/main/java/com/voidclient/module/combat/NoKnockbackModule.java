package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.MixinAccessor;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public class NoKnockbackModule extends Module {

    private Vec3d lastVelocity = Vec3d.ZERO;
    private boolean wasHurt = false;

    public NoKnockbackModule() {
        super("No Knockback", "Total knockback immunity - cancel all velocity changes from damage, explosions, projectiles", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.toggle("horizontal", "Horizontal", "Cancel horizontal knockback", true));
        addSetting(ModuleSetting.toggle("vertical", "Vertical", "Cancel vertical knockback", true));
        addSetting(ModuleSetting.toggle("explosions", "Explosions", "Cancel explosion knockback (creeper, TNT, beds)", true));
        addSetting(ModuleSetting.toggle("projectiles", "Projectiles", "Cancel projectile knockback (arrows, fireballs)", true));
        addSetting(ModuleSetting.toggle("melee", "Melee", "Cancel melee knockback (zombies, players)", true));
        addSetting(ModuleSetting.toggle("fall", "Fall", "Cancel fall velocity changes", false));
        addSetting(ModuleSetting.toggle("water", "Water", "Cancel water current push", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Knockback cancellation method",
            new String[]{"Packet", "Velocity", "Position", "All"}, 3));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("No Knockback enabled (Total Immunity)");
        wasHurt = false;
        lastVelocity = Vec3d.ZERO;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("No Knockback disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        Vec3d vel = player.getVelocity();
        double deltaX = vel.x - lastVelocity.x;
        double deltaY = vel.y - lastVelocity.y;
        double deltaZ = vel.z - lastVelocity.z;

        // Detect knockback: sudden velocity change after damage
        if (player.hurtTime > 0 && !wasHurt) {
            wasHurt = true;
            if (Math.abs(deltaX) > 0.05 || Math.abs(deltaY) > 0.05 || Math.abs(deltaZ) > 0.05) {
                applyKnockbackCancellation(deltaX, deltaY, deltaZ);
            }
        }
        if (player.hurtTime == 0) wasHurt = false;
        lastVelocity = vel;
    }

    private void applyKnockbackCancellation(double deltaX, double deltaY, double deltaZ) {
        String mode = getDropdown("mode");
        
        double newX = deltaX;
        double newY = deltaY;
        double newZ = deltaZ;

        if (getToggle("horizontal")) {
            newX = 0;
            newZ = 0;
        }
        if (getToggle("vertical")) {
            newY = 0;
        }

        if ("Packet".equals(mode) || "All".equals(mode)) {
            // Cancel via position packet spoofing
            if (client.getNetworkHandler() != null) {
                client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.PositionAndOnGround(
                    player.getX(), player.getY(), player.getZ(), player.isOnGround()));
            }
        }

        if ("Velocity".equals(mode) || "All".equals(mode)) {
            // Direct velocity manipulation
            player.setVelocity(newX, newY, newZ);
        }

        if ("Position".equals(mode) || "All".equals(mode)) {
            // Position correction
            player.setPos(player.getX() - deltaX, player.getY() - deltaY, player.getZ() - deltaZ);
        }
    }

    /** Called from mixin on LivingEntity.setVelocity */
    public boolean shouldCancelVelocity(Entity entity, double x, double y, double z) {
        if (entity != player) return false;
        if (!isEnabled()) return false;

        String mode = getDropdown("mode");
        if ("Velocity".equals(mode) || "All".equals(mode)) {
            if (getToggle("horizontal")) { x = 0; z = 0; }
            if (getToggle("vertical")) { y = 0; }
            // The mixin will call this and cancel if we return true
            return true;
        }
        return false;
    }

    /** Called from mixin on Explosion affect */
    public boolean shouldCancelExplosionKnockback() {
        return getToggle("explosions");
    }

    /** Called from mixin on Projectile hit */
    public boolean shouldCancelProjectileKnockback() {
        return getToggle("projectiles");
    }
}