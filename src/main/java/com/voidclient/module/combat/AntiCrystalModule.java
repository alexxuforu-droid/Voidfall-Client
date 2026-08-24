package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.BlockPos;

public class AntiCrystalModule extends Module {
    public AntiCrystalModule() {
        super("Anti Crystal", "Detect crystal threat and auto-surround or flee", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("detectRange", "Detect Range", "Crystal detection range", 4, 12, 6));
        addSetting(ModuleSetting.dropdown("response", "Response", "Action on threat", new String[]{"Surround", "Retreat", "Both"}, 0));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Anti Crystal enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        int range = getNumber("detectRange");
        var crystals = client.world.getEntitiesByClass(EndCrystalEntity.class, player.getBoundingBox().expand(range), e -> e.isAlive());
        if (crystals.isEmpty()) return;
        // Find closest threatening crystal
        EndCrystalEntity threat = null;
        double closest = Double.MAX_VALUE;
        for (var c : crystals) {
            double d = player.squaredDistanceTo(c);
            if (d < closest) { closest = d; threat = c; }
        }
        if (threat == null) return;
        String response = getDropdown("response");
        if ("Surround".equals(response) || "Both".equals(response)) {
            // Trigger surround logic
            BlockPos base = player.getBlockPos();
            // Simple surround: place obsidian around feet if air
            for (BlockPos offset : new BlockPos[]{base.add(1,0,0), base.add(-1,0,0), base.add(0,0,1), base.add(0,0,-1)}) {
                if (client.world.getBlockState(offset).isAir()) {
                    com.voidclient.core.PlayerController.getInstance().placeBlock(offset, net.minecraft.util.math.Direction.UP);
                    break;
                }
            }
        }
        if ("Retreat".equals(response) || "Both".equals(response)) {
            // Move away from crystal
            net.minecraft.util.math.Vec3d away = player.getPos().subtract(threat.getPos()).normalize().multiply(1.5);
            player.setVelocity(away.x, 0.2, away.z);
            player.setSprinting(true);
        }
    }
}
