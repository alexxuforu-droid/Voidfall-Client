package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.core.WorldScanner;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class KelpFarmModule extends Module {
    private int scanCooldown = 0;

    public KelpFarmModule() {
        super("Kelp Farm", "Kelp/bamboo/flower/mushroom/berry specific farming with growth detection", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("crop", "Crop", "Crop to farm", new String[]{"Kelp", "Bamboo", "Sweet Berry", "Glow Berry", "Mushroom", "Flower"}, 0));
        addSetting(ModuleSetting.number("range", "Range", "Scan range", 8, 24, 12));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Kelp Farm enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (scanCooldown>0){scanCooldown--; return;}
        scanCooldown=20;
        String crop = getDropdown("crop");
        net.minecraft.block.Block target = switch (crop) {
            case "Bamboo" -> Blocks.BAMBOO;
            case "Sweet Berry" -> Blocks.SWEET_BERRY_BUSH;
            case "Glow Berry" -> Blocks.CAVE_VINES;
            case "Mushroom" -> Blocks.RED_MUSHROOM;
            case "Flower" -> Blocks.POPPY;
            default -> Blocks.KELP;
        };
        var found = WorldScanner.getInstance().findBlocksCached(player.getBlockPos(), getNumber("range"), target);
        if (found.isEmpty()) return;
        // Find mature: kelp height >2, berry age 3, bamboo height >3
        for (BlockPos pos : found) {
            var state = client.world.getBlockState(pos);
            boolean mature = false;
            if (target == Blocks.KELP) {
                // Kelp with kelp above and water
                mature = client.world.getBlockState(pos.up()).isOf(Blocks.KELP) && client.world.getBlockState(pos.up(2)).isOf(Blocks.KELP);
            } else if (target == Blocks.SWEET_BERRY_BUSH) {
                try { mature = state.get(net.minecraft.block.SweetBerryBushBlock.AGE) >= 3; } catch (Exception e){ mature=true; }
            } else if (target == Blocks.BAMBOO) {
                mature = client.world.getBlockState(pos.up()).isOf(Blocks.BAMBOO);
            } else mature = true;
            if (mature) {
                // Harvest: break or interact
                com.voidclient.core.PlayerController.getInstance().breakBlock(pos);
                break; // one per tick
            }
        }
    }
}
