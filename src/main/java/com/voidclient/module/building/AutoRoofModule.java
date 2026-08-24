package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class AutoRoofModule extends Module {
    public AutoRoofModule() {
        super("Auto Roof", "Generate roof shapes: flat, gabled, hipped, domed over walls", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("shape", "Shape", "Roof shape", new String[]{"Flat", "Gabled", "Hipped", "Domed"}, 0));
        addSetting(ModuleSetting.number("height", "Height", "Roof height", 2, 8, 4));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Auto Roof enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        // Find wall structure: scan for walls within 8
        var walls = com.voidclient.core.WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), 8, net.minecraft.block.Blocks.COBBLESTONE, net.minecraft.block.Blocks.STONE_BRICKS);
        if (walls.isEmpty()) return;
        // Find bounding box of walls
        int minX=Integer.MAX_VALUE, maxX=Integer.MIN_VALUE, minZ=Integer.MAX_VALUE, maxZ=Integer.MIN_VALUE, y=0;
        for (var p: walls) { minX=Math.min(minX,p.getX()); maxX=Math.max(maxX,p.getX()); minZ=Math.min(minZ,p.getZ()); maxZ=Math.max(maxZ,p.getZ()); y=Math.max(y,p.getY()); }
        y += 1;
        String shape = getDropdown("shape");
        int height = getNumber("height");
        // Simplified: generate flat roof first
        int placed=0;
        for (int x=minX; x<=maxX && placed<3; x++) for (int z=minZ; z<=maxZ && placed<3; z++) {
            BlockPos pos = new BlockPos(x, y + ("Flat".equals(shape)?0: Math.abs(x-(minX+maxX)/2)/2), z);
            if (shape.equals("Gabled")) {
                int dist = Math.abs(x - (minX+maxX)/2);
                pos = new BlockPos(x, y + Math.max(0, height - dist), z);
            } else if (shape.equals("Domed")) {
                int cx=(minX+maxX)/2, cz=(minZ+maxZ)/2;
                double dist = Math.sqrt((x-cx)*(x-cx)+(z-cz)*(z-cz));
                int h = (int)(height * (1 - dist / Math.max(maxX-minX, maxZ-minZ)));
                pos = new BlockPos(x, y + Math.max(0,h), z);
            }
            if (client.world.getBlockState(pos).isAir()) {
                if (PlayerController.getInstance().placeBlock(pos, Direction.DOWN)) placed++;
            }
        }
        if (placed == 0) disable();
    }
}
