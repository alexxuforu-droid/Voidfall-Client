package com.voidclient.module.combat;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class SurroundModule extends Module {
    private int placeCooldown = 0;
    private int holdTicks = 0;

    public SurroundModule() {
        super("Surround", "Auto-place obsidian cage around self on crystal threat", ModuleCategory.COMBAT);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("triggerRange", "Trigger Range", "Crystal distance to trigger", 3, 10, 6));
        addSetting(ModuleSetting.number("holdTime", "Hold Time", "Ticks to hold after threat gone", 40, 200, 100));
        addSetting(ModuleSetting.toggle("autoBreak", "Auto Break", "Break cage after hold", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Surround enabled"); placeCooldown = 0; holdTicks = 0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (placeCooldown > 0) placeCooldown--;
        boolean threat = hasCrystalThreat();
        if (threat) {
            holdTicks = getNumber("holdTime");
            placeSurround();
        } else if (holdTicks > 0) {
            holdTicks--;
            // Keep surround
        } else if (getToggle("autoBreak") && holdTicks == 0) {
            // Optionally break cage to exit — leave until next threat
        }
    }

    private boolean hasCrystalThreat() {
        int range = getNumber("triggerRange");
        var crystals = client.world.getEntitiesByClass(EndCrystalEntity.class, player.getBoundingBox().expand(range), e -> e.isAlive());
        return !crystals.isEmpty();
    }

    private void placeSurround() {
        BlockPos base = player.getBlockPos();
        BlockPos[] positions = new BlockPos[]{
            base.add(1,0,0), base.add(-1,0,0), base.add(0,0,1), base.add(0,0,-1),
            base.add(0,1,0)
        };
        int placed = 0;
        for (BlockPos pos : positions) {
            if (placed >= 2) break; // max 2 per tick for packet limit
            if (client.world.getBlockState(pos).isAir()) {
                if (PlayerController.getInstance().placeBlock(pos, Direction.UP)) {
                    placed++;
                    placeCooldown = 3;
                }
            }
        }
    }
}
