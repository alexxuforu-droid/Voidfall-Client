package com.voidclient.module.storage;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;

public class SortInventoryModule extends Module {
    
    private InventoryManager inventory;
    
    private boolean sorted;
    
    public SortInventoryModule() {
        super("Sort Inventory", "Organize inventory items by category", ModuleCategory.STORAGE);
        
        inventory = InventoryManager.getInstance();
        
        sorted = false;
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Sort Inventory enabled");
        
        // Sort immediately
        if (player != null) {
            inventory.sortInventory();
            sorted = true;
        }
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Sort Inventory disabled");
    }
    
    @Override
    public void onTick() {
        if (player == null) return;
        
        // Sort every 200 ticks (10 seconds)
        if (!sorted) {
            inventory.sortInventory();
            sorted = true;
        }
    }
    
    public boolean isSorted() {
        return sorted;
    }
}
