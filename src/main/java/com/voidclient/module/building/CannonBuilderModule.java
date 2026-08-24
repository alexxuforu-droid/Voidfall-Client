package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class CannonBuilderModule extends Module {
    private int step = 0;

    public CannonBuilderModule() {
        super("Cannon Builder", "Pre-built TNT cannon: water, TNT, redstone trigger", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("design", "Design", "Cannon design", new String[]{"Small 10T", "Medium 20T", "Large 40T"}, 0));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Cannon Builder enabled"); step=0; }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        BlockPos base = player.getBlockPos().add(2,0,0);
        switch (step) {
            case 0 -> { // water dispensers
                if (PlayerController.getInstance().placeBlock(base, Direction.UP)) step++;
            }
            case 1 -> {
                BlockPos tntPos = base.add(1,0,0);
                if (PlayerController.getInstance().placeBlock(tntPos, Direction.UP)) step++;
            }
            case 2 -> {
                BlockPos redstone = base.add(0,0,1);
                if (client.world.getBlockState(redstone).isAir()) {
                    if (PlayerController.getInstance().placeBlock(redstone, Direction.UP)) step++;
                } else step++;
            }
            case 3 -> {
                // Trigger: place redstone block
                BlockPos trigger = base.add(-1,0,0);
                if (PlayerController.getInstance().placeBlock(trigger, Direction.UP)) {
                    VoidClientMod.LOGGER.info("Cannon built, ready to fire");
                    disable();
                }
            }
        }
    }
}
