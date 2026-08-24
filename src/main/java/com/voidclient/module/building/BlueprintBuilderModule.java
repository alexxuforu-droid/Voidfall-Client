package com.voidclient.module.building;

import com.voidclient.VoidClientMod;
import com.voidclient.build.BlueprintSystem;
import com.voidclient.core.InventoryManager;
import com.voidclient.core.PlayerController;
import com.voidclient.module.Module;
import com.voidclient.module.ModuleCategory;
import com.voidclient.module.ModuleSetting;
import net.minecraft.util.math.BlockPos;

/**
 * Blueprint Builder (Phase 2.4): Auto-build blueprints from the Blueprint System.
 * Works with the BlueprintScreen for preview/selection.
 */
public class BlueprintBuilderModule extends Module {

    private final PlayerController controller = PlayerController.getInstance();
    private final InventoryManager inventory = InventoryManager.getInstance();
    private final BlueprintSystem blueprintSystem = BlueprintSystem.getInstance();
    
    private int buildCooldown = 0;

    public BlueprintBuilderModule() {
        super("Blueprint Builder", "Auto-build blueprints (use /void blueprint to select)", ModuleCategory.BUILDING);
    }

    @Override
    protected void registerSettings() {
        addSetting(ModuleSetting.number("speed", "Build Speed", "Blocks per second (0 = instant)", 0, 20, 4));
        addSetting(ModuleSetting.toggle("autoCollect", "Auto Collect", "Auto-fetch missing materials from storage", true));
        addSetting(ModuleSetting.toggle("smartOrder", "Smart Order", "Build bottom-up, walls before roof", true));
    }

    @Override
    public void onEnable() {
        VoidClientMod.LOGGER.info("Blueprint Builder enabled");
        buildCooldown = 0;
    }

    @Override
    public void onDisable() {
        blueprintSystem.stopBuild();
        VoidClientMod.LOGGER.info("Blueprint Builder disabled");
    }

    @Override
    public void onTick() {
        if (player == null) return;
        
        if (!blueprintSystem.isBuilding()) {
            disable();
            return;
        }
        
        if (buildCooldown > 0) {
            buildCooldown--;
            return;
        }
        
        int speed = getNumber("speed");
        if (speed > 0) {
            buildCooldown = Math.max(1, 20 / speed);
        }
        
        // Tick the build system
        blueprintSystem.tickBuild(controller, inventory);
    }
}