package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Farm Monitor - Track crop growth rates and alert when harvest is ready.
 */
public class FarmMonitorModule extends Module {

    private int totalCrops = 0;
    private int matureCrops = 0;
    private int scanCooldown = 0;

    public FarmMonitorModule() {
        super("Farm Monitor", "Monitor crop growth and alert when ready", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("scanRadius", "Scan Radius", "How far to scan", 8, 32, 16));
        addSetting(ModuleSetting.toggle("alertWhenReady", "Alert When Ready", "Send chat message when harvest is ready", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Farm Monitor enabled");
        scanCooldown = 0;
    }

    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Farm Monitor disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;

        if (scanCooldown > 0) { scanCooldown--; return; }
        scanCooldown = 100; // Scan every 5 seconds

        World world = player.getWorld();
        int sr = getNumber("scanRadius");
        BlockPos p = player.getBlockPos();
        totalCrops = 0;
        matureCrops = 0;

        for (int x = -sr; x <= sr; x++) {
            for (int z = -sr; z <= sr; z++) {
                BlockPos pos = p.add(x, 0, z);
                var state = world.getBlockState(pos);

                if (state.isOf(Blocks.WHEAT) || state.isOf(Blocks.CARROTS) ||
                    state.isOf(Blocks.POTATOES) || state.isOf(Blocks.BEETROOTS)) {
                    totalCrops++;

                    boolean mature = false;
                    if (state.isOf(Blocks.WHEAT) || state.isOf(Blocks.CARROTS) || state.isOf(Blocks.POTATOES)) {
                        Integer age = state.get(Properties.AGE_7);
                        mature = age != null && age >= 7;
                    } else if (state.isOf(Blocks.BEETROOTS)) {
                        Integer age = state.get(Properties.AGE_3);
                        mature = age != null && age >= 3;
                    }

                    if (mature) matureCrops++;
                }
            }
        }

        if (getToggle("alertWhenReady") && totalCrops > 0 && matureCrops >= totalCrops * 0.8) {
            var p2 = player;
            if (p2 != null) {
                p2.sendMessage(
                    net.minecraft.text.Text.of("\u00a7a[Void] Farm ready! " + matureCrops + "/" + totalCrops + " crops mature"),
                    false
                );
            }
        }
    }

    public int getTotalCrops() { return totalCrops; }
    public int getMatureCrops() { return matureCrops; }
    public int getGrowthPercent() {
        return totalCrops > 0 ? (int) ((matureCrops / (float) totalCrops) * 100) : 0;
    }
}
