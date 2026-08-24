package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.mob.EndermanEntity;

public class EndermanXPFarmModule extends Module {
    public EndermanXPFarmModule() {
        super("Enderman XP Farm", "End platform enderman farm: stare to aggro, kill as they approach", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("aggroRange", "Aggro Range", "Stare range", 16, 48, 24));
        addSetting(ModuleSetting.toggle("useEndermite", "Endermite Bait", "Use endermite as bait if present", false));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Enderman XP Farm enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (!client.world.getRegistryKey().getValue().toString().contains("end")) return;
        var endermen = client.world.getEntitiesByClass(EndermanEntity.class, player.getBoundingBox().expand(getNumber("aggroRange")), e->e.isAlive());
        if (endermen.isEmpty()) return;
        EndermanEntity nearest = null;
        double closest = Double.MAX_VALUE;
        for (var e : endermen) {
            double d = player.squaredDistanceTo(e);
            if (d < closest) { closest = d; nearest = e; }
        }
        if (nearest != null) {
            net.minecraft.util.math.Vec3d target = nearest.getPos().add(0, nearest.getStandingEyeHeight(), 0);
            net.minecraft.util.math.Vec3d eyes = player.getEyePos();
            net.minecraft.util.math.Vec3d dir = target.subtract(eyes).normalize();
            float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float)Math.toDegrees(Math.atan2(-dir.y, Math.sqrt(dir.x*dir.x+dir.z*dir.z)));
            player.setYaw(yaw);
            player.setPitch(pitch);
            if (player.distanceTo(nearest) < 3.5 && player.getAttackCooldownProgress(0f) >= 1f) {
                com.voidclient.core.PlayerController.getInstance().attackEntity(nearest);
            }
        }
    }
}
