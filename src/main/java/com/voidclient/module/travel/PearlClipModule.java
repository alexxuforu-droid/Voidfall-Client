package com.voidclient.module.travel;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class PearlClipModule extends Module {
    public PearlClipModule() {
        super("Pearl Clip", "Throw pearl through gap, teleport through solid blocks for shortcuts", ModuleCategory.TRAVEL);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Clip range", 2, 6, 3));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Pearl Clip enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (!player.getMainHandStack().isOf(Items.ENDER_PEARL) && !player.getOffHandStack().isOf(Items.ENDER_PEARL)) return;
        // Find gap in wall within range
        BlockPos base = player.getBlockPos();
        for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) for (int dy=-1;dy<=1;dy++) {
            BlockPos wall = base.add(dx,dy,dz);
            if (!client.world.getBlockState(wall).isSolidBlock(client.world, wall)) continue;
            // Check gap behind wall
            BlockPos behind = wall.add(dx>0?1:dx<0?-1:0, 0, dz>0?1:dz<0?-1:0);
            if (client.world.getBlockState(behind).isAir()) {
                Vec3d target = Vec3d.ofCenter(wall).add(0,0.2,0);
                Vec3d eyes = player.getEyePos();
                Vec3d dir = target.subtract(eyes).normalize();
                float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
                float pitch = (float)Math.toDegrees(Math.atan2(-dir.y, Math.sqrt(dir.x*dir.x+dir.z*dir.z)));
                player.setYaw(yaw); player.setPitch(pitch);
                if (client.interactionManager != null) {
                    if (player.getMainHandStack().isOf(Items.ENDER_PEARL)) client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                    else client.interactionManager.interactItem(player, net.minecraft.util.Hand.OFF_HAND);
                }
                disable();
                return;
            }
        }
    }
}
