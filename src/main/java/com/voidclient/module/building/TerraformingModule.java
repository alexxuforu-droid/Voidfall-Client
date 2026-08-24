package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.build.WandSelection;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class TerraformingModule extends Module {
    public TerraformingModule() {
        super("Terraforming", "Level terrain: fill holes below target Y, remove blocks above within selection", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("targetY", "Target Y", "Target terrain Y", 60, 100, 64));
        addSetting(ModuleSetting.toggle("fillHoles", "Fill Holes", "Fill below target Y", true));
        addSetting(ModuleSetting.toggle("clearAbove", "Clear Above", "Remove above target Y", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Terraforming enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        WandSelection sel = WandSelection.getInstance();
        if (!sel.hasSelection()) return;
        BlockPos min = sel.getMinCorner(), max = sel.getMaxCorner();
        if (min == null || max == null) return;
        int targetY = getNumber("targetY");
        // Iterate selection area (limit 3 blocks per tick)
        int processed = 0;
        for (int x=min.getX(); x<=max.getX() && processed<3; x++) for (int z=min.getZ(); z<=max.getZ() && processed<3; z++) {
            for (int y=min.getY(); y<=max.getY() && processed<3; y++) {
                BlockPos pos = new BlockPos(x,y,z);
                if (y < targetY && getToggle("fillHoles")) {
                    if (client.world.getBlockState(pos).isAir()) {
                        if (PlayerController.getInstance().placeBlock(pos, Direction.UP)) processed++;
                    }
                } else if (y > targetY && getToggle("clearAbove")) {
                    if (!client.world.getBlockState(pos).isAir()) {
                        if (PlayerController.getInstance().breakBlock(pos)) processed++;
                    }
                }
            }
        }
    }
}
