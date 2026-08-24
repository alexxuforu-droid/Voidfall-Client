package com.voidclient.module.safety;

import com.voidclient.VoidClientMod;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;

public class EmergencyStopModule extends Module {
    
    private boolean triggered;
    
    public EmergencyStopModule() {
        super("Emergency Stop", "Stop all modules when health is low", ModuleCategory.SAFETY);
        
        triggered = false;
    }
    
    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Emergency Stop enabled");
        triggered = false;
    }
    
    @Override
    public void onDisable() {
        VoidClientMod.LOGGER.info("Emergency Stop disabled");
    }
    
    @Override
    public void onTick() {
        if (player == null) return;
        
        // Check health
        float healthPercent = player.getHealth() / player.getMaxHealth();
        
        if (healthPercent < 0.2f && !triggered) {
            // Low health! Stop everything!
            VoidClientMod.LOGGER.warn("EMERGENCY: Low health detected! Stopping all modules...");
            
            VoidClientMod.getInstance().getModuleManager().stopAll();
            
            triggered = true;
        } else if (healthPercent >= 0.5f) {
            // Health recovered
            triggered = false;
        }
    }
    
    public boolean isTriggered() {
        return triggered;
    }
}
