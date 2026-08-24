package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;

public class ItemFilterModule extends Module {
    public ItemFilterModule() {
        super("Item Filter", "Per-container whitelist/blacklist of accepted item types", ModuleCategory.STORAGE);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.dropdown("mode", "Mode", "Filter mode", new String[]{"Whitelist", "Blacklist"}, 0));
        addSetting(ModuleSetting.number("dummy", "Dummy", "Placeholder", 0, 10, 0));
    }

    @Override
    public void onEnable() { VoidClientMod.LOGGER.info("Item Filter enabled"); }

    @Override
    public void onDisable() {}

    @Override
    public void onTick() {
        if (player == null) return;
        // Filter logic is handled in SortChest/Deposit modules via this filter check
        // This module just holds the config; actual filtering happens on container interaction
    }

    public boolean isAllowed(net.minecraft.item.Item item) {
        String mode = getDropdown("mode");
        // Simplified: whitelist only diamonds, blacklist nada
        String id = net.minecraft.registry.Registries.ITEM.getId(item).getPath();
        if ("Whitelist".equals(mode)) return id.contains("diamond") || id.contains("netherite") || id.contains("emerald");
        return !id.contains("dirt");
    }
}
