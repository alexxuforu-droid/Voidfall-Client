package com.voidclient.module.utility;

import com.voidclient.VoidClientMod;
import com.voidclient.core.InventoryManager;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import com.voidclient.ui.render.VoidRender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;

public class AutoEatModule extends Module {
    
    private InventoryManager inventory;
    private boolean isEating;
    private int eatTicks;
    private int eatCount;
    
    public AutoEatModule() {
        super("Auto Eat", "Automatically eat food when hungry", ModuleCategory.UTILITY);
        inventory = InventoryManager.getInstance();
    }
    
    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("hungerThreshold", "Hunger Threshold", "Eat when hunger drops below this (20=full)", 1, 20, 16));
        addSetting(ModuleSetting.toggle("preferBestFood", "Prefer Best Food", "Eat highest nutrition food first", true));
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Auto Eat enabled");
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Auto Eat disabled. Ate: " + eatCount + " times");
        // Release use key
        MinecraftClient.getInstance().options.useKey.setPressed(false);
        isEating = false;
    }
    
    @Override
    public void onTick() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        
        int foodLevel = player.getHungerManager().getFoodLevel();
        
        // Check if currently eating
        if (isEating) {
            eatTicks++;
            
            // Continue holding use key for eating duration (~32 ticks for most food)
            if (eatTicks > 35) {
                // Done eating
                isEating = false;
                eatTicks = 0;
                MinecraftClient.getInstance().options.useKey.setPressed(false);
                eatCount++;
            }
            return;
        }
        
        // Need to eat
        if (foodLevel < getNumber("hungerThreshold")) {
            // Find food in hotbar
            if (inventory.hasFood()) {
                inventory.swapToFood();
                
                // Start eating by pressing use key
                MinecraftClient.getInstance().options.useKey.setPressed(true);
                isEating = true;
                eatTicks = 0;
                
                VoidClientMod.LOGGER.info("Started eating (hunger: " + foodLevel + ")");
            }
        }
    }
    
    public void setHungerThreshold(int threshold) {
// hungerThreshold now via settings
    }
    
    public int getHungerThreshold() { return getNumber("hungerThreshold"); }
    public int getEatCount() { return eatCount; }
}
