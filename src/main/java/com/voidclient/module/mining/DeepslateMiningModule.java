package com.voidclient.module.mining;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

public class DeepslateMiningModule extends Module {
    public DeepslateMiningModule() {
        super("Deepslate Mining", "Y-level switching based on ore density (diamond -59, copper 48, etc.)", ModuleCategory.MINING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("targetOre", "Target Ore", "Ore to optimize for", new String[]{"Diamond", "Redstone", "Lapis", "Copper", "Iron", "Gold"}, 0));
        addSetting(ModuleSetting.toggle("autoSwitch", "Auto Switch", "Auto-adjust BranchMine depth", true));
        addSetting(ModuleSetting.toggle("notify", "Notify", "Notify when at wrong Y", true));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Deepslate Mining enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        int y = player.getBlockY();
        String target = getDropdown("targetOre");
        int bestY = switch (target) {
            case "Diamond", "Redstone" -> -59;
            case "Lapis" -> 0;
            case "Copper" -> 48;
            case "Iron" -> 15;
            case "Gold" -> -16;
            default -> -59;
        };
        double multiplier = 1.0;
        if ("Diamond".equals(target) && y == -59) multiplier = 3.0;
        else if ("Copper".equals(target) && y == 48) multiplier = 3.0;
        else if (Math.abs(y - bestY) > 10) multiplier = 0.3;
        if (getToggle("notify") && Math.abs(y - bestY) > 5) {
            if (tickCounter % 100 == 0) {
                player.sendMessage(net.minecraft.text.Text.of("§e[Void] Move to Y=" + bestY + " for " + String.format("%.1f", multiplier*3) + "x " + target + " rate"), true);
                if (getToggle("autoSwitch")) {
                    // Adjust BranchMine depth parameter via setting
                    var branch = com.voidclient.module.ModuleManager.getInstance().getModule("Branch Mine");
                    if (branch != null) {
                        var setting = branch.getSetting("yLevel");
                        if (setting != null) setting.setNumber(bestY);
                    }
                }
            }
        }
    }
}
