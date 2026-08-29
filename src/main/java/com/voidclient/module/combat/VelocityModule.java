package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.Vec3d;

public class VelocityModule extends Module {
    private Vec3d lastVelocity = Vec3d.ZERO;
    private boolean wasHurt = false;

    public VelocityModule() {
        super("Velocity", "Reduce knockback via position packet manipulation", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("horizontal", "Horizontal", "Horizontal reduction %", 0, 100, 80));
        addSetting(ModuleSetting.number("vertical", "Vertical", "Vertical reduction %", 0, 100, 80));
        addSetting(ModuleSetting.toggle("onlyGround", "Only Ground", "Only reduce when on ground", false));
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Knockback reduction method", new String[]{"Packet", "Matrix"}, 0));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Velocity enabled"); wasHurt = false; }

    @Override
    public void onDisable() {}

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
            // Check if velocity changed significantly
            if (Math.abs(deltaX) > 0.1 || Math.abs(deltaY) > 0.1 || Math.abs(deltaZ) > 0.1) {
                if (getToggle("onlyGround") && !player.isOnGround()) {
                    // skip
                } else {
                    double h = getNumber("horizontal") / 100.0;
                    double v = getNumber("vertical") / 100.0;
                    String mode = getDropdown("mode");
                    if ("Matrix".equals(mode)) {
                        // Matrix mode: use setVelocity with 0.6 horizontal factor
                        double newX = vel.x * (1 - h * 0.6);
                        double newY = vel.y * (1 - v);
                        double newZ = vel.z * (1 - h * 0.6);
                        player.setVelocity(newX, newY, newZ);
                    } else {
                        // Packet mode (original)
                        double newX = vel.x * (1 - h);
                        double newY = vel.y * (1 - v);
                        double newZ = vel.z * (1 - h);
                        player.setVelocity(newX, newY, newZ);
                        // Send position packet offsetting knockback (exploit server tolerance)
                        try {
                            if (client.getNetworkHandler() != null) {
                                client.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.PositionAndOnGround(
                                    player.getX() + deltaX * h * 0.5, player.getY() + deltaY * v * 0.5, player.getZ() + deltaZ * h * 0.5, player.isOnGround()
                                ));
                            }
                        } catch (Exception ignored) {}
                    }
                }
            }
        }
        if (player.hurtTime == 0) wasHurt = false;
        lastVelocity = vel;
    }
}
