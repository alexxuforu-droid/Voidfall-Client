package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class PearlPhaseModule extends Module {
    public PearlPhaseModule() {
        super("Pearl Phase", "Throw pearl at wall clip point to phase through 1-block wall for escapes", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Wall check range", 2, 6, 3));
        addSetting(ModuleSetting.toggle("autoThrow", "Auto Throw", "Auto throw when trapped", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Pearl Phase enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (!player.getMainHandStack().isOf(Items.ENDER_PEARL) && !player.getOffHandStack().isOf(Items.ENDER_PEARL)) return;
        // Detect if trapped: surrounding blocks within 1
        BlockPos base = player.getBlockPos();
        boolean trapped = false;
        for (Direction dir : Direction.values()) {
            if (dir == Direction.UP || dir == Direction.DOWN) continue;
            if (!client.world.getBlockState(base.offset(dir)).isAir()) trapped = true;
        }
        if (!trapped) return;
        // Find clip gap: look for 1-block wall with air behind
        for (Direction dir : Direction.values()) {
            if (dir == Direction.UP || dir == Direction.DOWN) continue;
            BlockPos wall = base.offset(dir);
            BlockPos behind = wall.offset(dir);
            if (!client.world.getBlockState(wall).isAir() && client.world.getBlockState(behind).isAir()) {
                // Throw pearl at wall edge
                if (getToggle("autoThrow")) {
                    Vec3d target = Vec3d.ofCenter(wall).add(0, 0.2, 0);
                    // Look at target
                    Vec3d eyes = player.getEyePos();
                    Vec3d diff = target.subtract(eyes);
                    double yaw = Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90;
                    double pitch = -Math.toDegrees(Math.atan2(diff.y, Math.sqrt(diff.x*diff.x + diff.z*diff.z)));
                    player.setYaw((float)yaw);
                    player.setPitch((float)pitch);
                    // Throw
                    if (client.interactionManager != null) {
                        // Use pearl
                        if (player.getMainHandStack().isOf(Items.ENDER_PEARL)) client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                        else client.interactionManager.interactItem(player, net.minecraft.util.Hand.OFF_HAND);
                    }
                    return;
                }
            }
        }
    }
}
