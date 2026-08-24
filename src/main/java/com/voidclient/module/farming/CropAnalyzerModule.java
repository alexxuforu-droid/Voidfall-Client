package com.voidclient.module.farming;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.block.Block;
import net.minecraft.block.CropBlock;
import net.minecraft.util.math.BlockPos;

public class CropAnalyzerModule extends Module {
    private int scanCooldown = 0;

    public CropAnalyzerModule() {
        super("Crop Analyzer", "Scan farm area, count mature vs immature, yield/hour, layout suggestions", ModuleCategory.FARMING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("range", "Range", "Scan range", 8, 32, 16));
        addSetting(ModuleSetting.toggle("suggest", "Suggest Layout", "Suggest layout improvements", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Crop Analyzer enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null || client.world == null) return;
        if (scanCooldown > 0) { scanCooldown--; return; }
        scanCooldown = 100; // 5s
        int range = getNumber("range");
        BlockPos center = player.getBlockPos();
        int mature = 0, immature = 0, total = 0;
        for (int x=-range;x<=range;x++) for (int z=-range;z<=range;z++) for (int y=-2;y<=2;y++) {
            BlockPos pos = center.add(x,y,z);
            var state = client.world.getBlockState(pos);
            Block block = state.getBlock();
            if (block instanceof CropBlock) {
                total++;
                int age = state.get(CropBlock.AGE);
                int max = 7;
                try { max = ((CropBlock)block).getMaxAge(); } catch (Exception ignored) {}
                if (age >= max) mature++; else immature++;
            }
        }
        if (total > 0) {
            double maturity = (double)mature / total * 100;
            String msg = String.format("§a[Analyzer] %d crops: %d mature (%.0f%%), %d immature", total, mature, maturity, immature);
            if (tickCounter % 200 == 0) player.sendMessage(net.minecraft.text.Text.of(msg), true);
            if (getToggle("suggest") && maturity < 30 && immature > 10) {
                player.sendMessage(net.minecraft.text.Text.of("§e[Suggest] Low maturity — check water/bone meal, layout may waste space"), false);
            }
            // Yield calc: mature * 1.2 wheat per hour estimate
            double yieldPerHour = mature * 1.2;
            VoidClientMod.LOGGER.info(String.format("Crop yield: %.1f wheat/hour, layout efficiency %.0f%%", yieldPerHour, maturity));
        }
    }
}
